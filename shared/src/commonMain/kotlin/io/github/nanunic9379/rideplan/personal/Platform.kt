package io.github.nanunic9379.rideplan.personal

import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import io.github.nanunic9379.rideplan.update.UpdateChannel
import io.github.nanunic9379.rideplan.log.RideReportDoc
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import androidx.compose.runtime.setValue
import io.github.nanunic9379.rideplan.route.DataDownload

/** A piece of road data on the phone (#21): a region, or all the cells around your rides. */
/** [area]: name of the road-data area (#14), only when the phone has cells of more than one. */
data class MapDataItem(
    val id: String,
    val bytes: Long,
    val isCells: Boolean,
    val area: String? = null,
    val osmDate: String? = null,
    val isStale: Boolean = false,
    val updateBytes: Long? = null,
    val updateData: DataDownload? = null,
    /** Milliseconds when the data was last used or downloaded; null if unknown (#266). */
    val lastUsed: Long? = null,
    /** Needed by the ride on screen: automatic cleanup never removes it (#266). */
    val inUse: Boolean = false,
    /** Of [bytes], the part fetched by itself for rides (#418): removed once no ride needs it. */
    val autoBytes: Long = 0,
)

/** What only the platform can do for the personal area (#21). Every action is optional. */
@Stable
class PlatformActions(
    val versionName: String,
    /** The build number (Android versionCode), shown next to [versionName] in About (#872); 0 hides it. */
    val buildNumber: Int = 0,
    /** Opens a web page in the browser: the only way the personal area goes online. */
    val openUrl: (String) -> Unit,
    /** "Export all rides": the user chooses where to save a .zip of GPX files. */
    val exportAll: (() -> Unit)? = null,
    /** Language of the app; null hides the choice (Android before 13 follows the phone). */
    val language: LanguageActions? = null,
    val mapData: MapDataActions? = null,
    /** Whether the phone has a working internet connection, updated as it changes (#99); null = unknown. */
    val online: kotlinx.coroutines.flow.Flow<Boolean>? = null,
    /** "Delete all data": what lives outside the profile file (map view, road data, shared files). */
    val wipeDevice: () -> Unit = {},
    /** The update card of Info & updates; null where the store handles updates (F-Droid). */
    val updates: UpdateActions? = null,
    /** Set on the F-Droid version instead of [updates]: only a button that opens the store app. */
    val storeUpdates: StoreUpdateActions? = null,
    /** Background update worker exists only in signed GitHub Android builds. */
    val backgroundUpdateChecksAvailable: Boolean = false,
    /** Country of the phone (ISO code, "US"), for the automatic units (#15); null = from the locale. */
    val region: String? = null,
    /** Public sharing on Nostr (#3, #11); null = not offered. */
    val nostr: io.github.nanunic9379.rideplan.social.NostrService? = null,
    /** Clipboard, share sheet and screenshot protection for the key backup (#96); null = no copy or share buttons. */
    val keyBackup: io.github.nanunic9379.rideplan.social.KeyBackupActions? = null,
    /** Android notification-listener access used only by the opt-in now-playing bubble. */
    val mediaAccess: MediaAccessActions? = null,
    /** The phone can recognize speech on the device for the voice commands (#227); never a cloud recognizer. */
    val voiceCommandsAvailable: Boolean = false,
    /** Offline speech models for the voice commands (#227), for phones without an on-device recognizer; null = not offered. */
    val offlineVoice: io.github.nanunic9379.rideplan.nav.OfflineVoiceActions? = null,
    /** Bundled, offline release highlights shown once for a version and available from Info. */
    val whatsNew: WhatsNewActions? = null,
    /** Reverse-geocodes the start and end of a map-planned ride into a default ride name. */
    val resolveRideName: (suspend (List<LatLon>) -> String?)? = null,
    /** Fuel prices and toll rates downloaded once a day (#436); null = only the built-in values. */
    val prices: io.github.nanunic9379.rideplan.route.PriceUpdates? = null,
    /** Newer bike models than the ones of the app (#1043); null = only the built-in ones. */
    val bikeModels: io.github.nanunic9379.rideplan.profile.BikeModelUpdates? = null,
    /** Opens the mail app with a prefilled problem report (#308); null = not offered. */
    val reportProblem: ((subject: String, body: String) -> Unit)? = null,
    /** Local crash report of the last crash (#388); null where the platform keeps none. */
    val crashReport: CrashReportActions? = null,
    /** Phone details for the problem report, e.g. "14 (API 34)" and "Google Pixel 8". */
    val deviceInfo: ProblemReport.Device? = null,
    /** Crash alert (#310): calls and messages from the phone; null where the phone cannot. */
    val emergency: EmergencyAccess? = null,
    /** The kept raw data of the last ride (#296 A6); null where the platform records nothing. */
    val rawRide: RawRideActions? = null,
    /** The PDF report of a ride (#344); null where the platform cannot make one. */
    val rideReport: RideReportActions? = null,
    /** The PDF of a bike's history; null where the platform cannot make one (the export button is then hidden). */
    val bikeHistoryPdf: BikeHistoryPdfActions? = null,
    /** Automatic ride detection started by the rider; null when unsupported on this platform. */
    val rideDetection: RideDetectionActions? = null,
    /** The phone can keep the navigation in a small floating window when the app is left (#439). */
    val pictureInPictureAvailable: Boolean = false,
    /**
     * Weather along the ride (#167): one plain GET of an Open-Meteo forecast URL built by
     * [io.github.nanunic9379.rideplan.ride.RideWeather.url], returning the body; throws when
     * offline or on an error. Null = not offered on this platform.
     */
    val fetchWeather: (suspend (String) -> String)? = null,
    /** Elevation gain and highest point from DEM tiles on the phone (#84); null = not offered on this platform. */
    val elevation: ElevationActions? = null,
    /**
     * Track mode (#476): one plain GET of an Overpass URL built by
     * [io.github.nanunic9379.rideplan.log.CircuitCheck.url], returning the body; throws when
     * offline or on an error. Null = circuits cannot be added on this platform.
     */
    val fetchCircuit: (suspend (String) -> String)? = null,
    /**
     * Details and photo of a tapped viewpoint (#589): plain GETs of the Overpass, Wikidata and
     * Wikimedia Commons URLs that [io.github.nanunic9379.rideplan.place.PlaceLookup] builds, only
     * when the rider opens the place sheet. Throw when offline or on an error. Null = not offered.
     */
    val placeFetch: io.github.nanunic9379.rideplan.place.PlaceFetch? = null,
    /**
     * Picks a photo with the system photo picker (no storage permission) and turns it into a
     * profile picture: centred square, [io.github.nanunic9379.rideplan.live.RiderPicture.SIZE_PX]
     * pixels, re-encoded so no EXIF or location is kept. Null when nothing was picked or the photo
     * could not be read. Null action = not offered on this platform (iOS for now).
     */
    val pickPicture: (suspend () -> io.github.nanunic9379.rideplan.live.RiderPicture?)? = null,
    /** "Add to home screen" for a saved ride (#170); null where the launcher cannot pin shortcuts. */
    val rideShortcut: RideShortcutActions? = null,
    /** Launcher shortcuts to saved places (#755); null where the launcher cannot hold them. */
    val placeShortcuts: PlaceShortcutActions? = null,
    /** Group positions between nearby bikes over Bluetooth (#201); null = not offered (iOS for now). */
    val nearby: io.github.nanunic9379.rideplan.live.NearbyBluetoothActions? = null,
    /** Sharing the position with a ride group outside navigation (#617); null = not offered (iOS for now). */
    val roomShare: io.github.nanunic9379.rideplan.live.RoomShareActions? = null,
    /** Pictures of photo places (#606): from the phone's gallery or from a link; null = not offered. */
    val photoSpotPhotos: PhotoSpotPhotos? = null,
    /** Launcher widgets (#643); null = not offered (iOS for now). */
    val homeWidgets: HomeWidgetActions? = null,
    /** Save and pick a road reports file (#739); null = only sharing is offered. */
    val roadReportFiles: RoadReportFileActions? = null,
) {
    /** Outcome of the last export, to show on the Data & privacy page. */
    var exportNotice by mutableStateOf<Boolean?>(null)
}

