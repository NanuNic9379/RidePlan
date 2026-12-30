package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.route.CountryRules
import io.github.nanunic9379.rideplan.route.MotorwayCountries
import io.github.nanunic9379.rideplan.route.RouteOptions
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** What kind of bike: it only describes it, the rules come from [Engine]. */
@Serializable
enum class BikeType { NAKED, TOURING, ADVENTURE, SPORT, CUSTOM, SCOOTER }

/** Engine size class: it decides which roads the bike may use. */
@Serializable
enum class Engine {
    /** Up to 150 cc: in Italy (and most of Europe for 50–125 cc) motorways are forbidden. */
    UP_TO_150,
    OVER_150,
    ELECTRIC,
}

/** How the cylinders sit; only meaningful with two or more of them. */
@Serializable
enum class EngineLayout { INLINE, V, BOXER, UNKNOWN }

/** Cylinder counts offered in the bike editor; null means "don't know". */
val CylinderChoices: List<Int?> = listOf(1, 2, 3, 4, 6, null)

/** Final drive, used to keep irrelevant service reminders out of a bike's maintenance list. */
@Serializable
enum class FinalDrive { CHAIN, SHAFT, BELT, ELECTRIC, UNKNOWN }

/** Cooling system; electric bikes have no engine coolant service. */
@Serializable
enum class Cooling { AIR, LIQUID, ELECTRIC, UNKNOWN }

@Serializable
enum class MaintenanceTask {
    CHAIN_LUBE, CHAIN_TENSION, SHAFT_OIL, BELT_CHECK, ENGINE_OIL, TIRES, BRAKE_PADS,
    BRAKE_FLUID, COOLANT, GENERAL_SERVICE,
    // Added with the maintenance list (#611): followed only when the rider adds them.
    SPARK_PLUGS, AIR_FILTER, VALVES, FORK_OIL, BATTERY, INSPECTION,
    // Date-only items (no km): followed only when the rider adds them.
    INSURANCE, ROAD_TAX
}

/** Items that only have a calendar interval: the editor has no km field for them. */
val MaintenanceTask.dateOnly: Boolean
    get() = this == MaintenanceTask.INSURANCE || this == MaintenanceTask.ROAD_TAX

@Serializable
data class MaintenanceRule(
    val task: MaintenanceTask,
    val everyKm: Int? = null,
    val everyMonths: Int? = null,
    val lastKm: Int? = null,
    val lastAt: Long? = null,
    /** Where the interval comes from, shown next to it (#611). */
    val source: IntervalSource = IntervalSource.GENERIC,
    /** Where the count began when the bike was added (#1043); null for a bike added before. */
    val start: RuleStart? = null,
)

/**
 * The first "last time" of a reminder, from the answers given when the bike was added. The logbook does not have it, so it
 * is kept apart: a logbook with no entry left goes back to it. [told]: the rider said it; otherwise it only stands for
 * "from the day it was added", and any real entry or backup is worth more.
 */
@Serializable
data class RuleStart(val km: Int? = null, val at: Long? = null, val told: Boolean = false)

/** The last time is still the one of the day the bike was added, and nobody said it: a guess. */
internal val MaintenanceRule.isGuess: Boolean
    get() = start != null && !start.told && lastKm == start.km && lastAt == start.at

/** Where a service interval comes from: a number is never presented as the manufacturer's unless the rider says so. */
@Serializable
enum class IntervalSource { GENERIC, MANUAL, WORKSHOP, OWN }

/**
 * One entry of the bike's logbook (see MaintenanceLogbook.kt). An old record marked one reminder
 * "Done" and has only [task]; it reads as an entry of one job (entryItems) and still loads, shows
 * and can be edited. A new entry has [items] and no [task].
 */
@Serializable
data class MaintenanceRecord(
    val id: String,
    val task: MaintenanceTask? = null,
    val odometerKm: Int,
    val completedAt: Long,
    val note: String = "",
    val items: List<MaintenanceItem> = emptyList(),
    val preset: MaintenancePreset? = null,
    val doneBy: DoneBy = DoneBy.SELF,
    val shopName: String = "",
    val cost: Double? = null,
    /**
     * When the entry was first saved in the app (set on create, kept on edit). Null for an entry made before
     * the bike history: it then shows neither "Saved the same day" nor "Added later".
     */
    val savedAt: Long? = null,
)

fun MaintenanceTask.appliesTo(drive: FinalDrive, cooling: Cooling): Boolean = when (this) {
    MaintenanceTask.CHAIN_LUBE, MaintenanceTask.CHAIN_TENSION -> drive == FinalDrive.CHAIN
    MaintenanceTask.SHAFT_OIL -> drive == FinalDrive.SHAFT
    MaintenanceTask.BELT_CHECK -> drive == FinalDrive.BELT
    MaintenanceTask.COOLANT -> cooling == Cooling.LIQUID
    MaintenanceTask.ENGINE_OIL, MaintenanceTask.SPARK_PLUGS, MaintenanceTask.AIR_FILTER,
    MaintenanceTask.VALVES -> cooling != Cooling.ELECTRIC && drive != FinalDrive.ELECTRIC
    MaintenanceTask.TIRES, MaintenanceTask.BRAKE_PADS, MaintenanceTask.BRAKE_FLUID,
    MaintenanceTask.GENERAL_SERVICE, MaintenanceTask.FORK_OIL, MaintenanceTask.BATTERY,
    MaintenanceTask.INSPECTION, MaintenanceTask.INSURANCE, MaintenanceTask.ROAD_TAX -> true
}

