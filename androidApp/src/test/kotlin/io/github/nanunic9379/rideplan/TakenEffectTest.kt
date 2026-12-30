package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import io.github.nanunic9379.rideplan.ui.TakenEffect
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A value taken from the screen state is still handled after a wait: an opened link, a message. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en")
class TakenEffectTest {
    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

    private val pending = mutableStateOf<String?>(null)
    private val waits = mutableMapOf<String, CompletableDeferred<Unit>>()
    private val handled = mutableListOf<String>()

    private fun show() = composeRule.setContent {
        TakenEffect(pending.value, take = { pending.value = null }) { value ->
            waits.getOrPut(value) { CompletableDeferred() }.await()
            handled += value
        }
    }

    private fun arrives(value: String) {
        composeRule.runOnIdle { pending.value = value }
        composeRule.waitForIdle()
    }

    private fun finishWaits() {
        composeRule.runOnIdle { waits.values.forEach { it.complete(Unit) } }
        composeRule.waitForIdle()
    }

    @Test
    fun theValueIsStillHandledAfterAWait() {
        show()
        arrives("address")
        assertEquals(null, pending.value)
        finishWaits()
        assertEquals(listOf("address"), handled)
    }

    @Test
    fun aNewValueReplacesTheOneStillWaiting() {
        show()
        arrives("first")
        arrives("second")
        finishWaits()
        assertEquals(listOf("second"), handled)
    }

    @Test
    fun theSameValueIsHandledAgainWhenItComesBack() {
        show()
        arrives("address")
        finishWaits()
        arrives("address")
        assertEquals(listOf("address", "address"), handled)
    }
}
