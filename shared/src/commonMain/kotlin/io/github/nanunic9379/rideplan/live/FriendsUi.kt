package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.nav.NavWarning
import io.github.nanunic9379.rideplan.nav.NavWarningSlot
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import org.maplibre.compose.expressions.dsl.has
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.sources.GeoJsonOptions
import org.maplibre.spatialk.geojson.Point
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.nav.RouteLine
import io.github.nanunic9379.rideplan.nav.distanceText
import io.github.nanunic9379.rideplan.nav.spokenText
import io.github.nanunic9379.rideplan.personal.LocalUnits
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.close
import io.github.nanunic9379.rideplan.resources.friend_age_hours
import io.github.nanunic9379.rideplan.resources.friend_age_min
import io.github.nanunic9379.rideplan.resources.friend_age_now
import io.github.nanunic9379.rideplan.resources.friend_ahead
import io.github.nanunic9379.rideplan.resources.friend_approximate
import io.github.nanunic9379.rideplan.resources.friend_away
import io.github.nanunic9379.rideplan.resources.friend_behind
import io.github.nanunic9379.rideplan.resources.friend_no_signal
import io.github.nanunic9379.rideplan.resources.friend_show
import io.github.nanunic9379.rideplan.resources.friend_speed_cruise
import io.github.nanunic9379.rideplan.resources.friend_speed_now
import io.github.nanunic9379.rideplan.resources.friend_stopped
import io.github.nanunic9379.rideplan.resources.friend_warning_behind
import io.github.nanunic9379.rideplan.resources.friend_warning_started
import io.github.nanunic9379.rideplan.resources.friend_warning_stopped
import io.github.nanunic9379.rideplan.resources.friend_warning_you_behind
import io.github.nanunic9379.rideplan.resources.friends_map_toggle
import io.github.nanunic9379.rideplan.resources.friends_map_toggle_desc
import io.github.nanunic9379.rideplan.resources.poi_off
import io.github.nanunic9379.rideplan.resources.poi_on
import io.github.nanunic9379.rideplan.ride.EMPTY_FEATURES
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.CapFontScale
import io.github.nanunic9379.rideplan.ui.Motion
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.maplibre.compose.interaction.ClickEvent
import org.maplibre.spatialk.geojson.Geometry
import org.maplibre.spatialk.geojson.Feature
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.maplibre.compose.expressions.dsl.asString
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.convertToColor
import org.maplibre.compose.expressions.dsl.image
import androidx.compose.ui.unit.DpSize
import org.maplibre.compose.expressions.dsl.eq
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.expressions.dsl.format
import org.maplibre.compose.expressions.dsl.span
import org.maplibre.compose.expressions.value.SymbolAnchor
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.FillLayer
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.GeoJsonSource
import org.maplibre.compose.sources.rememberGeoJsonSource
import kotlin.time.Clock

/** Friends' markers: a colour of their own, unlike the rider (blue), the route (orange) and the stops (white). */
internal val FriendColor = Color(0xFF7B1FA2)
private val FriendInk = Color(0xFF1C1B26)

/**
 * The friends of one navigation (#200), for the screen: the list, and the warnings still on screen.
 * Fed by [rememberLiveFriends].
 */
@Stable
class LiveFriends internal constructor(config: FriendsConfig) {
    internal val state = FriendsState(config)
    var friends by mutableStateOf<List<FriendView>>(emptyList())
        internal set
    /** The group's organiser made a new link: this phone's copy no longer reaches the group. */
    var renewed by mutableStateOf(false)
        internal set
    /** Nobody has been heard for [QUIET_AFTER_MS] since the group was opened. */
    var quiet by mutableStateOf(false)
        internal set
    /** Warnings on screen, the newest last; each goes away by itself or with a tap. */
    val warnings = mutableStateListOf<FriendWarning>()

    fun dismiss(warning: FriendWarning) {
        warnings.remove(warning)
    }

    internal fun show(new: List<FriendWarning>) {
        warnings += new
        while (warnings.size > MAX_WARNINGS) warnings.removeAt(0)
    }

