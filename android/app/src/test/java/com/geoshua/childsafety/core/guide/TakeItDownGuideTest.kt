package com.geoshua.childsafety.core.guide

import com.geoshua.childsafety.core.intervene.CheckInSession
import com.geoshua.childsafety.core.intervene.OpenerAnswer
import com.geoshua.childsafety.core.intervene.Screen
import com.geoshua.childsafety.core.questionnaire.Tree
import com.geoshua.childsafety.core.report.ReportInput
import com.geoshua.childsafety.core.report.StatementText
import com.geoshua.childsafety.core.report.StatementThreat
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SPEC-v2.1.md 12: Take It Down is the child's own trip to another site. The guide explains it
 * before, reassures, asks afterwards how it went, and the case number can go into the report.
 */
class TakeItDownGuideTest {
    private val assets = File("src/main/assets")

    private fun session(lang: String = "en"): CheckInSession {
        val s = CheckInSession(
            Tree.fromJson(File(assets, "questionnaire/sextortion.$lang.json").readText(Charsets.UTF_8)),
            Guide.fromJson(File(assets, "guide/sextortion.$lang.json").readText(Charsets.UTF_8)),
            Openers.fromJson(File(assets, "guide/openers.$lang.json").readText(Charsets.UTF_8)),
            "sextortion", urgent = true,
        )
        s.answerOpener(OpenerAnswer.YES)
        // Walk to the Take It Down step.
        var guard = 0
        while ((s.screen as Screen.Step).step.id != "take_it_down" && guard++ < 60) {
            val step = s.screen as Screen.Step
            val forward = step.step.actions.firstOrNull { it.kind == ActionKind.NEXT }
            s.act(if (step.lastPage && forward != null) forward else GuideAction(ActionKind.NEXT, "more"))
        }
        while (!(s.screen as Screen.Step).lastPage) s.act(GuideAction(ActionKind.NEXT, "more"))
        return s
    }

    private fun topics(s: CheckInSession) = (s.screen as Screen.Step).step.actions.filter { it.kind == ActionKind.TOPIC }.mapNotNull { it.to }

    @Test fun beforeTheVisitTheStepExplainsAndReassures() {
        val s = session()
        assertEquals("take_it_down", (s.screen as Screen.Step).step.id)
        assertEquals(listOf("tid_how", "tid_safe"), topics(s))
        assertEquals("the way to the site is the first button", ActionKind.TAKE_IT_DOWN, (s.screen as Screen.Step).step.actions.first().kind)
    }

    @Test fun afterTheVisitTheStepAsksHowItWent() {
        val s = session()
        val open = (s.screen as Screen.Step).step.actions.first { it.kind == ActionKind.TAKE_IT_DOWN }
        assertNotNull("opening the site is handed to the caller", s.act(open))
        assertEquals("the child is still on this step when they come back", "take_it_down", (s.screen as Screen.Step).step.id)
        assertTrue(topics(s).containsAll(listOf("tid_done", "tid_trouble")))
    }

    @Test fun theHelplineIsInTheItDidNotWorkAnswer() {
        for (lang in listOf("en", "de")) {
            val guide = Guide.fromJson(File(assets, "guide/sextortion.$lang.json").readText(Charsets.UTF_8))
            assertEquals(listOf("116111"), guide.topic("tid_trouble")!!.actions.filter { it.kind == ActionKind.CALL }.map { it.number })
        }
    }

    @Test fun theStepNeverPromisesWhatTheToolCannotDo() {
        for (lang in listOf("en", "de")) {
            val guide = Guide.fromJson(File(assets, "guide/sextortion.$lang.json").readText(Charsets.UTF_8))
            val step = guide.steps.first { it.id == "take_it_down" }
            assertTrue("$lang: says it does not cover WhatsApp", "WhatsApp" in step.body)
            val all = (listOf(step) + guide.topics.filter { it.id.startsWith("tid_") }).joinToString(" ") { it.title + " " + it.body }.lowercase()
            for (promise in listOf("delete", "removed for sure", "guarantee", "löscht", "garantiert")) {
                assertFalse("$lang: promises '$promise'", promise in all)
            }
        }
    }

    @Test fun aButtonWithAfterNeedsItsButtonOnTheSameStep() {
        val guide = Guide.fromJson(File(assets, "guide/sextortion.en.json").readText(Charsets.UTF_8))
        val broken = guide.copy(steps = guide.steps.map { st ->
            if (st.id == "take_it_down") st.copy(actions = st.actions.filter { it.kind != ActionKind.TAKE_IT_DOWN }) else st
        })
        assertTrue(broken.validate().any { "after take_it_down" in it })
    }

    // ---- the case number in the police statement

    private val input = ReportInput(
        "com.instagram.android", "someone", "Garching", "28.11.2026", "28.11.2026", "28.11.2026",
        threat = StatementThreat.PICTURES, paid = false, otherTexts = emptyList(), screenshotCount = 2,
    )

    @Test fun theCaseNumberGoesIntoTheStatementOnlyIfTheChildGaveOne() {
        assertFalse("Take It Down" in StatementText.statement(input))
        val with = StatementText.statement(input.copy(takeItDownCase = "  TID-12345 "))
        assertTrue(with, "Ich habe die Bilder bei Take It Down (NCMEC) gemeldet, Fallnummer TID-12345." in with)
    }
}