/** The phone has launcher widgets (#643): the widget settings are shown. */
data object HomeWidgetActions

/** Pins a launcher shortcut that opens one saved ride; Android asks the rider to confirm. */
class RideShortcutActions(val pin: (rideId: String, name: String) -> Unit)

/** Pins a launcher shortcut that starts a trip to one saved place (#755); Android asks the rider to confirm. */
class PlaceShortcutActions(val pin: (placeId: String, name: String) -> Unit)

/**
 * Controls and status of the always-on background detection (#391): the automatic ride recording
 * and the crash detection outside navigation, two settings that share one service. Each stays on,
 * also after a restart, until the rider turns it off.
 */
@Stable
class RideDetectionActions(
    active: Boolean,
    private val startAction: () -> Unit,
    private val stopAction: () -> Unit,
    private val shortcutAction: () -> Unit,
    private val navigationAction: (Boolean) -> Unit,
    crashActive: Boolean = false,
    /** Turns crash detection outside navigation on (after the permissions) or off. */
    private val crashAction: (Boolean) -> Unit = {},
    /** Opens what fixes a [DetectionNotice]: a permission request or the system settings. */
    private val fixAction: (DetectionNotice) -> Unit = {},
    /** The rider changed something the service depends on (the crash alert, its contacts). */
    private val settingsAction: () -> Unit = {},
    /** The odometer count of the default bike was switched (#610): on asks the permissions and records the consent. */
    private val odometerAction: (Boolean) -> Unit = {},
    /** The rider already agreed to the always-on background detection. */
    consented: Boolean = true,
) {
    var consented by mutableStateOf(consented)
        private set
    var active by mutableStateOf(active)
        private set
    var status by mutableStateOf(if (active) RideDetectionStatus.WAITING else RideDetectionStatus.OFF)
        private set
    /** Crash detection outside navigation is on. */
    var crashActive by mutableStateOf(crashActive)
        private set
    /** A permission that keeps the detection from working fully; null when nothing is missing. */
    var notice by mutableStateOf<DetectionNotice?>(null)
        private set

    fun start() {
        consented = true
        startAction()
    }

    /** "Delete all data": the detection switches and the consent are gone, the next start asks again. */
    fun forgetDetection() {
        consented = false
        active = false
        status = RideDetectionStatus.OFF
        crashActive = false
    }
    fun stop() = stopAction()
    fun addShortcut() = shortcutAction()
    fun navigationChanged(active: Boolean) = navigationAction(active)
    fun setCrashDetection(on: Boolean) = crashAction(on)
    fun fix(notice: DetectionNotice) = fixAction(notice)
    fun settingsChanged() = settingsAction()
    fun odometerChanged(on: Boolean) {
        if (on) consented = true
        odometerAction(on)
    }
    fun update(active: Boolean, status: RideDetectionStatus) {
        this.active = active
        this.status = status
    }
    /** The speed the background detection last measured, km/h; null when it is not running or has no reading (#641). */
    var speedKmh by mutableStateOf<Double?>(null)
        private set
    fun updateSpeed(kmh: Double?) { speedKmh = kmh }
    fun updateCrash(active: Boolean) { crashActive = active }
    fun updateNotice(notice: DetectionNotice?) { this.notice = notice }
}

