package com.geoshua.childsafety.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.os.PersistableBundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.geoshua.childsafety.R
import com.geoshua.childsafety.core.design.BlobMood
import com.geoshua.childsafety.core.evidence.ChatReader
import com.geoshua.childsafety.core.evidence.EvidenceEntry
import com.geoshua.childsafety.core.evidence.VerifyResult
import com.geoshua.childsafety.core.report.PaymentFinder
import com.geoshua.childsafety.core.report.ReportInput
import com.geoshua.childsafety.core.report.StatementText
import com.geoshua.childsafety.core.report.StatementWords
import com.geoshua.childsafety.core.report.StatementThreat
import com.geoshua.childsafety.evidence.CaseRepo
import org.json.JSONObject
import com.geoshua.childsafety.intervention.Design
import com.geoshua.childsafety.report.ReportExporter
import java.util.concurrent.Executors

/**
 * "Prepare my report" (SPEC-v2.md 8), with the blob as guide through six stops (SPEC-v2.1.md 3).
 *
 * Privacy decisions in this screen:
 *  - FLAG_SECURE: no screenshots, no screen recording, no preview in the app switcher.
 *  - Nothing typed here is written to disk. The fields live in memory (and in the saved instance
 *    state the system keeps for a rotation); files are only made by the two Save buttons.
 *  - Leave goes to the home screen and removes the task, so "back" cannot return here.
 *  - The activity must stay non-exported: its extras are trusted to come from this app.
 */
class EvidenceReportActivity : Activity() {

    /** Lets the overlay blob step aside while this page is in front, and pick up afterwards. */
    interface Host {
        fun onReportShown()
        fun onReportHidden()
        /** [wantsSupport]: the child answered "Want to talk to someone now?" with yes. */
        fun onReportDone(wantsSupport: Boolean)
    }

    private lateinit var views: EvidenceReportViews
    private lateinit var scroll: ScrollView
    private lateinit var column: LinearLayout
    private lateinit var guide: EvidenceReportGuideView
    private val cards = ArrayList<View>()
    private val worker = Executors.newSingleThreadExecutor()

    private lateinit var platformValue: TextView
    private lateinit var username: EditText
    private lateinit var firstContact: EditText
    private lateinit var firstThreat: EditText
    private lateinit var lastMessage: EditText
    private lateinit var takeItDownCase: EditText
    private lateinit var town: EditText
    private lateinit var paymentBox: LinearLayout
    private lateinit var statement: EditText
    private lateinit var translation: TextView
    private lateinit var savedLine: TextView
    private lateinit var checkLine: TextView
    private lateinit var status: TextView
    private lateinit var savePdf: Button
    private lateinit var saveZip: Button
    private lateinit var talk: Button
    private var threatButtons = emptyList<Button>()
    private var paidButtons = emptyList<Button>()

    private var stop = 0
    private var platformPkg = ""
    private var threat: StatementThreat? = null
    private var paid: Boolean? = null
    private var otherTexts = emptyList<String>()
    private var screenshotCount = 0
    /** True once the child has changed the German text by hand; it is then never overwritten. */
    private var statementEdited = false
    private var fillingStatement = false

    /** The saved chat this report belongs to; null: the one in use. */
    private var caseId: String? = null

    /** The child has saved (exported) this report at least once. */
    private var reportSaved = false

