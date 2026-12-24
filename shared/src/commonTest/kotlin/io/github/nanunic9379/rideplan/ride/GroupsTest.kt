package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.social.RideGroups
import io.github.nanunic9379.rideplan.social.SocialData
import io.github.nanunic9379.rideplan.social.SocialStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Groups on their own, outside any ride (#835): the store, the migration, attach and detach, and the invite link. */
class GroupsTest {
    private fun groups(initial: SocialData = SocialData(), now: Long = 7L): Pair<RideGroups, SocialStore> {
        var file: String? = SocialStore.encode(initial)
        val store = SocialStore({ file }, { file = it })
        return RideGroups(store, now = { now }) to store
    }

    @Test
    fun aGroupExistsWithoutARide() {
        val (g, store) = groups()
        val made = g.create("  Sunday Crew  ", " Nico ")
        assertEquals("Sunday Crew", made.name)
        assertEquals("Nico", made.nickname)
        assertTrue(made.organizer)
        assertTrue(made.groupId.startsWith(RideGroup.GROUP_PREFIX))
        assertEquals(listOf(made.groupId), g.all().map { it.groupId })
        assertTrue(store.data.groupLinks.isEmpty(), "no ride is involved")
        assertNull(g.groupFor("any-ride"))
        assertNotEquals(made.groupId, g.create("Other", "Nico").groupId)
    }

    @Test
    fun theNameIsCutAndCleaned() {
        val (g, _) = groups()
        assertEquals(RideGroup.MAX_NAME, g.create("x".repeat(100), "n").name.length)
        assertEquals("ab", g.create("a\nb", "n").name.replace(" ", ""))
    }

    @Test
    fun attachAndDetachOnlyMoveTheLink() {
        val (g, _) = groups()
        val made = g.create("Crew", "Nico")
        g.attach("ride-1", made.groupId)
        g.attach("ride-2", made.groupId)
        assertEquals(made.key, g.groupFor("ride-1")?.key)
        assertEquals(setOf("ride-1", "ride-2"), g.ridesOf(made.groupId).toSet())
        g.detach("ride-1")
        assertNull(g.groupFor("ride-1"))
        assertNotNull(g.byId(made.groupId), "detaching never deletes the group")
        // A ride holds one group: attaching another replaces the link.
        val other = g.create("Other", "Nico")
        g.attach("ride-2", other.groupId)
        assertEquals(other.key, g.groupFor("ride-2")?.key)
        // An unknown group is never linked.
        g.attach("ride-3", "g-nothing")
        assertNull(g.groupFor("ride-3"))
    }

    @Test
    fun deletingARideKeepsItsGroup() {
        val (g, _) = groups()
        val made = g.create("Crew", "Nico")
        g.attach("gone", made.groupId)
        g.attach("kept", made.groupId)
        g.keepOnly(setOf("kept"))
        assertNull(g.groupFor("gone"))
        assertNotNull(g.groupFor("kept"))
        g.keepOnly(emptySet())
        assertNotNull(g.byId(made.groupId))
    }

    @Test
    fun leavingDeletesTheKeyAndDetachesEveryRide() {
        val (g, store) = groups()
        val made = g.create("Crew", "Nico")
        g.attach("a", made.groupId)
        g.noteMembers(made.groupId, listOf("Marco"))
        g.leaveGroup(made.groupId)
        assertNull(g.byId(made.groupId))
        assertNull(g.groupFor("a"))
        assertFalse(made.key in SocialStore.encode(store.data))
        assertTrue(store.data.groupMembers.isEmpty())
    }

    @Test
    fun joiningFromAnInviteSavesTheKeyAndReusesAGroupWithTheSameKey() {
        val (g, _) = groups()
        val key = RideGroupKey.random()
        assertFalse(g.isMember(key))
        val joined = g.joinStandalone(key, "Sunday Crew", " Marco ")
        assertEquals("Sunday Crew", joined.name)
        assertEquals("Marco", joined.nickname)
        assertFalse(joined.organizer)
        assertTrue(g.isMember(key))
        // The same invite again does not make a second group, and keeps the name already there.
        val again = g.joinStandalone(key, "Renamed by the sender", "Marco B")
        assertEquals(joined.groupId, again.groupId)
        assertEquals("Sunday Crew", again.name)
        assertEquals("Marco B", again.nickname)
        assertEquals(1, g.all().size)
    }

    @Test
    fun aRideLinkJoinReusesTheGroupHeldWithThatKey() {
        val (g, _) = groups()
        val key = RideGroupKey.random()
        val standalone = g.joinStandalone(key, "Crew", "Marco")
        val viaRide = g.join("ride", key, "Marco", name = "Stelvio")
        assertEquals(standalone.groupId, viaRide.groupId)
        assertEquals("Crew", viaRide.name)
        assertEquals(standalone.groupId, g.groupFor("ride")?.groupId)
        assertEquals(1, g.all().size)
    }

    @Test
    fun rideTogetherMakesAGroupNamedAfterTheRide() {
        val (g, _) = groups()
        val made = g.createOrGet("ride", "Nico", name = "Lake loop")
        assertEquals("Lake loop", made.name)
        assertEquals(made.groupId, g.groupFor("ride")?.groupId)
        assertEquals(made.key, g.createOrGet("ride", "Else", name = "Other").key)
        assertTrue(g.all().any { it.groupId == made.groupId }, "it also appears in Groups")
    }

    @Test
    fun renewalKeepsTheIdTheNameAndTheLinks() {
        val (g, _) = groups()
        val made = g.create("Crew", "Nico")
        g.attach("ride", made.groupId)
        val renewed = assertNotNull(g.renewGroup(made.groupId))
        assertEquals(made.groupId, renewed.groupId)
        assertEquals("Crew", renewed.name)
        assertNotEquals(made.key, renewed.key)
        assertEquals(renewed.key, g.groupFor("ride")?.key)
        // A member who only joined cannot make a new link.
        val joined = g.joinStandalone(RideGroupKey.random(), "Theirs", "Marco")
        assertNull(g.renewGroup(joined.groupId))
    }

    @Test
    fun theHubFindsAGroupByItsOwnIdOrByItsRide() {
        val (g, _) = groups()
        val made = g.create("Crew", "Nico")
        g.attach("ride", made.groupId)
        assertEquals(made.groupId, g.resolve(made.groupId)?.groupId)
        assertEquals(made.groupId, g.resolve("ride")?.groupId)
        assertNull(g.resolve("nothing"))
    }

    @Test
    fun showingGroupsOnTheMapIsLocalToEachGroup() {
        val (g, _) = groups()
        val a = g.create("A", "n")
        val b = g.create("B", "n")
        g.setOnMap(a.groupId, false)
        assertEquals(listOf(false, true), listOf(g.byId(a.groupId)!!.onMap, g.byId(b.groupId)!!.onMap))
    }

    @Test
    fun onlyNamesAreRememberedAndNeverMyOwn() {
        val (g, store) = groups()
        val made = g.create("Crew", "Nico")
        g.noteMembers(made.groupId, listOf("Marco", " Luca ", "Marco", "", "Nico"))
        assertEquals(listOf("Marco", "Luca"), g.membersSeen(made.groupId))
        g.noteMembers("g-unknown", listOf("Ghost"))
        assertNull(store.data.groupMembers["g-unknown"])
    }

    // --- Migration of the groups that lived inside a ride ---

    private val keyA = RideGroupKey.random()
    private val keyB = RideGroupKey.random()
    private fun legacy() = SocialData(
        groups = listOf(
            RideGroup("ride-a", keyA.code, "Nico", organizer = true, joinedAt = 5),
            RideGroup("ride-b", keyB.code, "Marco"),
        ),
    )

    @Test
    fun existingRideGroupsBecomeGroupsOnce() {
        val moved = legacy().migrateGroups { if (it == "ride-a") "Stelvio day trip" else null }
        assertTrue(moved.groupsMigrated)
        assertEquals(2, moved.groups.size)
        assertTrue(moved.groups.all { it.groupId.startsWith(RideGroup.GROUP_PREFIX) })
        val a = assertNotNull(moved.groupFor("ride-a"))
        assertEquals("Stelvio day trip", a.name)
        assertEquals(keyA.code, a.key)
        assertTrue(a.organizer)
        assertEquals("Nico", a.nickname)
        val b = assertNotNull(moved.groupFor("ride-b"))
        assertEquals("", b.name, "a ride without a name leaves the group unnamed")
        assertEquals(keyB.code, b.key)
        assertFalse(b.organizer)
    }

    @Test
    fun theMigrationIsIdempotent() {
        val once = legacy().migrateGroups { "name" }
        val twice = once.migrateGroups { "another" }
        assertEquals(once, twice)
        // Run on the file that was written, too.
        assertEquals(once, SocialStore.decode(SocialStore.encode(once)).migrateGroups { "again" })
    }

    @Test
    fun twoRidesWithTheSameKeyShareOneGroup() {
        val data = SocialData(groups = listOf(RideGroup("r1", keyA.code, "Nico", organizer = true), RideGroup("r2", keyA.code, "Nico")))
            .migrateGroups { "ride $it" }
        assertEquals(1, data.groups.size)
        assertEquals(data.groupFor("r1")?.groupId, data.groupFor("r2")?.groupId)
        assertTrue(data.groups.single().organizer)
    }

    @Test
    fun aFreshInstallMigratesToNothing() {
        val data = SocialData().migrateGroups()
        assertTrue(data.groupsMigrated)
        assertTrue(data.groups.isEmpty())
    }

    @Test
    fun migrateLegacyTellsWhetherThereWasAnythingToMove() {
        val (g, store) = groups(legacy())
        // Before the move the hub still finds a group by its ride's id.
        assertEquals(keyA.code, g.resolve("ride-a")?.key)
        assertTrue(g.migrateLegacy { null })
        assertTrue(store.data.groupsMigrated)
        assertFalse(g.migrateLegacy { null }, "second run: nothing to move")
        assertEquals(keyA.code, g.groupFor("ride-a")?.key)
        val (fresh, _) = groups()
        assertFalse(fresh.migrateLegacy { null })
    }

    @Test
    fun anOldFileWithoutTheNewFieldsStillLoads() {
        val old = """{"groups":[{"savedId":"ride-a","key":"${keyA.code}","nickname":"Nico","organizer":true,"joinedAt":5}]}"""
        val data = SocialStore.decode(old)
        assertEquals(1, data.groups.size)
        assertFalse(data.groupsMigrated)
        assertTrue(data.groupLinks.isEmpty())
        assertEquals("", data.groups.single().name)
        assertTrue(data.groups.single().onMap)
    }

    // --- The invite link of a group without a ride ---

    @Test
    fun theInviteRoundTripsWithoutARide() {
        val key = RideGroupKey.random()
        val link = GroupLink.encode("Sunday Crew", key)
        assertTrue(link.startsWith("https://nanunic9379.github.io/RidePlan/group/#"))
        assertTrue(GroupLink.isLink(link))
        val back = assertNotNull(GroupLink.parse(link))
        assertEquals("Sunday Crew", back.name)
        assertEquals(key, back.key)
        assertEquals(6 + 1, GroupLink.shortCode(key).length)
        assertFalse(key.code in back.toString(), "never the secret in a log")
    }

    @Test
    fun theInviteIsFoundInsideAMessageAndSurvivesAnEncodedHash() {
        val key = RideGroupKey.random()
        val link = GroupLink.encode("Crew ☀", key)
        assertEquals("Crew ☀", GroupLink.parse("Join us!\n$link\nsee you").also { assertNotNull(it) }?.name)
        assertEquals(key, GroupLink.parse(link.replace("#", "%23"))?.key)
        assertEquals(key, GroupLink.parse(link.replace("https", "HTTPS").replace("nanunic9379", "NanuNic9379"))?.key)
    }

    @Test
    fun bothFormsOfTheInviteAreRead() {
        val key = RideGroupKey.random()
        val web = GroupLink.encode("Crew", key)
        val app = web.replace(GroupLink.PREFIX, GroupLink.APP_PREFIX)
        assertTrue(app.startsWith("rideplan://group#"))
        assertEquals(key, GroupLink.parse(app)?.key)
        assertEquals("Crew", GroupLink.parse(app)?.name)
        assertEquals(GroupLink.parse(web)?.key, GroupLink.parse(app)?.key)
        assertEquals(key, GroupLink.parse(app.replace("rideplan", "RidePlan"))?.key)
        assertEquals(key, GroupLink.parse(web.replace("/group/#", "/group#"))?.key)
        assertNull(GroupLink.parse("https://nanunic9379.github.io/RidePlan/follow/#" + web.substringAfter("#")))
    }

    @Test
    fun theIntentLinkFormOfTheWebPageIsRead() {
        // The page's intent:// URL (#388) reaches the app as rideplan://group?d=<payload>.
        val key = RideGroupKey.random()
        val payload = GroupLink.encode("Crew", key).substringAfter("#")
        assertEquals(key, GroupLink.parse("rideplan://group?d=$payload")?.key)
        assertEquals(key, GroupLink.parse("RidePlan://group/?d=$payload")?.key)
        assertNull(GroupLink.parse("rideplan://group?d="))
    }

    @Test
    fun damagedOrForeignLinksAreNotInvites() {
        assertNull(GroupLink.parse("rideplan://group#"))
        assertNull(GroupLink.parse("rideplan://group#!!!"))
        assertNull(GroupLink.parse("rideplan://group#AAAA"))
        assertNull(GroupLink.parse("https://example.com/#abc"))
        assertNull(GroupLink.parse(""))
        // A ride link is not a group invite, and the other way round.
        val ride = Ride("r", emptyList(), listOf(Stop("a", LatLon(45.0, 9.0)), Stop("b", LatLon(45.1, 9.1))), Ride.Source.RIDEPLAN_LINK)
        val rideLink = RideLink.encode(ride)
        assertFalse(GroupLink.isLink(rideLink))
        assertFalse(RideLink.isLink(GroupLink.encode("Crew", RideGroupKey.random())))
        // A key of the wrong size.
        val short = "rideplan://group#" + kotlin.io.encoding.Base64.UrlSafe.withPadding(kotlin.io.encoding.Base64.PaddingOption.ABSENT).encode("g1\nCrew\nabc".encodeToByteArray())
        assertNull(GroupLink.parse(short))
    }
}
