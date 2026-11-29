package com.geoshua.childsafety.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Toast
import com.geoshua.childsafety.BuildConfig
import com.geoshua.childsafety.R
import com.geoshua.childsafety.capture.CaptureHub
import com.geoshua.childsafety.core.trust.Familiarity
import com.geoshua.childsafety.intervention.InterventionHub
import java.text.DateFormat
import java.util.Date
import com.geoshua.childsafety.core.handoff.Language
import com.geoshua.childsafety.core.handoff.Region
import com.geoshua.childsafety.core.settings.Gender
import com.geoshua.childsafety.core.settings.Profile
import com.geoshua.childsafety.core.settings.States

/**
 * Whether the buddy can see the chats, then language, federal state and form of address
 * (SPEC-v2.md 9). Three fixed choices, each with a line saying what it is for, each with "I'd
 * rather not say". A tap saves at once.
 */
class SettingsActivity : BuddyActivity() {

    private lateinit var profile: Profile
    private var statesOpen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setScreenTitle(getString(R.string.settings_title))
        profile = BuddySettings.load(this)
        statesOpen = savedInstanceState?.getBoolean(STATE_OPEN) ?: false
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_OPEN, statesOpen)
    }

    private fun update(next: Profile) {
        val languageChanged = next.language != profile.language
        profile = next
        BuddySettings.save(this, next)
        // A new language needs new string resources: build the screen again from the start.
        if (languageChanged) recreate() else render()
    }

    private fun render() {
        column.removeAllViews()
        column.addView(buddyLine(getString(R.string.settings_intro)))
        // Whether the buddy can see the chats, and the switches to change that (moved here from
        // the former "How I look out for you" page).
        column.addView(statusCard(BuddyStatus.read(this)))
        column.addView(languageCard())
        column.addView(regionCard())
        column.addView(genderCard())
        column.addView(answersCard())
        column.addView(small(getString(R.string.settings_private)).apply { gravity = Gravity.CENTER })
    }

    /** The switches are flipped in the system settings, outside this screen: read them again on return. */
    override fun onResume() {
        super.onResume()
        render()
    }

    private fun statusCard(status: BuddyStatus): View {
        val card = card(
            heading(getString(if (status.ready) R.string.home_status_on else R.string.home_status_off)),
            body(getString(R.string.home_status_body)),
            statusRow(getString(R.string.home_row_messages), status.messages),
            statusRow(getString(R.string.home_row_screens), status.screens),
            statusRow(getString(R.string.home_row_alerts), status.alerts),
        )
        // What is missing, in the order of the setup: the first one is the card's primary action.
        var first = true
        fun fix(label: Int, intent: Intent) {
            card.addView(
                if (first) primaryButton(getString(label)) { start(intent) }
                else secondaryButton(getString(label)) { start(intent) }
            )
            first = false
        }
        if (!status.messages) fix(R.string.home_switch_messages, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        if (!status.screens) fix(R.string.home_switch_screens, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        if (!status.alerts) {
            card.addView(secondaryButton(getString(R.string.home_switch_alerts)) {
                start(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            })
        }
        if (!status.ready) {
            // Sideloaded apps on Android 13+ must be allowed "restricted settings" on the app info page first.
            card.addView(quietButton(getString(R.string.home_restricted), strong = true) {
                start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }.apply { layoutParams = matchWidth().apply { topMargin = px(4) } })
        }
        return card
    }

    /** A name and "On" or "Off" in words: no colour says which is good (SPEC-v2.md 3.2). */
    private fun statusRow(name: String, on: Boolean): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, px(8), 0, px(8))
        addView(
            text(name, 16f, palette.ink, strong = false),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
        val state = text(getString(if (on) R.string.home_on else R.string.home_off), 15f, if (on) palette.ink2 else palette.ink, strong = !on)
        if (on) {
            state.compoundDrawablePadding = px(4)
            val tick = tinted(R.drawable.ic_answer_yes, palette.ink2).apply { setBounds(0, 0, px(18), px(18)) }
            state.setCompoundDrawablesRelative(tick, null, null, null)
        }
        addView(state)
        contentDescription = "$name: ${state.text}"
    }

    private fun start(intent: Intent) = try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, R.string.open_failed, Toast.LENGTH_SHORT).show()
    }

    private fun languageCard(): LinearLayout = card(
        heading(getString(R.string.settings_language)),
        body(getString(R.string.settings_language_why)),
        choice(getString(R.string.settings_language_system), profile.language == null) { update(profile.copy(language = null)) },
    ).apply {
        // Each language under its own name, whatever the screen's language is.
        for (language in Language.entries) {
            // Decision 2026-11-29: no "draft" mark in this list. Which languages are unreviewed is
            // recorded in code (Language.draft) and in SPEC-v2.1.md 10, not shown to the child.
            addView(choice(ownName(language), profile.language == language) { update(profile.copy(language = language)) })
        }
    }

    private fun regionCard(): LinearLayout {
        val card = card(
            heading(getString(R.string.settings_region)),
            body(getString(R.string.settings_region_why)),
        )
        val chosen = profile.region
        fun pick(region: Region?) {
            statesOpen = false
            update(profile.copy(region = region))
        }
        if (chosen != null && !statesOpen) {
            // Chosen: show it alone, so the screen stays short.
            card.addView(choice(States.nameOf(chosen), chosen = true) { statesOpen = true; render() })
            card.addView(quietButton(getString(R.string.settings_region_change), strong = true) { statesOpen = true; render() })
        } else {
            card.addView(choice(getString(R.string.settings_prefer_not), chosen == null) { pick(null) })
            for (state in States.ALL) card.addView(choice(States.nameOf(state), chosen == state) { pick(state) })
        }
        return card
    }

    /**
     * What the child told the buddy about contacts (SPEC-app.md 3.9), each with a way to take it
     * back. Only the app, the answer and the end of the quiet time are kept, never a name: demo
     * builds add the sender's name from memory while the app is running.
     */
    private fun answersCard(): LinearLayout {
        val card = card(heading(getString(R.string.answers_title)))
        val gate = InterventionHub.gate
        val entries = gate?.entries().orEmpty()
        if (gate == null || entries.isEmpty()) {
            card.addView(body(getString(R.string.answers_empty)))
            return card
        }
        card.addView(body(getString(R.string.answers_why)))
        val names = if (BuildConfig.SHOW_CONTENT) CaptureHub.flagLog.bySender().associate { it.contactKey to it.senderLabel } else emptyMap()
        val date = DateFormat.getDateInstance(DateFormat.MEDIUM)
        val now = System.currentTimeMillis()
        for ((key, entry) in entries) {
            val app = entry.app.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
            val status = getString(
                when (entry.status) {
                    Familiarity.KNOWN_OK -> R.string.answers_known_ok
                    Familiarity.KNOWN_NOT_OK -> R.string.answers_known_not_ok
                    Familiarity.UNKNOWN -> R.string.answers_unknown
                },
            )
            val quiet = entry.quietUntilMillis?.takeIf { it > now }
                ?.let { ", " + getString(R.string.answers_quiet_until, date.format(Date(it))) }.orEmpty()
            card.addView(body(listOfNotNull(names[key], app).joinToString(" · ") + "\n" + status + quiet))
            card.addView(quietButton(getString(R.string.answers_undo), strong = true) {
                gate.undo(key)
                render()
            })
        }
        return card
    }

    private fun genderCard(): LinearLayout = card(
        heading(getString(R.string.settings_gender)),
        body(getString(R.string.settings_gender_why)),
        choice(getString(R.string.settings_gender_girl), profile.gender == Gender.GIRL) { update(profile.copy(gender = Gender.GIRL)) },
        choice(getString(R.string.settings_gender_boy), profile.gender == Gender.BOY) { update(profile.copy(gender = Gender.BOY)) },
        choice(getString(R.string.settings_gender_other), profile.gender == Gender.OTHER) { update(profile.copy(gender = Gender.OTHER)) },
        choice(getString(R.string.settings_prefer_not), profile.gender == null) { update(profile.copy(gender = null)) },
    )

    private fun ownName(language: Language): String = when (language) {
        Language.DE -> "Deutsch"
        Language.EN -> "English"
        Language.AR -> "العربية"
        Language.UK -> "Українська"
        Language.FA -> "فارسی"
        Language.KMR -> "Kurdî (Kurmancî)"
        Language.ES -> "Español"
    }

    private companion object {
        const val STATE_OPEN = "states_open"
    }
}
