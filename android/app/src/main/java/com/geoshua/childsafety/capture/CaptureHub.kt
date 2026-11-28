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
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Single meeting point of the two capture sources. Both services submit here. Each new message
 * is scored, stored with its verdict, counted, and announced; a flagged one also raises a
 * notification. Everything it holds is in memory.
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
                FlagEngine(cues, Thresholds.fromJson(readAsset(app, "detector/thresholds.json")))
            } catch (e: Exception) {
                Log.e(TAG, "detector could not be loaded; messages will not be scored", e)
                detectorProblem = "${e.javaClass.simpleName}: ${e.message?.take(200)}"
                null
            }
        }
    }

    private fun readAsset(context: Context, path: String): String =
        context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }

    /** Returns how many of [events] were new. */
    fun submit(events: List<MessageEvent>): Int {
        val fresh = events.filter(deduper::isNew)
        if (fresh.isEmpty()) return 0
        val detector = engine
        val assessed = fresh.map { AssessedEvent(it, detector?.assess(it) ?: Assessment.NOT_SCORED) }
        for (item in assessed) {
            store.add(item)
            val flag = flagLog.record(item)
            if (flag != null) notifier?.notifyFlag(flag, flagLog.flaggedCount)
            log(item)
        }
        main.post { listeners.forEach { it.onEvents(assessed) } }
        return fresh.size
    }

    private fun log(item: AssessedEvent) {
        val e = item.event
        val a = item.assessment
        val verdict = when {
            !a.scored -> "not scored"
            a.flagged -> "FLAGGED ${a.type?.key} ${"%.2f".format(a.confidence)} ${a.cues}"
            else -> "ok ${"%.2f".format(a.confidence)} ${a.cues}"
        }
        // Message text and names reach logcat in demo builds only.
        if (BuildConfig.SHOW_CONTENT) {
            Log.d(TAG, "${e.source} ${e.app} ${e.direction} ${e.debugTitle}: ${e.text} -> $verdict")
        } else {
            Log.d(TAG, "${e.source} ${e.app} ${e.direction} -> $verdict")
        }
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
