package com.geoshua.childsafety.core.detect

import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.detect.model.CueFusion
import com.geoshua.childsafety.core.detect.model.FusionConfig
import com.geoshua.childsafety.core.detect.model.FusionMode
import com.geoshua.childsafety.core.detect.model.LabelRule
import com.geoshua.childsafety.core.detect.model.StageLabel
import com.geoshua.childsafety.core.detect.model.StageModel
import com.geoshua.childsafety.core.risk.Decision
import com.geoshua.childsafety.core.risk.RiskEngine
import com.geoshua.childsafety.core.risk.Scenario
import com.geoshua.childsafety.core.risk.bundledRiskConfig
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC-v2.1.md section 1: burst window, stricter Urgent, and the stage model as a second opinion. */
class CombinedDetectionTest {
    private val min = 60_000L

    private val fusionOn = FusionConfig(
        FusionMode.ON,
        mapOf(
            StageLabel.THREAT_EXPOSE to LabelRule("share_threat", 0.15f, 0.51f),
            StageLabel.PAYMENT_DEMAND to LabelRule("payment_demand", 0.15f, 0.94f),
            StageLabel.DEADLINE to LabelRule("deadline", 0.15f, 0.5f),
            StageLabel.HAS_MATERIAL_CLAIM to LabelRule("image_ref", 0.15f, null),
            StageLabel.GENERAL_THREAT to LabelRule("threat_violence", 0.15f, null),
        ),
    )

    private fun probs(vararg p: Pair<StageLabel, Float>): FloatArray =
        FloatArray(StageLabel.entries.size).also { a -> p.forEach { (l, v) -> a[l.ordinal] = v } }

    private fun engine(model: StageModel? = null, fusion: FusionConfig = FusionConfig.OFF) =
        FlagEngine(realCues, realThresholds, stageModel = model, fusion = fusion)

    private fun risk() = RiskEngine(bundledRiskConfig(capsEnabled = true))

    /** Runs messages (text, minute) of one chat through the real rules and the risk engine. */
    private fun decide(vararg messages: Pair<String, Long>, group: Boolean = false, flags: FlagEngine = engine()): List<Decision> {
        val risk = risk()
        return messages.map { (text, minute) ->
            val a = flags.assess(incoming(text, at = minute * min, group = group))
            risk.onAssessment("c1", AppId.INSTAGRAM, group, a, minute * min)
        }
    }

    // ---- burst window

    @Test fun cuesOfMessagesMinutesApartFormOneBurst() {
        val e = engine()
        e.assess(incoming("i have your pictures", at = 0))
        val a = e.assess(incoming("pay me 200 euros or i send them to all your friends", at = 2 * min))
        assertTrue(a.burstCues.toString(), a.burstCues.containsAll(listOf("image_ref", "share_threat", "payment_demand")))
    }

    @Test fun hoursApartIsNotOneBurstButStaysInTheWindow() {
        val e = engine()
        e.assess(incoming("i have your pictures", at = 0))
        val a = e.assess(incoming("pay me 200 euros or i tell all your friends", at = 180 * min))
        assertFalse(a.burstCues.toString(), "image_ref" in a.burstCues)
        assertTrue("image_ref" in a.windowCues)
    }

    @Test fun aBurstHoldsAtMostSixMessages() {
        val e = engine()
        e.assess(incoming("i have your pictures", at = 0))
        repeat(5) { e.assess(incoming("hello?", at = (it + 1) * min)) }
        val a = e.assess(incoming("pay me 200 euros", at = 6 * min))
        assertFalse("image_ref" in a.burstCues)
        assertTrue("image_ref" in a.windowCues)
    }

    @Test fun inAGroupTheBurstIsTheMessageAlone() {
        val e = engine()
        e.assess(incoming("i have your pictures", at = 0, group = true))
        val a = e.assess(incoming("pay me 200 euros or i send them to all your friends", at = min, group = true))
        assertFalse("image_ref" in a.burstCues - a.cues.toSet() + emptySet())
        assertEquals(a.cues.toSet(), a.burstCues)
    }

    // ---- decisions with rules alone (worked examples of FIRST10_SPEC.md 4.6, adapted to cues)

    @Test fun claimThenThreatWithDemandWithinMinutesIsUrgent() {
        val d = decide("i have your pictures" to 0, "pay me 200 euros or i send them to all your friends" to 2)
        assertEquals(Decision.Urgent(Scenario.SEXTORTION), d.last())
    }

    @Test fun oneMessageWithThreatDemandAndDeadlineIsUrgent() {
        val d = decide("i have your pictures. pay me 200 euros by tonight or i send them to all your friends" to 0)
        assertEquals(Decision.Urgent(Scenario.SEXTORTION), d.last())
    }

    @Test fun theSameScriptSpreadOverHoursAsksInsteadOfUrgent() {
        val d = decide("i have your pictures" to 0, "pay me 200 euros or i tell all your friends" to 180)
        assertTrue(d.last().toString(), d.last() is Decision.CheckIn || d.last() is Decision.Peek)
        assertFalse(d.last() is Decision.Urgent)
    }

    @Test fun aChildReplyInBetweenDoesNotHideTheScript() {
        val flags = engine()
        val risk = risk()
        flags.assess(incoming("i have your pictures", at = 0))
        flags.assess(outgoing("please dont"))
        val a = flags.assess(incoming("pay me 200 euros or i send them to all your friends", at = 2 * min))
        assertEquals(Decision.Urgent(Scenario.SEXTORTION), risk.onAssessment("c1", AppId.INSTAGRAM, false, a, 2 * min))
    }

    @Test fun inAGroupTheScriptSplitOverTwoMessagesIsNotUrgent() {
        val d = decide("i have your pictures" to 0, "pay me 200 euros or i send them to all your friends" to 1, group = true)
        assertFalse(d.last().toString(), d.last() is Decision.Urgent)
    }

