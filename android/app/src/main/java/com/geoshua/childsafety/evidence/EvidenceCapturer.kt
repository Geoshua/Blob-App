package com.geoshua.childsafety.evidence

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.evidence.CapturePace
import com.geoshua.childsafety.core.evidence.CaptureRefusal
import com.geoshua.childsafety.core.evidence.CaptureTime
import com.geoshua.childsafety.core.evidence.ChatReader
import com.geoshua.childsafety.core.evidence.EvidenceEntry
import com.geoshua.childsafety.core.evidence.EvidenceLog
import com.geoshua.childsafety.core.evidence.MaskNode
import com.geoshua.childsafety.core.evidence.MaskPlan
import com.geoshua.childsafety.core.evidence.Masking
import com.geoshua.childsafety.core.evidence.Region
import com.geoshua.childsafety.core.evidence.TimeSource
import java.util.concurrent.Executors

sealed class CaptureResult {
    /** [savedInCase] is the number of captures the case holds now. */
    data class Saved(val savedInCase: Int) : CaptureResult()
    data class Refused(val reason: CaptureRefusal) : CaptureResult()
}

/**
 * Saves one masked copy of the chat on screen (SPEC-v2.md 7, SPEC-v2.1.md 4).
 *
 * Rules this class keeps:
 *  - **Only on the child's tap.** [capture] takes exactly one screenshot per call. Nothing in
 *    this class calls it; there is no timer, no loop and no retry.
 *  - **Masked before anything else.** The mask is planned from the accessibility tree BEFORE the
 *    screenshot is taken; without a plan no screenshot is taken at all. The unmasked bitmap
 *    exists only inside [onShot] and [maskAndStore], is never returned, logged or written, and
 *    is recycled on every path. Storage only accepts a [MaskedPng].
 *  - **Fails closed.** Unknown app, unreadable tree, a screen that changed during the shot, a
 *    bitmap of an unexpected size: each one refuses the capture and stores nothing.
 *
 * Call [capture] on the main thread. The caller hides its own overlay windows first and waits
 * two frames (SPEC-v2.1.md 4.3); [onShotTaken] tells it when they may come back.
 */
