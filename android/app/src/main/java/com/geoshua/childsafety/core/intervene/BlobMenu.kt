package com.geoshua.childsafety.core.intervene

/**
 * The blob's menu (SPEC-v2.1.md 7): the actions First10 had on its home screen, reachable from
 * the blob without walking through the guide. Each one also exists as a step of the guide.
 */
enum class BlobMenuItem {
    /** "Show me what to do": the guide from its first step. */
    GUIDE,

    /** "Save this chat": capture mode. Nothing is saved until the child taps "Save this view". */
    SAVE,

    /** The police report: filled from the saved chat if there is one, typed otherwise. */
    REPORT,

    /** NCMEC's Take It Down, opened in the browser: stops a picture from spreading. */
    TAKE_IT_DOWN,

    /** The app's "Who can help" page. */
    HELP,

    /** Nummer gegen Kummer, 116 111. */
    CALL_HELPLINE,

    /** Police emergency number, 110. */
    CALL_EMERGENCY,
}

object BlobMenu {
    /** First10's order: the guide, evidence, the report, Take It Down, then the people to talk to. */
    fun items(inGuide: Boolean): List<BlobMenuItem> =
        BlobMenuItem.entries.filter { it != BlobMenuItem.GUIDE || !inGuide }

    /** The only numbers the menu dials; the same two the guide may dial. */
    fun number(item: BlobMenuItem): String? = when (item) {
        BlobMenuItem.CALL_HELPLINE -> "116111"
        BlobMenuItem.CALL_EMERGENCY -> "110"
        else -> null
    }
}
