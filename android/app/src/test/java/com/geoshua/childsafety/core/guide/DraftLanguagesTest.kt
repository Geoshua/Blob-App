package com.geoshua.childsafety.core.guide

import com.geoshua.childsafety.core.handoff.Language
import com.geoshua.childsafety.core.intervene.CheckInSession
import com.geoshua.childsafety.core.intervene.OpenerAnswer
import com.geoshua.childsafety.core.intervene.Screen
import com.geoshua.childsafety.core.questionnaire.Node
import com.geoshua.childsafety.core.questionnaire.Tree
import com.geoshua.childsafety.core.risk.Scenario
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The draft languages (SPEC-v2.md 10, SPEC-v2.1.md 10): Arabic, Ukrainian, Persian, Kurdish
 * (Kurmanji) and Spanish. No native speaker has checked the words; what can be checked here is
 * that every file is there, is marked as a draft, and has exactly the structure of the English
 * one, so the conversation runs the same way in every language.
 */
class DraftLanguagesTest {
    private val assets = File("src/main/assets")
    private val res = File("src/main/res")
    private val drafts = Language.entries.filter { it.draft }
    private val shipped = Scenario.entries - Scenario.SCAM

    private fun guide(s: Scenario, lang: String) = Guide.fromJson(File(assets, "guide/${s.key}.$lang.json").readText(Charsets.UTF_8))
    private fun openers(lang: String) = Openers.fromJson(File(assets, "guide/openers.$lang.json").readText(Charsets.UTF_8))
    private fun tree(s: Scenario, lang: String) = Tree.fromJson(File(assets, "questionnaire/${s.key}.$lang.json").readText(Charsets.UTF_8))
    private fun resFolder(l: Language) = File(res, if (l == Language.KMR) "values-b+kmr" else "values-${l.key}")
    private fun names(file: File) = Regex("<string name=\"([a-z0-9_]+)\"").findAll(file.readText(Charsets.UTF_8)).map { it.groupValues[1] }.toSet()

    @Test fun theFiveDraftLanguagesAreTheOnesOfTheSpec() {
        assertEquals(listOf("ar", "uk", "fa", "kmr", "es"), drafts.map { it.key })
        assertFalse(Language.DE.draft || Language.EN.draft)
    }

    @Test fun draftsAreNeverPickedFromThePhonesLanguage() {
        for (tag in listOf("ar", "ar-SY", "uk-UA", "fa-IR", "kmr", "ku", "es-ES")) assertEquals(tag, Language.EN, Language.fromTag(tag))
    }

    @Test fun everyGuideIsValidMarkedDraftAndShapedLikeEnglish() {
        fun shape(g: Guide) = g.steps.map { st ->
            listOf(st.id, st.icon, st.extraCue, st.showIf, st.frontIfFlag, st.actions.map { Triple(it.kind, it.to, it.number) })
        } to g.topics.map { t -> listOf(t.id, t.icon, t.actions.map { Triple(it.kind, it.to, it.number) }) }
        for (l in drafts) for (s in shipped) {
            val g = guide(s, l.key)
            assertEquals("${s.key}.${l.key}", g.id)
            assertTrue("${g.id} is not marked as a draft", g.draft)
            assertEquals(g.id, emptyList<String>(), g.validate())
            assertEquals(g.id, shape(guide(s, "en")), shape(g))
        }
    }

    @Test fun everyQuestionTreeIsShapedLikeEnglish() {
        fun shape(t: Tree) = t.nodes.mapValues { (_, n) ->
            when (n) {
                is Node.Question -> n.answers.map { Triple(it.icon, it.next, it.set) }
                is Node.End -> listOf(n.outcome, n.lines.size)
            }
        }
        for (l in drafts) for (s in shipped) {
            val t = tree(s, l.key)
            assertEquals("${s.key}.${l.key}", emptyList<String>(), t.validate())
            assertEquals("${s.key}.${l.key}", shape(tree(s, "en")), shape(t))
        }
    }

    @Test fun openersHaveEveryLineEnglishHas() {
        val en = openers("en")
        for (l in drafts) {
            val o = openers(l.key)
            assertEquals(l.key, en.byScenario.keys, o.byScenario.keys)
            for (text in listOf(o.yes, o.no, o.unsure, o.noEnd, o.finished, o.talk, o.saveFirstTitle, o.saveFirstBody, o.saveFirstYes, o.saveFirstNo) + o.byScenario.values) {
                assertTrue("${l.key}: an opener line is empty", text.isNotBlank())
            }
        }
    }

    @Test fun noTextIsLeftInEnglishAndNoneShouts() {
        for (l in drafts) for (s in shipped) {
            val en = guide(s, "en")
            val g = guide(s, l.key)
            val pairs = (en.steps + en.topics).zip(g.steps + g.topics)
            for ((a, b) in pairs) {
                assertTrue("${g.id}/${b.id}: body is still English", a.body != b.body)
                assertTrue("${g.id}/${b.id}: title is still English", a.title != b.title)
                assertFalse("${g.id}/${b.id}: exclamation mark", '!' in b.title + b.body)
            }
        }
    }

    @Test fun everyPathThroughEveryDraftCheckInEnds() {
        for (l in drafts) for (s in shipped) {
            val session = CheckInSession(tree(s, l.key), guide(s, l.key), openers(l.key), s.key, urgent = true)
            session.answerOpener(OpenerAnswer.YES)
            var guard = 0
            while (session.screen is Screen.Step) {
                val step = session.screen as Screen.Step
                val forward = step.step.actions.firstOrNull { it.kind == ActionKind.NEXT || it.kind == ActionKind.DONE }
                session.act(if (step.lastPage && forward != null) forward else GuideAction(ActionKind.NEXT, "more"))
                assertTrue("loop in ${s.key}.${l.key}", guard++ < 80)
            }
            assertTrue("${s.key}.${l.key}", session.screen is Screen.Finished)
        }
    }

    @Test fun dialogStringsExistInEveryDraftLanguage() {
        val checkin = names(File(res, "values/strings_checkin.xml"))
        val added = setOf(
            "capture_intro", "capture_save", "capture_done", "capture_count", "capture_retry", "capture_open_chat", "capture_full",
            "menu_open", "menu_guide", "menu_save", "menu_report", "menu_take_it_down", "menu_help", "menu_call_helpline", "menu_call_emergency",
            "home_line", "home_line_continue", "nav_saved_chat",
        )
        for (l in drafts) {
            val folder = resFolder(l)
            assertEquals("${l.key} strings_checkin", checkin, names(File(folder, "strings_checkin.xml")))
            assertEquals("${l.key} strings_report", added, names(File(folder, "strings_report.xml")))
            val count = Regex("name=\"capture_count\">([^<]*)<").find(File(folder, "strings_report.xml").readText(Charsets.UTF_8))!!.groupValues[1]
            assertTrue("${l.key}: capture_count lost its number", "%1\$d" in count)
        }
    }

    @Test fun phoneNumbersAreNeverTranslatedOrReordered() {
        // The two numbers must read 116 111 and 110 in every language, also inside right-to-left text.
        val marks = Regex("[\\u2066-\\u2069\\u200E\\u200F\\u202A-\\u202E]")
        for (l in drafts) for (s in shipped) {
            val g = guide(s, l.key)
            for (step in g.steps + g.topics) for (a in step.actions.filter { it.kind == ActionKind.CALL }) {
                val label = a.label.replace(marks, "")
                val shown = if (a.number == "116111") "116 111" else "110"
                assertTrue("${g.id}/${step.id}: call label '$label' does not show $shown", shown in label)
            }
        }
    }
}
