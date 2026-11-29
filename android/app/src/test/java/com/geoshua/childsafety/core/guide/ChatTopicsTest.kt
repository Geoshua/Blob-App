package com.geoshua.childsafety.core.guide

import com.geoshua.childsafety.core.intervene.CheckInSession
import com.geoshua.childsafety.core.intervene.OpenerAnswer
import com.geoshua.childsafety.core.intervene.Screen
import com.geoshua.childsafety.core.questionnaire.Tree
import com.geoshua.childsafety.core.risk.Scenario
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SPEC-v2.1.md section 2: the guide as a short chat. The steps are a fixed backbone; around it
 * the child can open side topics, ask for just the steps, and reach a person from every screen.
 */
class ChatTopicsTest {
    private val assets = File("src/main/assets")
    private val languages = listOf("en", "de")
    private val shipped = Scenario.entries - Scenario.SCAM

    private fun guide(s: Scenario, lang: String) = Guide.fromJson(File(assets, "guide/${s.key}.$lang.json").readText(Charsets.UTF_8))
    private fun openers(lang: String) = Openers.fromJson(File(assets, "guide/openers.$lang.json").readText(Charsets.UTF_8))
    private fun tree(s: Scenario, lang: String) = Tree.fromJson(File(assets, "questionnaire/${s.key}.$lang.json").readText(Charsets.UTF_8))

    /** An Urgent check-in answered "yes": straight into the guide. */
    private fun inGuide(s: Scenario = Scenario.SEXTORTION, lang: String = "en"): CheckInSession =
        CheckInSession(tree(s, lang), guide(s, lang), openers(lang), s.key, urgent = true).also { it.answerOpener(OpenerAnswer.YES) }

    private fun CheckInSession.step() = screen as Screen.Step
    private fun CheckInSession.button(kind: ActionKind, to: String? = null) =
        step().step.actions.first { it.kind == kind && (to == null || it.to == to) }

    /** Turns the cards of the current step until its buttons show. */
    private fun CheckInSession.toButtons() {
        while (!step().lastPage) act(GuideAction(ActionKind.NEXT, "more"))
    }

    @Test fun everyGuideWithTopicsIsValidInBothLanguages() {
        for (s in shipped) for (lang in languages) {
            val g = guide(s, lang)
            assertEquals(emptyList<String>(), g.validate())
            assertTrue("${s.key}.$lang has no side topic", g.topics.isNotEmpty())
        }
    }

    @Test fun languagesOfferTheSameTopicsAtTheSameSteps() {
        for (s in shipped) {
            fun shape(g: Guide) = g.topics.map { t -> t.id to t.actions.map { Triple(it.kind, it.to, it.number) } } to
                g.steps.map { st -> st.id to st.actions.filter { it.kind == ActionKind.TOPIC || it.kind == ActionKind.COMPACT }.map { it.kind to it.to } }
            assertEquals(s.key, shape(guide(s, "en")), shape(guide(s, "de")))
        }
    }

    @Test fun backboneOrderNeverChanges() {
        // SPEC-v2.1.md 2.1: don't-pay before block, evidence before block, whatever the child opens.
        for (s in shipped) for (lang in languages) {
            val ids = guide(s, lang).steps.map { it.id }
            if ("block" in ids) {
                assertTrue(ids.indexOf("evidence") in 0 until ids.indexOf("block"))
                assertTrue(ids.indexOf("dont_pay") in 0 until ids.indexOf("block"))
            }
            assertEquals("support", ids.last())
        }
    }

    @Test fun aSideTopicOpensAndComesBackToTheSameStep() {
        val session = inGuide()
        session.toButtons()
        assertEquals("calm", session.step().step.id)
        assertNull(session.act(session.button(ActionKind.TOPIC, "scared")))
        assertEquals("scared", session.step().step.id)
        assertEquals("dots stay on the backbone step", 0, session.step().index)
        assertTrue(session.step().canGoBack)
        session.toButtons()
        session.act(session.button(ActionKind.NEXT))
        assertEquals("calm", session.step().step.id)
        assertTrue("back at the buttons of the step", session.step().lastPage)
    }

