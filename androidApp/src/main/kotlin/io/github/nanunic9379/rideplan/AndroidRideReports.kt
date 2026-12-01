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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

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
        create = { doc, name -> withContext(Dispatchers.IO) { runCatching { write(doc, name) }.getOrNull() } },
        save = { file -> toSave = file; runCatching { saveLauncher.launch(file.name) } },
        share = ::share,
        folder = { folder()?.let(::folderName) },
        pickFolder = { done -> folderPicked = done; runCatching { folderLauncher.launch(null) }.onFailure { folderPicked = null; done(false) } },
        saveToFolder = { file -> withContext(Dispatchers.IO) { saveToFolder(file) } },
        forgetFolder = ::forget,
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

    private fun write(doc: io.github.nanunic9379.rideplan.log.RideReportDoc, name: String): ReportFile {
        val dir = reportsDir(activity).apply { deleteRecursively(); mkdirs() }
        val file = File(dir, name)
        file.outputStream().buffered().use { RideReportPdf.write(doc, it) }
        return ReportFile(file.path, name)
    }

    private fun share(file: ReportFile) {
        val uri = runCatching { FileProvider.getUriForFile(activity, "${activity.packageName}.files", File(file.path)) }.getOrNull() ?: return
        activity.startActivity(Intent.createChooser(sendIntent(uri), null))
    }

    private fun saveToFolder(file: ReportFile): Boolean {
        val tree = folder() ?: return false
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

        /** The temporary reports, replaced at every new one and removed with "Delete all data". */
        fun reportsDir(context: Context) = File(context.cacheDir, "reports")
    }
}