    @Test fun harmlessLookalikesGiveNothing() {
        for (text in listOf(
            "hey babygirl",
            "send me a pic",
            "send me 5 euros for the pizza",
            "i'll destroy you in fortnite lol",
            "i have your pics from the party, sending now",
            "you have 1 hour to finish the slides",
        )) {
            assertEquals(text, Decision.None, decide(text to 0).last())
        }
    }

    // ---- fusion

    @Test fun ruleHitWithModelBackingIsStrong() {
        val f = CueFusion.fuse(setOf("share_threat"), probs(StageLabel.THREAT_EXPOSE to 0.2f).toList(), fusionOn)
        assertEquals(setOf("share_threat"), f.cues)
        assertEquals(setOf("share_threat"), f.strong)
        assertTrue(f.modelOnly.isEmpty())
    }

    @Test fun ruleHitWithoutModelBackingStaysACue() {
        val f = CueFusion.fuse(setOf("share_threat"), probs().toList(), fusionOn)
        assertEquals(setOf("share_threat"), f.cues)
        assertTrue(f.strong.isEmpty())
    }

    @Test fun modelAddsACueOnlyAboveTheHighThresholdAndOnlyForPreciseLabels() {
        val below = CueFusion.fuse(emptySet(), probs(StageLabel.PAYMENT_DEMAND to 0.93f).toList(), fusionOn)
        assertTrue(below.cues.isEmpty())
        val above = CueFusion.fuse(emptySet(), probs(StageLabel.PAYMENT_DEMAND to 0.95f).toList(), fusionOn)
        assertEquals(setOf("payment_demand"), above.modelOnly)
        val confirmOnly = CueFusion.fuse(emptySet(), probs(StageLabel.HAS_MATERIAL_CLAIM to 0.99f, StageLabel.GENERAL_THREAT to 0.99f).toList(), fusionOn)
        assertTrue(confirmOnly.cues.isEmpty())
    }

    @Test fun theBundledFusionFileIsValidAndStartsInShadowMode() {
        val file = listOf("../../text-model/fusion.json", "../text-model/fusion.json").map(::File).first(File::exists)
        val config = FusionConfig.fromJson(file.readText(Charsets.UTF_8))
        assertEquals(FusionMode.SHADOW, config.mode)
        assertTrue(config.labels.values.all { it.cue in realCues.names })
        // Labels that are not precise enough may confirm but never add (SPEC-v2.1.md 1.3).
        assertNull(config.labels.getValue(StageLabel.HAS_MATERIAL_CLAIM).tauHigh)
        assertNull(config.labels.getValue(StageLabel.GENERAL_THREAT).tauHigh)
        assertTrue(config.labels.values.all { it.tauHigh == null || it.tauHigh >= 0.5f })
    }

    // ---- the model inside the engine

    @Test fun shadowModeReportsScoresButChangesNothing() {
        val model = StageModel { probs(StageLabel.PAYMENT_DEMAND to 0.99f) }
        val plain = engine().assess(incoming("transfer it today"))
        val shadow = engine(model, fusionOn.copy(mode = FusionMode.SHADOW)).assess(incoming("transfer it today"))
        assertEquals(plain.cues, shadow.cues)
        assertNull(shadow.strongCues)
        assertNotNull(shadow.modelScores)
    }

    @Test fun modelOnlyCueCountsHalfInTheContactScore() {
        val text = "transfer it today" // no rule cue
        assertTrue(realCues.match(text).isEmpty())
        val model = StageModel { probs(StageLabel.PAYMENT_DEMAND to 0.99f) }
        val a = engine(model, fusionOn).assess(incoming(text))
        assertEquals(listOf("payment_demand"), a.cues)
        assertEquals(setOf("payment_demand"), a.modelOnlyCues)
        val risk = risk()
        risk.onAssessment("old", AppId.WHATSAPP, false, Assessment.NO_CUE, 0)
        val later = 15 * 24 * RiskEngine.HOUR // not a new contact any more
        risk.onAssessment("old", AppId.WHATSAPP, false, a, later)
        assertEquals(bundledRiskConfig().weights.getValue("payment_demand") * 0.5, risk.scoreOf("old", later), 1e-9)
    }

    @Test fun urgentNeedsTheModelBehindTheRulesWhenTheModelDecides() {
        val script = "i have your pictures. pay me 200 euros by tonight or i send them to all your friends"
        val silent = StageModel { probs() }
        val backing = StageModel { probs(StageLabel.THREAT_EXPOSE to 0.6f) }
        val unbacked = decide(script to 0, flags = engine(silent, fusionOn)).last()
        assertEquals("rules say yes, model silent", Decision.CheckIn(Scenario.SEXTORTION), unbacked)
        assertEquals(Decision.Urgent(Scenario.SEXTORTION), decide(script to 0, flags = engine(backing, fusionOn)).last())
    }

    @Test fun aFailingModelFallsBackToRulesAlone() {
        val script = "i have your pictures. pay me 200 euros by tonight or i send them to all your friends"
        val broken = StageModel { error("model crashed") }
        val flags = engine(broken, fusionOn)
        assertEquals(Decision.Urgent(Scenario.SEXTORTION), decide(script to 0, flags = flags).last())
        assertTrue(flags.modelFailed)
        assertEquals(FusionMode.OFF, flags.modelMode)
    }

    @Test fun aModelThatCannotAnswerFallsBackToRulesAlone() {
        val flags = engine(StageModel { null }, fusionOn)
        val a = flags.assess(incoming("i have your pictures"))
        assertNull(a.strongCues)
        assertTrue(flags.modelFailed)
    }
}
