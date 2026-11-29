package com.geoshua.childsafety.core.evidence

import java.security.PublicKey

/** One line of chat text that was on screen. [sender] is "OTHER" or "SELF". */
data class VisibleMessage(val sender: String, val text: String, val shownTime: String?)

/**
 * What the phone knows about "now" (SPEC-v2.md 7, "Time, offline"). The app has no internet
 * permission, so there is no trusted timestamp. Instead every entry records the phone's clock,
 * whether the network set it, and two values a later clock change cannot touch: the time since
 * boot and the boot count. Together they fix the order of the captures and the gaps between them.
 */
data class CaptureTime(
    val utcMillis: Long,
    val timeZoneId: String,
    /** "Automatic date and time" was switched on. */
    val autoTime: Boolean,
    val elapsedRealtimeMs: Long,
    /** Number of boots of this phone; [UNKNOWN_BOOT_COUNT] if the phone does not tell. */
    val bootCount: Int,
) {
    companion object { const val UNKNOWN_BOOT_COUNT = -1 }
}

/** The clock behind [CaptureTime]; an interface so the log is testable without a phone. */
fun interface TimeSource {
    fun now(): CaptureTime
}

/** Signs entry hashes. On the phone this is a Keystore key that cannot be exported. */
interface Signer {
    fun sign(data: ByteArray): ByteArray
    val publicKey: PublicKey
}

/** One append-only log entry. Everything except the last two fields is hashed and signed. */
data class EvidenceEntry(
    val index: Int,
    val caseId: String,
    val capturedAtUtc: String,
    val timeZone: String,
    val autoTime: Boolean,
    val elapsedRealtimeMs: Long,
    val bootCount: Int,
    val app: String,
    val conversationTitle: String,
    val messagesVisible: List<VisibleMessage>,
    val screenshotSha256: String,
    val textSha256: String,
    val maskedRegions: List<List<Int>>,
    val keptRegions: List<List<Int>>,
    val maskPolicy: String,
    val cueNames: List<String>,
    val prevEntryHash: String,
    val entryHash: String = "",
    val signature: String = "",
)

sealed class VerifyResult {
    data class Ok(val entries: Int) : VerifyResult()
    data class Broken(val index: Int, val reason: String) : VerifyResult()
}
