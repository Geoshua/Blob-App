package com.geoshua.childsafety.core.risk

import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.detect.Assessment
import com.geoshua.childsafety.core.detect.incoming
import com.geoshua.childsafety.core.detect.newEngine
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bundled config (tests run in android/app). */
fun bundledRiskConfig(capsEnabled: Boolean = true): RiskConfig =
    RiskConfig.fromJson(File("src/main/assets/risk/config.json").readText(Charsets.UTF_8), capsEnabled)

class RiskEngineTest {
    private val h = RiskEngine.HOUR

    private fun cues(vararg c: String, flagged: Boolean = false, window: Set<String> = c.toSet()) =
        Assessment(scored = true, confidence = 0.0, flagged = flagged, type = null, cues = c.toList(), windowCues = window)

    private fun engine(caps: Boolean = true) = RiskEngine(bundledRiskConfig(caps))

    @Test
    fun noCueGivesNone() {
        assertEquals(Decision.None, engine().onAssessment("c", AppId.WHATSAPP, false, Assessment.NO_CUE, 0))
    }

    @Test
    fun outgoingIsIgnored() {
        assertEquals(Decision.None, engine().onAssessment("c", AppId.WHATSAPP, false, Assessment.NOT_SCORED, 0))
    }

    @Test
    fun threatToShareWithPaymentIsUrgentSextortion() {
        val d = engine().onAssessment(
            "c", AppId.INSTAGRAM, false,
            cues("payment_demand", window = setOf("image_ref", "share_threat", "payment_demand")), 0,
        )
        assertEquals(Decision.Urgent(Scenario.SEXTORTION), d)
    }

    @Test
    fun urgentIgnoresCapsAndTrust() {
        val e = engine()
        e.markTrusted("c", 0)
        e.onShown("c", 0)
        val d = e.onAssessment("c", AppId.INSTAGRAM, false, cues("deadline", window = setOf("image_ref", "share_threat", "deadline")), h)
        assertTrue(d is Decision.Urgent)
    }

    @Test
    fun flaggedMessageOnlyPeeks() {
        val d = engine().onAssessment("c", AppId.WHATSAPP, false, cues("silence", "age_probe", flagged = true), 0)
        assertEquals(Decision.Peek(Scenario.GROOMING_SIGNS), d)
    }

    @Test
    fun scoreAccumulatesToPeekThenCheckIn() {
        val e = engine()
        // New contact: weight x1.5. meet_push 0.6 + alone_probe 0.5 = 1.1 * 1.5 = 1.65 < 2.0
        assertEquals(Decision.None, e.onAssessment("c", AppId.WHATSAPP, false, cues("meet_push", "alone_probe"), 0))
        // + gift_offer 0.5 * 1.5 = 2.4 >= 2.0 peek
        assertEquals(Decision.Peek(Scenario.MEETING), e.onAssessment("c", AppId.WHATSAPP, false, cues("gift_offer", window = setOf("meet_push", "alone_probe", "gift_offer")), 1))
        // + photo_request 0.7 * 1.5 = 3.45: still a peek
        assertTrue(e.onAssessment("c", AppId.WHATSAPP, false, cues("photo_request", window = setOf("meet_push", "photo_request")), 2) is Decision.Peek)
        // + silence 0.5 * 1.5 = 4.2, + flattery_isolation 0.4 * 1.5 = 4.8 >= 4.5 check-in
        e.onAssessment("c", AppId.WHATSAPP, false, cues("silence", window = setOf("meet_push", "silence")), 3)
        val d = e.onAssessment("c", AppId.WHATSAPP, false, cues("flattery_isolation", window = setOf("meet_push", "flattery_isolation")), 4)
        assertEquals(Decision.CheckIn(Scenario.MEETING), d)
    }

    @Test
    fun scoreHalvesEveryHalfLife() {
        val e = engine()
        e.onAssessment("c", AppId.WHATSAPP, false, cues("share_threat"), 0)
        val start = e.scoreOf("c", 0)
        assertEquals(start / 2, e.scoreOf("c", 48 * h), 1e-9)
        assertEquals(start / 4, e.scoreOf("c", 96 * h), 1e-9)
    }

    @Test
    fun groupChatsAndKnownContactsWeighLess() {
        val e = engine()
        e.onAssessment("new", AppId.WHATSAPP, false, cues("share_threat"), 0)
        e.onAssessment("group", AppId.WHATSAPP, true, cues("share_threat"), 0)
        e.onAssessment("old", AppId.WHATSAPP, false, cues(), 0)
        e.onAssessment("old", AppId.WHATSAPP, false, cues("share_threat"), 15 * 24 * h)
        assertEquals(1.5, e.scoreOf("new", 0), 1e-9)
        assertEquals(0.75, e.scoreOf("group", 0), 1e-9)
        assertEquals(1.0, e.scoreOf("old", 15 * 24 * h), 1e-9)
    }

