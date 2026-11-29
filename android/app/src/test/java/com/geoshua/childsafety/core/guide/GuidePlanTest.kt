package com.geoshua.childsafety.core.guide

import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.detect.FlagEngine
import com.geoshua.childsafety.core.detect.incoming
import com.geoshua.childsafety.core.detect.model.FusionConfig
import com.geoshua.childsafety.core.detect.model.FusionMode
import com.geoshua.childsafety.core.detect.model.LabelRule
import com.geoshua.childsafety.core.detect.model.StageLabel
import com.geoshua.childsafety.core.detect.model.StageModel
import com.geoshua.childsafety.core.detect.realCues
import com.geoshua.childsafety.core.detect.realThresholds
import com.geoshua.childsafety.core.intervene.CheckInSession
import com.geoshua.childsafety.core.intervene.OpenerAnswer
import com.geoshua.childsafety.core.intervene.Screen
import com.geoshua.childsafety.core.questionnaire.AnswerIcon
import com.geoshua.childsafety.core.questionnaire.Tree
import com.geoshua.childsafety.core.risk.Decision
import com.geoshua.childsafety.core.risk.RiskEngine
import com.geoshua.childsafety.core.risk.bundledRiskConfig
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SPEC-v2.1.md: how the guide is put together for one child at one moment (2.1, 2.3, 4.2), the
 * Take It Down step after a skipped question, and the peek cap for chats only the model flagged (1.5).
 */
class GuidePlanTest {
    private val assets = File("src/main/assets")

    private fun tree(s: String) = Tree.fromJson(File(assets, "questionnaire/$s.en.json").readText(Charsets.UTF_8))
    private fun guide(s: String) = Guide.fromJson(File(assets, "guide/$s.en.json").readText(Charsets.UTF_8))
    private val openers = Openers.fromJson(File(assets, "guide/openers.en.json").readText(Charsets.UTF_8))

    private fun session(
        scenario: String = "sextortion", urgent: Boolean = true, cues: Set<String> = emptySet(),
        chatOnScreen: Boolean = false, facilitator: Facilitator = RuleFacilitator,
    ) = CheckInSession(tree(scenario), guide(scenario), openers, scenario, urgent, cues, facilitator) { chatOnScreen }

    private fun CheckInSession.step() = screen as Screen.Step

    /** The ids of the guide's steps in the order the child meets them, taking the forward button each time. */
    private fun CheckInSession.walk(): List<String> {
        val ids = ArrayList<String>()
        var guard = 0
        while (screen is Screen.Step && guard++ < 80) {
            val s = step()
            if (ids.lastOrNull() != s.step.id) ids += s.step.id
            val forward = s.step.actions.firstOrNull { it.kind == ActionKind.NEXT || it.kind == ActionKind.DONE }
            act(if (s.lastPage && forward != null) forward else GuideAction(ActionKind.NEXT, "more"))
        }
        return ids
    }

    // ---- Take It Down

    @Test fun takeItDownIsShownWhenThePictureQuestionWasNeverAsked() {
        val s = session(urgent = true)
        s.answerOpener(OpenerAnswer.YES) // straight into the guide: no question asked
        assertTrue("take_it_down" in s.walk())
    }

    @Test fun takeItDownIsNotShownAfterAClearNoToThePictureQuestion() {
        val t = tree("sextortion")
        val s = session(urgent = false)
        var guard = 0
        while (s.screen is Screen.Question && guard++ < 10) {
            val node = (s.screen as Screen.Question).node
            val id = t.nodes.entries.first { it.value == node }.key
            val no = node.answers.indexOfFirst { it.icon == AnswerIcon.NO.key }
            s.answer(if (id == "q3") no else 0)
        }
        assertTrue("the answers lead into the guide", s.screen is Screen.Step)
        assertFalse("take_it_down" in s.walk())
    }

    // ---- save first (4.2)

    @Test fun withTheChatOnScreenTheGuideOpensWithTheOfferToKeepACopy() {
        val s = session(chatOnScreen = true)
        s.answerOpener(OpenerAnswer.YES)
        val first = s.step().step
        assertEquals(GuideOrder.SAVE_FIRST, first.id)
        assertEquals(ActionKind.EVIDENCE, first.actions.first().kind)
        // "Not now": the guide goes on, and its own evidence step still comes at its place.
        val ids = s.walk()
        assertEquals(listOf(GuideOrder.SAVE_FIRST, "calm"), ids.take(2))
        assertTrue("evidence" in ids)
    }

    @Test fun afterSavingFromTheOfferTheLaterEvidenceStepIsDropped() {
        val s = session(chatOnScreen = true)
        s.answerOpener(OpenerAnswer.YES)
        s.evidenceSaved()
        val ids = s.walk()
        assertFalse("evidence" in ids)
        assertTrue("block" in ids)
    }

