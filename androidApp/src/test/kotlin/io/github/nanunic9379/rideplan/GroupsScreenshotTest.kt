package io.github.nanunic9379.rideplan

import android.content.ComponentName
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import io.github.nanunic9379.rideplan.live.CreateGroupPreview
import io.github.nanunic9379.rideplan.live.GroupDetailPreview
import io.github.nanunic9379.rideplan.live.GroupInvitePreview
import io.github.nanunic9379.rideplan.live.GroupJoinPreview
import io.github.nanunic9379.rideplan.live.GroupJoinedPreview
import io.github.nanunic9379.rideplan.live.GroupRenewPreview
import io.github.nanunic9379.rideplan.live.GroupsEmptyPreview
import io.github.nanunic9379.rideplan.live.GroupsListPreview
import io.github.nanunic9379.rideplan.live.GroupsMapPreview
import io.github.nanunic9379.rideplan.live.MemberCardPreview
import io.github.nanunic9379.rideplan.live.RideGroupAttachedPreview
import io.github.nanunic9379.rideplan.live.RideGroupOfferPreview
import io.github.nanunic9379.rideplan.personal.GarageSelectingPreview
import io.github.nanunic9379.rideplan.personal.GroupsSelectingPreview
import io.github.nanunic9379.rideplan.personal.RidesSelectingPreview
import io.github.nanunic9379.rideplan.personal.YouPrivacyPreview
import io.github.nanunic9379.rideplan.ui.RidePlanTheme
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshots of the groups on their own (#835), English and Italian: light and dark, font scale 1
 * and 2. A layout change fails `verifyRoborazziGithubDebug` until the new PNGs are recorded.
 */
abstract class GroupsScreenshotCases {
    protected abstract val lang: String

    private val composeRule = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, "androidx.activity.ComponentActivity"))
        }
    }).around(composeRule)

    @Test fun groupsEmpty() = variants("groups-empty") { GroupsEmptyPreview() }
    @Test fun groupsList() = variants("groups-list") { GroupsListPreview() }
    @Test fun groupCreate() = variants("groups-create") { CreateGroupPreview() }
    @Test fun groupInvite() = variants("groups-invite") { GroupInvitePreview() }
    @Test fun groupJoinCard() = variants("groups-join-card") { GroupJoinPreview() }
    @Test fun groupJoined() = variants("groups-joined") { GroupJoinedPreview() }
    @Test fun groupDetail() = variants("groups-detail") { GroupDetailPreview(sharing = false) }
    @Test fun groupDetailSharing() = variants("groups-detail-sharing") { GroupDetailPreview(sharing = true) }
    @Test fun groupRenew() = variants("groups-renew") { GroupRenewPreview() }
    @Test fun groupsOnMap() = variants("groups-map") { GroupsMapPreview() }
    @Test fun memberCard() = variants("member-card") { MemberCardPreview(area = false) }
    @Test fun memberCardArea() = variants("member-card-area") { MemberCardPreview(area = true) }
    @Test fun rideGroupAttached() = variants("groups-ride-attached") { RideGroupAttachedPreview() }
    @Test fun rideGroupOffer() = variants("groups-ride-offer") { RideGroupOfferPreview() }

    @Test fun groupsSelecting() = variants("groups-selecting") { GroupsSelectingPreview(dialog = false) }
    @Test fun groupsLeaveDialog() = variants("groups-leave-dialog", wholeScreen = true) { GroupsSelectingPreview(dialog = true) }
    @Test fun garageSelecting() = variants("garage-selecting") { GarageSelectingPreview(dialog = false) }
    @Test fun garageDeleteDialog() = variants("garage-delete-dialog", wholeScreen = true) { GarageSelectingPreview(dialog = true) }
    @Test fun ridesSelecting() = variants("rides-selecting") { RidesSelectingPreview() }
    @Test fun youPrivacy() = variants("you-privacy") { YouPrivacyPreview(sharing = false) }
    @Test fun youPrivacySharing() = variants("you-privacy-sharing") { YouPrivacyPreview(sharing = true) }

    /** [wholeScreen]: also the windows over the content, such as a dialog. */
    private fun variants(name: String, wholeScreen: Boolean = false, content: @Composable () -> Unit) {
        var dark by mutableStateOf(false)
        var fontScale by mutableFloatStateOf(1f)
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                RidePlanTheme(dark = dark) { Surface(color = MaterialTheme.colorScheme.background) { content() } }
            }
        }
        for (d in listOf(false, true)) for (f in listOf(1f, 2f)) {
            dark = d
            fontScale = f
            composeRule.waitForIdle()
            val file = "src/test/screenshots/$name-$lang-${if (d) "dark" else "light"}-font${f.toInt()}.png"
            if (wholeScreen) captureScreenRoboImage(file, TOLERANCE) else composeRule.onRoot().captureRoboImage(file, TOLERANCE)
        }
    }

    private companion object {
        val TOLERANCE = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w411dp-h891dp-xxhdpi")
class EnglishGroupsScreenshotTest : GroupsScreenshotCases() {
    override val lang = "en"
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "it-w411dp-h891dp-xxhdpi")
class ItalianGroupsScreenshotTest : GroupsScreenshotCases() {
    override val lang = "it"
}
