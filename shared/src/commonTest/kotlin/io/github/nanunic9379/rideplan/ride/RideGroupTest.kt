package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.social.RideEvent
import io.github.nanunic9379.rideplan.social.RideGroups
import io.github.nanunic9379.rideplan.social.SocialStore
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The ride group secret in the QR and link (#197). */
class RideGroupTest {
    private val stops = listOf(
        Stop("Bar", LatLon(45.46, 9.19)),
        Stop("Pass", LatLon(46.53, 10.45)),
    )
    private val ride = Ride("Sunday", emptyList(), stops, Ride.Source.PLANNED, version = RideVersion("abc123", 2, "", 1_700_000_000_000))
    private val b64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

    private fun fields(link: String): List<String> = b64.decode(link.substringAfter('#')).decodeToString().split('\n')

    @Test
    fun randomKeys() {
        val a = RideGroupKey.random()
        val b = RideGroupKey.random()
        assertEquals(RideGroupKey.SIZE, a.secret.size)
        assertNotEquals(a, b)
        assertEquals(43, a.code.length)
        assertTrue(Regex("[0-9a-f]{8}").matches(a.id), a.id)
        assertTrue(Regex("[0-9A-F]{4}-[0-9A-F]{4}").matches(a.displayId), a.displayId)
        assertEquals(a, RideGroupKey.parse(a.code))
        // The secret never shows up in logs.
        assertFalse(a.code in a.toString())
        assertFalse(a.code in RideGroup("r", a.code).toString())
    }

    @Test
    fun idIsAStableHashPrefix() {
        val key = RideGroupKey.of(ByteArray(32) { it.toByte() })
        assertEquals(key.id, RideGroupKey.of(ByteArray(32) { it.toByte() }).id)
        assertNotEquals(key.id, RideGroupKey.of(ByteArray(32) { (it + 1).toByte() }).id)
    }

    @Test
    fun twoPhonesThatOpenedTheSameQrShareTheGroupId() {
        val organizer = RideGroupKey.random()
        val qr = RideLink.encode(ride, null, organizer)
        val phoneA = RideLink.decode(qr)
        val phoneB = RideImport.parse("Join us: $qr")
        assertEquals(organizer.id, phoneA.group?.id)
        assertEquals(phoneA.group?.id, phoneB.invite?.id)
        assertContentEquals(organizer.secret, phoneB.invite!!.secret)
        // The app link the web page hands over carries the same group.
        val app = "rideplan://r?d=" + qr.substringAfter('#')
        assertEquals(organizer.id, RideLink.decode(app).group?.id)
    }

    @Test
    fun linksWithoutAGroupStillDecode() {
        val plain = RideLink.encode(ride)
        val back = RideLink.decode(plain)
        assertNull(back.group)
        assertNull(back.ride.invite)
        assertEquals(stops, back.ride.stops)
    }

    @Test
    fun olderAppsReadTheSameFields() {
        val key = RideGroupKey.random()
        val plain = fields(RideLink.encode(ride))
        val grouped = fields(RideLink.encode(ride, null, key))
        // The fields an older app reads are untouched; the key is appended after them.
        assertEquals(plain, grouped.take(plain.size))
        assertEquals(RideLink.GROUP_FIELD + 1, grouped.size)
        assertEquals(key.code, grouped[RideLink.GROUP_FIELD])
        // Like the web page: the first six fields are there and start with version "1".
        assertEquals("1", grouped[0])
        assertTrue(grouped.size >= 6)
    }

    @Test
    fun newerFieldsAfterTheGroupAreIgnored() {
        val key = RideGroupKey.random()
        val text = (fields(RideLink.encode(ride, null, key)) + "future").joinToString("\n")
        val link = RideLink.PREFIX + Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(text.encodeToByteArray())
        assertEquals(key, RideLink.decode(link).group)
    }

    @Test
    fun aBrokenKeyIsNoGroup() {
        for (bad in listOf("short", "!!!!", b64.encode(ByteArray(31)), b64.encode(ByteArray(33)))) {
            val plain = fields(RideLink.encode(ride))
            val text = (plain + List(RideLink.GROUP_FIELD - plain.size) { "" } + bad).joinToString("\n")
            val link = RideLink.PREFIX + Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(text.encodeToByteArray())
            val back = RideLink.decode(link)
            assertNull(back.group, bad)
            assertEquals(stops, back.ride.stops)
        }
    }

    @Test
    fun theRideNeverCarriesTheKeyByItself() {
        val invited = ride.copy(invite = RideGroupKey.random())
        // Only an explicit "Ride together" puts the key in a link.
        assertEquals(RideLink.encode(ride), RideLink.encode(invited))
        assertNull(RideLink.decode(RideLink.encode(invited)).group)
    }

    @Test
    fun neverPublishedToNostr() {
        val key = RideGroupKey.random()
        val invited = ride.copy(invite = key)
        val draft = RideEvent.draft(SharePreview.of(invited, emptyList(), trimEnds = false), "abc123", null)
        val json = draft.toUnsignedJson(1_700_000_000)
        assertFalse(key.code in json)
        assertNull(RideEvent.parse(json).group)
        // Even an event someone built with a key inside: a group is never taken from a relay.
        val crafted = """{"kind":${RideEvent.KIND},"tags":[],"content":"${RideLink.encode(ride, null, key)}"}"""
        val parsed = RideEvent.parse(crafted)
        assertNull(parsed.group)
        assertNull(parsed.ride.invite)
    }

    @Test
    fun neverInTheBackup() {
        val key = RideGroupKey.random()
        val profile = ProfileStore({ null }, {}, now = { 1_700_000_000_000 })
        var social = ""
        val groups = RideGroups(SocialStore({ social.ifEmpty { null } }, { social = it }), now = { 1L })
        val received = RideLink.decode(RideLink.encode(ride, null, key)).ride
        var id = ""
        profile.update { d -> d.receive(received, profile.time()).also { id = it.second }.first }
        groups.join(id, key, "Nico")
        assertTrue(key.code in social)
        assertFalse(key.code in profile.backupText())
        assertNull(profile.data.rides.single().toRide().invite)
    }

    @Test
    fun joinAndLeave() {
        var file: String? = null
        val store = SocialStore({ file }, { file = it })
        val groups = RideGroups(store, now = { 42L })
        val key = RideGroupKey.random()
        assertNull(groups.groupFor("ride"))
        assertFalse(groups.isMember("ride", key))

        val joined = groups.join("ride", key, "  Nico  ")
        assertEquals("Nico", joined.nickname)
        assertTrue(groups.isMember("ride", key))
        val back = RideGroups(SocialStore({ file }, { file = it }), now = { 0L }).groupFor("ride")
        assertNotNull(back)
        assertEquals(key.id, back.id)
        assertContentEquals(key.secret, back.secret)
        assertEquals("Nico", back.nickname)
        assertEquals(42L, back.joinedAt)

        groups.leave("ride")
        assertNull(groups.groupFor("ride"))
        assertFalse(key.code in file.orEmpty())
    }

    @Test
    fun theOrganizerKeepsOneGroupPerRide() {
        val groups = RideGroups(SocialStore({ null }, {}), now = { 0L })
        val first = groups.createOrGet("ride", "Leader")
        val again = groups.createOrGet("ride", "Someone else")
        assertTrue(first.organizer)
        assertEquals(first.key, again.key)
        assertEquals("Leader", again.nickname)
        assertNotEquals(first.key, groups.createOrGet("other", "Leader").key)
        // Leaving a deleted ride's group.
        groups.keepOnly(setOf("other"))
        assertNull(groups.groupFor("ride"))
        assertNotNull(groups.groupFor("other"))
    }

    @Test
    fun theScreenAsksAndTheRideForgets() {
        val key = RideGroupKey.random()
        val state = RideScreenState()
        state.show(Result.success(RideLink.decode(RideLink.encode(ride, null, key)).ride))
        assertEquals(key, state.groupInvite)
        assertNull(state.ride?.invite)
        state.show(Result.success(ride))
        assertNull(state.groupInvite)
    }
}
