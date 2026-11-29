package com.geoshua.childsafety.capture

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import com.geoshua.childsafety.core.detect.model.CategoryModel
import com.geoshua.childsafety.core.detect.model.UnigramTokenizer
import java.io.File
import java.nio.LongBuffer
import kotlin.math.exp

/** The tokenizer's vocabulary takes tens of megabytes once loaded: both models share one copy. */
internal object ModelAssets {
    const val DIR = "model"
    private var tokenizer: UnigramTokenizer? = null

    @Synchronized
    fun tokenizer(context: Context): UnigramTokenizer = tokenizer
        ?: UnigramTokenizer(context.assets.open("$DIR/vocab.tsv").bufferedReader(Charsets.UTF_8)).also { tokenizer = it }

    /** ONNX Runtime wants a file path; a model is copied out of the APK once. */
    fun copyOut(context: Context, asset: String, name: String): File {
        val file = File(context.noBackupFilesDir, name)
        val expected = context.assets.openFd("$DIR/$asset").use { it.length }
        if (!file.exists() || file.length() != expected) {
            context.assets.open("$DIR/$asset").use { input ->
                file.outputStream().use { input.copyTo(it, 1 shl 20) }
            }
        }
        return file
    }
}

/**
 * The category model on the phone: fine-tuned multilingual MiniLM with its classification layer
 * inside one int8 ONNX graph (text-model/dataset/export_category.py). Input: the chat window as
 * text; output: one probability per category. Text is used in memory only.
 *
 * The text is not lower-cased or folded as for the stage model: this model was trained on chats
 * as they are written.
 */
class OnnxCategoryModel private constructor(
    private val env: OrtEnvironment,
    private val session: OrtSession,
    private val tokenizer: UnigramTokenizer,
    private val maxTokens: Int,
) : CategoryModel {

    @Synchronized
    override fun probabilities(windowText: String): FloatArray? {
        val ids = tokenizer.encodeTail(windowText, maxTokens)
        val shape = longArrayOf(1, ids.size.toLong())
        val mask = LongArray(ids.size) { 1 }
        OnnxTensor.createTensor(env, LongBuffer.wrap(ids), shape).use { idTensor ->
            OnnxTensor.createTensor(env, LongBuffer.wrap(mask), shape).use { maskTensor ->
                session.run(mapOf("input_ids" to idTensor, "attention_mask" to maskTensor)).use { result ->
                    @Suppress("UNCHECKED_CAST")
                    return softmax((result[0].value as Array<FloatArray>)[0])
                }
            }
        }
    }

    companion object {
        const val FILE = "category.onnx"

        fun bundled(context: Context): Boolean =
            context.assets.list(ModelAssets.DIR)?.toSet()?.containsAll(listOf(FILE, "vocab.tsv")) == true

        /** Null when the model is not in the APK. Throws if it is there but broken. */
        fun loadOrNull(context: Context, maxTokens: Int): OnnxCategoryModel? {
            if (!bundled(context)) return null
            val file = ModelAssets.copyOut(context, FILE, "category_model.onnx")
            val env = OrtEnvironment.getEnvironment()
            val options = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
            return OnnxCategoryModel(env, env.createSession(file.absolutePath, options), ModelAssets.tokenizer(context), maxTokens)
        }

        fun softmax(logits: FloatArray): FloatArray {
            val max = logits.max()
            val e = FloatArray(logits.size) { exp((logits[it] - max).toDouble()).toFloat() }
            val sum = e.sum()
            return FloatArray(e.size) { e[it] / sum }
        }
    }
}
