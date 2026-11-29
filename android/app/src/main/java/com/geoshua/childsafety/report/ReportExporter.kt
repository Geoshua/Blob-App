package com.geoshua.childsafety.report

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.geoshua.childsafety.core.report.ExportRetention
import com.geoshua.childsafety.core.report.ReportDocument
import com.geoshua.childsafety.core.report.ReportInput
import com.geoshua.childsafety.core.report.StatementText
import com.geoshua.childsafety.evidence.CaseRepo
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Builds report.pdf and evidence_<case>.zip (SPEC-v2.md 8, ported from First10's Exporter).
 *
 * These files are plain, not encrypted, because the child is about to hand them over. So:
 *  - they are only made on an explicit tap on the report page;
 *  - they live in the app cache, which other apps cannot read; another app only gets a file
 *    through the share sheet, as a one-time read grant from the FileProvider;
 *  - [wipeExpired] removes them after 24 h and "Delete everything" removes them at once;
 *  - the screenshots in the ZIP are the stored, already masked PNGs. There is no other kind.
 *
 * [pdf] and [zip] decrypt and render: call them off the main thread.
 */
object ReportExporter {
    const val MIME_PDF = "application/pdf"
    const val MIME_ZIP = "application/zip"

    /**
     * The app has one FileProvider (`${applicationId}.reports`, paths in res/xml/report_paths.xml).
     * It must list the folder `report_exports/` of the cache before [share] can work.
     */
    fun authority(context: Context) = "${context.packageName}.reports"

    fun pdf(context: Context, input: ReportInput, statement: String): File {
        val repo = CaseRepo.get(context)
        val file = File(exportsDir(context, repo), "report.pdf")
        file.writeBytes(pdfBytes(repo, input, statement))
        return file
    }

    fun zip(context: Context, input: ReportInput, statement: String): File {
        val repo = CaseRepo.get(context)
        val entries = repo.entries()
        val file = File(exportsDir(context, repo), "evidence_${repo.caseId.ifEmpty { "case" }}.zip")
        ZipOutputStream(file.outputStream()).use { zip ->
            fun put(path: String, bytes: ByteArray) { zip.putNextEntry(ZipEntry(path)); zip.write(bytes); zip.closeEntry() }
            put("report.pdf", pdfBytes(repo, input, statement))
            put("log.json", repo.logJson().toByteArray())
            for (e in entries) {
                repo.screenshot(e.index)?.let { put("screenshots/shot_%03d.png".format(e.index), it) }
            }
            if (entries.isNotEmpty()) put("keystore_attestation.pem", repo.attestationPem().toByteArray())
            put("VERIFY.txt", (ReportDocument.TIME_STATEMENT + "\n\n" + ReportDocument.VERIFY_STEPS).toByteArray())
        }
        return file
    }

    /**
     * Deletes exports older than 24 h. Cheap; call it when the app starts and when the report
     * page opens, so a forgotten export does not outlive its day.
     */
    fun wipeExpired(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val files = File(context.cacheDir, CaseRepo.EXPORTS_DIR).listFiles() ?: return
        for (f in files) if (ExportRetention.expired(f.lastModified(), nowMs)) f.deleteRecursively()
    }

    /** Opens the share sheet for one export. The child picks where it goes. */
    fun share(activity: Activity, file: File, mime: String) {
        val uri = FileProvider.getUriForFile(activity, authority(activity), file)
        val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        activity.startActivity(Intent.createChooser(send, null))
    }

    /**
     * Opens the Onlinewache portal in the browser. The app itself still has no internet
     * permission; nothing from the report travels with this intent.
     */
    fun openPortal(activity: Activity): Boolean = try {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(StatementText.ONLINEWACHE_PORTAL)))
        true
    } catch (e: Exception) {
        false
    }

    private fun exportsDir(context: Context, repo: CaseRepo): File {
        wipeExpired(context)
        return repo.exportsDir.apply { mkdirs() }
    }

    private fun pdfBytes(repo: CaseRepo, input: ReportInput, statement: String): ByteArray = ReportPdf.bytes(
        ReportDocument.lines(
            caseId = repo.caseId,
            created = StatementText.dateTime(System.currentTimeMillis()),
            input = input,
            statement = statement,
            entries = repo.entries(),
            verified = repo.verify(),
        )
    )
}
