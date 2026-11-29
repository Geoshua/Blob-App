package com.geoshua.childsafety.core.detect.model

import java.io.BufferedReader
import java.text.Normalizer

/**
 * Pure-Kotlin SentencePiece Unigram tokenizer for the XLM-R vocabulary used by
 * paraphrase-multilingual-MiniLM-L12-v2. Mirrors the Hugging Face pipeline:
 * normalise (NFKC, collapse spaces) -> split on whitespace -> prefix each word with "▁"
 * -> Viterbi over the unigram scores -> `<s> ... </s>`.
 *
 * Vocabulary file: one `piece<TAB>score` per line, line index = token id.
 */
class UnigramTokenizer(reader: BufferedReader, private val maxTokens: Int = 128) {

    private val ids = HashMap<String, Int>(400_000)
    private val scores: FloatArray
    private val maxPieceLen: Int
    private val unkScore: Float

    init {
        val scoreList = ArrayList<Float>(260_000)
        var longest = 1
        var min = 0f
        reader.useLines { lines ->
            for (line in lines) {
                val tab = line.lastIndexOf('\t')
                val piece = if (tab >= 0) line.substring(0, tab) else line
                val score = if (tab >= 0) line.substring(tab + 1).toFloat() else 0f
                ids.putIfAbsent(piece, scoreList.size)
                scoreList.add(score)
                if (piece.length > longest) longest = piece.length
                if (score < min) min = score
            }
        }
        scores = scoreList.toFloatArray()
        maxPieceLen = longest
        unkScore = min - UNK_PENALTY
    }

    fun encode(text: String): LongArray {
        val out = ArrayList<Int>()
        out.add(BOS)
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
        for (word in normalized.split(WHITESPACE)) {
            if (word.isEmpty()) continue
            encodeWord(if (word.startsWith(META)) word else META + word, out)
            if (out.size >= maxTokens) break
        }
        while (out.size > maxTokens - 1) out.removeAt(out.size - 1)
        out.add(EOS)
        return LongArray(out.size) { out[it].toLong() }
    }

    /**
     * Like [encode] but for text longer than the model can read: keeps the last [limit] - 2 tokens,
     * as Hugging Face does with `truncation_side = "left"`. The newest messages of a chat are at the end.
     */
    fun encodeTail(text: String, limit: Int): LongArray {
        val pieces = ArrayList<Int>()
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
        for (word in normalized.split(WHITESPACE)) {
            if (word.isEmpty()) continue
            encodeWord(if (word.startsWith(META)) word else META + word, pieces)
        }
        val from = (pieces.size - (limit - 2)).coerceAtLeast(0)
        val out = LongArray(pieces.size - from + 2)
        out[0] = BOS.toLong()
        for (i in from until pieces.size) out[i - from + 1] = pieces[i].toLong()
        out[out.size - 1] = EOS.toLong()
        return out
    }

    private fun encodeWord(word: String, out: MutableList<Int>) {
        // Work on code points so surrogate pairs (emoji) are never split.
        val starts = ArrayList<Int>()
        var i = 0
        while (i < word.length) { starts.add(i); i += Character.charCount(word.codePointAt(i)) }
        starts.add(word.length)
        val n = starts.size - 1

        val best = FloatArray(n + 1) { Float.NEGATIVE_INFINITY }
        val prev = IntArray(n + 1) { -1 }
        val tokenAt = IntArray(n + 1) { UNK }
        best[0] = 0f
        for (s in 0 until n) {
            if (best[s] == Float.NEGATIVE_INFINITY) continue
            var single = false
            var e = s + 1
            while (e <= n && starts[e] - starts[s] <= maxPieceLen) {
                val id = ids[word.substring(starts[s], starts[e])]
                if (id != null && id != UNK) {
                    val score = best[s] + scores[id]
                    if (score > best[e]) { best[e] = score; prev[e] = s; tokenAt[e] = id }
                    if (e == s + 1) single = true
                }
                e++
            }
            if (!single) {
                val score = best[s] + unkScore
                if (score > best[s + 1]) { best[s + 1] = score; prev[s + 1] = s; tokenAt[s + 1] = UNK }
            }
        }
        val rev = ArrayList<Int>()
        var pos = n
        while (pos > 0) { rev.add(tokenAt[pos]); pos = prev[pos] }
        var lastUnk = false
        for (k in rev.indices.reversed()) {
            val id = rev[k]
            if (id == UNK && lastUnk) continue // consecutive unknowns are fused into one
            out.add(id)
            lastUnk = id == UNK
        }
    }

    companion object {
        const val BOS = 0
        const val EOS = 2
        const val UNK = 3
        private const val META = "▁"
        private const val UNK_PENALTY = 10f
        private val WHITESPACE = Regex("\\s+")
    }
}

/** Logistic-regression head: `p[i] = sigmoid(W[i] . x + b[i])`. See ml/export.py for the layout. */
class SetFitHead(bytes: ByteArray) {
    val nLabels: Int
    val dim: Int
    private val w: FloatArray
    private val b: FloatArray

    init {
        val buf = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        nLabels = buf.int
        dim = buf.int
        require(nLabels == StageLabel.entries.size) { "head has $nLabels labels, expected ${StageLabel.entries.size}" }
        w = FloatArray(nLabels * dim) { buf.float }
        b = FloatArray(nLabels) { buf.float }
    }

    fun probabilities(embedding: FloatArray): FloatArray {
        require(embedding.size == dim)
        return FloatArray(nLabels) { i ->
            var z = b[i]
            val off = i * dim
            for (j in 0 until dim) z += w[off + j] * embedding[j]
            (1.0 / (1.0 + Math.exp(-z.toDouble()))).toFloat()
        }
    }
}
