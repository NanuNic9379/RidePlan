package io.github.nanunic9379.rideplan.social

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.RowGroup
import io.github.nanunic9379.rideplan.personal.SectionLabel
import io.github.nanunic9379.rideplan.personal.SubPage
import io.github.nanunic9379.rideplan.personal.SwitchRow
import io.github.nanunic9379.rideplan.personal.dateText
import io.github.nanunic9379.rideplan.personal.GroupDivider
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.close
import io.github.nanunic9379.rideplan.resources.moderation_cancel
import io.github.nanunic9379.rideplan.resources.moderation_hidden_comment
import io.github.nanunic9379.rideplan.resources.moderation_hidden_muted
import io.github.nanunic9379.rideplan.resources.moderation_hidden_rating
import io.github.nanunic9379.rideplan.resources.moderation_hidden_reported
import io.github.nanunic9379.rideplan.resources.moderation_hidden_ride
import io.github.nanunic9379.rideplan.resources.moderation_hidden_you
import io.github.nanunic9379.rideplan.resources.moderation_hide_comment
import io.github.nanunic9379.rideplan.resources.moderation_hide_text
import io.github.nanunic9379.rideplan.resources.moderation_author_done
import io.github.nanunic9379.rideplan.resources.moderation_author_undone
import io.github.nanunic9379.rideplan.resources.moderation_author_unhide
import io.github.nanunic9379.rideplan.resources.moderation_author_hide
import io.github.nanunic9379.rideplan.resources.moderation_author_unhide_text
import io.github.nanunic9379.rideplan.resources.moderation_author_hide_text
import io.github.nanunic9379.rideplan.resources.moderation_author_title
import io.github.nanunic9379.rideplan.resources.moderation_author_body
import io.github.nanunic9379.rideplan.resources.moderation_author_note
import io.github.nanunic9379.rideplan.resources.moderation_author_confirm
import io.github.nanunic9379.rideplan.resources.moderation_hidden_author
import io.github.nanunic9379.rideplan.resources.moderation_author_switch
import io.github.nanunic9379.rideplan.resources.moderation_author_switch_text
import io.github.nanunic9379.rideplan.resources.moderation_hide_rating
import io.github.nanunic9379.rideplan.resources.moderation_hide_ride
import io.github.nanunic9379.rideplan.resources.moderation_hide_switch
import io.github.nanunic9379.rideplan.resources.moderation_hide_switch_text
import io.github.nanunic9379.rideplan.resources.moderation_local_note
import io.github.nanunic9379.rideplan.resources.moderation_menu_mute
import io.github.nanunic9379.rideplan.resources.moderation_menu_mute_text
import io.github.nanunic9379.rideplan.resources.moderation_menu_report
import io.github.nanunic9379.rideplan.resources.moderation_menu_report_text
import io.github.nanunic9379.rideplan.resources.moderation_more
import io.github.nanunic9379.rideplan.resources.moderation_mute_body
import io.github.nanunic9379.rideplan.resources.moderation_mute_confirm
import io.github.nanunic9379.rideplan.resources.moderation_mute_note
import io.github.nanunic9379.rideplan.resources.moderation_mute_title
import io.github.nanunic9379.rideplan.resources.moderation_muted_empty
import io.github.nanunic9379.rideplan.resources.moderation_muted_snack
import io.github.nanunic9379.rideplan.resources.moderation_muted_since
import io.github.nanunic9379.rideplan.resources.moderation_muted_title
import io.github.nanunic9379.rideplan.resources.moderation_reason_abuse
import io.github.nanunic9379.rideplan.resources.moderation_reason_false
import io.github.nanunic9379.rideplan.resources.moderation_reason_other
import io.github.nanunic9379.rideplan.resources.moderation_reason_private
import io.github.nanunic9379.rideplan.resources.moderation_reason_spam
import io.github.nanunic9379.rideplan.resources.moderation_report_comment
import io.github.nanunic9379.rideplan.resources.moderation_report_need_identity
import io.github.nanunic9379.rideplan.resources.moderation_report_public
import io.github.nanunic9379.rideplan.resources.moderation_report_rating
import io.github.nanunic9379.rideplan.resources.moderation_report_ride
import io.github.nanunic9379.rideplan.resources.moderation_report_send
import io.github.nanunic9379.rideplan.resources.moderation_report_sending
import io.github.nanunic9379.rideplan.resources.moderation_report_sent
import io.github.nanunic9379.rideplan.resources.moderation_report_why
import io.github.nanunic9379.rideplan.resources.moderation_show_anyway
import io.github.nanunic9379.rideplan.resources.moderation_title
import io.github.nanunic9379.rideplan.resources.moderation_unmute
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Radius
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What the sheet is about: the item (when it has an id or an address) and who wrote it. */
class ModerationTarget(
    val subject: ModerationSubject,
    val author: String,
    /** Event id of a comment or rating, or the ride coordinate (`kind:pubkey:d`): what is reported and hidden. */
    val target: String,
    /** True when [target] is an address (`a` tag), false for an event id (`e` tag). */
    val isAddress: Boolean = false,
    /** Set on a comment under a ride of yours: the ride's address, which adds "Hide under your ride". */
    val ownRide: NostrAddress? = null,
)

