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
import io.github.nanunic9379.rideplan.personal.StoreUpdateActions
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
            .putInt("pending_code", release.versionCode)
            .putString("pending_channel", release.channel.name)
            .apply()
    }

    fun saveDownloaded(context: Context, release: ReleaseInfo, apk: File) {
        val saved = preferences(context).edit()
            .putString("downloaded_tag", release.tag)
            .putInt("downloaded_code", release.versionCode)
            .putString("downloaded_apk", apk.absolutePath)
            .commit()
        check(saved) { "Could not persist downloaded update" }
    }

    fun downloadedApk(context: Context): File? = preferences(context).getString("downloaded_apk", null)
        ?.let(::File)
        ?.takeIf { it.isFile }

    fun downloadedTag(context: Context): String? = preferences(context).getString("downloaded_tag", null)

    /** Version code of the downloaded APK; a download saved before channels has only its beta tag. */
    fun downloadedCode(context: Context): Int? =
        preferences(context).getInt("downloaded_code", 0).takeIf { it > 0 } ?: downloadedTag(context)?.let(UpdateRules::versionCodeFromTag)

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
        val code = downloadedCode(context)
        if (downloadedTag(context) != null && (code == null || !UpdateRules.isNewer(code, BuildConfig.VERSION_CODE))) clearDownloaded(context)
        val keep = downloadedApk(context)?.absoluteFile
        File(context.filesDir, "updates").listFiles()?.forEach { file ->
            // A ".part" may belong to a download running right now: download() drops stale ones.
            if (file.name.endsWith(".apk") && file.absoluteFile != keep) runCatching { file.delete() }
        }
    }

    fun clearDownloaded(context: Context) {
        val prefs = preferences(context)
        prefs.getString("downloaded_apk", null)?.let { runCatching { File(it).delete() } }
        prefs.edit().remove("downloaded_tag").remove("downloaded_code").remove("downloaded_apk").remove("install_work").apply()
    }

    fun takePending(context: Context): ReleaseInfo? {
        val prefs = preferences(context)
        val tag = prefs.getString("pending_tag", null)
        val apk = prefs.getString("pending_apk", null)
        val url = prefs.getString("pending_url", null)
        val sha = prefs.getString("pending_sha", null)
        val size = prefs.getLong("pending_size", -1L)
        val code = prefs.getInt("pending_code", 0).takeIf { it > 0 } ?: tag?.let(UpdateRules::versionCodeFromTag)
        val channel = UpdateChannel.parse(prefs.getString("pending_channel", null)) ?: UpdateChannel.BETA
        prefs.edit().remove("pending_tag").remove("pending_apk").remove("pending_url").remove("pending_sha").remove("pending_size")
            .remove("pending_code").remove("pending_channel").apply()
        if (tag == null || apk == null || url == null || sha == null || size < 0 || code == null) return null
        return ReleaseInfo(tag, apk, url, sha, size, versionCode = code, channel = channel)
    }

    fun lastNotifiedCode(context: Context): Int? = preferences(context).getInt("notified_code", 0).takeIf { it > 0 }

    fun lastNotifiedMs(context: Context): Long? = preferences(context).getLong("notified_ms", -1L).takeIf { it >= 0 }

    fun markBackgroundNotification(context: Context, versionCode: Int) {
        preferences(context).edit().putInt("notified_code", versionCode).putLong("notified_ms", System.currentTimeMillis()).apply()
    }

    /**
     * The channel in force (#183). Resolved once: an install that already existed when channels
     * arrived stays on Beta and is told once; a new install follows Beta until a Stable version
     * has been seen, then Stable.
     */
    // Synchronized: the worker threads and the screen resolve at the same time on the first launch,
    // and an interleaved migration could lose the stored channel and queue the notice again (#943).
    @Synchronized
    fun channel(context: Context): UpdateChannel {
        // Channels off: the Release marked "latest", unless the rider turned on the Beta switch.
        if (!UpdateChannels.ENABLED) {
            return if (UpdateChannel.parse(preferences(context).getString("channel", null)) == UpdateChannel.BETA) UpdateChannel.BETA else UpdateChannel.STABLE
        }
        val prefs = preferences(context)
        dropBetaStoredAsStable(prefs)
        // The channel of the channels-off era (the old Beta switch) is dropped once (#891).
        val migrated = prefs.getBoolean("channels_migrated", false)
        val stored = UpdateChannels.storedChannelAfterMigration(UpdateChannel.parse(prefs.getString("channel", null)), migrated)
        if (!migrated) prefs.edit().remove("channel").putBoolean("channels_migrated", true).apply()
        val origin = prefs.getString("origin", null)?.let { runCatching { InstallOrigin.valueOf(it) }.getOrNull() } ?: run {
            // Never updated since install: a new rider. Recorded now, because later updates would look like "existing".
            val fresh = runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).let { it.firstInstallTime == it.lastUpdateTime }
            }.getOrDefault(false)
            (if (fresh) InstallOrigin.NEW else InstallOrigin.EXISTING).also { prefs.edit().putString("origin", it.name).apply() }
        }
        val resolved = UpdateChannels.resolve(
            stored, origin, prefs.getInt("stable_code", 0) > 0, noticeSeen = prefs.getBoolean("migration_notice_seen", false),
        )
        if (resolved.persist) {
            val editor = prefs.edit().putString("channel", resolved.channel.name)
            if (resolved.showMigrationNotice) editor.putBoolean("migration_notice", true)
            editor.apply()
        }
        return resolved.channel
    }

    /** The rider chose a channel: what was found for the other one is dropped, nothing is installed. */
    fun setChannel(context: Context, channel: UpdateChannel) {
        preferences(context).edit().putString("channel", channel.name).remove("notified_code").remove("notified_ms").apply()
        takePending(context)
        clearDownloaded(context)
        dismissed = null
        release = null
        ui = null
    }

    /**
     * Before the channels, the "latest" Release was a v0.M.N beta that the old app stored as Stable
     * (and the bridge build still is, #891): such a record is dropped, it must not count as a Stable.
     */
    private fun dropBetaStoredAsStable(prefs: android.content.SharedPreferences) {
        if (UpdateRules.isStoredBetaTag(prefs.getString("stable_tag", null))) prefs.edit().remove("stable_code").remove("stable_tag").apply()
    }

    /** A Stable manifest was seen: its version code, and that Stable exists from now on. */
    fun recordStable(context: Context, versionCode: Int, tag: String?) {
        preferences(context).edit().putInt("stable_code", versionCode).putString("stable_tag", tag).apply()
    }

    /** "1.0.0" when this build is the promoted Stable version the cached manifest names. */
    fun installedStableName(context: Context): String? {
        val prefs = preferences(context)
        return prefs.getString("stable_tag", null)
            ?.takeIf { !UpdateRules.isStoredBetaTag(it) && prefs.getInt("stable_code", 0) == BuildConfig.VERSION_CODE }?.removePrefix("v")
    }

    fun lastCheckedMs(context: Context): Long? = preferences(context).getLong("last_check_ms", -1L).takeIf { it >= 0 }

    fun markChecked(context: Context) {
        preferences(context).edit().putLong("last_check_ms", System.currentTimeMillis()).apply()
    }

    fun latestStableCode(context: Context): Int? {
        val prefs = preferences(context)
        return prefs.getInt("stable_code", 0).takeIf { it > 0 && !UpdateRules.isStoredBetaTag(prefs.getString("stable_tag", null)) }
    }

    fun migrationNoticePending(context: Context): Boolean = preferences(context).getBoolean("migration_notice", false)

    fun clearMigrationNotice(context: Context) {
        preferences(context).edit().remove("migration_notice").putBoolean("migration_notice_seen", true).apply()
    }

    fun markDismissed(context: Context, version: String) {
        preferences(context).edit().putString("dismissed_tag", version).apply()
    }

    fun wasDismissed(context: Context, version: String): Boolean = preferences(context).getString("dismissed_tag", null) == version

    private fun preferences(context: Context) = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
}