    private companion object {
        const val MAX_WARNINGS = 3
    }
}

/**
 * Collects [feed] for [ride] (saved as [savedId]) and refreshes the friends every few seconds (their age changes even
 * when nothing arrives). [me], [myAlongM] and [route]: read at each refresh. [warnings]: whether
 * new warnings are shown (#200); [onWarning]: called once for each warning shown, e.g. to say it.
 * Null [feed]: no friends, nothing collected.
 * [groupKey]: the id of the group [savedId] is linked to now. The feed resolves the group once, when collection starts, so
 * a ride linked to another group (#975) must restart the collection: it is part of the keys, nothing else reads it.
 */
@Composable
fun rememberLiveFriends(
    feed: FriendsFeed?,
    ride: Ride?,
    savedId: String?,
    me: LatLon?,
    myAlongM: Double?,
    route: RouteLine?,
    config: FriendsConfig = FriendsConfig(),
    warnings: GroupWarningPrefs = GroupWarningPrefs(),
    onWarning: suspend (FriendWarning) -> Unit = {},
    groupKey: String? = null,
): LiveFriends? {
    if (feed == null || ride == null) return null
    val live = remember(feed, ride, savedId, groupKey) { LiveFriends(config) }
    val current by rememberUpdatedState(Triple(me, myAlongM, route))
    val warn by rememberUpdatedState(onWarning)
    val prefs by rememberUpdatedState(warnings)
    val arrived = remember(live) { Channel<Unit>(Channel.CONFLATED) }
    LaunchedEffect(live) {
        feed.positions(ride, savedId).collect {
            live.state.receive(it)
            arrived.trySend(Unit)
        }
    }
    LaunchedEffect(live) {
        feed.renewed(ride, savedId).collect { live.renewed = it }
    }
    LaunchedEffect(live) {
        feed.pictures(ride, savedId).collect {
            live.state.pictures(it)
            arrived.trySend(Unit)
        }
    }
    LaunchedEffect(live) {
        val openedAt = Clock.System.now().toEpochMilliseconds()
        while (true) {
            val (p, along, line) = current
            val snapshot = live.state.update(p, along, line, Clock.System.now().toEpochMilliseconds())
            live.friends = snapshot.friends
            live.quiet = snapshot.friends.isEmpty() && Clock.System.now().toEpochMilliseconds() - openedAt >= QUIET_AFTER_MS
            // Computed even when off, so turning them on does not bring back old ones.
            val shown = prefs.toShow(snapshot.warnings)
            if (shown.isNotEmpty()) {
                live.show(shown)
                shown.forEach { warn(it) }
            }
            // The next refresh: on the next position received, or in a few seconds.
            withTimeoutOrNull(REFRESH_MS) { arrived.receive() }
        }
    }
    return live
}

private const val REFRESH_MS = 5_000L
/** With nobody heard for this long the group menu says so, and that the link may have been renewed. */
internal const val QUIET_AFTER_MS = 10 * 60_000L
/** How often a gliding marker is redrawn: the map source is rebuilt each time, so not every frame. */
private const val GLIDE_STEP_MS = 100L

/**
 * [friends] with their markers gliding between fixes (#622, see [FriendGlides]). Redraws only
 * while a glide runs; nothing moves when [animate] is false.
 */
@Composable
private fun rememberGlidingFriends(friends: List<FriendView>, animate: Boolean): List<FriendView> {
    val glides = remember { FriendGlides() }
    var shown by remember { mutableStateOf(friends) }
    LaunchedEffect(friends, animate) {
        var now = Clock.System.now().toEpochMilliseconds()
        glides.observe(friends, now, animate)
        shown = glides.apply(friends, now)
        while (glides.active(now)) {
            delay(GLIDE_STEP_MS)
            now = Clock.System.now().toEpochMilliseconds()
            shown = glides.apply(friends, now)
        }
    }
    return shown
}
/** A warning stays on screen this long unless tapped away. */
private const val WARNING_SHOWN_MS = 20_000L

