package com.geoshua.childsafety.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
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
import com.geoshua.childsafety.core.intervene.TailSide
import com.geoshua.childsafety.core.questionnaire.AnswerIcon
import com.geoshua.childsafety.core.questionnaire.Outcome
import com.geoshua.childsafety.core.risk.Scenario
import com.geoshua.childsafety.evidence.CaseRepo
import com.geoshua.childsafety.intervention.Content
import com.geoshua.childsafety.intervention.DotsView
import com.geoshua.childsafety.intervention.HandOff
import com.geoshua.childsafety.intervention.InterventionHub
import com.geoshua.childsafety.intervention.TailBubbleDrawable

/**
 * The home screen. A child who opens the app by hand is usually in a hurry, so the first page
 * is three things and nothing else: the buddy at the top, talk to someone, prepare a police
 * report.
 *
 * The buddy at the top is the way to talk to it (SPEC-v2.1.md 9.1): a tap on it or on what it
 * says opens the conversation right there. Its panel turns white and grows to hold it; the blob
 * stays the same blob. Nothing floats over the screen and "Hey, got a second?" is skipped: the
 * child called it. A tap anywhere else folds the conversation away; it is kept, and the next
 * tap continues it. [BuddyAreaView] does the moving; this screen says what is shown.
 *
 * It never shows a message, a contact or a count of flags. Those are on the debug page, which
 * only the demo build has (SPEC-v2.md 9).
 */
class HomeActivity : BuddyActivity() {

    override val showBack: Boolean = false

    private lateinit var buddy: BuddyAreaView

    /** The conversation with the buddy. Memory only, like the one over a chat; gone when the screen is. */
    private var session: CheckInSession? = null
    private var shownAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setScreenTitle(getString(R.string.app_name))

