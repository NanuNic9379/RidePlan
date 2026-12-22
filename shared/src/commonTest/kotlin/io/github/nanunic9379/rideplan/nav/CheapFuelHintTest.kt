package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.route.CheapFuel
import io.github.nanunic9379.rideplan.route.FuelPlan
import io.github.nanunic9379.rideplan.route.FuelStation
import io.github.nanunic9379.rideplan.route.FuelSuggestion
import io.github.nanunic9379.rideplan.route.PlannedStop
import io.github.nanunic9379.rideplan.route.PricedStation
import io.github.nanunic9379.rideplan.route.StationOnRide
import io.github.nanunic9379.rideplan.route.StationPrice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** What feeds the "next cheap fill-up" hint (nav/CheapFuelHint.kt, #743), and the figures it prints. */
class CheapFuelHintTest {
    private val nbsp = "\u00A0"

    private fun stop(km: Double, id: Int, price: Double = 1.60) = PlannedStop(
        PricedStation(
            StationOnRide(FuelStation(LatLon(45.0, 9.0 + km / 100)), km, 0.2),
            StationPrice(id, LatLon(45.0, 9.0 + km / 100), price, "2026-12-21", "Q8"),
            0,
        ),
        litres = 5.0, costEur = 5.0 * price,
    )

    private fun suggestion(vararg stops: PlannedStop) =
        FuelSuggestion(FuelPlan(stops.toList()), FuelPlan(listOf(stop(stops.first().at.km, 99, 1.9))), savingEur = 1.5)

    @Test
    fun theHintCarriesTheStopAndTheSaving() {
        val s = suggestion(stop(100.0, 1))
        val next = assertNotNull(CheapFuel.hint(s, 70.0, emptySet()))
        val hint = CheapFuelHint(next, s.savingEur)
        assertSame(next, hint.stop)
        assertEquals(1.5, hint.savingEur)
    }

    @Test
    fun noSuggestionNoHint() {
        assertNull(CheapFuel.hint(null, 0.0, emptySet()))
    }

    @Test
    fun theHintStaysOnTheSameStopUntilPassedThenMovesOn() {
        val s = suggestion(stop(100.0, 1), stop(150.0, 2))
        val seen = listOf(60.0, 90.0, 99.0, 100.0, 120.0).map { CheapFuel.hint(s, it, emptySet())?.at?.price?.id }
        assertEquals(listOf(1, 1, 1, 2, 2), seen)
    }

    @Test
    fun dismissingTheNextStopHidesTheHintUntilItIsPassedThenTheFollowingOneShows() {
        val s = suggestion(stop(100.0, 1), stop(130.0, 2))
        // The hint is always the first stop ahead: dismissed, nothing replaces it yet.
        assertNull(CheapFuel.hint(s, 80.0, setOf(1)))
        assertEquals(2, CheapFuel.hint(s, 101.0, setOf(1))?.at?.price?.id)
        assertNull(CheapFuel.hint(s, 101.0, setOf(1, 2)))
    }

    @Test
    fun theDistanceTheCardPrintsHasOneSpaceBetweenNumberAndUnitSoItCanBeKeptTogether() {
        // The UI turns that one space into a non-breaking one (German "12,5 km" must not wrap).
        for (units in Units.entries) for (comma in listOf(false, true)) for (m in listOf(0.0, 40.0, 950.0, 1_000.0, 12_500.0, 120_000.0)) {
            val text = Measures.shortDistance(m, units, comma)
            assertEquals(1, text.count { it == ' ' }, "'$text' ($units, comma=$comma)")
            assertFalse(text.contains(nbsp), text)
            val glued = text.replace(' ', '\u00A0')
            assertFalse(glued.contains(' '), glued)
            assertEquals(text.length, glued.length)
        }
    }

    @Test
    fun aNegativeDistanceIsPrintedAsZero() {
        // The card clamps the distance to the stop at 0; the formatter does the same for any negative value.
        assertEquals(Measures.shortDistance(0.0, Units.KM, false), Measures.shortDistance(-30.0, Units.KM, false))
    }

    @Test
    fun priceAndMoneyFiguresUseTheDecimalSeparatorOfTheLanguage() {
        assertEquals("1.659", Measures.number(1.659, 3, false))
        assertEquals("1,659", Measures.number(1.659, 3, true))
        assertEquals("1,50", Measures.number(1.5, 2, true))
        assertTrue(Measures.number(12.0, 2, false).startsWith("12"))
    }
}
