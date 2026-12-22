package io.github.nanunic9379.rideplan.update

import android.content.Context
import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.work.WorkInfo
import androidx.work.WorkManager
import io.github.nanunic9379.rideplan.BuildConfig
import io.github.nanunic9379.rideplan.personal.UpdateActions
import io.github.nanunic9379.rideplan.personal.UpdateCheck
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** State of the banner, shared with [InstallResultReceiver] and the card on Info & updates. */
object UpdateStore {
    var ui by mutableStateOf<UpdateUi?>(null)
    /** The newer Release found by the last check. */
    var release by mutableStateOf<ReleaseInfo?>(null)
    /** When the last automatic check started (#34); null until the first one. */
    var lastAutoCheckMs: Long? = null
    /** The version whose banner the rider closed: not offered again automatically (#34). */
    var dismissed: String? = null

    fun savePending(context: Context, release: ReleaseInfo) {
        preferences(context).edit()
            .putString("pending_tag", release.tag)
            .putString("pending_apk", release.apkName)
            .putString("pending_url", release.apkUrl)
            .putString("pending_sha", release.sha256)
            .putLong("pending_size", release.size)
            .apply()
    }

    fun saveDownloaded(context: Context, release: ReleaseInfo, apk: File) {
        val saved = preferences(context).edit()
            .putString("downloaded_tag", release.tag)
            .putString("downloaded_apk", apk.absolutePath)
            .commit()
        check(saved) { "Could not persist downloaded update" }
    }

    fun downloadedApk(context: Context): File? = preferences(context).getString("downloaded_apk", null)
        ?.let(::File)
        ?.takeIf { it.isFile }

    fun downloadedTag(context: Context): String? = preferences(context).getString("downloaded_tag", null)

    fun beginInstall(context: Context, workId: String): Boolean {
        val prefs = preferences(context)
        if (prefs.getString("install_work", null) == workId) return false
        return prefs.edit().putString("install_work", workId).commit()
    }

    fun clearInstall(context: Context) {
        preferences(context).edit().remove("install_work").apply()
    }

    /**
     * Deletes update files that can no longer be installed: an APK already installed (the app was
     * replaced before [InstallResultReceiver] could clean up), and leftovers of older downloads.
     */
    fun pruneStale(context: Context) {
        val tag = downloadedTag(context)
        if (tag != null && !UpdateRules.isNewer(tag, BuildConfig.VERSION_CODE)) clearDownloaded(context)
        val keep = downloadedApk(context)?.absoluteFile
        File(context.filesDir, "updates").listFiles()?.forEach { file ->
            // A ".part" may belong to a download running right now: download() drops stale ones.
            if (file.name.endsWith(".apk") && file.absoluteFile != keep) runCatching { file.delete() }
        }
    }

    fun clearDownloaded(context: Context) {
        val prefs = preferences(context)
        prefs.getString("downloaded_apk", null)?.let { runCatching { File(it).delete() } }
        prefs.edit().remove("downloaded_tag").remove("downloaded_apk").remove("install_work").apply()
    }

    fun takePending(context: Context): ReleaseInfo? {
        val prefs = preferences(context)
        val tag = prefs.getString("pending_tag", null)
        val apk = prefs.getString("pending_apk", null)
        val url = prefs.getString("pending_url", null)
        val sha = prefs.getString("pending_sha", null)
        val size = prefs.getLong("pending_size", -1L)
        prefs.edit().remove("pending_tag").remove("pending_apk").remove("pending_url").remove("pending_sha").remove("pending_size").apply()
        if (tag == null || apk == null || url == null || sha == null || size < 0) return null
        return ReleaseInfo(tag, apk, url, sha, size)
    }

    fun lastBackgroundNotification(context: Context): String? = preferences(context).getString("notified_tag", null)

    fun markBackgroundNotification(context: Context, tag: String) {
        preferences(context).edit().putString("notified_tag", tag).apply()
    }

    fun markDismissed(context: Context, version: String) {
        preferences(context).edit().putString("dismissed_tag", version).apply()
    }

    fun wasDismissed(context: Context, version: String): Boolean = preferences(context).getString("dismissed_tag", null) == version