enum class RideDetectionStatus { OFF, WAITING, RECORDING, NAVIGATION }

/**
 * State of the bundled What's New dialog. The platform persists the build it was dismissed on
 * ([markSeen]); [lastSeenVersionCode] is that build as read at startup, null when none was stored.
 */
@Stable
class WhatsNewActions(
    val versionCode: Int,
    val isDebugBuild: Boolean,
    showAtStartup: Boolean,
    private val markSeen: (Int) -> Unit,
    lastSeenVersionCode: Int? = null,
) {
    var isOpen by mutableStateOf(showAtStartup)
        private set

    /** What the open dialog lists, newest first. */
    var releases by mutableStateOf(WhatsNewCatalog.releasesSince(versionCode, isDebugBuild, lastSeenVersionCode))
        private set

    /** Opened again from Info and updates: the highlights of the newest release with some. */
    fun openLatest() {
        val latest = WhatsNewCatalog.latestFor(versionCode, isDebugBuild) ?: return
        releases = listOfNotNull(WhatsNewHighlights.release(latest))
        isOpen = true
    }

    fun dismiss() {
        isOpen = false
        markSeen(versionCode)
    }

    val canOpenLatest: Boolean get() = WhatsNewCatalog.latestFor(versionCode, isDebugBuild) != null
}

