package com.geoshua.childsafety.core.report

/** What the other person threatened to do. */
enum class StatementThreat { PICTURES, HARM }

/**
 * Everything the Onlinewache form asks for (SPEC-v2.md 8). Pure Kotlin.
 *
 * The app fills in what it knows and the child corrects it, so every field is plain text.
 * A fact nobody gave is left blank or null here and shows up as "[bitte ergänzen]" in the
 * report: a police statement must not contain anything the app made up.
 */
data class ReportInput(
    /** Package name of the chat app. */
    val platformPkg: String,
    /** The other account's username or display name. */
    val username: String,
    /** The child's town. */
    val town: String,
    val firstContact: String,
    val firstThreat: String,
    val lastMessage: String,
    /** Null until the child has chosen. */
    val threat: StatementThreat?,
    /** Null until the child has answered; the statement then says nothing about paying. */
    val paid: Boolean?,
    /** Text of the other person's messages, taken from the evidence captures. */
    val otherTexts: List<String>,
    val screenshotCount: Int,
    /** The case number Take It Down gave the child, if they used it and want it in the report. */
    val takeItDownCase: String = "",
)
