package io.github.nanunic9379.rideplan.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.nanunic9379.rideplan.nav.RouteLine
import io.github.nanunic9379.rideplan.nav.distanceText
import io.github.nanunic9379.rideplan.nav.spokenText
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.close
import io.github.nanunic9379.rideplan.resources.friend_age_hours
import io.github.nanunic9379.rideplan.resources.friend_age_min
import io.github.nanunic9379.rideplan.resources.friend_age_now
import io.github.nanunic9379.rideplan.resources.friend_ahead
import io.github.nanunic9379.rideplan.resources.friend_away
import io.github.nanunic9379.rideplan.resources.friend_behind
import io.github.nanunic9379.rideplan.resources.friend_no_signal
import io.github.nanunic9379.rideplan.resources.friend_show
import io.github.nanunic9379.rideplan.resources.friend_stopped
import io.github.nanunic9379.rideplan.resources.friend_warning_behind
import io.github.nanunic9379.rideplan.resources.friend_warning_stopped
import io.github.nanunic9379.rideplan.resources.friend_warning_you_behind
import io.github.nanunic9379.rideplan.resources.friends_button_desc
import io.github.nanunic9379.rideplan.resources.friends_empty
import io.github.nanunic9379.rideplan.resources.friends_title
import io.github.nanunic9379.rideplan.ride.EMPTY_FEATURES
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.CapFontScale
import io.github.nanunic9379.rideplan.ui.Radius
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.maplibre.compose.expressions.dsl.asString
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.eq
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.expressions.dsl.format
import org.maplibre.compose.expressions.dsl.span
import org.maplibre.compose.expressions.value.SymbolAnchor
import org.maplibre.compose.layers.CircleLayer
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
 * when nothing arrives). [me], [myAlongM] and [route]: read at each refresh. [onWarning]: called
 * once for each new warning, e.g. to say it. Null [feed]: no friends, nothing collected.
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
    onWarning: suspend (FriendWarning) -> Unit = {},
): LiveFriends? {
    if (feed == null || ride == null) return null
    val live = remember(feed, ride, savedId) { LiveFriends(config) }
    val current by rememberUpdatedState(Triple(me, myAlongM, route))
    val warn by rememberUpdatedState(onWarning)
    val arrived = remember(live) { Channel<Unit>(Channel.CONFLATED) }
    LaunchedEffect(live) {
        feed.positions(ride, savedId).collect {
            live.state.receive(it)
            arrived.trySend(Unit)
        }
    }
    LaunchedEffect(live) {
        while (true) {
            val (p, along, line) = current
            val snapshot = live.state.update(p, along, line, Clock.System.now().toEpochMilliseconds())
            live.friends = snapshot.friends
            if (snapshot.warnings.isNotEmpty()) {
                live.show(snapshot.warnings)
                snapshot.warnings.forEach { warn(it) }
            }
            // The next refresh: on the next position received, or in a few seconds.
            withTimeoutOrNull(REFRESH_MS) { arrived.receive() }
        }
    }
    return live
}

private const val REFRESH_MS = 5_000L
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

/** Hand-made GeoJSON: one point per friend, with the initial, the label and whether it is stale. */
internal fun friendsJson(friends: List<FriendView>, label: (FriendView) -> String): String {
    if (friends.isEmpty()) return EMPTY_FEATURES
    return friends.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { f ->
        val props = """"i":${JsonPrimitive(f.initial)},"l":${JsonPrimitive(label(f))},"s":"${if (f.stale) "1" else "0"}""""
        """{"type":"Feature","properties":{$props},"geometry":{"type":"Point","coordinates":[${f.point.lon},${f.point.lat}]}}"""
    }
}

/**
 * Friends on the map (#200): a purple disc with the initial and the nickname under it. Without
 * news for a while the marker fades and its label also says how old it is, so the colour is
 * never the only sign. Drawn above the route and the stops.
 */
@Composable
fun FriendMarkerLayers(friends: List<FriendView>) {
    val labels = friends.associate { f ->
        f.id to if (f.stale) "${f.nickname} · ${friendAgeText(f.ageMs)}" else f.nickname
    }
    val json = remember(friends, labels) { friendsJson(friends) { labels[it.id] ?: it.nickname } }
    val source = rememberGeoJsonSource(GeoJsonData.JsonString(json))
    FriendLayers("friends-fresh", source, stale = false, opacity = 1f)
    FriendLayers("friends-stale", source, stale = true, opacity = 0.45f)
}

@Composable
private fun FriendLayers(id: String, source: GeoJsonSource, stale: Boolean, opacity: Float) {
    val filter = feature["s"] eq const(if (stale) "1" else "0")
    CircleLayer(
        id = "$id-disc",
        source = source,
        filter = filter,
        color = const(FriendColor),
        opacity = const(opacity),
        radius = const(13.dp),
        strokeColor = const(Color.White),
        strokeWidth = const(3.dp),
        strokeOpacity = const(opacity),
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

/** One tap opens the friends list: big enough with gloves on, with how many are shown. */
@Composable
fun FriendsButton(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(Res.string.friends_button_desc, count)
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 64.dp).semantics { contentDescription = description },
        shape = Radius.Control,
    ) {
        Icon(AppIcons.Group, contentDescription = null, modifier = Modifier.size(28.dp))
        Text("$count", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
    }
}

/**
 * The friends at a glance (#200): name, last update and how far ahead or behind, the leader
 * first. A row shows that friend on the map.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendsSheet(friends: List<FriendView>, onDismiss: () -> Unit, onShow: (FriendView) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(stringResource(Res.string.friends_title), style = MaterialTheme.typography.titleLarge)
            if (friends.isEmpty()) {
                Text(stringResource(Res.string.friends_empty), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 16.dp))
            } else {
                LazyColumn(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(friends, key = { it.id }) { f -> FriendRow(f) { onShow(f) } }
                }
            }
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp), shape = Radius.Control) {
                Text(stringResource(Res.string.close), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun FriendRow(f: FriendView, onClick: () -> Unit) {
    val age = friendAgeText(f.ageMs)
    val distance = friendDistanceText(f)
    val status = when {
        f.stale -> stringResource(Res.string.friend_no_signal)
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
        Surface(shape = CircleShape, color = FriendColor, contentColor = Color.White, modifier = Modifier.size(48.dp).alpha(if (f.stale) 0.45f else 1f)) {
            Box(contentAlignment = Alignment.Center) {
                // The initial is part of the round badge: it does not follow large text (#118).
                CapFontScale(1f) { Text(f.initial, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(f.nickname, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(distance, age).joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
            status?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = if (f.stale) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}

/** The text of a warning, for the banner. */
@Composable
fun friendWarningText(w: FriendWarning): String = when (w) {
    is FriendWarning.Stopped -> stringResource(Res.string.friend_warning_stopped, w.nickname)
    is FriendWarning.YouFellBehind -> stringResource(Res.string.friend_warning_you_behind, distanceText(w.gapM))
    is FriendWarning.FellBehind -> stringResource(Res.string.friend_warning_behind, w.nickname, distanceText(w.gapM))
}

/** The same warning for the voice: distances in words. */
suspend fun friendWarningSpeech(w: FriendWarning, units: Units): String = when (w) {
    is FriendWarning.Stopped -> getString(Res.string.friend_warning_stopped, w.nickname)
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
