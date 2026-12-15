package io.github.nanunic9379.rideplan.social

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.personal.NoteCard
import io.github.nanunic9379.rideplan.personal.RowGroup
import io.github.nanunic9379.rideplan.personal.SectionLabel
import io.github.nanunic9379.rideplan.personal.SwitchRow
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.nostr_author_open
import io.github.nanunic9379.rideplan.resources.nostr_profile_authors
import io.github.nanunic9379.rideplan.resources.nostr_profile_authors_text
import io.github.nanunic9379.rideplan.resources.nostr_profile_bike
import io.github.nanunic9379.rideplan.resources.nostr_profile_facebook
import io.github.nanunic9379.rideplan.resources.nostr_profile_instagram
import io.github.nanunic9379.rideplan.resources.nostr_profile_intro
import io.github.nanunic9379.rideplan.resources.nostr_profile_link_hint
import io.github.nanunic9379.rideplan.resources.nostr_profile_link_invalid
import io.github.nanunic9379.rideplan.resources.nostr_profile_nickname
import io.github.nanunic9379.rideplan.resources.nostr_profile_privacy
import io.github.nanunic9379.rideplan.resources.nostr_profile_privacy_title
import io.github.nanunic9379.rideplan.resources.nostr_profile_publish
import io.github.nanunic9379.rideplan.resources.nostr_profile_published
import io.github.nanunic9379.rideplan.resources.nostr_profile_publishing
import io.github.nanunic9379.rideplan.resources.nostr_profile_title
import io.github.nanunic9379.rideplan.resources.nostr_profile_website
import io.github.nanunic9379.rideplan.ui.AppIcons
import io.github.nanunic9379.rideplan.ui.Touch
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** "Your profile" in the Nostr settings (#193): everything is empty or off until the rider fills it in. */
@Composable
internal fun NostrProfileSection(nostr: NostrService) {
    val data = nostr.data
    val own = data.profile
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<RelayListOutcome?>(null) }

    SectionLabel(stringResource(Res.string.nostr_profile_title))
    Text(stringResource(Res.string.nostr_profile_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedTextField(
        value = own.nickname,
        onValueChange = { v -> nostr.updateProfile { it.copy(nickname = v.take(ProfileEvent.MAX_NAME)) } },
        label = { Text(stringResource(Res.string.nostr_profile_nickname)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = own.bike,
        onValueChange = { v -> nostr.updateProfile { it.copy(bike = v.take(ProfileEvent.MAX_BIKE)) } },
        label = { Text(stringResource(Res.string.nostr_profile_bike)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    LinkField(stringResource(Res.string.nostr_profile_instagram), own.shareInstagram, own.instagram, ProfileLink.INSTAGRAM,
        onSwitch = { on -> nostr.updateProfile { it.copy(shareInstagram = on) } },
        onText = { v -> nostr.updateProfile { it.copy(instagram = v) } })
    LinkField(stringResource(Res.string.nostr_profile_facebook), own.shareFacebook, own.facebook, ProfileLink.FACEBOOK,
        onSwitch = { on -> nostr.updateProfile { it.copy(shareFacebook = on) } },
        onText = { v -> nostr.updateProfile { it.copy(facebook = v) } })
    LinkField(stringResource(Res.string.nostr_profile_website), own.shareWebsite, own.website, ProfileLink.WEBSITE,
        onSwitch = { on -> nostr.updateProfile { it.copy(shareWebsite = on) } },
        onText = { v -> nostr.updateProfile { it.copy(website = v) } })
    if (own.publicLinks.isNotEmpty()) {
        NoteCard(
            AppIcons.Warning,
            stringResource(Res.string.nostr_profile_privacy),
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            title = stringResource(Res.string.nostr_profile_privacy_title),
        )
    }
    TextButton(
        onClick = {
            busy = true
            scope.launch {
                outcome = nostr.publishProfile()
                busy = false
            }
        },
        enabled = data.enabled && data.signer != null && own.hasAnything && !busy,
        modifier = Modifier.heightIn(min = Touch.Min),
    ) {
        Text(stringResource(if (busy) Res.string.nostr_profile_publishing else Res.string.nostr_profile_publish))
    }
    when (val o = outcome) {
        is RelayListOutcome.Published -> Text(stringResource(Res.string.nostr_profile_published, o.accepted, o.total), style = MaterialTheme.typography.bodyMedium)
        is RelayListOutcome.Failed -> Text(stringResource(errorText(o.error)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        null -> {}
    }
    RowGroup {
        SwitchRow(AppIcons.Person, stringResource(Res.string.nostr_profile_authors), stringResource(Res.string.nostr_profile_authors_text), data.showAuthors) { nostr.setShowAuthors(it) }
    }
}

@Composable
private fun LinkField(title: String, on: Boolean, text: String, kind: String, onSwitch: (Boolean) -> Unit, onText: (String) -> Unit) {
    RowGroup { SwitchRow(AppIcons.Share, title, null, on) { onSwitch(it) } }
    if (on) {
        val invalid = text.isNotBlank() && ProfileEvent.link(kind, text) == null
        OutlinedTextField(
            value = text,
            onValueChange = { onText(it.take(200)) },
            label = { Text(stringResource(Res.string.nostr_profile_link_hint)) },
            singleLine = true,
            isError = invalid,
            supportingText = if (invalid) ({ Text(stringResource(Res.string.nostr_profile_link_invalid)) }) else null,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * The author of a followed ride (#193): a small round placeholder with their initial (no photo is
 * loaded from third-party servers), "nickname · bike" and their links. Nothing shows when no
 * profile is known; the profile is read once a day and cached.
 */
@Composable
internal fun AuthorProfileLine(nostr: NostrService, pubkey: String, openUrl: ((String) -> Unit)?) {
    if (!nostr.data.showAuthors) return
    var author by remember(pubkey) { mutableStateOf(nostr.data.authorFor(pubkey)) }
    LaunchedEffect(pubkey) { nostr.authorProfile(pubkey)?.let { author = it } }
    val a = author?.takeUnless { it.isEmpty } ?: return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            val initial = a.nickname.firstOrNull()?.uppercaseChar()
            if (initial != null) Text(initial.toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            else Icon(AppIcons.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(listOf(a.nickname, a.bike).filter { it.isNotEmpty() }.joinToString(" · "), style = MaterialTheme.typography.titleSmall)
            if (openUrl != null && a.links.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    a.links.forEach { link ->
                        TextButton(onClick = { openUrl(link.url) }, modifier = Modifier.heightIn(min = Touch.Min)) {
                            Text(stringResource(Res.string.nostr_author_open, linkName(link)))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun linkName(link: ProfileLink): String = when (link.kind) {
    ProfileLink.INSTAGRAM -> "Instagram"
    ProfileLink.FACEBOOK -> "Facebook"
    else -> link.value.substringBefore('/')
}