/**
 * Release codes are the official version codes (v0.M.<code>). Debug builds use the same code without +100.
 * What's New opens after an update only when it brings something riders should know about: at least
 * one release with highlights newer than the one last seen. An update of fixes alone records the new
 * version silently. Never on a fresh install (the guided tour is offered there). It lists the
 * highlights of every release since the one last seen, so riders who skip versions still see them.
 */
object WhatsNewCatalog {
    private val releasesWithHighlights get() = WhatsNewHighlights.codes

    fun officialCode(versionCode: Int, isDebugBuild: Boolean): Int =
        if (isDebugBuild) versionCode + 100 else versionCode

    fun hasHighlights(versionCode: Int, isDebugBuild: Boolean): Boolean =
        latestFor(versionCode, isDebugBuild) != null

    fun latestFor(versionCode: Int, isDebugBuild: Boolean): Int? {
        val installed = officialCode(versionCode, isDebugBuild)
        return releasesWithHighlights.filter { it <= installed }.maxOrNull()
    }

    /**
     * [freshInstall]: the app was installed with this very build. A new rider sees the welcome
     * screen and the tour offer, not a list of changes to an app they have never used.
     */
    fun shouldShow(versionCode: Int, isDebugBuild: Boolean, lastSeenVersionCode: Int?, freshInstall: Boolean = false): Boolean {
        if (lastSeenVersionCode == null && freshInstall) return false
        return releasesSince(versionCode, isDebugBuild, lastSeenVersionCode).isNotEmpty()
    }

    /**
     * The releases with highlights newer than [lastSeenVersionCode] and not newer than the installed
     * build, newest first. With nothing stored (an update from a version that kept no record) only
     * the newest release, rather than the whole history.
     */
    fun releasesSince(versionCode: Int, isDebugBuild: Boolean, lastSeenVersionCode: Int?): List<WhatsNewRelease> {
        val installed = officialCode(versionCode, isDebugBuild)
        if (lastSeenVersionCode == null) {
            return listOfNotNull(latestFor(versionCode, isDebugBuild)?.let(WhatsNewHighlights::release))
        }
        val seen = officialCode(lastSeenVersionCode, isDebugBuild)
        return WhatsNewHighlights.releases.filter { it.code in (seen + 1)..installed }.sortedByDescending { it.code }
    }
}

@Stable
/** Calling and texting the emergency contacts (#310). */
class EmergencyAccess(
    /** Asks for the call and SMS permissions; true when granted. */
    val request: suspend () -> Boolean,
    /** Opens the phone's contacts; null when nothing was chosen. */
    val pickContact: suspend () -> io.github.nanunic9379.rideplan.profile.EmergencyContact?,
)

class MediaAccessActions(val granted: State<Boolean>, val openSettings: () -> Unit)

class LanguageActions(
    /** BCP 47 tag of the chosen language, null = follow the phone. */
    val current: () -> String?,
    val set: (String?) -> Unit,
)

class MapDataActions(
    val list: suspend () -> List<MapDataItem>,
    val delete: (MapDataItem) -> Unit,
    val freeBytes: () -> Long,
    val mustAskForMobile: () -> Boolean = { false },
    /** [finished] gets null when the update went through, otherwise why it failed (#111: a full phone says so). */
    val update: (MapDataItem, mobileConfirmed: Boolean, finished: (io.github.nanunic9379.rideplan.route.RouteError?) -> Unit) -> Unit =
        { _, _, finished -> finished(io.github.nanunic9379.rideplan.route.RouteError.NETWORK) },
)

