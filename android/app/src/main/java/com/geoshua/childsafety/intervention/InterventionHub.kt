package com.geoshua.childsafety.intervention

import android.view.accessibility.AccessibilityWindowInfo
import com.geoshua.childsafety.core.Source
import com.geoshua.childsafety.core.guide.GuideOrder
import com.geoshua.childsafety.core.intervene.BlobMenu
import com.geoshua.childsafety.core.intervene.BlobMenuItem
import com.geoshua.childsafety.ui.HelpActivity
import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.content.Intent
import android.view.Choreographer
import com.geoshua.childsafety.core.evidence.CaptureRefusal
import com.geoshua.childsafety.evidence.CaptureResult
import com.geoshua.childsafety.evidence.CaseRepo
import com.geoshua.childsafety.evidence.EvidenceCapturer
import com.geoshua.childsafety.ui.EvidenceReportActivity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import android.util.Log
import com.geoshua.childsafety.BuildConfig
import com.geoshua.childsafety.R
import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.MessageEvent
import com.geoshua.childsafety.capture.PrefsTrustStore
import com.geoshua.childsafety.core.detect.Assessment
import com.geoshua.childsafety.core.detect.ThreatType
import com.geoshua.childsafety.core.trust.ContactGate
import com.geoshua.childsafety.core.trust.Familiarity
import com.geoshua.childsafety.core.trust.QuietPeriod
import com.geoshua.childsafety.core.guide.ActionKind
import com.geoshua.childsafety.core.guide.GuideAction
import com.geoshua.childsafety.core.handoff.Payload
import com.geoshua.childsafety.core.intervene.CheckInSession
import com.geoshua.childsafety.core.intervene.Effect
import com.geoshua.childsafety.core.intervene.Env
import com.geoshua.childsafety.core.intervene.InterventionController
import com.geoshua.childsafety.core.intervene.Offer
import com.geoshua.childsafety.core.intervene.OpenerAnswer
import com.geoshua.childsafety.core.intervene.Phase
import com.geoshua.childsafety.core.intervene.Screen
import com.geoshua.childsafety.core.intervene.Timings
import com.geoshua.childsafety.core.intervene.VoiceScript
import com.geoshua.childsafety.core.risk.Decision
import com.geoshua.childsafety.core.risk.RiskConfig
import com.geoshua.childsafety.core.risk.RiskEngine
import com.geoshua.childsafety.core.risk.RiskState
import com.geoshua.childsafety.core.risk.RiskStore
import com.geoshua.childsafety.core.risk.Scenario
import com.geoshua.childsafety.ui.BuddySettings
import java.io.File
import java.io.IOException

/**
 * Detection → risk engine → intervention controller → blob and dialog (SPEC-v2.md 2).
 *
 * Every scored message goes through [onAssessed]. Everything else runs on the main thread:
 * the controller decides what is on screen, the [CheckInSession] which dialog screen it is, the
 * overlay draws it, and the voice player reads it. The overlay belongs to the accessibility
 * service; without it, a check-in waits until the service connects.
 */
object InterventionHub : CheckInOverlay.Callbacks {
    private const val TAG = "Intervention"
    private const val TICK_MS = 500L
    private const val CAPTURE_AWAY_MS = 60_000L

    private val main = Handler(Looper.getMainLooper())
    // Demo builds have the caps off, so a dismissed contact is quiet for seconds, not a day.
    private val controller = InterventionController(if (BuildConfig.RISK_CAPS) Timings() else Timings.DEMO)

    @Volatile
    private var risk: RiskEngine? = null
    private var app: Context? = null
    private var voice: VoicePlayer? = null
    private var overlay: CheckInOverlay? = null
    private var env: (() -> Env)? = null
    private var ticking = false

    /** The check-in on screen: its questions, answers and guide position. Memory only. */
    private var session: CheckInSession? = null

    /** The child tapped "Save the chat": the capture bar is up instead of the dialog (SPEC-v2.1.md 4.3). */
    private var capturing = false

