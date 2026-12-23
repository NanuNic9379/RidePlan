package io.github.nanunic9379.rideplan

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** MainActivity is exported: internal actions count only when they came through the non-exported entry. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en")
class InternalEntryTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun `an internal action sent straight to the activity is refused`() {
        for (action in InternalEntry.ACTIONS) {
            assertFalse(action, InternalEntry.allowed(Intent(context, MainActivity::class.java).setAction(action)))
            assertFalse(action, InternalEntry.allowed(Intent(action).putExtra("internal_entry_token", "guess")))
        }
    }

    @Test
    fun `other actions are not affected`() {
        assertTrue(InternalEntry.allowed(Intent(Intent.ACTION_VIEW)))
        assertTrue(InternalEntry.allowed(Intent(Intent.ACTION_MAIN)))
        assertTrue(InternalEntry.allowed(Intent()))
        assertTrue(InternalEntry.allowed(null))
    }

    @Test
    fun `an intent stamped by the entry activity is accepted`() {
        for (action in InternalEntry.ACTIONS) {
            assertTrue(InternalEntry.allowed(InternalEntry.stamp(Intent(action))))
        }
    }

    @Test
    fun `wrap points at the non-exported entry activity and keeps the action and extras`() {
        val wrapped = InternalEntry.wrap(context, Intent("io.github.nanunic9379.rideplan.OPEN_RIDE").putExtra("ride_id", "r1"))
        assertEquals(InternalEntryActivity::class.java.name, wrapped.component?.className)
        assertEquals("io.github.nanunic9379.rideplan.OPEN_RIDE", wrapped.action)
        assertEquals("r1", wrapped.getStringExtra("ride_id"))
    }
}
