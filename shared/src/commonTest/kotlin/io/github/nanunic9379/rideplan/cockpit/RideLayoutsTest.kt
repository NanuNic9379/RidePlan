package io.github.nanunic9379.rideplan.cockpit

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The editable Ride Display layouts (#641): slots, swap rule, extended chips, saving, stopped. */
class RideLayoutsTest {
    private val touring = RideLayouts.default(RideDisplayProfile.TOURING)

    @Test
    fun everyDefaultHasFourSlotsAndNoDuplicates() {
        for (profile in RideDisplayProfile.entries) {
            val layout = RideLayouts.default(profile)
            assertEquals(4, layout.slots.size)
            assertEquals(layout.items.size, layout.items.toSet().size)
            assertEquals(layout, RideLayouts.normalize(layout))
        }
    }

    @Test
    fun defaultsDrawTheSameDataAsTheProfilesAlwaysDid() {
        val snap = CockpitSnapshot.Empty
        for (profile in RideDisplayProfile.entries) {
            val old = RideDisplayLayout.items(profile, snap).toSet()
            // The old items only hide what has nothing to say; the default holds at most those and the same core.
            assertTrue(RideLayouts.default(profile).items.toSet().containsAll(old.filter { it == RideDisplayItem.SPEED || it == RideDisplayItem.ARRIVAL }))
        }
        assertEquals(
            setOf(RideDisplayItem.SPEED, RideDisplayItem.ARRIVAL, RideDisplayItem.NEXT_STOP, RideDisplayItem.RANGE),
            touring.items.toSet(),
        )
    }

    @Test
    fun anItemPickedInAnEmptySlotJustMoves() {
        val layout = RideLayouts.place(RideLayouts.default(RideDisplayProfile.ESSENTIAL), RideSlot.TOP_START, RideDisplayItem.RANGE)
        assertEquals(RideDisplayItem.RANGE, layout[RideSlot.TOP_START].item)
        assertEquals(setOf(RideDisplayItem.SPEED, RideDisplayItem.ARRIVAL, RideDisplayItem.RANGE), layout.items.toSet())
    }

    @Test
    fun pickingAnItemAlreadyUsedSwapsTheTwoSlots() {
        // Touring: stop, range / speed, arrival. Put the speed where the stop is.
        val layout = RideLayouts.place(touring, RideSlot.TOP_START, RideDisplayItem.SPEED)
        assertEquals(RideDisplayItem.SPEED, layout[RideSlot.TOP_START].item)
        assertEquals(RideDisplayItem.NEXT_STOP, layout[RideSlot.BOTTOM_START].item)
        assertEquals(RideDisplayItem.RANGE, layout[RideSlot.TOP_END].item)
        assertEquals(RideDisplayItem.ARRIVAL, layout[RideSlot.BOTTOM_END].item)
        assertEquals(4, layout.items.toSet().size)
    }

    @Test
    fun swappingKeepsEachSlotsOwnSize() {
        val sized = RideLayouts.resize(touring, RideSlot.BOTTOM_START, RideSize.COMPACT)
        val layout = RideLayouts.place(sized, RideSlot.TOP_START, RideDisplayItem.SPEED)
        assertEquals(RideSize.STANDARD, layout[RideSlot.TOP_START].size)
        assertEquals(RideSize.COMPACT, layout[RideSlot.BOTTOM_START].size)
    }

    @Test
    fun emptyingASlotLeavesItEmptyAndStandard() {
        val big = RideLayouts.resize(touring, RideSlot.BOTTOM_START, RideSize.EXTENDED)
        val layout = RideLayouts.place(big, RideSlot.BOTTOM_START, null)
        assertNull(layout[RideSlot.BOTTOM_START].item)
        assertEquals(RideSize.STANDARD, layout[RideSlot.BOTTOM_START].size)
    }

    @Test
    fun extendedTakesTheSlotBesideAndEmptiesIt() {
        val layout = RideLayouts.resize(touring, RideSlot.BOTTOM_START, RideSize.EXTENDED)
        assertEquals(RideSize.EXTENDED, layout[RideSlot.BOTTOM_START].size)
        assertNull(layout[RideSlot.BOTTOM_END].item)
        assertEquals(setOf(RideSlot.BOTTOM_END), RideLayouts.covered(layout))
        // The top edge is untouched.
        assertEquals(RideDisplayItem.NEXT_STOP, layout[RideSlot.TOP_START].item)
        assertEquals(RideDisplayItem.RANGE, layout[RideSlot.TOP_END].item)
    }

    @Test
    fun aCoveredSlotTakesNothingUntilTheExtendedOneShrinks() {
        val big = RideLayouts.resize(touring, RideSlot.BOTTOM_START, RideSize.EXTENDED)
        assertEquals(big, RideLayouts.place(big, RideSlot.BOTTOM_END, RideDisplayItem.RANGE))
        val back = RideLayouts.resize(big, RideSlot.BOTTOM_START, RideSize.STANDARD)
        assertTrue(RideLayouts.covered(back).isEmpty())
        assertEquals(RideDisplayItem.RANGE, RideLayouts.place(back, RideSlot.BOTTOM_END, RideDisplayItem.RANGE)[RideSlot.BOTTOM_END].item)
    }

    @Test
    fun anEmptySlotCannotBeExtendedAndTwoExtendedNeighboursKeepTheFirst() {
        assertEquals(RideSize.STANDARD, RideLayouts.resize(RideLayouts.default(RideDisplayProfile.SPORT), RideSlot.TOP_START, RideSize.EXTENDED)[RideSlot.TOP_START].size)
        val raw = RideScreenLayout(
            listOf(
                RideSlotConfig(null), RideSlotConfig(null),
                RideSlotConfig(RideDisplayItem.SPEED, RideSize.EXTENDED), RideSlotConfig(RideDisplayItem.ARRIVAL, RideSize.EXTENDED),
            ),
        )
        val fixed = RideLayouts.normalize(raw)
        assertEquals(RideDisplayItem.SPEED, fixed[RideSlot.BOTTOM_START].item)
        assertNull(fixed[RideSlot.BOTTOM_END].item)
        assertEquals(RideSize.STANDARD, fixed[RideSlot.BOTTOM_END].size)
    }

    @Test
    fun normalizeFixesDuplicatesAndLength() {
        val raw = RideScreenLayout(listOf(RideSlotConfig(RideDisplayItem.SPEED), RideSlotConfig(RideDisplayItem.SPEED)))
        val fixed = RideLayouts.normalize(raw)
        assertEquals(4, fixed.slots.size)
        assertEquals(listOf(RideDisplayItem.SPEED), fixed.items)
    }

    @Test
    fun aSavedLayoutComesBackAsItWas() {
        val own = RideLayouts.resize(RideLayouts.place(touring, RideSlot.TOP_END, RideDisplayItem.SPEED_LIMIT), RideSlot.BOTTOM_START, RideSize.EXTENDED)
        val book = RideLayoutBook().withLayout(RideDisplayProfile.TOURING, own).withUseDefault(RideDisplayProfile.SPORT, true)
        val back = RideLayoutBook.decode(book.encode())
        assertEquals(own, back.layoutFor(RideDisplayProfile.TOURING))
        assertTrue(back.isCustom(RideDisplayProfile.TOURING))
        assertFalse(back.isCustom(RideDisplayProfile.SPORT))
        assertTrue(back.damaged.isEmpty())
    }

    @Test
    fun theSwitchKeepsTheCopyButShowsTheDefault() {
        val own = RideLayouts.place(touring, RideSlot.TOP_START, null)
        val book = RideLayoutBook().withLayout(RideDisplayProfile.TOURING, own).withUseDefault(RideDisplayProfile.TOURING, true)
        assertEquals(touring, book.layoutFor(RideDisplayProfile.TOURING))
        assertEquals(own, book.editable(RideDisplayProfile.TOURING))
        assertEquals(own, RideLayoutBook.decode(book.encode()).editable(RideDisplayProfile.TOURING))
    }

    @Test
    fun resetDeletesTheCopyAndTheDefaultNeverChanged() {
        val before = RideLayouts.default(RideDisplayProfile.TOURING)
        val book = RideLayoutBook().withLayout(RideDisplayProfile.TOURING, RideLayouts.place(touring, RideSlot.TOP_START, null))
        assertEquals(before, RideLayouts.default(RideDisplayProfile.TOURING))
        assertEquals("", book.reset(RideDisplayProfile.TOURING).encode())
        assertEquals("", book.resetAll().encode())
    }

    @Test
    fun blankOrMissingTextIsNothingChanged() {
        for (raw in listOf(null, "", "   ", "{}", """{"v":1}""")) {
            val book = RideLayoutBook.decode(raw)
            assertTrue(book.entries.isEmpty() && book.damaged.isEmpty(), "raw=$raw")
            assertEquals(touring, book.layoutFor(RideDisplayProfile.TOURING))
        }
    }

    @Test
    fun textThatIsNotALayoutFallsBackToTheDefaultsAndMarksEveryScreen() {
        for (raw in listOf("not json", "[1,2", "42", """{"v":1,"screens":7}""")) {
            val book = RideLayoutBook.decode(raw)
            assertEquals(RideDisplayProfile.entries.toSet(), book.damaged, "raw=$raw")
            for (profile in RideDisplayProfile.entries) assertEquals(RideLayouts.default(profile), book.layoutFor(profile))
        }
    }

    @Test
    fun oneDamagedScreenDoesNotTakeTheOthersDown() {
        val raw = """{"v":1,"screens":{"touring":"oops","sport":{"default":false,"slots":[{"i":"speed","s":"extended"},{},{},{}]}}}"""
        val book = RideLayoutBook.decode(raw)
        assertEquals(setOf(RideDisplayProfile.TOURING), book.damaged)
        assertEquals(touring, book.layoutFor(RideDisplayProfile.TOURING))
        assertEquals(RideDisplayItem.SPEED, book.layoutFor(RideDisplayProfile.SPORT)[RideSlot.TOP_START].item)
        // Saving another screen drops the unreadable copy; the one-tap reset does the same.
        assertTrue(book.reset(RideDisplayProfile.TOURING).damaged.isEmpty())
    }

    @Test
    fun unknownItemsSizesKeysAndNewerVersionsAreReadAsFarAsUnderstood() {
        val raw = """{"v":7,"future":true,"screens":{"essential":{"default":false,"extra":1,"slots":[{"i":"hologram","s":"huge"},{"i":"range"},{"i":"range","s":"compact"},{"i":"speed","s":"extended"},{"i":"arrival"}]},"nonsense":{}}}"""
        val layout = RideLayoutBook.decode(raw).layoutFor(RideDisplayProfile.ESSENTIAL)
        assertEquals(4, layout.slots.size)
        assertNull(layout[RideSlot.TOP_START].item)
        assertEquals(RideDisplayItem.RANGE, layout[RideSlot.TOP_END].item)
        // The second range is a duplicate and is dropped.
        assertNull(layout[RideSlot.BOTTOM_START].item)
        assertEquals(RideDisplayItem.SPEED, layout[RideSlot.BOTTOM_END].item)
    }

    @Test
    fun aScreenWithoutSlotsIsDamaged() {
        val book = RideLayoutBook.decode("""{"v":1,"screens":{"group":{"default":false}}}""")
        assertEquals(setOf(RideDisplayProfile.GROUP), book.damaged)
    }

    @Test
    fun stoppedNeedsAFewSecondsBelowTheStopThreshold() {
        val d = RideStopDetector()
        assertTrue(d.update(0, 0.0))
        assertFalse(d.update(1_000, 38.0))
        assertFalse(d.update(2_000, 2.0))
        assertFalse(d.update(4_000, 3.0))
        assertTrue(d.update(6_000, 3.0))
        assertFalse(d.update(7_000, 6.0))
        assertFalse(d.update(8_000, 5.5))
    }

    @Test
    fun noSpeedReadingCountsAsStoppedAndResets() {
        val d = RideStopDetector()
        assertFalse(d.update(0, 60.0))
        assertTrue(d.update(500, null))
        assertTrue(d.update(600, 1.0))
    }

    @Test
    fun navigationLocksEvenWhenStopped() {
        assertEquals(RideEditLock.NAVIGATING, rideEditLock(navigating = true, stopped = true))
        assertEquals(RideEditLock.NAVIGATING, rideEditLock(navigating = true, stopped = false))
        assertEquals(RideEditLock.MOVING, rideEditLock(navigating = false, stopped = false))
        assertEquals(RideEditLock.NONE, rideEditLock(navigating = false, stopped = true))
    }

    @Test
    fun presetsAreValidLayoutsWithNoDuplicates() {
        for (preset in RideLayouts.Preset.entries) {
            val layout = RideLayouts.preset(preset)
            assertEquals(layout, RideLayouts.normalize(layout))
        }
    }
}
