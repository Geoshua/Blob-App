package com.geoshua.childsafety.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.Toast
import com.geoshua.childsafety.R
import com.geoshua.childsafety.core.design.BlobMood
import com.geoshua.childsafety.core.report.StatementText
import com.geoshua.childsafety.evidence.CaseRepo
import com.geoshua.childsafety.evidence.CaseSummary
import com.geoshua.childsafety.evidence.ReportState
import java.text.DateFormat
import java.time.Instant
import java.util.Date
import java.util.concurrent.Executors

/**
 * "Saved chats and reports" (SPEC-v2.1.md 11): first the list of everything the child has
 * saved, one card per chat, each saying how far its report has got. From a card the child
 * starts the report, goes on with it, or looks at it again.
 *
 * The list shows the names of chat apps and conversations, so the screen is kept out of
 * screenshots and the recent-apps picture. It shows no message text and no pictures.
 */
class SavedReportsActivity : BuddyActivity() {

    private val worker = Executors.newSingleThreadExecutor()
    private var confirmingDelete = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ScreenProtection.apply(window)
        setScreenTitle(getString(R.string.saved_title))
    }

    /** Read again on every return: a report may have been started, saved or deleted meanwhile. */
    override fun onResume() {
        super.onResume()
        load()
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    /** Reading the cases decrypts with the Keystore: off the main thread. */
    private fun load() = worker.execute {
        val cases = try {
            CaseRepo.summaries(applicationContext)
        } catch (e: Exception) {
            emptyList()
        }
        runOnUiThread { if (!isDestroyed) render(cases) }
    }

    private fun render(cases: List<CaseSummary>) {
        column.removeAllViews()
        if (cases.isEmpty()) {
            column.addView(buddyLine(getString(R.string.saved_line_none), BlobMood.RESTING))
            column.addView(card(body(getString(R.string.saved_none_how))))
        } else {
            column.addView(buddyLine(getString(R.string.saved_line_some), BlobMood.RESTING))
            cases.forEach { column.addView(caseCard(it)) }
        }
        // A report does not need a saved chat: the child can also write one by hand.
        column.addView(card(secondaryButton(getString(R.string.saved_without)) { startActivity(Intent(this, ReportActivity::class.java)) }))
        if (cases.isNotEmpty()) column.addView(deleteAll())
    }

    private fun caseCard(case: CaseSummary): View {
        val name = listOf(StatementText.platformName(case.app), case.title).filter { it.isNotBlank() }.joinToString(" · ")
        val state = getString(
            when (case.report) {
                ReportState.NOT_STARTED -> R.string.saved_report_none
                ReportState.STARTED -> R.string.saved_report_started
                ReportState.SAVED -> R.string.saved_report_saved
            }
        )
        val action = getString(
            when (case.report) {
                ReportState.NOT_STARTED -> R.string.saved_start
                ReportState.STARTED -> R.string.saved_continue
                ReportState.SAVED -> R.string.saved_view
            }
        )
        return card(
            heading(name, R.drawable.ic_step_clipboard, palette.sky),
            body(getString(R.string.saved_views, case.views, localTime(case.lastSavedUtc))),
            small(state),
            primaryButton(action) {
                startActivity(Intent(this, EvidenceReportActivity::class.java).putExtra(EvidenceReportActivity.EXTRA_CASE_ID, case.id))
            },
        )
    }

    /** "Delete everything" asks once more, in place, before it deletes: it cannot be undone. */
    private fun deleteAll(): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = matchWidth().apply { topMargin = px(8) }
        }
        if (!confirmingDelete) {
            box.addView(quietButton(getString(R.string.saved_delete_all), strong = true) { confirmingDelete = true; load() })
            return box
        }
        box.addView(card(
            body(getString(R.string.saved_delete_all_warning)),
            secondaryButton(getString(R.string.evidence_report_delete_confirm)) {
                confirmingDelete = false
                worker.execute {
                    val done = runCatching { CaseRepo.deleteEverything(applicationContext) }.isSuccess
                    runOnUiThread {
                        if (isDestroyed) return@runOnUiThread
                        Toast.makeText(this, if (done) R.string.evidence_report_deleted else R.string.open_failed, Toast.LENGTH_SHORT).show()
                        load()
                    }
                }
            },
            primaryButton(getString(R.string.evidence_report_delete_cancel)) { confirmingDelete = false; load() },
        ))
        return box
    }

    /** The log keeps UTC; the child reads their own clock. */
    private fun localTime(utc: String): String = try {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date.from(Instant.parse(utc)))
    } catch (e: Exception) {
        utc
    }
}
