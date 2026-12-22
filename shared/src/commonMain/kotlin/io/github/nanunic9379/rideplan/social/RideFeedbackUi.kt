package io.github.nanunic9379.rideplan.social

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.GroupDivider
import io.github.nanunic9379.rideplan.personal.NavRow
import io.github.nanunic9379.rideplan.personal.NoteCard
import io.github.nanunic9379.rideplan.personal.RideSketch
import io.github.nanunic9379.rideplan.personal.RowGroup
import io.github.nanunic9379.rideplan.personal.SectionLabel
import io.github.nanunic9379.rideplan.personal.SubPage
import io.github.nanunic9379.rideplan.personal.dateText
import io.github.nanunic9379.rideplan.personal.decimalComma
import io.github.nanunic9379.rideplan.personal.distanceNumber
import io.github.nanunic9379.rideplan.personal.distanceUnit
import io.github.nanunic9379.rideplan.profile.MenuItem
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.title
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.feedback_change
import io.github.nanunic9379.rideplan.resources.feedback_comment_menu
import io.github.nanunic9379.rideplan.resources.feedback_comment_note
import io.github.nanunic9379.rideplan.resources.feedback_comment_sent
import io.github.nanunic9379.rideplan.resources.feedback_comments_order
import io.github.nanunic9379.rideplan.resources.feedback_comments_title
import io.github.nanunic9379.rideplan.resources.feedback_counter
import io.github.nanunic9379.rideplan.resources.feedback_delete_confirm
import io.github.nanunic9379.rideplan.resources.feedback_delete_sub
import io.github.nanunic9379.rideplan.resources.feedback_delete_title
import io.github.nanunic9379.rideplan.resources.feedback_delete_warn
import io.github.nanunic9379.rideplan.resources.feedback_deleted
import io.github.nanunic9379.rideplan.resources.feedback_empty_text
import io.github.nanunic9379.rideplan.resources.feedback_empty_title
import io.github.nanunic9379.rideplan.resources.feedback_followed_average
import io.github.nanunic9379.rideplan.resources.feedback_following
import io.github.nanunic9379.rideplan.resources.feedback_loading
import io.github.nanunic9379.rideplan.resources.feedback_need_key
import io.github.nanunic9379.rideplan.resources.feedback_never
import io.github.nanunic9379.rideplan.resources.feedback_new_comment
import io.github.nanunic9379.rideplan.resources.feedback_no_answer
import io.github.nanunic9379.rideplan.resources.feedback_no_ratings
import io.github.nanunic9379.rideplan.resources.feedback_not_now
import io.github.nanunic9379.rideplan.resources.feedback_on_ride
import io.github.nanunic9379.rideplan.resources.feedback_publish
import io.github.nanunic9379.rideplan.resources.feedback_rate_button
import io.github.nanunic9379.rideplan.resources.feedback_rate_intro
import io.github.nanunic9379.rideplan.resources.feedback_rate_intro_page
import io.github.nanunic9379.rideplan.resources.feedback_rate_public
import io.github.nanunic9379.rideplan.resources.feedback_rate_rule
import io.github.nanunic9379.rideplan.resources.feedback_rate_send
import io.github.nanunic9379.rideplan.resources.feedback_rate_title
import io.github.nanunic9379.rideplan.resources.feedback_rating_count
import io.github.nanunic9379.rideplan.resources.feedback_rating_sent
import io.github.nanunic9379.rideplan.resources.feedback_ratings_title
import io.github.nanunic9379.rideplan.resources.feedback_row_text
import io.github.nanunic9379.rideplan.resources.feedback_row_title
import io.github.nanunic9379.rideplan.resources.feedback_shared_by
import io.github.nanunic9379.rideplan.resources.feedback_star_0
import io.github.nanunic9379.rideplan.resources.feedback_star_1
import io.github.nanunic9379.rideplan.resources.feedback_star_2
import io.github.nanunic9379.rideplan.resources.feedback_star_3
import io.github.nanunic9379.rideplan.resources.feedback_star_4
import io.github.nanunic9379.rideplan.resources.feedback_star_5
import io.github.nanunic9379.rideplan.resources.feedback_star_desc
import io.github.nanunic9379.rideplan.resources.feedback_tag_avoid_wet
import io.github.nanunic9379.rideplan.resources.feedback_tag_beginner
import io.github.nanunic9379.rideplan.resources.feedback_tag_challenging
import io.github.nanunic9379.rideplan.resources.feedback_tag_good_surface
import io.github.nanunic9379.rideplan.resources.feedback_tag_light_traffic
import io.github.nanunic9379.rideplan.resources.feedback_tag_nice_road
import io.github.nanunic9379.rideplan.resources.feedback_tag_views
import io.github.nanunic9379.rideplan.resources.feedback_tags_title
import io.github.nanunic9379.rideplan.resources.feedback_text_only
import io.github.nanunic9379.rideplan.resources.feedback_write_first
import io.github.nanunic9379.rideplan.resources.feedback_write_hint
import io.github.nanunic9379.rideplan.resources.feedback_your_rating
import io.github.nanunic9379.rideplan.resources.feedback_you
import io.github.nanunic9379.rideplan.resources.ride_stops
import io.github.nanunic9379.rideplan.resources.route_cancel
import io.github.nanunic9379.rideplan.ride.Dest
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.route.durationText
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private fun tagText(tag: RideTag): StringResource = when (tag) {
    RideTag.NICE_ROAD -> Res.string.feedback_tag_nice_road
    RideTag.VIEWS -> Res.string.feedback_tag_views
    RideTag.GOOD_SURFACE -> Res.string.feedback_tag_good_surface
    RideTag.LIGHT_TRAFFIC -> Res.string.feedback_tag_light_traffic
    RideTag.BEGINNER -> Res.string.feedback_tag_beginner
    RideTag.CHALLENGING -> Res.string.feedback_tag_challenging
    RideTag.AVOID_WET -> Res.string.feedback_tag_avoid_wet
}

