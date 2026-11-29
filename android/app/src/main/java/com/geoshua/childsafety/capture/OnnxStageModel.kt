package com.geoshua.childsafety.capture

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import com.geoshua.childsafety.core.detect.model.Preprocess
import com.geoshua.childsafety.core.detect.model.SetFitHead
import com.geoshua.childsafety.core.detect.model.StageModel
import com.geoshua.childsafety.core.detect.model.UnigramTokenizer
import java.io.File
import java.nio.LongBuffer

/**
 * First10's stage classifier on the phone: fine-tuned multilingual MiniLM as an int8 ONNX graph
 * (mean pooling inside the graph) plus a logistic-regression head. Ported from First10's
 * `OnnxStageClassifier`; the runtime contract is in text-model/stage/README.md.
 *
 * Everything stays on the phone and in memory. The model file is the only large asset; a build
 * without it (see android/README.md) simply runs on rules alone.
 */
class OnnxStageModel private constructor(
    private val env: OrtEnvironment,
    private val session: OrtSession,
    private val tokenizer: UnigramTokenizer,
    private val head: SetFitHead,
) : StageModel {

    @Synchronized
    override fun scores(text: String): FloatArray? {
        val ids = tokenizer.encode(Preprocess.normalize(text))
        val shape = longArrayOf(1, ids.size.toLong())
        val mask = LongArray(ids.size) { 1 }
        // Batch 1 without padding: the head was fitted on exactly that.
        OnnxTensor.createTensor(env, LongBuffer.wrap(ids), shape).use { idTensor ->
            OnnxTensor.createTensor(env, LongBuffer.wrap(mask), shape).use { maskTensor ->
                session.run(mapOf("input_ids" to idTensor, "attention_mask" to maskTensor)).use { result ->
                    @Suppress("UNCHECKED_CAST")
                    val embedding = (result[0].value as Array<FloatArray>)[0]
                    return head.probabilities(embedding)
                }
            }
        }
    }

    companion object {
        private const val DIR = "model"
        private val NEEDED = listOf("model.onnx", "vocab.tsv", "head.bin")

        /** Null when the model is not in the APK (rules-only build). Throws if it is there but broken. */
        fun loadOrNull(context: Context): OnnxStageModel? {
            val assets = context.assets
            val bundled = assets.list(DIR)?.toSet() ?: emptySet()
            if (!bundled.containsAll(NEEDED)) return null

            // ONNX Runtime wants a file path; the model is copied out of the APK once.
            val modelFile = File(context.noBackupFilesDir, "stage_model.onnx")
            val expected = assets.openFd("$DIR/model.onnx").use { it.length }
            if (!modelFile.exists() || modelFile.length() != expected) {
                assets.open("$DIR/model.onnx").use { input ->
                    modelFile.outputStream().use { input.copyTo(it, 1 shl 20) }
                }
            }
            val tokenizer = UnigramTokenizer(assets.open("$DIR/vocab.tsv").bufferedReader(Charsets.UTF_8))
            val head = SetFitHead(assets.open("$DIR/head.bin").use { it.readBytes() })
            val env = OrtEnvironment.getEnvironment()
            val options = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
            return OnnxStageModel(env, env.createSession(modelFile.absolutePath, options), tokenizer, head)
        }
    }
}
