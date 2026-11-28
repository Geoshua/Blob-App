package com.geoshua.childsafety.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenExtractorTest {
    private val extractor = ScreenExtractor()
    private fun extract(app: AppId, root: UiNode) = extractor.extract(app, root, 1080, 2400)

    @Test fun readsTitleAndBubblesWithDirectionFromGeometry() {
        val screen = extract(
            AppId.SNAPCHAT,
            screenOf(
                text("lena_08", 160, 90, 500, 150),
                text("Today", 480, 300, 600, 340),
                text("hey bist du allein?", 40, 400, 520, 470),
                text("12:31", 40, 475, 110, 500),
                text("ja warum", 760, 560, 1040, 630),
                text("sag es niemandem ok", 40, 700, 560, 770),
                input(2200),
            ),
        )!!
        assertEquals("lena_08", screen.title)
        assertEquals(
            listOf(
                Bubble("hey bist du allein?", Direction.INCOMING),
                Bubble("ja warum", Direction.OUTGOING),
                Bubble("sag es niemandem ok", Direction.INCOMING),
            ),
            screen.bubbles,
        )
    }

    @Test fun screensWithoutAMessageInputAreNotChats() {
        // A chat list: names and previews, no input field.
        assertNull(extract(AppId.INSTAGRAM, screenOf(
            text("Chats", 40, 90, 300, 150),
            text("lena_08", 160, 400, 500, 450),
            text("hey bist du allein?", 160, 455, 700, 500),
        )))
    }

    @Test fun viewIdHintsWinOverGeometry() {
        val screen = extract(
            AppId.WHATSAPP,
            screenOf(
                text("Back", 10, 90, 100, 150),
                text("Max Mustermann", 160, 90, 600, 150, id = "com.whatsapp:id/conversation_contact_name"),
                text("online", 160, 150, 300, 180),
                text("Messages are end-to-end encrypted", 100, 300, 980, 380),
                text("hi", 40, 500, 200, 560, id = "com.whatsapp:id/message_text"),
                text("14:02", 210, 530, 280, 560, id = "com.whatsapp:id/date"),
                text("hallo", 800, 640, 1040, 700, id = "com.whatsapp:id/message_text"),
                input(2200),
            ),
        )!!
        assertEquals("Max Mustermann", screen.title)
        assertEquals(
            listOf(Bubble("hi", Direction.INCOMING), Bubble("hallo", Direction.OUTGOING)),
            screen.bubbles,
        )
    }

    @Test fun outdatedHintsFallBackToGeometry() {
        val screen = extract(
            AppId.WHATSAPP,
            screenOf(
                text("Max", 160, 90, 600, 150, id = "com.whatsapp:id/renamed_title"),
                text("hi", 40, 500, 200, 560, id = "com.whatsapp:id/renamed_text"),
                input(2200),
            ),
        )!!
        assertEquals("Max", screen.title)
        assertEquals(listOf(Bubble("hi", Direction.INCOMING)), screen.bubbles)
    }

    @Test fun textBelowTheInputAndTheInputItselfAreNotMessages() {
        val screen = extract(
            AppId.DISCORD,
            screenOf(
                text("max", 160, 90, 600, 150),
                text("hi", 40, 500, 200, 560),
                input(1400),
                text("q", 20, 1600, 100, 1700),
                text("w", 120, 1600, 200, 1700),
            ),
        )!!
        assertEquals(listOf("hi"), screen.bubbles.map { it.text })
    }

    @Test fun nestedNodesAreFound() {
        val nested = UiNode(
            bounds = Box(0, 0, 1080, 2400),
            children = listOf(
                UiNode(bounds = Box(0, 0, 1080, 200), children = listOf(text("max", 160, 90, 600, 150))),
                UiNode(bounds = Box(0, 200, 1080, 2200), children = listOf(
                    UiNode(bounds = Box(0, 480, 1080, 580), children = listOf(text("hi", 40, 500, 200, 560))),
                )),
                input(2200),
            ),
        )
        assertEquals(listOf("hi"), extract(AppId.TELEGRAM, nested)!!.bubbles.map { it.text })
    }

    @Test fun centredTextHasUnknownDirection() {
        val screen = extract(AppId.TELEGRAM, screenOf(
            text("max", 160, 90, 600, 150),
            text("Max joined the chat", 340, 500, 740, 560),
            input(2200),
        ))!!
        assertEquals(Direction.UNKNOWN, screen.bubbles.single().direction)
    }

    @Test fun emptyOrBrokenScreensGiveNothing() {
        assertNull(extract(AppId.TELEGRAM, screenOf()))
        assertNull(extract(AppId.TELEGRAM, screenOf(input(2200))))
        assertNull(extractor.extract(AppId.TELEGRAM, screenOf(text("a", 1, 1, 2, 2), input(5)), 0, 0))
    }
}
