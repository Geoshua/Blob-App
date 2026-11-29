package com.geoshua.childsafety.core.evidence

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Base64

/**
 * The evidence log (SPEC-v2.md 7, ported from First10's EvidenceLog.kt): each entry holds the
 * hash of the one before it, and its own hash is signed. Changing, removing or reordering any
 * entry, or any stored screenshot, breaks [verify].
 */
object EvidenceLog {
    val GENESIS = "0".repeat(64)

    private val UTC = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

    fun utc(millis: Long): String = UTC.format(Instant.ofEpochMilli(millis))

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun hexToBytes(hex: String) = ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    fun textHash(messages: List<VisibleMessage>): String =
        sha256Hex(CanonicalJson.write(messages.map(::messageMap)).toByteArray())

    private fun messageMap(m: VisibleMessage) = mapOf("sender" to m.sender, "text" to m.text, "shownTime" to m.shownTime)

    /** The hashed part of an entry: everything except entryHash and signature. */
    fun body(e: EvidenceEntry): Map<String, Any?> = mapOf(
        "index" to e.index,
        "caseId" to e.caseId,
        "capturedAtUtc" to e.capturedAtUtc,
        "timeZone" to e.timeZone,
        "autoTime" to e.autoTime,
        "elapsedRealtimeMs" to e.elapsedRealtimeMs,
        "bootCount" to e.bootCount,
        "app" to e.app,
        "conversationTitle" to e.conversationTitle,
        "messagesVisible" to e.messagesVisible.map(::messageMap),
        "screenshotSha256" to e.screenshotSha256,
        "textSha256" to e.textSha256,
        "maskedRegions" to e.maskedRegions,
        "keptRegions" to e.keptRegions,
        "maskPolicy" to e.maskPolicy,
        "cueNames" to e.cueNames,
        "prevEntryHash" to e.prevEntryHash,
    )

    fun entryHash(e: EvidenceEntry): String = sha256Hex(CanonicalJson.write(body(e)).toByteArray())

    /** Chains [draft] onto [previous] and signs it. */
    fun seal(draft: EvidenceEntry, previous: EvidenceEntry?, signer: Signer): EvidenceEntry {
        val linked = draft.copy(
            index = (previous?.index ?: -1) + 1,
            prevEntryHash = previous?.entryHash ?: GENESIS,
        )
        val hash = entryHash(linked)
        val sig = Base64.getEncoder().encodeToString(signer.sign(hexToBytes(hash)))
        return linked.copy(entryHash = hash, signature = sig)
    }

    /**
     * Recomputes the chain and checks every signature.
     * [screenshotHash] returns the SHA-256 of the stored picture for an index (null = file missing).
     */
    fun verify(entries: List<EvidenceEntry>, publicKey: PublicKey, screenshotHash: (Int) -> String?): VerifyResult {
        var prev = GENESIS
        entries.forEachIndexed { i, e ->
            if (e.index != i) return VerifyResult.Broken(i, "index")
            if (e.prevEntryHash != prev) return VerifyResult.Broken(i, "chain")
            if (entryHash(e) != e.entryHash) return VerifyResult.Broken(i, "entry hash")
            if (textHash(e.messagesVisible) != e.textSha256) return VerifyResult.Broken(i, "text hash")
            if (screenshotHash(i) != e.screenshotSha256) return VerifyResult.Broken(i, "screenshot")
            val ok = try {
                Signature.getInstance("SHA256withECDSA").run {
                    initVerify(publicKey)
                    update(hexToBytes(e.entryHash))
                    verify(Base64.getDecoder().decode(e.signature))
                }
            } catch (ex: Exception) {
                false
            }
            if (!ok) return VerifyResult.Broken(i, "signature")
            if (i > 0 && !inOrder(entries[i - 1], e)) return VerifyResult.Broken(i, "order")
            prev = e.entryHash
        }
        return VerifyResult.Ok(entries.size)
    }

    /**
     * The offline stand-in for a timestamp server: the boot count never goes down, and within
     * one boot the time since boot never goes down, whatever the wall clock was set to.
     */
    private fun inOrder(a: EvidenceEntry, b: EvidenceEntry): Boolean = when {
        b.bootCount < a.bootCount -> false
        b.bootCount == a.bootCount -> b.elapsedRealtimeMs >= a.elapsedRealtimeMs
        else -> true
    }

    fun toJson(e: EvidenceEntry): JSONObject {
        val msgs = JSONArray()
        for (m in e.messagesVisible) {
            msgs.put(JSONObject().put("sender", m.sender).put("text", m.text).put("shownTime", m.shownTime ?: JSONObject.NULL))
        }
        return JSONObject()
            .put("index", e.index).put("caseId", e.caseId)
            .put("capturedAtUtc", e.capturedAtUtc).put("timeZone", e.timeZone).put("autoTime", e.autoTime)
            .put("elapsedRealtimeMs", e.elapsedRealtimeMs).put("bootCount", e.bootCount)
            .put("app", e.app).put("conversationTitle", e.conversationTitle)
            .put("messagesVisible", msgs)
            .put("screenshotSha256", e.screenshotSha256).put("textSha256", e.textSha256)
            .put("maskedRegions", regions(e.maskedRegions)).put("keptRegions", regions(e.keptRegions))
            .put("maskPolicy", e.maskPolicy).put("cueNames", JSONArray(e.cueNames))
            .put("prevEntryHash", e.prevEntryHash).put("entryHash", e.entryHash)
            .put("signature", e.signature)
    }

    fun fromJson(o: JSONObject): EvidenceEntry {
        val msgs = o.getJSONArray("messagesVisible")
        val cues = o.getJSONArray("cueNames")
        return EvidenceEntry(
            index = o.getInt("index"), caseId = o.getString("caseId"),
            capturedAtUtc = o.getString("capturedAtUtc"), timeZone = o.getString("timeZone"),
            autoTime = o.getBoolean("autoTime"),
            elapsedRealtimeMs = o.getLong("elapsedRealtimeMs"), bootCount = o.getInt("bootCount"),
            app = o.getString("app"), conversationTitle = o.getString("conversationTitle"),
            messagesVisible = List(msgs.length()) {
                val m = msgs.getJSONObject(it)
                VisibleMessage(m.getString("sender"), m.getString("text"), if (m.isNull("shownTime")) null else m.getString("shownTime"))
            },
            screenshotSha256 = o.getString("screenshotSha256"), textSha256 = o.getString("textSha256"),
            maskedRegions = parseRegions(o.getJSONArray("maskedRegions")),
            keptRegions = parseRegions(o.getJSONArray("keptRegions")),
            maskPolicy = o.getString("maskPolicy"),
            cueNames = List(cues.length()) { cues.getString(it) },
            prevEntryHash = o.getString("prevEntryHash"), entryHash = o.getString("entryHash"),
            signature = o.getString("signature"),
        )
    }

    private fun regions(list: List<List<Int>>) = JSONArray().also { arr -> list.forEach { arr.put(JSONArray(it)) } }
    private fun parseRegions(arr: JSONArray) = List(arr.length()) { i ->
        val r = arr.getJSONArray(i)
        List(r.length()) { r.getInt(it) }
    }
}
