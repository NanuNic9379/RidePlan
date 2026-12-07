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
import io.github.nanunic9379.rideplan.personal.ReportFile
import io.github.nanunic9379.rideplan.personal.RideReportActions
import io.github.nanunic9379.rideplan.personal.SavedRideReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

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
    private var folderPicked: ((Boolean) -> Unit)? = null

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
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            val kept = runCatching { activity.contentResolver.takePersistableUriPermission(uri, flags) }.isSuccess
            if (kept) {
                release(prefs().getString(FOLDER, null)?.let(Uri::parse)?.takeIf { it != uri })
                prefs().edit().putString(FOLDER, uri.toString()).apply()
                askNotifications()
            }
            done?.invoke(kept)
        } else done?.invoke(false)
    }

    /** The notification is how "Always" tells the rider where the PDF went: ask once for it. */
    private val notificationPermission = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val actions = RideReportActions(
        create = { doc, name, rideId, day -> withContext(Dispatchers.IO) { runCatching { write(doc, name, rideId, day) }.getOrNull() } },
        save = { file -> toSave = file; runCatching { saveLauncher.launch(file.name) } },
        share = ::share,
        folder = { folder()?.let(::folderName) },
        pickFolder = { done -> folderPicked = done; runCatching { folderLauncher.launch(null) }.onFailure { folderPicked = null; done(false) } },
        saveToFolder = { file -> withContext(Dispatchers.IO) { saveToFolder(file) } },
        forgetFolder = ::forget,
        reportsForRide = { rideId -> withContext(Dispatchers.IO) { listReports(rideId) } },
        existingInFolder = { name -> withContext(Dispatchers.IO) { existingDocument(name) != null } },
        openExisting = ::openExisting,
        shareExisting = ::shareExisting,
    )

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
    private fun existingDocument(name: String): Uri? {
        val tree = folder() ?: return null
        return runCatching {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            activity.contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null)?.use { c ->
                val idColumn = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameColumn = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeColumn = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (c.moveToNext()) {
                    if (c.getString(nameColumn) == name && c.getString(mimeColumn) == PDF) {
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

    private fun saveToFolder(file: ReportFile): Boolean {
        val tree = folder() ?: return false
        val existing = existingDocument(file.name)
        if (existing != null) {
            runCatching {
                activity.contentResolver.openOutputStream(existing, "wt")!!.use { out -> File(file.path).inputStream().use { it.copyTo(out) } }
            }.getOrElse { return false }
            notifySaved(existing, file.name, folderName(tree))
            return true
        }
        val uri = runCatching {
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val created = DocumentsContract.createDocument(activity.contentResolver, parent, PDF, file.name) ?: return false
            activity.contentResolver.openOutputStream(created, "wt")!!.use { out -> File(file.path).inputStream().use { it.copyTo(out) } }
            created
        }.getOrNull() ?: return false
        notifySaved(uri, file.name, folderName(tree))
        return true
    }

    private fun notifySaved(uri: Uri, name: String, folder: String) {
        val manager = activity.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, activity.getString(R.string.ride_report_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, PDF)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val share = Intent.createChooser(sendIntent(uri), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val immutable = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(activity, 31, view, immutable)
        val send = PendingIntent.getActivity(activity, 32, share, immutable)
        val n = NotificationCompat.Builder(activity, CHANNEL)
            .setSmallIcon(R.drawable.ic_nav_notification)
            .setContentTitle(activity.getString(R.string.ride_report_saved))
            .setContentText(activity.getString(R.string.ride_report_saved_text, name, folder))
            .setStyle(NotificationCompat.BigTextStyle().bigText(activity.getString(R.string.ride_report_saved_text, name, folder)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, activity.getString(R.string.ride_report_open), open)
            .addAction(0, activity.getString(R.string.ride_report_share), send)
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, n) }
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
        private const val FOLDER = "folder"
        private const val CHANNEL = "ride_reports"
        private const val NOTIFICATION_ID = 344
        private const val MAX_ARCHIVED_PER_RIDE = 10

        /** The generated reports handed to Android's save/share flows. */
        fun reportsDir(context: Context) = File(context.cacheDir, "reports")
        fun archiveDir(context: Context) = File(context.filesDir, "ride_reports")
    }
}