/** "just now", "2 min ago", "1 h ago". */
@Composable
fun friendAgeText(ageMs: Long): String {
    val minutes = ageMinutes(ageMs)
    return when {
        minutes < 1 -> stringResource(Res.string.friend_age_now)
        minutes < 60 -> stringResource(Res.string.friend_age_min, minutes.toInt())
        else -> stringResource(Res.string.friend_age_hours, (minutes / 60).toInt())
    }
}

/** "1.2 km ahead", "800 m behind", or the straight distance when the route cannot tell. */
@Composable
fun friendDistanceText(f: FriendView): String? {
    val gap = f.gapM
    return when {
        gap != null && gap >= 0 -> stringResource(Res.string.friend_ahead, distanceText(gap))
        gap != null -> stringResource(Res.string.friend_behind, distanceText(-gap))
        f.straightM != null -> stringResource(Res.string.friend_away, distanceText(f.straightM))
        else -> null
    }
}

/**
 * Hand-made GeoJSON: one point per friend, with the initials (none when a picture covers the
 * disc), the colour, the id, the label and whether it is stale.
 */
internal fun friendsJson(friends: List<FriendView>, label: (FriendView) -> String): String {
    if (friends.isEmpty()) return EMPTY_FEATURES
    return friends.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { f ->
        val initials = if (f.picture != null) "" else f.initial
        val props = """"i":${JsonPrimitive(initials)},"c":"${riderColor(f.colorSeed ?: f.nickname).hex()}","k":${JsonPrimitive(f.id)},""" +
            """"l":${JsonPrimitive(label(f))},"s":"${if (f.stale) "1" else "0"}""""
        """{"type":"Feature","properties":{$props},"geometry":{"type":"Point","coordinates":[${f.point.lon},${f.point.lat}]}}"""
    }
}

/**
 * Friends on the map (#200): a disc of their colour with their initials, or their picture when
 * they share one, and the nickname under it. Without
 * news for a while the marker fades and its label also says how old it is, so the colour is
 * never the only sign. [detailed] (the ride map): the label always says the last update and the
 * distance from you, see [friendMarkerLabel]. Drawn above the route and the stops. [onTap] (#863): a tap on a
 * marker or an area gets that member's id; null leaves the markers without taps.
 */
@Composable
fun FriendMarkerLayers(
    positions: List<FriendView>,
    detailed: Boolean = false,
    glide: Boolean = true,
    /** The ride map's and the explore map's setting (#861): close riders merge into one bubble with their count. */
    cluster: Boolean = false,
    /** The point of a tapped bubble: the caller zooms in on it. */
    onClusterTap: (LatLon) -> Unit = {},
    onTap: ((String) -> Unit)? = null,
) {
    val friends = rememberGlidingFriends(positions, animate = glide && !Motion.reduced)
    val approximateText = stringResource(Res.string.friend_approximate)
    val labels = friends.associate { f ->
        f.id to friendMarkerLabel(f, detailed, friendAgeText(f.ageMs), if (detailed) friendDistanceText(f) else null, approximateText)
    }
    // Only the area (#617): a dashed circle and a label instead of a marker, so no exact point is implied.
    val (areas, exact) = friends.partition { it.approximate }
    val json = remember(exact, labels) { friendsJson(exact) { labels[it.id] ?: it.nickname } }
    val source = if (cluster) rememberGeoJsonSource(GeoJsonData.JsonString(json), FriendClusterOptions) else rememberGeoJsonSource(GeoJsonData.JsonString(json))
    FriendLayers("friends-fresh", source, stale = false, opacity = 1f, onTap)
    FriendLayers("friends-stale", source, stale = true, opacity = 0.45f, onTap)
    if (cluster) FriendClusterLayers(source, onClusterTap)
    val areaSource = rememberGeoJsonSource(GeoJsonData.JsonString(remember(areas) { friendAreasJson(areas) }))
    val areaLabels = rememberGeoJsonSource(GeoJsonData.JsonString(remember(areas, labels) { friendsJson(areas) { labels[it.id] ?: it.nickname } }))
    FriendAreaLayers(areaSource, areaLabels, onTap)
    // One small layer per friend with a picture: a handful of riders at most.
    exact.filter { it.picture != null }.forEach { f -> key(f.id) { FriendPictureLayer(f, source, onTap) } }
}

