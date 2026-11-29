package com.geoshua.childsafety.ui

import android.Manifest
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.transition.TransitionManager
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.LinearLayout
import android.widget.Space
import android.widget.Toast
import com.geoshua.childsafety.BuildConfig
import com.geoshua.childsafety.R
import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.design.BlobMood
import com.geoshua.childsafety.core.guide.ActionKind
import com.geoshua.childsafety.core.guide.GuideAction
import com.geoshua.childsafety.core.intervene.CheckInSession
import com.geoshua.childsafety.core.intervene.OpenerAnswer
import com.geoshua.childsafety.core.intervene.Screen
import com.geoshua.childsafety.core.questionnaire.AnswerIcon
import com.geoshua.childsafety.core.questionnaire.Outcome
import com.geoshua.childsafety.core.risk.Scenario
import com.geoshua.childsafety.evidence.CaseRepo
import com.geoshua.childsafety.intervention.BlobView
import com.geoshua.childsafety.intervention.Content
import com.geoshua.childsafety.intervention.Design
import com.geoshua.childsafety.intervention.DotsView
import com.geoshua.childsafety.intervention.HandOff
import com.geoshua.childsafety.intervention.InterventionHub

/**
 * The home screen. A child who opens the app by hand is usually in a hurry, so the first page
 * is three things and nothing else: the buddy at the top, talk to someone, prepare a police
 * report.
 *
 * The buddy at the top is the way to talk to it (SPEC-v2.1.md 9): a tap on it or on what it
 * says opens the conversation right there, in the same area, which grows to hold it. Nothing
 * floats over the screen and "Hey, got a second?" is skipped: the child called it. A tap
 * anywhere else folds the conversation away; it is kept, and the next tap continues it.
 *
 * It never shows a message, a contact or a count of flags. Those are on the debug page, which
 * only the demo build has (SPEC-v2.md 9).
 */
class HomeActivity : BuddyActivity() {

    override val showBack: Boolean = false

    /** The conversation with the buddy. Memory only, like the one over a chat; gone when the screen is. */
    private var session: CheckInSession? = null
    private var chatOpen = false
    private var chatArea: View? = null
    private var shownAt = 0L

    /** Height of the buddy's line while folded: where the conversation grows from and shrinks back to. */
    private var foldedHeight = 0
    private var resize: ValueAnimator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setScreenTitle(getString(R.string.app_name))

        // Android 13+ shows no notification until the user has allowed it.
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    /** Built on every return: the switches are flipped in the system settings, outside this screen. */
    override fun onResume() {
        super.onResume()
        render(animate = false)
    }

    private fun render(animate: Boolean) {
        resize?.cancel()
        resize = null
        if (animate && Design.motion()) TransitionManager.beginDelayedTransition(column)
        column.removeAllViews()
        chatArea = null
        shownAt = SystemClock.uptimeMillis()

        val s = session
        if (chatOpen && s != null) {
            column.addView(chat(s).also { chatArea = it })
        } else {
            // The buddy and what it says are the way to talk to it: no separate button.
            val line = getString(if (s == null) R.string.home_line else R.string.home_line_continue)
            column.addView(buddyLine(line, BlobMood.RESTING) { openChat() })
        }

        // The other two things, in the order of how fast they help. People first: it is the one accent.
        column.addView(bigAction(
            getString(R.string.home_talk_someone), getString(R.string.home_talk_someone_sub),
            R.drawable.ic_step_users, palette.butter, primary = true,
        ) { open(HelpActivity::class.java) })
        column.addView(bigAction(
            getString(R.string.nav_report), getString(R.string.home_report_sub),
            R.drawable.ic_step_shield, palette.lavender,
        ) { open(ReportActivity::class.java) })

        // Everything else. If the buddy cannot see the chats yet, the settings row says so.
        val ready = BuddyStatus.read(this).ready
        val more = card(
            // Saved chat copies must always be reachable, also to delete them (SPEC-v2.md 7).
            navRow(getString(R.string.nav_saved_chat), R.drawable.ic_step_clipboard, palette.sky) { open(EvidenceReportActivity::class.java) },
            divider(),
            navRow(
                getString(if (ready) R.string.nav_settings else R.string.home_about_off),
                R.drawable.ic_settings, palette.raised,
            ) { open(SettingsActivity::class.java) },
        ).apply {
            setPadding(px(12), px(4), px(12), px(4))
            layoutParams = matchWidth().apply { topMargin = px(12); bottomMargin = px(16) }
        }
        if (BuildConfig.SHOW_CONTENT) {
            more.addView(divider())
            more.addView(navRow(getString(R.string.home_debug), R.drawable.ic_step_clipboard, palette.raised) { open(DebugActivity::class.java) })
        }
        column.addView(more)
    }

    // --- the conversation, in the buddy's own area --------------------------------------------