class EvidenceCapturer(
    context: Context,
    private val time: TimeSource = DeviceTimeSource(context),
    private val pace: CapturePace = CapturePace(),
) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    /**
     * @param cueNames names of the cues that flagged this chat, for the log entry. Names only.
     * @param onShotTaken called on the main thread once the screen has been read, on success
     *   and on failure, so the caller can show its overlay again.
     * @param onResult called on the main thread, exactly once.
     */
    fun capture(
        service: AccessibilityService,
        cueNames: List<String> = emptyList(),
        onShotTaken: () -> Unit = {},
        onResult: (CaptureResult) -> Unit,
    ) {
        fun refuse(reason: CaptureRefusal) = onResult(CaptureResult.Refused(reason))

        if (busy) { onShotTaken(); return refuse(CaptureRefusal.BUSY) }
        val now = SystemClock.elapsedRealtime()
        // Which case the view goes into is only known once the chat has been read; a full case
        // is answered there. Here only the pace counts.
        pace.refusal(now, lastCallMs, 0)?.let { onShotTaken(); return refuse(it) }
        lastCallMs = now

        val size = screenSize(service)
        val density = service.resources.displayMetrics.density
        val before = readScreen(service)
        if (before == null) { onShotTaken(); return refuse(CaptureRefusal.NOT_A_CHAT_APP) }
        val plan = Masking.plan(before.nodes, size.width(), size.height(), density, before.complete)
        // No plan, no screenshot: the unmasked picture is never even taken.
        if (plan == null) { onShotTaken(); return refuse(CaptureRefusal.NOTHING_READABLE) }

        busy = true
        fun done(result: CaptureResult) { main.post { busy = false; onResult(result) } }

        service.takeScreenshot(Display.DEFAULT_DISPLAY, service.mainExecutor, object : AccessibilityService.TakeScreenshotCallback {
            override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                val at = time.now()
                val bitmap = softwareCopy(result)
                onShotTaken()
                if (bitmap == null) return done(CaptureResult.Refused(CaptureRefusal.SCREENSHOT_FAILED))
                onShot(service, bitmap, at, before, plan, size, density, cueNames, ::done)
            }

            override fun onFailure(errorCode: Int) {
                Log.w(TAG, "takeScreenshot failed: $errorCode")
                onShotTaken()
                done(CaptureResult.Refused(CaptureRefusal.SCREENSHOT_FAILED))
            }
        })
    }

    /** Checks that the plan still fits the picture, then hands over to the worker thread. */
    private fun onShot(
        service: AccessibilityService, bitmap: Bitmap, at: CaptureTime, before: ScreenRead, plan: MaskPlan,
        size: Rect, density: Float, cueNames: List<String>, done: (CaptureResult) -> Unit,
    ) {
        // The plan was made before the shot. If the chat scrolled or a picture arrived in
        // between, its rectangles are in the wrong place. Read the tree again; any difference
        // in what would be masked refuses the capture. The child can tap again.
        val after = readScreen(service)
        val planAfter = after?.let { Masking.plan(it.nodes, size.width(), size.height(), density, it.complete) }
        val sameScreen = after != null && after.app == before.app && planAfter == plan
        // Node bounds are in screen pixels; a bitmap of another size would be masked in the wrong places.
        val sameSize = bitmap.width == size.width() && bitmap.height == size.height()
        if (!sameScreen || !sameSize) {
            bitmap.recycle()
            return done(CaptureResult.Refused(CaptureRefusal.SCREEN_CHANGED))
        }
        worker.execute { done(maskAndStore(bitmap, at, before, plan, cueNames)) }
    }

    /**
     * Mask, encode, hash, encrypt, write. The first statement that touches the pixels is the
     * masking inside [MaskedPng.from]; the bitmap is recycled whatever happens.
     */
    private fun maskAndStore(bitmap: Bitmap, at: CaptureTime, screen: ScreenRead, plan: MaskPlan, cueNames: List<String>): CaptureResult {
        try {
            val shot = MaskedPng.from(bitmap, plan)
            val chat = ChatReader.read(screen.nodes, bitmap.width, bitmap.height)
            val draft = EvidenceEntry(
                index = 0, caseId = "",
                capturedAtUtc = EvidenceLog.utc(at.utcMillis), timeZone = at.timeZoneId, autoTime = at.autoTime,
                elapsedRealtimeMs = at.elapsedRealtimeMs, bootCount = at.bootCount,
                app = screen.app, conversationTitle = chat.title, messagesVisible = chat.messages,
                screenshotSha256 = "", textSha256 = EvidenceLog.textHash(chat.messages),
                maskedRegions = plan.masked.map { it.toList() }, keptRegions = plan.kept.map { it.toList() },
                maskPolicy = plan.policy, cueNames = cueNames, prevEntryHash = "",
            )
            // One case per chat: a view of another chat starts (or continues) that chat's own case.
            val repo = CaseRepo.forChat(app, screen.app, chat.title) ?: return CaptureResult.Refused(CaptureRefusal.CASE_FULL)
            repo.append(draft, shot) ?: return CaptureResult.Refused(CaptureRefusal.CASE_FULL)
            return CaptureResult.Saved(repo.count())
        } catch (e: Exception) {
            // The class name only: an exception message could carry chat text into the log.
            Log.w(TAG, "capture failed: ${e.javaClass.simpleName}")
            return CaptureResult.Refused(CaptureRefusal.STORAGE_FAILED)
        } finally {
            bitmap.recycle()
        }
    }

    /** A mutable copy we can mask; the hardware buffer of the screenshot is released at once. */
    private fun softwareCopy(result: AccessibilityService.ScreenshotResult): Bitmap? = try {
        val hardware = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
        val copy = hardware?.copy(Bitmap.Config.ARGB_8888, true)
        hardware?.recycle()
        copy
    } catch (e: RuntimeException) {
        null
    } finally {
        result.hardwareBuffer.close()
    }

    private class ScreenRead(val app: String, val nodes: List<MaskNode>, val complete: Boolean)

    /** The visible node tree of the chat app in front; null if it is not one of the chat apps. */
    private fun readScreen(service: AccessibilityService): ScreenRead? {
        val root = try { service.rootInActiveWindow } catch (e: RuntimeException) { null } ?: return null
        val pkg = root.packageName?.toString() ?: return null
        // Same allowlist as the detection: this app never photographs anything but a chat app.
        if (AppId.fromPackage(pkg) == null) return null
        val out = ArrayList<MaskNode>()
        var complete = true
        val rect = Rect()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (out.size >= MAX_NODES || depth > MAX_DEPTH) { complete = false; return }
            if (n.isVisibleToUser) {
                n.getBoundsInScreen(rect)
                out.add(
                    MaskNode(
                        Region(rect.left, rect.top, rect.right, rect.bottom), n.className?.toString().orEmpty(),
                        n.text?.toString(), n.contentDescription?.toString(), n.childCount,
                    )
                )
            }
            for (i in 0 until n.childCount) {
                // A child we cannot read might be a picture: fallback masking only.
                val child = n.getChild(i)
                if (child == null) complete = false else walk(child, depth + 1)
            }
        }
        try {
            walk(root, 0)
        } catch (e: RuntimeException) {
            // Nodes can go stale mid-walk. What we have may miss a picture: fallback masking only.
            complete = false
        }
        return ScreenRead(pkg, out, complete)
    }

    /** The whole display in pixels, as `takeScreenshot` delivers it and as node bounds count. */
    private fun screenSize(service: AccessibilityService): Rect =
        service.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds

    private companion object {
        const val TAG = "EvidenceCapturer"
        const val MAX_NODES = 3000
        const val MAX_DEPTH = 60

        // Shared by all instances, so two capturers cannot get around the pace or run at once.
        // Only touched on the main thread.
        var busy = false
        var lastCallMs: Long? = null

        val worker = Executors.newSingleThreadExecutor()
    }
}
