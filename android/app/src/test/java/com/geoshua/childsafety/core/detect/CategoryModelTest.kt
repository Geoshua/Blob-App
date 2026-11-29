package com.geoshua.childsafety.core.detect

import com.geoshua.childsafety.core.detect.model.CategoryConfig
import com.geoshua.childsafety.core.detect.model.CategoryModel
import com.geoshua.childsafety.core.detect.model.CategoryWindow
import com.geoshua.childsafety.core.detect.model.FusionMode
import com.geoshua.childsafety.core.detect.model.UnigramTokenizer
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The category model around its ONNX graph: config, window text, alert rule, and its place in [FlagEngine]. */
class CategoryModelTest {
    private val json = listOf("../../text-model/category.json", "../text-model/category.json", "text-model/category.json")
        .map(::File).first(File::exists).readText(Charsets.UTF_8)
    private val on = CategoryConfig.fromJson(json, demo = false).copy(mode = FusionMode.ON)

    /** A model that answers with a fixed threat share for the category at [index]. */
    private class Fake(var share: Float, var index: Int = 1) : CategoryModel {
        val seen = ArrayList<String>()
        override fun probabilities(windowText: String): FloatArray {
            seen += windowText
            return FloatArray(8).also { it[index] = share; it[7] = 1f - share }
        }
    }

    private fun engine(model: CategoryModel, config: CategoryConfig = on) =
        FlagEngine(realCues, realThresholds, categoryModel = model, category = config)

    @Test fun shippedConfigKeepsThePilotInShadowMode() {
        assertEquals(FusionMode.SHADOW, CategoryConfig.fromJson(json, demo = false).mode)
        assertEquals(FusionMode.ON, CategoryConfig.fromJson(json, demo = true).mode)
        assertEquals(8, on.categories.size)
        assertEquals(7, on.benignIndex)
        assertEquals(ThreatType.BLACKMAIL, on.types["threat"])
        assertTrue(on.categories.filter { it != "benign" }.all { it in on.types })
    }

    @Test fun windowTextIsTheLayoutTheModelWasTrainedOn() {
        val model = Fake(0f)
        val e = engine(model)
        e.assess(incoming("hey"))
        e.assess(outgoing("hi"))
        e.assess(incoming("how was school"))
        assertEquals(listOf("A: hey", "A: hey\nB: hi\nA: how was school"), model.seen)
    }

    @Test fun windowKeepsTheLastMessagesOnly() {
        val w = CategoryWindow(on)
        repeat(on.windowMessages + 5) { w.add("m$it", outgoing = false) }
        assertEquals(on.windowMessages, w.text().lines().size)
        assertTrue(w.text().endsWith("A: m${on.windowMessages + 4}"))
    }

    @Test fun oneVeryHighMessageAlertsOnce() {
        val w = CategoryWindow(on)
        fun judge(share: Float) = w.judge(FloatArray(8).also { it[2] = share; it[7] = 1f - share })
        assertFalse(judge(0.5f).alert)
        val first = judge(0.99f)
        assertTrue(first.alert)
        assertEquals("threat", first.category)
        assertFalse("still the same alert", judge(0.99f).alert)
        assertFalse(judge(0.2f).alert)
        assertTrue("armed again after it calmed down", judge(0.99f).alert)
    }

    @Test fun twoFairlyHighMessagesInARowAlert() {
        val w = CategoryWindow(on)
        fun judge(share: Float) = w.judge(FloatArray(8).also { it[0] = share; it[7] = 1f - share })
        assertFalse(judge(0.95f).alert)
        assertTrue(judge(0.95f).alert)
        val calm = CategoryWindow(on)
        fun judgeCalm(share: Float) = calm.judge(FloatArray(8).also { it[0] = share; it[7] = 1f - share })
        assertFalse(judgeCalm(0.95f).alert)
        assertFalse(judgeCalm(0.5f).alert)
        assertFalse(judgeCalm(0.95f).alert)
    }

    @Test fun switchedOnTheModelFlagsWhatTheRulesMissed() {
        val a = engine(Fake(0.99f)).assess(incoming("pay me or everyone at school hears what you did"))
        assertTrue(a.flagged)
        assertTrue(a.flaggedByModel)
        assertEquals(ThreatType.BLACKMAIL, a.type)
        assertEquals("blackmail", a.category?.category)
        assertEquals(0.99, a.confidence, 1e-6)
    }

    @Test fun shadowModeOnlyReports() {
        val a = engine(Fake(0.99f), on.copy(mode = FusionMode.SHADOW)).assess(incoming("see you at training"))
        assertFalse(a.flagged)
        assertFalse(a.flaggedByModel)
        assertEquals(0.99f, a.category!!.threatShare, 1e-6f)
    }

    @Test fun groupChatsAreNotFlaggedByTheModel() {
        val a = engine(Fake(0.99f)).assess(incoming("see you at training", group = true))
        assertFalse(a.flagged)
        assertTrue(a.category!!.alert)
    }

    @Test fun calmChatStaysUnflagged() {
        val a = engine(Fake(0.3f)).assess(incoming("see you at training"))
        assertFalse(a.flagged)
        assertNull(a.type)
    }

    @Test fun aFailingModelSwitchesItselfOff() {
        val e = engine({ error("broken") })
        val a = e.assess(incoming("see you at training"))
        assertFalse(a.flagged)
        assertNull(a.category)
        assertTrue(e.categoryFailed)
        assertEquals(FusionMode.OFF, e.categoryMode)
    }

    @Test fun withoutTheModelNothingChanges() {
        val plain = newEngine().assess(incoming("see you at training"))
        assertEquals(Assessment.NO_CUE, plain)
    }

    /** Hugging Face's ids for window texts, the long one cut from the left (export_category.py). */
    @Test fun tailEncodingMatchesHuggingFace() {
        val vocab = File("src/main/assets/model/vocab.tsv")
        val vectors = File("src/test/resources/category_vectors.json")
        assumeTrue(vocab.exists() && vectors.exists())
        val tokenizer = UnigramTokenizer(vocab.bufferedReader(Charsets.UTF_8))
        val root = JSONObject(vectors.readText(Charsets.UTF_8))
        val limit = root.getInt("max_tokens")
        assertEquals(on.maxTokens, limit)
        assertEquals(on.categories, root.getJSONArray("categories").let { a -> List(a.length()) { a.getString(it) } })
        val cases = root.getJSONArray("vectors")
        var cut = 0
        for (i in 0 until cases.length()) {
            val case = cases.getJSONObject(i)
            val expected = case.getJSONArray("ids").let { a -> List(a.length()) { a.getLong(it) } }
            assertEquals(case.getString("text").take(40), expected, tokenizer.encodeTail(case.getString("text"), limit).toList())
            if (expected.size == limit) cut++
        }
        assertTrue("at least one text long enough to be cut", cut > 0)
    }
}
