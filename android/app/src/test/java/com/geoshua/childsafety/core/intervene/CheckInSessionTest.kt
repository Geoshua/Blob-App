package com.geoshua.childsafety.core.intervene

import com.geoshua.childsafety.core.guide.ActionKind
import com.geoshua.childsafety.core.guide.Guide
import com.geoshua.childsafety.core.guide.Openers
import com.geoshua.childsafety.core.questionnaire.Outcome
import com.geoshua.childsafety.core.questionnaire.QFlag
import com.geoshua.childsafety.core.questionnaire.Tree
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

val testGuide: Guide = Guide.fromJson(
    """{ "id": "sextortion.en", "version": 1, "draft": true, "steps": [
      { "id": "calm", "icon": "heart", "title": "Slow breath", "body": "Not your fault.",
        "extra": { "if_cue": "deadline", "text": "No need to rush." },
        "actions": [ {"kind": "next", "label": "Next"}, {"kind": "jump", "to": "support", "label": "Talk to someone now"} ] },
      { "id": "dont_pay", "icon": "ban", "title": "Don't pay", "body": "Don't reply.",
        "actions": [ {"kind": "next", "label": "Got it"} ] },
      { "id": "take_it_down", "icon": "image-off", "title": "Stop the pictures", "body": "Take It Down.",
        "show_if": { "any_flag": ["image_sent"], "or_unsure_on": "q3" },
        "actions": [ {"kind": "take_it_down", "label": "Open Take It Down"}, {"kind": "next", "label": "Next"} ] },
      { "id": "support", "icon": "users", "title": "Not alone", "body": "Call 116 111.",
        "front_if_flag": "wants_adult", "front_title": "Who can you talk to?",
        "actions": [ {"kind": "call", "number": "116111", "label": "Call 116 111"}, {"kind": "done", "label": "Done"} ] }
    ] }""",
)

val testOpeners: Openers = Openers.fromJson(
    """{ "draft": true, "yes": "Yes", "no": "No", "unsure": "I'm not sure", "no_end": "Okay. Thanks for checking.",
         "finished": "You did the important steps.",
         "openers": { "sextortion": "Hey, this looks like it could be someone pressuring you with pictures. Is that right?" } }""",
)

class CheckInSessionTest {
    private val tree = Tree.fromJson(File("src/main/assets/questionnaire/sextortion.en.json").readText(Charsets.UTF_8))

    private fun session(urgent: Boolean, cues: Set<String> = emptySet()) =
        CheckInSession(tree, testGuide, testOpeners, "sextortion", urgent, cues)

    private fun stepIds(s: CheckInSession): List<String> {
        val ids = ArrayList<String>()
        while (true) {
            val screen = s.screen as? Screen.Step ?: break
            if (ids.lastOrNull() != screen.step.id) ids += screen.step.id // a long step has several cards
            val forward = screen.step.actions.first { it.kind == ActionKind.NEXT || it.kind == ActionKind.DONE }
            s.act(forward)
        }
        return ids
    }

    @Test
    fun checkInStartsWithQuestionOne() {
        val s = session(urgent = false)
        val q = s.screen as Screen.Question
        assertEquals(1, q.number)
        assertFalse(q.canGoBack)
    }

    @Test
    fun urgentStartsWithTheOpener() {
        val o = session(urgent = true).screen as Screen.Opener
        assertTrue(o.text.startsWith("Hey, this looks like"))
    }

    @Test
    fun openerYesGoesStraightIntoTheGuide() {
        val s = session(urgent = true)
        s.answerOpener(OpenerAnswer.YES)
        val step = s.screen as Screen.Step
        assertEquals("calm", step.step.id)
        assertEquals(0, step.index)
        assertTrue(QFlag.THREAT_MADE in s.flags)
        // No picture question was asked. That is not a "no": Take It Down is offered, as for
        // "I don't know" (SPEC-v2.1.md 2).
        assertEquals(listOf("calm", "dont_pay", "take_it_down", "support"), stepIds(s))
        assertTrue(s.screen is Screen.Finished)
    }

    @Test
    fun openerNoEndsKindly() {
        val s = session(urgent = true)
        s.answerOpener(OpenerAnswer.NO)
        val e = s.screen as Screen.Ending
        assertEquals(Outcome.ALL_OK, e.outcome)
        assertEquals(listOf("Okay. Thanks for checking."), e.lines)
    }

    @Test
    fun openerNotSureAsksTheQuestions() {
        val s = session(urgent = true)
        s.answerOpener(OpenerAnswer.UNSURE)
        assertEquals(1, (s.screen as Screen.Question).number)
    }

    @Test
    fun needsHelpGoesIntoTheGuideWithoutAnEndingScreen() {
        val s = session(urgent = false)
        s.answer(0) // pressure: yes
        s.answer(0) // money: yes
        s.answer(0) // picture sent: yes
        s.answer(1) // adult: no
        assertEquals(listOf("calm", "dont_pay", "take_it_down", "support"), stepIds(s))
    }

    @Test
    fun takeItDownAlsoShowsWhenThePictureQuestionWasNotAnswered() {
        val s = session(urgent = false)
        s.answer(0); s.answer(1)
        s.answer(2) // picture sent: don't know / don't want to say
        s.answer(1)
        assertTrue("take_it_down" in stepIds(s))
    }