private fun starText(stars: Int): StringResource = when (stars) {
    1 -> Res.string.feedback_star_1
    2 -> Res.string.feedback_star_2
    3 -> Res.string.feedback_star_3
    4 -> Res.string.feedback_star_4
    5 -> Res.string.feedback_star_5
    else -> Res.string.feedback_star_0
}

/** "4,7" or "4.7" by the app language. */
private fun averageText(x: Double, comma: Boolean): String = Measures.number(x, 1, comma)

/** The row on a ride's page that opens [SharedRidePage]; only for rides that live on Nostr. */
@Composable
fun RideFeedbackRow(nostr: NostrService, saved: SavedRide, rides: RideScreenState) {
    val data = nostr.data
    if (!data.enabled || (!data.ratings && !data.comments) || data.rideAddressFor(saved.id) == null) return
    RowGroup {
        NavRow(
            AppIcons.Star,
            stringResource(Res.string.feedback_row_title),
            stringResource(Res.string.feedback_row_text),
            onClick = { rides.open(Dest.SharedRide(saved.id)) },
        )
    }
}

/**
 * The page of a shared ride (#194, #195): its shape, who shared it, the ratings (stars, bars,
 * labels, people you follow first) and a flat list of comments. Ratings and comments each have a
 * switch in the Nostr settings; off, their part is not here.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SharedRidePage(nostr: NostrService, store: ProfileStore, rides: RideScreenState, id: String, snackbar: SnackbarHostState) {
    val saved = store.data.rides.firstOrNull { it.id == id }
    val address = nostr.data.rideAddressFor(id)
    if (saved == null || address == null) {
        LaunchedEffect(Unit) { rides.back() }
        return
    }
    val data = nostr.data
    val scope = rememberCoroutineScope()
    val me = data.signer?.pubkey
    var feedback by remember(id) { mutableStateOf<RideFeedback?>(null) }
    var loaded by remember(id) { mutableStateOf(false) }
    var reload by remember(id) { mutableIntStateOf(0) }
    var rating by remember(id) { mutableStateOf(false) }
    var writing by remember(id) { mutableStateOf(false) }
    var deleting by remember(id) { mutableStateOf<RideComment?>(null) }
    var authorName by remember(address.pubkey) { mutableStateOf(shortKey(Nip19.npub(address.pubkey))) }
    LaunchedEffect(address.pubkey) { nostr.authorProfile(address.pubkey)?.nickname?.takeIf { it.isNotBlank() }?.let { authorName = it } }
    LaunchedEffect(id, reload, data.ratings, data.comments, data.deletedEvents.size) {
        feedback = nostr.loadFeedback(address) ?: feedback
        loaded = true
    }
    val title = title(saved)
    val comma = decimalComma()
    val canRate = data.ratings && me != null && address.pubkey != me && saved.ridden.isNotEmpty()
    val noKey = stringResource(Res.string.feedback_need_key)
    val ratingSent = stringResource(Res.string.feedback_rating_sent)
    val commentSent = stringResource(Res.string.feedback_comment_sent)
    val deletedText = stringResource(Res.string.feedback_deleted)

    if (rating) {
        RateSheet(
            intro = stringResource(Res.string.feedback_rate_intro_page, title, authorName),
            initial = feedback?.ratings?.mine ?: data.myRatings[address.coordinate],
            onDismiss = { rating = false },
            onSend = { stars, tags ->
                val outcome = nostr.publishRating(address, stars, tags)
                if (outcome is FeedbackOutcome.Done) {
                    rating = false
                    reload++
                    snackbar.showSnackbar(ratingSent)
                }
                outcome
            },
            onNever = null,
        )
    }
    if (writing) {
        CommentSheet(
            rideTitle = stringResource(Res.string.feedback_on_ride, title, authorName),
            onDismiss = { writing = false },
            onSend = { text ->
                val outcome = nostr.publishComment(address, text)
                if (outcome is FeedbackOutcome.Done) {
                    writing = false
                    reload++
                    snackbar.showSnackbar(commentSent)
                }
                outcome
            },
        )
    }
    deleting?.let { comment ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            icon = { Icon(AppIcons.Delete, contentDescription = null) },
            title = { Text(stringResource(Res.string.feedback_delete_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(Res.string.feedback_delete_sub), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(Res.string.feedback_delete_warn), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleting = null
                        scope.launch {
                            nostr.deleteComment(comment.id)
                            snackbar.showSnackbar(deletedText)
                        }
                    },
                    modifier = Modifier.heightIn(min = Touch.Min),
                    shape = Radius.Control,
                ) { Text(stringResource(Res.string.feedback_delete_confirm)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) } },
        )
    }

    SubPage(title, onBack = { rides.back() }) {
        RideSketch(
            listOf(saved.shape),
            Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            background = MaterialTheme.colorScheme.surfaceContainer,
            grid = 24.dp,
        )
        val figures = buildList {
            add(distanceNumber(saved.km) + " " + distanceUnit())
            saved.seconds?.let { add(durationText(it.toDouble())) }
            if (saved.stops.isNotEmpty()) add(pluralStringResource(Res.plurals.ride_stops, saved.stops.size, saved.stops.size))
            add(stringResource(Res.string.feedback_shared_by, authorName))
        }
        Text(figures.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!loaded) Text(stringResource(Res.string.feedback_loading), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else if (feedback?.answered == false) Text(stringResource(Res.string.feedback_no_answer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (me == null && (data.ratings || data.comments)) {
            NoteCard(AppIcons.Lock, noKey, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        }

        if (data.ratings) {
            SectionLabel(stringResource(Res.string.feedback_ratings_title))
            val summary = feedback?.ratings
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (summary == null || summary.count == 0) {
                        Text(stringResource(Res.string.feedback_no_ratings), style = MaterialTheme.typography.titleMedium)
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text(averageText(summary.average ?: 0.0, comma), style = MaterialTheme.typography.displaySmall)
                                StarRow(summary.average?.roundToInt() ?: 0, size = 18)
                                Text(
                                    pluralStringResource(Res.plurals.feedback_rating_count, summary.count, summary.count),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (star in 5 downTo 1) Bar(star, summary.perStar[star - 1], summary.count)
                            }
                        }
                        summary.followedAverage?.let { avg ->
                            Text(
                                pluralStringResource(Res.plurals.feedback_followed_average, summary.followedCount, summary.followedCount, averageText(avg, comma)),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        if (summary.tagCounts.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                summary.tagCounts.forEach { (tag, n) ->
                                    TagPill(stringResource(tagText(tag)) + " · " + n)
                                }
                            }
                        }
                    }
                    val mine = summary?.mine ?: data.myRatings[address.coordinate]
                    if (mine != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(Res.string.feedback_your_rating), style = MaterialTheme.typography.titleSmall)
                                StarRow(mine.stars, size = 22)
                            }
                            if (canRate) TextButton(onClick = { rating = true }, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.feedback_change)) }
                        }
                    } else if (canRate) {
                        Button(onClick = { rating = true }, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
                            Icon(AppIcons.Star, contentDescription = null, modifier = Modifier.size(20.dp))
                            Text(stringResource(Res.string.feedback_rate_button), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    Text(stringResource(Res.string.feedback_rate_rule), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        if (data.comments) {
            val comments = feedback?.comments.orEmpty()
            val hiddenByAuthor = feedback?.hiddenByAuthor.orEmpty() + nostr.moderation.ownHiddenFor(address.coordinate)
            SectionLabel(stringResource(Res.string.feedback_comments_title, comments.size))
            if (comments.isEmpty()) {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(Res.string.feedback_empty_title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(Res.string.feedback_empty_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (me != null) {
                            Button(onClick = { writing = true }, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
                                Text(stringResource(Res.string.feedback_write_first), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            } else {
                Text(stringResource(Res.string.feedback_comments_order), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                RowGroup {
                    comments.forEachIndexed { i, comment ->
                        if (i > 0) GroupDivider()
                        CommentRow(nostr, comment, mine = comment.pubkey == me, followed = comment.pubkey in (feedback?.follows ?: emptySet()),
                            hiddenByAuthor = comment.id in hiddenByAuthor,
                            ownRide = address.takeIf { it.pubkey == me },
                            onMessage = { text -> scope.launch { snackbar.showSnackbar(text) } },
                            onDelete = { deleting = comment })
                    }
                }
                if (me != null) {
                    OutlinedButton(onClick = { writing = true }, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
                        Text(stringResource(Res.string.feedback_write_hint))
                    }
                }
            }
        }
    }
}

@Composable
private fun TagPill(text: String) {
    Box(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

@Composable
private fun Bar(star: Int, n: Int, total: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(star.toString(), style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(12.dp))
        Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            if (n > 0 && total > 0) Box(Modifier.fillMaxWidth(n.toFloat() / total).height(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
        Text(n.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(24.dp))
    }
}

/** [stars] of 5 filled; read by screen readers as one text. */
@Composable
private fun StarRow(stars: Int, size: Int) {
    val description = stringResource(Res.string.feedback_star_desc, stars)
    Row(Modifier.semantics { contentDescription = description }) {
        for (i in 1..5) {
            Icon(
                if (i <= stars) AppIcons.Star else AppIcons.StarOutline,
                contentDescription = null,
                tint = if (i <= stars) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(size.dp),
            )
        }
    }
}