    @Test fun aTopicIsOfferedOnlyOnce() {
        val session = inGuide()
        session.toButtons()
        session.act(session.button(ActionKind.TOPIC, "scared"))
        session.toButtons()
        session.act(session.button(ActionKind.NEXT))
        assertTrue(session.step().step.actions.none { it.kind == ActionKind.TOPIC && it.to == "scared" })
    }

    @Test fun backLeavesATopicWithoutLeavingTheStep() {
        val session = inGuide()
        session.toButtons()
        session.act(session.button(ActionKind.TOPIC, "scared"))
        while (session.step().page > 0) session.back()
        assertTrue(session.back())
        assertEquals("calm", session.step().step.id)
    }

    @Test fun justTheStepsHidesEverySideTopicFromThenOn() {
        val session = inGuide()
        session.toButtons()
        session.act(session.button(ActionKind.COMPACT))
        assertTrue(session.compact)
        var guard = 0
        while (session.screen is Screen.Step) {
            val step = session.step()
            assertTrue(step.step.id, step.step.actions.none { it.kind == ActionKind.TOPIC || it.kind == ActionKind.COMPACT })
            session.act(step.step.actions.firstOrNull { it.kind == ActionKind.NEXT || it.kind == ActionKind.DONE } ?: GuideAction(ActionKind.NEXT, "more"))
            assertTrue(guard++ < 60)
        }
        assertTrue(session.screen is Screen.Finished)
    }

    @Test fun everyGuideScreenHasAWayToAPerson() {
        for (s in shipped) for (lang in languages) {
            val session = inGuide(s, lang)
            var guard = 0
            while (session.screen is Screen.Step) {
                val step = session.step()
                if (step.lastPage && step.step.id != "support") {
                    assertTrue(
                        "${s.key}.$lang ${step.step.id}: no way to the support step",
                        step.step.actions.count { it.kind == ActionKind.JUMP && it.to == "support" } == 1,
                    )
                }
                session.act(step.step.actions.firstOrNull { it.kind == ActionKind.NEXT || it.kind == ActionKind.DONE }?.takeIf { step.lastPage } ?: GuideAction(ActionKind.NEXT, "more"))
                assertTrue(guard++ < 60)
            }
        }
    }

    @Test fun aTopicScreenAlsoOffersAPerson() {
        val session = inGuide()
        session.toButtons()
        session.act(session.button(ActionKind.TOPIC, "scared"))
        session.toButtons()
        session.act(session.button(ActionKind.JUMP, "support"))
        assertEquals("support", session.step().step.id)
        assertFalse("the support step does not point at itself", session.step().step.actions.any { it.kind == ActionKind.JUMP })
    }

    @Test fun theSafetyTopicDialsOnlyThePolice() {
        for (lang in languages) {
            val safety = guide(Scenario.UNSURE, lang).topic("safety")!!
            assertEquals(listOf("110"), safety.actions.filter { it.kind == ActionKind.CALL }.map { it.number })
        }
    }

    @Test fun topicTextsFollowTheCopyRules() {
        val banned = listOf("abuse", "victim", "offender", "missbrauch", "opfer", "täter")
        for (s in shipped) for (lang in languages) for (t in guide(s, lang).topics) {
            val text = "${t.title} ${t.body} ${t.actions.joinToString(" ") { it.label }}"
            assertFalse("${s.key}.$lang ${t.id}", '!' in text)
            for (w in banned) assertFalse("${s.key}.$lang ${t.id}: '$w'", w in text.lowercase())
            // Written to be read aloud: short sentences.
            for (sentence in t.body.split(Regex("(?<=[.?])\\s+"))) {
                assertTrue("${s.key}.$lang ${t.id}: long sentence: $sentence", sentence.split(" ").size <= 16)
            }
        }
    }
}
