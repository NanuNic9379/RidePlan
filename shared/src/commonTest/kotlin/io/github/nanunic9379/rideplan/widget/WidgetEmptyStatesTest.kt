package io.github.nanunic9379.rideplan.widget

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WidgetEmptyStatesTest {
    private fun empty(reason: WidgetEmpty) = WidgetSlotState.Empty(reason)

    @Test
    fun `every slot empty for the same reason collapses`() {
        val slots = List(3) { empty(WidgetEmpty.NO_RIDES) }
        assertEquals(WidgetEmpty.NO_RIDES, WidgetEmptyStates.collapse(slots))
    }

    @Test
    fun `one filled slot keeps the widget`() {
        assertNull(WidgetEmptyStates.collapse(listOf(empty(WidgetEmpty.NO_RIDES), WidgetSlotState.Filled)))
    }

    @Test
    fun `different reasons do not collapse a preset`() {
        assertNull(WidgetEmptyStates.collapse(listOf(empty(WidgetEmpty.NO_BIKE), empty(WidgetEmpty.NO_RIDES))))
    }

    @Test
    fun `nothing planned and no ride to work fuel out are the same reason`() {
        val slots = listOf(empty(WidgetEmpty.NOTHING_PLANNED), empty(WidgetEmpty.NO_NEXT_RIDE))
        assertEquals(WidgetEmpty.NOTHING_PLANNED, WidgetEmptyStates.collapse(slots))
    }

    @Test
    fun `a reason with no action never collapses`() {
        assertNull(WidgetEmptyStates.collapse(listOf(empty(WidgetEmpty.NO_SERVICE), empty(WidgetEmpty.NO_SERVICE))))
        assertNull(WidgetEmptyStates.collapse(listOf(empty(WidgetEmpty.UNKNOWN_SLOT))))
    }

    @Test
    fun `nothing drawn never collapses`() {
        assertNull(WidgetEmptyStates.collapse(emptyList()))
    }

    @Test
    fun `a pinned slot such as a Go to tile stops the collapse`() {
        assertNull(WidgetEmptyStates.collapse(listOf(empty(WidgetEmpty.NO_RIDES), WidgetSlotState.Pinned), anyReason = true))
    }

    @Test
    fun `custom collapses on any mix and tells the first reason`() {
        val slots = listOf(empty(WidgetEmpty.NO_BIKE), empty(WidgetEmpty.NO_RIDES), empty(WidgetEmpty.NO_SERVICE))
        assertEquals(WidgetEmpty.NO_BIKE, WidgetEmptyStates.collapse(slots, anyReason = true))
        // A first reason with no action says nothing to do, so nothing collapses.
        assertNull(WidgetEmptyStates.collapse(listOf(empty(WidgetEmpty.NO_SERVICE), empty(WidgetEmpty.NO_RIDES)), anyReason = true))
    }

    @Test
    fun `each reason has the action that fixes it`() {
        assertEquals(WidgetEmptyAction.PLAN_FIRST_RIDE, WidgetEmptyAction.of(WidgetEmpty.NO_RIDES))
        assertEquals(WidgetEmptyAction.PLAN_RIDE, WidgetEmptyAction.of(WidgetEmpty.NOTHING_PLANNED))
        assertEquals(WidgetEmptyAction.PLAN_RIDE, WidgetEmptyAction.of(WidgetEmpty.NO_NEXT_RIDE))
        assertEquals(WidgetEmptyAction.ADD_BIKE, WidgetEmptyAction.of(WidgetEmpty.NO_BIKE))
        assertEquals(WidgetEmptyAction.SET_UP_GARAGE, WidgetEmptyAction.of(WidgetEmpty.NO_FUEL_DATA))
        assertNull(WidgetEmptyAction.of(WidgetEmpty.NO_PRICE))
    }

    @Test
    fun `three missing details under a real lead are one group`() {
        val details = List(3) { empty(WidgetEmpty.NO_NEXT_RIDE) }
        assertEquals(WidgetEmpty.NO_NEXT_RIDE, WidgetEmptyStates.group(WidgetSlotState.Filled, details))
    }

    @Test
    fun `a group needs a filled lead, two details and one reason`() {
        val details = List(3) { empty(WidgetEmpty.NO_NEXT_RIDE) }
        assertNull(WidgetEmptyStates.group(empty(WidgetEmpty.NO_FUEL_DATA), details))
        assertNull(WidgetEmptyStates.group(WidgetSlotState.Filled, details.take(1)))
        assertNull(WidgetEmptyStates.group(WidgetSlotState.Filled, details + WidgetSlotState.Filled))
        assertNull(WidgetEmptyStates.group(WidgetSlotState.Filled, listOf(empty(WidgetEmpty.NO_NEXT_RIDE), empty(WidgetEmpty.NO_PRICE))))
        assertNull(WidgetEmptyStates.group(WidgetSlotState.Filled, listOf(empty(WidgetEmpty.NO_NEXT_RIDE), WidgetSlotState.Pinned)))
    }
}
