package com.geoshua.childsafety.capture

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.graphics.Rect
import android.os.PowerManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.geoshua.childsafety.BuildConfig
import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.Box
import com.geoshua.childsafety.core.ChatScreen
import com.geoshua.childsafety.core.ScreenExtractor
import com.geoshua.childsafety.core.ScreenTracker
import com.geoshua.childsafety.core.UiNode
import com.geoshua.childsafety.core.intervene.Env
import com.geoshua.childsafety.intervention.CheckInOverlay
import com.geoshua.childsafety.intervention.InterventionHub

/**
 * Capture source 2: the text on screen while an allowlisted chat app is open. This is the
 * only route to messages the child sends, and to chats whose notifications carry no text.
 *
 * Also the host of the check-in overlay (SPEC-app.md D2): it draws the blob over any app and
 * tells the intervention controller whether the keyboard is open or the screen is locked.
 */
class ScreenReaderService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val extractor = ScreenExtractor()
    private lateinit var tracker: ScreenTracker
    private val readScreen = Runnable { readActiveWindow() }
    private var overlay: CheckInOverlay? = null

    override fun onServiceConnected() {
        CaptureHub.init(this)
        tracker = ScreenTracker(CaptureHub.keyer, includeDebugTitle = BuildConfig.SHOW_CONTENT)
        connected = true
        InterventionHub.init(this)
        overlay = CheckInOverlay(this).also { InterventionHub.attach(it, ::environment) }
        Log.i(TAG, "connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (AppId.fromPackage(event?.packageName?.toString()) == null) return
        // Chat screens fire bursts of changes; read once things have settled.
        handler.removeCallbacks(readScreen)
        handler.postDelayed(readScreen, DEBOUNCE_MS)
    }

    private fun readActiveWindow() {
        if (!::tracker.isInitialized) return
        val root = try {
            rootInActiveWindow
        } catch (e: RuntimeException) {
            null
        } ?: return
        val app = AppId.fromPackage(root.packageName?.toString()) ?: return
        try {
            val budget = intArrayOf(MAX_NODES)
            val snapshot = snapshot(root, 0, budget) ?: return
            val metrics = resources.displayMetrics
            if (Diagnostics.enabled) {
                val dump = dump(app, snapshot)
                Diagnostics.tree(app, dump)
                // logcat cuts long lines; write in chunks.
                if (CaptureHub.dumpTrees) dump.chunked(3000).forEach { Log.d(DUMP_TAG, it) }
            }
            val screen = extractor.extract(app, snapshot, metrics.widthPixels, metrics.heightPixels)
            val fresh = if (screen == null) 0
            else CaptureHub.submit(tracker.newEvents(app, screen, System.currentTimeMillis()))
            if (Diagnostics.enabled) Diagnostics.note(describe(app, snapshot, screen, fresh))
        } catch (e: RuntimeException) {
            // Nodes can go stale while we walk them; the next change triggers another read.
            Log.w(TAG, "screen read failed: ${e.javaClass.simpleName}")
        }
    }

    private fun snapshot(node: AccessibilityNodeInfo, depth: Int, budget: IntArray): UiNode? {
        if (depth > MAX_DEPTH || budget[0] <= 0) return null
        budget[0]--
        val rect = Rect().also(node::getBoundsInScreen)
        val children = ArrayList<UiNode>(node.childCount)
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (child.isVisibleToUser) snapshot(child, depth + 1, budget)?.let(children::add)
        }
        return UiNode(
            text = node.text?.toString(),
            viewId = node.viewIdResourceName,
            className = node.className?.toString(),
            bounds = Box(rect.left, rect.top, rect.right, rect.bottom),
            editable = node.isEditable,
            description = node.contentDescription?.toString(),
            children = children,
        )
    }

    /** What the screen offered and what the extractor made of it. No message text. */
    private fun describe(app: AppId, root: UiNode, screen: ChatScreen?, fresh: Int): String {
        val nodes = root.flatten()
        val inputs = nodes.count { it.editable }
        val withText = nodes.count { !it.text.isNullOrBlank() }
        val descriptionOnly = nodes.count { it.text.isNullOrBlank() && !it.description.isNullOrBlank() }
        val result = when {
            screen != null -> "chat screen, ${screen.bubbles.size} messages, $fresh new"
            inputs == 0 -> "skipped: no message input field found"
            else -> "skipped: no title found"
        }
        return "screen $app -> $result [nodes=${nodes.size} inputs=$inputs " +
            "textNodes=$withText descriptionOnlyNodes=$descriptionOnly]"
    }

    private fun dump(app: AppId, root: UiNode): String {
        val sb = StringBuilder("tree of $app\n")
        fun walk(n: UiNode, depth: Int) {
            if (n.text != null || n.viewId != null || n.editable || n.description != null) {
                sb.append("  ".repeat(depth.coerceAtMost(20)))
                    .append(n.className?.substringAfterLast('.')).append(' ')
                    .append(n.viewId?.substringAfterLast(":id/") ?: "-").append(' ')
                    .append(n.bounds.left).append(',').append(n.bounds.top).append('-')
                    .append(n.bounds.right).append(',').append(n.bounds.bottom)
                if (n.editable) sb.append(" [input]")
                n.text?.let { sb.append(" \"").append(it.take(80)).append('"') }
                n.description?.let { sb.append(" desc=\"").append(it.take(80)).append('"') }
                sb.append('\n')
            }
            n.children.forEach { walk(it, depth + 1) }
        }
        walk(root, 0)
        return sb.toString()
    }

    /** Keyboard open: do not interrupt typing, and keep out of its way. Locked or screen off: never show. */
    private fun environment(): Env {
        val keyboard = try {
            windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
                ?.let { w -> Rect().also(w::getBoundsInScreen) }
        } catch (e: RuntimeException) {
            null
        }
        val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val off = !getSystemService(PowerManager::class.java).isInteractive
        // Screen sharing and casting are not detected yet (SPEC-app.md 3.4 asks for it).
        return Env(
            keyboardOpen = keyboard != null,
            blocked = locked || off,
            keyboardTop = keyboard?.top?.takeIf { it > 0 },
        )
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        connected = false
        handler.removeCallbacks(readScreen)
        overlay?.let(InterventionHub::detach)
        overlay = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ScreenReader"
        private const val DUMP_TAG = "ScreenTree"
        private const val DEBOUNCE_MS = 400L
        private const val MAX_NODES = 2500
        private const val MAX_DEPTH = 60

        @Volatile
        var connected: Boolean = false
            private set
    }
}
