package com.geoshua.childsafety.core.intervene

import com.geoshua.childsafety.core.guide.Guide
import com.geoshua.childsafety.core.guide.Openers
import com.geoshua.childsafety.core.questionnaire.Tree
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC-v2.1.md 7: the blob's menu and the shortcut into the guide. */
class BlobMenuTest {
    private val assets = File("src/main/assets")

    private fun session(urgent: Boolean) = CheckInSession(
        Tree.fromJson(File(assets, "questionnaire/sextortion.en.json").readText(Charsets.UTF_8)),
        Guide.fromJson(File(assets, "guide/sextortion.en.json").readText(Charsets.UTF_8)),
        Openers.fromJson(File(assets, "guide/openers.en.json").readText(Charsets.UTF_8)),
        "sextortion", urgent,
    )

    @Test fun menuFollowsFirst10sOrder() {
        assertEquals(
            listOf(
                BlobMenuItem.GUIDE, BlobMenuItem.SAVE, BlobMenuItem.REPORT, BlobMenuItem.TAKE_IT_DOWN,
                BlobMenuItem.HELP, BlobMenuItem.CALL_HELPLINE, BlobMenuItem.CALL_EMERGENCY,
            ),
            BlobMenu.items(inGuide = false),
        )
    }

    @Test fun insideTheGuideTheMenuDoesNotOfferTheGuide() {
        val items = BlobMenu.items(inGuide = true)
        assertFalse(BlobMenuItem.GUIDE in items)
        assertEquals(BlobMenuItem.SAVE, items.first())
    }

    @Test fun menuDialsOnlyTheTwoNumbersTheGuideMayDial() {
        val numbers = BlobMenuItem.entries.mapNotNull(BlobMenu::number)
        assertEquals(listOf("116111", "110"), numbers)
        assertTrue(Guide.NUMBERS.containsAll(numbers))
        assertNull(BlobMenu.number(BlobMenuItem.REPORT))
    }

    @Test fun showGuideOpensTheFirstStepFromTheOpenerAndFromAQuestion() {
        for (urgent in listOf(true, false)) {
            val s = session(urgent)
            assertFalse(s.inGuide)
            s.showGuide()
            assertTrue(s.inGuide)
            val step = s.screen as Screen.Step
            assertEquals(0, step.index)
            assertEquals("calm", step.step.id)
        }
    }

    @Test fun showGuideLeavesAGuideInProgressAlone() {
        val s = session(urgent = true)
        s.answerOpener(OpenerAnswer.YES)
        var guard = 0
        while ((s.screen as Screen.Step).index == 0 && guard++ < 10) {
            val step = s.screen as Screen.Step
            s.act(step.step.actions.first { it.kind == com.geoshua.childsafety.core.guide.ActionKind.NEXT })
        }
        val before = s.screen
        s.showGuide()
        assertEquals(before, s.screen)
    }
}
