package com.geoshua.childsafety.core.detect.model

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The stage model's files as copied from First10 (tests run in android/app). The ONNX graph
 * itself cannot run in a JVM unit test with the Android runtime; what is checked here is
 * everything around it: the tokenizer against Hugging Face's ids, the head's arithmetic and
 * the shape of the bundled files. Ported from First10's TokenizerTest.
 */
class StageModelFilesTest {
    private val model = File("src/main/assets/model")
    private val vocab = File(model, "vocab.tsv")
    private val vectors = File("src/test/resources/tokenizer_vectors.json")
    private val special = Regex("<s>|</s>|<pad>|<unk>|<mask>")

    @Test fun tokenizerMatchesHuggingFace() {
        assumeTrue(vocab.exists() && vectors.exists())
        val tokenizer = UnigramTokenizer(vocab.bufferedReader(Charsets.UTF_8))
        val cases = JSONArray(vectors.readText(Charsets.UTF_8))
        val mismatches = ArrayList<String>()
        for (i in 0 until cases.length()) {
            val case = cases.getJSONObject(i)
            // Deliberate difference: chat text must never be able to inject control tokens, so the
            // literal strings "<s>", "<pad>", "<mask>" are treated as text here.
            if (special.containsMatchIn(case.getString("text"))) continue
            val expected = case.getJSONArray("ids").let { a -> List(a.length()) { a.getLong(it) } }
            val actual = tokenizer.encode(case.getString("text")).toList()
            if (expected != actual) mismatches.add(case.getString("text").take(60))
        }
        assertTrue("checked ${cases.length()} texts", cases.length() > 20)
        assertTrue("${mismatches.size} of ${cases.length()} differ: ${mismatches.take(5)}", mismatches.isEmpty())
    }

    @Test fun headComputesSigmoidOfAffine() {
        val buf = ByteBuffer.allocate(8 + 9 * 2 * 4 + 9 * 4).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(9).putInt(2)
        repeat(9) { buf.putFloat(it.toFloat()).putFloat(-1f) } // W[i] = (i, -1)
        repeat(9) { buf.putFloat(0.5f) }
        val p = SetFitHead(buf.array()).probabilities(floatArrayOf(1f, 2f))
        assertEquals(1.0 / (1.0 + Math.exp(1.5)), p[0].toDouble(), 1e-6)
        assertEquals(1.0 / (1.0 + Math.exp(-6.5)), p[8].toDouble(), 1e-6)
    }

    @Test fun bundledHeadHasOneRowPerLabel() {
        val head = File(model, "head.bin")
        assumeTrue(head.exists())
        val buf = ByteBuffer.wrap(head.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(StageLabel.entries.size, buf.getInt())
        assertEquals(384, buf.getInt())
        assertEquals(StageLabel.entries.size, SetFitHead(head.readBytes()).probabilities(FloatArray(384)).size)
    }

    @Test fun labelOrderIsTheOrderTheModelWasTrainedWith() {
        val file = File("src/test/resources/stage_model_vectors.json")
        assumeTrue(file.exists())
        val labels = JSONObject(file.readText(Charsets.UTF_8)).getJSONArray("labels")
        assertEquals(StageLabel.entries.map { it.name }, List(labels.length()) { labels.getString(it) })
    }

    @Test fun lookalikeLettersAreFoldedOnlyInMixedWords() {
        assertEquals("paypal", Preprocess.normalize("pаypal")) // Cyrillic а inside a Latin word
        assertEquals("привіт", Preprocess.normalize("Привіт")) // real Ukrainian stays
        assertEquals("pay", Preprocess.normalize("p​ay"))
    }
}