object Links {
    const val SOURCE = "https://github.com/NanuNic9379/RidePlan"
    /** Every release with its full list of changes, linked from What's New. */
    const val RELEASES = "https://github.com/NanuNic9379/RidePlan/releases"
    const val LICENCES = "https://github.com/NanuNic9379/RidePlan/blob/main/LICENSE"
    const val PRIVACY = "https://github.com/NanuNic9379/RidePlan/blob/main/docs/PRIVACY.md"
    const val FACEBOOK = "https://www.facebook.com/profile.php?id=61597039382819"
    const val INSTAGRAM = "https://www.instagram.com/rideplan.app/"
    const val COFFEE = "https://buymeacoffee.com/nanunic9379"
    const val SUPPORT_EMAIL = "rideplan.app.assistance@gmail.com"
}

/** Where the last update check got to (#30, #183). */
enum class UpdateCheck { IDLE, CHECKING, LATEST, AVAILABLE, FAILED, OFFLINE, WAITING_FOR_STABLE, NO_STABLE_YET, NO_APK }

/**
 * Updates on Info & updates: [check] asks GitHub and, if there is a new version, brings back the
 * banner (#30); the rider also picks the channel, Stable or Beta (#183).
 */
@Stable
class UpdateActions(
    val check: () -> Unit,
    /** The version code of this build, to tell whether a switch to Stable would have to wait. */
    val installedVersionCode: Int = 0,
    initialChannel: UpdateChannel = UpdateChannel.STABLE,
    private val onSetChannel: (UpdateChannel) -> Unit = {},
    /** Version code of the latest Stable version, once a check has seen it. */
    latestStableVersionCode: Int? = null,
) {
    var status by mutableStateOf(UpdateCheck.IDLE)
    /** The newer version found, when [status] is AVAILABLE. */
    var available by mutableStateOf<String?>(null)
    var channel by mutableStateOf(initialChannel)
        private set
    var latestStableVersionCode by mutableStateOf(latestStableVersionCode)
    /** When the last check succeeded (epoch millis), null before the first one. */
    var lastCheckedMs by mutableStateOf<Long?>(null)
    /** The error kind or message of the last failed check, for "Technical details". */
    var failureDetail by mutableStateOf<String?>(null)
    /** "1.0.0" when this build is the promoted Stable version, from the cached Stable manifest. */
    var installedStableName by mutableStateOf<String?>(null)

    /** Saves the channel; the next check uses it. Nothing is installed by the switch itself. */
    fun selectChannel(to: UpdateChannel) {
        if (to == channel) return
        channel = to
        status = UpdateCheck.IDLE
        available = null
        onSetChannel(to)
    }
}

/** RidePlan from an app store (F-Droid): the store updates it, the app checks nothing (#183). */
class StoreUpdateActions(val open: () -> Unit)

/**
 * The raw data of the last ride (#296 A6), kept only when the rider turned it on: one file in the
 * app's private storage, outside every backup, replaced by the next ride.
 */
class RawRideActions(
    /** Size in bytes of the kept file; null when there is none. */
    val size: () -> Long?,
    /** Hands the file to an app chosen by the rider (an email to the developer, a drive). */
    val share: () -> Unit,
    /** Deletes the kept file and any leftover recording. */
    val delete: () -> Unit,
)

/** What the platform does with the bike history PDF: it is made on the phone and leaves it only when the rider shares or saves it. */
class BikeHistoryPdfActions(
    /** Writes the PDF of [doc] to a private temporary file named [name]; null when it failed. */
    val create: suspend (doc: io.github.nanunic9379.rideplan.profile.BikeHistoryPdfDoc, name: String) -> ReportFile?,
    /** The system file picker: the rider chooses where to save it. */
    val save: (ReportFile) -> Unit,
    /** Android's share menu: the app the rider chooses can read only this file. */
    val share: (ReportFile) -> Unit,
)

/** A ride report made on the phone (#344): a private temporary file until the rider saves or shares it. */
data class ReportFile(val path: String, val name: String)