    /** Something on screen is not saved yet: the Save button stands out. Capture mode only. */
    private var unsaved = true

    /** At least one view was saved since capture mode opened. */
    private var savedThisTime = false

    /** Views saved in this save session: the bar's count starts at 0 every time it opens. */
    private var sessionViews = 0

    /** Capture mode: since when no chat app has been in front; it ends itself after [CAPTURE_AWAY_MS]. */
    private var captureAwaySince: Long? = null

    /** The blob was called only to save the chat, with no conversation behind it: it leaves again after "Done". */
    private var captureOnly = false

    /** The dialog is to open on the capture bar instead of the conversation's current screen. */
    private var captureFirst = false

    /**
     * The conversation the floating blob is holding, if any. The app's home screen hands its own
     * conversation over when the child leaves for the chat app, and picks it up again from here,
     * so both show the same place in the same conversation (SPEC-v2.1.md 9.6). Main thread.
     */
    val conversation: CheckInSession? get() = session

    /** The blob's menu is up instead of the session's screen (SPEC-v2.1.md 7). */
    private var menuShowing = false

    /**
     * The familiarity layer (SPEC-app.md 3.9): what the child said about a contact, and for how
     * long the blob stays quiet about it. Null only before [init]; check-ins then show as before.
     */
    @Volatile
    var gate: ContactGate? = null
        private set

    /** Where the "Do you know this person?" question stands, while it is on screen. */
    private enum class Asking { KNOWN, PERIOD }

    private var asking: Asking? = null

    /** Check-ins not shown because the child asked for quiet about that contact. For the debug screen. */
    @Volatile
    var silencedCount: Int = 0
        private set

    /**
     * How many of this app's own screens are showing. While one is, the floating blob never
     * appears (SPEC-v2.1.md 9.5): inside the app the buddy is the one on the home screen. A
     * check-in that is due waits until the child has left the app.
     */
    private var ownScreens = 0
    private val appInFront: Boolean get() = ownScreens > 0