    private fun preferences(context: Context) = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
}

/**
 * The card on Info & updates (#21): asks GitHub now and, if there is a new Release, brings the
 * banner back even after it was closed.
 */
fun updateActions(scope: CoroutineScope): UpdateActions {
    lateinit var actions: UpdateActions
    actions = UpdateActions(check = {
        if (actions.status != UpdateCheck.CHECKING) {
            actions.status = UpdateCheck.CHECKING
            scope.launch {
                withContext(Dispatchers.IO) { runCatching { GithubUpdater.latestNewer() } }
                    .onSuccess { r ->
                        if (r == null) {
                            actions.status = UpdateCheck.LATEST
                        } else {
                            UpdateStore.release = r
                            actions.available = r.versionName
                            actions.status = UpdateCheck.AVAILABLE
                            // Test builds never offer the install: the signature would not match.
                            if (!BuildConfig.DEBUG) UpdateStore.ui = UpdateUi.Available(r.versionName, r.notes)
                        }
                    }
                    .onFailure { actions.status = UpdateCheck.FAILED }
            }
        }
    })
    return actions
}

/**
 * If the user wants it, checks whether there is a new Release every time the app comes to the
 * foreground (#34): at launch and when it returns from the background, at most once every
 * [UpdateRules.AUTO_CHECK_INTERVAL_MS], and shows the banner.
 */