    @Test
    fun takeItDownIsSkippedWhenNoPictureWasSent() {
        val s = session(urgent = false)
        s.answer(0); s.answer(1); s.answer(1); s.answer(1)
        val first = s.screen as Screen.Step
        assertEquals(3, first.count) // the dots count only the steps that are shown
        assertFalse("take_it_down" in stepIds(s))
    }

    @Test
    fun wantingAnAdultPutsSupportFirst() {
        val s = session(urgent = false)
        s.answer(0); s.answer(1); s.answer(1)
        s.answer(0) // adult: yes
        val first = s.screen as Screen.Step
        assertEquals("support", first.step.id)
        assertEquals("Who can you talk to?", first.step.title)
    }

    @Test
    fun deadlineNoteOnlyWithTheCue() {
        val with = session(urgent = true, cues = setOf("deadline")).also { it.answerOpener(OpenerAnswer.YES) }
        assertEquals("No need to rush.", (with.screen as Screen.Step).extra)
        val without = session(urgent = true).also { it.answerOpener(OpenerAnswer.YES) }
        assertNull((without.screen as Screen.Step).extra)
    }

    @Test
    fun longTextIsCutIntoShortCardsAtSentenceEnds() {
        assertEquals(listOf("Short one. And two."), Cards.split("Short one. And two."))
        val long = "Take It Down makes a fingerprint of your picture on your phone. The picture itself is never uploaded. " +
            "Platforms like Instagram can then find it and take it down. It does not work for WhatsApp."
        val cards = Cards.split(long)
        assertEquals(2, cards.size)
        assertTrue(cards.all { it.length <= Cards.MAX_CHARS })
        assertEquals(long, cards.joinToString(" "))
        // One sentence longer than a card stays whole.
        val one = "a".repeat(150) + "."
        assertEquals(listOf(one), Cards.split(one))
    }

    @Test
    fun deadlineNoteIsItsOwnCardAndButtonsWaitForTheLastCard() {
        val s = session(urgent = true, cues = setOf("deadline"))
        s.answerOpener(OpenerAnswer.YES)
        val first = s.screen as Screen.Step
        assertEquals(0 to 2, first.page to first.pages)
        assertFalse(first.lastPage)
        assertFalse(first.isNote)
        s.act(first.step.actions.first { it.kind == ActionKind.NEXT })
        val note = s.screen as Screen.Step
        assertEquals("calm", note.step.id)
        assertTrue(note.isNote && note.lastPage && note.canGoBack)
        assertEquals("No need to rush.", note.text)
        assertEquals(emptyList<String>(), VoiceScript.forScreen(note)) // read once, on the first card
        assertTrue(s.back())
        assertEquals(0, (s.screen as Screen.Step).page)
        s.act(first.step.actions.first { it.kind == ActionKind.NEXT })
        s.act(first.step.actions.first { it.kind == ActionKind.NEXT })
        assertEquals("dont_pay", (s.screen as Screen.Step).step.id)
    }

    @Test
    fun jumpBackAndExternalActions() {
        val s = session(urgent = true)
        s.answerOpener(OpenerAnswer.YES)
        val calm = (s.screen as Screen.Step).step
        assertNull(s.act(calm.actions.first { it.kind == ActionKind.JUMP }))
        val support = s.screen as Screen.Step
        assertEquals("support", support.step.id)
        assertTrue(s.back())
        assertEquals("take_it_down", (s.screen as Screen.Step).step.id)
        // A call is handed to the caller; the step stays.
        s.act((s.screen as Screen.Step).step.actions.first { it.kind == ActionKind.NEXT })
        val call = (s.screen as Screen.Step).step.actions.first { it.kind == ActionKind.CALL }
        assertNotNull(s.act(call))
        assertEquals("support", (s.screen as Screen.Step).step.id)
    }

    @Test
    fun unsureEndingCanStartTheGuide() {
        val s = session(urgent = false)
        s.answer(2) // pressure: don't know
        assertEquals(Outcome.UNSURE, (s.screen as Screen.Ending).outcome)
        s.startGuide()
        assertEquals("calm", (s.screen as Screen.Step).step.id)
    }

    @Test
    fun backThroughTheQuestions() {
        val s = session(urgent = false)
        assertFalse(s.back())
        s.answer(0)
        assertTrue(s.back())
        assertEquals(1, (s.screen as Screen.Question).number)
    }

    @Test
    fun voiceScriptReadsWhatIsOnScreen() {
        val s = session(urgent = true, cues = setOf("deadline"))
        assertEquals(4, VoiceScript.forScreen(s.screen).size) // opener + three answers
        s.answerOpener(OpenerAnswer.YES)
        assertEquals(listOf("Slow breath", "Not your fault.", "No need to rush."), VoiceScript.forScreen(s.screen))
    }

    @Test
    fun guideValidatorCatchesMistakes() {
        assertEquals(emptyList<String>(), testGuide.validate())
        val broken = Guide.fromJson(
            """{ "id": "x", "version": 1, "steps": [
              { "id": "a", "icon": "skull", "title": "t", "body": "b", "show_if": {"any_flag": ["made_up"]},
                "actions": [ {"kind": "call", "number": "0900123", "label": "Call"}, {"kind": "jump", "to": "nowhere", "label": "Go"} ] } ] }""",
        )
        val errors = broken.validate()
        assertTrue(errors.any { "unknown icon" in it })
        assertTrue(errors.any { "unknown flag" in it })
        assertTrue(errors.any { "not allowed" in it })
        assertTrue(errors.any { "missing step" in it })
        assertTrue(errors.any { "no way forward" in it })
    }
}
