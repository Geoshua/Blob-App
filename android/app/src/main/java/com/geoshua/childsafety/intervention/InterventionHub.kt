package com.geoshua.childsafety.intervention

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import android.util.Log
import com.geoshua.childsafety.BuildConfig
import com.geoshua.childsafety.core.MessageEvent
import com.geoshua.childsafety.core.detect.Assessment
import com.geoshua.childsafety.core.intervene.Effect
import com.geoshua.childsafety.core.intervene.Env
import com.geoshua.childsafety.core.intervene.InterventionController
import com.geoshua.childsafety.core.intervene.Offer
import com.geoshua.childsafety.core.risk.Decision
import com.geoshua.childsafety.core.risk.RiskConfig
import com.geoshua.childsafety.core.risk.RiskEngine
import com.geoshua.childsafety.core.risk.RiskState
import com.geoshua.childsafety.core.risk.RiskStore
import com.geoshua.childsafety.core.risk.Scenario
import java.io.File
import java.io.IOException

/**
 * Detection → risk engine → intervention controller → overlay (SPEC-app.md 3.3 to 3.5).
 *
 * Every scored message goes through [onAssessed]. The controller runs on the main thread and is
 * ticked every half second while a check-in waits. The overlay belongs to the accessibility
 * service; without it, a check-in waits until the service connects.
 */
object InterventionHub : CheckInOverlay.Callbacks {
    private const val TAG = "Intervention"
    private const val TICK_MS = 500L

    private val main = Handler(Looper.getMainLooper())
    private val controller = InterventionController()

    @Volatile
    private var risk: RiskEngine? = null
    private var overlay: CheckInOverlay? = null
    private var env: (() -> Env)? = null
    private var ticking = false

    /** For the debug screen: the last decision other than None. */
    @Volatile
    var lastDecision: String? = null
        private set

    @Synchronized
    fun init(context: Context) {
        if (risk != null) return
        val app = context.applicationContext
        risk = try {
            val json = app.assets.open("risk/config.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            RiskEngine(RiskConfig.fromJson(json, capsEnabled = BuildConfig.RISK_CAPS), FileRiskStore(File(app.noBackupFilesDir, "risk.json")))
        } catch (e: Exception) {
            Log.e(TAG, "risk engine could not be loaded; no check-ins", e)
            null
        }
    }

    /** Any thread. */
    fun onAssessed(event: MessageEvent, assessment: Assessment) {
        val engine = risk ?: return
        val decision = engine.onAssessment(event.contactKey, event.app, event.isGroup, assessment, System.currentTimeMillis())
        if (decision == Decision.None) return
        lastDecision = decision.toString()
        Log.i(TAG, "decision $decision (${event.app})")
        main.post { offer(event.contactKey, event.app, decision) }
    }

    /** Setup step 6 and the stage demo: shows the blob once, as a real check-in would. Main thread. */
    fun tryCheckIn(scenario: Scenario) {
        offer("test-${System.nanoTime()}", null, Decision.CheckIn(scenario))
    }

    /** Called by the accessibility service when it connects. Main thread. */
    fun attach(overlay: CheckInOverlay, env: () -> Env) {
        this.overlay = overlay.also { it.callbacks = this }
        this.env = env
        startTicking()
    }

    fun detach(overlay: CheckInOverlay) {
        if (this.overlay !== overlay) return
        overlay.hide()
        this.overlay = null
        this.env = null
        // A check-in that was open counts as dismissed (Urgent comes back once after 10 minutes).
        controller.onDismiss(System.currentTimeMillis())
    }

    val overlayAvailable: Boolean get() = overlay != null

    private fun offer(contactKey: String, app: com.geoshua.childsafety.core.AppId?, decision: Decision) {
        if (controller.onDecision(contactKey, app, decision, System.currentTimeMillis())) startTicking()
    }

    private val tick = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            // No overlay: nothing can be shown, keep waiting.
            val e = env?.let { provider -> runCatching(provider).getOrNull() } ?: Env(keyboardOpen = false, blocked = true)
            apply(controller.tick(now, e))
            if (controller.needsTicks) main.postDelayed(this, TICK_MS) else ticking = false
        }
    }

    private fun startTicking() {
        if (ticking || !controller.needsTicks) return
        ticking = true
        main.postDelayed(tick, TICK_MS)
    }

    private fun apply(effects: List<Effect>) {
        for (effect in effects) when (effect) {
            is Effect.ShowPeek -> {
                risk?.onShown(effect.offer.contactKey, System.currentTimeMillis())
                overlay?.showPeek(effect.offer)
            }
            is Effect.OpenCard -> overlay?.openCard(effect.offer)
            Effect.Hide -> overlay?.hide()
        }
        startTicking()
    }

    // --- from the overlay (main thread) -----------------------------------------------------

    override fun onOpen() = apply(controller.onOpen())

    override fun onDismiss() = apply(controller.onDismiss(System.currentTimeMillis()))

    override fun onOutcome() = controller.onOutcome()

    override fun onClose() = apply(controller.onClose(System.currentTimeMillis()))

    override fun onTrust(offer: Offer) {
        risk?.markTrusted(offer.contactKey, System.currentTimeMillis())
    }
}

/** Risk rows in app-private storage, excluded from backup. Content-free (SPEC-app.md 4). */
class FileRiskStore(file: File) : RiskStore {
    private val atomic = AtomicFile(file)

    override fun load(): RiskState = try {
        RiskState.fromJson(String(atomic.readFully(), Charsets.UTF_8))
    } catch (e: IOException) {
        RiskState()
    } catch (e: org.json.JSONException) {
        RiskState()
    }

    override fun save(state: RiskState) {
        val out = try { atomic.startWrite() } catch (e: IOException) { return }
        try {
            out.write(state.toJson().toByteArray(Charsets.UTF_8))
            atomic.finishWrite(out)
        } catch (e: IOException) {
            atomic.failWrite(out)
        }
    }
}