        buddy = BuddyAreaView(this, palette).apply {
            layoutParams = matchWidth().apply { bottomMargin = px(16) }
            // Waiting: the whole panel is the button. Talking: the blob folds it away, as over a chat.
            setOnClickListener { if (!open) openChat() }
            blob.setOnClickListener {
                blob.squeeze()
                if (open) foldChat() else openChat()
            }
        }
        column.addView(buddy)
        showWaiting(animate = false)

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
        renderRest()
        syncConversation()
    }

    /**
     * The conversation may have moved on while the child was away: the floating blob carries the
     * same one over the chat (SPEC-v2.1.md 9.6). Show where it stands now.
     */
    private fun syncConversation() {
        val s = session ?: return
        if (s.screen is Screen.Finished && InterventionHub.conversation !== s) {
            // It ran to its end over the chat and was closed there.
            session = null
            showWaiting(animate = false)
        } else if (buddy.open) {
            showScreen(forward = true, animate = false)
        }
    }

    /** Everything under the buddy. The buddy's own panel is never rebuilt: it only changes state. */
    private fun renderRest() {
        while (column.childCount > 1) column.removeViewAt(column.childCount - 1)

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
            navRow(getString(R.string.nav_saved_chat), R.drawable.ic_step_clipboard, palette.sky) { open(SavedReportsActivity::class.java) },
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

    // --- the buddy's panel: waiting -------------------------------------------------------------

    /** The blob and one line: an invitation, or the offer to go on with a conversation that was folded away. */
    private fun showWaiting(animate: Boolean) {
        val line = getString(if (session == null) R.string.home_line else R.string.home_line_continue)
        val tail = px(8)
        val bubble = text(line, 16f, palette.ink, strong = false).apply {
            background = TailBubbleDrawable(palette, 16 * dp, tail.toFloat(), TailSide.LEFT, 36 * dp)
            setPadding(px(16) + tail, px(12), px(16), px(12))
        }
        buddy.contentDescription = line
        buddy.isClickable = true
        buddy.showFolded(bubble, animate)
    }

    // --- the buddy's panel: talking -------------------------------------------------------------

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
        showScreen(forward = true)
        scrollToTop()
    }

    /** Folded away for now: the conversation is kept, the buddy's line offers to go on. */
    private fun foldChat() {
        if (buddy.open) showWaiting(animate = true)
    }

    /** "Not now", or the conversation ran to its end: nothing of it is kept. */
    private fun endChat() {
        InterventionHub.release(session)
        session = null
        showWaiting(animate = true)
    }

    /** A tap anywhere outside the conversation folds it away. The tap still does what it was for. */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (buddy.open && ev.actionMasked == MotionEvent.ACTION_DOWN) {
            val bounds = Rect()
            buddy.getGlobalVisibleRect(bounds)
            if (!bounds.contains(ev.rawX.toInt(), ev.rawY.toInt())) foldChat()
        }
        return super.dispatchTouchEvent(ev)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (buddy.open) {
            if (session?.back() == true) showScreen(forward = false) else foldChat()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    /** The tap that opened a screen must not also answer it (same guard as the dialog over a chat). */
    private fun guarded(action: () -> Unit) {
        if (SystemClock.uptimeMillis() - shownAt >= GUARD_MS) action()
    }

    /** Draws the session's current screen into the buddy's panel. */
    private fun showScreen(forward: Boolean, animate: Boolean = true) {
        val s = session ?: return
        val screen = s.screen
        shownAt = SystemClock.uptimeMillis()
        val caring = screen is Screen.Ending || screen is Screen.Finished ||
            (screen is Screen.Step && screen.step.id == "support")

        // Beside the blob: where the child is in the guide, and the way out.
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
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

        buddy.contentDescription = null
        buddy.isClickable = false
        buddy.showOpen(header, content, if (caring) BlobMood.CARING else BlobMood.LISTENING, forward, animate)
        if (screen is Screen.Step && screen.step.id == "calm" && screen.page == 0) buddy.blob.breathe() else buddy.blob.stopBreathing()
    }

    /** One screen of the conversation, drawn with this app's own buttons. The session decides everything. */
    private fun fill(col: LinearLayout, s: CheckInSession, screen: Screen) {
        fun title(value: String, icon: Int = 0) = col.addView(heading(value, icon))
        fun answer(label: String, icon: AnswerIcon, onClick: () -> Unit) =
            col.addView(secondaryButton(label, answerIcon(icon)) { guarded(onClick) })
        fun back() = col.addView(quietButton(getString(R.string.checkin_back), icon = R.drawable.ic_back) {
            if (s.back()) showScreen(forward = false)
        })

        when (screen) {
            is Screen.Opener -> {
                title(screen.text)
                answer(screen.yes, AnswerIcon.YES) { s.answerOpener(OpenerAnswer.YES); showScreen(forward = true) }
                answer(screen.no, AnswerIcon.NO) { s.answerOpener(OpenerAnswer.NO); showScreen(forward = true) }
                answer(screen.unsure, AnswerIcon.UNSURE) { s.answerOpener(OpenerAnswer.UNSURE); showScreen(forward = true) }
            }
            is Screen.Question -> {
                title(screen.node.text)
                screen.node.answers.forEachIndexed { i, a ->
                    answer(a.label, AnswerIcon.fromKey(a.icon) ?: AnswerIcon.UNSURE) { s.answer(i); showScreen(forward = true) }
                }
                if (screen.canGoBack) back()
            }
            is Screen.Ending -> {
                screen.lines.forEach { col.addView(body(it)) }
                if (screen.outcome == Outcome.ALL_OK) {
                    col.addView(primaryButton(getString(R.string.checkin_close)) { guarded { endChat() } })
                } else {
                    col.addView(primaryButton(getString(R.string.checkin_show_help)) { guarded { s.startGuide(); showScreen(forward = true) } })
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
            showScreen(forward = true)
            return
        }
        when (external.kind) {
            ActionKind.CALL -> HandOff.dial(this, external.number.orEmpty())
            ActionKind.OPEN_CHAT_APP -> HandOff.openChatApp(this, AppId.entries.flatMap { it.packages })
            ActionKind.TAKE_IT_DOWN -> HandOff.openTakeItDown(this, HandOff.language(this))
            // With a saved chat the report is filled from it; without one the child types it.
            ActionKind.REPORT -> open(if (savedViews() > 0) EvidenceReportActivity::class.java else ReportActivity::class.java)
            // Saving needs the chat app in front: the blob goes along as the small "Save this view" bar,
            // carrying this same conversation, and shows its next step there after "Done".
            ActionKind.EVIDENCE -> if (!InterventionHub.captureFromApp(s)) {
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
        const val GUARD_MS = 400L
    }
}
