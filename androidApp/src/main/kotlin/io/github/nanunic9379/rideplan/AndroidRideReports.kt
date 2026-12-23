package io.github.nanunic9379.rideplan

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import io.github.nanunic9379.rideplan.log.RideReportPdf
import io.github.nanunic9379.rideplan.personal.BikeHistoryPdfActions
import io.github.nanunic9379.rideplan.personal.FolderPick
import io.github.nanunic9379.rideplan.personal.ReportExtras
import io.github.nanunic9379.rideplan.personal.ReportFile
import io.github.nanunic9379.rideplan.personal.ReportFolderRules
import io.github.nanunic9379.rideplan.personal.ReportWriteCheck
import io.github.nanunic9379.rideplan.personal.RideReportActions
import io.github.nanunic9379.rideplan.personal.SavedRideReport
import io.github.nanunic9379.rideplan.profile.BikeHistoryPdfDoc
import io.github.nanunic9379.rideplan.profile.BikeHistoryPdfWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The ride report PDF on Android (#344). The PDF is written to a private temporary file in the
 * cache; it leaves the app only when the rider saves it (system file picker), shares it (one
 * file, readable only by the app they choose) or picks a folder for "Always". That folder is a
 * system permission kept in the app preferences, not in the profile or its backups.
 *
 * Create it while the activity is being constructed: it registers activity results.
 */
class AndroidRideReports(private val activity: ComponentActivity) {
    private var toSave: ReportFile? = null
    private var folderPicked: ((FolderPick) -> Unit)? = null

    private val saveLauncher = activity.registerForActivityResult(ActivityResultContracts.CreateDocument(PDF)) { uri ->
        val file = toSave
        toSave = null
        if (uri != null && file != null) activity.lifecycleScope.launch(Dispatchers.IO) {
            runCatching { activity.contentResolver.openOutputStream(uri, "wt")!!.use { out -> File(file.path).inputStream().use { it.copyTo(out) } } }
        }
    }

    private val folderLauncher = activity.registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val done = folderPicked
        folderPicked = null
        if (uri == null) { done?.invoke(FolderPick.CANCELLED); return@registerForActivityResult }
        // Android 11+ keeps the app out of Download, the top of a storage volume and Android/data (#761).
        val forbidden = Build.VERSION.SDK_INT >= 30 && uri.authority == EXTERNAL_STORAGE &&
            runCatching { ReportFolderRules.refused(DocumentsContract.getTreeDocumentId(uri)) }.getOrDefault(false)
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val kept = !forbidden && runCatching { activity.contentResolver.takePersistableUriPermission(uri, flags) }.isSuccess
        if (kept) {
            release(prefs().getString(FOLDER, null)?.let(Uri::parse)?.takeIf { it != uri })
            prefs().edit().putString(FOLDER, uri.toString()).apply()
            askNotifications()
        }
        done?.invoke(if (kept) FolderPick.CHOSEN else FolderPick.REFUSED)
    }

    /** The notification is how "Always" tells the rider where the PDF went: ask once for it. */
    private val notificationPermission = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val actions = RideReportActions(
        create = { doc, name, rideId, day -> withContext(Dispatchers.IO) { runCatching { write(doc, name, rideId, day) }.getOrNull() } },
        save = { file -> toSave = file; runCatching { saveLauncher.launch(file.name) } },
        share = ::share,
        folder = { folder()?.let(::folderName) },
        pickFolder = { done -> folderPicked = done; runCatching { folderLauncher.launch(null) }.onFailure { folderPicked = null; done(FolderPick.CANCELLED) } },
        saveToFolder = { file, extras -> withContext(Dispatchers.IO) { saveToFolder(file, extras) } },
        forgetFolder = ::forget,
        reportsForRide = { rideId -> withContext(Dispatchers.IO) { listReports(rideId) } },
        existingInFolder = { name -> withContext(Dispatchers.IO) { existingDocument(name) != null } },
        openExisting = ::openExisting,
        shareExisting = ::shareExisting,
    )

    /**
     * The bike history PDF: made in the same private cache folder, shared or saved like a ride report.
     * Nothing is kept: the next PDF replaces it, and the cache is the system's to clear.
     */
    val bikeHistory = BikeHistoryPdfActions(
        create = { doc, name -> withContext(Dispatchers.IO) { runCatching { writeBikeHistory(doc, name) }.getOrNull() } },
        save = { file -> toSave = file; runCatching { saveLauncher.launch(file.name) } },
        share = ::share,
    )

    private fun writeBikeHistory(doc: BikeHistoryPdfDoc, name: String): ReportFile {
        val dir = reportsDir(activity).apply { mkdirs() }
        dir.listFiles { f -> f.name.startsWith(BIKE_HISTORY_PREFIX) }?.forEach { it.delete() }
        val file = File(dir, BIKE_HISTORY_PREFIX + name)
        file.outputStream().buffered().use { BikeHistoryPdfWriter.write(doc, it) }
        return ReportFile(file.path, name)
    }

    private fun prefs() = activity.getSharedPreferences("ride_report", Context.MODE_PRIVATE)

    /** The chosen folder, while the app may still write there. */
    private fun folder(): Uri? {
        val uri = prefs().getString(FOLDER, null)?.let(Uri::parse) ?: return null
        val granted = activity.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission }
        return uri.takeIf { granted }
    }

    private fun folderName(tree: Uri): String = runCatching {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        activity.contentResolver.query(doc, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: tree.lastPathSegment.orEmpty().substringAfterLast(':').substringAfterLast('/')

    /** Finds the exact PDF in the selected output folder; reports are written directly under it. */
    private fun existingDocument(name: String): Uri? = folder()?.let { findInFolder(it, name, PDF) }

    /** A file called [name] directly under [tree], of type [mime] when given (the extra files are matched by name alone). */
    private fun findInFolder(tree: Uri, name: String, mime: String? = null): Uri? {
        return runCatching {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            activity.contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null)?.use { c ->
                val idColumn = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameColumn = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeColumn = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (c.moveToNext()) {
                    if (c.getString(nameColumn) == name && (mime == null || c.getString(mimeColumn) == mime)) {
                        return@runCatching DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(idColumn))
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun openExisting(name: String) {
        val uri = existingDocument(name) ?: return
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, PDF)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { activity.startActivity(Intent.createChooser(view, null)) }
    }

    private fun shareExisting(name: String) {
        val uri = existingDocument(name) ?: return
        runCatching { activity.startActivity(Intent.createChooser(sendIntent(uri), null)) }
    }

    private fun write(doc: io.github.nanunic9379.rideplan.log.RideReportDoc, name: String, rideId: String, day: Long): ReportFile {
        val timestamp = System.currentTimeMillis()
        // Only the newest PDF has to stay in the cache; the archive keeps the comparison copies.
        val tempDir = reportsDir(activity).apply { deleteRecursively(); mkdirs() }
        val file = File(tempDir, "${timestamp}_$name")
        file.outputStream().buffered().use { RideReportPdf.write(doc, it) }
        val archive = File(archiveDir(activity), "${safeId(rideId)}/$day").apply { mkdirs() }
        val archivedPdf = File(archive, "${timestamp}_$name")
        file.copyTo(archivedPdf, overwrite = true)
        val generated = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(timestamp))
        File(archive, "$timestamp.json").writeText(SavedRideReport.of(doc, name, day, timestamp, generated).encode(), Charsets.UTF_8)
        prune(File(archiveDir(activity), safeId(rideId)), keepName = name, keepTimestamp = timestamp)
        return ReportFile(file.path, name)
    }

    private fun safeId(rideId: String) = rideId.replace(Regex("[^A-Za-z0-9_-]"), "_")

    /**
     * Keeps the archive of one ride small: a report generated again under the same name replaces
     * the older copy, and at most [MAX_ARCHIVED_PER_RIDE] reports are kept.
     */
    private fun prune(rideRoot: File, keepName: String, keepTimestamp: Long) {
        val records = rideRoot.walkTopDown().filter { it.isFile && it.extension == "json" }.mapNotNull { json ->
            val saved = runCatching { SavedRideReport.decode(json.readText(Charsets.UTF_8)) }.getOrNull() ?: return@mapNotNull null
            Triple(json, saved, json.parentFile)
        }.sortedByDescending { it.second.createdAt }.toList()
        val drop = records.filter { (_, saved, _) -> saved.name == keepName && saved.createdAt != keepTimestamp } +
            records.filter { (_, saved, _) -> !(saved.name == keepName && saved.createdAt != keepTimestamp) }.drop(MAX_ARCHIVED_PER_RIDE)
        drop.forEach { (json, saved, dir) ->
            json.delete()
            dir?.listFiles { f -> f.name.startsWith("${saved.createdAt}_") }?.forEach { it.delete() }
            if (dir != null && dir != rideRoot && dir.list().isNullOrEmpty()) dir.delete()
        }
    }

    private fun listReports(rideId: String): List<SavedRideReport> {
        val root = File(archiveDir(activity), safeId(rideId))
        fun decoded(s: String) = String(android.util.Base64.decode(s, android.util.Base64.DEFAULT), Charsets.UTF_8)
        return root.walkTopDown().filter { it.isFile && (it.extension == "json" || it.extension == "meta") }.mapNotNull { file ->
            runCatching {
                if (file.extension == "json") return@runCatching SavedRideReport.decode(file.readText(Charsets.UTF_8))
                // Older base64 line format, written before the archive used JSON.
                val f = file.readLines(Charsets.UTF_8)
                if (f.size < 8) return@runCatching null
                SavedRideReport(f[0].toLong(), f[1].toLong(), decoded(f[7]), decoded(f[2]), decoded(f[3]), decoded(f[4]), decoded(f[5]), decoded(f[6]).toInt())
            }.getOrNull()
        }.sortedBy { it.createdAt }.toList()
    }

    private fun share(file: ReportFile) {
        val uri = runCatching { FileProvider.getUriForFile(activity, "${activity.packageName}.files", File(file.path)) }.getOrNull() ?: return
        activity.startActivity(Intent.createChooser(sendIntent(uri), null))
    }

    /**
     * Saves the PDF and then the extra files into the chosen folder (#761), in one flat folder with
     * the same base name. Every write is checked and retried once; false means the folder is gone or
     * a file did not make it, and the rider gets the folder error. Runs off the main thread.
     */
    private fun saveToFolder(file: ReportFile, extras: ReportExtras): Boolean {
        val tree = folder() ?: return false
        val pdf = runCatching { File(file.path).readBytes() }.getOrNull() ?: return false
        val saved = mutableListOf<SavedFile>()
        val pdfUri = writeDocument(tree, file.name, PDF, pdf) ?: return false
        saved += SavedFile(pdfUri, file.name, PDF)
        val gpx = extras.gpx?.toByteArray(Charsets.UTF_8)
        if (gpx != null && extras.gpxName != null) {
            saved += SavedFile(writeDocument(tree, extras.gpxName!!, GPX, gpx) ?: return false, extras.gpxName!!, GPX)
        }
        if (extras.zipName != null && gpx != null) {
            val base = ReportExtras.baseName(file.name)
            val zip = zip("$base.gpx" to gpx, file.name to pdf)
            saved += SavedFile(writeDocument(tree, extras.zipName!!, ZIP, zip) ?: return false, extras.zipName!!, ZIP)
        }
        notifySaved(saved, folderName(tree))
        return true
    }

    private class SavedFile(val uri: Uri, val name: String, val mime: String)

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z -> entries.forEach { (name, bytes) -> z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry() } }
        return out.toByteArray()
    }

    /** Creates (or overwrites) [name] under [tree]; checks what arrived and tries once more before giving up. */
    private fun writeDocument(tree: Uri, name: String, mime: String, bytes: ByteArray): Uri? {
        repeat(2) {
            val uri = runCatching {
                val target = findInFolder(tree, name) ?: run {
                    val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                    DocumentsContract.createDocument(activity.contentResolver, parent, mime, name)
                }
                target?.takeIf { writeVerified(it, bytes) }
            }.getOrNull()
            if (uri != null) return uri
        }
        return null
    }

    /**
     * Writes [bytes]; a throwing write fails (and is retried by the caller). The size the provider
     * reports afterwards only fails it when it is above 0 and different: cloud providers report
     * nothing or 0 until the upload ends, and that counts as written.
     */
    private fun writeVerified(uri: Uri, bytes: ByteArray): Boolean {
        activity.contentResolver.openOutputStream(uri, "wt")?.use { out -> out.write(bytes); out.flush() } ?: return false
        val size = runCatching {
            activity.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
            }
        }.getOrNull()
        return ReportWriteCheck.accepted(size, bytes.size.toLong())
    }

    private fun notifySaved(files: List<SavedFile>, folder: String) {
        val manager = activity.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, activity.getString(R.string.ride_report_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val pdf = files.first()
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(pdf.uri, PDF)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        // Open shows the PDF; Share sends every file that was saved (#761).
        val share = Intent.createChooser(sendIntent(files), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val immutable = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(activity, 31, view, immutable)
        val send = PendingIntent.getActivity(activity, 32, share, immutable)
        val summary = if (files.size == 1) activity.getString(R.string.ride_report_saved_text, pdf.name, folder)
        else activity.getString(R.string.ride_report_saved_many, files.size, folder)
        val big = (listOf(folder) + files.map { it.name }).joinToString("\n")
        val n = NotificationCompat.Builder(activity, CHANNEL)
            .setSmallIcon(R.drawable.ic_nav_notification)
            .setContentTitle(activity.getString(R.string.ride_report_saved))
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (files.size == 1) summary else big))
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, activity.getString(R.string.ride_report_open), open)
            .addAction(0, activity.getString(R.string.ride_report_share), send)
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, n) }
    }

    private fun sendIntent(files: List<SavedFile>): Intent {
        if (files.size == 1) return sendIntent(files[0].uri)
        val uris = ArrayList(files.map { it.uri })
        return Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            clipData = ClipData.newRawUri(null, uris[0]).also { clip -> uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) } }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun sendIntent(uri: Uri) = Intent(Intent.ACTION_SEND).apply {
        type = PDF
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) runCatching { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }

    private fun release(uri: Uri?) {
        if (uri == null) return
        runCatching {
            activity.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
    }

    /** Forgets the folder and gives the permission back; also part of "Delete all data". */
    fun forget() {
        release(prefs().getString(FOLDER, null)?.let(Uri::parse))
        prefs().edit().clear().apply()
    }

    companion object {
        private const val PDF = "application/pdf"
        private const val GPX = "application/gpx+xml"
        private const val ZIP = "application/zip"
        private const val EXTERNAL_STORAGE = "com.android.externalstorage.documents"
        private const val FOLDER = "folder"
        private const val CHANNEL = "ride_reports"
        private const val NOTIFICATION_ID = 344
        private const val MAX_ARCHIVED_PER_RIDE = 10
        private const val BIKE_HISTORY_PREFIX = "bike_history_"

        /** The generated reports handed to Android's save/share flows. */
        fun reportsDir(context: Context) = File(context.cacheDir, "reports")
        fun archiveDir(context: Context) = File(context.filesDir, "ride_reports")
    }
}
