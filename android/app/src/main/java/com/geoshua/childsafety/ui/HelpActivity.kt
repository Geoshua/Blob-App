package com.geoshua.childsafety.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.geoshua.childsafety.BuildConfig
import com.geoshua.childsafety.R
import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.handoff.AgeBand
import com.geoshua.childsafety.core.handoff.Language
import com.geoshua.childsafety.core.handoff.Payload
import com.geoshua.childsafety.core.handoff.PayloadBuilder
import com.geoshua.childsafety.core.handoff.Region
import com.geoshua.childsafety.core.questionnaire.Node
import com.geoshua.childsafety.core.questionnaire.Outcome
import com.geoshua.childsafety.core.questionnaire.QFlag
import com.geoshua.childsafety.core.risk.Scenario
import com.geoshua.childsafety.intervention.Trees

/**
 * The bundled guide (SPEC-app.md 3.7): the scenario's first actions and the helplines, readable
 * without network. Opened by the hand-off while the help page is not hosted. Not kept in recents.
 */
class HelpActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val payload = payloadFrom(intent)
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            fitsSystemWindows = true
        }
        fun text(value: CharSequence, sp: Float = 18f) = TextView(this).apply {
            this.text = value
            setTextAppearance(android.R.style.TextAppearance_DeviceDefault) // primary text colour, not the grey default
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
        }.also(column::addView)

        text(getString(R.string.help_title), 24f)
        val tree = Trees.load(this, payload.scenario, payload.language)
        val help = tree.nodes.values.filterIsInstance<Node.End>().firstOrNull { it.outcome == Outcome.NEEDS_HELP }
        help?.lines?.forEach { text("• $it") }
        text(getString(R.string.help_adult))
        text(getString(R.string.help_line))
        column.addView(Button(this).apply {
            setText(R.string.help_call)
            isAllCaps = false
            minHeight = (48 * dp).toInt()
            setOnClickListener { startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:116111"))) }
        })
        text(getString(R.string.help_emergency))
        text(getString(R.string.help_offline_note), 14f)
        if (BuildConfig.SHOW_CONTENT) {
            text(getString(R.string.help_demo_url, PayloadBuilder.url("https://<help-host>/help/", payload)), 12f)
        }
        // Quick exit: leave to the home screen.
        column.addView(Button(this).apply {
            setText(R.string.help_leave)
            isAllCaps = false
            minHeight = (48 * dp).toInt()
            setOnClickListener {
                startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                finishAndRemoveTask()
            }
        })
        setContentView(ScrollView(this).apply { addView(column) })
    }

    companion object {
        private const val SCENARIO = "s"
        private const val FLAGS = "f"
        private const val AGE = "a"
        private const val LANGUAGE = "l"
        private const val REGION = "r"
        private const val PLATFORM = "p"

        /** Extras carry enum names only, like the URL. */
        fun intent(context: Context, p: Payload): Intent =
            Intent(context, HelpActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(SCENARIO, p.scenario.name)
                .putExtra(FLAGS, p.flags.map { it.name }.toTypedArray())
                .putExtra(AGE, p.ageBand?.name)
                .putExtra(LANGUAGE, p.language.name)
                .putExtra(REGION, p.region?.name)
                .putExtra(PLATFORM, p.platform?.name)

        private inline fun <reified E : Enum<E>> Intent.enumExtra(key: String): E? =
            getStringExtra(key)?.let { v -> enumValues<E>().firstOrNull { it.name == v } }

        private fun payloadFrom(i: Intent) = Payload(
            scenario = i.enumExtra<Scenario>(SCENARIO) ?: Scenario.UNSURE,
            flags = i.getStringArrayExtra(FLAGS).orEmpty()
                .mapNotNull { v -> QFlag.entries.firstOrNull { it.name == v } }.toSet(),
            ageBand = i.enumExtra<AgeBand>(AGE),
            language = i.enumExtra<Language>(LANGUAGE) ?: Language.EN,
            region = i.enumExtra<Region>(REGION),
            platform = i.enumExtra<AppId>(PLATFORM),
        )
    }
}