/**
 * Riders closer than a few dozen pixels merge into one bubble (#861): otherwise their discs and
 * names are drawn over each other and one of them looks missing. Above this zoom they are apart anyway.
 */
private val FriendClusterOptions = GeoJsonOptions {
    cluster = true
    clusterRadius = 60
    clusterMaxZoom = FRIEND_CLUSTER_MAX_ZOOM
}

/** Above this zoom riders are never merged; a tap on a bubble zooms in past it, see [friendClusterTapZoom]. */
const val FRIEND_CLUSTER_MAX_ZOOM = 17

/** The zoom a tap on a rider bubble goes to: closer, and always past the zoom where bubbles end. */
fun friendClusterTapZoom(current: Double): Double = (current + 2.5).coerceAtLeast(FRIEND_CLUSTER_MAX_ZOOM + 0.5).coerceAtMost(18.5)

/** The bubble with the count, in the style of the fuel bubbles; the riders' own layers skip it (it has no colour or stale flag). */
@Composable
private fun FriendClusterLayers(source: GeoJsonSource, onTap: (LatLon) -> Unit) {
    val isCluster = feature.has("point_count")
    CircleLayer(
        id = "friends-clusters",
        source = source,
        filter = isCluster,
        color = const(FriendInk),
        radius = const(15.dp),
        strokeColor = const(Color.White),
        strokeWidth = const(2.5.dp),
        onClick = { features ->
            val p = (features.firstOrNull()?.geometry as? Point)?.coordinates
            if (p == null) ClickResult.Pass else { onTap(LatLon(p.latitude, p.longitude)); ClickResult.Consume }
        },
    )
    SymbolLayer(
        id = "friends-cluster-counts",
        source = source,
        filter = isCluster,
        textField = format(span(feature["point_count_abbreviated"].asString())),
        textFont = const(listOf("Noto Sans Regular")),
        textSize = const(12.sp),
        textColor = const(Color.White),
        textAllowOverlap = const(true),
        textIgnorePlacement = const(true),
    )
}

/** GeoJSON of the dashed circles of the members who share only the area (#617): a polygon each, with its colour. */
internal fun friendAreasJson(areas: List<FriendView>): String {
    if (areas.isEmpty()) return EMPTY_FEATURES
    return areas.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { f ->
        val ring = RoomSharePolicy.circleRing(f.point.lat, f.point.lon).joinToString(",", "[", "]") { (lon, lat) -> "[$lon,$lat]" }
        """{"type":"Feature","properties":{"c":"${riderColor(f.colorSeed ?: f.nickname).hex()}","k":${JsonPrimitive(f.id)},"s":"${if (f.stale) "1" else "0"}"},""" +
            """"geometry":{"type":"Polygon","coordinates":[$ring]}}"""
    }
}

@Composable
private fun FriendAreaLayers(areas: GeoJsonSource, labels: GeoJsonSource, onTap: ((String) -> Unit)?) {
    FillLayer(
        id = "friends-area-fill",
        source = areas,
        color = feature["c"].convertToColor(),
        opacity = const(0.18f),
        onClick = friendClick(onTap),
    )
    LineLayer(
        id = "friends-area-line",
        source = areas,
        color = feature["c"].convertToColor(),
        dasharray = const(listOf<Number>(2, 2)),
        width = const(2.dp),
    )
    SymbolLayer(
        id = "friends-area-label",
        source = labels,
        textField = format(span(feature["l"].asString())),
        textFont = const(listOf("Noto Sans Regular")),
        textSize = const(13.sp),
        textColor = const(FriendInk),
        textHaloColor = const(Color.White),
        textHaloWidth = const(2.dp),
        textAllowOverlap = const(true),
        textIgnorePlacement = const(true),
    )
}