    /** The case was deleted from this page: nothing of the draft may be written back. */
    private var deleted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Before any content exists: this page shows the most private things in the app.
        ScreenProtection.apply(window)
        views = EvidenceReportViews(this, Design.palette(this))
        setContentView(buildPage())
        caseId = intent.getStringExtra(EXTRA_CASE_ID)
        if (savedInstanceState != null) restore(savedInstanceState) else prefill(intent)
        showChoices()
        loadCase(fillBlanks = savedInstanceState == null, resume = savedInstanceState == null)
        goTo(stop)
    }

    override fun onResume() { super.onResume(); host?.onReportShown() }

    override fun onPause() {
        host?.onReportHidden()
        keepDraft()
        super.onPause()
    }

    /**
     * What the child has filled in stays with the saved chat, encrypted, so they can stop and
     * come back (SPEC-v2.1.md 11). Without a saved chat nothing is kept.
     */
    private fun keepDraft() {
        if (deleted || screenshotCount == 0) return
        val draft = JSONObject()
            .put("stop", stop).put("platform", platformPkg).put("threat", threat?.name)
            .put("statementEdited", statementEdited).put(CaseRepo.REPORT_SAVED, reportSaved)
        paid?.let { draft.put("paid", it) }
        for ((key, field) in textFields()) draft.put(key, field.text.toString())
        val id = caseId
        val context = applicationContext
        if (!worker.isShutdown) worker.execute {
            runCatching { (id?.let { CaseRepo.open(context, it) } ?: CaseRepo.get(context)).saveReport(draft) }
        }
    }

    /** Picks up a report the child started before. */
    private fun resumeDraft(draft: JSONObject) {
        stop = draft.optInt("stop", 0)
        if (draft.optString("platform").isNotEmpty()) platformPkg = draft.optString("platform")
        threat = draft.optString("threat").let { name -> StatementThreat.entries.firstOrNull { it.name == name } } ?: threat
        if (draft.has("paid")) paid = draft.optBoolean("paid")
        reportSaved = draft.optBoolean(CaseRepo.REPORT_SAVED)
        fillingStatement = true
        for ((key, field) in textFields()) if (draft.has(key)) field.setText(draft.optString(key))
        fillingStatement = false
        statementEdited = draft.optBoolean("statementEdited")
        showChoices()
        goTo(stop)
    }
    override fun onDestroy() { worker.shutdown(); super.onDestroy() }

    // ---- page ------------------------------------------------------------------------------

    private fun buildPage(): View {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(views.palette.page) }
        // Edge-to-edge on Android 15: keep the page clear of the system bars and the keyboard.
        root.setOnApplyWindowInsetsListener { v, insets ->
            val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
            v.setPadding(i.left, i.top, i.right, i.bottom)
            insets
        }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(views.dp(16), views.dp(8), views.dp(16), views.dp(8))
        }
        bar.addView(views.title(getString(R.string.evidence_report_title)).apply { isAccessibilityHeading = true }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        bar.addView(views.button(getString(R.string.evidence_report_leave)).apply {
            contentDescription = getString(R.string.evidence_report_leave_description)
            setOnClickListener { leave() }
        })
        root.addView(bar)

        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(views.dp(16), views.dp(8), views.dp(16), views.dp(24))
            // Takes the first focus, so the keyboard does not open before the child taps a field.
            isFocusableInTouchMode = true
        }
        listOf(factsCard(), townCard(), paymentCard(), statementCard(), saveCard(), doneCard()).forEach {
            cards.add(it)
            column.addView(it, views.spaced(top = 16))
        }
        guide = EvidenceReportGuideView(this, views).apply {
            onNext = { goTo(stop + 1) }
            onBack = { goTo(stop - 1) }
        }
        scroll = ScrollView(this).apply { addView(column) }
        root.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        return root
    }

    private fun factsCard() = views.card(getString(R.string.evidence_report_facts_title)).also { card ->
        val hint = getString(R.string.evidence_report_time_hint)
        platformValue = views.fact(card, getString(R.string.evidence_report_platform), "")
        username = views.field(card, getString(R.string.evidence_report_username))
        firstContact = views.field(card, getString(R.string.evidence_report_first_contact), hint)
        firstThreat = views.field(card, getString(R.string.evidence_report_first_threat), hint)
        lastMessage = views.field(card, getString(R.string.evidence_report_last_message), hint)
        takeItDownCase = views.field(card, getString(R.string.evidence_report_tid_case), getString(R.string.evidence_report_tid_case_hint))
        threatButtons = choices(card, R.string.evidence_report_threat_question, listOf(R.string.evidence_report_threat_pictures, R.string.evidence_report_threat_harm)) {
            threat = StatementThreat.entries[it]
        }
        paidButtons = choices(card, R.string.evidence_report_paid_question, listOf(R.string.evidence_report_yes, R.string.evidence_report_no)) {
            paid = it == 0
        }
        // German, because this is what gets pasted into the police form.
        addCopy(card) { StatementText.place(input()) + "\n" + StatementText.timeText(input()) + "\n" + StatementText.otherPerson(input()) }
    }

    private fun townCard() = views.card(getString(R.string.evidence_report_town_title)).also { card ->
        town = views.field(card, getString(R.string.evidence_report_town_title), getString(R.string.evidence_report_town_hint))
    }

    private fun paymentCard() = views.card(getString(R.string.evidence_report_payment_title)).also { card ->
        paymentBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        card.addView(paymentBox)
        addCopy(card) { paymentLines().joinToString("\n") { "${it.first}: ${it.second}" } }
    }

    private fun statementCard() = views.card(getString(R.string.evidence_report_statement_title)).also { card ->
        card.addView(views.label(getString(R.string.evidence_report_statement_note)), views.spaced(top = 8))
        statement = views.field(card, getString(R.string.evidence_report_statement_title), multiLine = true)
        statement.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) { if (!fillingStatement) statementEdited = true }
        })
        translation = views.fact(card, getString(R.string.evidence_report_translation_label), "")
        // In a German app the translation would repeat the statement word for word.
        if (resources.configuration.locales[0].language == "de") {
            translation.visibility = View.GONE
            card.getChildAt(card.indexOfChild(translation) - 1).visibility = View.GONE
        }
        addCopy(card) { statement.text.toString() }
    }

    private fun saveCard() = views.card(getString(R.string.evidence_report_save_title)).also { card ->
        savedLine = views.body("").also { card.addView(it, views.spaced(top = 16)) }
        checkLine = views.label("").also { card.addView(it, views.spaced(top = 4)) }
        card.addView(views.label(getString(R.string.evidence_report_time_note)), views.spaced(top = 8))
        status = views.body("").apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            visibility = View.GONE
        }
        card.addView(status, views.spaced(top = 16))
        savePdf = views.button(getString(R.string.evidence_report_save_pdf)).apply { setOnClickListener { export(zip = false) } }
        saveZip = views.button(getString(R.string.evidence_report_save_zip)).apply { setOnClickListener { export(zip = true) } }
        card.addView(savePdf, views.spaced(top = 16))
        card.addView(saveZip, views.spaced(top = 8))
        card.addView(views.button(getString(R.string.evidence_report_open_portal)).apply {
            setOnClickListener { if (!ReportExporter.openPortal(this@EvidenceReportActivity)) say(R.string.evidence_report_no_browser) }
        }, views.spaced(top = 8))
        addDelete(card)
    }

    /** "Delete everything" asks once more, in place, before it deletes: it cannot be undone. */
    private fun addDelete(card: LinearLayout) {
        val ask = views.button(getString(R.string.evidence_report_delete))
        val confirm = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        confirm.addView(views.body(getString(R.string.evidence_report_delete_warning)))
        val yes = views.button(getString(R.string.evidence_report_delete_confirm))
        val no = views.button(getString(R.string.evidence_report_delete_cancel))
        confirm.addView(yes, views.spaced(top = 8))
        confirm.addView(no, views.spaced(top = 8))
        ask.setOnClickListener { ask.visibility = View.GONE; confirm.visibility = View.VISIBLE }
        no.setOnClickListener { confirm.visibility = View.GONE; ask.visibility = View.VISIBLE }
        yes.setOnClickListener {
            confirm.visibility = View.GONE
            ask.visibility = View.VISIBLE
            deleted = true
            worker.execute {
                // This saved chat and its report only; the list has "Delete everything" for all of them.
                val done = runCatching { repo().delete() }.isSuccess
                ui {
                    if (done) {
                        android.widget.Toast.makeText(this, R.string.evidence_report_deleted, android.widget.Toast.LENGTH_SHORT).show()
                        finish()
                    } else {
                        deleted = false
                        say(R.string.evidence_report_export_failed)
                    }
                }
            }
        }
        card.addView(ask, views.spaced(top = 24))
        card.addView(confirm, views.spaced(top = 24))
    }

    private fun doneCard() = views.card(getString(R.string.evidence_report_done_title)).also { card ->
        talk = views.button(getString(R.string.evidence_report_done_talk)).apply { setOnClickListener { close(wantsSupport = true) } }
        card.addView(talk, views.spaced(top = 16))
        card.addView(views.button(getString(R.string.evidence_report_done_later)).apply { setOnClickListener { close(wantsSupport = false) } }, views.spaced(top = 8))
    }

    /** A question with one button per answer, stacked. Returns the buttons, in order. */
    private fun choices(card: LinearLayout, question: Int, answers: List<Int>, onPick: (Int) -> Unit): List<Button> {
        card.addView(views.label(getString(question)), views.spaced(top = 16))
        val buttons = answers.map { views.button(getString(it)) }
        buttons.forEachIndexed { i, b ->
            b.setOnClickListener { onPick(i); showChoices() }
            card.addView(b, views.spaced(top = 8))
        }
        return buttons
    }

    private fun showChoices() {
        threatButtons.forEachIndexed { i, b -> views.setChosen(b, threat?.ordinal == i) }
        paidButtons.forEachIndexed { i, b -> views.setChosen(b, paid == (i == 0)) }
    }

    private fun addCopy(card: LinearLayout, text: () -> String) {
        val copy = views.button(getString(R.string.evidence_report_copy))
        copy.setOnClickListener {
            val clip = ClipData.newPlainText(getString(R.string.evidence_report_title), text())
            // Keeps the text out of the clipboard preview on Android 13 and later.
            clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
            getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
            copy.text = getString(R.string.evidence_report_copied)
            copy.postDelayed({ copy.text = getString(R.string.evidence_report_copy) }, 2_000)
        }
        card.addView(copy, views.spaced(top = 16, width = WRAP_CONTENT))
    }

    // ---- the six stops -----------------------------------------------------------------------

    private fun goTo(next: Int) {
        stop = next.coerceIn(0, STOPS.lastIndex)
        cards.forEachIndexed { i, card -> views.setCurrent(card, i == stop) }
        // One primary action at a time: Next on the first four stops, then the card's own button.
        views.setPrimary(savePdf, stop == STOP_SAVE)
        views.setPrimary(talk, stop == STOP_DONE)
        if (stop == STOP_STATEMENT) refreshStatement()

        // The blob sits directly above the card it is talking about.
        column.removeView(guide)
        column.addView(guide, column.indexOfChild(cards[stop]), views.spaced(top = 16))
        guide.show(
            getString(STOPS[stop]),
            mood = if (stop == STOP_DONE) BlobMood.CARING else BlobMood.LISTENING,
            canGoBack = stop > 0,
            canGoNext = stop < STOP_DONE,
            nextIsPrimary = stop < STOP_SAVE,
        )

        if (stop == STOP_TOWN) {
            town.requestFocus()
        } else {
            column.requestFocus()
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(column.windowToken, 0)
        }
        scroll.post { if (Design.motion()) scroll.smoothScrollTo(0, guide.top) else scroll.scrollTo(0, guide.top) }
    }

    private fun input() = ReportInput(
        platformPkg = platformPkg,
        username = username.text.toString(),
        town = town.text.toString(),
        firstContact = firstContact.text.toString(),
        firstThreat = firstThreat.text.toString(),
        lastMessage = lastMessage.text.toString(),
        threat = threat,
        paid = paid,
        otherTexts = otherTexts,
        screenshotCount = screenshotCount,
        takeItDownCase = takeItDownCase.text.toString(),
    )

    private fun refreshStatement() {
        if (!statementEdited) {
            fillingStatement = true
            statement.setText(StatementText.statement(input()))
            fillingStatement = false
        }
        translation.text = StatementText.statement(input(), glossWords())
    }

    private fun glossWords() = StatementWords(
        template = getString(R.string.evidence_report_gloss_template),
        threatPictures = getString(R.string.evidence_report_gloss_threat_pictures),
        threatHarm = getString(R.string.evidence_report_gloss_threat_harm),
        paidYes = getString(R.string.evidence_report_gloss_paid_yes),
        paidNo = getString(R.string.evidence_report_gloss_paid_no),
        evidence = getString(R.string.evidence_report_gloss_evidence),
        money = getString(R.string.evidence_report_gloss_money),
        by = getString(R.string.evidence_report_gloss_by),
        within = getString(R.string.evidence_report_gloss_within),
        missing = getString(R.string.evidence_report_gloss_missing),
    )

    // ---- the evidence case -------------------------------------------------------------------

    /** Reading the case decrypts with the Keystore: off the main thread. */
    private fun loadCase(fillBlanks: Boolean, resume: Boolean = false) = worker.execute {
        ReportExporter.wipeExpired(applicationContext)
        var draft: JSONObject? = null
        val (entries, verified) = try {
            val repo = repo()
            if (resume) draft = repo.report()
            repo.entries() to repo.verify()
        } catch (e: Exception) {
            emptyList<EvidenceEntry>() to VerifyResult.Ok(0)
        }
        ui {
            draft?.let(::resumeDraft)
            showCase(entries, verified, fillBlanks && draft == null)
        }
    }

    /** The saved chat this page is about. Opening it also makes it the one the export uses. */
    private fun repo(): CaseRepo =
        caseId?.let { CaseRepo.open(applicationContext, it) } ?: CaseRepo.get(applicationContext)

    private fun showCase(entries: List<EvidenceEntry>, verified: VerifyResult, fillBlanks: Boolean) {
        screenshotCount = entries.size
        otherTexts = entries.flatMap { it.messagesVisible }.filter { it.sender == ChatReader.OTHER }.map { it.text }.distinct()
        if (platformPkg.isEmpty()) platformPkg = entries.firstOrNull()?.app.orEmpty()
        if (fillBlanks && username.text.isBlank()) username.setText(entries.firstOrNull()?.conversationTitle.orEmpty())
        platformValue.text = if (platformPkg.isEmpty()) getString(R.string.evidence_report_gloss_missing) else StatementText.platformName(platformPkg)

        savedLine.text = getString(R.string.evidence_report_saved_views, entries.size)
        checkLine.visibility = if (entries.isEmpty()) View.GONE else View.VISIBLE
        checkLine.text = getString(if (verified is VerifyResult.Ok) R.string.evidence_report_check_ok else R.string.evidence_report_check_broken)

        paymentBox.removeAllViews()
        val lines = paymentLines()
        if (lines.isEmpty()) paymentBox.addView(views.body(getString(R.string.evidence_report_payment_none)), views.spaced(top = 16))
        for ((label, value) in lines) views.fact(paymentBox, label, value)
        refreshStatement()
    }

    private fun paymentLines(): List<Pair<String, String>> {
        val p = PaymentFinder.find(otherTexts)
        fun line(label: Int, value: String?) = value?.takeIf { it.isNotBlank() }?.let { getString(label) to it }
        return listOfNotNull(
            line(R.string.evidence_report_payment_amount, p.amount),
            line(R.string.evidence_report_payment_method, p.methods.joinToString(", ")),
            line(R.string.evidence_report_payment_deadline, p.deadline),
            line(R.string.evidence_report_payment_iban, p.ibans.joinToString(", ")),
            line(R.string.evidence_report_payment_paypal, p.paypalLinks.joinToString(", ")),
            line(R.string.evidence_report_payment_wallet, p.wallets.joinToString(", ")),
            line(R.string.evidence_report_payment_email, p.emails.joinToString(", ")),
        )
    }

    /** Makes the file on the worker thread, then opens the share sheet. Only ever on a tap. */
    private fun export(zip: Boolean) {
        refreshStatement()
        val input = input()
        val text = statement.text.toString()
        say(R.string.evidence_report_working)
        savePdf.isEnabled = false
        saveZip.isEnabled = false
        worker.execute {
            val file = runCatching {
                if (zip) ReportExporter.zip(applicationContext, input, text) else ReportExporter.pdf(applicationContext, input, text)
            }.getOrNull()
            ui {
                savePdf.isEnabled = true
                saveZip.isEnabled = true
                val shared = file != null && runCatching {
                    ReportExporter.share(this, file, if (zip) ReportExporter.MIME_ZIP else ReportExporter.MIME_PDF)
                }.isSuccess
                if (shared) {
                    status.visibility = View.GONE
                    reportSaved = true
                } else say(R.string.evidence_report_export_failed)
            }
        }
    }

    private fun say(message: Int) {
        status.text = getString(message)
        status.visibility = View.VISIBLE
    }

    private fun ui(action: () -> Unit) = runOnUiThread { if (!isDestroyed) action() }

    // ---- leaving -----------------------------------------------------------------------------

    private fun leave() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        close(wantsSupport = false)
    }

    private fun close(wantsSupport: Boolean) {
        host?.onReportDone(wantsSupport)
        finishAndRemoveTask()
    }

    // ---- state -------------------------------------------------------------------------------

    private fun prefill(intent: Intent) {
        platformPkg = intent.getStringExtra(EXTRA_APP_PACKAGE).orEmpty()
        username.setText(intent.getStringExtra(EXTRA_USERNAME).orEmpty())
        fun time(key: String) = StatementText.dateTime(intent.getLongExtra(key, 0L).takeIf { it > 0 })
        firstContact.setText(time(EXTRA_FIRST_CONTACT_MS))
        firstThreat.setText(time(EXTRA_FIRST_THREAT_MS))
        lastMessage.setText(time(EXTRA_LAST_MESSAGE_MS))
        threat = intent.getStringExtra(EXTRA_THREAT)?.let { name -> StatementThreat.entries.firstOrNull { it.name == name } }
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("stop", stop)
        out.putString("platform", platformPkg)
        out.putString("threat", threat?.name)
        paid?.let { out.putBoolean("paid", it) }
        out.putBoolean("statementEdited", statementEdited)
        for ((key, field) in textFields()) out.putString(key, field.text.toString())
    }

    private fun restore(state: Bundle) {
        stop = state.getInt("stop")
        platformPkg = state.getString("platform").orEmpty()
        threat = state.getString("threat")?.let { name -> StatementThreat.entries.firstOrNull { it.name == name } }
        paid = if (state.containsKey("paid")) state.getBoolean("paid") else null
        fillingStatement = true
        for ((key, field) in textFields()) field.setText(state.getString(key).orEmpty())
        fillingStatement = false
        statementEdited = state.getBoolean("statementEdited")
    }

    private fun textFields() = listOf(
        "username" to username, "firstContact" to firstContact, "firstThreat" to firstThreat,
        "lastMessage" to lastMessage, "town" to town, "statement" to statement, "takeItDownCase" to takeItDownCase,
    )

    companion object {
        /** Optional extras; whatever is missing is taken from the saved chat or left for the child. */
        /** Which saved chat to open (from the list of saved chats and reports). Without it: the one in use. */
        const val EXTRA_CASE_ID = "report.case_id"
        const val EXTRA_APP_PACKAGE = "report.app_package"
        const val EXTRA_USERNAME = "report.username"
        const val EXTRA_FIRST_CONTACT_MS = "report.first_contact_ms"
        const val EXTRA_FIRST_THREAT_MS = "report.first_threat_ms"
        const val EXTRA_LAST_MESSAGE_MS = "report.last_message_ms"
        /** A [StatementThreat] name. */
        const val EXTRA_THREAT = "report.threat"

        /** Set by the overlay side; null when nobody listens. */
        @Volatile var host: Host? = null

        private const val STOP_TOWN = 1
        private const val STOP_STATEMENT = 3
        private const val STOP_SAVE = 4
        private const val STOP_DONE = 5
        private val STOPS = intArrayOf(
            R.string.evidence_report_stop_1, R.string.evidence_report_stop_2, R.string.evidence_report_stop_3,
            R.string.evidence_report_stop_4, R.string.evidence_report_stop_5, R.string.evidence_report_stop_6,
        )
    }
}
