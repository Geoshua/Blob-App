package com.geoshua.childsafety.intervention

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.geoshua.childsafety.BuildConfig
import com.geoshua.childsafety.core.guide.Guide
import com.geoshua.childsafety.core.guide.Openers
import com.geoshua.childsafety.core.handoff.Language
import com.geoshua.childsafety.core.handoff.Payload
import com.geoshua.childsafety.core.handoff.PayloadBuilder
import com.geoshua.childsafety.core.questionnaire.Tree
import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.risk.Scenario
import com.geoshua.childsafety.ui.BuddySettings
import com.geoshua.childsafety.ui.ReportActivity
import java.io.IOException

/**
 * Leaving the dialog for something outside the app (SPEC-v2.md 5.2): the help page with the
 * payload, the phone dialler, the chat app, Take It Down. Every target is fixed; nothing here
 * takes text from a chat.
 */
object HandOff {
    private const val TAG = "HandOff"

    /** True once a help site is hosted; until then the guide's "show me more online" is hidden. */
    val helpPageAvailable: Boolean get() = BuildConfig.HELP_BASE_URL.isNotBlank()

    fun openHelpPage(context: Context, payload: Payload): Boolean {
        if (!helpPageAvailable) return false
        // The browser task should not stay in recents once closed. [assumption: needs a device check]
        return start(
            context,
            Intent(Intent.ACTION_VIEW, Uri.parse(PayloadBuilder.url(BuildConfig.HELP_BASE_URL, payload)))
                .addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS),
        )
    }

    /** Opens the dialler with the number filled in; the child still has to press call. */
    fun dial(context: Context, number: String): Boolean {
        if (number !in Guide.NUMBERS) return false
        return start(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
    }

    /** The chat app the check-in came from, so the child can block and report there. */
    fun openChatApp(context: Context, packages: List<String>): Boolean {
        val launch = packages.firstNotNullOfOrNull { context.packageManager.getLaunchIntentForPackage(it) } ?: return false
        return start(context, launch)
    }

    /** NCMEC's Take It Down. The site hashes the picture on the phone; this app never touches it. */
    fun openTakeItDown(context: Context, language: Language): Boolean {
        val url = if (language == Language.DE) "https://takeitdown.ncmec.org/de/" else "https://takeitdown.ncmec.org/"
        return start(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    /** The child's choice from the settings screen, else the phone's language. */
    fun language(context: Context): Language = BuddySettings.language(context)

    /** The report screen, started from the guide's police step with what the check-in knows. */
    fun openReport(context: Context, scenario: Scenario?, app: AppId?): Boolean =
        start(context, ReportActivity.intent(context, scenario, app))

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "nothing on this phone can open ${intent.action}")
        false
    }
}

/** The bundled question trees, guides and openers. English is the fallback for a missing file. */
object Content {
    /** SCAM has no files of its own in v2; it uses the general ones. */
    fun fileFor(scenario: Scenario): String = if (scenario == Scenario.SCAM) Scenario.UNSURE.key else scenario.key

    fun tree(context: Context, scenario: Scenario, language: Language): Tree =
        Tree.fromJson(read(context, "questionnaire/${fileFor(scenario)}", language))

    fun guide(context: Context, scenario: Scenario, language: Language): Guide =
        Guide.fromJson(read(context, "guide/${fileFor(scenario)}", language))

    fun openers(context: Context, language: Language): Openers =
        Openers.fromJson(read(context, "guide/openers", language))

    private fun read(context: Context, base: String, language: Language): String {
        fun open(lang: String) = context.assets.open("$base.$lang.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        return try {
            open(language.key)
        } catch (e: IOException) {
            open(Language.EN.key)
        }
    }
}
