package com.geoshua.childsafety.capture

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.geoshua.childsafety.BuildConfig
import com.geoshua.childsafety.core.ContactKeyer
import com.geoshua.childsafety.core.Deduper
import com.geoshua.childsafety.core.EventStore
import com.geoshua.childsafety.core.MessageEvent
import com.geoshua.childsafety.core.detect.Assessment
import com.geoshua.childsafety.core.detect.AssessedEvent
import com.geoshua.childsafety.core.detect.CueSet
import com.geoshua.childsafety.core.detect.FlagEngine
import com.geoshua.childsafety.core.detect.FlagLog
import com.geoshua.childsafety.core.detect.Thresholds
import com.geoshua.childsafety.core.detect.model.CategoryConfig
import com.geoshua.childsafety.core.detect.model.CategoryModel
import com.geoshua.childsafety.core.detect.model.FusionConfig
import com.geoshua.childsafety.core.detect.model.FusionMode
import com.geoshua.childsafety.core.detect.model.StageLabel
import com.geoshua.childsafety.core.detect.model.StageModel
import com.geoshua.childsafety.intervention.InterventionHub
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Single meeting point of the two capture sources. Both services submit here. Each new message
 * is scored, stored with its verdict, counted, and announced; a flagged one also raises a
 * notification. Every scored message then goes to [InterventionHub], which decides whether to
 * check in with the child. Everything this hub holds is in memory.
 */
object CaptureHub {
    private const val TAG = "CaptureHub"

    fun interface Listener {
        /** Called on the main thread with messages that passed de-duplication. */
        fun onEvents(events: List<AssessedEvent>)
    }

    val store = EventStore()
    val flagLog = FlagLog()
    private val deduper = Deduper()
    private val listeners = CopyOnWriteArraySet<Listener>()
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    lateinit var keyer: ContactKeyer
        private set

    @Volatile
    private var engine: FlagEngine? = null

    @Volatile
    private var notifier: FlagNotifier? = null

    /** False if the cue lists could not be loaded; messages are then captured but not scored. */
    val detectorReady: Boolean get() = engine != null

