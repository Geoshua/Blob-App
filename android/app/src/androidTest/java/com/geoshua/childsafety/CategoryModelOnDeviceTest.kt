package com.geoshua.childsafety

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.geoshua.childsafety.capture.OnnxCategoryModel
import kotlin.math.abs
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the bundled category model on the phone and compares it with the scores the export
 * wrote on the PC (text-model/dataset/export_category.py). This is the only test that runs the
 * ONNX graph itself; the JVM unit tests cannot.
 */
@RunWith(AndroidJUnit4::class)
class CategoryModelOnDeviceTest {
    private val TAG = "CategoryModelTest"

    @Test fun phoneScoresMatchTheExport() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext
        assumeTrue("category model not in this build", OnnxCategoryModel.bundled(app))
        val root = JSONObject(instrumentation.context.assets.open("category_vectors.json").bufferedReader().readText())
        val model = OnnxCategoryModel.loadOrNull(app, root.getInt("max_tokens"))!!
        val cases = root.getJSONArray("vectors")
        var worst = 0f
        var sum = 0f
        var sameTop = 0
        val times = ArrayList<Long>()
        for (i in 0 until cases.length()) {
            val case = cases.getJSONObject(i)
            val expected = case.getJSONArray("probs")
            val start = System.nanoTime()
            val actual = model.probabilities(case.getString("text"))!!
            times += (System.nanoTime() - start) / 1_000_000
            assertEquals(expected.length(), actual.size)
            // The harmless class is the last one; 1 minus it is the threat share the alert rule reads.
            val diff = abs(actual.last() - expected.getDouble(actual.size - 1).toFloat())
            worst = maxOf(worst, diff)
            sum += diff
            val top = actual.indices.maxBy { actual[it] }
            if (top == (0 until expected.length()).maxBy { expected.getDouble(it) }) sameTop++
            Log.i(TAG, "vector $i: threat share ${1 - actual.last()} (PC ${1 - expected.getDouble(actual.size - 1)}), ${times.last()} ms")
        }
        val mean = sum / cases.length()
        Log.i(TAG, "vectors ${cases.length()}, same top category $sameTop, threat share differs by $mean on average, $worst at most; median window ${times.sorted()[times.size / 2]} ms, slowest ${times.max()} ms")
        // An int8 graph does not compute the same on every processor: small differences are expected.
        assertTrue("same top category on $sameTop of ${cases.length()}", sameTop >= cases.length() - 1)
        assertTrue("threat share differs by $mean on average, $worst at most", mean < 0.03f && worst < 0.2f)
    }
}