    private fun openChat() {
        if (session == null) {
            session = try {
                val language = HandOff.language(this)
                CheckInSession(
                    tree = Content.tree(this, Scenario.UNSURE, language),
                    guide = Content.guide(this, Scenario.UNSURE, language),
                    openers = Content.openers(this, language),
                    scenarioKey = Content.fileFor(Scenario.UNSURE),
                    urgent = false,
                )
            } catch (e: Exception) {
                Log.e(TAG, "check-in content could not be loaded", e)
                Toast.makeText(this, R.string.open_failed, Toast.LENGTH_SHORT).show()
                return
            }
        }
        foldedHeight = column.getChildAt(0)?.height ?: 0
        chatOpen = true
        render(animate = false)
        scrollToTop()
        grow()
    }

    /**
     * The opening: the buddy's area grows from the height of its line to the height of the
     * conversation, slow at both ends (ease in, ease out), while the conversation fades in.
     * Everything below is pushed down by the same motion.
     */
    private fun grow() {
        val area = chatArea as? ViewGroup ?: return
        if (!Design.motion() || foldedHeight <= 0 || column.width <= 0) return
        val width = column.width - column.paddingLeft - column.paddingRight
        area.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        resize(area, from = foldedHeight, to = area.measuredHeight, fadeIn = true) {
            area.layoutParams = area.layoutParams.apply { height = ViewGroup.LayoutParams.WRAP_CONTENT }
        }
    }