/** A report PDF kept by the app so an outing can compare every export made for its ride. */
@Serializable
data class SavedRideReport(
    val day: Long,
    val createdAt: Long,
    val createdLabel: String,
    val name: String,
    val distance: String,
    val average: String,
    val maximum: String,
    val curves: Int,
) {
    /** The small JSON file kept next to the archived PDF. */
    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** Null when [text] is not a readable record. */
        fun decode(text: String): SavedRideReport? = runCatching { json.decodeFromString(serializer(), text) }.getOrNull()

        /**
         * The archive record of [doc]. The metrics are found by their position in
         * [RideReportDoc.summary] (distance, moving, total, average, top, curves), see RideReport.build.
         */
        fun of(doc: RideReportDoc, name: String, day: Long, createdAt: Long, createdLabel: String) = SavedRideReport(
            day = day,
            createdAt = createdAt,
            createdLabel = createdLabel,
            name = name,
            distance = doc.summary.getOrNull(0)?.value.orEmpty(),
            average = doc.summary.getOrNull(3)?.value.orEmpty(),
            maximum = doc.summary.getOrNull(4)?.value.orEmpty(),
            curves = doc.curves.size,
        )
    }
}

/** What the folder picker came back with (#761). */
enum class FolderPick { CHOSEN, CANCELLED, REFUSED }

/**
 * The ride report PDF (#344). It is made on the phone and nothing leaves it unless the rider saves
 * or shares the file; the app also keeps a private copy for comparison on the outing page.
 */
class RideReportActions(
    /** Writes the PDF of [doc] to a temporary private file named [name]; null when it failed. */
    val create: suspend (doc: io.github.nanunic9379.rideplan.log.RideReportDoc, name: String, rideId: String, day: Long) -> ReportFile?,
    /** The system file picker: the rider chooses where to save it. */
    val save: (ReportFile) -> Unit,
    /** Android's share menu: the app the rider chooses can read only this file. */
    val share: (ReportFile) -> Unit,
    /** Name of the folder for "Always create the PDF", while the app may still write there; null otherwise. */
    val folder: () -> String?,
    /** Asks the rider for that folder (system picker); [done] says whether one was chosen, none, or Android refused it. */
    val pickFolder: (done: (FolderPick) -> Unit) -> Unit,
    /**
     * Saves the PDF and the [ReportExtras] into the folder and posts a notification to open or
     * share them; false when the folder cannot be used or a write failed (#761).
     */
    val saveToFolder: suspend (ReportFile, ReportExtras) -> Boolean,
    /** Forgets the folder and gives back the permission. */
    val forgetFolder: () -> Unit,
    /** Lists the locally archived report PDFs for a ride. */
    val reportsForRide: suspend (rideId: String) -> List<SavedRideReport>,
    /** Checks whether the configured folder already has a PDF with this exact name. */
    val existingInFolder: suspend (name: String) -> Boolean,
    /** Opens the matching PDF from the configured folder. */
    val openExisting: (name: String) -> Unit,
    /** Shares the matching PDF from the configured folder. */
    val shareExisting: (name: String) -> Unit,
)

/** A file the rider chose to import: its [name] and its [text] (read up to a safe size). */
class PickedFile(val name: String, val text: String)

/**
 * Files for the road report export and import (#739), both through the system document picker so
 * RidePlan needs no storage permission. [save]: the rider chooses where; [done] says whether it was
 * written. [pick]: [done] gets null when the rider cancelled.
 */
class RoadReportFileActions(
    val save: (name: String, text: String, done: (Boolean) -> Unit) -> Unit,
    val pick: (done: (PickedFile?) -> Unit) -> Unit,
)

/**
 * Elevation data (#84). [stats] reads only the tiles already on the phone and returns null unless
 * every point of the route is covered. [prefetch] starts the silent background download of the tiles a
 * route needs (only their names are requested), at most one run at a time; it never throws, shows
 * nothing and does nothing when the rider's switch is off or the network is not allowed.
 */
class ElevationActions(
    val stats: suspend (List<io.github.nanunic9379.rideplan.ride.LatLon>) -> io.github.nanunic9379.rideplan.ride.ElevationStats?,
    val prefetch: suspend (List<io.github.nanunic9379.rideplan.ride.LatLon>) -> Unit,
)