@Composable
private fun FriendPictureLayer(f: FriendView, source: GeoJsonSource, onTap: ((String) -> Unit)?) {
    val bitmap = rememberPictureBitmap(f.picture) ?: return
    val painter = remember(bitmap) { RoundPicturePainter(bitmap) }
    SymbolLayer(
        id = "friends-picture-${f.id}",
        source = source,
        filter = feature["k"] eq const(f.id),
        iconImage = image(painter, size = DpSize(32.dp, 32.dp)),
        iconOpacity = const(if (f.stale) 0.45f else 1f),
        hitPadding = 12.dp,
        onClick = friendClick(onTap),
        iconAllowOverlap = const(true),
        iconIgnorePlacement = const(true),
    )
}

@Composable
private fun FriendLayers(id: String, source: GeoJsonSource, stale: Boolean, opacity: Float, onTap: ((String) -> Unit)?) {
    val filter = feature["s"] eq const(if (stale) "1" else "0")
    CircleLayer(
        id = "$id-disc",
        source = source,
        filter = filter,
        color = feature["c"].convertToColor(),
        opacity = const(opacity),
        radius = const(13.dp),
        strokeColor = const(Color.White),
        strokeWidth = const(3.dp),
        strokeOpacity = const(opacity),
        // Glove-size: the disc is 26 dp wide, the tap area about 54.
        hitPadding = 14.dp,
        onClick = friendClick(onTap),
    )
    SymbolLayer(
        id = "$id-initial",
        source = source,
        filter = filter,
        textField = format(span(feature["i"].asString())),
        // A font of the map style: it is in the saved offline map too.
        textFont = const(listOf("Noto Sans Regular")),
        textSize = const(14.sp),
        textColor = const(Color.White),
        textOpacity = const(opacity),
        textAllowOverlap = const(true),
        textIgnorePlacement = const(true),
    )
    SymbolLayer(
        id = "$id-label",
        source = source,
        filter = filter,
        textField = format(span(feature["l"].asString())),
        textFont = const(listOf("Noto Sans Regular")),
        textSize = const(13.sp),
        textColor = const(FriendInk),
        textHaloColor = const(Color.White),
        textHaloWidth = const(2.dp),
        textOpacity = const(opacity),
        textAnchor = const(SymbolAnchor.Top),
        textRadialOffset = const(1.4.em),
        textAllowOverlap = const(true),
        textIgnorePlacement = const(true),
    )
}

/** "75 km/h now · cruising 70 km/h" (#433), or only the part that is known; null when neither is. */
@Composable
fun friendSpeedText(f: FriendView): String? {
    val units = LocalUnits.current
    val now = f.nowKmh?.let { stringResource(Res.string.friend_speed_now, Measures.speedText(it, units)) }
    val cruise = f.cruiseKmh?.let { stringResource(Res.string.friend_speed_cruise, Measures.speedText(it.toDouble(), units)) }
    return listOfNotNull(now, cruise).joinToString(" · ").ifEmpty { null }
}

/**
 * One rider in the group menu (#200, #433): name, how far ahead or behind, last update and, with
 * [showSpeed], how fast they ride now and their cruising speed. A tap shows them on the map;
 * [onGoTo], when given, adds "Ride there" (#407).
 */
@Composable
internal fun FriendRow(f: FriendView, showSpeed: Boolean, onGoTo: (() -> Unit)? = null, onClick: () -> Unit) {
    val age = friendAgeText(f.ageMs)
    val distance = friendDistanceText(f).takeIf { !f.approximate }
    val speed = if (showSpeed) friendSpeedText(f) else null
    val status = when {
        f.stale -> stringResource(Res.string.friend_no_signal)
        f.approximate -> stringResource(Res.string.friend_approximate)
        f.stopped -> stringResource(Res.string.friend_stopped)
        else -> null
    }
    val show = stringResource(Res.string.friend_show)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp)
            .clickable(onClickLabel = show, role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RiderBadge(f.nickname, f.picture, 48.dp, faded = f.stale)
        Column(Modifier.weight(1f)) {
            Text(f.nickname, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(distance, age).joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
            speed?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            status?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = if (f.stale) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.tertiary)
            }
        }
        // "Go to this rider" (#407): a road to them, the group route on hold.
        onGoTo?.let { GoToRiderButton(f, it) }
    }
}