fun defaultMaintenanceRules(drive: FinalDrive, cooling: Cooling): List<MaintenanceRule> =
    MaintenanceTask.entries.filter { it.appliesTo(drive, cooling) }.map { task ->
        when (task) {
            MaintenanceTask.CHAIN_LUBE -> MaintenanceRule(task, everyKm = 800)
            MaintenanceTask.CHAIN_TENSION -> MaintenanceRule(task, everyKm = 5000)
            MaintenanceTask.SHAFT_OIL -> MaintenanceRule(task, everyKm = 20000)
            MaintenanceTask.BELT_CHECK -> MaintenanceRule(task, everyKm = 10000)
            MaintenanceTask.ENGINE_OIL -> MaintenanceRule(task, everyKm = 6000, everyMonths = 12)
            MaintenanceTask.TIRES -> MaintenanceRule(task, everyKm = 10000)
            MaintenanceTask.BRAKE_PADS -> MaintenanceRule(task, everyKm = 10000)
            MaintenanceTask.BRAKE_FLUID -> MaintenanceRule(task, everyMonths = 24)
            MaintenanceTask.COOLANT -> MaintenanceRule(task, everyMonths = 24)
            MaintenanceTask.GENERAL_SERVICE -> MaintenanceRule(task, everyKm = 10000, everyMonths = 12)
            // Not followed from the start: see [genericRule].
            else -> MaintenanceRule(task)
        }
    }.filter { it.task in DefaultFollowed }

/** The reminders every bike starts with; the others are added by the rider (#611). */
private val DefaultFollowed: Set<MaintenanceTask> = setOf(
    MaintenanceTask.CHAIN_LUBE, MaintenanceTask.CHAIN_TENSION, MaintenanceTask.SHAFT_OIL, MaintenanceTask.BELT_CHECK,
    MaintenanceTask.ENGINE_OIL, MaintenanceTask.TIRES, MaintenanceTask.BRAKE_PADS, MaintenanceTask.BRAKE_FLUID,
    MaintenanceTask.COOLANT, MaintenanceTask.GENERAL_SERVICE,
)

/**
 * A suggested starting value for a reminder the rider adds (#611). Valves, spark plugs and the
 * air filter vary a lot between bikes: they are only offered in "Add item", never followed by
 * default, and [needsManual] tells the rider to check the manual of the bike.
 */
fun genericRule(task: MaintenanceTask): MaintenanceRule? = when (task) {
    MaintenanceTask.FORK_OIL -> MaintenanceRule(task, everyMonths = 24)
    MaintenanceTask.BATTERY -> MaintenanceRule(task, everyMonths = 12)
    MaintenanceTask.INSPECTION -> MaintenanceRule(task, everyMonths = 24)
    MaintenanceTask.INSURANCE, MaintenanceTask.ROAD_TAX -> MaintenanceRule(task, everyMonths = 12)
    MaintenanceTask.VALVES -> MaintenanceRule(task, everyKm = 24000)
    MaintenanceTask.SPARK_PLUGS -> MaintenanceRule(task, everyKm = 12000)
    MaintenanceTask.AIR_FILTER -> MaintenanceRule(task, everyKm = 12000, everyMonths = 12)
    else -> defaultMaintenanceRules(FinalDrive.UNKNOWN, Cooling.UNKNOWN).firstOrNull { it.task == task }
}

/** Items whose interval changes a lot between bikes: the suggestion says "check the manual". */
val MaintenanceTask.needsManual: Boolean
    get() = this == MaintenanceTask.VALVES || this == MaintenanceTask.SPARK_PLUGS || this == MaintenanceTask.AIR_FILTER

/** A missing baseline is due immediately so the first service date can be recorded. */
fun MaintenanceRule.isDue(odometerKm: Int, now: Long): Boolean {
    if (everyKm == null && everyMonths == null) return false
    // Never recorded: counted from 0 km, so a new bike starts with nothing to do (#300); with no
    // record a calendar interval has no start, so only the km can make it due.
    val dueByKm = everyKm?.let { interval -> (lastKm?.toLong() ?: 0L) + interval <= odometerKm.toLong() } ?: false
    val dueByTime = everyMonths?.let { months ->
        val baseline = lastAt ?: return@let false
        (now - baseline) >= (months * 30.4375 * 86_400_000.0).toLong()
    } ?: false
    return dueByKm || dueByTime
}

/**
 * A service interval as shown in [units]: km as stored, miles rounded the way a manual would
 * write them (#300), so 6000 km reads 3700 mi rather than 3728.
 */
fun intervalShown(km: Int, units: Units): Int {
    val shown = units.of(km.toDouble())
    if (units != Units.MILES) return shown.roundToInt()
    val step = if (shown >= 1000) 100 else 50
    return maxOf(step, (shown / step).roundToInt() * step)
}

/**
 * A bike in the garage (#21).
 * [tankLitres] × [kmPerLitre] = range on a full tank; for an electric bike [electricRangeKm].
 */
