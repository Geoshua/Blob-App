package com.geoshua.childsafety.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.PersistableBundle
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.content.FileProvider
import com.geoshua.childsafety.R
import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.design.BlobMood
import com.geoshua.childsafety.core.handoff.Language
import com.geoshua.childsafety.core.help.Directory
import com.geoshua.childsafety.core.report.ReportDraft
import com.geoshua.childsafety.core.report.ReportText
import com.geoshua.childsafety.core.report.ThreatType
import com.geoshua.childsafety.core.risk.Scenario
import com.geoshua.childsafety.core.settings.States
import com.geoshua.childsafety.intervention.Design
import com.geoshua.childsafety.intervention.DotsView
import java.io.File
import java.io.IOException

/**
 * "Prepare my report" (SPEC-v2.md 8, SPEC-v2.1.md 3): the buddy walks the child through the
 * fields of the police's online form, one task per screen, and ends with a text and a PDF the
 * child can take to the Onlinewache. The app sends nothing.
 *
 * What the child types stays in this activity's memory. It is not saved, not restored after the
 * screen is closed, and the window is kept out of screenshots and the recent-apps preview.
 */
class ReportActivity : BuddyActivity() {

    private enum class Step { INTRO, WHAT, TOWN, PAYMENT, STATEMENT, SEND, DONE }

    private var step = Step.INTRO
    private var draft = ReportDraft()

    /** The German statement once the child has edited it; until then it follows the answers. */
    private var editedStatement: String? = null

    private val german: Boolean get() = BuddySettings.language(this) == Language.DE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setScreenTitle(getString(R.string.report_title))
        wipeOldExports(this)

