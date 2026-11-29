package com.geoshua.childsafety.ui

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import com.geoshua.childsafety.BuildConfig
import com.geoshua.childsafety.R
import com.geoshua.childsafety.capture.CaptureHub
import com.geoshua.childsafety.capture.Diagnostics
import com.geoshua.childsafety.capture.NotificationReaderService
import com.geoshua.childsafety.capture.ScreenReaderService
import com.geoshua.childsafety.core.Direction
import com.geoshua.childsafety.core.detect.AssessedEvent
import com.geoshua.childsafety.core.detect.ThreatType
import com.geoshua.childsafety.core.risk.Scenario
import com.geoshua.childsafety.intervention.InterventionHub
import kotlin.math.roundToInt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Capture status and debug screen: shows whether both sources are switched on, links to the
 * settings pages that switch them on, and lists what was captured since the app started, each
 * message with its verdict. Above the list: how many messages were scored and flagged.
 */
class MainActivity : Activity(), CaptureHub.Listener {

    private lateinit var notificationStatus: TextView
    private lateinit var screenStatus: TextView
    private lateinit var alertStatus: TextView
    private lateinit var count: TextView
    private lateinit var counters: TextView
    private lateinit var decision: TextView
    private var flaggedOnly = false
    private lateinit var adapter: ArrayAdapter<String>
    private val clock = SimpleDateFormat("HH:mm:ss", Locale.ROOT)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            fitsSystemWindows = true
        }

        // The child-facing screens. This screen itself stays the plain debug screen.
        val screens = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        screens.addView(button(R.string.nav_help) { startActivity(Intent(this, HelpActivity::class.java)) })
        screens.addView(button(R.string.nav_report) { startActivity(Intent(this, ReportActivity::class.java)) })
        // Saved chat copies must always be reachable, also to delete them (SPEC-v2.md 7).
        screens.addView(button(R.string.nav_saved_chat) { startActivity(Intent(this, EvidenceReportActivity::class.java)) })
        screens.addView(button(R.string.nav_settings) { startActivity(Intent(this, SettingsActivity::class.java)) })
        column.addView(android.widget.HorizontalScrollView(this).apply { addView(screens) })

        notificationStatus = TextView(this).also(column::addView)
        column.addView(button(R.string.action_open_notification_settings) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        screenStatus = TextView(this).also(column::addView)
        column.addView(button(R.string.action_open_accessibility_settings) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        // Sideloaded apps on Android 13+ must be allowed "restricted settings" on this page first.
        column.addView(button(R.string.action_open_app_info) {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            )
        })

        alertStatus = TextView(this).also(column::addView)

        // Setup step 6 / stage demo: the child sees the blob once before it matters.
        column.addView(button(R.string.action_try_checkin) { tryCheckIn() })

        if (BuildConfig.SHOW_CONTENT) {
            column.addView(CheckBox(this).apply {
                setText(R.string.toggle_dump_trees)
                isChecked = CaptureHub.dumpTrees
                setOnCheckedChangeListener { _, checked -> CaptureHub.dumpTrees = checked }
            })
        }

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(button(R.string.action_clear) {
            CaptureHub.clear()
            refreshList()
        })
        if (BuildConfig.SHOW_CONTENT) actions.addView(button(R.string.action_share) { export() })
        actions.addView(button(R.string.action_senders) { showSenders() })
        column.addView(actions)
        if (Diagnostics.enabled) column.addView(button(R.string.action_diagnostics) { shareDiagnostics() })

        column.addView(CheckBox(this).apply {
            setText(R.string.toggle_flagged_only)
            setOnCheckedChangeListener { _, checked ->
                flaggedOnly = checked
                refreshList()
            }
        })
        counters = TextView(this).also(column::addView)
        decision = TextView(this).also(column::addView)
        count = TextView(this).also(column::addView)
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, ArrayList<String>())
        column.addView(
            ListView(this).apply { adapter = this@MainActivity.adapter },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
        )
        setContentView(column)

        // Android 13+ shows no notification until the user has allowed it.
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        refreshList()
        CaptureHub.addListener(this)
    }

    override fun onPause() {
        CaptureHub.removeListener(this)
        super.onPause()
    }

    override fun onEvents(events: List<AssessedEvent>) = refreshList()

    private fun refreshStatus() {
        notificationStatus.setText(
            if (notificationAccessGranted()) R.string.status_notifications_on
            else R.string.status_notifications_off
        )
        screenStatus.setText(
            if (ScreenReaderService.connected) R.string.status_screen_on
            else R.string.status_screen_off
        )
        val alertsOn = getSystemService(NotificationManager::class.java).areNotificationsEnabled()
        alertStatus.visibility = if (alertsOn) View.GONE else View.VISIBLE
        alertStatus.setText(R.string.status_alerts_off)
    }

    private fun notificationAccessGranted(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?: return false
        val mine = ComponentName(this, NotificationReaderService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == mine }
    }

    private fun refreshList() {
        val events = CaptureHub.store.snapshot()
        val log = CaptureHub.flagLog
        val byType = log.byType()
        val problem = CaptureHub.detectorProblem
        counters.text = if (!CaptureHub.detectorReady) getString(R.string.detector_missing, problem ?: "")
        else getString(
            R.string.counters,
            log.scoredCount,
            log.flaggedCount,
            byType[ThreatType.SEXTORTION] ?: 0,
            byType[ThreatType.BLACKMAIL] ?: 0,
            byType[ThreatType.GROOMING] ?: 0,
        ) + (problem?.let { "\n$it" } ?: "")
        count.text = getString(R.string.captured_count, events.size)
        val last = InterventionHub.lastDecision
        decision.visibility = if (BuildConfig.SHOW_CONTENT && last != null) View.VISIBLE else View.GONE
        decision.text = getString(R.string.last_decision, last ?: "")
        val shown = if (flaggedOnly) events.filter { it.assessment.flagged } else events
        adapter.clear()
        adapter.addAll(shown.asReversed().map(::line))
    }

    private fun line(item: AssessedEvent): String {
        val e = item.event
        val head = "${clock.format(Date(e.observedAtMillis))}  ${e.app}  ${e.source}  ${e.direction}"
        val who = listOfNotNull(e.debugTitle, e.debugSender?.takeIf { it != e.debugTitle })
            .joinToString(" / ").ifEmpty { e.contactKey.take(8) }
        val body = if (BuildConfig.SHOW_CONTENT) e.text
        else getString(R.string.content_hidden, e.text.length)
        val model = CaptureHub.modelLine(item.assessment)?.let { "\n$it" } ?: ""
        return "$head\n$who: $body\n${verdict(item)}$model"
    }

    private fun verdict(item: AssessedEvent): String {
        val a = item.assessment
        val percent = (a.confidence * 100).roundToInt()
        val cues = a.cues.joinToString(", ")
        val type = a.type
        return when {
            !a.scored && item.event.direction != Direction.OUTGOING -> getString(R.string.verdict_no_detector)
            !a.scored -> getString(R.string.verdict_not_scored)
            type == null -> getString(R.string.verdict_clean)
            a.flagged -> getString(R.string.verdict_flagged, type.key, percent, cues)
            else -> getString(R.string.verdict_cue, percent, type.key, cues)
        }
    }

    private fun tryCheckIn() {
        if (!InterventionHub.overlayAvailable) {
            Toast.makeText(this, R.string.checkin_needs_screen_reading, Toast.LENGTH_LONG).show()
            return
        }
        // First entry: the Urgent path (opener, then straight into the guide).
        val scenarios = Scenario.entries.filter { it != Scenario.SCAM }
        val labels = listOf(getString(R.string.try_checkin_urgent)) + scenarios.map { it.key }
        AlertDialog.Builder(this)
            .setTitle(R.string.try_checkin_title)
            .setItems(labels.toTypedArray()) { _, i ->
                if (i == 0) InterventionHub.tryCheckIn(Scenario.SEXTORTION, urgent = true)
                else InterventionHub.tryCheckIn(scenarios[i - 1], urgent = false)
                Toast.makeText(this, R.string.checkin_coming, Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    /**
     * Demo builds only: what each source saw and why it kept or dropped it, plus the latest
     * screen layout of one app. The layout contains the text that was on that screen.
     */
    private fun shareDiagnostics() {
        val apps = Diagnostics.appsWithScreens()
        fun send(report: String) = startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report),
                getString(R.string.action_diagnostics),
            )
        )
        if (apps.size <= 1) {
            send(Diagnostics.report())
            return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.diagnostics_pick_app)
            .setItems(apps.map { it.name }.toTypedArray()) { _, which -> send(Diagnostics.report(apps[which])) }
            .show()
    }

    private fun showSenders() {
        val senders = CaptureHub.flagLog.bySender()
        val text = if (senders.isEmpty()) getString(R.string.senders_empty)
        else senders.joinToString("\n\n") { s ->
            val types = s.byType.entries.joinToString(", ") { "${it.key.key} ${it.value}" }
            "${s.senderLabel ?: s.contactKey.take(8)} (${s.app})\n" +
                "${s.flagged} flagged: $types\nlast ${clock.format(Date(s.lastFlagAtMillis))}"
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.senders_title)
            .setMessage(text)
            .setPositiveButton(R.string.action_ok, null)
            .show()
    }

    /** Demo builds only: hand the in-memory buffer to another app as JSON lines. */
    private fun export() {
        // Intents carry about 1 MB at most; keep the newest messages that fit well below that.
        var budget = EXPORT_MAX_CHARS
        val events = CaptureHub.store.snapshot().takeLastWhile { item ->
            budget -= item.event.text.length + 300
            budget >= 0
        }
        if (events.isEmpty()) {
            Toast.makeText(this, R.string.nothing_to_share, Toast.LENGTH_SHORT).show()
            return
        }
        val jsonl = events.joinToString("\n") { item ->
            val e = item.event
            val a = item.assessment
            org.json.JSONObject()
                .put("app", e.app.name)
                .put("contact", e.contactKey)
                .put("title", e.debugTitle ?: org.json.JSONObject.NULL)
                .put("direction", e.direction.name)
                .put("source", e.source.name)
                .put("group", e.isGroup)
                .put("observed_at", e.observedAtMillis)
                .put("sent_at", e.sentAtMillis ?: org.json.JSONObject.NULL)
                .put("text", e.text)
                .put("sender", e.debugSender ?: org.json.JSONObject.NULL)
                .put("scored", a.scored)
                .put("confidence", a.confidence)
                .put("flagged", a.flagged)
                .put("flag_type", a.type?.key ?: org.json.JSONObject.NULL)
                .put("cues", org.json.JSONArray(a.cues))
                .toString()
        }
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, jsonl)
        startActivity(Intent.createChooser(send, getString(R.string.share_title)))
    }

    private companion object {
        const val EXPORT_MAX_CHARS = 200_000
    }

    private fun button(label: Int, onClick: () -> Unit): View =
        Button(this).apply {
            setText(label)
            isAllCaps = false
            setOnClickListener { onClick() }
        }
}