@Serializable
data class Bike(
    val id: String,
    val name: String,
    val type: BikeType = BikeType.NAKED,
    val engine: Engine = Engine.OVER_150,
    val tankLitres: Double? = null,
    val kmPerLitre: Double? = null,
    val electricRangeKm: Double? = null,
    val finalDrive: FinalDrive = if (engine == Engine.ELECTRIC) FinalDrive.ELECTRIC else FinalDrive.UNKNOWN,
    val cooling: Cooling = if (engine == Engine.ELECTRIC) Cooling.ELECTRIC else Cooling.UNKNOWN,
    val odometerKm: Int = 0,
    val maintenance: List<MaintenanceRule> = emptyList(),
    /** Reminders of this bike on (#611): off keeps the list and its history but sends no notice and shows no badge. */
    val maintenanceReminders: Boolean = true,
    /** Reminders the rider stopped following (#611); their intervals are kept in case they come back. */
    val maintenanceStopped: List<MaintenanceTask> = emptyList(),
    /** Notices already sent, one per reminder, level and starting point (#611): a notice is never repeated. */
    val maintenanceNotified: List<String> = emptyList(),
    /** "Remind me after 500 km": a reminder stays quiet until the odometer reaches this km (#611). */
    val maintenanceSnoozedUntilKm: Map<String, Int> = emptyMap(),
    val maintenanceLog: List<MaintenanceRecord> = emptyList(),
    /**
     * The jobs of the service (#1043, see BikeService.kt). Null: the rider never chose them, and every reminder counts
     * by itself as before; nothing moves into the service on its own, as that would change when a job is due.
     */
    val serviceJobs: List<ServiceJob>? = null,
    /** Number of cylinders; null when not known (and always for an electric bike). */
    val cylinders: Int? = null,
    val layout: EngineLayout = EngineLayout.UNKNOWN,
    /**
     * The tyres fitted, as the rider writes them ("Michelin Road 6"): free text, only shown back
     * (#296). Kept in the profile and its backup, never in a shared ride.
     */
    val tyres: String = "",
    /** Add the km of the rides recorded for this bike to its odometer (#573), see [RideOdometer]. */
    val odometerFromRides: Boolean = false,
    /**
     * The last "Refuelled" tap while navigating (#695): the odometer at that moment (null when the
     * odometer was not set) and when. Phone and backup only, shown as "km since refuel" on the widget.
     */
    val lastRefuelKm: Int? = null,
    val lastRefuelAt: Long? = null,
    /**
     * Litres in the tank right after the last fill-up (#878): the tank for a full one, less for a partial one the rider
     * typed in the app. Null when it is not known, and the fuel estimate is then "–": it is never guessed.
     */
    val litresAfterRefuel: Double? = null,
    /** What the bike held before the last fill-up was saved, so a tap on the widget can be undone for a short while. */
    val previousRefuel: RefuelMark? = null,
    /** The estimated cost of the last fill-up (#933); null when none was estimated. Phone and backup only. */
    val lastFillUp: io.github.nanunic9379.rideplan.route.FillUpEstimate? = null,
    /** [lastFillUp] as it was before the last fill-up, restored by Undo. */
    val previousFillUp: io.github.nanunic9379.rideplan.route.FillUpEstimate? = null,
    /** The fuel left estimate (litres, km) of this bike is on. Off: the widget and the Ride Display count from a full tank as before. */
    val fuelEstimate: Boolean = true,
    /** The reserve level in litres; null = 15% of the tank ([Bike.reserveLevel]). */
    val reserveLitres: Double? = null,
    /** The widget shows "Reserve" and the station button when the estimate reaches the reserve level. */
    val reserveOnWidget: Boolean = true,
    /** One notice, with no figures, when the estimate reaches the reserve level. Off until the rider turns it on. */
    val reserveNotification: Boolean = false,
    /** The fill-up ([lastRefuelAt]) the reserve notice was already sent for: one notice per tank. */
    val reserveNotifiedFor: Long? = null,
    /**
     * A 50 cc moped (#287): ZTL rules for mopeds apply (the `moped` tag and the checked moped rule)
     * instead of the motorcycle ones. Only offered for a bike up to 150 cc.
     */
    val moped: Boolean = false,
    /** The model chosen from the catalogue (#1043): what the bike is called stays in [name]. Blank or null when it was added by hand. */
    val make: String = "",
    val model: String = "",
    val year: Int? = null,
    /** The plate, as the rider writes it. Phone and backup only: copied to the clipboard only when a check is tapped. */
    val plate: String = "",
    /** The frame number (VIN). Phone and backup only. */
    val vin: String = "",
    /** Country of registration (ISO 3166-1 alpha-2); null = the phone's country. Decides the official sites of the history page. */
    val registeredIn: String? = null,
    /** What the rider read on the official sites (bike history). Never sent anywhere. */
    val officialChecks: List<OfficialCheck> = emptyList(),
) {
    /** Kilometres on a full tank (or charge); null when it is not known. */
    val rangeKm: Int?
        get() = when (engine) {
            Engine.ELECTRIC -> electricRangeKm?.takeIf { it > 0 }?.roundToInt()
            else -> {
                val t = tankLitres
                val c = kmPerLitre
                if (t != null && c != null && t > 0 && c > 0) (t * c).roundToInt() else null
            }
        }

    /** Under 150 cc motorways are always avoided (#8), whatever the route preferences say. */
    val avoidsMotorways: Boolean get() = engine == Engine.UP_TO_150
}

/** Whose ZTL rules apply to this bike (#287): a 50 cc moped reads the moped tags and rule, everything else the motorcycle ones. */
val Bike?.ztlVehicle: io.github.nanunic9379.rideplan.route.ZtlVehicle
    get() = if (this != null && moped && engine == Engine.UP_TO_150) io.github.nanunic9379.rideplan.route.ZtlVehicle.MOPED
    else io.github.nanunic9379.rideplan.route.ZtlVehicle.MOTORCYCLE

/** Longest plate and frame number kept: a few characters more than any registration format. */
const val PLATE_MAX_LENGTH = 12
const val VIN_MAX_LENGTH = 17

/** What kind of official check the rider read. */
@Serializable
enum class OfficialCheckKind { INSPECTION, INSURANCE, STOLEN_LIST, ROAD_TAX }

/**
 * What the rider read on an official site and typed in (bike history). RidePlan never reads the page:
 * [checkedAt] is when the rider looked, [resultDate] the date the site showed (the inspection day), [result]
 * the words of the site, [km] the odometer it showed, [source] the id of the site (see OfficialSources).
 */