        // From the guide's police step: what the check-in already knows. Fixed values only.
        val scenario = intent.getStringExtra(EXTRA_SCENARIO)?.let { name -> Scenario.entries.firstOrNull { it.name == name } }
        val app = intent.getStringExtra(EXTRA_APP)?.let { name -> AppId.entries.firstOrNull { it.name == name } }
        draft = ReportDraft(platform = app, threat = ThreatType.forScenario(scenario))
        render()
    }

    /** Back goes one step back; on the first step it leaves. */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (step == Step.INTRO) {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        } else {
            go(Step.entries[step.ordinal - 1])
        }
    }

    private fun go(next: Step) {
        step = next
        render()
        scrollToTop()
    }

    private fun next() = go(Step.entries[step.ordinal + 1])

    private fun render() {
        currentFocus?.clearFocus()
        column.removeAllViews()
        column.addView(header())
        when (step) {
            Step.INTRO -> intro()
            Step.WHAT -> what()
            Step.TOWN -> town()
            Step.PAYMENT -> payment()
            Step.STATEMENT -> statement()
            Step.SEND -> send()
            Step.DONE -> done()
        }
    }

    /** Progress dots without numbers, and the way out. */
    private fun header(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = matchWidth().apply { bottomMargin = px(8) }
        addView(DotsView(this@ReportActivity, Step.entries.size, step.ordinal, palette).apply {
            contentDescription = getString(R.string.report_step_of, step.ordinal + 1, Step.entries.size)
        })
        addView(View(this@ReportActivity), LinearLayout.LayoutParams(0, 0, 1f))
        addView(quietButton(getString(R.string.report_leave)) { leave() })
    }

    // --- the stops ----------------------------------------------------------------------------

    private fun intro() {
        column.addView(buddyLine(getString(R.string.report_intro_line)))
        column.addView(card(
            heading(getString(R.string.report_intro_heading), R.drawable.ic_step_shield, palette.lavender),
            body(getString(R.string.report_intro_1)),
            body(getString(R.string.report_intro_2)),
            body(getString(R.string.report_intro_3)),
            body(getString(R.string.report_intro_4)),
            primaryButton(getString(R.string.report_intro_start)) { next() },
            secondaryButton(getString(R.string.report_intro_talk_first), R.drawable.ic_step_users) { openHelp() },
        ))
    }

    private fun what() {
        column.addView(buddyLine(getString(R.string.report_what_line)))

        val platform = card(heading(getString(R.string.report_platform)))
        for (app in AppId.entries) {
            platform.addView(choice(ReportDraft.platformName(app), draft.platform == app) {
                // Tapping the chosen one again takes the choice back.
                draft = draft.copy(platform = app.takeIf { draft.platform != app })
                render()
            })
        }
        platform.addView(field(
            getString(R.string.report_account), draft.otherAccount, getString(R.string.report_account_hint),
        ) { draft = draft.copy(otherAccount = it) }.first)
        column.addView(platform)

        val threat = card(heading(getString(R.string.report_threat)))
        for (type in ThreatType.entries) {
            threat.addView(choice(getString(threatLabel(type)), draft.threat == type) {
                draft = draft.copy(threat = type.takeIf { draft.threat != type })
                render()
            })
        }
        column.addView(threat)

        val hint = getString(R.string.report_when_hint)
        column.addView(card(
            field(getString(R.string.report_first_contact), draft.firstContact, hint) { draft = draft.copy(firstContact = it) }.first,
            field(getString(R.string.report_first_threat), draft.firstThreat, hint) { draft = draft.copy(firstThreat = it) }.first,
            field(getString(R.string.report_last_message), draft.lastMessage, hint) { draft = draft.copy(lastMessage = it) }.first,
            space(8),
            primaryButton(getString(R.string.report_next)) { next() },
        ))
    }

    private fun town() {
        column.addView(buddyLine(getString(R.string.report_town_line)))
        val (group, edit) = field(getString(R.string.report_town), draft.town) { draft = draft.copy(town = it) }
        column.addView(card(
            group,
            small(getString(R.string.report_town_private)),
            space(8),
            primaryButton(getString(R.string.report_next)) { next() },
        ))
        focus(edit)
    }

    private fun payment() {
        column.addView(buddyLine(getString(R.string.report_pay_line)))
        column.addView(card(
            small(getString(R.string.report_pay_empty)),
            field(getString(R.string.report_amount), draft.amount) { draft = draft.copy(amount = it) }.first,
            field(getString(R.string.report_method), draft.method, getString(R.string.report_method_hint)) { draft = draft.copy(method = it) }.first,
            field(getString(R.string.report_deadline), draft.deadline) { draft = draft.copy(deadline = it) }.first,
            field(getString(R.string.report_pay_to), draft.payTo, getString(R.string.report_pay_to_hint)) { draft = draft.copy(payTo = it) }.first,
            space(8),
            primaryButton(getString(R.string.report_next)) { next() },
        ))
    }

    private fun statement() {
        column.addView(buddyLine(getString(R.string.report_statement_line)))
        val current = editedStatement ?: draft.germanStatement()
        val (group, _) = field(getString(R.string.report_statement), current, lines = 6) {
            if (it != draft.germanStatement()) editedStatement = it
        }
        val card = card(group, small(getString(R.string.report_statement_why)))
        if (editedStatement != null) {
            card.addView(quietButton(getString(R.string.report_statement_reset), strong = true) {
                editedStatement = null
                render()
            })
        }
        card.addView(space(8))
        card.addView(primaryButton(getString(R.string.report_next)) { next() })
        column.addView(card)

        // For a child who doesn't read German: what the statement says. It follows the answers,
        // not later edits to the German text, so it is only shown while the two still match.
        if (!german && editedStatement == null) {
            column.addView(card(
                text(getString(R.string.report_translation), 15f, palette.ink2, strong = true),
                body(draft.englishStatement()),
            ))
        }
    }

    private fun send() {
        column.addView(buddyLine(getString(R.string.report_send_line)))
        val card = card(
            heading(getString(R.string.report_send_heading), R.drawable.ic_step_clipboard, palette.sky),
            body(getString(R.string.report_send_body)),
            // What will be copied, so the child sees it before it goes anywhere.
            note(reportText()),
            secondaryButton(getString(R.string.report_copy), R.drawable.ic_copy) { copy() },
            secondaryButton(getString(R.string.report_share_pdf), R.drawable.ic_share) { sharePdf() },
            small(getString(R.string.report_pdf_expires)),
        )
        val region = BuddySettings.load(this).region
        card.addView(
            if (region != null) note(getString(R.string.contact_onlinewache_state, States.nameOf(region)))
            else small(getString(R.string.contact_onlinewache_no_state))
        )
        card.addView(primaryButton(getString(R.string.contact_onlinewache_open), R.drawable.ic_external) {
            // The page is in front now; coming back, the child lands on the last stop.
            if (open(Intent(Intent.ACTION_VIEW, Uri.parse(Directory.ONLINEWACHE.url)))) go(Step.DONE)
        })
        card.addView(quietButton(getString(R.string.report_next)) { next() }.apply {
            layoutParams = matchWidth().apply { topMargin = px(4) }
        })
        column.addView(card)
    }

    private fun done() {
        column.addView(buddyLine(getString(R.string.report_done_line), BlobMood.CARING))
        column.addView(card(
            heading(getString(R.string.report_done_heading), R.drawable.ic_step_heart, palette.butter),
            body(getString(R.string.report_done_body)),
            primaryButton(getString(R.string.report_done_talk), R.drawable.ic_step_users) { openHelp() },
            secondaryButton(getString(R.string.report_done_close)) { finish() },
        ))
    }

    // --- actions ------------------------------------------------------------------------------

    private fun reportText(): String {
        val statement = editedStatement ?: draft.germanStatement()
        val translation = draft.englishStatement().takeIf { !german && editedStatement == null }
        return ReportText.build(draft, statement, translation, german)
    }

    private fun copy() {
        val clip = ClipData.newPlainText(getString(R.string.report_title), reportText())
        // Keep the report out of the keyboard's clipboard preview (Android 13+).
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        Toast.makeText(this, R.string.report_copied, Toast.LENGTH_SHORT).show()
    }

    private fun sharePdf() {
        val file = try {
            writePdf(reportText())
        } catch (e: IOException) {
            Log.w(TAG, "report.pdf could not be written", e)
            Toast.makeText(this, R.string.report_pdf_failed, Toast.LENGTH_LONG).show()
            return
        }
        val uri = FileProvider.getUriForFile(this, "$packageName.reports", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        open(Intent.createChooser(send, getString(R.string.report_share_title)))
    }

    /** A4 pages of plain text in the ink colour: readable when printed in black and white. */
    private fun writePdf(text: String): File {
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            typeface = Design.typeface(this@ReportActivity)
            textSize = 11f
            color = 0xFF2E3150.toInt()
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, PAGE_W - 2 * MARGIN)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.3f)
            .build()
        val pdf = PdfDocument()
        try {
            val bodyHeight = PAGE_H - 2 * MARGIN
            var line = 0
            var number = 1
            while (line < layout.lineCount) {
                val top = layout.getLineTop(line)
                var end = line
                while (end < layout.lineCount && layout.getLineBottom(end) - top <= bodyHeight) end++
                if (end == line) end = line + 1 // a single line taller than a page: never loop forever
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, number++).create())
                page.canvas.translate(MARGIN.toFloat(), (MARGIN - top).toFloat())
                page.canvas.clipRect(0, top, PAGE_W - 2 * MARGIN, layout.getLineBottom(end - 1))
                layout.draw(page.canvas)
                pdf.finishPage(page)
                line = end
            }
            val dir = exportDir(this).apply { mkdirs() }
            val file = File(dir, "report.pdf")
            file.outputStream().use(pdf::writeTo)
            return file
        } finally {
            pdf.close()
        }
    }

    private fun openHelp() {
        startActivity(Intent(this, HelpActivity::class.java))
    }

    /** Leave: straight to the home screen, and this screen is gone with what was typed. */
    private fun leave() {
        open(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finishAndRemoveTask()
    }

    private fun open(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, R.string.open_failed, Toast.LENGTH_SHORT).show()
        false
    }

    private fun focus(edit: EditText) {
        edit.requestFocus()
        edit.setSelection(edit.text.length)
        edit.post { edit.windowInsetsController?.show(android.view.WindowInsets.Type.ime()) }
    }

    private fun threatLabel(type: ThreatType): Int = when (type) {
        ThreatType.SEXTORTION -> R.string.report_threat_sextortion
        ThreatType.IMAGE_PRESSURE -> R.string.report_threat_image_pressure
        ThreatType.UNWANTED_IMAGE -> R.string.report_threat_unwanted_image
        ThreatType.GROOMING -> R.string.report_threat_grooming
        ThreatType.BLACKMAIL -> R.string.report_threat_blackmail
        ThreatType.OTHER -> R.string.report_threat_other
    }

    companion object {
        private const val TAG = "Report"
        const val EXTRA_SCENARIO = "scenario"
        const val EXTRA_APP = "app"

        // A4 in PostScript points.
        private const val PAGE_W = 595
        private const val PAGE_H = 842
        private const val MARGIN = 56
        private const val EXPORT_TTL_MS = 24 * 60 * 60 * 1000L

        private fun exportDir(context: Context) = File(context.cacheDir, "reports")

        /** Exports live 24 hours at most (SPEC-v2.md 8, 12). Called at app start and when the report opens. */
        fun wipeOldExports(context: Context, now: Long = System.currentTimeMillis()) {
            exportDir(context).listFiles()?.forEach { if (now - it.lastModified() > EXPORT_TTL_MS) it.delete() }
        }

        /** From the guide's police step. Only fixed values travel; nothing from the chat. */
        fun intent(context: Context, scenario: Scenario?, app: AppId?): Intent =
            Intent(context, ReportActivity::class.java)
                .putExtra(EXTRA_SCENARIO, scenario?.name)
                .putExtra(EXTRA_APP, app?.name)
    }
}
