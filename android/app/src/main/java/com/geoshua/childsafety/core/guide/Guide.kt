package com.geoshua.childsafety.core.guide

import com.geoshua.childsafety.core.questionnaire.QFlag
import org.json.JSONObject

/** What a button on a guide step does. A fixed list: the files cannot invent behaviour. */
enum class ActionKind(val key: String) {
    NEXT("next"), JUMP("jump"), EVIDENCE("evidence"), OPEN_CHAT_APP("open_chat_app"),
    TAKE_IT_DOWN("take_it_down"), REPORT("report"), CALL("call"), HAND_OFF("hand_off"), DONE("done");

    companion object {
        fun fromKey(key: String): ActionKind? = entries.firstOrNull { it.key == key }
    }
}

data class GuideAction(val kind: ActionKind, val label: String, val to: String? = null, val number: String? = null)

/** Shown if the child's answers set one of [anyFlag], or [orUnsureOn] was answered "don't know". */
data class ShowIf(val anyFlag: Set<String>, val orUnsureOn: String?)

data class GuideStep(
    val id: String,
    val icon: String,
    val title: String,
    val body: String,
    /** Added to the body if the cue [extraCue] was seen in the chat (the deadline note). */
    val extraCue: String? = null,
    val extraText: String? = null,
    val showIf: ShowIf? = null,
    /** With this flag set, the step moves to the front (the child asked for an adult). */
    val frontIfFlag: String? = null,
    val frontTitle: String? = null,
    val actions: List<GuideAction> = emptyList(),
) {
    fun extraFor(cues: Set<String>): String? = extraText?.takeIf { extraCue != null && extraCue in cues }
}

/**
 * The steps after "needs help" (SPEC-v2.md 5): fixed, pre-written texts in a fixed order, one
 * file per scenario and language. Which steps a child sees depends on their answers.
 */
data class Guide(val id: String, val version: Int, val draft: Boolean, val steps: List<GuideStep>) {

    /** The steps for these answers, in order. */
    fun select(flags: Set<QFlag>, unsureOn: Set<String>): List<GuideStep> {
        val keys = flags.map { it.key }.toSet()
        val shown = steps.filter { s ->
            val c = s.showIf ?: return@filter true
            c.anyFlag.any { it in keys } || (c.orUnsureOn != null && c.orUnsureOn in unsureOn)
        }
        val (front, rest) = shown.partition { it.frontIfFlag != null && it.frontIfFlag in keys }
        return front.map { it.copy(title = it.frontTitle ?: it.title) } + rest
    }

    /** Every rule the engine can check. Empty list: the file is valid. */
    fun validate(): List<String> {
        val errors = ArrayList<String>()
        if (steps.isEmpty()) errors += "$id: no steps"
        if (steps.size > MAX_STEPS) errors += "$id: ${steps.size} steps, at most $MAX_STEPS"
        val ids = steps.map { it.id }
        if (ids.toSet().size != ids.size) errors += "$id: duplicate step ids"
        for (s in steps) {
            val at = "$id/${s.id}"
            if (s.title.isBlank() || s.body.isBlank()) errors += "$at: empty title or body"
            if (s.icon !in ICONS) errors += "$at: unknown icon '${s.icon}'"
            if ((s.extraCue == null) != (s.extraText == null)) errors += "$at: extra needs both if_cue and text"
            s.showIf?.anyFlag?.forEach { if (QFlag.fromKey(it) == null) errors += "$at: unknown flag '$it'" }
            s.frontIfFlag?.let { if (QFlag.fromKey(it) == null) errors += "$at: unknown flag '$it'" }
            if (s.actions.isEmpty()) errors += "$at: no actions"
            for (a in s.actions) {
                if (a.label.isBlank()) errors += "$at: action without label"
                when (a.kind) {
                    ActionKind.JUMP -> if (a.to !in ids) errors += "$at: jump to missing step '${a.to}'"
                    ActionKind.CALL -> if (a.number !in NUMBERS) errors += "$at: call to '${a.number}' not allowed"
                    else -> Unit
                }
            }
            if (s.actions.none { it.kind == ActionKind.NEXT || it.kind == ActionKind.DONE }) {
                errors += "$at: no way forward (next or done)"
            }
        }
        if (steps.isNotEmpty() && steps.last().actions.none { it.kind == ActionKind.DONE }) {
            errors += "$id: last step has no done action"
        }
        return errors
    }

    companion object {
        const val MAX_STEPS = 7
        val ICONS = setOf("heart", "ban", "clipboard", "user-x", "image-off", "shield", "users")

        /** The only numbers a guide may dial: Nummer gegen Kummer and the police. */
        val NUMBERS = setOf("116111", "110")

        fun fromJson(json: String): Guide {
            val root = JSONObject(json)
            val arr = root.getJSONArray("steps")
            val steps = (0 until arr.length()).map { i ->
                val s = arr.getJSONObject(i)
                val extra = s.optJSONObject("extra")
                val show = s.optJSONObject("show_if")
                val actions = s.getJSONArray("actions")
                GuideStep(
                    id = s.getString("id"),
                    icon = s.getString("icon"),
                    title = s.getString("title"),
                    body = s.getString("body"),
                    extraCue = extra?.getString("if_cue"),
                    extraText = extra?.getString("text"),
                    showIf = show?.let {
                        val flags = it.optJSONArray("any_flag")
                        ShowIf(
                            if (flags == null) emptySet() else (0 until flags.length()).map(flags::getString).toSet(),
                            it.optString("or_unsure_on").ifEmpty { null },
                        )
                    },
                    frontIfFlag = s.optString("front_if_flag").ifEmpty { null },
                    frontTitle = s.optString("front_title").ifEmpty { null },
                    actions = (0 until actions.length()).map { j ->
                        val a = actions.getJSONObject(j)
                        GuideAction(
                            kind = ActionKind.fromKey(a.getString("kind"))
                                ?: throw IllegalArgumentException("unknown action kind '${a.getString("kind")}'"),
                            label = a.getString("label"),
                            to = a.optString("to").ifEmpty { null },
                            number = a.optString("number").ifEmpty { null },
                        )
                    },
                )
            }
            return Guide(root.getString("id"), root.getInt("version"), root.optBoolean("draft", false), steps)
        }
    }
}

/** First screen of an Urgent check-in and the fixed lines around the guide, per language. */
data class Openers(
    val yes: String,
    val no: String,
    val unsure: String,
    /** Shown after "No" to the opener. */
    val noEnd: String,
    /** Shown when the guide is done. */
    val finished: String,
    /** Scenario key -> "Hey, this looks like it could be ___. Is that right?" */
    val byScenario: Map<String, String>,
) {
    companion object {
        fun fromJson(json: String): Openers {
            val root = JSONObject(json)
            val o = root.getJSONObject("openers")
            return Openers(
                yes = root.getString("yes"),
                no = root.getString("no"),
                unsure = root.getString("unsure"),
                noEnd = root.getString("no_end"),
                finished = root.getString("finished"),
                byScenario = o.keys().asSequence().associateWith(o::getString),
            )
        }
    }
}