@Composable
private fun CommentRow(nostr: NostrService, comment: RideComment, mine: Boolean, followed: Boolean, hiddenByAuthor: Boolean, ownRide: NostrAddress?, onMessage: (String) -> Unit, onDelete: () -> Unit) {
    var name by remember(comment.pubkey) { mutableStateOf(shortKey(Nip19.npub(comment.pubkey))) }
    LaunchedEffect(comment.pubkey) { nostr.authorProfile(comment.pubkey)?.nickname?.takeIf { it.isNotBlank() }?.let { name = it } }
    val you = stringResource(Res.string.feedback_you)
    val shown = if (mine) you else name
    var menu by remember { mutableStateOf(false) }
    var moderating by remember { mutableStateOf(false) }
    var shownAnyway by remember(comment.id) { mutableStateOf(false) }
    val why = (if (mine) null else nostr.contentFilter.reasonFor(comment.id, comment.pubkey))
        ?: HiddenReason.HIDDEN_BY_AUTHOR.takeIf { hiddenByAuthor && nostr.moderation.data.followAuthors }
    if (why != null && !shownAnyway) {
        HiddenContent(
            ModerationSubject.COMMENT, why, nostr.moderation.reportCount(comment.id, comment.pubkey),
            onShow = { shownAnyway = true },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        return
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Text(shown.firstOrNull()?.uppercaseChar()?.toString() ?: "?", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(shown, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                if (followed && !mine) {
                    Box(Modifier.clip(Radius.Tag).background(MaterialTheme.colorScheme.tertiaryContainer).padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text(stringResource(Res.string.feedback_following), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                }
                Text(dateText(comment.createdAt * 1000), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Text(comment.text, style = MaterialTheme.typography.bodyMedium)
        }
        if (mine) {
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(Touch.Min)) {
                    Icon(AppIcons.More, contentDescription = stringResource(Res.string.feedback_comment_menu))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    MenuItem(AppIcons.Delete, stringResource(Res.string.feedback_delete_title)) { menu = false; onDelete() }
                }
            }
        } else {
            ModerationMoreButton { moderating = true }
        }
        if (moderating) {
            ModerationSheet(nostr, ModerationTarget(ModerationSubject.COMMENT, comment.pubkey, comment.id, ownRide = ownRide), onDismiss = { moderating = false }, onMessage = onMessage)
        }
    }
}

/**
 * The rating form (#194): five stars (required), a label for the stars chosen, optional tags and
 * the note that it is public. [onSend] returns what happened; on a failure the message shows here.
 * [onNever] (only when asked after a ride) turns the question off for good.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RateSheet(
    intro: String,
    initial: RideRating?,
    onDismiss: () -> Unit,
    onSend: suspend (Int, Set<RideTag>) -> FeedbackOutcome,
    onNever: (() -> Unit)?,
) {
    var stars by remember { mutableIntStateOf(initial?.stars ?: 0) }
    var tags by remember { mutableStateOf(initial?.rideTags?.toSet().orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<PublishError?>(null) }
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(Res.string.feedback_rate_title), style = MaterialTheme.typography.headlineSmall)
            Text(intro, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (i in 1..5) {
                    val label = stringResource(Res.string.feedback_star_desc, i)
                    IconButton(onClick = { stars = i }, modifier = Modifier.size(56.dp).semantics { contentDescription = label }) {
                        Icon(
                            if (i <= stars) AppIcons.Star else AppIcons.StarOutline,
                            contentDescription = null,
                            tint = if (i <= stars) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }
            }
            Text(stringResource(starText(stars)), style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth())
            Text(stringResource(Res.string.feedback_tags_title), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RideTag.entries.forEach { tag ->
                    FilterChip(
                        selected = tag in tags,
                        onClick = { tags = if (tag in tags) tags - tag else tags + tag },
                        label = { Text(stringResource(tagText(tag))) },
                        modifier = Modifier.heightIn(min = 40.dp),
                    )
                }
            }
            Text(stringResource(Res.string.feedback_rate_public), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            failure?.let { Text(stringResource(errorText(it)), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(
                onClick = {
                    busy = true
                    failure = null
                    scope.launch {
                        val outcome = onSend(stars, tags)
                        busy = false
                        if (outcome is FeedbackOutcome.Failed) failure = outcome.error
                    }
                },
                enabled = stars in 1..5 && !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
                shape = Radius.Control,
            ) { Text(stringResource(Res.string.feedback_rate_send), style = MaterialTheme.typography.titleMedium) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.feedback_not_now)) }
                if (onNever != null) TextButton(onClick = onNever, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.feedback_never)) }
            }
        }
    }
}

/** The comment form (#195): plain text up to [CommentEvent.MAX_CHARS], with the public and permanent note. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentSheet(rideTitle: String, onDismiss: () -> Unit, onSend: suspend (String) -> FeedbackOutcome) {
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<PublishError?>(null) }
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(Res.string.feedback_new_comment), style = MaterialTheme.typography.headlineSmall)
            Text(rideTitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= CommentEvent.MAX_CHARS) text = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                placeholder = { Text(stringResource(Res.string.feedback_write_hint)) },
                shape = Radius.Control,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(Res.string.feedback_text_only), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(Res.string.feedback_counter, text.length, CommentEvent.MAX_CHARS), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            NoteCard(AppIcons.Warning, stringResource(Res.string.feedback_comment_note), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
            failure?.let { Text(stringResource(errorText(it)), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(
                onClick = {
                    busy = true
                    failure = null
                    scope.launch {
                        val outcome = onSend(text)
                        busy = false
                        if (outcome is FeedbackOutcome.Failed) failure = outcome.error
                    }
                },
                enabled = CommentEvent.clean(text).isNotEmpty() && !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove),
                shape = Radius.Control,
            ) { Text(stringResource(Res.string.feedback_publish), style = MaterialTheme.typography.titleMedium) }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min)) { Text(stringResource(Res.string.route_cancel)) }
        }
    }
}

/**
 * Asks, at the app's next open after a ride done from a shared ride (#194), how it went. Shown at
 * most once per ride, only with sharing, ratings and "Ask me after a ride" on, and never while
 * navigating ([allowed] is false then). "Not now" is one answer; "Don't ask me again" turns the
 * question off in Settings.
 */
@Composable
fun RatingPromptHost(nostr: NostrService, store: ProfileStore, allowed: Boolean, snackbar: SnackbarHostState) {
    var pick by remember { mutableStateOf<RatingPrompt.Pick?>(null) }
    var checked by remember { mutableStateOf(false) }
    // Decided once per app start, so a ride finished later waits for the next open.
    LaunchedEffect(allowed) {
        if (allowed && !checked) {
            checked = true
            pick = RatingPrompt.pick(store.data.rides, nostr.data, nostr.nowMs())?.also { nostr.markRatingAsked(it.address.coordinate) }
        }
    }
    val current = pick ?: return
    if (!allowed) return
    var authorName by remember(current.address.pubkey) { mutableStateOf(shortKey(Nip19.npub(current.address.pubkey))) }
    LaunchedEffect(current.address.pubkey) { nostr.authorProfile(current.address.pubkey)?.nickname?.takeIf { it.isNotBlank() }?.let { authorName = it } }
    val sent = stringResource(Res.string.feedback_rating_sent)
    RateSheet(
        intro = stringResource(Res.string.feedback_rate_intro, title(current.saved), authorName),
        initial = null,
        onDismiss = { pick = null },
        onSend = { stars, tags ->
            val outcome = nostr.publishRating(current.address, stars, tags)
            if (outcome is FeedbackOutcome.Done) {
                pick = null
                snackbar.showSnackbar(sent)
            }
            outcome
        },
        onNever = {
            nostr.setAskAfterRide(false)
            pick = null
        },
    )
}