/** The name to show for [pubkey]: the nickname read from their profile, or a short form of their key. */
fun NostrService.displayName(pubkey: String): String =
    data.authorFor(pubkey)?.nickname?.takeIf { it.isNotBlank() } ?: shortKey(Nip19.npub(pubkey))

private enum class Step { MENU, REPORT, MUTE, SENT, AUTHOR }

/**
 * The ⋮ menu of a shared item (#196): Report, Mute the person, Hide only this one. Report and
 * mute each ask once more, in the same sheet. [onMessage] shows the outcome (a snackbar).
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ModerationSheet(nostr: NostrService, item: ModerationTarget, onDismiss: () -> Unit, onMessage: (String) -> Unit = {}) {
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(Step.MENU) }
    var reason by remember { mutableStateOf(ReportReason.SPAM) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<PublishError?>(null) }
    val name = nostr.displayName(item.author)
    val canReport = nostr.data.enabled && nostr.data.signer != null
    val sent = stringResource(Res.string.moderation_report_sent)
    val mutedMessage = stringResource(Res.string.moderation_muted_snack, name)
    val authorHid = stringResource(Res.string.moderation_author_done)
    val authorShown = stringResource(Res.string.moderation_author_undone)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when (step) {
                Step.MENU -> MenuContent(
                    item.subject, name,
                    onReport = { step = Step.REPORT },
                    onMute = { step = Step.MUTE },
                    onHide = { nostr.moderation.hideHere(item.target); onDismiss() },
                    onCancel = onDismiss,
                    authorHidden = item.ownRide?.let { item.target in nostr.moderation.ownHiddenFor(it.coordinate) },
                    onAuthor = item.ownRide?.let { ride ->
                        {
                            if (item.target in nostr.moderation.ownHiddenFor(ride.coordinate)) {
                                busy = true
                                scope.launch {
                                    val outcome = nostr.setCommentHiddenByAuthor(ride, item.target, hide = false)
                                    busy = false
                                    if (outcome is FeedbackOutcome.Failed) { failed = outcome.error; step = Step.AUTHOR } else { onMessage(authorShown); onDismiss() }
                                }
                            } else step = Step.AUTHOR
                        }
                    },
                )
                Step.AUTHOR -> AuthorHideContent(
                    busy = busy, error = failed,
                    onConfirm = {
                        val ride = item.ownRide ?: return@AuthorHideContent
                        busy = true
                        failed = null
                        scope.launch {
                            val outcome = nostr.setCommentHiddenByAuthor(ride, item.target, hide = true)
                            busy = false
                            if (outcome is FeedbackOutcome.Failed) failed = outcome.error else { onMessage(authorHid); onDismiss() }
                        }
                    },
                    onCancel = onDismiss,
                )
                Step.REPORT -> ReportContent(
                    item.subject, reason, { reason = it },
                    canSend = canReport, busy = busy, error = failed,
                    onSend = {
                        busy = true
                        failed = null
                        scope.launch {
                            val outcome = nostr.report(
                                item.author, reason,
                                eventId = item.target.takeUnless { item.isAddress },
                                coordinate = item.target.takeIf { item.isAddress },
                            )
                            busy = false
                            when (outcome) {
                                is RelayListOutcome.Published -> { onMessage(sent); step = Step.SENT }
                                is RelayListOutcome.Failed -> failed = outcome.error
                            }
                        }
                    },
                    onCancel = onDismiss,
                )
                Step.SENT -> {
                    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(24.dp))
                        Text(sent, style = MaterialTheme.typography.titleMedium)
                    }
                    TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min)) { Text(stringResource(Res.string.close)) }
                }
                Step.MUTE -> MuteContent(
                    name,
                    onMute = { nostr.moderation.mute(item.author, name); onMessage(mutedMessage); onDismiss() },
                    onCancel = onDismiss,
                )
            }
        }
    }
}

private fun subjectHide(s: ModerationSubject): StringResource = when (s) {
    ModerationSubject.RIDE -> Res.string.moderation_hide_ride
    ModerationSubject.COMMENT -> Res.string.moderation_hide_comment
    ModerationSubject.RATING -> Res.string.moderation_hide_rating
}

private fun subjectReport(s: ModerationSubject): StringResource = when (s) {
    ModerationSubject.RIDE -> Res.string.moderation_report_ride
    ModerationSubject.COMMENT -> Res.string.moderation_report_comment
    ModerationSubject.RATING -> Res.string.moderation_report_rating
}

private fun subjectHidden(s: ModerationSubject): StringResource = when (s) {
    ModerationSubject.RIDE -> Res.string.moderation_hidden_ride
    ModerationSubject.COMMENT -> Res.string.moderation_hidden_comment
    ModerationSubject.RATING -> Res.string.moderation_hidden_rating
}

@Composable
private fun MenuRow(icon: ImageVector, title: String, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The first step: three actions and Cancel. Stateless, so it can be shown in a screenshot test. */
@Composable
internal fun MenuContent(
    subject: ModerationSubject, name: String, onReport: () -> Unit, onMute: () -> Unit, onHide: () -> Unit, onCancel: () -> Unit,
    /** Only on a comment under your own ride: whether it is already hidden there, and the action. */
    authorHidden: Boolean? = null,
    onAuthor: (() -> Unit)? = null,
) {
    MenuRow(AppIcons.Flag, stringResource(Res.string.moderation_menu_report), stringResource(Res.string.moderation_menu_report_text), onReport)
    MenuRow(AppIcons.VolumeOff, stringResource(Res.string.moderation_menu_mute, name), stringResource(Res.string.moderation_menu_mute_text), onMute)
    MenuRow(AppIcons.VisibilityOff, stringResource(subjectHide(subject)), stringResource(Res.string.moderation_hide_text), onHide)
    if (onAuthor != null) {
        val shown = authorHidden == true
        MenuRow(
            AppIcons.VisibilityOff,
            stringResource(if (shown) Res.string.moderation_author_unhide else Res.string.moderation_author_hide),
            stringResource(if (shown) Res.string.moderation_author_unhide_text else Res.string.moderation_author_hide_text),
            onAuthor,
        )
    }
    OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min).padding(top = 8.dp), shape = Radius.Control) {
        Text(stringResource(Res.string.moderation_cancel))
    }
}