    /**
     * The stage model runs for several milliseconds per message, so with it the scoring moves to
     * one background thread. Its queue is short: under a flood the oldest waiting batch is dropped
     * rather than letting messages pile up (SPEC-v2.1.md 1.7).
     */
    private val modelWorker = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS, ArrayBlockingQueue(50), ThreadPoolExecutor.DiscardOldestPolicy(),
    )

    @Volatile
    private var modelBundled = false

    @Volatile
    private var categoryBundled = false

    /** For the status and debug screens: what the two models are doing. */
    val modelStatus: String
        get() {
            val e = engine
            val stage = when {
                e == null -> return "no detector"
                !modelBundled -> "rules only (model not in this build)"
                e.modelFailed -> "rules only (model failed)"
                e.modelMode == FusionMode.ON -> "rules + model"
                e.modelMode == FusionMode.SHADOW -> "rules decide, model in shadow mode"
                else -> "rules only (model switched off)"
            }
            val category = when {
                !categoryBundled -> "category model not in this build"
                e.categoryFailed -> "category model failed"
                e.categoryMode == FusionMode.ON -> "category model can flag"
                e.categoryMode == FusionMode.SHADOW -> "category model in shadow mode"
                else -> "category model switched off"
            }
            return "$stage; $category"
        }

    /** Why the detector is off, or which patterns were left out. Null when all is well. */
    @Volatile
    var detectorProblem: String? = null
        private set

    /** Demo builds only: log the node tree of chat screens, to write app adapters from. */
    @Volatile
    var dumpTrees: Boolean = false

    @Synchronized
    fun init(context: Context) {
        val app = context.applicationContext
        if (!::keyer.isInitialized) keyer = KeystoreContactKeyer.create()
        if (notifier == null) notifier = FlagNotifier(app)
        if (engine == null) {
            engine = try {
                val cues = CueSet.fromJson(readAsset(app, "detector/cues.json"))
                if (cues.rejected.isNotEmpty()) {
                    detectorProblem = "${cues.rejected.size} cue patterns left out: " +
                        cues.rejected.take(3).joinToString("; ")
                    Log.e(TAG, "cue patterns rejected: ${cues.rejected}")
                }
                val fusion = try {
                    FusionConfig.fromJson(readAsset(app, "detector/fusion.json"))
                } catch (e: Exception) {
                    Log.w(TAG, "fusion config unreadable; rules only", e)
                    FusionConfig.OFF
                }
                val category = try {
                    CategoryConfig.fromJson(readAsset(app, "detector/category.json"), demo = BuildConfig.SHOW_CONTENT)
                } catch (e: Exception) {
                    Log.w(TAG, "category config unreadable; category model off", e)
                    CategoryConfig.OFF
                }
                modelBundled = app.assets.list("model")?.contains("model.onnx") == true
                categoryBundled = OnnxCategoryModel.bundled(app)
                FlagEngine(
                    cues,
                    Thresholds.fromJson(readAsset(app, "detector/thresholds.json")),
                    stageModel = if (modelBundled && fusion.mode != FusionMode.OFF) lazyModel(app) else null,
                    fusion = fusion,
                    categoryModel = if (categoryBundled && category.mode != FusionMode.OFF) lazyCategoryModel(app, category.maxTokens) else null,
                    category = category,
                )
            } catch (e: Exception) {
                Log.e(TAG, "detector could not be loaded; messages will not be scored", e)
                detectorProblem = "${e.javaClass.simpleName}: ${e.message?.take(200)}"
                null
            }
        }
    }

    private fun readAsset(context: Context, path: String): String =
        context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }

    /**
     * Loads the model on first use, on the scoring thread: copying it out of the APK and opening
     * it takes seconds. A failure here or later makes [FlagEngine] fall back to rules alone.
     */
    private fun lazyModel(app: Context): StageModel {
        val loaded by lazy { OnnxStageModel.loadOrNull(app) }
        return StageModel { text -> loaded?.scores(text) }
    }

    private fun lazyCategoryModel(app: Context, maxTokens: Int): CategoryModel {
        val loaded by lazy { OnnxCategoryModel.loadOrNull(app, maxTokens) }
        return CategoryModel { text -> loaded?.probabilities(text) }
    }

    /** Returns how many of [events] were new. With a model they are scored on its thread. */
    fun submit(events: List<MessageEvent>): Int {
        val fresh = events.filter(deduper::isNew)
        if (fresh.isEmpty()) return 0
        val detector = engine
        val models = detector != null && (detector.modelMode != FusionMode.OFF || detector.categoryMode != FusionMode.OFF)
        if (models) modelWorker.execute { process(fresh) }
        else process(fresh)
        return fresh.size
    }

    private fun process(fresh: List<MessageEvent>) {
        val detector = engine
        val assessed = fresh.map { AssessedEvent(it, detector?.assess(it) ?: Assessment.NOT_SCORED) }
        for (item in assessed) {
            store.add(item)
            val flag = flagLog.record(item)
            if (flag != null) notifier?.notifyFlag(flag, flagLog.flaggedCount)
            InterventionHub.onAssessed(item.event, item.assessment)
            log(item)
        }
        main.post { listeners.forEach { it.onEvents(assessed) } }
    }

    private fun log(item: AssessedEvent) {
        val e = item.event
        val a = item.assessment
        val verdict = when {
            !a.scored -> "not scored"
            a.flagged -> "FLAGGED ${a.type?.key} ${"%.2f".format(a.confidence)} ${a.cues}"
            else -> "ok ${"%.2f".format(a.confidence)} ${a.cues}"
        } + (modelLine(a)?.let { " | $it" } ?: "")
        // Message text and names reach logcat in demo builds only.
        if (BuildConfig.SHOW_CONTENT) {
            Log.d(TAG, "${e.source} ${e.app} ${e.direction} ${e.debugTitle}: ${e.text} -> $verdict")
        } else {
            Log.d(TAG, "${e.source} ${e.app} ${e.direction} -> $verdict")
        }
    }

    /**
     * The models' opinion on a message, for the debug screen and logcat: stage labels at 0.15 or
     * more, and the category model's reading of the chat so far.
     */
    fun modelLine(a: Assessment): String? {
        val stage = a.modelScores?.let { p ->
            val shown = StageLabel.entries
                .filter { it != StageLabel.NEUTRAL && p[it.ordinal] >= 0.15f }
                .joinToString(", ") { "${it.name.lowercase()} ${"%.2f".format(p[it.ordinal])}" }
            "model: " + shown.ifEmpty { "nothing" }
        }
        val category = a.category?.let { c ->
            val mark = if (a.flaggedByModel) ", flagged by it" else if (c.alert) ", alert" else ""
            "chat: ${c.category} ${"%.2f".format(c.threatShare)}$mark"
        }
        return listOfNotNull(stage, category).joinToString(" | ").ifEmpty { null }
    }

    fun addListener(listener: Listener) = listeners.add(listener)

    fun removeListener(listener: Listener) = listeners.remove(listener)

    /**
     * Empties the visible list and the counters. What was already seen stays seen, so it is not
     * captured again, and each chat keeps its recent cues.
     */
    fun clear() {
        store.clear()
        flagLog.clear()
    }
}
