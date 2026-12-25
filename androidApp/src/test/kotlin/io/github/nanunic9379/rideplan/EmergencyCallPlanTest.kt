package io.github.nanunic9379.rideplan

import org.junit.Assert.assertEquals
import org.junit.Test

class EmergencyCallPlanTest {
    private val all = listOf("1", "2", "3")

    @Test
    fun watchingCallsEveryoneInTurn() = assertEquals(all, EmergencyCallPlan.numbers(all, true))

    @Test
    fun notWatchingCallsOnlyTheFirst() = assertEquals(listOf("1"), EmergencyCallPlan.numbers(all, false))

    @Test
    fun noContactsNoCalls() = assertEquals(emptyList<String>(), EmergencyCallPlan.numbers(emptyList(), false))
}
