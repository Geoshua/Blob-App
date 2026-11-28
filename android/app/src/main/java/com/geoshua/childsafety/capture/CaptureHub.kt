package com.geoshua.childsafety.capture

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.geoshua.childsafety.BuildConfig
import com.geoshua.childsafety.core.ContactKeyer
import com.geoshua.childsafety.core.Deduper
import com.geoshua.childsafety.core.EventStore
import com.geoshua.childsafety.core.MessageEvent
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Single meeting point of the two capture sources. Both services submit here; the detection
 * pipeline and the debug screen listen here. Everything it holds is in memory.
 */
object CaptureHub {
    private const val TAG = "CaptureHub"

    fun interface Listener {
        /** Called on the main thread with events that passed de-duplication. */
        fun onEvents(events: List<MessageEvent>)
    }

    val store = EventStore()
    private val deduper = Deduper()
    private val listeners = CopyOnWriteArraySet<Listener>()
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    lateinit var keyer: ContactKeyer
        private set

    /** Demo builds only: log the node tree of chat screens, to write app adapters from. */
    @Volatile
    var dumpTrees: Boolean = false

    @Synchronized
    fun init() {
        if (!::keyer.isInitialized) keyer = KeystoreContactKeyer.create()
    }

    fun submit(events: List<MessageEvent>) {
        val fresh = events.filter(deduper::isNew)
        if (fresh.isEmpty()) return
        fresh.forEach(store::add)
        if (BuildConfig.SHOW_CONTENT) {
            fresh.forEach { Log.d(TAG, "${it.source} ${it.app} ${it.direction} ${it.debugTitle}: ${it.text}") }
        } else {
            Log.d(TAG, "captured ${fresh.size} message(s)")
        }
        main.post { listeners.forEach { it.onEvents(fresh) } }
    }

    fun addListener(listener: Listener) = listeners.add(listener)

    fun removeListener(listener: Listener) = listeners.remove(listener)

    /** Empties the visible buffer. What was already seen stays seen, so it is not re-captured. */
    fun clear() = store.clear()
}