/**
 * The Updates group on Info & updates (#21, #183): asks GitHub now, on the channel the rider
 * chose, and if there is a new version brings the banner back even after it was closed.
 */
fun updateActions(context: Context, scope: CoroutineScope): UpdateActions {
    val app = context.applicationContext
    lateinit var actions: UpdateActions
    actions = UpdateActions(
        check = {
            if (actions.status != UpdateCheck.CHECKING) {
                actions.status = UpdateCheck.CHECKING
                val channel = UpdateStore.channel(app)
                scope.launch {
                    withContext(Dispatchers.IO) { runCatching { GithubUpdater.check(app, channel) } }
                        .onSuccess { outcome ->
                            actions.latestStableVersionCode = UpdateStore.latestStableCode(app)
                            actions.installedStableName = UpdateStore.installedStableName(app)
                            UpdateStore.markChecked(app)
                            actions.lastCheckedMs = UpdateStore.lastCheckedMs(app)
                            actions.failureDetail = null
                            // The rider may have switched channel while this was running: that result is stale.
                            if (UpdateStore.channel(app) != channel) return@onSuccess
                            when (outcome) {
                                UpdateOutcome.UpToDate -> actions.status = UpdateCheck.LATEST
                                UpdateOutcome.WaitingForStable -> actions.status = UpdateCheck.WAITING_FOR_STABLE
                                UpdateOutcome.NoStableYet -> actions.status = UpdateCheck.NO_STABLE_YET
                                UpdateOutcome.NoApkForThisPhone -> actions.status = UpdateCheck.NO_APK
                                is UpdateOutcome.Available -> {
                                    val r = outcome.release.let {
                                        ReleaseInfo(it.tag, it.apkName, it.apkUrl, it.sha256, it.size, it.notes, it.versionCode, it.channel, it.declaredVersion)
                                    }
                                    UpdateStore.release = r
                                    actions.available = r.versionName
                                    actions.status = UpdateCheck.AVAILABLE
                                    // Test builds never offer the install: the signature would not match.
                                    if (!BuildConfig.DEBUG) UpdateStore.ui = r.toAvailable()
                                }
                            }
                        }
                        .onFailure {
                            actions.failureDetail = it.message?.let { m -> "${it.javaClass.simpleName}: $m" } ?: it.javaClass.simpleName
                            actions.status = if (GithubUpdater.isOffline(it)) UpdateCheck.OFFLINE else UpdateCheck.FAILED
                        }
                }
            }
        },
        installedVersionCode = BuildConfig.VERSION_CODE,
        initialChannel = UpdateStore.channel(app),
        onSetChannel = { UpdateStore.setChannel(app, it) },
        latestStableVersionCode = UpdateStore.latestStableCode(app),
    )
    actions.lastCheckedMs = UpdateStore.lastCheckedMs(app)
    actions.installedStableName = UpdateStore.installedStableName(app)
    return actions
}