@Serializable
data class OfficialCheck(
    val id: String,
    val kind: OfficialCheckKind,
    val checkedAt: Long,
    val resultDate: Long? = null,
    val result: String = "",
    val km: Int? = null,
    val source: String = "",
    val note: String = "",
)

/** Longest tyre description kept: a brand and a model, not a note. */
const val TYRES_MAX_LENGTH = 60

/** When the current tyres went on (#296): the last tyre change in the maintenance log. */
data class TyreFitting(val at: Long, val odometerKm: Int, val kmSince: Int?)

/**
 * The tyres of the bike on a day: the last [MaintenanceTask.TIRES] record at or before [at]
 * (now by default), with the km ridden since when the odometer allows it. Null with no record.
 */
fun Bike.tyreFitting(at: Long = Long.MAX_VALUE): TyreFitting? {
    val record = maintenanceLog.filter { it.covers(MaintenanceTask.TIRES) && it.completedAt <= at }
        .maxWithOrNull(compareBy<MaintenanceRecord>({ localDay(it.completedAt) }, { it.odometerKm })) ?: return null
    val since = (odometerKm - record.odometerKm).takeIf { record.odometerKm > 0 && it >= 0 }
    return TyreFitting(record.completedAt, record.odometerKm, since)
}

/**
 * Whether [Bike.tyres] describes the tyres used on [day]: true unless the tyres were changed
 * after that day, when the text may name the new ones.
 */
fun Bike.tyresValidOn(day: Long): Boolean =
    tyres.isNotBlank() && maintenanceLog.none { it.covers(MaintenanceTask.TIRES) && it.completedAt > day }

/**
 * The route options a ride really uses with [bike]: the bike's rules win over preferences.
 * Under 150 cc motorways are switched off and also banned outright in the engine (#8).
 *
 * [countries] are the countries the ride crosses (#148, see [MotorwayCountries]): with
 * [RouteOptions.motorwaysByCountry] on, the ban applies only when one of them forbids the bike
 * ([CountryRules.forbidsSmallBike]). Null or empty (not known) keeps the ban, the safe side.
 */
fun RouteOptions.forBike(bike: Bike?, countries: List<String>? = null): RouteOptions {
    if (bike?.avoidsMotorways != true) return this
    if (motorwaysByCountry && !countries.isNullOrEmpty() && !CountryRules.anyForbidsSmallBike(countries)) return this
    return copy(avoidHighways = true, noMotorways = true)
}

/**
 * Reads a decimal number typed by hand: comma or point, spaces ignored. Null when it is not a
 * positive number.
 */
fun parseDecimal(text: String): Double? =
    text.trim().replace(" ", "").replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }

/** The settings of the app (#21). They are part of the backup. */
@Serializable
data class AppSettings(
    /** Km or miles; null = "Automatic", from the country of the phone (#15), see [unitsFor]. */
    val units: Units? = null,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** Reduce motion (#463): screens, panels and figures change at once, without animation. */
    val reduceMotion: Boolean = false,
    /**
     * The opening animation on a cold start from the launcher icon: on unless the rider turns it
     * off; reduced motion, Battery Saver and a screen reader skip it anyway.
     */
    val openingAnimation: Boolean = true,
    /**
     * Save a small summary (km totals, last ride, next planned ride, bike estimate) for the launcher
     * widgets (#643). Off until the rider turns it on, with their first widget or here: numbers and
     * dates only, never a place.
     */
    val widgetSummary: Boolean = false,
    /** Blank the values of every launcher widget (#643): the widget shows "••" instead. */
    val widgetHideSensitive: Boolean = false,
    /** The fuel widget says why the fuel left is unknown and offers the fix (#920). On by default. */
    val widgetFuelHints: Boolean = true,
    /** Map colours: by default they follow daylight where you are, not the app theme. */
    val mapColors: MapColors = MapColors.DAYLIGHT,
    /** Road data only on Wi-Fi: it can weigh tens of MB. */
    val wifiOnly: Boolean = true,
    /**
     * Road data packs are fetched up to four at a time (#898); off = one at a time, as before.
     * No settings row yet: it waits for the approved canvas.
     */
    val parallelDownloads: Boolean = true,
    /**
     * Route first (#898): the road data needed to compute the route comes first (main roads, local
     * roads only around the stops); the local roads along the route follow in the background.
     * Off: everything before the route, as before. The local roads come while navigating, through
     * the automatic road data: see [routeFirst].
     */
    val deferNavigationDetails: Boolean = true,
    /**
     * The background download of the navigation details (#898) waits for a network that is not
     * metered. Only matters while [deferNavigationDetails] is on.
     */
    val deferDetailsWifiOnly: Boolean = true,
    /**
     * Navigation details one ride piece at a time (#955): before leaving only the first piece (and the
     * second when the first is short), then at least [io.github.nanunic9379.rideplan.route.LazyPieces.LOOKAHEAD_KM]
     * ahead of the rider. Off: all of it before departure, as in #898.
     */
    val lazyPieces: Boolean = true,
    /** The navigation details of pieces already ridden are deleted (#955), unless something else needs them. */
    val freeRiddenPieces: Boolean = true,
    /** Ask GitHub for a new version at start (GitHub build only). */
    val checkUpdates: Boolean = true,
    /** The guided tour (#295) is offered once, after the welcome; cleared when the rider answers. */
    val tourPending: Boolean = false,
    /** When the last backup was saved, to show it. */
    val lastBackupAt: Long? = null,
    /** Fixed speed cameras on the ride map and in navigation (#13), only where allowed (Italy). */
    val speedCameras: Boolean = true,
    /**
     * Show fuel station and charger pins on the map. Adding a station to a ride stays a separate
     * action. Off until the rider turns it on in the map layers (#589).
     */
    val fuelStationsOnMap: Boolean = false,
    /** Show viewpoint pins on the map; off until the rider turns it on in the map layers (#589). */
    val viewpointsOnMap: Boolean = false,
    /** Draw the possible restricted zones (ZTL) on the Explore map; one switch of the map layers (#500). */
    val ztlOnMap: Boolean = true,
    /** Draw the low-emission zones (ZBE) on the map, information only (#287); a switch of the map layers. */
    val lezOnMap: Boolean = true,
    /** The ZTL line in "Things to know" of the ride sheet (#287). */
    val ztlPlanning: Boolean = true,
    /** The "How much can you trust this?" sheet was shown once, at the first ZTL warning (#287). */
    val ztlTrustSeen: Boolean = false,
    /** "Always avoid zones in new routes" was offered once, at the first ZTL warning (#287). */
    val ztlAvoidOffered: Boolean = false,
    /** Say so over the Explore and planning map when the phone has no signal (#99); one switch of the map layers. */
    val offlineMapNotice: Boolean = true,
    /** The location button explains and opens the phone's location settings when location is off (#846); one switch of the map layers. */
    val askToTurnOnLocation: Boolean = true,
    /** Say so, once, when a photo layer is switched on with nothing to show (#844); one switch of the map layers. */
    val photoLayerHint: Boolean = true,
    /** Draw the unpaved and closed roads over the Explore map (#9); one switch of the map layers (#143). Off by default. */
    val offroadOnMap: Boolean = false,
    /**
     * Legacy (#611): the old "Ask for the service details" switch, no longer used since marking an
     * item done always goes through the logbook. Kept so old profiles and backups still load.
     */
    val maintenanceDetails: Boolean = true,
    /**
     * Notices when a maintenance item is coming up or overdue (#611), after a ride and when the app
     * opens, never while riding. Off until the rider turns it on: the permission is asked then.
     */
    val maintenanceNotifications: Boolean = false,
    /** The bike history page in the Garage (what the logbook and the official sites say, in one timeline). On by default. */
    val bikeHistory: Boolean = true,
    /** Show the estimated fuel and cost in the ride sheet (#405). */
    val fuelEstimate: Boolean = true,
    /** Estimate the cost of each fill-up from the nearest station's price (#933). No settings row yet: it waits for the canvas. */
    val estimateFillUpCost: Boolean = true,
    /** Fuel price per litre typed by the rider (#405); null = no cost shown, only the litres. */
    val fuelPricePerLitre: Double? = null,
    /** Show the estimated motorway toll cost on the ride sheet (#404). */
    val tollEstimate: Boolean = true,
    /**
     * Send the profile nickname as "Created by" and "Received from" with the rides this rider creates
     * or sends (#847). Off: they go out as unknown. The nickname is the profile's, see [Profile.name].
     */
    val shareNickname: Boolean = true,
    /** Warn on the ride sheet when a ride received by link computes differently from the sender's (#105). */
    val routeDiffWarning: Boolean = true,
    /** After a route update the map shows the old road in grey under the new one (#159). */
    val showOldRoute: Boolean = true,
    /** Saved places (home, work) on the Explore map (#170): the "Go to" pills and, since #501, their pins. Off hides both. */
    val quickPlaces: Boolean = true,
    /**
     * Launcher shortcuts to the first saved places (#755): long-press the app icon, or pin one. Off by
     * default: some launchers index shortcut names in their search. Only the place id is in the intent.
     */
    val launcherShortcuts: Boolean = false,
    /**
     * The phone's online place search (#90): while planning, for a text not found on the phone, an
     * address or a tap on search; also saved places, private zones and addresses opened from
     * another app. Off: nothing is sent.
     */
    val onlinePlaceSearch: Boolean = true,
    /**
     * Places and directions other apps pass to RidePlan (#699): a `geo:` link from Contacts or
     * WhatsApp, a navigation link, a shared map link. Off: a short message and nothing opens.
     */
    val openExternalLinks: Boolean = true,
    /** Share several rides at once from the Rides list (#850): off hides the Share button of the selection. Receiving always works. */
    val shareMany: Boolean = true,
    /**
     * Details and a photo for a tapped viewpoint (#589): when its sheet opens, the pin's rounded
     * position goes to OpenStreetMap (Overpass) and, for a photo, Wikimedia. Off: the sheet shows
     * only what the map holds. The switch is in Settings, under Planning.
     */
    val placeDetailsOnline: Boolean = true,
    /** "Loop from here" while planning a ride (#168): loops of about the length or time asked. */
    val loopRides: Boolean = true,
    /**
     * Download average fuel prices and toll rates once a day (#436), a plain GET of a public file.
     * Off: the values built into the app. A price typed by the rider always wins.
     */
    val autoPrices: Boolean = true,
    /** Download newer bike models (#1043) when a bike is added, a plain GET of a public file. Off: the ones in the app. */
    val autoBikeModels: Boolean = true,
    /**
     * The cheapest fuel stops along a ride (#743): prices of the stations on the route, a stop
     * suggested only when it saves at least 1 EUR with a detour of 3 km or less, and chips on the
     * map. Needs [autoPrices] for the download. Off: nothing changes.
     */
    val cheapFuel: Boolean = true,
    /**
     * The Ride plan card (fuel part): when a ride is longer than the range of the bike it suggests the stops, explains
     * each one and shows them on the map, and navigation prefers them. Off: no card, no stops, nothing changes. Works
     * with the prices of [cheapFuel] (the stations the stops are chosen from).
     */
    val suggestFuelStops: Boolean = true,
    /** The price chips of every station in the reserve windows of the route preview (the old map): off by default. */
    val showAllStations: Boolean = false,
    /** Show toll and unpaved km of the computed route on the ride sheet and in its shared text (#85). */
    val roadMixOnSheet: Boolean = true,
    /**
     * Elevation data (#84): during navigation, in the background, the app downloads the 1 degree DEM
     * tiles along the ride (only the tile names are requested, never the route). Off: nothing is
     * downloaded and the elevation numbers appear only for areas already on the phone.
     */
    val elevationDownload: Boolean = true,
    /** Elevation gain and highest point on the ride sheet (#84), only where the DEM tiles of the whole route are on the phone. */
    val elevationOnSheet: Boolean = true,
    /** The same line in the shared ride text (#84); needs [elevationOnSheet]. */
    val elevationInText: Boolean = true,
    /**
     * "You arrive after sunset" on the ride sheet and one voice and banner warning in navigation
     * when the arrival moves past sunset (#231). The sun is computed on the phone.
     */
    val sunsetWarnings: Boolean = true,
    /**
     * Weather along the ride on the ride sheet (#167) and the cold warning it gives (#231). Even
     * when on, nothing is fetched until the rider taps "Get forecast".
     */
    val weatherForecast: Boolean = true,
    /**
     * "Ice risk", "cold" and their hint in navigation (#231), from the forecast. Needs
     * [weatherForecast]: without a forecast nothing can be said about the cold.
     */
    val coldWarnings: Boolean = true,
    /**
     * "Take the shorter variant" in Fix it (#768) when a variant of the ride ends in the light.
     * Needs [sunsetWarnings]. Off: Fix it never offers it.
     */
    val shorterVariant: Boolean = true,
    /** Cold at or below this many degrees Celsius: 3, 5 or 8 (#231). */
    val coldThresholdC: Int = 5,
    /** The ride counts as dark this many minutes before sunset: 0, 15 or 30 (#231). */
    val darkLeadMinutes: Int = 0,
    /**
     * "Long for one day: split it into days?" on the route preview (#885), when the riding time is
     * above [suggestSplitHours] or the day would end after sunset. Off: the card never appears and
     * the Days switch works as before.
     */
    val suggestSplit: Boolean = true,
    /** Hours of riding a day above which a ride counts as long: 4 to 10, in half hours (#885). */
    val suggestSplitHours: Double = 7.0,
    /** Routes where the rider chose "Keep one day" (#885), by their route key, newest last. */
    val splitKeptRoutes: List<String> = emptyList(),
    /**
     * Use the rider's own pace (#819): the time model, the ride sheet times and the split suggestion
     * scale the map's riding time by how the rider's recorded outings compare with it. Computed on
     * the phone, never sent anywhere. Off: the map's time everywhere.
     */
    val riderPace: Boolean = true,
    /**
     * Day by day navigation (#821): a multi-day ride is ridden one day at a time, the Ride Display says "Day N of M
     * done" at a day's end and only the next day of the Ride plan has "Go day N". Off: every day has its button and
     * the end of a day asks what to do next.
     */
    val dayByDay: Boolean = true,
    /** The sunset and cold hints as a banner under the turn arrow in navigation (#231). */
    val rideHints: Boolean = true,
    /** Each hint is also said once per ride, unless the voice is muted (#231). */
    val rideHintsVoice: Boolean = true,
    /** Riding time before a break reminder, in minutes; zero turns it off. */
    val breakReminderMinutes: Int = 120,
    /** Riders' current and cruising speed in the group menu during navigation (#433). */
    val riderSpeeds: Boolean = true,
    /** "Go to this rider" and "Take the fastest way" in the group menu during navigation (#407). */
    val groupDetours: Boolean = true,
    /** "X stopped" and "fell behind" banners during a group ride (#200), switch in the group menu. */
    val groupWarnings: Boolean = true,
    /** The group warnings are also said aloud, unless the voice is muted (#200). */
    val groupWarningsVoice: Boolean = true,
    /** "X is moving again" among the group warnings (#621). */
    val groupWarningsMoving: Boolean = true,
    /** Riders of the ride group on the ride map, with last update and distance (#200). */
    val friendsOnRideMap: Boolean = true,
    /**
     * "Share a follow link for people at home" in the group menu (#453). Off by default like
     * position sharing itself: a follow link shows the whole group's positions outside the group.
     */
    val followLinks: Boolean = false,
    /**
     * Group positions between nearby bikes over Bluetooth (#201), in the group menu. Off by
     * default: it asks for the nearby-devices permission and costs some battery.
     */
    val nearbyBluetooth: Boolean = false,
    /**
     * "Share my position" in a room (a ride group) outside a ride (#617). Off by default: sharing
     * is always the rider's choice, for a time they pick; turning this off stops any sharing.
     */
    val roomShare: Boolean = false,
    /**
     * Groups on their own, outside any ride (#835): the Groups row in People and the button on the
     * map. Off by default on a new install; turned on once for a rider who already had ride groups.
     * Off hides them and stops any sharing; the groups stay saved on this phone.
     */
    val groupsOn: Boolean = false,
    /** A tap on a group member's or ride friend's marker opens their card with "Go there" (#863). On by default; off leaves the markers without taps. */
    val memberDetails: Boolean = true,
    /** Tell me when a group member rides to me: a notification and a chip on the map (#967). */
    val rideToYouNotify: Boolean = true,
    /** "Go there" on a member's card on the map starts navigation that shares with the member's group and follows them (#974). Off: a plain route to the fixed position. */
    val goThereSharesWithGroup: Boolean = true,
    /** Let the rider know I am coming when I navigate to a group member (#967). */
    val rideToYouTell: Boolean = true,
    /** When navigation ends, sharing with the group goes on as a timed room sharing instead of stopping (#972). */
    val keepSharingAfterNavigation: Boolean = true,
    /** How long a new sharing in a room lasts unless the rider picks another (#617). */
    val roomShareDuration: io.github.nanunic9379.rideplan.live.RoomShareDuration = io.github.nanunic9379.rideplan.live.RoomShareDuration.ONE_HOUR,
    /** How exactly a new sharing in a room is sent unless the rider picks another (#617). */
    val roomSharePrecision: io.github.nanunic9379.rideplan.live.SharePrecision = io.github.nanunic9379.rideplan.live.SharePrecision.EXACT,
    /**
     * "Make new link" on the page of a ride whose group the rider organises: the old link, its QR and
     * the follow links stop working. Off by default; off hides the button.
     */
    val groupLinkRenewal: Boolean = false,
    /** With [groupLinkRenewal]: after a group ride the rider organised, ask whether to make a new link. Off by default. */
    val groupLinkAskAfterRide: Boolean = false,
    /** "Ride together" lists the groups the rider already has next to "New group", and a ride's group can be changed (#973). Off = only a new group. */
    val offerExistingGroups: Boolean = true,
    /** The group a ride was last shared with (#973): where the list in "Ride together" starts. */
    val lastShareGroupId: String = "",
    /** The rider read the explanation shown before the first sharing in a room (#617). */
    val roomShareExplained: Boolean = false,
    /** Recenter the navigation map on the rider 8 seconds after the last gesture (#423). */
    val autoRecenter: Boolean = true,
    /** By a stop but not on its point, go on to the next one after a countdown (#1001). */
    val autoNextStop: Boolean = true,
    /** Seconds of that countdown: one of [NEXT_STOP_WAITS]. */
    val nextStopWaitS: Int = 60,
    /** Keep a small floating window with the next turn when the rider leaves the app while navigating (#439). */
    val pictureInPicture: Boolean = true,
    /** Warnings before tight hairpins during navigation. */
    val hairpinWarnings: HairpinWarningMode = HairpinWarningMode.SOUND,
    /** How far before a possible ZTL (#287) the navigation warns, in metres; zero turns it off. */
    val ztlWarningM: Int = 500,
    /** Warn at the start and end of an average-speed (Tutor) section in Italy (#155). */
    val averageSpeedWarnings: Boolean = true,
    /** The Report button on the Ride Display and the road-condition warnings ahead (#732, #735, epic #623). */
    val roadConditionReports: Boolean = true,
    /** One line about an overdue or coming-up maintenance item before and after a ride on the Ride Display (never while riding, never spoken). */
    val maintenanceOnRideDisplay: Boolean = true,
    /** Say the warning about a reported road condition ahead aloud (#735); off: it is only shown. */
    val roadConditionVoice: Boolean = false,
    /** Periodic GitHub update notifications; requires explicit opt-in and Android notification permission. */
    val backgroundUpdateChecks: Boolean = false,
    /** "Updated" badge on the rides of the list that got a newer version, until "Got it" (#87). */
    val updatedBadge: Boolean = true,
    /** The Duplicate button in the selection bar of the Rides list (#849). */
    val duplicateInSelection: Boolean = true,
    /** The search and the filters of the Rides list (#845); off = a plain list. */
    val ridesFilters: Boolean = true,
    /** Show saved places with a photo on the map (#254, #607). Saving the first one turns it on. */
    val photoSpots: Boolean = true,
    /** Show where photographers say they are on the map (#607). Saving the first one turns it on. */
    val photographerSpots: Boolean = true,
    /** Download the pictures that photo places link to; off = a placeholder and the link only (#606). */
    val photoSpotLinkedImages: Boolean = true,
    /** Show the current Android media session while navigating. Media text is never saved. */
    val nowPlayingBubble: Boolean = false,
    /** Where the music bubble rests on the Ride Display (#836): the dock centre as "x:y" screen fractions, one per orientation; empty = the default spot. */
    val nowPlayingDockPortrait: String = "",
    val nowPlayingDockLandscape: String = "",
    /** Voice commands during navigation (#227): off until the rider turns them on. */
    val voiceCommands: Boolean = false,
    /** The headset or intercom media button opens the microphone during navigation (#227). */
    val voiceButton: VoiceButton = VoiceButton.DOUBLE,
    /** Voice commands use the downloaded offline model even when the phone has its own recognizer (#227). */
    val voiceOfflineModel: Boolean = false,
    /** Record gyroscope and accelerometer while navigating, for curves and lean after the ride (#296). */
    val leanStats: Boolean = false,
    /**
     * Riding trends over weeks and months (#296), from the lean summaries kept on the phone.
     * Null = as the rider chose for curves and lean ([leanStats]); see [showRidingTrends].
     */
    val ridingTrends: Boolean? = null,
    /**
     * Keep the raw sensor and GPS data of the last ride marked as done (#296 A6), for checking the
     * lean estimate or a bug report: one file, replaced every ride, outside the profile and every backup.
     */
    val keepRawRide: Boolean = false,
    /** Count the corners ridden in town (limit 50 km/h or less) in the curve counts and the most leaned list (#508). */
    val countTownCorners: Boolean = true,
    /**
     * Keep the road of the rides the background detection records (#505). Off: only the figures
     * (distance, time, speed, lean bands) are saved, not where the rider went between planned rides.
     */
    val keepBackgroundRoute: Boolean = false,
    /**
     * Legacy "odometer only" setting (#573), removed in #610: the odometer of the default bike now
     * counts on its own switch, whether or not rides are saved. Kept so old profiles and backups
     * still load; [migrateOdometerOnly] clears it.
     */
    val detectionOdometerOnly: Boolean = false,
    /**
     * A ride recorded in the background that follows the road of a saved ride becomes another
     * time done of it instead of a new ride (#577).
     */
    val recogniseRides: Boolean = true,
    /** The pass over the rides recorded before [recogniseRides] existed has been made (#577). */
    val outingsRecognised: Boolean = false,
    /** The PDF report at the end of a ride with the lean statistics on (#344): ask, always or never. */
    val rideReport: RideReportMode = RideReportMode.ASK,
    /**
     * Keep the curve summary of a ride in the app, to compare rides (#344): the default of the
     * checkbox in the end-of-ride question. Off: curves and lean are not saved in the profile.
     */
    val keepRideSummary: Boolean = false,
    /**
     * "Always" also saves the ride's GPX next to the PDF (#761), with the private zones cut out. Off
     * for profiles that existed before; choosing "Always" in the settings turns it on.
     */
    val reportGpx: Boolean = false,
    /** "Always" also saves a ZIP with the PDF and the GPX (#761). */
    val reportZip: Boolean = false,
    /**
     * Track mode (#476): track sessions on a circuit with laps split at the start/finish line.
     * Off until the rider turns it on, in the You tab where the sessions start.
     */
    val trackMode: Boolean = false,
    /**
     * What a shared GPX file carries (#93): satnav route, track or both. Both by default, as
     * before; the route now has shaping points so a Zūmo or TomTom follows the same roads.
     */
    val gpxMode: io.github.nanunic9379.rideplan.ride.GpxMode = io.github.nanunic9379.rideplan.ride.GpxMode.BOTH,
    /** Days after which unused downloaded map and road data are removed; 0 = never (#266). */
    val mapCleanupDays: Int = 0,
    /**
     * Road data a ride needs is fetched by itself while the route is computed (#418), and removed
     * when the ride is closed unless another ride still needs it. Off: the app asks, as before.
     */
    val autoRoadData: Boolean = true,
    /** Automatic road data on mobile data (#418): never, small downloads only, or always. */
    val autoOnMobile: MobileDownloads = MobileDownloads.SMALL,
    /**
     * Road data and map for the stretches ahead are fetched in the background while navigating
     * (#521); on mobile data only when this is on, and then only a few stretches ahead.
     */
    val backgroundOnMobile: Boolean = true,
    /** Crash detection and emergency contacts (#229, #310): off until the rider sets it up. */
    val emergency: EmergencySettings = EmergencySettings(),
    /** Battery saver during navigation (#172): by default on by itself when the battery is low. */
    val batterySaver: BatterySaverMode = BatterySaverMode.AUTO,
    /** Live sharing inside a private zone (#866): the approximate area by default, or nothing. */
    val inPrivateZone: io.github.nanunic9379.rideplan.live.PrivateZoneShare = io.github.nanunic9379.rideplan.live.PrivateZoneShare.AREA,
    /**
     * The Ride Display profile (#638), the one navigation screen. The old "rideDisplayEnabled" key of
     * earlier versions is ignored when reading; the profile is kept. Read as
     * [io.github.nanunic9379.rideplan.cockpit.RideDisplayProfile.id]; unknown reads as Essential.
     */
    val rideDisplayProfile: String = "essential",
    /**
     * The rider's own copies of the Ride Display screens (#641), versioned text read by
     * [io.github.nanunic9379.rideplan.cockpit.RideLayoutBook.decode]. Blank = nothing changed.
     * The factory layouts are code and never stored here.
     */
    val rideDisplayLayouts: String = "",
)

/**
 * Route first (#898): the first download holds only what the route needs. Only with the automatic
 * road data on, which brings the local roads along the route while navigating; otherwise nothing
 * would ever fetch them and the first download stays complete.
 */
val AppSettings.routeFirst: Boolean get() = deferNavigationDetails && autoRoadData

/** Whether the riding trends (#296) are shown: as set, otherwise on with curves and lean. */
val AppSettings.showRidingTrends: Boolean get() = ridingTrends ?: leanStats

@Serializable
enum class Units { KM, MILES }

@Serializable
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Map style: light by day and dark from civil dusk to dawn, or always one of the two. */
@Serializable
enum class MapColors { DAYLIGHT, LIGHT, DARK }

/** What happens at the end of a ride with the lean statistics on (#344). */
@Serializable
enum class RideReportMode { ASK, ALWAYS, NEVER }

@Serializable
enum class HairpinWarningMode { OFF, SOUND, VOICE }

/** Automatic road data on mobile data (#418). SMALL: up to [io.github.nanunic9379.rideplan.route.AutoData.SMALL_BYTES]. */
@Serializable
enum class MobileDownloads { NEVER, SMALL, ALWAYS }

/** Battery saver during navigation (#172): never, by itself at 20% and not charging, or always. */
@Serializable
enum class BatterySaverMode { OFF, AUTO, ON }

/** Which press of the headset media button starts listening (#227). A single press takes the button away from the music. */
@Serializable
enum class VoiceButton { OFF, DOUBLE, SINGLE }

/** Distance in the chosen unit. */
fun Units.of(km: Double): Double = if (this == Units.MILES) km * KM_TO_MILES else km

private const val KM_TO_MILES = 1 / MILE_KM

/** The waits by a stop a rider can choose, in seconds (#1001). */
val NEXT_STOP_WAITS = listOf(30, 60, 90, 120)

/** The chosen wait; a value from elsewhere counts as the usual minute. */
val AppSettings.nextStopWait: Int get() = nextStopWaitS.takeIf { it in NEXT_STOP_WAITS } ?: 60