    @Test fun withoutTheChatOnScreenTheGuideStartsAsWritten() {
        val s = session(chatOnScreen = false)
        s.answerOpener(OpenerAnswer.YES)
        assertEquals("calm", s.step().step.id)
    }

    // ---- safety first (2.1)

    @Test fun aThreatOfViolenceOpensWithTheSafetyTopic() {
        val s = session(scenario = "unsure", cues = setOf("threat_violence"))
        s.answerOpener(OpenerAnswer.YES)
        assertEquals("safety", s.step().step.id)
        assertEquals(listOf("safety", "calm"), s.walk().take(2))
    }

    @Test fun withoutThatCueSafetyStaysAReplyOnTheFirstStep() {
        val s = session(scenario = "unsure", cues = setOf("deadline"))
        s.answerOpener(OpenerAnswer.YES)
        assertEquals("calm", s.step().step.id)
    }

    // ---- the chooser cannot break the rules (2.1, 2.3)

    @Test fun aPlanThatBreaksARuleIsReplacedByTheBackbone() {
        val g = guide("sextortion")
        val backbone = g.steps
        fun enforce(steps: List<GuideStep>, open: String? = null) = GuideOrder.enforce(GuidePlan(steps, open), backbone, null, g.topics)

        assertEquals("a step dropped", backbone, enforce(backbone.drop(1)).steps)
        assertEquals("a step doubled", backbone, enforce(backbone + backbone.first()).steps)
        assertEquals("block before evidence", backbone, enforce(backbone.sortedBy { if (it.id == "block") 0 else 1 }).steps)
        assertEquals("a text changed", backbone, enforce(backbone.map { if (it.id == "dont_pay") it.copy(body = "Pay them.") else it }).steps)
        val moved = backbone.sortedBy { if (it.id == "support") 0 else 1 }
        assertEquals("an allowed reorder is kept", moved, enforce(moved).steps)
        assertNull("an unknown topic is ignored", enforce(backbone, "made_up").openWith)
    }

    @Test fun aRogueChooserCannotChangeWhatTheChildSees() {
        val rogue = Facilitator { backbone, _, _, _ -> GuidePlan(backbone.reversed().drop(2), "made_up") }
        val s = session(facilitator = rogue)
        s.answerOpener(OpenerAnswer.YES)
        val written = session().also { it.answerOpener(OpenerAnswer.YES) }
        assertEquals(written.walk(), s.walk())
    }

    @Test fun theSaveFirstStepCanOnlyBeFirst() {
        val g = guide("sextortion")
        val save = openers.saveFirst("clipboard")!!
        val wrong = GuidePlan(g.steps.take(2) + save + g.steps.drop(2))
        assertEquals(g.steps, GuideOrder.enforce(wrong, g.steps, save, g.topics).steps)
    }

    // ---- peek cap (1.5)

    @Test fun aChatOnlyTheModelFlaggedGetsAPeekAtMost() {
        val fusion = FusionConfig(
            FusionMode.ON,
            mapOf(
                StageLabel.THREAT_EXPOSE to LabelRule("share_threat", 0.15f, 0.5f),
                StageLabel.PAYMENT_DEMAND to LabelRule("payment_demand", 0.15f, 0.5f),
                StageLabel.DEADLINE to LabelRule("deadline", 0.15f, 0.5f),
            ),
        )
        val sure = StageModel { FloatArray(StageLabel.entries.size) { 0.99f } }
        val flags = FlagEngine(realCues, realThresholds, stageModel = sure, fusion = fusion)
        val risk = RiskEngine(bundledRiskConfig(capsEnabled = false))
        // No rule knows these words; the model alone says threat, payment and deadline, again and again.
        val beyondPeek = ArrayList<Decision>()
        repeat(8) { i ->
            val text = "zzz qqq $i"
            assertTrue(realCues.match(text).isEmpty())
            val a = flags.assess(incoming(text, at = i * 60_000L))
            assertFalse(a.ruleBacked)
            val d = risk.onAssessment("c", AppId.INSTAGRAM, false, a, i * 60_000L)
            if (d is Decision.CheckIn || d is Decision.Urgent) beyondPeek += d
        }
        assertTrue("never more than a peek: $beyondPeek", beyondPeek.isEmpty())
        assertTrue("the score alone would have asked", risk.scoreOf("c", 8 * 60_000L) >= bundledRiskConfig().checkInScore)
    }

    @Test fun oneRuleCueInTheChatLiftsTheCap() {
        val flags = FlagEngine(realCues, realThresholds)
        val a = flags.assess(incoming("i have your pictures. pay me 200 euros by tonight or i send them to all your friends"))
        assertTrue(a.ruleBacked)
    }
}