@Composable
fun BoxScope.UpdateOverlay(
    checkAtStart: Boolean,
    backgroundChecksEnabled: Boolean = false,
    onBackgroundCheckPermissionDenied: () -> Unit = {},
) {
    // Test builds have a different signature: the update would not install.
    if (BuildConfig.DEBUG) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val release = UpdateStore.release
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val workManager = remember(context) { WorkManager.getInstance(context.applicationContext) }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { UpdateStore.pruneStale(context) } }
    val enabled by rememberUpdatedState(checkAtStart)
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) UpdateCheckWorker.schedule(context)
        else {
            UpdateCheckWorker.cancel(context)
            onBackgroundCheckPermissionDenied()
        }
    }

    LaunchedEffect(backgroundChecksEnabled) {
        if (!backgroundChecksEnabled) {
            UpdateCheckWorker.cancel(context)
        } else if (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            UpdateCheckWorker.schedule(context)
        } else {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event != Lifecycle.Event.ON_START && event != Lifecycle.Event.ON_RESUME) return@LifecycleEventObserver
            val pending = UpdateStore.takePending(context)
            if (pending != null) {
                if (UpdateRules.isNewer(pending.tag, BuildConfig.VERSION_CODE) &&
                    UpdateRules.mayOfferAutomatically(pending.versionName, UpdateStore.ui, UpdateStore.dismissed)
                ) {
                    UpdateStore.release = pending
                    if (UpdateStore.ui !is UpdateUi.Downloading) {
                        UpdateStore.ui = UpdateUi.Available(pending.versionName, pending.notes)
                    }
                }
                return@LifecycleEventObserver
            }
            if (event != Lifecycle.Event.ON_START || !enabled) return@LifecycleEventObserver
            // A banner is already on screen: no polling, "Update" fetches the newest Release anyway.
            if (UpdateRules.pollingPaused(UpdateStore.ui)) return@LifecycleEventObserver
            val now = System.currentTimeMillis()
            if (!UpdateRules.shouldAutoCheck(now, UpdateStore.lastAutoCheckMs)) return@LifecycleEventObserver
            UpdateStore.lastAutoCheckMs = now
            scope.launch {
                val found = withContext(Dispatchers.IO) { runCatching { GithubUpdater.latestNewer() }.getOrNull() }
                if (found != null && UpdateRules.mayOfferAutomatically(found.versionName, UpdateStore.ui, UpdateStore.dismissed)) {
                    UpdateStore.release = found
                    UpdateStore.ui = UpdateUi.Available(found.versionName, found.notes)
                }
            }
        }
        // Also delivers ON_START right away when the screen is already started.
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    DisposableEffect(lifecycle, workManager) {
        val work = workManager.getWorkInfosForUniqueWorkLiveData(UpdateDownloadWorker.UNIQUE_WORK)
        val observer = Observer<List<WorkInfo>> { infos ->
            val info = infos.firstOrNull {
                it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED || it.state == WorkInfo.State.RUNNING
            } ?: infos.lastOrNull() ?: return@Observer
            when (info.state) {
                WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> UpdateStore.ui = UpdateUi.Downloading(null)
                WorkInfo.State.RUNNING -> UpdateStore.ui = UpdateUi.Downloading(
                    info.progress.getInt(UpdateDownloadWorker.KEY_PROGRESS, -1).takeIf { it >= 0 },
                )
                WorkInfo.State.SUCCEEDED -> if (UpdateStore.downloadedApk(context) != null) {
                    UpdateStore.ui = startDownloadedInstall(
                        context,
                        "downloaded:${UpdateStore.downloadedTag(context) ?: info.id}",
                    )
                }
                WorkInfo.State.FAILED -> {
                    UpdateStore.clearInstall(context)
                    val reason = runCatching {
                        UpdateError.valueOf(info.outputData.getString(UpdateDownloadWorker.KEY_ERROR) ?: "OTHER")
                    }.getOrDefault(UpdateError.OTHER)
                    UpdateStore.ui = UpdateUi.Failed(reason, info.outputData.getString(UpdateDownloadWorker.KEY_ERROR_DETAIL))
                }
                WorkInfo.State.CANCELLED -> UpdateStore.ui = UpdateStore.release?.let { UpdateUi.Available(it.versionName, it.notes) }
            }
        }
        work.observe(lifecycleOwner, observer)
        onDispose { work.removeObserver(observer) }
    }

    val ui = UpdateStore.ui ?: return
    UpdateBanner(
        state = ui,
        modifier = Modifier.align(Alignment.TopCenter),
        onDismiss = {
            (ui as? UpdateUi.Available)?.let {
                UpdateStore.dismissed = it.versionName
                UpdateStore.markDismissed(context, it.versionName)
            }
            UpdateStore.ui = null
        },
        onOpenSettings = {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
            )
            UpdateStore.ui = release?.let { UpdateUi.Available(it.versionName, it.notes) }
                ?: UpdateStore.downloadedTag(context)?.let { UpdateUi.Available(it.removePrefix("v")) }
        },
        onUpdate = update@{
            val alreadyDownloaded = UpdateStore.downloadedApk(context)
            val r = release
            if (alreadyDownloaded != null && (r == null || UpdateStore.downloadedTag(context) == r.tag)) {
                UpdateStore.ui = startDownloadedInstall(
                    context,
                    "downloaded:${UpdateStore.downloadedTag(context) ?: alreadyDownloaded.name}",
                )
                return@update
            }
            if (alreadyDownloaded != null) UpdateStore.clearDownloaded(context)
            val target = r ?: return@update
            UpdateStore.ui = UpdateUi.Downloading(null)
            UpdateStore.savePending(context, target)
            UpdateDownloadWorker.enqueue(context, target)
        },
    )
}

private fun startDownloadedInstall(context: Context, workId: String): UpdateUi {
    val apk = UpdateStore.downloadedApk(context) ?: return UpdateUi.Failed(UpdateError.DOWNLOAD_HTTP, "downloaded APK missing")
    val tag = UpdateStore.downloadedTag(context)
    if (tag != null && !UpdateRules.isNewer(tag, BuildConfig.VERSION_CODE)) {
        UpdateStore.clearDownloaded(context)
        return UpdateUi.Installing
    }
    if (!context.packageManager.canRequestPackageInstalls()) return UpdateUi.NeedsPermission
    if (!UpdateStore.beginInstall(context, workId)) return UpdateUi.Installing
    return try {
        GithubUpdater.install(context, apk)
        UpdateUi.Installing
    } catch (error: UpdateException) {
        UpdateStore.clearInstall(context)
        UpdateUi.Failed(error.reason, error.detail)
    } catch (error: Exception) {
        UpdateStore.clearInstall(context)
        UpdateUi.Failed(UpdateError.OTHER, error.message ?: error.javaClass.simpleName)
    }
}
