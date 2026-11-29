package com.geoshua.childsafety.ui

import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import com.geoshua.childsafety.R
import com.geoshua.childsafety.core.handoff.Language
import com.geoshua.childsafety.core.handoff.Region
import com.geoshua.childsafety.core.settings.Gender
import com.geoshua.childsafety.core.settings.Profile
import com.geoshua.childsafety.core.settings.States

/**
 * Language, federal state and form of address (SPEC-v2.md 9, step 2). Three fixed choices, each
 * with a line saying what it is for, each with "I'd rather not say". A tap saves at once.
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
        column.addView(languageCard())
        column.addView(regionCard())
        column.addView(genderCard())
        column.addView(small(getString(R.string.settings_private)).apply { gravity = Gravity.CENTER })
    }

    private fun languageCard(): LinearLayout = card(
        heading(getString(R.string.settings_language)),
        body(getString(R.string.settings_language_why)),
        choice(getString(R.string.settings_language_system), profile.language == null) { update(profile.copy(language = null)) },
    ).apply {
        // Each language under its own name, whatever the screen's language is.
        for (language in Language.entries) {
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
    }

    private companion object {
        const val STATE_OPEN = "states_open"
    }
}
