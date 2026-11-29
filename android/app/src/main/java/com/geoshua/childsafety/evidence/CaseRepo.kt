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

/** How far the report of a saved chat has got. */
enum class ReportState { NOT_STARTED, STARTED, SAVED }

/** One saved chat, as the list of saved chats and reports shows it. No message text. */
data class CaseSummary(
    val id: String,
    /** Package name of the chat app. */
    val app: String,
    /** The conversation's title as it stood on screen. */
    val title: String,
    val views: Int,
    /** UTC time of the latest saved view, as written in the log. */
    val lastSavedUtc: String,
    val report: ReportState,
)

/**
 * One saved chat on disk: its masked screenshots, its signed log, and the report the child has
 * started for it (SPEC-v2.md 7 "Storage", SPEC-v2.1.md 11; first ported from First10's CaseRepo.kt).
 *
 * This is the one place where the app keeps message content, so the rules are strict:
 *  - app-private, under `noBackupFilesDir`: never in a cloud backup or a device transfer, even
 *    if the manifest's backup rules were changed one day;
 *  - every file AES-256-GCM encrypted with a Keystore key ([EvidenceCrypto]);
 *  - screenshots only arrive as [MaskedPng], which cannot hold unmasked pixels;
 *  - one case per save session and chat: every time the child starts saving, a new case begins,
 *    and a view of another chat never lands in the same case; at most [MAX_CASES] cases;
 *  - [delete] removes one case, [deleteAll] removes every case, the plain exports and both keys.
 *
 * The companion keeps track of the case in use: the one last saved into or last opened.
 */
class CaseRepo private constructor(context: Context, private val root: File, id: String) {
    private val app = context.applicationContext
    private var signer: KeystoreSigner? = null
    private val entries = ArrayList<EvidenceEntry>()

    var caseId: String = id
        private set

    private val dir: File get() = File(root, caseId)
    private val index: File get() = File(dir, INDEX)
    private val reportFile: File get() = File(dir, REPORT)

    /**
     * Plain copies made for handing over (report.pdf, the ZIP). They live in the cache, are
     * wiped after 24 h by the exporter, and go with [deleteAll].
     */
    val exportsDir: File get() = File(app.cacheDir, EXPORTS_DIR)

    init { if (caseId.isNotEmpty()) load() }

    private fun signer() = signer ?: KeystoreSigner().also { signer = it }

    @Synchronized fun entries(): List<EvidenceEntry> = entries.toList()

    @Synchronized fun count(): Int = entries.size

    /** Whether a view of this chat belongs into this case. A case that is still empty takes any chat. */
    @Synchronized
    fun holds(appPackage: String, title: String): Boolean {
        val first = entries.firstOrNull() ?: return caseId.isEmpty()
        return first.app == appPackage && first.conversationTitle == title
    }

