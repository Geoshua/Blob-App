package com.geoshua.childsafety.intervention

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.geoshua.childsafety.BuildConfig
import com.geoshua.childsafety.core.handoff.Language
import com.geoshua.childsafety.core.handoff.Payload
import com.geoshua.childsafety.core.handoff.PayloadBuilder
import com.geoshua.childsafety.core.questionnaire.Tree
import com.geoshua.childsafety.core.risk.Scenario
import com.geoshua.childsafety.ui.HelpActivity

/** Opens the help page with the payload (SPEC-app.md 3.7), or the bundled guide while there is no page. */
object HandOff {
    private const val TAG = "HandOff"

    fun open(context: Context, payload: Payload) {
        val base = BuildConfig.HELP_BASE_URL
        if (base.isNotBlank()) {
            val url = PayloadBuilder.url(base, payload)
            // The browser task should not stay in recents once closed. [assumption: needs a device check]
            val view = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_HISTORY or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS,
            )
            try {
                context.startActivity(view)
                return
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "no browser; opening the bundled guide")
            }
        }
        context.startActivity(HelpActivity.intent(context, payload))
    }

    fun language(context: Context): Language =
        Language.fromTag(context.resources.configuration.locales[0]?.toLanguageTag())
}

object Trees {
    /** SCAM has no tree of its own in v1; it uses the general one. */
    fun fileFor(scenario: Scenario): String = if (scenario == Scenario.SCAM) Scenario.UNSURE.key else scenario.key

    fun load(context: Context, scenario: Scenario, language: Language): Tree =
        context.assets.open("questionnaire/${fileFor(scenario)}.${language.key}.json")
            .bufferedReader(Charsets.UTF_8).use { Tree.fromJson(it.readText()) }
}