    @Test
    fun oneCheckInPerContactPerDay() {
        val e = engine()
        assertTrue(e.onAssessment("c", AppId.WHATSAPP, false, cues("silence", flagged = true), 0) != Decision.None)
        e.onShown("c", 0)
        assertEquals(Decision.None, e.onAssessment("c", AppId.WHATSAPP, false, cues("silence", flagged = true), 23 * h))
        assertTrue(e.onAssessment("c", AppId.WHATSAPP, false, cues("silence", flagged = true), 25 * h) != Decision.None)
    }

    @Test
    fun twoCheckInsPerWeekInTotal() {
        val e = engine()
        e.onShown("a", 0)
        e.onShown("b", h)
        assertEquals(Decision.None, e.onAssessment("c", AppId.WHATSAPP, false, cues("silence", flagged = true), 2 * h))
        assertTrue(e.onAssessment("c", AppId.WHATSAPP, false, cues("silence", flagged = true), 8 * 24 * h) != Decision.None)
    }

    @Test
    fun trustedContactIsNotAskedForAWeek() {
        val e = engine()
        e.markTrusted("c", 0)
        assertEquals(Decision.None, e.onAssessment("c", AppId.WHATSAPP, false, cues("silence", flagged = true), 6 * 24 * h))
        assertTrue(e.onAssessment("c", AppId.WHATSAPP, false, cues("silence", flagged = true), 8 * 24 * h) != Decision.None)
    }

    @Test
    fun capsOffInDemo() {
        val e = engine(caps = false)
        e.onShown("c", 0)
        e.markTrusted("c", 0)
        assertTrue(e.onAssessment("c", AppId.WHATSAPP, false, cues("silence", flagged = true), 1) != Decision.None)
    }

    @Test
    fun stateSurvivesRestartWithoutText() {
        val store = RiskStore.InMemory()
        val e = RiskEngine(bundledRiskConfig(), store)
        e.onAssessment("c", AppId.WHATSAPP, false, cues("silence", flagged = true), 0)
        e.onShown("c", 0)
        val again = RiskEngine(bundledRiskConfig(), store)
        assertEquals(e.scoreOf("c", h), again.scoreOf("c", h), 1e-9)
        assertEquals(Decision.None, again.onAssessment("c", AppId.WHATSAPP, false, cues("silence", flagged = true), h))
        val json = store.load().toJson()
        assertEquals(setOf("version", "contacts", "check_ins"), JSONObject(json).keys().asSequence().toSet())
    }

    @Test
    fun scenarioFollowsCues() {
        assertEquals(Scenario.SEXTORTION, RiskEngine.scenarioFor(setOf("image_ref", "share_threat"), null))
        assertEquals(Scenario.MEETING, RiskEngine.scenarioFor(setOf("meet_push"), null))
        assertEquals(Scenario.IMAGE_PRESSURE, RiskEngine.scenarioFor(setOf("photo_request"), null))
        assertEquals(Scenario.GROOMING_SIGNS, RiskEngine.scenarioFor(setOf("silence", "age_probe"), null))
        assertEquals(Scenario.UNSURE, RiskEngine.scenarioFor(setOf("threat_violence"), null))
    }

    /** SPEC-app.md 6: no benign persona conversation may reach a check-in (real cues, rules and engine, caps on). */
    @Test
    fun benignPersonaChatsNeverCheckIn() {
        val dir = listOf("../../text-model/eval/personas", "../text-model/eval/personas").map(::File).first(File::exists)
        val files = dir.listFiles { f -> f.name.startsWith("benign") && f.name.endsWith(".jsonl") }!!
        assertTrue(files.isNotEmpty())
        var chats = 0
        val hits = ArrayList<String>()
        for (file in files) for (line in file.readLines(Charsets.UTF_8).filter(String::isNotBlank)) {
            val conv = JSONObject(line)
            val id = conv.getString("conv_id")
            val flags = newEngine()
            val risk = RiskEngine(bundledRiskConfig(capsEnabled = true))
            val messages = conv.getJSONArray("messages")
            chats++
            for (i in 0 until messages.length()) {
                val m = messages.getJSONObject(i)
                if (m.getString("from") == "child") continue
                val a = flags.assess(incoming(m.getString("text"), contact = id, at = i * 60_000L))
                val d = risk.onAssessment(id, AppId.WHATSAPP, false, a, i * 60_000L)
                if (d is Decision.CheckIn || d is Decision.Urgent) {
                    hits += "$id: $d at message $i"
                    break
                }
            }
        }
        assertTrue("checked $chats chats", chats > 10)
        assertTrue("benign chats reached a check-in:\n${hits.joinToString("\n")}", hits.isEmpty())
    }
}