/** The author's confirmation: what readers will see, and the honest limit of a list on Nostr. */
@Composable
internal fun AuthorHideContent(busy: Boolean, error: PublishError?, onConfirm: () -> Unit, onCancel: () -> Unit) {
    Text(stringResource(Res.string.moderation_author_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
    Text(stringResource(Res.string.moderation_author_body), style = MaterialTheme.typography.bodyLarge)
    Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(AppIcons.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Text(stringResource(Res.string.moderation_author_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    error?.let { Text(stringResource(errorText(it)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
    Button(onClick = onConfirm, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(stringResource(Res.string.moderation_author_confirm), modifier = Modifier.padding(start = if (busy) 8.dp else 0.dp))
    }
    TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min)) { Text(stringResource(Res.string.moderation_cancel)) }
}

private fun reasonText(r: ReportReason): StringResource = when (r) {
    ReportReason.SPAM -> Res.string.moderation_reason_spam
    ReportReason.ABUSE -> Res.string.moderation_reason_abuse
    ReportReason.FALSE_INFO -> Res.string.moderation_reason_false
    ReportReason.PRIVATE_PLACE -> Res.string.moderation_reason_private
    ReportReason.OTHER -> Res.string.moderation_reason_other
}

/** The report step: why, and the plain statement that the report is public and carries the name. */
@Composable
internal fun ReportContent(
    subject: ModerationSubject,
    reason: ReportReason,
    onReason: (ReportReason) -> Unit,
    canSend: Boolean,
    busy: Boolean,
    error: PublishError?,
    onSend: () -> Unit,
    onCancel: () -> Unit,
) {
    Text(stringResource(subjectReport(subject)), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
    Text(stringResource(Res.string.moderation_report_why), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.selectableGroup()) {
        ReportReason.entries.forEach { r ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = Touch.Min)
                    .selectable(selected = r == reason, role = Role.RadioButton, onClick = { onReason(r) }),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RadioButton(selected = r == reason, onClick = null)
                Text(stringResource(reasonText(r)), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
    Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(AppIcons.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Text(stringResource(Res.string.moderation_report_public), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (!canSend) Text(stringResource(Res.string.moderation_report_need_identity), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    error?.let { Text(stringResource(errorText(it)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
    Button(onClick = onSend, enabled = canSend && !busy, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(stringResource(if (busy) Res.string.moderation_report_sending else Res.string.moderation_report_send), modifier = Modifier.padding(start = if (busy) 8.dp else 0.dp))
    }
    TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min)) { Text(stringResource(Res.string.moderation_cancel)) }
}

@Composable
internal fun MuteContent(name: String, onMute: () -> Unit, onCancel: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Initial(name)
        Text(stringResource(Res.string.moderation_mute_title, name), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).semantics { heading() })
    }
    Text(stringResource(Res.string.moderation_mute_body), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
    Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(AppIcons.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Text(stringResource(Res.string.moderation_mute_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Button(onClick = onMute, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Glove), shape = Radius.Control) {
        Text(stringResource(Res.string.moderation_mute_confirm))
    }
    TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = Touch.Min)) { Text(stringResource(Res.string.moderation_cancel)) }
}

@Composable
private fun Initial(name: String) {
    Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        Text(
            name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

/** The ⋮ button that opens [ModerationSheet]. */
@Composable
fun ModerationMoreButton(onClick: () -> Unit) {
    androidx.compose.material3.IconButton(onClick = onClick, modifier = Modifier.size(Touch.Min)) {
        Icon(AppIcons.More, contentDescription = stringResource(Res.string.moderation_more), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * What stands in place of hidden content: dashed outline, why it is hidden, and one tap on
 * "Show anyway" (that time only, the caller keeps no memory of it). [reporters] is read for
 * [HiddenReason.REPORTED].
 */
@Composable
fun HiddenContent(subject: ModerationSubject, reason: HiddenReason, reporters: Int, onShow: () -> Unit, modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.outline
    Column(
        modifier.fillMaxWidth()
            .clip(Radius.Card)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .drawBehind {
                drawRoundRect(
                    line,
                    cornerRadius = CornerRadius(16.dp.toPx()),
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
                )
            }
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(AppIcons.VisibilityOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            Text(stringResource(subjectHidden(subject)), style = MaterialTheme.typography.titleSmall)
        }
        Text(
            when (reason) {
                HiddenReason.REPORTED -> stringResource(Res.string.moderation_hidden_reported, reporters)
                HiddenReason.MUTED -> stringResource(Res.string.moderation_hidden_muted)
                HiddenReason.HIDDEN_BY_YOU -> stringResource(Res.string.moderation_hidden_you)
                HiddenReason.HIDDEN_BY_AUTHOR -> stringResource(Res.string.moderation_hidden_author)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
        TextButton(onClick = onShow, modifier = Modifier.heightIn(min = Touch.Min)) { Text(stringResource(Res.string.moderation_show_anyway)) }
    }
}

/** The settings page: the switch and the list of muted people with Unmute. */
@Composable
fun ModerationSettingsPage(nostr: NostrService, rides: RideScreenState) {
    val data = nostr.moderation.data
    SubPage(stringResource(Res.string.moderation_title), onBack = { rides.back() }) {
        RowGroup {
            SwitchRow(AppIcons.VisibilityOff, stringResource(Res.string.moderation_hide_switch), stringResource(Res.string.moderation_hide_switch_text), data.hideReported) {
                nostr.moderation.setHideReported(it)
            }
            GroupDivider()
            SwitchRow(AppIcons.VisibilityOff, stringResource(Res.string.moderation_author_switch), stringResource(Res.string.moderation_author_switch_text), data.followAuthors) {
                nostr.moderation.setFollowAuthors(it)
            }
        }
        SectionLabel(stringResource(Res.string.moderation_muted_title, data.muted.size))
        if (data.muted.isEmpty()) {
            Text(stringResource(Res.string.moderation_muted_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            RowGroup {
                data.muted.forEachIndexed { i, person ->
                    if (i > 0) GroupDivider()
                    val name = person.name.ifBlank { nostr.displayName(person.pubkey) }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Initial(name)
                        Column(Modifier.weight(1f)) {
                            Text(name, style = MaterialTheme.typography.bodyLarge)
                            if (person.at > 0) Text(
                                stringResource(Res.string.moderation_muted_since, dateText(person.at)),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(onClick = { nostr.moderation.unmute(person.pubkey) }, modifier = Modifier.heightIn(min = Touch.Min), shape = Radius.Control) {
                            Text(stringResource(Res.string.moderation_unmute))
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(AppIcons.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Text(stringResource(Res.string.moderation_local_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Screenshot-test previews (#196): the report step and the placeholder, with no relay or key. */
@Composable
fun ModerationReportPreview() {
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ReportContent(ModerationSubject.COMMENT, ReportReason.SPAM, {}, canSend = true, busy = false, error = null, onSend = {}, onCancel = {})
    }
}

@Composable
fun HiddenContentPreview() {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HiddenContent(ModerationSubject.RIDE, HiddenReason.REPORTED, 3, onShow = {})
        HiddenContent(ModerationSubject.COMMENT, HiddenReason.MUTED, 0, onShow = {})
    }
}

/**
 * Keeps up the list of reports while a screen with shared content is open: reads who the user
 * follows and what they reported, at most every half hour. Does nothing with sharing off.
 */
@Composable
fun ModerationRefresh(nostr: NostrService?) {
    if (nostr == null || !nostr.data.enabled) return
    LaunchedEffect(nostr.data.signer?.pubkey, nostr.moderation.data.hideReported) { nostr.refreshModeration() }
}