    /**
     * Seals [draft] onto the chain and stores it with its masked screenshot.
     * Returns null, and stores nothing, when the case is full.
     */
    @Synchronized
    fun append(draft: EvidenceEntry, shot: MaskedPng): EvidenceEntry? {
        if (entries.size >= CapturePace.MAX_PER_CASE) return null
        if (caseId.isEmpty()) caseId = newId(root)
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

    /**
     * What the child has filled in on the report page so far, so they can stop and come back.
     * Encrypted like everything else in the case. Null if no report was started.
     */
    @Synchronized
    fun report(): JSONObject? = if (caseId.isEmpty()) null else try {
        EvidenceCrypto.read(reportFile)?.let { JSONObject(String(it)) }
    } catch (e: Exception) {
        null
    }

    /** Only for a case that holds a saved chat: a report draft never creates a case by itself. */
    @Synchronized
    fun saveReport(draft: JSONObject) {
        if (caseId.isEmpty() || entries.isEmpty()) return
        EvidenceCrypto.write(reportFile, draft.toString().toByteArray())
    }

    @Synchronized
    fun summary(): CaseSummary? {
        val first = entries.firstOrNull() ?: return null
        val draft = report()
        return CaseSummary(
            id = caseId, app = first.app, title = first.conversationTitle, views = entries.size,
            lastSavedUtc = entries.last().capturedAtUtc,
            report = when {
                draft == null -> ReportState.NOT_STARTED
                draft.optBoolean(REPORT_SAVED) -> ReportState.SAVED
                else -> ReportState.STARTED
            },
        )
    }

    /** Deletes this saved chat and its report. The other cases and the keys stay. */
    @Synchronized
    fun delete() {
        if (caseId.isNotEmpty()) dir.deleteRecursively()
        exportsDir.deleteRecursively()
        entries.clear()
        caseId = ""
        forget(this)
    }

    /** "Delete everything", in one call: every case, the exports and both keys. */
    fun deleteAll() = deleteEverything(app)

    private fun shotFile(i: Int) = File(dir, "shot_$i.bin")

    private fun save() {
        val root = JSONObject().put("caseId", caseId)
            .put("entries", JSONArray().also { a -> entries.forEach { a.put(EvidenceLog.toJson(it)) } })
        EvidenceCrypto.write(index, root.toString().toByteArray())
    }

    private fun load() {
        val bytes = EvidenceCrypto.read(index) ?: return
        try {
            val arr = JSONObject(String(bytes)).getJSONArray("entries")
            for (i in 0 until arr.length()) entries.add(EvidenceLog.fromJson(arr.getJSONObject(i)))
        } catch (e: Exception) {
            entries.clear()
        }
    }

    companion object {
        const val EXPORTS_DIR = "report_exports"

        /** Key in the report draft: the child has saved (exported) the report at least once. */
        const val REPORT_SAVED = "saved"

        /** More saved chats than this are refused: the child deletes one first. */
        const val MAX_CASES = 10

        private const val ROOT = "evidence_cases"
        private const val LEGACY = "evidence_case"
        private const val INDEX = "case.bin"
        private const val REPORT = "report.bin"

        private var current: CaseRepo? = null

        /** A save session has begun: the next saved view opens a new case, whatever was saved before. */
        private var sessionStarting = false

        private fun root(context: Context): File {
            val base = context.applicationContext.noBackupFilesDir
            val root = File(base, ROOT)
            // Before there was a list, the one case lived in a folder of its own: it becomes the first of the list.
            val old = File(base, LEGACY)
            if (old.isDirectory) {
                val id = try {
                    EvidenceCrypto.read(File(old, INDEX))?.let { JSONObject(String(it)).getString("caseId") }
                } catch (e: Exception) {
                    null
                }
                root.mkdirs()
                if (id.isNullOrEmpty() || !old.renameTo(File(root, id))) old.deleteRecursively()
            }
            return root
        }

        private fun ids(root: File): List<String> =
            root.listFiles { f -> f.isDirectory && File(f, INDEX).exists() }
                ?.sortedByDescending { File(it, INDEX).lastModified() }?.map { it.name } ?: emptyList()

        private fun newId(root: File): String {
            val random = SecureRandom()
            while (true) {
                val id = "c_${LocalDate.now()}_" + "%04x".format(random.nextInt(0x10000))
                if (!File(root, id).exists()) return id
            }
        }

        /**
         * The child begins a save session (the capture bar opens). Nothing is created yet: a case
         * only exists once a view is saved into it. The next saved view starts a new case.
         */
        @Synchronized
        fun startSession() {
            sessionStarting = true
        }

        /** The case in use: the one last saved into or opened, else the newest, else a new empty one. */
        @Synchronized
        fun get(context: Context): CaseRepo {
            current?.let { return it }
            val root = root(context)
            val newest = ids(root).firstOrNull()
            return CaseRepo(context, root, newest.orEmpty()).also { current = it }
        }

        /** Makes the case [id] the one in use. Null if it does not exist (any more). */
        @Synchronized
        fun open(context: Context, id: String): CaseRepo? {
            current?.let { if (it.caseId == id) return it }
            val root = root(context)
            if (id.isEmpty() || id !in ids(root)) return null
            return CaseRepo(context, root, id).also { current = it }
        }

        /**
         * The case a new view goes into. Within one save session, views of the same chat share a
         * case; a new session, another chat or a full case starts a new one. Cases of earlier
         * sessions are never added to. Null when there are already [MAX_CASES] saved chats.
         */
        @Synchronized
        fun forChat(context: Context, appPackage: String, title: String): CaseRepo? {
            val now = current
            if (!sessionStarting && now != null && now.count() > 0 &&
                now.holds(appPackage, title) && now.count() < CapturePace.MAX_PER_CASE
            ) return now
            val root = root(context)
            if (ids(root).size >= MAX_CASES) return null
            sessionStarting = false
            return CaseRepo(context, root, "").also { current = it }
        }

        /** Every saved chat, newest first. Decrypts each log: call it off the main thread. */
        @Synchronized
        fun summaries(context: Context): List<CaseSummary> {
            val root = root(context)
            return ids(root).mapNotNull { CaseRepo(context, root, it).summary() }.sortedByDescending { it.lastSavedUtc }
        }

        @Synchronized
        private fun forget(repo: CaseRepo) {
            if (current === repo) current = null
        }

        /** Every case, the plain exports and both keys. Safe to call when nothing is saved. */
        @Synchronized
        fun deleteEverything(context: Context) {
            val app = context.applicationContext
            File(app.noBackupFilesDir, ROOT).deleteRecursively()
            File(app.noBackupFilesDir, LEGACY).deleteRecursively()
            File(app.cacheDir, EXPORTS_DIR).deleteRecursively()
            current = null
            // Without the keys nothing that might survive on the flash can be read or re-signed.
            runCatching { KeystoreSigner.deleteKey() }
            runCatching { EvidenceCrypto.deleteKey() }
        }
    }
}