    private val ownScreenWatcher = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            ownScreens++
            overlay?.setHidden(true)
        }

        override fun onActivityStopped(activity: Activity) {
            ownScreens = (ownScreens - 1).coerceAtLeast(0)
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    /** The evidence report page is in front: the overlay blob steps aside (SPEC-v2.1.md 3). */
    private var reportInFront = false

    private val reportHost = object : EvidenceReportActivity.Host {
        override fun onReportShown() {
            reportInFront = true
            overlay?.setHidden(true)
        }

        override fun onReportHidden() {
            reportInFront = false
        }

        override fun onReportDone(wantsSupport: Boolean) {
            reportInFront = false
            // "Want to talk to someone now?" answered with yes: the guide continues at the support step.
            if (wantsSupport && session?.act(GuideAction(ActionKind.JUMP, "", to = "support")) == null && session != null) {
                apply(controller.onOpen())
            }
        }
    }

    /** For the debug screen: the last decision other than None. */
    @Volatile
    var lastDecision: String? = null
        private set

    @Synchronized
    fun init(context: Context) {
        if (app != null) return
        val application = context.applicationContext
        app = application
        (application as? Application)?.registerActivityLifecycleCallbacks(ownScreenWatcher)
        gate = ContactGate(PrefsTrustStore(application))
        risk = try {
            val json = application.assets.open("risk/config.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            RiskEngine(
                RiskConfig.fromJson(json, capsEnabled = BuildConfig.RISK_CAPS),
                FileRiskStore(File(application.noBackupFilesDir, "risk.json")),
            )
        } catch (e: Exception) {
            Log.e(TAG, "risk engine could not be loaded; no check-ins", e)
            null
        }
    }

    /** Any thread. */
    fun onAssessed(event: MessageEvent, assessment: Assessment) {
        if (capturing && event.source == Source.SCREEN) main.post { onChatMoved() }
        val engine = risk ?: return
        val decision = engine.onAssessment(event.contactKey, event.app, event.isGroup, assessment, System.currentTimeMillis())
        if (decision == Decision.None) return
        // The child said they know this contact and the messages are okay. Urgent, sextortion,
        // blackmail and strong grooming get through anyway: a known person can be the danger.
        val g = gate
        if (g != null) {
            val hard = decision is Decision.Urgent ||
                (assessment.flagged && !assessment.flaggedByModel &&
                    (assessment.type == ThreatType.SEXTORTION || assessment.type == ThreatType.BLACKMAIL))
            val strong = g.isStrongGrooming(assessment.type, assessment.flagged, assessment.confidence)
            if (!g.allowsCheckIn(event.contactKey, hard, strong)) {
                silencedCount++
                Log.i(TAG, "not shown: ${decision.javaClass.simpleName} (the child asked for quiet about this contact)")
                return
            }
        }
        lastDecision = decision.toString()
        Log.i(TAG, "decision $decision (${event.app})")
        val cues = assessment.windowCues + assessment.cues
        main.post { offer(event.contactKey, event.app, decision, cues) }
    }

    /** Capture mode: the chat on screen showed something new (also after scrolling): Save stands out again. */
    private fun onChatMoved() {
        val context = app ?: return
        if (!capturing || unsaved) return
        unsaved = true
        overlay?.showCapture(sessionViews, note = null, unsaved = true)
    }

    /** The chat app the check-in is about (or any covered chat app) is the app in front. */
    private fun chatInFront(offer: Offer?): Boolean {
        val service = overlay?.context as? AccessibilityService ?: return false
        // Not rootInActiveWindow: while the dialog is open, the active window is the dialog itself.
        val pkg = try {
            service.windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                .maxByOrNull { it.layer }?.root?.packageName?.toString()
        } catch (e: RuntimeException) {
            null
        } ?: return false
        return pkg in (offer?.app?.packages ?: AppId.entries.flatMap { it.packages })
    }

    /** Setup step 6 and the stage demo: a check-in as a real one would look. Main thread. */
    fun tryCheckIn(scenario: Scenario, urgent: Boolean) {
        val decision = if (urgent) Decision.Urgent(scenario) else Decision.CheckIn(scenario)
        offer("test-${System.nanoTime()}", null, decision, if (urgent) setOf("deadline") else emptySet())
    }

    /**
     * The child tapped the buddy on the app's home screen: the conversation opens straight away,
     * without the peek. Main thread. False if the blob cannot be drawn (screen reading is off).
     */
    fun talkNow(scenario: Scenario): Boolean {
        if (overlay == null) return false
        apply(controller.openNow("asked-${System.nanoTime()}", scenario))
        return true
    }

    /**
     * "Save the chat" tapped in the app's own conversation with the buddy (SPEC-v2.1.md 9.1):
     * saving needs the chat app in front, so the blob goes along as the small "Save this view"
     * bar and leaves again after "Done". Main thread. False if the blob cannot be drawn.
     */
    fun captureFromApp(shared: CheckInSession?): Boolean {
        if (overlay == null) return false
        if (controller.phase == Phase.OPEN && capturing) return true
        if (controller.offer == null) {
            // The floating blob carries on the very conversation the child was having in the app:
            // after "Done" it shows the next step over the chat, not a fresh start.
            session = shared
            captureOnly = shared == null
        }
        captureFirst = true
        val effects = controller.openNow("capture-${System.nanoTime()}", Scenario.UNSURE)
        if (effects.isEmpty()) {
            captureFirst = false
            startCapture()
        } else apply(effects)
        return true
    }

    /**
     * The app's home screen ended [shared] ("Not now", or it ran to its end): if the floating
     * blob is holding that same conversation, it goes too. Main thread.
     */
    fun release(shared: CheckInSession?) {
        if (shared != null && session === shared) apply(controller.onDismiss(System.currentTimeMillis()))
    }

    /** Called by the accessibility service when it connects. Main thread. */
    fun attach(overlay: CheckInOverlay, env: () -> Env) {
        this.overlay = overlay.also { it.callbacks = this }
        this.env = env
        if (voice == null) voice = VoicePlayer(overlay.context)
        EvidenceReportActivity.host = reportHost
        // Connected while the app itself is open: nothing may float over it (SPEC-v2.1.md 9.5).
        overlay.setHidden(appInFront)
        startTicking()
    }

    fun detach(overlay: CheckInOverlay) {
        if (this.overlay !== overlay) return
        voice?.stop()
        overlay.hide()
        this.overlay = null
        this.env = null
        // A check-in that was on screen counts as dismissed (Urgent comes back once after 10 minutes).
        controller.onDismiss(System.currentTimeMillis())
        session = null
    }

    val overlayAvailable: Boolean get() = overlay != null

    private fun offer(contactKey: String, app: AppId?, decision: Decision, cues: Set<String>) {
        if (controller.onDecision(contactKey, app, decision, System.currentTimeMillis(), cues)) startTicking()
        else Log.i(TAG, "not shown: ${decision.javaClass.simpleName} while ${controller.phase} (snoozed, or a check-in is already open)")
    }

    private val tick = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            // No overlay: nothing can be shown, keep waiting.
            val seen = env?.let { provider -> runCatching(provider).getOrNull() } ?: Env(keyboardOpen = false, blocked = true)
            // This app's own screen in front counts like a locked screen: nothing new is shown, nothing is forgotten.
            val e = if (appInFront) seen.copy(blocked = true) else seen
            apply(controller.tick(now, e))
            if (capturing) {
                // Capture mode ends by itself once the child has been away from the chat for a minute.
                if (chatInFront(controller.offer)) captureAwaySince = null
                else if (captureAwaySince == null) captureAwaySince = now
                else if (now - captureAwaySince!! > CAPTURE_AWAY_MS) apply(controller.onPutAway())
            }
            if (controller.shown) {
                if (e.blocked) voice?.stop()
                overlay?.setHidden(e.blocked || reportInFront)
                overlay?.setKeyboardTop(e.keyboardTop)
            }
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
                session = null
                asking = null
                // A peek that only got louder is still the same check-in for the caps.
                if (effect.first) risk?.onShown(effect.offer.contactKey, System.currentTimeMillis())
                overlay?.showPeek(effect.offer.quiet)
            }
            is Effect.OpenDialog -> {
                if (session == null) session = newSession(effect.offer)
                if (captureOnly || captureFirst) {
                    captureFirst = false
                    startCapture()
                } else render(autoPlay = true)
            }
            Effect.PutAway -> {
                capturing = false
                menuShowing = false
                voice?.stop()
                overlay?.putAway()
            }
            Effect.Hide -> {
                capturing = false
                menuShowing = false
                captureOnly = false
                captureFirst = false
                voice?.stop()
                overlay?.hide()
                session = null // answers and flags are gone with it
                asking = null
            }
        }
        startTicking()
    }

    private fun newSession(offer: Offer): CheckInSession? {
        val context = app ?: return null
        val language = HandOff.language(context)
        return try {
            CheckInSession(
                tree = Content.tree(context, offer.scenario, language),
                guide = Content.guide(context, offer.scenario, language),
                openers = Content.openers(context, language),
                scenarioKey = Content.fileFor(offer.scenario),
                urgent = offer.urgent,
                cues = offer.cues,
                chatOnScreen = { chatInFront(offer) },
            )
        } catch (e: Exception) {
            Log.e(TAG, "check-in content could not be loaded", e)
            null
        }
    }

    /** Draws the session's current screen and, where it is safe, starts reading it. */
    private fun render(autoPlay: Boolean) {
        capturing = false
        val context = app ?: return
        val s = session
        if (s == null) {
            apply(controller.onDismiss(System.currentTimeMillis()))
            return
        }
        val lang = HandOff.language(context).key
        val v = voice
        v?.stop()
        if (menuShowing) {
            overlay?.showMenu(BlobMenu.items(inGuide = s.inGuide))
            return
        }
        asking?.let {
            showAsking(context, it)
            return
        }
        // Per screen, not per language: a screen without a recorded line gets no speaker button.
        val hasVoice = v?.hasClip(lang, VoiceScript.forScreen(s.screen)) == true
        val play = autoPlay && hasVoice && v?.shouldAutoPlay(lang) == true
        overlay?.showScreen(s.screen, supportedActions(), voice = hasVoice, speaking = play)
        if (play) speak(s.screen, lang)
    }

    private fun speak(screen: Screen, lang: String) {
        voice?.play(lang, VoiceScript.forScreen(screen)) { overlay?.setSpeaking(false) }
        overlay?.setSpeaking(voice?.playing == true)
    }

    private fun supportedActions(): Set<ActionKind> = buildSet {
        add(ActionKind.EVIDENCE) // "Save the chat": only ever started by this button (SPEC-v2.1.md 4.1)
        addAll(listOf(ActionKind.NEXT, ActionKind.JUMP, ActionKind.DONE, ActionKind.CALL, ActionKind.OPEN_CHAT_APP, ActionKind.TAKE_IT_DOWN, ActionKind.REPORT))
        addAll(listOf(ActionKind.TOPIC, ActionKind.COMPACT)) // side topics and "just the steps" (SPEC-v2.1.md 2)
        if (HandOff.helpPageAvailable) add(ActionKind.HAND_OFF)
    }

    // --- from the overlay (main thread) -----------------------------------------------------

    /** The blob is the on/off switch of its dialog. */
    override fun onBlobTap() {
        apply(if (controller.phase == Phase.OPEN) controller.onPutAway() else controller.onOpen())
    }

    override fun onDragStart() = apply(controller.onPutAway())

    override fun onNotNow() = apply(controller.onDismiss(System.currentTimeMillis()))

    override fun onOpener(answer: OpenerAnswer) {
        session?.answerOpener(answer)
        render(autoPlay = true)
    }

    override fun onAnswer(index: Int) {
        session?.answer(index)
        render(autoPlay = true)
    }

    /** Back one screen; on the first screen, back puts the dialog away. */
    override fun onBack() {
        if (menuShowing) {
            menuShowing = false
            render(autoPlay = false)
            return
        }
        if (asking != null) {
            // From "for how long" back to the question; from the question back to the ending.
            asking = if (asking == Asking.PERIOD) Asking.KNOWN else null
            render(autoPlay = false)
            return
        }
        if (session?.back() == true) render(autoPlay = true) else apply(controller.onPutAway())
    }

    override fun onStartGuide() {
        session?.startGuide()
        render(autoPlay = true)
    }

    override fun onAction(action: GuideAction) {
        val context = app ?: return
        val s = session ?: return
        val external = s.act(action)
        if (external == null) {
            render(autoPlay = true)
            return
        }
        val offer = controller.offer
        val opened = when (external.kind) {
            ActionKind.CALL -> HandOff.dial(context, external.number.orEmpty())
            ActionKind.OPEN_CHAT_APP -> HandOff.openChatApp(context, offer?.app?.packages ?: AppId.entries.flatMap { it.packages })
            ActionKind.TAKE_IT_DOWN -> HandOff.openTakeItDown(context, HandOff.language(context))
            ActionKind.EVIDENCE -> {
                startCapture()
                return
            }
            // With a saved chat the report is filled from it; without one the child types it.
            ActionKind.REPORT -> openEvidenceReport(context, offer) || HandOff.openReport(context, offer?.scenario, offer?.app)
            ActionKind.HAND_OFF -> offer != null && HandOff.openHelpPage(
                context,
                Payload(
                    scenario = offer.scenario, flags = s.flags, language = HandOff.language(context),
                    region = BuddySettings.load(context).region, platform = offer.app,
                ),
            )
            else -> false
        }
        // The other app is now in front: get the dialog out of its way, keep the blob to come back.
        if (opened) apply(controller.onPutAway())
    }

    // --- evidence (SPEC-v2.1.md 4) --------------------------------------------------------------

    private fun savedViews(context: Context): Int = try {
        CaseRepo.get(context).count()
    } catch (e: Exception) {
        Log.w(TAG, "evidence case unreadable: ${e.javaClass.simpleName}")
        0
    }

    /** The dialog makes room for the chat; nothing is saved until the child taps "Save this view". */
    private fun startCapture() {
        val context = app ?: return
        voice?.stop()
        capturing = true
        unsaved = true
        savedThisTime = false
        sessionViews = 0
        captureAwaySince = null
        // A new save session is a case of its own (SPEC-v2.1.md 11.2); it is created with its first view.
        CaseRepo.startSession()
        overlay?.showCapture(0, note = null, unsaved = true)
    }

    /** One tap, one masked copy of the chat on screen. The blob and the bar are not in it. */
    override fun onCaptureSave() {
        val context = app ?: return
        val o = overlay ?: return
        val service = o.context as? AccessibilityService ?: return
        if (!capturing) return
        o.hideForShot()
        // Two frames, so the windows are really gone from the screen before the picture is taken.
        val frames = Choreographer.getInstance()
        frames.postFrameCallback {
            frames.postFrameCallback {
                EvidenceCapturer(context).capture(
                    service,
                    cueNames = controller.offer?.cues?.sorted() ?: emptyList(),
                    onShotTaken = { overlay?.showAfterShot() },
                ) { result ->
                    if (!capturing) return@capture
                    val text = BuddySettings.localized(context)
                    if (result is CaptureResult.Saved) {
                        unsaved = false
                        savedThisTime = true
                        sessionViews++
                    }
                    val note = when (result) {
                        is CaptureResult.Saved -> null
                        is CaptureResult.Refused -> when (result.reason) {
                            CaptureRefusal.TOO_SOON, CaptureRefusal.BUSY -> null
                            CaptureRefusal.CASE_FULL -> text.getString(R.string.capture_full)
                            CaptureRefusal.NOT_A_CHAT_APP -> text.getString(R.string.capture_open_chat)
                            else -> text.getString(R.string.capture_retry)
                        }
                    }
                    overlay?.showCapture(sessionViews, note, unsaved)
                }
            }
        }
    }

    /** "Done": back to where the child was; from the guide's own step, one step further. */
    override fun onCaptureDone() {
        if (!capturing) return
        capturing = false
        if (captureOnly) {
            // Called from the app's own chat just for this: the blob leaves, the chat in the app goes on.
            apply(controller.onClose(System.currentTimeMillis()))
            return
        }
        val s = session
        val step = (s?.screen as? Screen.Step)?.step?.id
        if (s != null && (step == "evidence" || step == GuideOrder.SAVE_FIRST)) {
            if (savedThisTime) s.evidenceSaved()
            s.act(GuideAction(ActionKind.NEXT, ""))
        }
        render(autoPlay = true)
    }

    /** A touch outside the open dialog minimises the blob (SPEC-v2.1.md 9.2). The capture bar stays: the child is scrolling the chat. */
    override fun onOutsideTap() {
        if (controller.phase == Phase.OPEN && !capturing) apply(controller.onPutAway())
    }

    // --- the blob's menu (SPEC-v2.1.md 7) ---------------------------------------------------------

    /** The "more" button, or a long press on the blob: open the dialog with the menu in it. */
    override fun onMenu() {
        if (controller.offer == null) return
        voice?.stop()
        capturing = false
        menuShowing = true
        if (controller.phase == Phase.OPEN) render(autoPlay = false) else apply(controller.onOpen())
    }

    override fun onMenuItem(item: BlobMenuItem) {
        val context = app ?: return
        if (!menuShowing) return
        menuShowing = false
        val offer = controller.offer
        val opened = when (item) {
            BlobMenuItem.GUIDE -> {
                session?.showGuide()
                render(autoPlay = true)
                return
            }
            BlobMenuItem.SAVE -> {
                startCapture()
                return
            }
            BlobMenuItem.REPORT -> openEvidenceReport(context, offer) || HandOff.openReport(context, offer?.scenario, offer?.app)
            BlobMenuItem.TAKE_IT_DOWN -> HandOff.openTakeItDown(context, HandOff.language(context))
            BlobMenuItem.HELP -> try {
                context.startActivity(Intent(context, HelpActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (e: android.content.ActivityNotFoundException) {
                false
            }
            BlobMenuItem.CALL_HELPLINE, BlobMenuItem.CALL_EMERGENCY -> HandOff.dial(context, BlobMenu.number(item).orEmpty())
        }
        // Another screen is in front now: the dialog gets out of its way, the blob stays to come back.
        if (opened) apply(controller.onPutAway()) else render(autoPlay = false)
    }

    /** False if there is no saved chat to build the report from (or the page could not open). */
    private fun openEvidenceReport(context: Context, offer: Offer?): Boolean {
        if (savedViews(context) == 0) return false
        val pictures = offer?.scenario in setOf(Scenario.SEXTORTION, Scenario.IMAGE_PRESSURE, Scenario.UNWANTED_IMAGE)
        return try {
            context.startActivity(
                Intent(context, EvidenceReportActivity::class.java)
                    .putExtra(EvidenceReportActivity.EXTRA_APP_PACKAGE, offer?.app?.packages?.firstOrNull())
                    .putExtra(EvidenceReportActivity.EXTRA_THREAT, if (pictures) "PICTURES" else "HARM")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        } catch (e: android.content.ActivityNotFoundException) {
            false
        }
    }

    /**
     * "I know this person" on the all-okay ending opens the familiarity question. It replaces the
     * former fixed "someone I trust, quiet for 7 days": the child says how it is, and for how long.
     */
    override fun onTrust() {
        voice?.stop()
        asking = Asking.KNOWN
        render(autoPlay = false)
    }

    private fun showAsking(context: Context, step: Asking) {
        val text = BuddySettings.localized(context)
        when (step) {
            Asking.KNOWN -> overlay?.showChoices(
                text.getString(R.string.familiar_ask),
                listOf(R.string.familiar_known_ok, R.string.familiar_known_not_ok, R.string.familiar_unknown).map(text::getString),
            )
            Asking.PERIOD -> overlay?.showChoices(
                text.getString(R.string.familiar_period_ask),
                listOf(R.string.familiar_period_day, R.string.familiar_period_week, R.string.familiar_period_month).map(text::getString),
            )
        }
    }

    override fun onChoice(index: Int) {
        val context = app ?: return
        val step = asking ?: return
        val offer = controller.offer ?: return
        val text = BuddySettings.localized(context)
        // A test check-in has no chat app and no real contact: the answer is shown but not kept.
        fun keep(status: Familiarity, period: QuietPeriod = QuietPeriod.WEEK) {
            offer.app?.let { gate?.answer(it, offer.contactKey, status, period) }
        }
        when (step) {
            Asking.KNOWN -> when (index) {
                0 -> {
                    asking = Asking.PERIOD
                    render(autoPlay = false)
                }
                1 -> {
                    // Known, but the messages are not okay: never quiet, and straight to what helps.
                    keep(Familiarity.KNOWN_NOT_OK)
                    asking = null
                    session?.showGuide()
                    render(autoPlay = true)
                }
                else -> {
                    keep(Familiarity.UNKNOWN)
                    asking = null
                    overlay?.showMessage(text.getString(R.string.familiar_saved_unknown))
                }
            }
            Asking.PERIOD -> {
                val period = QuietPeriod.entries.getOrElse(index) { QuietPeriod.WEEK }
                keep(Familiarity.KNOWN_OK, period)
                asking = null
                overlay?.showMessage(text.getString(R.string.familiar_saved_quiet))
            }
        }
    }

    override fun onFinish() = apply(controller.onClose(System.currentTimeMillis()))

    /** The speaker button is the child's switch for reading aloud. */
    override fun onSpeaker() {
        val context = app ?: return
        val v = voice ?: return
        val s = session ?: return
        if (v.playing) {
            v.readAloud = false
            v.stop()
        } else {
            v.readAloud = true
            speak(s.screen, HandOff.language(context).key)
        }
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