    private fun resize(area: ViewGroup, from: Int, to: Int, fadeIn: Boolean, onEnd: () -> Unit) {
        // The rounded card clips what does not fit yet, so nothing spills out while it grows.
        area.clipToOutline = true
        val content = area.getChildAt(area.childCount - 1)
        area.layoutParams = area.layoutParams.apply { height = from }
        content.alpha = if (fadeIn) 0f else 1f
        resize = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = RESIZE_MS
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                val t = it.animatedValue as Float
                area.layoutParams = area.layoutParams.apply { height = (from + (to - from) * t).toInt() }
                content.alpha = if (fadeIn) t else 1f - t
            }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) { cancelled = true }
                override fun onAnimationEnd(animation: Animator) {
                    if (!cancelled) onEnd()
                }
            })
            start()
        }
    }

    /** Folded away for now: the conversation is kept, the buddy's line offers to go on. */
    private fun foldChat() {
        if (!chatOpen) return
        chatOpen = false
        val area = chatArea as? ViewGroup
        if (area == null || !Design.motion() || foldedHeight <= 0 || area.height <= foldedHeight) {
            render(animate = true)
            return
        }
        // The same motion backwards, then the buddy's line takes its place.
        resize(area, from = area.height, to = foldedHeight, fadeIn = false) { render(animate = false) }
    }

    /** "Not now", or the conversation ran to its end: nothing of it is kept. */
    private fun endChat() {
        session = null
        if (chatOpen) foldChat() else render(animate = true)
    }

    /** A tap anywhere outside the conversation folds it away. The tap still does what it was for. */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val area = chatArea
        if (chatOpen && area != null && ev.actionMasked == MotionEvent.ACTION_DOWN) {
            val bounds = Rect()
            area.getGlobalVisibleRect(bounds)
            if (!bounds.contains(ev.rawX.toInt(), ev.rawY.toInt())) foldChat()
        }
        return super.dispatchTouchEvent(ev)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (chatOpen) {
            if (session?.back() == true) render(animate = true) else foldChat()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    /** The tap that opened a screen must not also answer it (same guard as the dialog over a chat). */
    private fun guarded(action: () -> Unit) {
        if (SystemClock.uptimeMillis() - shownAt >= GUARD_MS) action()
    }

    private fun chat(s: CheckInSession): View {
        val screen = s.screen
        val caring = screen is Screen.Ending || screen is Screen.Finished ||
            (screen is Screen.Step && screen.step.id == "support")
        val mood = if (caring) BlobMood.CARING else BlobMood.LISTENING

        val blob = BlobView(this).apply {
            setMood(mood, animate = false)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        if (screen is Screen.Step && screen.step.id == "calm" && screen.page == 0) blob.breathe()

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(blob, LinearLayout.LayoutParams(px(BLOB_DP), px(BLOB_DP)))
            if (screen is Screen.Step) {
                addView(DotsView(this@HomeActivity, screen.count, screen.index, palette).apply {
                    contentDescription = getString(R.string.checkin_step_of, screen.index + 1, screen.count)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = px(12) }
                })
            }
            addView(Space(this@HomeActivity), LinearLayout.LayoutParams(0, 0, 1f))
            addView(quietButton(getString(R.string.checkin_not_now), icon = R.drawable.ic_close) { endChat() })
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(4), px(8), px(4), 0)
        }
        fill(content, s, screen)

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { setColor(palette.tint(mood)); cornerRadius = CARD_RADIUS_DP * dp }
            setPadding(px(12), px(12), px(12), px(16))
            layoutParams = matchWidth().apply { bottomMargin = px(16) }
            addView(top)
            addView(content)
        }
    }

    /** One screen of the conversation, drawn with this app's own buttons. The session decides everything. */
    private fun fill(col: LinearLayout, s: CheckInSession, screen: Screen) {
        fun title(value: String, icon: Int = 0) = col.addView(heading(value, icon))
        fun answer(label: String, icon: AnswerIcon, onClick: () -> Unit) =
            col.addView(secondaryButton(label, answerIcon(icon)) { guarded(onClick) })
        fun back() = col.addView(quietButton(getString(R.string.checkin_back), icon = R.drawable.ic_back) {
            if (s.back()) render(animate = true)
        })

        when (screen) {
            is Screen.Opener -> {
                title(screen.text)
                answer(screen.yes, AnswerIcon.YES) { s.answerOpener(OpenerAnswer.YES); render(animate = true) }
                answer(screen.no, AnswerIcon.NO) { s.answerOpener(OpenerAnswer.NO); render(animate = true) }
                answer(screen.unsure, AnswerIcon.UNSURE) { s.answerOpener(OpenerAnswer.UNSURE); render(animate = true) }
            }
            is Screen.Question -> {
                title(screen.node.text)
                screen.node.answers.forEachIndexed { i, a ->
                    answer(a.label, AnswerIcon.fromKey(a.icon) ?: AnswerIcon.UNSURE) { s.answer(i); render(animate = true) }
                }
                if (screen.canGoBack) back()
            }
            is Screen.Ending -> {
                screen.lines.forEach { col.addView(body(it)) }
                if (screen.outcome == Outcome.ALL_OK) {
                    col.addView(primaryButton(getString(R.string.checkin_close)) { guarded { endChat() } })
                } else {
                    col.addView(primaryButton(getString(R.string.checkin_show_help)) { guarded { s.startGuide(); render(animate = true) } })
                    col.addView(secondaryButton(getString(R.string.checkin_close)) { guarded { endChat() } })
                }
            }
            is Screen.Step -> {
                title(screen.step.title, stepIcon(screen.step.icon))
                col.addView(if (screen.isNote) note(screen.text) else body(screen.text))
                if (screen.lastPage) {
                    screen.step.actions.filter { it.kind != ActionKind.HAND_OFF }.forEachIndexed { i, action ->
                        val click = { guarded { act(s, action) } }
                        col.addView(if (i == 0) primaryButton(action.label, onClick = click) else secondaryButton(action.label, onClick = click))
                    }
                } else {
                    val more = getString(R.string.checkin_more)
                    col.addView(primaryButton(more) { guarded { act(s, GuideAction(ActionKind.NEXT, more)) } })
                }
                if (screen.canGoBack) back()
            }
            is Screen.Finished -> {
                title(screen.text, R.drawable.ic_answer_yes)
                col.addView(primaryButton(getString(R.string.checkin_close)) { guarded { endChat() } })
            }
        }
    }

    /** A guide button. Moves inside the guide are the session's; the rest opens something. */
    private fun act(s: CheckInSession, action: GuideAction) {
        val external = s.act(action)
        if (external == null) {
            render(animate = true)
            return
        }
        when (external.kind) {
            ActionKind.CALL -> HandOff.dial(this, external.number.orEmpty())
            ActionKind.OPEN_CHAT_APP -> HandOff.openChatApp(this, AppId.entries.flatMap { it.packages })
            ActionKind.TAKE_IT_DOWN -> HandOff.openTakeItDown(this, HandOff.language(this))
            // With a saved chat the report is filled from it; without one the child types it.
            ActionKind.REPORT -> open(if (savedViews() > 0) EvidenceReportActivity::class.java else ReportActivity::class.java)
            // Saving needs the chat app in front: the blob goes along as the small "Save this view" bar.
            ActionKind.EVIDENCE -> if (!InterventionHub.captureFromApp()) {
                Toast.makeText(this, R.string.checkin_needs_screen_reading, Toast.LENGTH_LONG).show()
                open(SettingsActivity::class.java)
            } else if (!HandOff.openChatApp(this, AppId.entries.flatMap { it.packages })) {
                Toast.makeText(this, R.string.capture_open_chat, Toast.LENGTH_LONG).show()
            }
            else -> Unit
        }
    }

    private fun savedViews(): Int = try {
        CaseRepo.get(this).count()
    } catch (e: Exception) {
        0
    }

    private fun answerIcon(icon: AnswerIcon): Int = when (icon) {
        AnswerIcon.YES -> R.drawable.ic_answer_yes
        AnswerIcon.NO -> R.drawable.ic_answer_no
        AnswerIcon.OK -> R.drawable.ic_answer_ok
        AnswerIcon.UNSURE -> R.drawable.ic_answer_unsure
    }

    private fun stepIcon(name: String): Int = when (name) {
        "heart" -> R.drawable.ic_step_heart
        "ban" -> R.drawable.ic_step_ban
        "clipboard" -> R.drawable.ic_step_clipboard
        "user-x" -> R.drawable.ic_step_user_x
        "image-off" -> R.drawable.ic_step_image_off
        "shield" -> R.drawable.ic_step_shield
        "users" -> R.drawable.ic_step_users
        else -> 0
    }

    private fun open(screen: Class<*>) = startActivity(Intent(this, screen))

    private companion object {
        const val TAG = "Home"
        const val BLOB_DP = 72
        const val CARD_RADIUS_DP = 24
        const val GUARD_MS = 400L
        const val RESIZE_MS = 380L
    }
}
