package com.geoshua.childsafety.ui

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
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
import com.geoshua.childsafety.capture.NotificationReaderService
import com.geoshua.childsafety.capture.ScreenReaderService
import com.geoshua.childsafety.core.MessageEvent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Capture status and debug screen: shows whether both sources are switched on, links to the
 * settings pages that switch them on, and lists what was captured since the app started.
 */
class MainActivity : Activity(), CaptureHub.Listener {

    private lateinit var notificationStatus: TextView
    private lateinit var screenStatus: TextView
    private lateinit var count: TextView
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
        column.addView(actions)

        count = TextView(this).also(column::addView)
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, ArrayList<String>())
        column.addView(
            ListView(this).apply { adapter = this@MainActivity.adapter },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
        )
        setContentView(column)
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

    override fun onEvents(events: List<MessageEvent>) = refreshList()

    private fun refreshStatus() {
        notificationStatus.setText(
            if (notificationAccessGranted()) R.string.status_notifications_on
            else R.string.status_notifications_off
        )
        screenStatus.setText(
            if (ScreenReaderService.connected) R.string.status_screen_on
            else R.string.status_screen_off
        )
    }

    private fun notificationAccessGranted(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?: return false
        val mine = ComponentName(this, NotificationReaderService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == mine }
    }

    private fun refreshList() {
        val events = CaptureHub.store.snapshot()
        count.text = getString(R.string.captured_count, events.size)
        adapter.clear()
        adapter.addAll(events.asReversed().map(::line))
    }

    private fun line(e: MessageEvent): String {
        val head = "${clock.format(Date(e.observedAtMillis))}  ${e.app}  ${e.source}  ${e.direction}"
        val who = e.debugTitle ?: e.contactKey.take(8)
        val body = if (BuildConfig.SHOW_CONTENT) e.text
        else getString(R.string.content_hidden, e.text.length)
        return "$head\n$who: $body"
    }

    /** Demo builds only: hand the in-memory buffer to another app as JSON lines. */
    private fun export() {
        // Intents carry about 1 MB at most; keep the newest messages that fit well below that.
        var budget = EXPORT_MAX_CHARS
        val events = CaptureHub.store.snapshot().takeLastWhile { e ->
            budget -= e.text.length + 200
            budget >= 0
        }
        if (events.isEmpty()) {
            Toast.makeText(this, R.string.nothing_to_share, Toast.LENGTH_SHORT).show()
            return
        }
        val jsonl = events.joinToString("\n") { e ->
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
