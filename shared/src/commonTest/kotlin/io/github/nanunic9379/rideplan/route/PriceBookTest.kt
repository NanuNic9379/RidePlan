package io.github.nanunic9379.rideplan.route

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PriceBookTest {
    private val file = """
        {
         "schema": 1,
         "generated": "2026-12-08",
         "fuel": {
          "IT": {"petrol": 1.893, "date": "2026-12-06", "source": "mimit"},
          "FR": {"petrol": 1.959, "date": "2026-11-30", "source": "eu-oil-bulletin"},
          "DE": {"petrol": 1927, "date": "2026-11-30", "source": "eu-oil-bulletin"},
          "xx": {"petrol": 1.5, "date": "2026-11-30", "source": "eu-oil-bulletin"},
          "ES": {"petrol": 1.497, "date": "30/11/2026", "source": "eu-oil-bulletin"}
         },
         "tolls": {
          "IT": {"perKm": 0.085, "currency": "EUR", "date": "2027-01", "source": "approximate"},
          "FR": {"perKm": 3, "currency": "EUR", "date": "2027-01", "source": "approximate"}
         },
         "sources": {},
         "future": "ignored"
        }
    """.trimIndent()

    @Test
    fun parsesAndDropsBadEntries() {
        val book = assertNotNull(PriceBooks.parse(file))
        assertEquals("2026-12-08", book.generated)
        assertEquals(setOf("IT", "FR"), book.fuel.keys)
        assertEquals(FuelPrice(1.893, "2026-12-06", "mimit"), book.fuel["IT"])
        assertEquals(setOf("IT"), book.tolls.keys)
        assertEquals(TollRates.Rate(0.085, "EUR", "2027-01", "approximate"), book.tolls["IT"])
    }

    @Test
    fun refusesOtherSchemaAndBrokenFiles() {
        assertNull(PriceBooks.parse(file.replace("\"schema\": 1", "\"schema\": 2")))
        assertNull(PriceBooks.parse(file.replace("\"schema\": 1,", "")))
        assertNull(PriceBooks.parse("not json"))
        assertNull(PriceBooks.parse("[]"))
        assertNull(PriceBooks.parse("""{"schema": 1, "generated": "2026-12-08", "fuel": {}, "tolls": {}}"""))
        assertNull(PriceBooks.parse("""{"schema": 1, "generated": "yesterday", "fuel": {"IT": {"petrol": 1.9, "date": "2026-12-06"}}}"""))
    }

    @Test
    fun builtInValuesAreSane() {
        val b = PriceBooks.BUILT_IN
        assertTrue(b.fuel.isNotEmpty())
        assertTrue(b.fuel.all { (c, p) -> c.length == 2 && p.petrol in PriceBooks.PETROL_RANGE && PriceBooks.isDate(p.date) })
        assertTrue(b.tolls.all { (_, r) -> r.perKm in PriceBooks.TOLL_RANGE && PriceBooks.isDate(r.date) })
        assertEquals(TollRates.rates, b.tolls)
    }

    @Test
    fun downloadedOverridesBuiltInCountryByCountry() {
        val downloaded = assertNotNull(PriceBooks.parse(file))
        val on = PriceBooks.effective(auto = true, downloaded = downloaded)
        assertEquals(1.893, on.fuel.getValue("IT").petrol)
        // Missing or dropped in the file: the built-in value stays.
        assertEquals(PriceBooks.BUILT_IN.fuel["DE"], on.fuel["DE"])
        assertEquals(0.085, on.tolls.getValue("IT").perKm)
        assertEquals(PriceBooks.BUILT_IN.tolls["FR"], on.tolls["FR"])
        // Switch off or nothing downloaded: only the built-in values.
        assertEquals(PriceBooks.BUILT_IN, PriceBooks.effective(auto = false, downloaded = downloaded))
        assertEquals(PriceBooks.BUILT_IN, PriceBooks.effective(auto = true, downloaded = null))
    }

    @Test
    fun refreshAtMostOnceADay() {
        val day = PriceBooks.REFRESH_MS
        val now = 10 * day
        assertTrue(PriceBooks.isDue(now, lastSuccess = null, lastAttempt = null))
        assertFalse(PriceBooks.isDue(now, lastSuccess = now - day / 2, lastAttempt = now - day / 2))
        assertTrue(PriceBooks.isDue(now, lastSuccess = now - day, lastAttempt = now - day))
        // A failed try waits an hour before the next one.
        assertFalse(PriceBooks.isDue(now, lastSuccess = null, lastAttempt = now - 60_000))
        assertTrue(PriceBooks.isDue(now, lastSuccess = null, lastAttempt = now - PriceBooks.RETRY_MS))
        // A clock set back does not block the update for days.
        assertTrue(PriceBooks.isDue(now, lastSuccess = now + day, lastAttempt = now + day))
    }

    @Test
    fun ridePriceIsWeightedByKmPerCountry() {
        val book = PriceBook("2026-12-08", mapOf(
            "IT" to FuelPrice(2.0, "2026-12-06", "mimit"),
            "FR" to FuelPrice(1.0, "2026-11-30", "eu-oil-bulletin"),
        ), emptyMap())
        val p = assertNotNull(PriceBooks.rideFuelPrice(book, mapOf("IT" to 30.0, "FR" to 10.0)))
        assertEquals(1.75, p.perLitre, 1e-9)
        assertEquals("2026-11-30", p.date)
        // Only Italy priced, and most of the ride there: Italy's price and date.
        val q = assertNotNull(PriceBooks.rideFuelPrice(book, mapOf("IT" to 30.0, "CH" to 10.0)))
        assertEquals(2.0, q.perLitre, 1e-9)
        assertEquals("2026-12-06", q.date)
        // Mostly in a country without a price: nothing.
        assertNull(PriceBooks.rideFuelPrice(book, mapOf("IT" to 10.0, "CH" to 30.0)))
        assertNull(PriceBooks.rideFuelPrice(book, emptyMap()))
    }

    @Test
    fun typedPriceIsNeverReplaced() {
        val average = RideFuelPrice(1.9, "2026-12-06")
        assertEquals(2.1, PriceBooks.pricePerLitre(2.1, average))
        assertEquals(1.9, PriceBooks.pricePerLitre(null, average))
        assertNull(PriceBooks.pricePerLitre(null, null))
    }

    @Test
    fun datesAreChecked() {
        assertTrue(PriceBooks.isDate("2026-12-06"))
        assertTrue(PriceBooks.isDate("2026-12"))
        assertFalse(PriceBooks.isDate("2026-13"))
        assertFalse(PriceBooks.isDate("06/12/2026"))
        assertFalse(PriceBooks.isDate("2026-12-6"))
    }
}
