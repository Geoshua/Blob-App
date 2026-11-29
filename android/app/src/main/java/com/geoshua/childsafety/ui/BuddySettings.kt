package com.geoshua.childsafety.ui

import android.content.Context
import android.content.res.Configuration
import com.geoshua.childsafety.core.handoff.Language
import com.geoshua.childsafety.core.settings.Gender
import com.geoshua.childsafety.core.settings.Profile
import java.util.Locale

/**
 * The child's choices from the settings screen, in the app's private preferences (the same file
 * as the blob position). No content, nothing identifying: three fixed choices.
 */
object BuddySettings {
    private const val FILE = "buddy"
    private const val KEY_LANGUAGE = "language"
    private const val KEY_REGION = "region"
    private const val KEY_GENDER = "gender"

    fun load(context: Context): Profile {
        val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return Profile(
            language = Profile.languageFromKey(p.getString(KEY_LANGUAGE, null)),
            region = Profile.regionFromKey(p.getString(KEY_REGION, null)),
            gender = Gender.fromKey(p.getString(KEY_GENDER, null)),
        )
    }

    fun save(context: Context, profile: Profile) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putOrRemove(KEY_LANGUAGE, profile.language?.key)
            .putOrRemove(KEY_REGION, profile.region?.key)
            .putOrRemove(KEY_GENDER, profile.gender?.key)
            .apply()
    }

    /** The language of every text: the child's choice, else the phone's language. */
    fun language(context: Context): Language =
        load(context).language
            ?: Language.fromTag(context.applicationContext.resources.configuration.locales[0]?.toLanguageTag())

    /**
     * [base] with the chosen language applied to its string resources. Without a choice, [base]
     * itself. Used by the activities and by the overlay, which lives in a service.
     */
    fun localized(base: Context, keep: Boolean = false): Context {
        val chosen = load(base).language ?: return base
        val now = base.resources.configuration
        if (keep) cached?.let { if (it.base === base && it.language == chosen && it.config == now) return it.context }
        val config = Configuration(now)
        config.setLocale(Locale.forLanguageTag(chosen.key))
        return base.createConfigurationContext(config).also { if (keep) cached = Cached(base, chosen, Configuration(now), it) }
    }

    /** [keep]: for the long-lived service, which asks for its context on every text. */
    private class Cached(val base: Context, val language: Language, val config: Configuration, val context: Context)

    @Volatile
    private var cached: Cached? = null

    private fun android.content.SharedPreferences.Editor.putOrRemove(key: String, value: String?) =
        if (value == null) remove(key) else putString(key, value)
}