/** The text of a warning, for the banner. */
@Composable
fun friendWarningText(w: FriendWarning): String = when (w) {
    is FriendWarning.Stopped -> stringResource(Res.string.friend_warning_stopped, w.nickname)
    is FriendWarning.Started -> stringResource(Res.string.friend_warning_started, w.nickname)
    is FriendWarning.YouFellBehind -> stringResource(Res.string.friend_warning_you_behind, distanceText(w.gapM))
    is FriendWarning.FellBehind -> stringResource(Res.string.friend_warning_behind, w.nickname, distanceText(w.gapM))
}

/** The same warning for the voice: distances in words. */
suspend fun friendWarningSpeech(w: FriendWarning, units: Units): String = when (w) {
    is FriendWarning.Stopped -> getString(Res.string.friend_warning_stopped, w.nickname)
    is FriendWarning.Started -> getString(Res.string.friend_warning_started, w.nickname)
    is FriendWarning.YouFellBehind -> getString(Res.string.friend_warning_you_behind, spokenText(w.gapM, units))
    is FriendWarning.FellBehind -> getString(Res.string.friend_warning_behind, w.nickname, spokenText(w.gapM, units))
}

/**
 * The warnings on screen, under the turn banner: never a dialog, they do not block the map. Each
 * goes away after a while or with a tap on the close button.
 */
@Composable
fun FriendWarningBanners(live: LiveFriends) {
    for (w in live.warnings.toList()) {
        LaunchedEffect(w) {
            delay(WARNING_SHOWN_MS)
            live.dismiss(w)
        }
        // One at a time: the next waits until this one is closed or has run out.
        if (w == live.warnings.firstOrNull()) NavWarningSlot(NavWarning.FRIEND) {
            val scheme = MaterialTheme.colorScheme
            Surface(
                color = scheme.secondaryContainer,
                contentColor = scheme.onSecondaryContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.padding(top = 6.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Group, contentDescription = null, modifier = Modifier.size(24.dp))
                    Text(friendWarningText(w), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 12.dp))
                    IconButton(onClick = { live.dismiss(w) }, modifier = Modifier.size(64.dp)) {
                        Icon(AppIcons.Close, contentDescription = stringResource(Res.string.close))
                    }
                }
            }
        }
    }
}

/**
 * The switch of the riders on the ride map (#200), over the map where they appear: the group icon,
 * "Riders" and, while shown, how many. A tap hides them, and then nothing is received at all.
 */
@Composable
fun FriendsMapToggle(on: Boolean, riders: Int, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val state = stringResource(if (on) Res.string.poi_on else Res.string.poi_off)
    val description = stringResource(Res.string.friends_map_toggle_desc)
    val label = stringResource(Res.string.friends_map_toggle)
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onToggle,
        shape = Radius.Control,
        color = if (on) scheme.secondaryContainer else scheme.surfaceContainerHigh,
        contentColor = if (on) scheme.onSecondaryContainer else scheme.onSurface,
        shadowElevation = 3.dp,
        modifier = modifier.heightIn(min = Touch.Glove).semantics {
            role = Role.Switch
            stateDescription = state
            contentDescription = description
        },
    ) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Group, contentDescription = null, modifier = Modifier.size(24.dp).alpha(if (on) 1f else 0.6f))
            Text(
                if (on && riders > 0) "$label · $riders" else label,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/** A tap on a member's marker (#863): the id in its "k" property goes to [onTap]; no handler, no taps. */
private fun friendClick(onTap: ((String) -> Unit)?): (ClickEvent.(List<Feature<Geometry, JsonObject?>>) -> ClickResult)? = onTap?.let { tap ->
    { features ->
        val id = features.firstOrNull()?.properties?.get("k")?.jsonPrimitive?.contentOrNull
        if (id == null) ClickResult.Pass else { tap(id); ClickResult.Consume }
    }
}
