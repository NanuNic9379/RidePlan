package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.profile.Profile
import io.github.nanunic9379.rideplan.profile.RideExport
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.SavedRide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Created by and Received from (#847): the link and GPX round trips, the switch, old payloads and duplicates. */
class RideOriginTest {
    private val key = "7e7e9c42a91bfef19fa929e5fda1b72e0ebc1a4c1141673e2794234d86addf4e"
    private val marco = RiderRef("Marco", key)
    private val giulia = RiderRef("Giulia")
    private val stops = listOf(Stop("A", LatLon(40.0, 16.0)), Stop("B", LatLon(40.5, 16.5)))

    private fun planned(creator: RiderRef? = null, from: RiderRef? = null, source: Ride.Source = Ride.Source.PLANNED) =
        Ride("Stelvio", emptyList(), stops, source, creator = creator, receivedFrom = from)

    @Test
    fun linkRoundTripKeepsCreatorAndSender() {
        val back = RideLink.decode(RideLink.encode(planned(creator = marco, from = giulia))).ride
        assertEquals(marco, back.creator)
        assertEquals(giulia, back.receivedFrom)
        assertEquals(stops, back.stops)
    }

    @Test
    fun linkWithoutTheFieldsImportsAsUnknown() {
        val back = RideLink.decode(RideLink.encode(planned())).ride
        assertNull(back.creator)
        assertNull(back.receivedFrom)
        assertEquals(RideCredit.Unknown, RideDetails.of(back, 0).createdBy)
        assertEquals(RideCredit.Unknown, RideDetails.of(back, 0).receivedFrom)
    }

    @Test
    fun oldLinkWithOnlyTheOlderFieldsStillImports() {
        // A link written before #847 stops at the variants field: nothing after it is needed.
        val link = RideLink.encode(planned(creator = marco, from = giulia))
        val fields = decodeFields(link)
        val old = RideLink.PREFIX + encodeFields(fields.take(RideLink.CREATOR_FIELD))
        val back = RideLink.decode(old).ride
        assertEquals(stops, back.stops)
        assertNull(back.creator)
    }

    @Test
    fun anOlderAppIgnoringTheFieldsStillReadsTheRide() {
        // Older apps read by position and ignore the tail: the fields before it do not move.
        val fields = decodeFields(RideLink.encode(planned(creator = marco)))
        assertEquals("Stelvio", fields[1])
        assertEquals(RideLink.CREATOR_FIELD + 1, fields.size)
    }

    @Test
    fun brokenOrHostileFieldsAreDropped() {
        val sub = "\u001e"
        assertNull(RideLink.parseRider(""))
        assertNull(RideLink.parseRider(sub + "not-a-key"))
        assertEquals(RiderRef("Ann", null), RideLink.parseRider("Ann" + sub + "zz"))
        assertEquals(RiderRef.MAX_NICKNAME, RideLink.parseRider("x".repeat(500))!!.nickname.length)
        assertEquals(RiderRef("Bob", key), RideLink.parseRider("Bob" + sub + key.uppercase()))
    }

    @Test
    fun nothingButNicknameAndKeyIsInTheLink() {
        val fields = decodeFields(RideLink.encode(planned(creator = marco, from = giulia)))
        // Only the two riders' references were added, each a nickname and a key.
        assertEquals("Marco\u001e$key", fields[RideLink.CREATOR_FIELD])
        assertEquals("Giulia", fields[RideLink.SENDER_RIDER_FIELD])
        assertEquals(RideLink.SENDER_RIDER_FIELD + 1, fields.size)
    }

    @Test
    fun identityStampsOwnRideAsCreatorAndSender() {
        val me = ShareIdentity(marco, share = true)
        val out = me.stamp(planned())
        assertEquals(marco, out.creator)
        assertEquals(marco, out.receivedFrom)
        val back = RideLink.decode(RideLink.encode(out)).ride
        assertEquals(marco, back.creator)
        assertEquals(marco, back.receivedFrom)
    }

    @Test
    fun switchOffSendsMeAsUnknown() {
        val me = ShareIdentity(marco, share = false)
        val out = me.stamp(planned())
        assertNull(out.creator)
        assertNull(out.receivedFrom)
        val back = RideLink.decode(RideLink.encode(out)).ride
        assertNull(back.creator)
        assertNull(back.receivedFrom)
    }

    @Test
    fun forwardingKeepsTheCreatorAndReplacesTheSender() {
        val giuliaKey = RiderRef("Giulia", "a".repeat(64))
        val me = ShareIdentity(giuliaKey, share = true)
        val received = planned(creator = marco, from = RiderRef("Luca"), source = Ride.Source.RIDEPLAN_LINK)
        val out = me.stamp(received)
        assertEquals(marco, out.creator)
        assertEquals(giuliaKey, out.receivedFrom)
        // With the switch off somebody else's creator still goes on; only this rider is hidden.
        val off = ShareIdentity(giuliaKey, share = false).stamp(received)
        assertEquals(marco, off.creator)
        assertNull(off.receivedFrom)
    }

    @Test
    fun myOwnNameComesBackAsUnknownWhenTheSwitchIsOff() {
        val received = planned(creator = marco, from = giulia, source = Ride.Source.RIDEPLAN_LINK)
        assertNull(ShareIdentity(marco, share = false).stamp(received).creator)
        assertEquals(marco, ShareIdentity(marco, share = true).stamp(received).creator)
    }

    @Test
    fun myKeylessNameIsDroppedWhenTheSwitchIsOffEvenWithAKeyNow() {
        val stampedBeforeTheKey = planned(creator = RiderRef("Marco"), from = giulia, source = Ride.Source.RIDEPLAN_LINK)
        assertNull(ShareIdentity(marco, share = false).stamp(stampedBeforeTheKey).creator)
        assertEquals(RiderRef("Marco"), ShareIdentity(marco, share = true).stamp(stampedBeforeTheKey).creator)
    }

    @Test
    fun aRideNotPlannedHereIsNotStampedAsMine() {
        val gpx = planned(source = Ride.Source.GPX)
        assertNull(ShareIdentity(marco).stamp(gpx).creator)
    }

    @Test
    fun gpxRoundTripKeepsCreatorAndSender() {
        val xml = GpxExport.write(planned(creator = marco, from = giulia), "x")
        val back = RideImport.parse(xml)
        assertEquals(marco, back.creator)
        assertEquals(giulia, back.receivedFrom)
        val plain = RideImport.parse(GpxExport.write(planned(), "x"))
        assertNull(plain.creator)
        assertNull(plain.receivedFrom)
    }

    @Test
    fun savedRideKeepsAndDuplicatesTheOrigin() {
        val ride = planned(creator = marco, from = giulia, source = Ride.Source.RIDEPLAN_LINK)
        val saved = SavedRide.from(ride, "id1", 1L)
        assertEquals(marco, saved.creator)
        assertEquals(giulia, saved.toRide().receivedFrom)
        val copy = saved.duplicate("id2", "Copy", 2L)
        assertEquals(marco, copy.creator)
        assertEquals(giulia, copy.receivedFrom)
        // Saving an edited copy that lost the fields keeps them.
        val data = ProfileData(profile = Profile("p", createdAt = 0), rides = listOf(saved))
        val (after, _) = data.save(saved.toRide().copy(creator = null, receivedFrom = null, name = "Renamed"), "id1", 3L)
        assertEquals(marco, after.rides.single().creator)
    }

    @Test
    fun savedRideWithoutTheFieldsStillLoads() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val saved = SavedRide.from(planned(), "id1", 1L)
        val text = json.encodeToString(SavedRide.serializer(), saved)
        assertFalse("\"creator\"" in text && "Marco" in text)
        val old = text.replace(Regex(""","creator":null"""), "").replace(Regex(""","receivedFrom":null"""), "")
        assertNull(json.decodeFromString(SavedRide.serializer(), old).creator)
    }

    @Test
    fun detailsRowsFollowWhoMadeTheRide() {
        val own = RideDetails.of(planned(), 2)
        assertEquals(RideCredit.You, own.createdBy)
        assertNull(own.receivedFrom)
        assertEquals(2, own.timesRidden)
        // A received ride's creator is never "You", even when it names this rider.
        val got = RideDetails.of(planned(creator = marco, from = giulia, source = Ride.Source.RIDEPLAN_LINK), 0)
        assertEquals(RideCredit.Rider(marco), got.createdBy)
        assertEquals(RideCredit.Rider(giulia), got.receivedFrom)
        val gpx = RideDetails.of(planned(source = Ride.Source.GPX), 0)
        assertEquals(RideCredit.Unknown, gpx.createdBy)
        assertNull(gpx.receivedFrom)
        assertEquals(RideCredit.Unknown, RideDetails.of(planned(source = Ride.Source.RIDEPLAN_LINK), 0).receivedFrom)
    }

    @Test
    fun aNicknameAloneNeverMakesMeTheCreator() {
        val me = ShareIdentity(RiderRef("Marco"), share = false)
        assertFalse(me.isMe(RiderRef("Marco")))
        // Planned here with the switch off: unknown, not the nickname.
        assertNull(me.stamp(planned()).creator)
        assertEquals(RiderRef("Marco"), ShareIdentity(RiderRef("Marco"), share = true).stamp(planned()).creator)
    }

    @Test
    fun switchOffWithStoredOriginSendsNothingInGpxOrLink() {
        val stored = planned(creator = marco, from = giulia, source = Ride.Source.RIDEPLAN_LINK)
        val off = ShareIdentity(marco, share = false)
        val out = stored.stampedFor(off)
        assertNull(out.receivedFrom)
        assertNull(out.creator)
        assertFalse("rideplan:origin" in GpxExport.write(out, "x").replace("xmlns:rideplan", ""))
        assertNull(RideLink.decode(RideLink.encode(out)).ride.receivedFrom)
        // No identity at all (an export that cannot stamp): nothing goes out.
        val none = stored.stampedFor(null)
        assertNull(none.creator)
        assertNull(none.receivedFrom)
        val zone = emptyList<PrivateZone>()
        val savedRide = SavedRide.from(stored, "r1", 1L)
        val files = RideExport.files(listOf(savedRide), zone, null) { "x" }
        assertFalse(files.single().second.contains("Giulia"))
        assertFalse(files.single().second.contains("Marco"))
    }

    @Test
    fun newerVersionOfMyOwnRideStaysMine() {
        val v1 = planned().copy(version = RideVersion("rid", 1, "", 1000L))
        val saved = SavedRide.from(v1, "id1", 1L)
        assertTrue(saved.isOwn)
        val data = ProfileData(profile = Profile("p", createdAt = 0), rides = listOf(saved))
        val newer = planned(from = giulia, source = Ride.Source.RIDEPLAN_LINK)
            .copy(version = RideVersion("rid", 2, "", 2000L), stops = stops + Stop("C", LatLon(41.0, 17.0)))
        val (after, _) = data.receive(newer, 3000L)
        val now = after.rides.single()
        assertTrue(now.isOwn)
        assertEquals(giulia, now.receivedFrom)
        assertEquals(RideCredit.You, RideDetails.of(now.toRide(), 0).createdBy)
    }

    @Test
    fun nicknamesAreCleaned() {
        assertEquals("Marco", RiderRef.cleanNickname("\u202EMarco\u200B\u2066\uFEFF"))
        assertEquals("a b", RiderRef.cleanNickname("a \u2028\u2029 \n b"))
        assertEquals("ab", RiderRef.cleanNickname("a\uD800b"))
        val emoji = "\uD83C\uDFCD"
        assertEquals(RiderRef.MAX_NICKNAME, RiderRef.cleanNickname(emoji.repeat(100)).let { it.length / 2 })
        assertEquals("x", RiderRef.cleanNickname("   x   "))
    }

    @Test
    fun identityFollowsTheProfileNicknameAndTheSwitch() {
        val data = ProfileData(profile = Profile("p", name = " Marco ", createdAt = 0), settings = AppSettings(shareNickname = false))
        val id = data.shareIdentity(key)
        assertEquals(marco, id.me)
        assertFalse(id.share)
        assertNull(id.sent)
        assertNull(ProfileData(profile = Profile("p", createdAt = 0)).shareIdentity(null).me)
        assertTrue(AppSettings().shareNickname)
    }

    @Test
    fun fingerprintIsShort() {
        val f = marco.fingerprint!!
        assertTrue(f.startsWith("npub1") && f.length <= 14, f)
        assertNull(giulia.fingerprint)
    }

    private fun decodeFields(link: String): List<String> =
        kotlin.io.encoding.Base64.UrlSafe.withPadding(kotlin.io.encoding.Base64.PaddingOption.ABSENT_OPTIONAL)
            .decode(link.substringAfter('#')).decodeToString().split('\n')

    @Test
    fun switchOffDropsAStoredCreatorThatIsMeEvenWithNostrOff() {
        // Nostr is off: the shared identity has no key, but the stored key still recognises this rider.
        val off = ShareIdentity(RiderRef("Marco"), share = false, storedKey = key)
        val received = planned(creator = marco, source = Ride.Source.RIDEPLAN_LINK)
        assertNull(off.stamp(received).creator)
        assertEquals(giulia, off.stamp(planned(creator = giulia, source = Ride.Source.RIDEPLAN_LINK)).creator)
        // No key anywhere: the same profile nickname identifies this rider.
        val noKey = ShareIdentity(RiderRef("Giulia"), share = false)
        assertNull(noKey.stamp(planned(creator = giulia, source = Ride.Source.RIDEPLAN_LINK)).creator)
        assertEquals(marco, noKey.stamp(planned(creator = marco, source = Ride.Source.RIDEPLAN_LINK)).creator)
    }

    @Test
    fun aDayOfAnOwnRideKeepsTheCreator() {
        val own = Ride("Stelvio", emptyList(), stops, Ride.Source.GPX, madeHere = true)
        val day = Stage(1, 0.0, 10.0, 600.0, emptyList(), stops, 0, 1, false).toRide(own, "Day 1")
        assertTrue(day.isOwn)
    }

    @Test
    fun cleanNicknameDropsSupplementaryFormatCharacters() {
        // U+E0041 and U+E0001 (tag characters), as surrogate pairs.
        assertEquals("Marco", RiderRef.cleanNickname("Mar\uDB40\uDC41\uDB40\uDC01co"))
        assertEquals("a\uD83D\uDE00b", RiderRef.cleanNickname("a\uD83D\uDE00b"))
        assertEquals("ab", RiderRef.cleanNickname("a\uD82F\uDCA0b"))
    }

    private fun encodeFields(fields: List<String>): String =
        kotlin.io.encoding.Base64.UrlSafe.withPadding(kotlin.io.encoding.Base64.PaddingOption.ABSENT)
            .encode(fields.joinToString("\n").encodeToByteArray())
}