/** The channel in force, for the code shared by both flavors (What's New shows on Stable only). */
fun currentUpdateChannel(context: Context): UpdateChannel = UpdateStore.channel(context)

/** The GitHub version updates itself: no store button. */
@Suppress("UNUSED_PARAMETER")
fun storeUpdateActions(context: Context): StoreUpdateActions? = null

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
    var migrationNotice by remember { mutableStateOf(UpdateStore.migrationNoticePending(context)) }
    if (migrationNotice) ChannelMigrationDialog { UpdateStore.clearMigrationNotice(context); migrationNotice = false }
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
                if (UpdateRules.isNewer(pending.versionCode, BuildConfig.VERSION_CODE) &&
                    UpdateRules.mayOfferAutomatically(pending.versionName, UpdateStore.ui, UpdateStore.dismissed)
                ) {
                    UpdateStore.release = pending
                    if (UpdateStore.ui !is UpdateUi.Downloading) {
                        UpdateStore.ui = pending.toAvailable()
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
                val found = withContext(Dispatchers.IO) { runCatching { GithubUpdater.latestNewer(context, UpdateStore.channel(context)) }.getOrNull() }
                if (found != null && UpdateRules.mayOfferAutomatically(found.versionName, UpdateStore.ui, UpdateStore.dismissed)) {
                    UpdateStore.release = found
                    UpdateStore.ui = found.toAvailable()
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
                WorkInfo.State.CANCELLED -> UpdateStore.ui = UpdateStore.release?.toAvailable()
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
            UpdateStore.ui = release?.toAvailable()
                ?: UpdateStore.downloadedTag(context)?.let { UpdateUi.Available(it.removePrefix("v"), tag = it) }
        },
        onSeeChanges = { tag -> openUrl(context, UpdateChannels.changesUrl(tag)) },
        onOpenReleases = { openUrl(context, io.github.nanunic9379.rideplan.personal.Links.RELEASES) },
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
    val code = UpdateStore.downloadedCode(context)
    if (code == null || !UpdateRules.isNewer(code, BuildConfig.VERSION_CODE)) {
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

private fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
