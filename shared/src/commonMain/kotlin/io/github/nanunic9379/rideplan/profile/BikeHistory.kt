package io.github.nanunic9379.rideplan.profile

// Pure logic of the bike history page: the "Worth a look" facts and the labels of the timeline.
// Plain facts only, never a score or a verdict on the bike.

private const val DAY_MS = 86_400_000L
private const val DAYS_PER_MONTH = 30.4375

/** "No entry" for more than this many months... */
const val GAP_MONTHS = 6

/** ...and for more than this many km counts as a gap worth mentioning. */
const val GAP_KM = 2_000

/** An entry saved within this many days of its date reads "Saved the same day". */
const val SAVED_SAME_DAY_DAYS = 3

/** An official inspection and a logbook entry this close (days) are taken as the same date. */
const val SAME_DATE_DAYS = 7

/** The official inspection km and the logbook km differ by more than this (km) on the same date. */
const val KM_FAR = 500

/** One line of the timeline: a logbook entry or what the rider read on an official site. */
sealed interface HistoryEntry {
    /** The date it is placed at on the timeline. */
    val at: Long
    val km: Int?

    data class Service(val record: MaintenanceRecord) : HistoryEntry {
        override val at: Long get() = record.completedAt
        override val km: Int get() = record.odometerKm
    }

    data class Official(val check: OfficialCheck) : HistoryEntry {
        override val at: Long get() = check.resultDate ?: check.checkedAt
        override val km: Int? get() = check.km
    }
}

/** The logbook and the official checks of a bike in one list, newest first. */
val Bike.history: List<HistoryEntry>
    get() = (maintenanceLog.map { HistoryEntry.Service(it) } + officialChecks.map { HistoryEntry.Official(it) })
        .sortedByDescending { it.at }

/** What the row of a picked bike counts: its logbook jobs, or with none of them its official checks. */
enum class PickRecord { JOBS, CHECKS, NONE }

val Bike.pickRecord: PickRecord
    get() = when {
        maintenanceLog.isNotEmpty() -> PickRecord.JOBS
        officialChecks.isNotEmpty() -> PickRecord.CHECKS
        else -> PickRecord.NONE
    }

/** A plain fact shown under "Worth a look". */
sealed interface HistoryFact {
    /** [km] at [at] is lower than [earlierKm] written at [earlierAt]; [official] when [earlierKm] is an official reading. */
    data class OdometerLower(val at: Long, val km: Int, val earlierAt: Long, val earlierKm: Int, val earlierOfficial: Boolean) : HistoryFact

    /** No entry between [from] and [to]: [months] months, about [km] km. */
    data class Gap(val from: Long, val to: Long, val months: Int, val km: Int) : HistoryFact

    /** An official inspection read [officialKm] km on [at], the logbook has [logbookKm] km on about the same date. */
    data class InspectionKmFar(val at: Long, val officialKm: Int, val logbookKm: Int) : HistoryFact
}

/** The facts worth a look for [bike] on day [now], oldest first. Empty when there is nothing to say. */
fun bikeFacts(bike: Bike, now: Long): List<HistoryFact> =
    odometerFacts(bike) + gapFacts(bike, now) + inspectionFacts(bike)

internal fun odometerFacts(bike: Bike): List<HistoryFact.OdometerLower> {
    val points = bike.history.reversed().filter { it.km != null }
    val facts = mutableListOf<HistoryFact.OdometerLower>()
    var highest: HistoryEntry? = null
    for (p in points) {
        val top = highest
        if (top != null && p.km!! < top.km!! && p.at > top.at) {
            facts += HistoryFact.OdometerLower(p.at, p.km!!, top.at, top.km!!, top is HistoryEntry.Official)
        }
        if (top == null || p.km!! >= top.km!!) highest = p
    }
    return facts
}

internal fun gapFacts(bike: Bike, now: Long): List<HistoryFact.Gap> {
    val entries = bike.history.reversed()
    if (entries.isEmpty()) return emptyList()
    val facts = mutableListOf<HistoryFact.Gap>()
    for (i in entries.indices) {
        val from = entries[i]
        val to = entries.getOrNull(i + 1)
        val endAt = to?.at ?: now
        // The last km known up to the first entry, the first km known from the second on (the odometer for "now").
        val startKm = entries.subList(0, i + 1).lastOrNull { it.km != null }?.km
        val endKm = if (to != null) entries.subList(i + 1, entries.size).firstOrNull { it.km != null }?.km
        else bike.odometerKm.takeIf { it > 0 }
        val km = if (startKm != null && endKm != null) endKm - startKm else continue
        val months = ((endAt - from.at) / DAY_MS / DAYS_PER_MONTH).toInt()
        if ((endAt - from.at) / DAY_MS / DAYS_PER_MONTH > GAP_MONTHS && km > GAP_KM) {
            facts += HistoryFact.Gap(from.at, endAt, months, km)
        }
    }
    return facts
}

internal fun inspectionFacts(bike: Bike): List<HistoryFact.InspectionKmFar> =
    bike.officialChecks.filter { it.kind == OfficialCheckKind.INSPECTION && it.km != null }.mapNotNull { check ->
        val at = check.resultDate ?: return@mapNotNull null
        val near = bike.maintenanceLog.filter { kotlin.math.abs(it.completedAt - at) <= SAME_DATE_DAYS * DAY_MS }
            .minByOrNull { kotlin.math.abs(it.completedAt - at) } ?: return@mapNotNull null
        if (kotlin.math.abs(near.odometerKm - check.km!!) > KM_FAR) HistoryFact.InspectionKmFar(at, check.km!!, near.odometerKm) else null
    }.sortedBy { it.at }

/** When an entry was saved compared with its date; null for an entry made before the bike history. */
enum class SavedWhen { SAME_DAY, LATER }

fun MaintenanceRecord.savedWhen(): SavedWhen? {
    val saved = savedAt ?: return null
    return if (saved - completedAt <= SAVED_SAME_DAY_DAYS * DAY_MS) SavedWhen.SAME_DAY else SavedWhen.LATER
}
