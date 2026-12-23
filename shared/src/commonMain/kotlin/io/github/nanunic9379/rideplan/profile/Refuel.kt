package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.route.FuelRange
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** What the bike held at a fill-up: the odometer, the time and the litres after it. Any part can be unknown. */
@Serializable
data class RefuelMark(val km: Int? = null, val at: Long? = null, val litres: Double? = null)

/** How long a fill-up saved from the widget can be undone, in milliseconds. */
const val REFUEL_UNDO_MS = 2 * 60_000L

/** Share of the tank kept as reserve when the rider set no level. */
const val RESERVE_SHARE = 0.15

/**
 * The rider filled the tank (#695): the odometer, the time and the litres after it are saved on the bike, so
 * "km since refuel" and the fuel left survive outside navigation. [bikeId] null or unknown = the default bike.
 * [addedLitres] null = a full tank; a number is a partial fill, added to the estimate (so it needs one: with no
 * estimate the litres stay unknown, never guessed). The odometer is only kept when it was set: a 0 would turn the
 * next km count into the whole odometer; the time and the litres are saved anyway and the estimate says "–".
 * What the bike held before is kept in [Bike.previousRefuel] for [undoRefuel].
 */
fun ProfileData.markRefuelled(bikeId: String?, now: Long, addedLitres: Double? = null): ProfileData =
    withBike(bikeId) { bike ->
        val tank = bike.tankLitresOrNull
        val litres = when {
            addedLitres == null -> tank
            tank == null || addedLitres <= 0 -> null
            else -> bike.tankEstimate?.let { (it.litresLeft + addedLitres).coerceAtMost(tank) }
        }
        bike.replaceFill(RefuelMark(bike.odometerKm.takeIf { it > 0 }, now, litres))
    }

/**
 * The rider fixes the estimate in the app: [litres] are in the tank now (0 up to the tank). The estimate counts
 * from now. Like a fill-up it can be undone for a short while.
 */
fun ProfileData.correctFuel(bikeId: String?, now: Long, litres: Double): ProfileData =
    withBike(bikeId) { bike ->
        val tank = bike.tankLitresOrNull ?: return@withBike bike
        bike.replaceFill(RefuelMark(bike.odometerKm.takeIf { it > 0 }, now, litres.coerceIn(0.0, tank)))
    }

/** Undoes the last fill-up when it was saved less than [REFUEL_UNDO_MS] ago; otherwise nothing changes. */
fun ProfileData.undoRefuel(bikeId: String?, now: Long): ProfileData =
    withBike(bikeId) { bike ->
        val before = bike.previousRefuel
        if (before == null || !bike.canUndoRefuel(now)) bike
        else bike.copy(lastRefuelKm = before.km, lastRefuelAt = before.at, litresAfterRefuel = before.litres, previousRefuel = null)
    }

private fun ProfileData.withBike(bikeId: String?, change: (Bike) -> Bike): ProfileData {
    val bike = bikes.firstOrNull { it.id == bikeId } ?: defaultBike ?: return this
    return copy(bikes = bikes.map { if (it.id == bike.id) change(it) else it })
}

private fun Bike.replaceFill(mark: RefuelMark): Bike =
    copy(
        lastRefuelKm = mark.km, lastRefuelAt = mark.at, litresAfterRefuel = mark.litres,
        previousRefuel = RefuelMark(lastRefuelKm, lastRefuelAt, litresAfterRefuel),
    )

/** True while the last fill-up can still be undone at [now]. */
fun Bike.canUndoRefuel(now: Long): Boolean {
    val at = lastRefuelAt ?: return false
    return previousRefuel != null && now - at in 0..REFUEL_UNDO_MS
}

/** Km ridden since the last "Refuelled" tap; null when none was saved, the odometer is unknown or it went backwards. */
val Bike.kmSinceRefuel: Int?
    get() {
        val at = lastRefuelKm ?: return null
        return (odometerKm - at).takeIf { odometerKm > 0 && it >= 0 }
    }

private val Bike.tankLitresOrNull: Double? get() = tankLitres?.takeIf { engine != Engine.ELECTRIC && it > 0 }

/** The reserve level in litres: the rider's own, or 15% of the tank; never above the tank. Null without a tank. */
val Bike.reserveLevel: Double?
    get() {
        val tank = tankLitresOrNull ?: return null
        return (reserveLitres?.takeIf { it > 0 } ?: (tank * RESERVE_SHARE)).coerceAtMost(tank)
    }

/** The fuel left in the tank, worked out: [litresLeft] and what it is worth in km ([kmLeft], the cautious 85%). */
data class TankEstimate(val litresLeft: Double, val kmLeft: Int, val tankLitres: Double, val reserveLitres: Double) {
    /** How full the tank is, 0..1. */
    val fraction: Double get() = (litresLeft / tankLitres).coerceIn(0.0, 1.0)
    val inReserve: Boolean get() = litresLeft <= reserveLitres
}

/**
 * Litres after the last fill-up, less the km since then at the bike's consumption, between 0 and the tank. Null (shown
 * as "–") when anything is missing: the tank, the consumption, a fill-up with its litres and odometer, or the
 * odometer counted from the rides (otherwise it does not move on its own). It never guesses a consumption.
 */
val Bike.tankEstimate: TankEstimate?
    get() {
        if (!fuelEstimate || !odometerFromRides) return null
        val tank = tankLitresOrNull ?: return null
        val perLitre = kmPerLitre?.takeIf { it > 0 } ?: return null
        val after = litresAfterRefuel ?: return null
        val since = kmSinceRefuel ?: return null
        val left = (after - since / perLitre).coerceIn(0.0, tank)
        return TankEstimate(left, (left * perLitre * FuelRange.USABLE).roundToInt(), tank, reserveLevel ?: return null)
    }

/** The estimate for the widget: also off when the rider turned the widget warning off, only for "Reserve". */
val Bike.reserveShown: Boolean get() = reserveOnWidget && tankEstimate?.inReserve == true

/**
 * The bikes that have just reached the reserve and want a notice (#878), and the profile with them marked as
 * told: one notice per tank. A new fill-up opens the next one.
 */
fun ProfileData.pendingReserveNotices(): Pair<List<String>, ProfileData> {
    val due = bikes.filter { it.reserveNotification && it.tankEstimate?.inReserve == true && it.reserveNotifiedFor != it.lastRefuelAt }
    if (due.isEmpty()) return emptyList<String>() to this
    val ids = due.map { it.id }.toSet()
    return ids.toList() to copy(bikes = bikes.map { if (it.id in ids) it.copy(reserveNotifiedFor = it.lastRefuelAt) else it })
}
