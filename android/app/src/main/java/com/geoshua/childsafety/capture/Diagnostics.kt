package com.geoshua.childsafety.capture

import com.geoshua.childsafety.BuildConfig
import com.geoshua.childsafety.core.AppId
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Demo builds only: a short in-memory record of what each capture source saw and why it kept
 * or dropped it, plus the latest screen layout per app. Answers "why does app X not show up"
 * from the phone, without adb. Pilot builds record nothing.
 */
object Diagnostics {
    private const val MAX_LINES = 300
    private const val MAX_TREE_CHARS = 20_000
    private val lines = ArrayDeque<String>()
    private val trees = LinkedHashMap<AppId, String>()
    private val clock = SimpleDateFormat("HH:mm:ss", Locale.ROOT)

    val enabled: Boolean get() = BuildConfig.SHOW_CONTENT

    @Synchronized
    fun note(line: String) {
        if (!enabled) return
        // A chat screen is re-read on every change; keep one line per run of equal results.
        if (lines.lastOrNull()?.substringAfter("  ") == line) return
        lines.addLast("${clock.format(Date())}  $line")
        while (lines.size > MAX_LINES) lines.removeFirst()
    }

    @Synchronized
    fun tree(app: AppId, dump: String) {
        if (enabled) trees[app] = dump.take(MAX_TREE_CHARS)
    }

    /** [app] limits the layouts to one app; the event lines are always complete. */
    @Synchronized
    fun report(app: AppId? = null): String = buildString {
        append("== events ==\n")
        lines.forEach { append(it).append('\n') }
        for ((a, t) in trees) {
            if (app != null && a != app) continue
            append("\n== latest screen of ").append(a).append(" ==\n").append(t)
        }
    }

    @Synchronized
    fun appsWithScreens(): List<AppId> = trees.keys.toList()

    @Synchronized
    fun clear() {
        lines.clear()
        trees.clear()
    }
}
