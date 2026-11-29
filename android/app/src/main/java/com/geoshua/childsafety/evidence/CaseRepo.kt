package com.geoshua.childsafety.evidence

import android.content.Context
import com.geoshua.childsafety.core.evidence.CapturePace
import com.geoshua.childsafety.core.evidence.EvidenceEntry
import com.geoshua.childsafety.core.evidence.EvidenceLog
import com.geoshua.childsafety.core.evidence.VerifyResult
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import java.time.LocalDate

/**
 * The evidence case on disk (SPEC-v2.md 7 "Storage", ported from First10's CaseRepo.kt).
 *
 * This is the one place where the app keeps message content, so the rules are strict:
 *  - app-private, under `noBackupFilesDir`: never in a cloud backup or a device transfer, even
 *    if the manifest's backup rules were changed one day;
 *  - every file AES-256-GCM encrypted with a Keystore key ([EvidenceCrypto]);
 *  - screenshots only arrive as [MaskedPng], which cannot hold unmasked pixels;
 *  - one case at a time, and [deleteAll] removes the files, the plain exports and both keys.
 */
class CaseRepo private constructor(context: Context) {
    private val app = context.applicationContext
    private val dir = File(app.noBackupFilesDir, "evidence_case")
    private val index = File(dir, "case.bin")
    private var signer: KeystoreSigner? = null
    private val entries = ArrayList<EvidenceEntry>()

    var caseId: String = ""
        private set

    /**
     * Plain copies made for handing over (report.pdf, the ZIP). They live in the cache, are
     * wiped after 24 h by the exporter, and go with [deleteAll].
     */
    val exportsDir: File get() = File(app.cacheDir, EXPORTS_DIR)

    init { load() }

    private fun signer() = signer ?: KeystoreSigner().also { signer = it }

    @Synchronized fun entries(): List<EvidenceEntry> = entries.toList()

    @Synchronized fun count(): Int = entries.size

    /**
     * Seals [draft] onto the chain and stores it with its masked screenshot.
     * Returns null, and stores nothing, when the case is full.
     */
    @Synchronized
    fun append(draft: EvidenceEntry, shot: MaskedPng): EvidenceEntry? {
        if (entries.size >= CapturePace.MAX_PER_CASE) return null
        if (caseId.isEmpty()) {
            // A new case never shares a directory with leftovers of an unreadable old one.
            dir.deleteRecursively()
            caseId = "c_${LocalDate.now()}_" + "%04x".format(SecureRandom().nextInt(0x10000))
        }
        val sealed = EvidenceLog.seal(
            draft.copy(caseId = caseId, screenshotSha256 = EvidenceLog.sha256Hex(shot.bytes)),
            entries.lastOrNull(), signer(),
        )
        EvidenceCrypto.write(shotFile(sealed.index), shot.bytes)
        entries.add(sealed)
        try {
            save()
        } catch (e: Exception) {
            // Memory and disk must tell the same story: no entry without its saved log line.
            entries.removeAt(entries.lastIndex)
            shotFile(sealed.index).delete()
            throw e
        }
        return sealed
    }

    /** The masked PNG of entry [i], decrypted; null if it is missing or was changed. */
    @Synchronized fun screenshot(i: Int): ByteArray? = EvidenceCrypto.read(shotFile(i))

    /** "Check evidence": the chain, every signature and every stored screenshot. */
    @Synchronized
    fun verify(): VerifyResult {
        if (entries.isEmpty()) return VerifyResult.Ok(0)
        return EvidenceLog.verify(entries, signer().publicKey) { i ->
            screenshot(i)?.let(EvidenceLog::sha256Hex)
        }
    }

    fun attestationPem(): String = signer().certificateChainPem()

    @Synchronized
    fun logJson(): String = JSONArray().also { a -> entries.forEach { a.put(EvidenceLog.toJson(it)) } }.toString(2)

    /** "Delete everything", in one call. Safe to call when there is no case. */
    @Synchronized
    fun deleteAll() {
        dir.deleteRecursively()
        exportsDir.deleteRecursively()
        entries.clear()
        caseId = ""
        // Without the keys nothing that might survive on the flash can be read or re-signed.
        signer = null
        runCatching { KeystoreSigner.deleteKey() }
        runCatching { EvidenceCrypto.deleteKey() }
    }

    private fun shotFile(i: Int) = File(dir, "shot_$i.bin")

    private fun save() {
        val root = JSONObject().put("caseId", caseId)
            .put("entries", JSONArray().also { a -> entries.forEach { a.put(EvidenceLog.toJson(it)) } })
        EvidenceCrypto.write(index, root.toString().toByteArray())
    }

    private fun load() {
        val bytes = EvidenceCrypto.read(index) ?: return
        try {
            val root = JSONObject(String(bytes))
            val arr = root.getJSONArray("entries")
            for (i in 0 until arr.length()) entries.add(EvidenceLog.fromJson(arr.getJSONObject(i)))
            caseId = root.getString("caseId")
        } catch (e: Exception) {
            entries.clear()
            caseId = ""
        }
    }

    companion object {
        const val EXPORTS_DIR = "report_exports"

        @Volatile private var instance: CaseRepo? = null

        fun get(context: Context): CaseRepo =
            instance ?: synchronized(this) { instance ?: CaseRepo(context).also { instance = it } }
    }
}
