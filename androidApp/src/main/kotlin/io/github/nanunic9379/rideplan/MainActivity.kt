package io.github.nanunic9379.rideplan

import io.github.nanunic9379.rideplan.route.CrossArea
import io.github.nanunic9379.rideplan.route.DataPoints
import io.github.nanunic9379.rideplan.route.FuelNearby
import io.github.nanunic9379.rideplan.ride.currentPosition
import io.github.nanunic9379.rideplan.route.FuelMap
import io.github.nanunic9379.rideplan.route.StationPriceResult
import io.github.nanunic9379.rideplan.route.todayIso
import io.github.nanunic9379.rideplan.profile.SavedPlace
import io.github.nanunic9379.rideplan.profile.PlaceIcon
import io.github.nanunic9379.rideplan.profile.tankEstimate
import io.github.nanunic9379.rideplan.route.LoopTarget
import io.github.nanunic9379.rideplan.route.LoopSearch
import io.github.nanunic9379.rideplan.route.LoopOutcome
import io.github.nanunic9379.rideplan.route.LoopAttempt
import io.github.nanunic9379.rideplan.log.RideRecording
import io.github.nanunic9379.rideplan.personal.RawRideActions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.CompletableDeferred
import io.github.nanunic9379.rideplan.profile.EmergencyContact
import io.github.nanunic9379.rideplan.personal.EmergencyAccess
import android.provider.ContactsContract
import android.app.LocaleManager
import android.app.PictureInPictureParams
import android.util.Rational
import android.app.UiModeManager
import android.content.ClipData
import android.widget.Toast
import android.content.ClipboardManager
import android.content.Intent
import android.location.Geocoder
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.view.accessibility.AccessibilityManager
import androidx.core.splashscreen.SplashScreen
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import io.github.nanunic9379.rideplan.ui.OpeningIntroGate
import android.os.LocaleList
import android.provider.Settings
import androidx.activity.SystemBarStyle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.nanunic9379.rideplan.nav.NavPip
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import io.github.nanunic9379.rideplan.ride.RideShortcut
import io.github.nanunic9379.rideplan.ride.PlaceShortcut
import io.github.nanunic9379.rideplan.ride.goToFromOutside
import io.github.nanunic9379.rideplan.widget.HomeWidgets
import io.github.nanunic9379.rideplan.widget.WidgetIntents
import io.github.nanunic9379.rideplan.personal.RideShortcutActions
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import io.github.nanunic9379.rideplan.profile.BackupActions
import io.github.nanunic9379.rideplan.route.RoadConditionExchange
import io.github.nanunic9379.rideplan.profile.BackupNotice
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.routeFirst
import io.github.nanunic9379.rideplan.profile.RideExport
import io.github.nanunic9379.rideplan.profile.ThemeMode
import io.github.nanunic9379.rideplan.profile.forBike
import io.github.nanunic9379.rideplan.route.Countries
import io.github.nanunic9379.rideplan.route.CountryRules
import io.github.nanunic9379.rideplan.route.MotorwayCountries
import io.github.nanunic9379.rideplan.personal.LanguageActions
import io.github.nanunic9379.rideplan.personal.MapDataActions
import io.github.nanunic9379.rideplan.personal.Links
import io.github.nanunic9379.rideplan.personal.PickedFile
import io.github.nanunic9379.rideplan.personal.PlatformActions
import io.github.nanunic9379.rideplan.personal.RoadReportFileActions
import io.github.nanunic9379.rideplan.personal.CrashReportActions
import io.github.nanunic9379.rideplan.personal.ProblemReport
import io.github.nanunic9379.rideplan.personal.MediaAccessActions
import io.github.nanunic9379.rideplan.personal.WhatsNewActions
import io.github.nanunic9379.rideplan.personal.WhatsNewCatalog
import io.github.nanunic9379.rideplan.ride.GpxExport
import io.github.nanunic9379.rideplan.ride.ExternalDestination
import io.github.nanunic9379.rideplan.ride.ExternalDestinations
import io.github.nanunic9379.rideplan.ride.BoundedRead
import io.github.nanunic9379.rideplan.ride.ImportError
import io.github.nanunic9379.rideplan.ride.ImportException
import io.github.nanunic9379.rideplan.ride.RideImport
import io.github.nanunic9379.rideplan.ride.ImportActions
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.Page
import io.github.nanunic9379.rideplan.ride.PlaceResult
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.routeChoicesInStableOrder
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.route.RouteActions
import io.github.nanunic9379.rideplan.route.ZtlAvoid
import io.github.nanunic9379.rideplan.route.ValhallaRoute
import io.github.nanunic9379.rideplan.route.ZtlTime
import io.github.nanunic9379.rideplan.profile.ztlVehicle
import io.github.nanunic9379.rideplan.personal.localMinutesOfDay
import io.github.nanunic9379.rideplan.route.RouteError
import io.github.nanunic9379.rideplan.route.RouteException
import io.github.nanunic9379.rideplan.route.RouteInfo
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.SpeedLimits
import io.github.nanunic9379.rideplan.route.RouteSettings
import io.github.nanunic9379.rideplan.route.RidingMode
import io.github.nanunic9379.rideplan.route.routable
import io.github.nanunic9379.rideplan.route.unrouted
import io.github.nanunic9379.rideplan.route.optionsOr
import io.github.nanunic9379.rideplan.route.withRideSettings
import io.github.nanunic9379.rideplan.route.RouteState
import io.github.nanunic9379.rideplan.route.RoutingRegion
import io.github.nanunic9379.rideplan.route.RoutingData
import io.github.nanunic9379.rideplan.route.AreasDownload
import io.github.nanunic9379.rideplan.route.CellsDownload
import io.github.nanunic9379.rideplan.route.MissingCoverage
import io.github.nanunic9379.rideplan.route.OutsideStop
import io.github.nanunic9379.rideplan.route.outsideStops
import io.github.nanunic9379.rideplan.route.DataDownload
import io.github.nanunic9379.rideplan.route.AutoData
import io.github.nanunic9379.rideplan.route.PackProgress
import io.github.nanunic9379.rideplan.route.areaIds
import io.github.nanunic9379.rideplan.route.RegionDownload
import io.github.nanunic9379.rideplan.route.RoadDataStatus
import io.github.nanunic9379.rideplan.route.routed
import io.github.nanunic9379.rideplan.route.toggledStop
import io.github.nanunic9379.rideplan.route.CurvesFallback
import io.github.nanunic9379.rideplan.route.TrackBans
import io.github.nanunic9379.rideplan.update.UpdateChannels
import io.github.nanunic9379.rideplan.update.currentUpdateChannel
import io.github.nanunic9379.rideplan.update.storeUpdateActions
import io.github.nanunic9379.rideplan.update.UpdateOverlay
import io.github.nanunic9379.rideplan.update.updateActions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MainActivity : ComponentActivity() {
    /** Survives the activity being recreated (theme, language, font size): see [Session]. */
    private val session by lazy { ViewModelProvider(this)[Session::class.java] }
    private val rides get() = session.rides
    private val router get() = session.router
    private var routeJob: Job?
        get() = session.routeJob
        set(value) { session.routeJob = value }
    private lateinit var store: ProfileStore
    /** Turn-by-turn navigation (#5): registered here because it asks for the location permission. */
    private val navigation = AndroidNavigation(this, ::rerouteFromHere, onStopRequested = {
        // Compose may not run while the app is in the background: sharing stops here too (#199).
        session.liveShare.stopSharing(io.github.nanunic9379.rideplan.live.ShareStop.NAVIGATION_ENDED, remember = false)
        rides.navigating = false
        // The same Stop ends a track session (#476), saved as an outing.
        rides.circuitSession?.takeIf { it.active }?.finish()
        applyPictureInPicture(false)
    }, preferVoiceModel = { this::store.isInitialized && store.data.settings.voiceOfflineModel })
    /** Crash alert (#229, #310): permissions asked when the rider turns it on, contacts picked one by one. */
    private var emergencyAsked: CompletableDeferred<Boolean>? = null
    private val emergencyPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        emergencyAsked?.complete(emergencyGranted())
        emergencyAsked = null
    }
    /** Bluetooth between nearby bikes (#201): permissions asked when the rider turns it on. */
    private var nearbyAsked: CompletableDeferred<Boolean>? = null
    private val nearbyPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val radio = session.nearbyRadio
        radio.refresh()
        nearbyAsked?.complete(radio.hasPermission())
        nearbyAsked = null
    }
    /** "Allow all the time" (#391), asked only from the notice next to the detection switches. */
    private val backgroundLocationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        AutomaticRideService.settingsChanged(this)
    }
    /** The notification permission for the maintenance notices (#611), asked when the rider turns them on. */
    private val maintenancePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { MaintenanceNotifier.check(this); FuelReserveNotifier.check(this) }
    }
    /** The notification permission for the daily check of followed rides (#160). */
    private val followedRidesPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) nostr.setDailyCheck(false)
    }
    private var contactPicked: CompletableDeferred<Uri?>? = null
    private val contactPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        contactPicked?.complete(result.data?.data.takeIf { result.resultCode == RESULT_OK })
        contactPicked = null
    }

    /** Profile picture for group rides: the system photo picker, no storage permission. */
    private var picturePicked: CompletableDeferred<Uri?>? = null
    private val picturePicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        picturePicked?.complete(uri)
        picturePicked = null
    }

    /** Pictures of photo places (#606): the same system photo picker, stored privately under the place's id. */
    private var spotPicked: CompletableDeferred<Uri?>? = null
    private val spotPicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        spotPicked?.complete(uri)
        spotPicked = null
    }

    private suspend fun pickSpotPhoto(id: String): Boolean {
        val wait = CompletableDeferred<Uri?>().also { spotPicked = it }
        val launched = runCatching {
            spotPicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }.isSuccess
        val uri = (if (launched) wait.await() else null) ?: return false
        return withContext(Dispatchers.IO) { PhotoSpotFiles.store(contentResolver, filesDir, id, uri) }
    }

    private fun photoSpotPhotos() = io.github.nanunic9379.rideplan.personal.PhotoSpotPhotos(
        pick = ::pickSpotPhoto,
        load = { id -> withContext(Dispatchers.IO) { PhotoSpotFiles.load(filesDir, id) } },
        download = { url -> withContext(Dispatchers.IO) { PhotoSpotFiles.download(url) } },
        delete = { id -> PhotoSpotFiles.delete(filesDir, id) },
    )

    private suspend fun pickPicture(): io.github.nanunic9379.rideplan.live.RiderPicture? {
        val wait = CompletableDeferred<Uri?>().also { picturePicked = it }
        val launched = runCatching {
            picturePicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }.isSuccess
        val uri = (if (launched) wait.await() else null) ?: return null
        return withContext(Dispatchers.Default) { ProfilePictures.thumbnail(contentResolver, uri) }
    }

    private fun emergencyGranted() = EmergencyActions.REQUIRED.all {
        checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun nearbyAccess(): io.github.nanunic9379.rideplan.live.NearbyBluetoothActions? {
        if (!packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_BLUETOOTH_LE)) return null
        val radio = session.nearbyRadio
        return io.github.nanunic9379.rideplan.live.NearbyBluetoothActions(
            radio = radio,
            hasPermission = radio::hasPermission,
            requestPermission = {
                if (radio.hasPermission()) true
                else CompletableDeferred<Boolean>().also { nearbyAsked = it; nearbyPermissions.launch(AndroidNearbyRadio.PERMISSIONS) }.await()
            },
            openSettings = { runCatching { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } },
        )
    }

    /**
     * Sharing the position with a ride group outside navigation (#617): the permissions it needs,
     * and the service that reads the location and shows the notification while it lasts. Both are
     * tied to the hub, so the sharing ends the same way whoever stops it (the rider, the end time,
     * the switch in Settings, the notification).
     */
    private fun roomShareActions(): io.github.nanunic9379.rideplan.live.RoomShareActions {
        val hub = session.liveShare
        val app = applicationContext
        val power = getSystemService(android.os.PowerManager::class.java)
        RoomShareService.onFix = { fix ->
            // Outside navigation the phone's battery saver sets the pace (#172).
            if (!rides.navigating) hub.batterySaver = power?.isPowerSaveMode == true
            hub.onFix(fix)
        }
        RoomShareService.onStopRequested = { hub.stopRoomSharing(io.github.nanunic9379.rideplan.live.ShareStop.BY_RIDER) }
        RoomShareService.onExtendRequested = { hub.extendRoomSharing() }
        RoomShareService.onStartFailed = { hub.stopRoomSharing(io.github.nanunic9379.rideplan.live.ShareStop.BY_RIDER) }
        hub.onRoomChange = { status ->
            if (status == null) RoomShareService.hide(app)
            else RoomShareService.show(app, RoomShareService.Notice(status.roomName.orEmpty(), status.endsAtWallMs ?: 0L))
        }
        hub.onRoomReminder = { status, canExtend -> RoomShareService.remind(app, status.roomName.orEmpty(), canExtend) }
        return io.github.nanunic9379.rideplan.live.RoomShareActions(
            request = {
                // The notification is part of the promise (always visible, with Stop): without it nothing is shared.
                navigation.requestLocation() &&
                    (Build.VERSION.SDK_INT < 33 || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED)
            },
            hub = hub,
            ridingNotices = RidingToYouNotifier.actions(this),
        )
    }

    private fun emergencyAccess(): EmergencyAccess? {
        if (!packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TELEPHONY)) return null
        return EmergencyAccess(
            request = {
                if (emergencyGranted()) true
                else CompletableDeferred<Boolean>().also { emergencyAsked = it; emergencyPermissions.launch(EmergencyActions.PERMISSIONS) }.await()
            },
            pickContact = {
                val wait = CompletableDeferred<Uri?>().also { contactPicked = it }
                val launched = runCatching {
                    contactPicker.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
                }.isSuccess
                val uri = if (launched) wait.await() else null
                uri?.let { readContact(it) }
            },
        )
    }

    /** Name and number of the picked entry: the picker grants access to that one only. */
    private suspend fun readContact(uri: Uri): EmergencyContact? = withContext(Dispatchers.IO) {
        runCatching {
            val phone = ContactsContract.CommonDataKinds.Phone.NUMBER
            val name = ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
            contentResolver.query(uri, arrayOf(name, phone), null, null, null)?.use { c ->
                if (!c.moveToFirst()) null
                else EmergencyContact(c.getString(0).orEmpty(), c.getString(1) ?: return@use null)
            }
        }.getOrNull()
    }
    /** Public sharing on Nostr (#3): the key stays in the signer app. */
    private val nostrSigner = io.github.nanunic9379.rideplan.social.SignerRouter(
        AndroidNostrSigner(this),
        io.github.nanunic9379.rideplan.social.LocalNostrSigner(AndroidKeyVault(this)) { n ->
            ByteArray(n).also { java.security.SecureRandom().nextBytes(it) }
        },
    )
    private lateinit var nostr: io.github.nanunic9379.rideplan.social.NostrService

    /** The ride report PDF (#344): save, share and the folder for "Always". */
    private val rideReports = AndroidRideReports(this)

    /** Backup (#43): the user chooses where to save it (Downloads, Drive, ...). */
    private var pendingBackupPassword: String? = null

    private val saveBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val password = pendingBackupPassword
        pendingBackupPassword = null
        if (uri != null) backupIo {
            val text = withContext(Dispatchers.Main) { store.backupText(password) }
            contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
            withContext(Dispatchers.Main) {
                store.update { it.copy(settings = it.settings.copy(lastBackupAt = store.time())) }
            }
            BackupNotice.Saved
        }
    }

    private val restoreBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) backupIo {
            // A file is untrusted input: stop reading past the largest backup accepted.
            val text = contentResolver.openInputStream(uri)!!.use { BoundedRead.capped(it, MAX_BACKUP_BYTES, "backup file too big") }.decodeToString()
            withContext(Dispatchers.Main) { store.restoreFile(text) }
        }
    }

    /** Road report export and import (#739): the system document picker, no storage permission. */
    private var roadReportText: String? = null
    private var roadReportSaved: ((Boolean) -> Unit)? = null
    private var roadReportPicked: ((PickedFile?) -> Unit)? = null

    private val saveRoadReports = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val text = roadReportText
        val done = roadReportSaved
        roadReportText = null
        roadReportSaved = null
        if (uri == null || text == null) return@registerForActivityResult
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess
            }
            done?.invoke(ok)
        }
    }

    private val pickRoadReports = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val done = roadReportPicked
        roadReportPicked = null
        if (uri == null || done == null) return@registerForActivityResult
        lifecycleScope.launch {
            val picked = withContext(Dispatchers.IO) {
                runCatching {
                    // A file is untrusted input: read at most a little more than the largest one accepted.
                    val limit = RoadConditionExchange.MAX_FILE_CHARS + 1
                    val bytes = contentResolver.openInputStream(uri)!!.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (out.size() < limit) {
                            val n = input.read(buffer, 0, minOf(buffer.size, limit - out.size()))
                            if (n < 0) break
                            out.write(buffer, 0, n)
                        }
                        out.toByteArray()
                    }
                    val name = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "road-reports.json"
                    PickedFile(name, bytes.decodeToString())
                }.getOrNull()
            }
            // A file that cannot be read at all is handled like one that is not a road reports file.
            done(picked ?: PickedFile("road-reports.json", ""))
        }
    }

    /** "Export all rides" (#21): one .zip with a GPX per ride, where the user chooses. */
    private val exportRides = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@registerForActivityResult
        val saved = store.data.rides
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val files = RideExport.files(saved, store.data.privateZones, null) { "RidePlan" }
                    contentResolver.openOutputStream(uri, "wt")!!.use { out ->
                        ZipOutputStream(out).use { zip ->
                            files.forEach { (name, text) ->
                                zip.putNextEntry(ZipEntry(name))
                                zip.write(text.toByteArray())
                                zip.closeEntry()
                            }
                        }
                    }
                }.isSuccess
            }
            platform.exportNotice = ok
        }
    }

    private lateinit var platform: PlatformActions

    /** The app is in the small floating window (#439). */
    private var inPictureInPicture by mutableStateOf(false)
    /** Leaving the app now keeps it in the floating window: navigating, with the setting on. */
    private var pictureInPictureWanted = false

    private fun pictureInPictureSupported() = packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun pictureInPictureParams(autoEnter: Boolean) = PictureInPictureParams.Builder()
        .setAspectRatio(Rational(NavPip.ASPECT_WIDTH, NavPip.ASPECT_HEIGHT))
        .apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Android 12+ enters by itself when the rider leaves, with no flash of the full screen.
                setAutoEnterEnabled(autoEnter)
                // A turn banner is not video: it is drawn again at the new size, not scaled.
                setSeamlessResizeEnabled(false)
            }
        }
        .build()

    /** Turns the floating window on while navigating (#439), and off again when navigation ends. */
    private fun applyPictureInPicture(wanted: Boolean) {
        pictureInPictureWanted = wanted && pictureInPictureSupported()
        runCatching { setPictureInPictureParams(pictureInPictureParams(pictureInPictureWanted)) }
    }

    /** Before Android 12 the app has to ask for the window itself when the rider leaves. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (pictureInPictureWanted && Build.VERSION.SDK_INT < Build.VERSION_CODES.S && !isInPictureInPictureMode) {
            runCatching { enterPictureInPictureMode(pictureInPictureParams(true)) }
        }
    }

    private fun backupIo(block: suspend () -> BackupNotice?) {
        lifecycleScope.launch {
            store.backupNotice = runCatching { withContext(Dispatchers.IO) { block() } }.getOrElse { BackupNotice.Failed }
        }
    }


    private val openDocument = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) load { RideIntake.fromUri(this, uri) }
    }

    /**
     * Tells Android 12+ the theme chosen in Settings (#100), so the system splash at the next
     * start is already light or dark like the app, not like the phone. Same uiMode the app gets
     * anyway; uiMode changes are handled by the activity, so nothing is recreated.
     */
    private fun saveNightMode(theme: ThemeMode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val mode = when (theme) {
            ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
            ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
            ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
        }
        runCatching { getSystemService(UiModeManager::class.java)?.setApplicationNightMode(mode) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The orange splash with the nodding helmet (Theme.RidePlan.Starting): gone as soon as the
        // first frame is drawn, never held on screen to wait for anything.
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        RideMapNetwork.configure(this) // before the first map
        VoskModels.init(this)
        val actions = ImportActions(
            openFile = { openDocument.launch(arrayOf("*/*")) },
            readClipboard = ::clipboardText,
            importText = { text -> load { RideIntake.fromText(text) } },
            openRide = ::openRide,
            shareGpx = ::shareGpx,
            shareFiles = ::shareGpxFiles,
            shareText = ::shareText,
        )
        val routeActions = RouteActions(
            download = { download(it) },
            downloadOnMobile = { data ->
                // A saved ride waiting for Wi-Fi: "Download now" forces the background download (#418).
                val id = rides.savedId
                if (id != null && RoadDataBoard.status.value[id] is RoadDataStatus.WaitingForWifi) {
                    RoadDataWorker.enqueue(applicationContext, id, force = true)
                } else download(data, mobileConfirmed = true)
            },
            cancel = ::cancelRoute,
            retry = { rides.ride?.let(::planRoute) },
            changeOptions = ::changeOptions,
            applyRideSettings = ::applyRideSettings,
            changeBike = ::changeBike,
            savePreset = { name, options -> saveRouteSettings(routeSettings().withPreset(name, options, ProfileData.newId())) },
            deletePreset = { id -> saveRouteSettings(routeSettings().withoutPreset(id)) },
            toggleStop = { i -> rides.ride?.let { reroute(it.toggledStop(i)) } },
            editStops = ::editStops,
            findLoops = ::findLoops,
            fuelStations = { line -> withContext(Dispatchers.IO) { router.fuelNear(line, fetch = !mustAskForMobile()) } },
            fuelStationsIn = { area -> withContext(Dispatchers.IO) { router.fuelIn(area) } },
            townsAlong = { ride -> withContext(Dispatchers.IO) { router.townsAlong(ride) } },
            stationPrices = { line -> session.stationPrices.along(line) },
            roadNotes = {
                withContext(Dispatchers.IO) { router.roadNotes(fetch = !mustAskForMobile()) }
                    ?.let { if (store.data.settings.speedCameras) it else it.copy(cameras = emptyList()) }
            },
            checkTrack = ::checkTrack,
            searchPlaces = ::searchPlaces,
            // Offline place index of the road data on the phone (#90); fetched only when downloads are allowed now.
            searchPlacesOffline = { query, near ->
                withContext(Dispatchers.IO) {
                    val job = coroutineContext.job
                    router.searchPlaces(query, near, fetch = !mustAskForMobile()) { job.isActive }
                }
            },
            selectAlternative = { candidate ->
                rides.ride?.let { current ->
                    val choices = current.routeChoicesInStableOrder()
                    val selectedIndex = choices.indexOf(candidate).takeIf { it >= 0 } ?: 0
                    rides.ride = candidate.copy(
                        routeAlternatives = choices.filterIndexed { index, _ -> index != selectedIndex },
                        routeChoiceIndex = selectedIndex,
                    )
                }
            },
        )
        val fresh = session.store == null
        store = session.store ?: profileStore().also { session.store = it }
        RideDetectionRuntime.attach(store)
        // Launcher widgets (#643): the summary they read follows the profile, only when the rider allowed it.
        HomeWidgets.watch(this, store, lifecycleScope)
        if (fresh) {
            // A recording left by a navigation that never ended (the app was killed) goes now (#296 A6).
            lifecycleScope.launch(Dispatchers.IO) {
                RideRecording.discardStale(recordingFiles(this@MainActivity))
                AndroidRideReports.reportsDir(this@MainActivity).deleteRecursively()
            }
            routeSettings().let { rides.options = it.options; rides.defaultOptions = it.options; rides.presets = it.presets }
            // "Avoid zones in new routes" in Settings (#287) changes the default options of new rides.
            rides.setDefaultOptions = { saveRouteSettings(routeSettings().copy(options = it)) }
            // After the system closed the app in the background, the saved ride on screen comes back.
            savedInstanceState?.getString(STATE_RIDE)?.let { id -> store.data.rides.firstOrNull { it.id == id } }?.let { saved ->
                openRide(saved.toRide())
                rides.savedId = saved.id
                rides.panelOpen = savedInstanceState.getBoolean(STATE_PANEL, true)
            }
        }
        if (fresh) decideOpeningIntro(splash, savedInstanceState)
        cleanUnusedMapData()
        session.watchAutoData { navigation.lastKnownPosition() }
        // What the background download says about the saved ride on screen (#418); when its data arrives the route is planned.
        lifecycleScope.launch {
            kotlinx.coroutines.flow.combine(RoadDataBoard.status, snapshotFlow { rides.savedId }) { all, id -> id?.let(all::get) }
                .distinctUntilChanged()
                .collect { status ->
                    rides.roadData = status
                    if (status is RoadDataStatus.Ready && rides.route is RouteState.NeedsData) rides.ride?.let(::planRoute)
                    // The road on screen went a long way round while this data was coming (#1024).
                    val ride = rides.ride
                    if (status is RoadDataStatus.Ready && rides.route == RouteState.Idle && ride?.route != null && ride.route?.km == roundKm && routeJob?.isActive != true) {
                        routeJob = session.viewModelScope.launch { shorterWay(null, ride.stops.map { it.point }, DataPoints.fuelIn(ride.stops)) }
                    }
                }
        }
        val backupActions = BackupActions(
            save = { password ->
                pendingBackupPassword = password
                saveBackup.launch("rideplan-backup.json")
            },
            restore = { restoreBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
        )
        val whatsNewPreferences = getSharedPreferences("whats_new", MODE_PRIVATE)
        val lastSeenVersionCode = whatsNewPreferences.getInt("last_seen_version_code", -1).takeIf { it >= 0 }
        // Never updated since install: a new rider, who gets the welcome screen instead.
        val freshInstall = runCatching {
            packageManager.getPackageInfo(packageName, 0).let { it.firstInstallTime == it.lastUpdateTime }
        }.getOrDefault(false)
        if (freshInstall && lastSeenVersionCode == null) {
            whatsNewPreferences.edit().putInt("last_seen_version_code", BuildConfig.VERSION_CODE).apply()
        }
        // What's New is for the Stable channel (#183): Beta builds arrive several times a week and get
        // a short message in the update banner instead. Nothing is recorded as seen on Beta, so the
        // list of changes is complete when the rider moves to Stable.
        val fullWhatsNew = BuildConfig.DEBUG || UpdateChannels.showsFullWhatsNew(currentUpdateChannel(this))
        val showWhatsNew = fullWhatsNew && WhatsNewCatalog.shouldShow(
            versionCode = BuildConfig.VERSION_CODE,
            isDebugBuild = BuildConfig.DEBUG,
            lastSeenVersionCode = lastSeenVersionCode,
            freshInstall = freshInstall,
        )
        // An update with nothing to tell riders is recorded silently.
        if (fullWhatsNew && !showWhatsNew && lastSeenVersionCode != BuildConfig.VERSION_CODE) {
            whatsNewPreferences.edit().putInt("last_seen_version_code", BuildConfig.VERSION_CODE).apply()
        }
        val whatsNewActions = WhatsNewActions(
            versionCode = BuildConfig.VERSION_CODE,
            isDebugBuild = BuildConfig.DEBUG,
            showAtStartup = showWhatsNew,
            markSeen = { versionCode ->
                whatsNewPreferences.edit().putInt("last_seen_version_code", versionCode).apply()
            },
            lastSeenVersionCode = lastSeenVersionCode,
        )
        nostr = nostrService()
        val rideDetection = io.github.nanunic9379.rideplan.personal.RideDetectionActions(
            active = RideDetectionRuntime.enabled(this),
            // Called only from the consent dialog on the You tab: confirming it is the consent (#398).
            startAction = {
                RideDetectionRuntime.setConsented(this)
                startAutomaticRideDetection()
            },
            stopAction = { AutomaticRideService.stop(this) },
            shortcutAction = ::pinAutomaticRideShortcut,
            navigationAction = { AutomaticRideService.navigationChanged(this, it) },
            crashActive = RideDetectionRuntime.crashEnabled(this),
            // Called from the crash detection consent dialog on the Emergency page (#391).
            crashAction = { on -> if (on) startCrashDetection() else AutomaticRideService.setCrash(this, false) },
            fixAction = ::fixDetectionNotice,
            settingsAction = { AutomaticRideService.settingsChanged(this) },
            // The odometer count of the default bike (#610): confirming its dialog is the consent too.
            odometerAction = { on ->
                if (on) {
                    RideDetectionRuntime.setConsented(this)
                    startOdometerCount()
                } else AutomaticRideService.odometerChanged(this, false)
            },
            consented = RideDetectionRuntime.consented(this),
        )
        RideDetectionRuntime.actions = rideDetection
        RideDetectionRuntime.refreshNotice(this)
        // Groups, relays and private zones as they are now, read again at each use (#199).
        val nostrNow = nostr
        val storeNow = store
        // Counts only, no positions, names or keys: `adb logcat -s GroupShare` tells why a group member is not heard (#856).
        session.liveShare.diagnostics = { android.util.Log.i("GroupShare", it) }
        session.liveShare.tellRiding = { storeNow.data.settings.rideToYouTell }
        session.liveShare.source = io.github.nanunic9379.rideplan.live.LiveShareSource(
            groupFor = { id -> nostrNow.groups.resolve(id) },
            relays = { nostrNow.data.relays },
            zones = { storeNow.data.privateZones },
            picture = { storeNow.data.profile.groupPicture },
            inZone = { storeNow.data.settings.inPrivateZone },
            heldGroups = { nostrNow.groups.all().mapTo(HashSet()) { it.groupId } },
        )
        // Pictures kept from groups the rider left (an Undo had its time) go now, and whenever a group connection closes (#892).
        lifecycleScope.launch(Dispatchers.IO) { session.liveShare.pruneGroupPictures() }
        platform = PlatformActions(
            versionName = BuildConfig.VERSION_NAME,
            buildNumber = BuildConfig.VERSION_CODE,
            openUrl = ::openUrl,
            reportProblem = ::reportProblem,
            crashReport = CrashReportActions(
                pending = CrashCapture.enabled(this) && CrashCapture.report(this) != null,
                enabled = CrashCapture.enabled(this),
                shareAction = ::shareCrashReport,
                dismissAction = { CrashCapture.delete(this) },
                enabledAction = { CrashCapture.setEnabled(this, it) },
            ),
            deviceInfo = ProblemReport.Device(
                androidVersion = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                model = ProblemReport.model(Build.MANUFACTURER, Build.MODEL),
            ),
            exportAll = { exportRides.launch("rideplan-rides.zip") },
            roadReportFiles = RoadReportFileActions(
                save = { name, text, done ->
                    roadReportText = text
                    roadReportSaved = done
                    saveRoadReports.launch(name)
                },
                pick = { done ->
                    roadReportPicked = done
                    pickRoadReports.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                },
            ),
            language = if (Build.VERSION.SDK_INT >= 33) languageActions() else null,
            mapData = MapDataActions(
                list = { router.mapData() },
                delete = { item -> cancelRoute(); router.delete(item) },
                freeBytes = router::freeBytes,
                mustAskForMobile = ::mustAskForMobile,
                update = { item, mobileConfirmed, finished ->
                    val download = item.updateData
                    if (download == null || (!mobileConfirmed && mustAskForMobile())) {
                        finished(if (download == null) RouteError.NETWORK else RouteError.WIFI_ONLY)
                    } else lifecycleScope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                val progress: (Long) -> Unit = {}
                                val parallel = PackProgress.width(store.data.settings.parallelDownloads)
                                when (download) {
                                    is RegionDownload -> router.download(download.region, isActive = { isActive }, progress)
                                    is CellsDownload -> router.download(download, isActive = { isActive }, progress, parallel = parallel)
                                    is AreasDownload -> router.download(download, isActive = { isActive }, progress, parallel = parallel)
                                }
                            }
                            finished(null)
                        } catch (e: RouteException) {
                            // A full phone (#111) says so instead of blaming the connection.
                            finished(e.error)
                        } catch (_: Exception) {
                            finished(RouteError.NETWORK)
                        }
                    }
                },
            ),
            wipeDevice = ::wipeDevice,
            photoSpotPhotos = photoSpotPhotos(),
            updates = updateActions(this, lifecycleScope),
            storeUpdates = storeUpdateActions(this),
            backgroundUpdateChecksAvailable = BuildConfig.FLAVOR == "github" && !BuildConfig.DEBUG,
            region = android.content.res.Resources.getSystem().configuration.locales[0].country.ifEmpty { null },
            nostr = nostr,
            keyBackup = io.github.nanunic9379.rideplan.social.KeyBackupActions(
                copy = ::copySensitiveText,
                paste = ::clipboardText,
                share = ::shareText,
                secureScreen = ::setSecureScreen,
            ),
            emergency = emergencyAccess(),
            voiceCommandsAvailable = AndroidVoiceInput.phoneAvailable(this),
            online = onlineFlow,
            offlineVoice = io.github.nanunic9379.rideplan.nav.OfflineVoiceActions(
                phoneRecognizer = AndroidVoiceInput.phoneAvailable(this),
                states = VoskModels.states,
                download = VoskModels::download,
                cancel = VoskModels::cancel,
                delete = VoskModels::delete,
                // A model is 40 to 50 MB: always asked on a metered network, whatever the road-data setting.
                mustAskForMobile = { getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered == true },
            ),
            mediaAccess = MediaAccessActions(
                granted = MediaSessionBridge.accessGranted,
                openSettings = { runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } },
            ),
            whatsNew = whatsNewActions,
            resolveRideName = ::resolveRideName,
            fetchWeather = WeatherFetch::get,
            elevation = session.elevation.actions,
            fetchCircuit = WeatherFetch::circuit,
            placeFetch = WeatherFetch.place,
            nearby = nearbyAccess(),
            roomShare = roomShareActions(),
            homeWidgets = io.github.nanunic9379.rideplan.personal.HomeWidgetActions,
            pickPicture = ::pickPicture,
            prices = session.prices.updates,
            rawRide = RawRideActions(
                size = {
                    maxOf(
                        recordingFiles(this).size(RideRecording.LAST) ?: 0L,
                        RideDetectionRuntime.recordings(this).size(RideRecording.LAST) ?: 0L,
                    ).takeIf { it > 0L }
                },
                share = ::shareRawRide,
                delete = {
                    RideRecording.deleteAll(recordingFiles(this))
                    RideRecording.deleteAll(RideDetectionRuntime.recordings(this))
                },
            ),
            rideReport = rideReports.actions,
            bikeHistoryPdf = rideReports.bikeHistory,
            rideDetection = rideDetection,
            pictureInPictureAvailable = pictureInPictureSupported(),
            rideShortcut = RideShortcutActions(::pinRideShortcut).takeIf { ShortcutManagerCompat.isRequestPinShortcutSupported(this) },
            placeShortcuts = io.github.nanunic9379.rideplan.personal.PlaceShortcutActions(::pinPlaceShortcut),
        )
        WipeLeftovers.crashReport = platform.crashReport
        // The extras of an interrupted wipe may have deleted the report between the read above and this line, with nobody
        // to tell: the entry is read again now that it can be told.
        if (CrashCapture.report(this) == null) platform.crashReport?.forget()
        onBackPressedDispatcher.addCallback(this, backToHome)
        addOnPictureInPictureModeChangedListener { info -> inPictureInPicture = info.isInPictureInPictureMode }
        setContent {
            val pictureInPicture = NavPip.wanted(rides.navigating, store.data.settings.pictureInPicture)
            SideEffect { applyPictureInPicture(pictureInPicture) }
            // The system bars follow the theme chosen in Settings, not only the phone's.
            val dark = when (store.data.settings.theme) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            val theme = store.data.settings.theme
            LaunchedEffect(theme) { saveNightMode(theme) }
            // A ride opened during navigation (#399) is shown once the navigation is over.
            LaunchedEffect(rides.navigating, rides.held) { rides.takeHeld()?.let(::open) }
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                // Set again from the app theme: a dark app theme on a light phone must not keep dark icons (#945).
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
                onDispose {}
            }
            App(
                rides = rides,
                store = store,
                importActions = actions,
                routeActions = routeActions,
                backupActions = backupActions,
                mapViews = MapViewPrefs(this),
                platform = platform,
                navigation = navigation,
                // The ride group's live positions (#200); fake friends instead in debug builds when asked for.
                friendsFeed = remember { DebugFriends.feed(intent) ?: session.liveShare.feed },
                liveShare = session.liveShare,
                inPictureInPicture = inPictureInPicture,
                roadConditions = session.roadConditions,
                openingIntro = session.openingIntro,
                onOpeningIntroDone = { session.openingIntro = false },
                overlay = {
                    UpdateOverlay(
                        checkAtStart = store.data.settings.checkUpdates,
                        backgroundChecksEnabled = store.data.settings.backgroundUpdateChecks,
                        onBackgroundCheckPermissionDenied = {
                            store.update { it.copy(settings = it.settings.copy(backgroundUpdateChecks = false)) }
                        },
                    )
                },
            )
        }
        if (intent?.action == ACTION_START_AUTOMATIC_RIDE && InternalEntry.allowed(intent)) startAutomaticRideDetection()
        else if (savedInstanceState == null) handle(intent)
        keepRideShortcutsInSync()
        keepPlaceShortcutsInSync()
        moveShortcutsToInternalEntry()
        askMaintenancePermission()
        warmUpForStops()
        refreshPlacesForPlanning()
        syncFollowedRidesCheck()
    }

    /**
     * The opening animation plays on a cold start from the launcher only: the first activity of a
     * new process, opened from its icon, with the switch on in Settings and nothing that asks for
     * stillness (animations removed, Battery Saver, TalkBack) or for speed (a navigation going
     * on). Back from the background, a rotation, a link or a notification start the app at once.
     * The app loads under the animation meanwhile, so it adds no wait of its own.
     */
    private fun decideOpeningIntro(splash: SplashScreen, savedInstanceState: Bundle?) {
        val coldStart = !openingIntroClaimed && savedInstanceState == null
        openingIntroClaimed = true
        val launcher = intent?.let { it.action == Intent.ACTION_MAIN && it.hasCategory(Intent.CATEGORY_LAUNCHER) } == true
        val settings = store.data.settings
        val animationsOff = runCatching {
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
        val play = OpeningIntroGate.shouldPlay(
            coldStart = coldStart,
            fromLauncher = launcher,
            enabled = settings.openingAnimation,
            reducedMotion = settings.reduceMotion || animationsOff,
            powerSaving = getSystemService(PowerManager::class.java)?.isPowerSaveMode == true,
            screenReader = getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true,
            navigating = rides.navigating,
        )
        session.openingIntro = play
        if (!play) return
        // The splash helmet fades into the orange of the animation, which draws its own helmet later.
        splash.setOnExitAnimationListener { provider ->
            val icon = provider.iconView
            icon.animate()
                .alpha(0f)
                .scaleX(1.15f)
                .scaleY(1.15f)
                .setDuration(220L)
                .withEndAction { provider.remove() }
                .start()
        }
    }

    /** Resolve a readable default name for a map-planned ride; null keeps the existing fallback. */
    private suspend fun resolveRideName(points: List<LatLon>): String? = withContext(Dispatchers.IO) {
        if (points.size < 2) return@withContext null
        val geocoder = Geocoder(this@MainActivity, Locale.getDefault())
        @Suppress("DEPRECATION")
        fun locality(point: LatLon): String? = runCatching {
            geocoder.getFromLocation(point.lat, point.lon, 1)?.firstOrNull()?.let { address ->
                sequenceOf(address.locality, address.subLocality, address.subAdminArea, address.adminArea)
                    .filterNotNull()
                    .firstOrNull(String::isNotBlank)
                    ?.trim()
            }
        }.getOrNull()

        val start = locality(points.first()) ?: return@withContext null
        val end = locality(points.last()) ?: return@withContext null
        if (start.equals(end, ignoreCase = true)) start else "$start - $end"
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        rides.savedId?.takeIf { rides.ride != null }?.let { outState.putString(STATE_RIDE, it) }
        outState.putBoolean(STATE_PANEL, rides.panelOpen)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // A link, a notification or a shortcut wants a screen now: the opening animation gives way.
        session.openingIntro = false
        if (intent.action == ACTION_START_AUTOMATIC_RIDE && InternalEntry.allowed(intent)) startAutomaticRideDetection() else handle(intent)
    }

    override fun onResume() {
        super.onResume()
        MediaSessionBridge.refreshAccess(this)
        // Maintenance items that came close while the app was away, e.g. after a navigated ride (#611).
        MaintenanceNotifier.check(this)
        FuelReserveNotifier.check(this)
        // Back in the app: a permission may have changed in the system settings, and a detection
        // left paused after a reboot can start again now that the app is in the foreground (#391).
        if (RideDetectionRuntime.actions != null) {
            if (!AutomaticRideService.running && RideDetectionRuntime.plan(this).running && RideDetectionRuntime.hasLocation(this)) {
                AutomaticRideService.ensureRunning(this)
            }
            RideDetectionRuntime.refreshNotice(this)
        }
    }

    /** "Share" from Google Maps (text with the link) or opening a GPX/KML/KMZ file. */
    private fun handle(intent: Intent?) {
        intent ?: return
        // This activity is exported: shortcut and widget actions count only when they came through InternalEntryActivity.
        if (!InternalEntry.allowed(intent)) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val stream = streamExtra(intent)
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                when {
                    stream != null -> loadFile(stream)
                    !text.isNullOrBlank() -> openText(text)
                }
            }
            ACTION_OPEN_RIDE -> openRideFromShortcut(intent.getStringExtra(EXTRA_RIDE_ID))
            RidingToYouNotifier.ACTION_SHOW -> intent.getStringExtra(RidingToYouNotifier.EXTRA_RIDER)?.let { io.github.nanunic9379.rideplan.live.RidingToYouBus.show.value = it }
            PlaceShortcut.ACTION -> goToPlace(intent.getStringExtra(PlaceShortcut.EXTRA_PLACE_ID))
            WidgetIntents.ACTION -> openFromWidget(intent)
            WidgetIntents.ACTION_FUEL_STATION -> goToFuelStation()
            Intent.ACTION_VIEW -> intent.data?.let { uri ->
                if (uri.scheme == "content" || uri.scheme == "file") loadFile(uri)
                else openText(uri.toString())
            }
        }
    }

    /**
     * Text or a link from outside (#5, #699): one place (geo:, google.navigation:, a Google Maps place,
     * coordinates) goes to the planning flow; anything else, like a route with several stops, is a ride.
     */
    private fun openText(text: String) {
        // An invite to a group without a ride (#835): the card asks whether to join; nothing is sent.
        io.github.nanunic9379.rideplan.ride.GroupLink.parse(text)?.let { rides.groupJoin = it; return }
        // Several rides in one link (#850): the dialog lists them.
        if (io.github.nanunic9379.rideplan.ride.RideBundle.isLink(text)) {
            runCatching { io.github.nanunic9379.rideplan.ride.RideBundle.decodeLink(text) }
                .onSuccess { rides.bundleIn = it }.onFailure { rides.error = it }
            return
        }
        val parsed = ExternalDestinations.parse(text)
        val link = text.trim().let { it.startsWith("geo:", true) || it.startsWith("google.navigation:", true) }
        when {
            parsed == null && link -> showIncomingError(ImportError.UNKNOWN_FORMAT)
            parsed == null -> loadIncoming { RideIntake.fromText(text) }
            parsed is ExternalDestination.ShortLink -> {
                if (rides.hasPlanInProgress) return showIncomingError(ImportError.DESTINATION_BUSY)
                // Opening the short link needs the internet: a place and a ride look the same until it is open.
                rides.error = null
                rides.busy = true
                session.viewModelScope.launch {
                    val full = withContext(Dispatchers.IO) { runCatching { RideIntake.expand(parsed.url) } }
                    rides.busy = false
                    full.onFailure { rides.error = it }.onSuccess { url ->
                        val place = ExternalDestinations.parse(url)
                        if (place != null && place !is ExternalDestination.ShortLink) deliver(place)
                        else if (rides.hasPlanInProgress) showIncomingError(ImportError.DESTINATION_BUSY) else load { RideImport.parse(url) }
                    }
                }
            }
            else -> deliver(parsed)
        }
    }

    /** The place goes to the map unless the rider turned this off in Settings (#699). */
    private fun deliver(destination: ExternalDestination) {
        if (!store.data.settings.openExternalLinks) {
            showIncomingError(ImportError.EXTERNAL_LINKS_OFF)
            return
        }
        rides.error = null
        rides.incoming = destination
    }

    private fun showIncomingError(error: ImportError) {
        rides.error = ImportException(error)
        // The message sits on Home and on the map: bring the rider to one of them.
        if (!rides.onMap && rides.page != Page.HOME) rides.tab(Page.HOME)
    }

    /**
     * Back always goes one level up (#21): off the map to the page it was opened from, then
     * page by page, then to the Rides tab; from there it does what Android always does.
     */
    private val backToHome = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (rides.tourOpen && !rides.navigating) {
                // Back closes the guided tour (#295), which puts the screen back as it was.
                rides.tourOpen = false
            } else if (rides.navigating) {
                // Asks first (#66): an edge swipe with a glove must not end guidance.
                rides.endNavigationAsked = true
            } else if (rides.askBeforeLeavingPlan()) {
                // Planning with points on the map (#33): the map asks before discarding them.
                Unit
            } else if (rides.onMap) {
                cancelRoute()
                rides.goHome()
            } else if (rides.back()) {
                Unit
            } else if (rides.page != Page.HOME) {
                rides.tab(Page.HOME)
            } else {
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
                isEnabled = true
            }
        }
    }

    /**
     * Profile and saved rides in an app file (#41): they stay on the phone.
     * Written to a temporary file and then renamed: an interruption cannot corrupt anything.
     */
    private fun profileStore(): ProfileStore {
        return RideDetectionRuntime.store(this)
    }

    private fun startAutomaticRideDetection() {
        // The You tab's dialog records the consent; the launcher shortcut only works after it.
        if (!RideDetectionRuntime.consented(this)) {
            Toast.makeText(this, R.string.auto_ride_needs_consent, Toast.LENGTH_LONG).show()
            return
        }
        withDetectionPermissions { AutomaticRideService.start(this@MainActivity) }
    }

    /** Counting km on the odometer (#610) runs the same background detection, so it needs the same permissions. */
    private fun startOdometerCount() = withDetectionPermissions { AutomaticRideService.odometerChanged(this@MainActivity, true) }

    private fun withDetectionPermissions(start: () -> Unit) {
        lifecycleScope.launch {
            if (!navigation.requestLocation()) {
                Toast.makeText(this@MainActivity, R.string.auto_ride_location_needed, Toast.LENGTH_LONG).show()
                return@launch
            }
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this@MainActivity, R.string.auto_ride_notification_permission, Toast.LENGTH_LONG).show()
                runCatching {
                    startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                }
                return@launch
            }
            start()
        }
    }

    /** Crash detection outside navigation (#391): location to know the rider moves, notifications for the alert. */
    private fun startCrashDetection() {
        lifecycleScope.launch {
            if (!navigation.requestLocation()) {
                Toast.makeText(this@MainActivity, R.string.detect_crash_location_needed, Toast.LENGTH_LONG).show()
                RideDetectionRuntime.actions?.updateCrash(false)
                return@launch
            }
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this@MainActivity, R.string.detect_crash_notification_permission, Toast.LENGTH_LONG).show()
                runCatching {
                    startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                }
                RideDetectionRuntime.actions?.updateCrash(false)
                return@launch
            }
            AutomaticRideService.setCrash(this@MainActivity, true)
        }
    }

    /** The fix button of the notice next to the detection switches (#391). */
    private fun fixDetectionNotice(notice: io.github.nanunic9379.rideplan.personal.DetectionNotice) {
        when (notice) {
            io.github.nanunic9379.rideplan.personal.DetectionNotice.LOCATION -> lifecycleScope.launch {
                navigation.requestLocation()
                AutomaticRideService.settingsChanged(this@MainActivity)
            }
            io.github.nanunic9379.rideplan.personal.DetectionNotice.NOTIFICATIONS -> runCatching {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
            // Android shows "Allow all the time" only in its own settings page, reached from this request.
            io.github.nanunic9379.rideplan.personal.DetectionNotice.RESTART_NEEDS_TAP -> if (Build.VERSION.SDK_INT >= 29) {
                runCatching { backgroundLocationPermission.launch(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION) }
            }
        }
    }

    /** Pins a launcher shortcut; Android asks the rider to confirm adding it. */
    private fun pinAutomaticRideShortcut() {
        if (!RideDetectionRuntime.consented(this)) return
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(this)) {
            Toast.makeText(this, R.string.auto_ride_shortcut_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        val shortcut = automaticRideShortcutInfo()
        ShortcutManagerCompat.requestPinShortcut(this, shortcut, null)
    }

    private fun automaticRideShortcutInfo(): ShortcutInfoCompat {
        val shortcutIntent = InternalEntry.wrap(this, Intent().apply {
            action = ACTION_START_AUTOMATIC_RIDE
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        })
        return ShortcutInfoCompat.Builder(this, "automatic-ride-detection")
            .setShortLabel(getString(R.string.app_name))
            .setLongLabel(getString(R.string.auto_ride_shortcut_long))
            .setIcon(IconCompat.createWithResource(this, R.mipmap.ic_launcher))
            .setIntent(shortcutIntent)
            .build()
    }

    /**
     * Shortcuts pinned before MainActivity stopped accepting shortcut actions from outside pointed
     * straight at it: once, they are pointed at [InternalEntryActivity] instead.
     */
    private fun moveShortcutsToInternalEntry() {
        val prefs = getSharedPreferences("shortcut_entry", MODE_PRIVATE)
        if (prefs.getBoolean("internal_entry", false)) return
        runCatching {
            val updated = ShortcutManagerCompat.getShortcuts(this, ShortcutManagerCompat.FLAG_MATCH_PINNED).mapNotNull { pinned ->
                val rideId = RideShortcut.rideIdOf(pinned.id)
                when {
                    pinned.id == "automatic-ride-detection" -> automaticRideShortcutInfo()
                    rideId != null && store.data.rides.any { it.id == rideId } -> rideShortcutInfo(rideId, pinned.shortLabel.toString())
                    else -> null
                }
            }
            if (updated.isNotEmpty()) ShortcutManagerCompat.updateShortcuts(this, updated)
            prefs.edit().putBoolean("internal_entry", true).apply()
        }
    }

    private fun rideShortcutInfo(rideId: String, name: String): ShortcutInfoCompat {
        // Only the ride id travels in the intent: the ride is looked up in the app when it is tapped.
        val shortcutIntent = InternalEntry.wrap(this, Intent().apply {
            action = ACTION_OPEN_RIDE
            putExtra(EXTRA_RIDE_ID, rideId)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        })
        return ShortcutInfoCompat.Builder(this, RideShortcut.shortcutId(rideId))
            .setShortLabel(name)
            .setLongLabel(name)
            .setIcon(IconCompat.createWithResource(this, R.mipmap.ic_launcher))
            .setIntent(shortcutIntent)
            .build()
    }

    /** "Add to home screen" on a ride (#170); Android asks the rider to confirm adding it. */
    private fun pinRideShortcut(rideId: String, name: String) {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(this)) {
            Toast.makeText(this, R.string.auto_ride_shortcut_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        ShortcutManagerCompat.requestPinShortcut(this, rideShortcutInfo(rideId, name.ifBlank { getString(R.string.app_name) }), null)
    }

    /**
     * A tap on a launcher widget (#643): only a screen opens. Nothing starts recording, GPS or
     * navigation by itself; during a navigation the screen on top stays as it is.
     */
    private fun openFromWidget(intent: Intent) {
        if (rides.navigating) return
        when (intent.getStringExtra(WidgetIntents.EXTRA_TARGET)) {
            "start", WidgetIntents.TARGET_PLAN -> rides.tab(Page.MAP)
            "next_ride" -> openRideFromShortcut(intent.getStringExtra(WidgetIntents.EXTRA_RIDE_ID))
            WidgetIntents.TARGET_GARAGE -> {
                rides.tab(Page.YOU)
                rides.open(Dest.Garage)
            }
            WidgetIntents.TARGET_TANK -> {
                rides.tab(Page.MAP)
                rides.tankSheet = true
            }
            WidgetIntents.TARGET_PLACES -> {
                rides.tab(Page.YOU)
                rides.open(Dest.Places)
            }
            else -> Unit
        }
    }

    /**
     * A tap on a "Go to" tile of the widget or on a place shortcut (#755): the one outside tap that starts a trip.
     * The intent holds the place id only; the place is looked up here. A deleted place opens the Saved places list
     * and says so, the switch off says so, and during a navigation nothing changes. A trip that can start at once waits
     * behind a Cancel strip first (see [io.github.nanunic9379.rideplan.ride.QuickTripFlow.GUARD_MS]).
     */
    private fun goToPlace(placeId: String?) {
        when (val target = PlaceShortcut.resolve(placeId, store.data.places, store.data.settings.quickPlaces)) {
            PlaceShortcut.Target.None -> Unit
            PlaceShortcut.Target.Off -> Toast.makeText(this, R.string.place_shortcut_off, Toast.LENGTH_LONG).show()
            PlaceShortcut.Target.Missing -> {
                Toast.makeText(this, R.string.place_shortcut_deleted, Toast.LENGTH_LONG).show()
                // Not while navigating (#399): it would end the navigation and lose the recording.
                if (!rides.navigating) {
                    rides.tab(Page.YOU)
                    rides.open(Dest.Places)
                }
            }
            is PlaceShortcut.Target.Open -> if (!rides.navigating) rides.goToFromOutside(target.place)
        }
    }

    /**
     * The "Fuel station" button of the widget (#878), shown only in reserve. The intent carries nothing: the position is read
     * here, once, and kept nowhere. The cheapest station with a fresh price within reach ([FuelNearby]) becomes a quick trip,
     * behind the same Cancel strip as a "Go to" tile. No position or no station list says so; no fresh price takes the nearest
     * station and says so; no road data is the quick trip's own sheet.
     */
    private fun goToFuelStation() {
        if (rides.navigating) return
        val kmLeft = store.data.defaultBike?.tankEstimate?.kmLeft?.toDouble()
        lifecycleScope.launch {
            val here = navigation.lastKnownPosition() ?: navigation.currentPosition()
            if (here == null) return@launch toastLong(R.string.fuel_station_no_gps)
            val radius = FuelNearby.radiusKm(kmLeft)
            val stations = withContext(Dispatchers.IO) { router.fuelIn(FuelMap.around(here, radius)) }
                ?: return@launch toastLong(R.string.fuel_station_no_list)
            val prices = (session.stationPrices.along(listOf(here)) as? StationPriceResult.Ready)?.stations.orEmpty()
            val around = FuelNearby.around(here, radius, stations, prices, todayIso(System.currentTimeMillis()))
            val choice = FuelNearby.choose(around) ?: return@launch toastLong(R.string.fuel_station_none)
            if (!choice.pricesKnown) toastLong(R.string.fuel_station_no_prices)
            val point = choice.candidate.station.point
            val name = choice.candidate.station.label ?: getString(R.string.fuel_station_default_name)
            rides.goToFromOutside(SavedPlace("fuel-station", name, point.lat, point.lon, PlaceIcon.PIN.key))
        }
    }

    private fun toastLong(res: Int) = Toast.makeText(this, res, Toast.LENGTH_LONG).show()

    private fun placeShortcutInfo(entry: PlaceShortcut.Entry): ShortcutInfoCompat {
        // Only the place id travels in the intent: the place is looked up in the app when it is tapped.
        val shortcutIntent = InternalEntry.wrap(this, Intent().apply {
            action = PlaceShortcut.ACTION
            putExtra(PlaceShortcut.EXTRA_PLACE_ID, PlaceShortcut.placeIdOf(entry.shortcutId))
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        })
        return ShortcutInfoCompat.Builder(this, entry.shortcutId)
            .setShortLabel(entry.label)
            .setLongLabel(entry.label)
            .setIcon(PlaceShortcutIcons.of(this, entry.icon))
            .setIntent(shortcutIntent)
            .build()
    }

    /** "Add to home screen" on a saved place (#755); Android asks the rider to confirm adding it. */
    private fun pinPlaceShortcut(placeId: String, name: String) {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(this)) {
            Toast.makeText(this, R.string.auto_ride_shortcut_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        val place = store.data.places.firstOrNull { it.id == placeId } ?: return
        val entry = PlaceShortcut.Entry(PlaceShortcut.shortcutId(place.id), place.name.ifBlank { name }, place.icon)
        ShortcutManagerCompat.requestPinShortcut(this, placeShortcutInfo(entry), null)
    }

    /**
     * Keeps the launcher shortcuts of saved places in step with them (#755), the way [keepRideShortcutsInSync] does for rides:
     * the first 4 places are the dynamic shortcuts; pinned ones follow renames, icons and the delete (disabled with a message,
     * enabled again by Undo). Turning "Launcher shortcuts" off removes the dynamic ones and disables the pinned ones.
     */
    private fun keepPlaceShortcutsInSync() {
        val known = mutableMapOf<String, PlaceShortcut.Entry?>()
        var lastDynamic: List<PlaceShortcut.Entry>? = null
        lifecycleScope.launch {
            snapshotFlow { Triple(store.data.places, store.data.settings.launcherShortcuts, store.data.settings.quickPlaces) }.collect { (places, shortcuts, goTo) ->
                runCatching {
                    val pinned = ShortcutManagerCompat.getShortcuts(this@MainActivity, ShortcutManagerCompat.FLAG_MATCH_PINNED).map { it.id }
                    val sync = PlaceShortcut.sync(places, shortcuts && goTo, pinned, known, lastDynamic)
                    sync.dynamic?.let {
                        ShortcutManagerCompat.setDynamicShortcuts(this@MainActivity, it.map(::placeShortcutInfo))
                        lastDynamic = it
                    }
                    if (sync.refresh.isNotEmpty()) {
                        val infos = sync.refresh.map(::placeShortcutInfo)
                        ShortcutManagerCompat.enableShortcuts(this@MainActivity, infos)
                        ShortcutManagerCompat.updateShortcuts(this@MainActivity, infos)
                        sync.refresh.forEach { known[it.shortcutId] = it }
                    }
                    if (sync.deleted.isNotEmpty()) {
                        ShortcutManagerCompat.disableShortcuts(this@MainActivity, sync.deleted, getString(R.string.place_shortcut_deleted))
                        sync.deleted.forEach { known[it] = null }
                    }
                    if (sync.off.isNotEmpty()) {
                        ShortcutManagerCompat.disableShortcuts(this@MainActivity, sync.off, getString(R.string.place_shortcut_off))
                        sync.off.forEach { known[it] = null }
                    }
                }
            }
        }
    }

    /** A tapped ride shortcut: the ride if it still exists, otherwise the Rides list and a short message. */
    private fun openRideFromShortcut(rideId: String?) {
        when (val target = RideShortcut.resolve(rideId, store.data.rides)) {
            RideShortcut.Target.None -> Unit
            RideShortcut.Target.Missing -> {
                Toast.makeText(this, R.string.ride_shortcut_missing, Toast.LENGTH_LONG).show()
                // Not while navigating (#399): it would end the navigation and lose the recording.
                if (!rides.navigating) {
                    rides.goHome()
                    rides.tab(Page.HOME)
                }
            }
            is RideShortcut.Target.Open -> {
                if (rides.navigating) return
                rides.tab(Page.HOME)
                openRide(target.ride.toRide())
                rides.savedId = target.ride.id
                store.update { it.opened(target.ride.id, store.time()) }
            }
        }
    }

    /** Asks for the notification permission when the maintenance notices are turned on (#611). */
    private fun askMaintenancePermission() {
        lifecycleScope.launch {
            snapshotFlow { store.data.settings.maintenanceNotifications || store.data.bikes.any { it.reserveNotification } }.collect { on ->
                if (on && Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    runCatching { maintenancePermission.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
                }
            }
        }
    }

    /** While the stops of a ride are being chosen, the engines for the road between them are opened (#989). */
    private fun warmUpForStops() {
        lifecycleScope.launch {
            snapshotFlow { rides.plan?.points?.takeIf { !rides.navigating } }.collectLatest { points ->
                if (points == null) return@collectLatest
                // From the second stop on the calculation has started by itself and opens them.
                if (points.size > 1 && rides.route != RouteState.Idle) return@collectLatest
                val defer = store.data.settings.routeFirst
                withContext(Dispatchers.IO) {
                    val job = coroutineContext.job
                    router.warmUp(points, defer) { !job.isActive }
                }
            }
        }
    }

    /** The planning opened: the lists of places a search reads are fetched meanwhile, not when the rider searches (#90). */
    private fun refreshPlacesForPlanning() {
        lifecycleScope.launch {
            snapshotFlow { rides.plan != null && !rides.navigating }.collect { planning ->
                if (planning && !mustAskForMobile()) launch(Dispatchers.IO) { runCatching { router.refreshPlaces() } }
            }
        }
    }

    /** Keeps the daily check of followed rides (#160) in step with its switch; asks for notifications when it is turned on. */
    private fun syncFollowedRidesCheck() {
        lifecycleScope.launch {
            snapshotFlow { nostr.data }.collect { data ->
                if (data.dailyCheck && data.enabled && !FollowedRidesWorker.notificationsAllowed(this@MainActivity)) {
                    runCatching { followedRidesPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
                }
                FollowedRidesWorker.sync(this@MainActivity, data)
            }
        }
    }

    /** Pinned shortcuts of deleted rides are disabled, those of renamed rides get the new name (#170). */
    private fun keepRideShortcutsInSync() {
        val disabledHere = mutableSetOf<String>()
        lifecycleScope.launch {
            snapshotFlow { store.data.rides.map { it.id to it.name } }.collect {
                runCatching {
                    val pinned = ShortcutManagerCompat.getShortcuts(this@MainActivity, ShortcutManagerCompat.FLAG_MATCH_PINNED)
                        .map { RideShortcut.Pinned(it.id, it.shortLabel.toString()) }
                    val sync = RideShortcut.sync(pinned, store.data.rides)
                    // A deleted ride brought back by Undo gets its shortcut back.
                    val back = disabledHere.filter { id -> RideShortcut.rideIdOf(id)?.let { r -> store.data.rides.any { it.id == r } } == true }
                    if (back.isNotEmpty()) {
                        ShortcutManagerCompat.enableShortcuts(this@MainActivity, back.mapNotNull { id -> RideShortcut.rideIdOf(id)?.let { rideShortcutInfo(it, pinned.firstOrNull { p -> p.shortcutId == id }?.label ?: getString(R.string.app_name)) } })
                        disabledHere.removeAll(back.toSet())
                    }
                    if (sync.disable.isNotEmpty()) {
                        ShortcutManagerCompat.disableShortcuts(this@MainActivity, sync.disable, getString(R.string.ride_shortcut_disabled))
                        disabledHere += sync.disable
                    }
                    if (sync.rename.isNotEmpty()) {
                        ShortcutManagerCompat.updateShortcuts(
                            this@MainActivity,
                            sync.rename.mapNotNull { r -> RideShortcut.rideIdOf(r.shortcutId)?.let { rideShortcutInfo(it, r.label) } },
                        )
                    }
                }
            }
        }
    }

    /** Nostr settings, relays and followed rides (#3): their own app file, never in the backup. */
    private fun nostrService(): io.github.nanunic9379.rideplan.social.NostrService {
        val file = File(filesDir, "nostr.json")
        val social = io.github.nanunic9379.rideplan.social.SocialStore(
            read = { file.takeIf { it.exists() }?.readText() },
            write = { text ->
                io.github.nanunic9379.rideplan.profile.DurableFile(file, keepBackup = true).write(text)
            },
        )
        val pool = FollowedRidesWorker.relayPool(social)
        return io.github.nanunic9379.rideplan.social.NostrService(social, store, nostrSigner, pool)
    }

    /** A ride from "Your rides": straight onto the map, routed again if needed. */
    private fun openRide(ride: Ride) {
        routeJob?.cancel()
        // The ride keeps the options it was routed with (#64): editing it does not switch mode.
        routeSettings().let { rides.options = ride.optionsOr(it.options); rides.defaultOptions = it.options; rides.presets = it.presets }
        rides.show(Result.success(ride))
        if (ride.needsRoute) planRoute(ride)
    }

    @Suppress("DEPRECATION")
    private fun streamExtra(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else intent.getParcelableExtra(Intent.EXTRA_STREAM)

    /**
     * GPX in the app cache, handed over through Android's "Share" menu (Garmin, WhatsApp,
     * Drive...). Only the ride file is readable from outside, and only by the chosen app.
     */
    /** The ride link (#6) to a chat or an email. */
    private fun shareText(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, null))
    }

    private fun shareGpx(ride: Ride, fallbackName: String, mode: io.github.nanunic9379.rideplan.ride.GpxMode) {
        lifecycleScope.launch {
            val uri = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(cacheDir, "shared").apply { deleteRecursively(); mkdirs() }
                    val file = File(dir, GpxExport.fileName(ride, fallbackName))
                    file.writeText(GpxExport.write(ride, fallbackName, mode))
                    FileProvider.getUriForFile(this@MainActivity, "$packageName.files", file)
                }.getOrNull()
            } ?: return@launch
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/gpx+xml"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TITLE, uri.lastPathSegment)
                clipData = ClipData.newRawUri(null, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(send, null))
        }
    }

    /**
     * The raw data of the last ride (#296 A6), for checking the lean estimate or a bug report: a
     * copy in the app cache, readable only by the app the rider chooses.
     */
    private fun shareRawRide() {
        lifecycleScope.launch {
            val uri = withContext(Dispatchers.IO) {
                runCatching {
                    val navKept = File(File(filesDir, "recording"), RideRecording.LAST)
                    val autoKept = File(File(filesDir, "automatic_recording"), RideRecording.LAST)
                    val kept = listOf(navKept, autoKept).filter(File::isFile).maxByOrNull(File::lastModified)
                        ?: return@runCatching null
                    val dir = File(cacheDir, "shared").apply { deleteRecursively(); mkdirs() }
                    val file = File(dir, "rideplan-last-ride.rec")
                    kept.copyTo(file, overwrite = true)
                    FileProvider.getUriForFile(this@MainActivity, "$packageName.files", file)
                }.getOrNull()
            } ?: return@launch
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(null, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(send, null))
        }
    }

    /** The days of a trip (#12): several GPX files in one share, each readable only by the chosen app. */
    private fun shareGpxFiles(files: List<Pair<String, String>>) {
        if (files.isEmpty()) return
        lifecycleScope.launch {
            val uris = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(cacheDir, "shared").apply { deleteRecursively(); mkdirs() }
                    files.map { (name, gpx) ->
                        val file = File(dir, name).apply { writeText(gpx) }
                        FileProvider.getUriForFile(this@MainActivity, "$packageName.files", file)
                    }
                }.getOrNull()
            } ?: return@launch
            val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
            else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            send.apply {
                type = when {
                    files.all { it.first.endsWith(".csv") } -> "text/csv"
                    files.all { it.first.endsWith(".json") } -> "application/json"
                    files.all { it.first.endsWith(".${io.github.nanunic9379.rideplan.ride.RideBundle.FILE_EXTENSION}") } -> io.github.nanunic9379.rideplan.ride.RideBundle.FILE_MIME
                    else -> "application/gpx+xml"
                }
                clipData = ClipData.newRawUri(null, uris[0]).also { clip -> uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) } }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(send, null))
        }
    }

    private fun clipboardText(): String? {
        val cm = getSystemService(ClipboardManager::class.java) ?: return null
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).coerceToText(this)?.toString()
    }

    private val clipboardClear = android.os.Handler(android.os.Looper.getMainLooper())

    /**
     * Copies [text] marked as sensitive (Android 13 hides it from the paste preview) and clears the
     * clipboard after [clearAfterSeconds] (#96), unless something else was copied meanwhile.
     */
    private fun copySensitiveText(text: String, clearAfterSeconds: Int) {
        val cm = getSystemService(ClipboardManager::class.java) ?: return
        val clip = ClipData.newPlainText("RidePlan", text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = android.os.PersistableBundle().apply { putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true) }
        }
        cm.setPrimaryClip(clip)
        clipboardClear.removeCallbacksAndMessages(null)
        clipboardClear.postDelayed({
            // In the background the clipboard may not be readable: then it is cleared anyway.
            val now = runCatching { cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString() }.getOrNull()
            if (now == null || now == text) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) cm.clearPrimaryClip()
                else cm.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }, clearAfterSeconds * 1000L)
    }

    /** Keeps the key and code screens out of screenshots and the recents view (#96). Debug builds stay capturable for the UI audit. */
    private fun setSecureScreen(on: Boolean) {
        if (BuildConfig.DEBUG) return
        runOnUiThread {
            if (on) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    /** "Report a problem" (#308): a prefilled draft in the mail app, or the address on the clipboard. */
    private fun reportProblem(subject: String, body: String) {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(Links.SUPPORT_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            runCatching {
                getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("RidePlan", Links.SUPPORT_EMAIL))
                Toast.makeText(this, getString(R.string.report_no_mail_app, Links.SUPPORT_EMAIL), Toast.LENGTH_LONG).show()
            }
        }
    }

    /** The last crash report (#388) through the share sheet; the rider picks where it goes. */
    private fun shareCrashReport() {
        val text = CrashCapture.report(this) ?: return
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_EMAIL, arrayOf(Links.SUPPORT_EMAIL))
            .putExtra(Intent.EXTRA_SUBJECT, "RidePlan ${BuildConfig.VERSION_NAME} - crash report")
            .putExtra(Intent.EXTRA_TEXT, text)
        runCatching { startActivity(Intent.createChooser(send, null)) }
    }

    private fun openUrl(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    /** App language (#21) through Android 13's per-app languages: it survives restarts. */
    @RequiresApi(33)
    private fun languageActions(): LanguageActions {
        val locales = getSystemService(LocaleManager::class.java)
        return LanguageActions(
            current = { locales.applicationLocales.takeIf { !it.isEmpty }?.get(0)?.toLanguageTag() },
            set = { tag -> locales.applicationLocales = if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag) },
        )
    }

    /**
     * Automatic cleanup of unused map and road data (#266), once per run of the app, when the
     * app starts: the rider chose the period in Downloaded map data. It waits (and tries again at
     * the next start) while a ride is open, planned or navigated, so nothing it needs goes.
     */
    private fun cleanUnusedMapData() {
        val days = store.data.settings.mapCleanupDays
        if (days <= 0 || session.mapCleanupDone) return
        if (rides.ride != null || rides.plan != null || rides.navigating) return
        session.mapCleanupDone = true
        lifecycleScope.launch {
            val roads = withContext(Dispatchers.IO) { runCatching { router.removeUnused(days) }.getOrDefault(0L) }
            if (BuildConfig.DEBUG) android.util.Log.i("MapCleanup", "removed $roads bytes after $days days")
        }
    }

    /** "Delete all data" (#21): what lives outside the profile file. */
    private fun wipeDevice() {
        cancelRoute()
        rides.goHome()
        getSharedPreferences("map", MODE_PRIVATE).edit().clear().apply()
        getSharedPreferences("route", MODE_PRIVATE).edit().clear().apply()
        routeSettings().let { rides.options = it.options; rides.defaultOptions = it.options; rides.presets = it.presets }
        File(cacheDir, "shared").deleteRecursively()
        File(filesDir, "recording").deleteRecursively()
        // A ride still in memory must not be saved into the new profile when the service stops.
        AutomaticRideService.discardRide()
        RideRecording.deleteAll(RideDetectionRuntime.recordings(this))
        File(filesDir, "automatic_recording").deleteRecursively()
        PhotoSpotFiles.wipe(filesDir)
        AndroidRideReports.reportsDir(this).deleteRecursively()
        AndroidRideReports.archiveDir(this).deleteRecursively()
        rideReports.forget()
        lifecycleScope.launch(Dispatchers.IO) { router.wipe() }
        session.rideMaps.wipe()
        nostr.store.wipe()
        session.groupPictures.forgetAll()
        File(filesDir, "group-pictures").deleteRecursively()
        VoskModels.wipe()
        session.prices.wipe()
        session.stationPrices.wipe()
        session.elevation.wipe()
        // Left on purpose (#909):
        // - `navigation` prefs (location refused for good, battery offer shown), `shortcut_entry` (migration flag) and
        //   `whats_new` (last version seen): no personal data, they describe the phone or the app version.
        // - Pinned and dynamic launcher shortcuts: keepRideShortcutsInSync and keepPlaceShortcutsInSync disable them
        //   as soon as the wiped profile has no rides or places.
        // - The profile files: ProfileStore.wipe() replaces them and removes their copies.
        //
        // Everything else outside the profile (crash report file, Nostr key and copies, road condition copies, the preferences of
        // arrivals, followed rides, widgets, detection consent and report folder, scheduled data work, notices, the widget
        // redraw) is cleared by WipeLeftovers, the profile store's wipeExtras step. The wipe marker covers it, so
        // a wipe interrupted by the process dying finishes it at the next start (#903, #909).
        // That step runs inside store.wipe(), right after this function returns. The detection switches, the service and the
        // crash report entry are reset there too, once the preferences are cleared, so memory and preferences agree.
    }

    /**
     * Road data only on Wi-Fi (#21): on a metered network the download waits for a confirmation
     * in the ride sheet instead of failing.
     */
    private fun mustAskForMobile(): Boolean {
        if (!store.data.settings.wifiOnly) return false
        val cm = getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.isActiveNetworkMetered
    }

    /** Whether the phone has a working internet connection, as it changes (#99): for the Explore map notice. */
    private val onlineFlow: kotlinx.coroutines.flow.Flow<Boolean> by lazy {
        val cm = getSystemService(ConnectivityManager::class.java)
        if (cm == null) kotlinx.coroutines.flow.flowOf(true) else kotlinx.coroutines.flow.callbackFlow {
            // The callback only reports changes: the state now comes first.
            val now = cm.getNetworkCapabilities(cm.activeNetwork)
            trySend(now != null && now.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                now.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED))
            val callback = object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) {
                    trySend(caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                        caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED))
                }
                override fun onLost(network: android.net.Network) { trySend(false) }
            }
            runCatching { cm.registerDefaultNetworkCallback(callback) }.onFailure { trySend(true) }
            awaitClose { runCatching { cm.unregisterNetworkCallback(callback) } }
        }.distinctUntilChanged()
    }

    /** A file from another app: never a local file or one of this app's own providers (#security). */
    private fun loadFile(uri: Uri) {
        if (!RideIntake.mayRead(uri, packageName)) return showIncomingError(ImportError.FILE_UNREADABLE)
        loadIncoming { RideIntake.fromUri(this, uri) }
    }

    /** A ride from outside: a plan being drawn is never replaced by it, the same as for an incoming place. */
    private fun loadIncoming(block: () -> Ride) {
        if (rides.hasPlanInProgress) return showIncomingError(ImportError.DESTINATION_BUSY)
        load(block)
    }

    private fun load(block: () -> Ride) {
        rides.error = null
        rides.busy = true
        session.viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching(block) }
            // Several rides in one file or link (#850): the list of received rides, over whatever is open.
            (result.exceptionOrNull() as? io.github.nanunic9379.rideplan.ride.BundleInput)?.let { rides.busy = false; rides.bundleIn = it.received; return@launch }
            // Not while navigating (#399): it would end the navigation and lose the recording.
            if (rides.navigating) rides.hold(result) else open(result)
        }
    }

    private fun open(result: Result<Ride>) {
        routeJob?.cancel()
        // A ride received by link is calculated the way the sender set it up (#50);
        // your saved preferences do not change and come back with the next ride.
        result.getOrNull()?.let { rides.options = it.sharedOptions ?: loadOptions() }
        rides.show(result)
        // The ride group invite (#197) stays with the screen state, not with the routed ride.
        result.getOrNull()?.copy(invite = null)?.takeIf { it.needsRoute }?.let(::planRoute)
    }

    /**
     * Road route for a ride made only of stops (#3): with the data already downloaded it starts
     * right away, otherwise it offers to download the grid cells around the ride (#45). Whole
     * regions downloaded earlier still work; they are offered only while the cells are not published.
     */
    private fun planRoute(ride: Ride, before: List<LatLon> = emptyList()) {
        routeJob?.cancel()
        routeJob = session.viewModelScope.launch {
            rides.route = RouteState.Checking
            launch(Dispatchers.IO) { router.prepareEngine() }
            routeStep(ride) {
                val points = ride.stops.map { it.point }
                val fuel = DataPoints.fuelIn(ride.stops)
                // Fuel stops added next to the road calculated [before] need no other data (#1023).
                if (before.isNotEmpty() && fuel.isNotEmpty()) withContext(Dispatchers.Default) { router.nextToRoad(fuel.map(points::get), before) }
                val local: RoutingData? = withContext(Dispatchers.IO) { router.localData(points, deferDetails = store.data.settings.routeFirst, fuel = fuel) }
                if (local != null) {
                    // Packs fetched by themselves for another ride stay while this one is open (#418).
                    withContext(Dispatchers.IO) { runCatching { router.hold(AutoData.OPEN_RIDE, points, fuel) } }
                    compute(ride, local)
                    shorterWay(local, points, fuel)
                } else {
                    var outside = emptyList<OutsideStop>()
                    var missing: MissingCoverage? = null
                    val download: DataDownload? = withContext(Dispatchers.IO) {
                        // Areas of road data (#14): the one covering the ride, see RoutingAreas.
                        val published = router.publishedAreas(points, fuel)
                        outside = outsideStops(ride.stops, published.orEmpty())
                        val plan = if (published != null) router.plan(published, points, store.data.settings.routeFirst, fuel)
                        else RoutingRegion.bestFor(router.published(), points)?.let(::RegionDownload)
                        // The countries with no data, from every area of the index (#270): a ride in
                        // Turkey has no area near it at all, and would get only "no data here".
                        if (plan == null) missing = MissingCoverage.of(router.areas(), points)
                        plan
                    }
                    when {
                        // Stops with no area's data, or areas that do not meet: say which (#14, #270).
                        download == null && outside.isNotEmpty() -> rides.route = RouteState.NotCovered(outside, missing)
                        // Nothing known online: the cells on the phone, if they cover the stops (#14).
                        download == null -> withContext(Dispatchers.IO) { router.localData(points, strict = false, deferDetails = store.data.settings.routeFirst, fuel = fuel, around = true) }
                            ?.let { compute(ride, it) } ?: run { rides.route = RouteState.NotCovered(outside, missing) }
                        download is CellsDownload && download.packs.isEmpty() -> compute(ride, RoutingData.Cells(download.cells, download.area))
                        download is AreasDownload && download.ready -> compute(ride, download.data)
                        // Fetched by itself while the route waits (#418), within the rider's network rules.
                        // A saved ride's data is already coming from the background download: show it, do not fetch twice (#418).
                        rides.savedId?.let { RoadDataBoard.status.value[it] } is RoadDataStatus.Downloading ->
                            rides.route = RouteState.NeedsData(download, freeBytes = router.freeBytes())
                        session.autoDecision(download) == AutoData.Decision.AUTO -> fetch(ride, download, automatic = true)
                        else -> rides.route = RouteState.NeedsData(
                            download,
                            freeBytes = router.freeBytes(),
                            // Automatic downloads on, too big for mobile data: it waits for Wi-Fi (#418).
                            waitingForWifi = download !is RegionDownload && store.data.settings.autoRoadData && session.metered(),
                        )
                    }
                }
            }
        }
    }

    /** The length of the road on screen when it goes a long way round for want of data (#1024): calculated again when the data arrives. */
    private var roundKm: Double? = null

    /**
     * The road on screen, calculated with [data] from the phone, goes a long way round because of
     * the areas it has (#1024): the data for the shorter way is fetched meanwhile, within the
     * rider's network rules, and the ride is calculated again, once. The road on screen stays until
     * the new one is ready, and whatever fails. Data in use is never replaced for this.
     */
    private suspend fun shorterWay(data: RoutingData?, points: List<LatLon>, fuel: Set<Int>) {
        val km = rides.ride?.route?.km ?: return
        val defer = store.data.settings.routeFirst
        fun same() = !rides.navigating && rides.ride?.let { r -> r.route?.km == km && r.stops.map { it.point } == points } == true
        /** What the phone has now, when it no longer goes a long way round. */
        suspend fun better(): RoutingData? = withContext(Dispatchers.IO) {
            router.localData(points, deferDetails = defer, fuel = fuel)?.takeIf { !router.goesRound(it, points, fuel) }
        }
        try {
            if (data != null && !withContext(Dispatchers.IO) { router.goesRound(data, points, fuel) }) return
            roundKm = km
            // The background download of a saved ride may be bringing it already.
            rides.savedId?.let { id -> withTimeoutOrNull(BACKGROUND_WAIT_MS) { RoadDataBoard.status.first { it[id] !is RoadDataStatus.Downloading } } }
            var found = better()
            if (found == null) {
                val plan = withContext(Dispatchers.IO) { router.publishedAreas(points, fuel)?.let { router.plan(it, points, defer, fuel) } }
                // An area with a newer build online would be emptied first: only the ones that just miss packs.
                val parts = when (plan) {
                    is AreasDownload -> plan.parts
                    is CellsDownload -> listOf(plan)
                    else -> emptyList()
                }.filter { !it.wipe && it.packs.isNotEmpty() }
                if (parts.isEmpty() || !same() || session.autoDecision(AreasDownload(parts, emptyList())) != AutoData.Decision.AUTO) return
                val width = PackProgress.width(store.data.settings.parallelDownloads)
                withContext(Dispatchers.IO) { for (part in parts) router.download(part, isActive = { isActive && same() }, {}, AutoData.OPEN_RIDE, width) }
                found = better()
            }
            val now = rides.ride
            if (found != null && now != null && same() && rides.route == RouteState.Idle) {
                compute(now, found)
                roundKm = null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("RouteFailed", "shorter way: ${e.javaClass.simpleName}")
            if (same() && rides.route == RouteState.Computing) rides.route = RouteState.Idle
        }
    }

    private fun download(data: DataDownload, mobileConfirmed: Boolean = false) {
        val ride = rides.ride ?: return
        if (!mobileConfirmed && mustAskForMobile()) {
            rides.route = RouteState.NeedsData(data, onMobile = true, freeBytes = router.freeBytes())
            return
        }
        routeJob?.cancel()
        routeJob = session.viewModelScope.launch {
            routeStep(ride) { fetch(ride, data, automatic = false) }
        }
    }

    /**
     * Downloads [data] and routes [ride] with it. [automatic] (#418): fetched by itself, a short
     * status line with the area names, and the packs are temporary (removed when the ride closes,
     * unless another ride needs them). Otherwise the rider asked: the packs stay.
     */
    private suspend fun fetch(ride: Ride, data: DataDownload, automatic: Boolean) {
        val names = if (automatic) withContext(Dispatchers.IO) {
            val byId = router.areas().associate { it.id to it.name }
            data.areaIds().map { byId[it] ?: it }
        } else emptyList()
        val holder = if (automatic) AutoData.OPEN_RIDE else null
        rides.route = RouteState.Downloading(data, 0, automatic, names)
        val progress = { done: Long -> rides.route = RouteState.Downloading(data, done, automatic, names) }
        // The rider pressed the button: the packs fetched earlier by themselves for this ride are theirs too.
        if (!automatic) withContext(Dispatchers.IO) { runCatching { router.adopt(ride.stops.map { it.point }, DataPoints.fuelIn(ride.stops)) } }
        when (data) {
            is RegionDownload -> {
                withContext(Dispatchers.IO) { router.download(data.region, isActive = { isActive }, progress) }
                compute(ride, RoutingData.Region(data.region))
            }
            is CellsDownload -> {
                withContext(Dispatchers.IO) { router.download(data, isActive = { isActive }, progress, holder, PackProgress.width(store.data.settings.parallelDownloads)) }
                compute(ride, RoutingData.Cells(data.cells, data.area))
            }
            is AreasDownload -> {
                withContext(Dispatchers.IO) { router.download(data, isActive = { isActive }, progress, holder, PackProgress.width(store.data.settings.parallelDownloads)) }
                compute(ride, data.data)
            }
        }
    }

    /**
     * New preferences (#4): they stay for the next rides and the ride on screen is routed again.
     * During a download nothing is interrupted: the routing after the download already uses them.
     */
    private fun changeOptions(options: RouteOptions) {
        applyRideSettings(options, rides.ride?.bikeId, makeDefault = false)
    }

    /** A ride's preferences stay on that ride; changing future rides is always an explicit choice (#101). */
    private fun applyRideSettings(options: RouteOptions, bikeId: String?, makeDefault: Boolean) {
        val current = rides.ride ?: return
        val previousOptions = rides.options
        val previousBike = store.data.bikeFor(current)
        val applied = current.withRideSettings(options, bikeId, rides.defaultOptions, makeDefault)
        val updated = applied.ride
        val nextBike = store.data.bikeFor(updated)
        val routeChanged = previousOptions.forBike(previousBike) != options.forBike(nextBike)
        rides.options = options
        rides.plan?.let { rides.plan = it.copy(bikeId = bikeId) }
        if (makeDefault) {
            saveRouteSettings(routeSettings().copy(options = applied.defaultOptions))
            rides.defaultOptions = applied.defaultOptions
        }
        if (routeChanged && updated.routable) reroute(updated.unrouted()) else rides.ride = updated
    }

    /**
     * Another garage bike for the ride on screen (#102). The default bike does not change. When
     * the bike's rules change the road (under 150 cc or not, #8) the ride is routed again.
     */
    private fun changeBike(bikeId: String) {
        applyRideSettings(rides.options, bikeId, makeDefault = false)
    }

    /** The road of the ride on screen, when it is calculated: not the line of an imported track. */
    private fun calculatedRoad(): List<LatLon> = rides.ride?.takeIf { it.route != null }?.track.orEmpty()

    /** Ride changed (preferences or stops): route it again, if possible already. */
    private fun reroute(fresh: Ride) {
        val before = calculatedRoad()
        rides.ride = fresh
        if (fresh.routable && rides.route !is RouteState.Downloading && rides.route !is RouteState.NeedsData) planRoute(fresh, before)
    }

    /**
     * Stops edited on the map (#2): route the new ride right away. A pending data offer is
     * planned again, since the new stops may need other cells.
     */
    private fun editStops(fresh: Ride) {
        val before = calculatedRoad()
        rides.ride = fresh
        when {
            fresh.routable -> if (rides.route !is RouteState.Downloading) planRoute(fresh, before)
            // A ride being planned with less than two points (#33): nothing to route yet.
            rides.route !is RouteState.Downloading -> { routeJob?.cancel(); rides.route = RouteState.Idle }
        }
    }

    /**
     * The route settings on the phone (#30): one JSON value. Preferences saved before #30 (four
     * separate values) are read once and become the starting point.
     */
    private fun routeSettings(): RouteSettings {
        val p = getSharedPreferences("route", MODE_PRIVATE)
        return RouteSettings.decode(p.getString(ROUTE_SETTINGS, null)) ?: RouteSettings.legacy(
            curves = p.getString("curves", null),
            avoidHighways = p.getBoolean("avoidHighways", false),
            avoidTolls = p.getBoolean("avoidTolls", false),
            avoidFerries = p.getBoolean("avoidFerries", false),
        )
    }

    private fun saveRouteSettings(settings: RouteSettings) {
        rides.presets = settings.presets
        rides.defaultOptions = settings.options
        getSharedPreferences("route", MODE_PRIVATE).edit().putString(ROUTE_SETTINGS, settings.encode()).apply()
    }

    private fun loadOptions(): RouteOptions = routeSettings().options

    private fun cancelRoute() {
        routeJob?.cancel()
        val state = rides.route
        rides.route = if (state is RouteState.Downloading) RouteState.NeedsData(state.download, freeBytes = router.freeBytes()) else RouteState.Idle
    }

    private suspend fun compute(ride: Ride, data: RoutingData) {
        // Before the state, which shows it: the road of another ride must not appear under this one.
        rides.roadSoFar = emptyList()
        rides.route = RouteState.Computing
        // Under 150 cc the bike forbids motorways, whatever the preferences say. The bike is the
        // one chosen for this ride, else the default one (#102).
        val asked = rides.options
        val bike = store.data.bikeFor(ride)
        // The ban applies where a crossed country forbids the bike (#148): first the countries of
        // the stops, then, if the road wandered into another one, the countries of the road.
        // Looked for only for such a bike: on a long ride it takes a second or more.
        var options = if (bike?.avoidsMotorways != true) asked else asked.forBike(bike, MotorwayCountries.of(ride.stops.map { it.point }))
        // Restricted zones (#287): the engine does not read ZTL hours, so the app routes again with the zones that matter excluded.
        var avoidUsed = ride.avoid
        val zones = if (asked.avoidZtl) withContext(Dispatchers.IO) { router.roadNotes(fetch = false)?.ztl.orEmpty() } else emptyList()
        val ztlAt = ZtlTime.of((ride.date?.let { it * 86_400_000L } ?: (System.currentTimeMillis() / 86_400_000L * 86_400_000L)), localMinutesOfDay())
        val ztlLanguage = java.util.Locale.getDefault().language
        // The road shows leg by leg while it is being found (#989): only the first time, a second try would take it back.
        var firstTry = true
        fun routeAround(opts: RouteOptions, cancelled: () -> Boolean): ValhallaRoute.Result {
            val show: ((List<List<LatLon>>) -> Unit)? = if (firstTry) ({ road -> if (!cancelled()) rides.roadSoFar = road }) else null
            firstTry = false
            val first = router.route(ride, data, opts, alternatives = ride.stops.size == 2, cancelled = cancelled, onRoad = show)
            if (zones.isEmpty()) return first
            val around = ZtlAvoid.around(first, { it.shape }, zones, ride.avoid, bike.ztlVehicle, ztlAt, ztlLanguage) { avoid ->
                runCatching { router.route(ride.copy(avoid = avoid), data, opts, alternatives = ride.stops.size == 2, cancelled = cancelled) }.getOrNull()
            }
            avoidUsed = around.avoid
            return around.result
        }
        val outcome = withContext(Dispatchers.Default) {
            val job = coroutineContext.job
            val cancelled = { !job.isActive }
            // Top curves level still on dirt: one level lower, and the ride sheet says so (#9).
            var main = CurvesFallback.route(options) { routeAround(it, cancelled) }
            if (!options.noMotorways && bike?.avoidsMotorways == true &&
                CountryRules.anyForbidsSmallBike(Countries.crossed(main.result.shape))
            ) {
                options = asked.forBike(bike)
                main = CurvesFallback.route(options) { routeAround(it, cancelled) }
            }
            main
        }
        // Equal is enough: a copy of the same ride (saved, renamed back) must not cost a second calculation.
        if (rides.ride == ride) {
            // The options asked for stay with the ride (#64): saved, shared and reopened with it.
            val alternatives = outcome.result.alternatives.map { alternative ->
                ride.routed(alternative, data, outcome.options).copy(sharedOptions = asked)
            }
            val shown = ride.copy(avoid = avoidUsed).routed(outcome.result.copy(alternatives = emptyList()), data, outcome.options, loweredFrom = outcome.loweredFrom)
                .copy(sharedOptions = asked, routeAlternatives = alternatives, routeChoiceIndex = 0)
            rides.ride = shown
            rides.route = RouteState.Idle
            // Unless this is already the fastest route, also compute it (#30): the ride sheet and
            // the route settings tell how much longer the ride gets. Same data, no instructions:
            // one more local computation, on a long ride as slow as the first, so the road is shown
            // before it (#989). If it fails it does not matter: the ride stays valid.
            val fast = RidingMode.FAST.options.forBike(bike)
            if (options == fast) return
            val base = withContext(Dispatchers.Default) {
                val job = coroutineContext.job
                // Given up as soon as nobody can see it: the engine is one, and the next ride waits for it.
                val useless = { !job.isActive || rides.navigating || rides.ride?.route !== shown.route }
                runCatching { router.route(ride, data, fast, instructions = false, cancelled = useless) }.getOrNull()
            } ?: return
            // Never under a navigation: a new ride object would start it again.
            // The ride may have got a name or a day meanwhile: what counts is that its road is still this one.
            val now = rides.ride
            if (now != null && now.route === shown.route && !rides.navigating) {
                rides.ride = now.copy(route = now.route?.copy(baseline = RouteInfo.Baseline(base.km, base.seconds)))
            }
        } else {
            // The ride changed meanwhile (a stop tapped while planning, #33, or edited during a
            // download): route the ride now on screen instead of leaving "Calculating" behind.
            val now = rides.ride
            if (now != null && now.needsRoute) planRoute(now) else if (rides.route == RouteState.Computing) rides.route = RouteState.Idle
        }
    }

    /** Address lookup uses Android's configured geocoder and keeps only names and coordinates. */
    private suspend fun searchPlaces(query: String): List<PlaceResult> = withContext(Dispatchers.IO) {
        if (query.isBlank() || !Geocoder.isPresent()) return@withContext emptyList()
        runCatching {
            @Suppress("DEPRECATION")
            Geocoder(this@MainActivity, java.util.Locale.getDefault()).getFromLocationName(query, 5)
                .orEmpty()
                .mapNotNull { address ->
                    val label = address.getAddressLine(0) ?: address.featureName ?: return@mapNotNull null
                    PlaceResult(label, LatLon(address.latitude, address.longitude))
                }
                .distinctBy { it.point }
        }.getOrDefault(emptyList())
    }

    /** Routing errors in the ride card, only if the same ride is still on screen. */

    private suspend fun routeStep(ride: Ride, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: RouteException) {
            // The engine's raw text stays in the log: the card shows a plain sentence (#843).
            android.util.Log.w("RouteFailed", "${e.error}: ${e.detail}")
            if (rides.ride === ride) rides.route = RouteState.Failed(e.error, e.detail)
        } catch (e: Exception) {
            android.util.Log.w("RouteFailed", "unexpected", e)
            if (rides.ride === ride) rides.route = RouteState.Failed(RouteError.ENGINE, e.javaClass.simpleName)
        }
    }

    override fun onStop() {
        // The writer thread may not get to run if the process is killed in the background.
        runCatching { RideDetectionRuntime.store(this).flush() }
        super.onStop()
    }

    override fun onDestroy() {
        // The entry holds this activity through its actions: do not keep it past the activity (unless a newer one replaced it).
        if (::platform.isInitialized) WipeLeftovers.release(platform.crashReport)
        navigation.close()
        runCatching { RideDetectionRuntime.store(this).flush() }
        super.onDestroy()
    }

    /**
     * Ban check of an imported track (#9), only on the road data already on the phone: nothing is
     * downloaded for a warning. Null when there is no data for the track.
     */
    private suspend fun checkTrack(track: List<LatLon>, noMotorways: Boolean): TrackBans? =
        withContext(Dispatchers.IO) {
            val data = router.localData(track, strict = false, deferDetails = store.data.settings.routeFirst) ?: return@withContext null
            val job = coroutineContext.job
            runCatching { router.checkTrack(track, data, noMotorways) { !job.isActive } }.getOrNull()
        }

    /**
     * Off-route during navigation (#5): a new route from where the rider is to the stops still
     * ahead, with the same options, only on the road data already on the phone (no download while
     * riding). Null if there is no data here or Valhalla finds no road.
     */
    private suspend fun rerouteFromHere(ride: Ride, from: LatLon, heading: Double?, stops: List<Stop>, options: RouteOptions): Ride? =
        withContext(Dispatchers.IO) {
            val all = listOf(Stop(null, from)) + stops
            val points = all.map { it.point }
            val data = router.localData(points, strict = false, deferDetails = store.data.settings.routeFirst, fuel = DataPoints.fuelIn(all)) ?: return@withContext null
            val job = coroutineContext.job
            val fresh = ride.copy(track = emptyList(), stops = all, route = null, maneuvers = emptyList(), speedLimits = SpeedLimits.NONE)
            runCatching { fresh.routed(router.route(fresh, data, options, startHeading = heading, priority = RoutePriority.NAVIGATION, cancelled = { !job.isActive }), data, options) }.getOrNull()
        }

    /**
     * Loop rides (#168): circles around [start] routed on the road data on the phone, with the
     * riding mode and bike of the plan. Only where the data is already downloaded.
     */
    private suspend fun findLoops(start: LatLon, target: LoopTarget, turn: Double, progress: (Int) -> Unit): LoopOutcome =
        withContext(Dispatchers.IO) {
            if (router.localData(listOf(start), strict = false) == null) return@withContext LoopOutcome.NotCovered
            val options = rides.options.forBike(store.data.bikeFor(rides.ride))
            val job = coroutineContext.job
            LoopSearch.run(start, target, options.curves, turn, isActive = { isActive }, progress = progress) { points ->
                val data = router.localData(points) ?: router.localData(points, strict = false)
                    ?: return@run LoopAttempt.NotCovered
                val ride = Ride(null, emptyList(), LoopSearch.stops(points), Ride.Source.PLANNED)
                try {
                    val result = router.route(ride, data, options, instructions = false, cancelled = { !job.isActive })
                    LoopAttempt.Routed(result.km, result.seconds, result.shape)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    LoopAttempt.Failed
                }
            }
        }
}

/** The first activity of this process already decided about the opening animation. */
private var openingIntroClaimed = false
/** The largest backup file read back; a ride backup is far smaller, anything bigger is not one. */
/** How long a shorter way waits for the background download of the ride (#1024) before it is fetched here. */
private const val BACKGROUND_WAIT_MS = 5 * 60_000L
private const val MAX_BACKUP_BYTES = 64 * 1024 * 1024
private const val STATE_RIDE = "ride"
private const val STATE_PANEL = "panel"
private const val ACTION_OPEN_RIDE = "io.github.nanunic9379.rideplan.OPEN_RIDE"
private const val EXTRA_RIDE_ID = "ride_id"
private const val ACTION_START_AUTOMATIC_RIDE = "io.github.nanunic9379.rideplan.START_AUTOMATIC_RIDE"

/** Route settings and presets as JSON (#30), in the "route" preferences. */
private const val ROUTE_SETTINGS = "settings"
