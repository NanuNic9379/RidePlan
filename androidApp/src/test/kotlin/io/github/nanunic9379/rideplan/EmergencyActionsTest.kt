package io.github.nanunic9379.rideplan

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.telecom.TelecomManager
import androidx.test.core.app.ApplicationProvider
import io.github.nanunic9379.rideplan.nav.EmergencyOutcome
import io.github.nanunic9379.rideplan.nav.EmergencyRequest
import io.github.nanunic9379.rideplan.profile.EmergencyContact
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en")
class EmergencyActionsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val telecom = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
    private val actions = EmergencyActions(context)
    private val scope = CoroutineScope(Dispatchers.Main)
    private val contacts = listOf(EmergencyContact("Anna", "+391"), EmergencyContact("Marco", "+392"), EmergencyContact("Sara", "+393"))

    @Before
    fun phone() {
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
        shadowOf(context).grantPermissions(Manifest.permission.CALL_PHONE, Manifest.permission.SEND_SMS, Manifest.permission.READ_PHONE_STATE)
    }

    @After
    fun clean() = actions.close()

    private fun pass(ms: Long) = ShadowLooper.idleMainLooper(ms, java.util.concurrent.TimeUnit.MILLISECONDS)

    private fun calls() = shadowOf(telecom).allOutgoingCalls.size

    /** As the detection outside navigation does it: everything is closed when the alert is over. */
    private fun alert(request: EmergencyRequest): Job = scope.launch {
        try {
            actions.send(request)
            actions.awaitCalls()
        } finally {
            actions.close()
        }
    }

    @Test
    fun theContactsAreCalledBeforeTheAlertIsClosed() {
        val job = alert(EmergencyRequest(contacts, sms = null, call = true))
        pass(100)
        assertEquals(1, calls())
        assertTrue(job.isActive)
        // Nobody picks up, one after the other.
        pass(60_000)
        assertEquals(3, calls())
        assertFalse(job.isActive)
    }

    @Test
    fun cancelledTheNextContactIsNotCalled() {
        val job = alert(EmergencyRequest(contacts, sms = null, call = true))
        pass(100)
        job.cancel()
        actions.close()
        pass(60_000)
        assertEquals(1, calls())
    }

    @Test
    fun messagesWithNoAnswerDoNotHoldTheCallsBackOneByOne() {
        val texted = ArrayList<String>()
        actions.texting = { phone, _ -> texted += phone; delay(30_000); true }
        alert(EmergencyRequest(contacts, sms = "help", call = true))
        pass(29_000)
        assertEquals(contacts.map { it.phone }, texted)
        assertEquals(0, calls())
        // Half a minute in all, not for each of the three.
        pass(2_000)
        assertEquals(1, calls())
    }

    @Test
    fun aPhoneThatCannotSendMessagesStillCalls() {
        // Here the system says "Sms is not supported" with an exception.
        var outcome: EmergencyOutcome? = null
        scope.launch { outcome = actions.send(EmergencyRequest(contacts, sms = "help", call = true)) }
        pass(100)
        assertEquals(EmergencyOutcome(smsSent = 0, smsFailed = 3, calling = true), outcome)
        assertEquals(1, calls())
    }
}
