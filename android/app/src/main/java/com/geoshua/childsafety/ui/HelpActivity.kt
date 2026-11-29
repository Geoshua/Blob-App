package com.geoshua.childsafety.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.Toast
import com.geoshua.childsafety.R
import com.geoshua.childsafety.core.design.BlobMood
import com.geoshua.childsafety.core.handoff.Language
import com.geoshua.childsafety.core.help.ContactKind
import com.geoshua.childsafety.core.help.Directory
import com.geoshua.childsafety.core.help.HelpContact
import com.geoshua.childsafety.core.settings.States

/**
 * Who the child can turn to (seed list of SPEC-web.md 4.2): 110 pinned on top, then people to
 * talk to, then image removal and the police's online report. Each card says what the service
 * is, when it answers and what contacting it reveals. The app only opens the dialler or the
 * browser; the child presses call or send there.
 */
class HelpActivity : BuddyActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setScreenTitle(getString(R.string.help_title))
    }

    /** Built on every return: the federal state may have been set in between. */
    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        column.removeAllViews()
        column.addView(buddyLine(getString(R.string.help_buddy_line), BlobMood.CARING))

        // The screen's one primary action: the emergency call.
        column.addView(card(
            heading(getString(R.string.help_emergency_title), R.drawable.ic_phone, palette.butter),
            body(getString(R.string.help_emergency_body)),
            primaryButton(getString(R.string.help_call, "110"), R.drawable.ic_phone) { dial(Directory.EMERGENCY) },
        ))

        column.addView(sectionLabel(getString(R.string.help_talk_heading)))
        for (c in Directory.HELP.filter { it.kind == ContactKind.COUNSELLING || it.kind == ContactKind.SPECIALIST_COUNSELLING }) {
            column.addView(contactCard(c))
        }
        column.addView(sectionLabel(getString(R.string.help_more_heading)))
        column.addView(contactCard(Directory.TAKE_IT_DOWN))
        column.addView(policeCard())
    }

    private fun sectionLabel(value: String): View = text(value, 15f, palette.ink2, strong = true).apply {
        setPadding(px(4), px(8), 0, px(8))
    }

    private fun contactCard(c: HelpContact): LinearLayout {
        val card = card(
            heading(getString(wording(c).name), iconFor(c), tintFor(c)),
            body(getString(wording(c).body)),
            small(getString(wording(c).hours)),
        )
        if (c.revealsNumber) card.addView(note(getString(R.string.help_reveals_number)))
        card.addView(
            if (c.number != null) secondaryButton(getString(R.string.help_call, spaced(c.number)), R.drawable.ic_phone) { dial(c) }
            else secondaryButton(getString(R.string.help_open_site), R.drawable.ic_external) { open(c) }
        )
        return card
    }

    private fun policeCard(): LinearLayout {
        val c = Directory.ONLINEWACHE
        val region = BuddySettings.load(this).region
        val card = card(
            heading(getString(R.string.contact_onlinewache_name), R.drawable.ic_step_shield, palette.lavender),
            body(getString(R.string.contact_onlinewache_body)),
        )
        if (region != null) {
            card.addView(note(getString(R.string.contact_onlinewache_state, States.nameOf(region))))
        } else {
            card.addView(small(getString(R.string.contact_onlinewache_no_state)))
        }
        card.addView(secondaryButton(getString(R.string.contact_onlinewache_prepare), R.drawable.ic_step_clipboard) {
            startActivity(Intent(this, ReportActivity::class.java))
        })
        card.addView(secondaryButton(getString(R.string.contact_onlinewache_open), R.drawable.ic_external) { open(c) })
        return card
    }

    /** People to talk to are mint, picture removal sky, the police lavender: the same on every screen. */
    private fun tintFor(c: HelpContact): Int = when (c.kind) {
        ContactKind.IMAGE_REMOVAL -> palette.sky
        ContactKind.POLICE -> palette.lavender
        else -> palette.mint
    }

    private fun iconFor(c: HelpContact): Int = when {
        c.kind == ContactKind.IMAGE_REMOVAL -> R.drawable.ic_step_image_off
        c.number != null -> R.drawable.ic_phone
        else -> R.drawable.ic_message
    }

    private class Wording(val name: Int, val body: Int, val hours: Int)

    /** The wording lives in the string resources, so the directory itself stays free of it. */
    private fun wording(c: HelpContact): Wording = when (c) {
        Directory.KRISENCHAT -> Wording(R.string.contact_krisenchat_name, R.string.contact_krisenchat_body, R.string.contact_krisenchat_hours)
        Directory.NUMMER_GEGEN_KUMMER -> Wording(R.string.contact_nummer_gegen_kummer_name, R.string.contact_nummer_gegen_kummer_body, R.string.contact_nummer_gegen_kummer_hours)
        Directory.HILFE_TELEFON -> Wording(R.string.contact_hilfe_telefon_name, R.string.contact_hilfe_telefon_body, R.string.contact_hilfe_telefon_hours)
        Directory.JUUUPORT -> Wording(R.string.contact_juuuport_name, R.string.contact_juuuport_body, R.string.contact_juuuport_hours)
        Directory.TAKE_IT_DOWN -> Wording(R.string.contact_take_it_down_name, R.string.contact_take_it_down_body, R.string.contact_take_it_down_hours)
        else -> throw IllegalArgumentException("no wording for ${c.id}")
    }

    private fun dial(c: HelpContact) {
        val number = c.number?.takeIf { it in Directory.NUMBERS } ?: return
        start(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
    }

    private fun open(c: HelpContact) {
        var url = c.url?.takeIf { it in Directory.URLS } ?: return
        if (c == Directory.TAKE_IT_DOWN && BuddySettings.language(this) == Language.DE) url += "de/"
        start(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    private fun start(intent: Intent) = try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, R.string.open_failed, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        /** 116111 → "116 111", 08002255530 → "0800 22 55 530": the way the services print them. */
        fun spaced(number: String): String = when (number) {
            "116111" -> "116 111"
            "08002255530" -> "0800 22 55 530"
            else -> number
        }
    }
}
