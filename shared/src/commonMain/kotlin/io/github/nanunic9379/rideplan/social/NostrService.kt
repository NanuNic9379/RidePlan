package io.github.nanunic9379.rideplan.social

import io.github.nanunic9379.rideplan.profile.savePhotoSpotAndShow
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.PhotoSpot
import io.github.nanunic9379.rideplan.ride.RideVersion
import io.github.nanunic9379.rideplan.ride.SharePreview
import io.github.nanunic9379.rideplan.route.RouteOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A signer app on the phone (NIP-55, e.g. Amber). RidePlan never sees the secret key (#3).
 * Every call opens the signer, so it only happens when the user taps.
 */
interface NostrSigner {
    /** A signer app is installed. */
    fun installed(): Boolean

    /** Asks for the user's public key; null if cancelled or no signer. */
    suspend fun connect(): SignerInfo?

    /**
     * Asks to sign [unsignedJson] (event [id]). Returns the signed event JSON or just the
     * 64-byte signature in hex, as signers answer; null if refused or cancelled.
     */
    suspend fun sign(unsignedJson: String, id: String, signer: SignerInfo): String?

    /** The signer app [packageName] is still on the phone (it may have been uninstalled). */
    fun isInstalled(packageName: String): Boolean = true
}

/** Why publishing stopped. */
enum class PublishError { DISABLED, NO_SIGNER, CANCELLED, BAD_SIGNATURE, NOTHING_TO_SHARE, TOO_BIG, NO_RELAYS, NOBODY_ACCEPTED, SIGNER_GONE }

sealed interface RelayListOutcome {
    data class Published(val accepted: Int, val total: Int) : RelayListOutcome
    data class Failed(val error: PublishError) : RelayListOutcome
}

/** Result of asking relays to delete a published ride (NIP-09). */
sealed interface UnpublishOutcome {
    data class Done(val accepted: Int, val total: Int) : UnpublishOutcome
    data class Failed(val error: PublishError) : UnpublishOutcome
}

sealed interface PublishOutcome {
    data class Done(val accepted: Int, val total: Int, val naddr: String) : PublishOutcome
    data class Failed(val error: PublishError) : PublishOutcome
}

/** Result of following a ride or checking it for a new version. */
sealed interface FollowOutcome {
    /** A newer version arrived (or the ride, the first time) and is saved as [savedId]. */
    data class Updated(val savedId: String, val version: Int) : FollowOutcome
    /** Relays have nothing newer than what is on the phone. */
    data class UpToDate(val savedId: String, val version: Int) : FollowOutcome
    /** No relay answered: the last version received stays. */
    data object NoAnswer : FollowOutcome
    /** Relays answered without a valid version of this ride. */
    data object NotFound : FollowOutcome
    /** The text is not the address of a RidePlan ride. */
    data object BadAddress : FollowOutcome
    /** The address contains a safe relay not configured or approved by the rider. */
    data class NeedsRelayApproval(val relay: String) : FollowOutcome
}

/** A followed ride that has a newer version than the one on the phone. */
data class FollowedCheck(val savedId: String, val version: Int)

/** Result of importing a public photographer spot by its `naddr`. */
sealed interface FollowPhotoSpotOutcome {
    data class Imported(val spot: PhotoSpot) : FollowPhotoSpotOutcome
    data object NoAnswer : FollowPhotoSpotOutcome
    data object NotFound : FollowPhotoSpotOutcome
    data object BadAddress : FollowPhotoSpotOutcome
    data object Disabled : FollowPhotoSpotOutcome
}

/**
 * Publishing rides and following them on Nostr (#3, #11), phase 1 of docs/social.md:
 * the key stays in a signer app, relays are public ones chosen by the user, no server of ours.
 * Called from the UI thread: the profile and these settings are Compose state.
 */
@Stable
class NostrService(
    val store: SocialStore,
    private val profile: ProfileStore,
    val signer: NostrSigner?,
    private val pool: RelayPool,
    private val verifier: SchnorrVerifier = Secp256k1Verifier,
) {
    val data: SocialData get() = store.data

    /** Ride groups (#197): local join/leave state, in the same never-backed-up file. */
    val groups: RideGroups = RideGroups(store, profile::time)

    /** Mute, hide and ask whether something is hidden (#196); local, nothing here touches a relay. */
    val moderation: Moderation = Moderation(store, profile::time)

    /** The key kept on this phone (#95), when this build can hold one. */
    private val local: LocalNostrSigner? get() = (signer as? SignerRouter)?.local

    val canCreateLocalKey: Boolean get() = local != null

    /** Uses the key on this phone, making it first if there is none. Only one signer is active. */
    suspend fun createLocalKey(): Boolean {
        if (data.signer != null) return false
        val info = local?.connect() ?: return false
        store.update { it.copy(signer = info) }
        return true
    }

    /** Deletes the key on this phone for good and stops using it. */
    fun deleteLocalKey() {
        local?.delete()
        if (data.signer?.isLocal == true) disconnectSigner()
    }

    /** The npub just restored, shown once on the Nostr settings (#96). */
    var restoredNotice by mutableStateOf<String?>(null)

    /** The key on this phone can be backed up: it is the active signer (#96). */
    val hasLocalKey: Boolean get() = data.signer?.isLocal == true && local != null

    fun setKeyBackup(on: Boolean) = store.update { it.copy(keyBackup = on) }

    /** The `ncryptsec` of the key on this phone (#96), or null. Runs the slow scrypt off the main thread. */
    suspend fun exportEncryptedKey(password: String): String? = withContext(Dispatchers.Default) {
        try {
            local?.encryptedBackup(password)
        } catch (e: Exception) {
            null
        }
    }

    /** The plain `nsec` of the key on this phone, for the Advanced page only (#96). */
    fun exportPlainKey(): String? = local?.plainKey()

    /** What opening a saved code gave (#96). */
    sealed interface RestoreOutcome {
        /** [secret] is held until [restoreKey] or [PendingRestore.discard]. */
        class Ready(val pending: PendingRestore) : RestoreOutcome
        data object WrongPassword : RestoreOutcome
        data object Invalid : RestoreOutcome
        data object TooHeavy : RestoreOutcome
    }

    /** A key opened from a backup that is not yet in use: nothing changes until the rider confirms. */
    class PendingRestore(internal val secret: ByteArray, val pubkey: String) {
        val npub: String get() = Nip19.npub(pubkey)
        fun discard() = secret.fill(0)
    }

    /** Opens a saved code with its password, off the main thread. Nothing is stored or sent. */
    suspend fun openKeyBackup(text: String, password: String): RestoreOutcome = withContext(Dispatchers.Default) {
        try {
            when (val opened = Nip49.decrypt(text, password)) {
                is Nip49.Opened.Key -> {
                    if (!isValidSecret(opened.secret)) {
                        opened.secret.fill(0)
                        RestoreOutcome.Invalid
                    } else RestoreOutcome.Ready(PendingRestore(opened.secret, publicKeyOf(opened.secret)))
                }
                Nip49.Opened.WrongPassword -> RestoreOutcome.WrongPassword
                Nip49.Opened.Invalid -> RestoreOutcome.Invalid
                Nip49.Opened.TooHeavy -> RestoreOutcome.TooHeavy
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Out of memory on a very costly code, or a library failure: say it is too heavy.
            RestoreOutcome.TooHeavy
        }
    }

    /**
     * The nickname the relays know for [pubkey], to show before a restore (#96); null when none is
     * found. Only a read of a public profile: the secret key never leaves the phone.
     */
    suspend fun profileNameOf(pubkey: String): String? {
        val relays = data.relays
        if (relays.isEmpty()) return null
        val now = profile.time()
        return try {
            val fetched = pool.fetch(NostrFilter(kinds = listOf(ProfileEvent.KIND), authors = listOf(pubkey), limit = 3), relays)
            fetched.events.asSequence()
                .filter { it.pubkey == pubkey && it.kind == ProfileEvent.KIND }
                .sortedByDescending { it.createdAt }
                .mapNotNull { ProfileEvent.parse(it, now, verifier) }
                .firstOrNull { it.nickname.isNotBlank() }?.nickname
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** Makes [pending] the identity of this phone, replacing the current key for good. */
    fun restoreKey(pending: PendingRestore): Boolean {
        val info = local?.replaceKey(pending.secret) ?: return false
        pending.discard()
        store.update { it.copy(signer = info) }
        return true
    }

    suspend fun connectSigner(): Boolean {
        if (data.signer != null) return false
        val info = signer?.connect() ?: return false
        if (signer?.isInstalled(info.packageName) == false) return false
        store.update { it.copy(signer = info) }
        return true
    }

    fun disconnectSigner() = store.update { it.copy(signer = null) }

    /** True, after forgetting it, when the connected signer app was uninstalled. */
    fun checkSigner(): Boolean {
        val info = data.signer ?: return false
        if (signer?.isInstalled(info.packageName) != false) return false
        disconnectSigner()
        return true
    }

    /** Publishes the configured relays as this account's NIP-65 read and write list. */
    suspend fun publishRelayList(): RelayListOutcome {
        if (!data.enabled) return RelayListOutcome.Failed(PublishError.DISABLED)
        if (checkSigner()) return RelayListOutcome.Failed(PublishError.SIGNER_GONE)
        val info = data.signer ?: return RelayListOutcome.Failed(PublishError.NO_SIGNER)
        val s = signer ?: return RelayListOutcome.Failed(PublishError.NO_SIGNER)
        val relays = data.relays.mapNotNull(Relays::normalize).distinct()
        if (relays.isEmpty()) return RelayListOutcome.Failed(PublishError.NO_RELAYS)
        val draft = Nip65.draft(relays)
        val createdAt = profile.time() / 1000
        val id = NostrEvent.idOf(draft, info.pubkey, createdAt)
        val answer = s.sign(draft.toUnsignedJson(createdAt, info.pubkey), id, info)
            ?: return RelayListOutcome.Failed(PublishError.CANCELLED)
        val event = Signing.signedEvent(answer, draft, info.pubkey, createdAt, verifier)
            ?: return RelayListOutcome.Failed(PublishError.BAD_SIGNATURE)
        val results = pool.publish(event, relays)
        val accepted = results.values.count { it == PublishResult.ACCEPTED }
        return if (accepted > 0) RelayListOutcome.Published(accepted, relays.size)
        else RelayListOutcome.Failed(PublishError.NOBODY_ACCEPTED)
    }

    fun updateProfile(change: (OwnProfile) -> OwnProfile) = store.update { it.copy(profile = change(it.profile)) }

    fun setShowAuthors(on: Boolean) = store.update { it.copy(showAuthors = on) }

    /**
     * Publishes the rider's profile (kind 0). It replaces the one on relays, so the current one is
     * read first and the fields RidePlan does not own (picture, bio) are kept. Only what the
     * rider filled in, and the links they switched on, go out. When no relay answers the read,
     * nothing is published: it would erase those fields.
     */
    suspend fun publishProfile(): RelayListOutcome {
        if (!data.enabled) return RelayListOutcome.Failed(PublishError.DISABLED)
        if (checkSigner()) return RelayListOutcome.Failed(PublishError.SIGNER_GONE)
        val info = data.signer ?: return RelayListOutcome.Failed(PublishError.NO_SIGNER)
        val s = signer ?: return RelayListOutcome.Failed(PublishError.NO_SIGNER)
        if (!data.profile.hasAnything) return RelayListOutcome.Failed(PublishError.NOTHING_TO_SHARE)
        val relays = data.relays
        if (relays.isEmpty()) return RelayListOutcome.Failed(PublishError.NO_RELAYS)
        val fetched = pool.fetch(NostrFilter(kinds = listOf(ProfileEvent.KIND), authors = listOf(info.pubkey), limit = 3), relays)
        if (fetched.answered == 0) return RelayListOutcome.Failed(PublishError.NOBODY_ACCEPTED)
        val previous = fetched.events
            .filter { ProfileEvent.content(it, info.pubkey, verifier) != null }
            .maxByOrNull { it.createdAt }?.content
        val draft = ProfileEvent.draft(data.profile, previous)
        val createdAt = profile.time() / 1000
        val id = NostrEvent.idOf(draft, info.pubkey, createdAt)
        val answer = s.sign(draft.toUnsignedJson(createdAt, info.pubkey), id, info)
            ?: return RelayListOutcome.Failed(PublishError.CANCELLED)
        val event = Signing.signedEvent(answer, draft, info.pubkey, createdAt, verifier)
            ?: return RelayListOutcome.Failed(PublishError.BAD_SIGNATURE)
        val results = pool.publish(event, relays)
        val accepted = results.values.count { it == PublishResult.ACCEPTED }
        return if (accepted > 0) RelayListOutcome.Published(accepted, relays.size)
        else RelayListOutcome.Failed(PublishError.NOBODY_ACCEPTED)
    }

    /**
     * The profile of ride author [pubkey]: the cached one if it is less than a day old, else read
     * from relays (and cached). Null when profiles are off, nothing is known or no relay answers;
     * the cached one is kept then.
     */
    suspend fun authorProfile(pubkey: String): AuthorProfile? {
        if (!data.enabled || !data.showAuthors) return null
        val cached = data.authorFor(pubkey)
        val now = profile.time()
        if (cached != null && now - cached.fetchedAt < AUTHOR_TTL_MS) return cached
        val relays = data.relays
        if (relays.isEmpty()) return cached
        val fetched = pool.fetch(NostrFilter(kinds = listOf(ProfileEvent.KIND), authors = listOf(pubkey), limit = 3), relays)
        if (fetched.answered == 0) return cached
        val fresh = fetched.events.asSequence()
            .filter { it.pubkey == pubkey && it.kind == ProfileEvent.KIND }
            .sortedByDescending { it.createdAt }
            .mapNotNull { ProfileEvent.parse(it, now, verifier) }
            .firstOrNull() ?: return cached
        store.update { it.withAuthor(fresh) }
        return fresh
    }

    /**
     * Publishes saved ride [savedId] as it would be shared ([preview]: private zones and
     * trimmed ends already applied). A new publish of the same ride replaces the old one on
     * relays (same address), so followers get the new version.
     */
    suspend fun publish(savedId: String, preview: SharePreview, options: RouteOptions?, summary: String): PublishOutcome {
        if (checkSigner()) return PublishOutcome.Failed(PublishError.SIGNER_GONE)
        val info = data.signer ?: return PublishOutcome.Failed(PublishError.NO_SIGNER)
        val s = signer ?: return PublishOutcome.Failed(PublishError.NO_SIGNER)
        if (preview.empty) return PublishOutcome.Failed(PublishError.NOTHING_TO_SHARE)
        val relays = data.relays
        if (relays.isEmpty()) return PublishOutcome.Failed(PublishError.NO_RELAYS)
        // Rides saved before versions existed get their first one now: the address needs it.
        val version = preview.ride.version ?: RideVersion.first(profile.time()).also { v ->
            profile.update { p -> p.copy(rides = p.rides.map { if (it.id == savedId && it.version == null) it.copy(version = v) else it }) }
        }
        val shared = preview.copy(ride = preview.ride.copy(version = version))
        val draft = runCatching { RideEvent.draft(shared, version.rideId, options, summary) }
            .getOrElse { return PublishOutcome.Failed(PublishError.TOO_BIG) }
        val createdAt = profile.time() / 1000
        val id = NostrEvent.idOf(draft, info.pubkey, createdAt)
        val answer = s.sign(draft.toUnsignedJson(createdAt, info.pubkey), id, info)
            ?: return PublishOutcome.Failed(PublishError.CANCELLED)
        val event = Signing.signedEvent(answer, draft, info.pubkey, createdAt, verifier)
            ?: return PublishOutcome.Failed(PublishError.BAD_SIGNATURE)
        val results = pool.publish(event, relays)
        val accepted = results.filterValues { it == PublishResult.ACCEPTED }.keys.toList()
        if (accepted.isEmpty()) return PublishOutcome.Failed(PublishError.NOBODY_ACCEPTED)
        val published = PublishedRide(savedId, info.pubkey, version.rideId, createdAt, version.number, accepted, id)
        store.update { it.withPublished(published) }
        return PublishOutcome.Done(accepted.size, relays.size, Nip19.naddr(published.address.copy(relays = accepted.take(2))))
    }

    /**
     * Asks the relays that accepted ride [savedId] to delete it (NIP-09 kind 5 with `e` and `a`
     * tags). Best effort: relays and other clients may keep copies. The ride is marked as not
     * published only when at least one relay took the request; otherwise nothing changes.
     */
    suspend fun unpublish(savedId: String): UnpublishOutcome {
        val published = data.publishedFor(savedId) ?: return UnpublishOutcome.Failed(PublishError.NOTHING_TO_SHARE)
        if (checkSigner()) return UnpublishOutcome.Failed(PublishError.SIGNER_GONE)
        val info = data.signer?.takeIf { it.pubkey == published.pubkey } ?: return UnpublishOutcome.Failed(PublishError.NO_SIGNER)
        val s = signer ?: return UnpublishOutcome.Failed(PublishError.NO_SIGNER)
        val relays = (published.relays + data.relays).distinct()
        if (relays.isEmpty()) return UnpublishOutcome.Failed(PublishError.NO_RELAYS)
        val draft = Nip09.draft(published.address, published.eventId)
        val createdAt = profile.time() / 1000
        val id = NostrEvent.idOf(draft, info.pubkey, createdAt)
        val answer = s.sign(draft.toUnsignedJson(createdAt, info.pubkey), id, info)
            ?: return UnpublishOutcome.Failed(PublishError.CANCELLED)
        val event = Signing.signedEvent(answer, draft, info.pubkey, createdAt, verifier)
            ?: return UnpublishOutcome.Failed(PublishError.BAD_SIGNATURE)
        val results = pool.publish(event, relays)
        val accepted = results.values.count { it == PublishResult.ACCEPTED }
        if (accepted == 0) return UnpublishOutcome.Failed(PublishError.NOBODY_ACCEPTED)
        store.update { it.withoutPublished(savedId) }
        return UnpublishOutcome.Done(accepted, relays.size)
    }

    /** Publishes only the spot fields the photographer selected; its exact coordinates are public. */
    suspend fun publishPhotoSpot(spot: PhotoSpot): PublishOutcome {
        if (!data.enabled) return PublishOutcome.Failed(PublishError.DISABLED)
        if (checkSigner()) return PublishOutcome.Failed(PublishError.SIGNER_GONE)
        val info = data.signer ?: return PublishOutcome.Failed(PublishError.NO_SIGNER)
        val s = signer ?: return PublishOutcome.Failed(PublishError.NO_SIGNER)
        val relays = data.relays
        if (relays.isEmpty()) return PublishOutcome.Failed(PublishError.NO_RELAYS)
        val draft = runCatching { PhotoSpotEvent.draft(spot) }.getOrElse { return PublishOutcome.Failed(PublishError.NOTHING_TO_SHARE) }
        val createdAt = profile.time() / 1000
        val id = NostrEvent.idOf(draft, info.pubkey, createdAt)
        val answer = s.sign(draft.toUnsignedJson(createdAt, info.pubkey), id, info)
            ?: return PublishOutcome.Failed(PublishError.CANCELLED)
        val event = Signing.signedEvent(answer, draft, info.pubkey, createdAt, verifier)
            ?: return PublishOutcome.Failed(PublishError.BAD_SIGNATURE)
        val results = pool.publish(event, relays)
        val accepted = results.filterValues { it == PublishResult.ACCEPTED }.keys.toList()
        if (accepted.isEmpty()) return PublishOutcome.Failed(PublishError.NOBODY_ACCEPTED)
        val published = PublishedPhotoSpot(spot.id, info.pubkey, spot.id, createdAt, accepted)
        store.update { it.withPublishedPhotoSpot(published) }
        return PublishOutcome.Done(accepted.size, relays.size, Nip19.naddr(published.address.copy(relays = accepted.take(2))))
    }

    /** Fetches, verifies, and saves a public photographer spot shared by another rider. */
    suspend fun followPhotoSpot(text: String): FollowPhotoSpotOutcome {
        if (!data.enabled) return FollowPhotoSpotOutcome.Disabled
        val address = Nip19.parseNaddr(text)?.takeIf { it.kind == PhotoSpotEvent.KIND && it.d.isNotBlank() }
            ?: return FollowPhotoSpotOutcome.BadAddress
        val relays = Relays.forReading(data.relays, address.relays, data.approvedRelayHints)
        if (relays.isEmpty()) return FollowPhotoSpotOutcome.NoAnswer
        val fetched = pool.fetch(NostrFilter.of(address), relays)
        if (fetched.answered == 0) return FollowPhotoSpotOutcome.NoAnswer
        val spot = fetched.events.asSequence()
            .filter { it.kind == address.kind && it.pubkey == address.pubkey && it.tag("d") == address.d && it.verify(verifier) }
            .sortedByDescending { it.createdAt }
            .mapNotNull(PhotoSpotEvent::parse)
            .firstOrNull() ?: return FollowPhotoSpotOutcome.NotFound
        val saved = spot.copy(sourceAddress = Nip19.naddr(address.copy(relays = relays.take(2))))
        profile.update { it.savePhotoSpotAndShow(saved) }
        return FollowPhotoSpotOutcome.Imported(saved)
    }

    /** Follows the ride at [text] (an `naddr`): fetches it and saves it in "Received". */
    suspend fun follow(text: String): FollowOutcome {
        val address = Nip19.parseNaddr(text)?.takeIf { it.kind == RideEvent.KIND } ?: return FollowOutcome.BadAddress
        val existing = profile.data.rides.firstOrNull { it.version?.rideId == address.d }
        val known = existing?.let { data.followedFor(it.id) }
        return check(address, existing?.id, known)
    }

    /** Looks for a newer version of followed ride [savedId]; does nothing if it is not followed. */
    suspend fun checkUpdate(savedId: String): FollowOutcome? {
        val followed = data.followedFor(savedId) ?: return null
        return check(followed.address, savedId, followed)
    }

    private suspend fun check(address: NostrAddress, savedId: String?, known: FollowedRide?): FollowOutcome {
        val pendingHint = Relays.firstUnapprovedHint(data.relays, address.relays, data.approvedRelayHints)
        if (pendingHint != null) return FollowOutcome.NeedsRelayApproval(pendingHint)
        val relays = Relays.forReading(data.relays, address.relays, data.approvedRelayHints)
        if (relays.isEmpty()) return FollowOutcome.NoAnswer
        val authorList = pool.fetch(
            NostrFilter(kinds = listOf(Nip65.KIND), authors = listOf(address.pubkey), limit = 5),
            relays,
        ).events.asSequence()
            .filter { it.kind == Nip65.KIND && it.pubkey == address.pubkey }
            .sortedByDescending { it.createdAt }
            .mapNotNull { Nip65.writeRelays(it, verifier) }
            .firstOrNull()
        if (authorList != null) {
            val pendingAuthorRelay = Relays.firstUnapprovedHint(relays, authorList, data.approvedRelayHints)
            if (pendingAuthorRelay != null) return FollowOutcome.NeedsRelayApproval(pendingAuthorRelay)
        }
        val readRelays = (relays + authorList.orEmpty()).distinct().take(Relays.MAX * 2)
        val fetched = pool.fetch(NostrFilter.of(address), readRelays)
        return settle(address, savedId, known, fetched.events, fetched.answered > 0)
    }

    /**
     * What a check found, as the outcome for one ride. With [apply] false nothing is saved (the
     * background check only looks): a newer version is reported but the ride stays as it is.
     */
    private fun settle(address: NostrAddress, savedId: String?, known: FollowedRide?, events: List<NostrEvent>, answered: Boolean, apply: Boolean = true): FollowOutcome {
        val current = savedId?.let { id -> profile.data.rides.firstOrNull { it.id == id }?.version }
        val now = profile.time()
        return when (val outcome = RideUpdates.pick(address, events, answered, current, verifier)) {
            RideUpdates.Outcome.NoAnswer -> FollowOutcome.NoAnswer
            RideUpdates.Outcome.NotFound -> FollowOutcome.NotFound
            is RideUpdates.Outcome.UpToDate -> {
                val id = savedId ?: return FollowOutcome.NotFound
                if (apply) remember(address, id, known, outcome.best, now)
                FollowOutcome.UpToDate(id, current?.number ?: outcome.best.version.number)
            }
            is RideUpdates.Outcome.Newer -> {
                if (!apply) return FollowOutcome.Updated(savedId ?: return FollowOutcome.NotFound, outcome.best.version.number)
                var newId = savedId
                profile.update { p ->
                    val (d, id) = p.receive(outcome.best.shared.ride, now, data.authorFor(outcome.best.event.pubkey)?.nickname.orEmpty())
                    newId = id
                    d
                }
                val id = newId ?: return FollowOutcome.NotFound
                remember(address, id, known, outcome.best, now)
                FollowOutcome.Updated(id, outcome.best.version.number)
            }
        }
    }

    /**
     * Checks every followed ride with one connection and one REQ per relay (#161), and says which
     * have a newer version. Only the rider's own relays and the hints they approved are used, and
     * the rides are not changed: the rider opens one to receive it. Used by the daily check (#160).
     */
    suspend fun checkFollowed(): List<FollowedCheck> {
        val d = data
        if (!d.enabled) return emptyList()
        val rides = d.followed.filter { f -> profile.data.rides.any { it.id == f.savedId } }
        if (rides.isEmpty()) return emptyList()
        val relays = rides.flatMap { Relays.forReading(d.relays, it.hints, d.approvedRelayHints) }.distinct().take(Relays.MAX * 2)
        if (relays.isEmpty()) return emptyList()
        val fetched = pool.fetchAll(rides.map { NostrFilter.of(it.address) }, relays)
        return rides.mapNotNull { f ->
            val mine = fetched.events.filter { it.pubkey == f.pubkey && it.tag("d") == f.d }
            val outcome = settle(f.address, f.savedId, f, mine, fetched.answered > 0, apply = false)
            (outcome as? FollowOutcome.Updated)?.let { FollowedCheck(f.savedId, it.version) }
        }
    }

    private fun remember(address: NostrAddress, savedId: String, known: FollowedRide?, best: RideUpdates.Candidate, now: Long) {
        val keep = known?.takeIf { it.lastVersion > best.version.number }
        store.update {
            it.withFollowed(
                FollowedRide(
                    savedId = savedId,
                    kind = address.kind,
                    pubkey = address.pubkey,
                    d = address.d,
                    hints = address.relays.mapNotNull(Relays::normalize).ifEmpty { known?.hints.orEmpty() },
                    lastEvent = keep?.lastEvent ?: best.event.toJson(),
                    lastVersion = keep?.lastVersion ?: best.version.number,
                    checkedAt = now,
                ),
            )
        }
    }

    /**
     * Moderation hook (#196): comments and ratings of other riders pass through this before they are
     * counted or shown. It asks [moderation]: muted people, single items hidden here, and what 3 or
     * more people you follow reported (when that switch is on).
     */
    var contentFilter: FeedbackFilter = FeedbackFilter.moderated(moderation)

    /** Signs [draft] with the connected signer and sends it to [relays]; for what the rider writes in the app (#194, #195). */
    internal suspend fun signAndPublish(draft: NostrDraft, relays: List<String>): SignedPublish {
        if (!data.enabled) return SignedPublish.Failed(PublishError.DISABLED)
        if (checkSigner()) return SignedPublish.Failed(PublishError.SIGNER_GONE)
        val info = data.signer ?: return SignedPublish.Failed(PublishError.NO_SIGNER)
        val s = signer ?: return SignedPublish.Failed(PublishError.NO_SIGNER)
        if (relays.isEmpty()) return SignedPublish.Failed(PublishError.NO_RELAYS)
        val createdAt = profile.time() / 1000
        val id = NostrEvent.idOf(draft, info.pubkey, createdAt)
        val answer = s.sign(draft.toUnsignedJson(createdAt, info.pubkey), id, info)
            ?: return SignedPublish.Failed(PublishError.CANCELLED)
        val event = Signing.signedEvent(answer, draft, info.pubkey, createdAt, verifier)
            ?: return SignedPublish.Failed(PublishError.BAD_SIGNATURE)
        val results = pool.publish(event, relays)
        val accepted = results.filterValues { it == PublishResult.ACCEPTED }.keys.toList()
        if (accepted.isEmpty()) return SignedPublish.Failed(PublishError.NOBODY_ACCEPTED)
        return SignedPublish.Done(event, accepted, relays.size)
    }

    /** Events from relays with a valid signature only, with the answers counted. */
    internal suspend fun fetchVerified(filter: NostrFilter, relays: List<String>, maxEvents: Int): Pair<List<NostrEvent>, Int> {
        val fetched = pool.fetch(filter, relays, maxEvents)
        return fetched.events.filter { it.verify(verifier) }.distinctBy { it.id } to fetched.answered
    }

    internal fun nowMs(): Long = profile.time()

    fun setEnabled(on: Boolean) = store.update { it.copy(enabled = on) }

    /** The daily check of followed rides (#160). */
    fun setDailyCheck(on: Boolean) = store.update { it.copy(dailyCheck = on) }

    /** Relay traffic through a SOCKS proxy such as Orbot (#161). */
    fun setProxyEnabled(on: Boolean) = store.update { it.copy(proxyEnabled = on) }

    /** Keeps what was typed, even half-finished; [SocialData.relayProxy] says whether it is usable. */
    fun setProxy(host: String, port: Int) = store.update { it.copy(proxyHost = host.trim().take(253), proxyPort = port) }

    /** False when [text] is not a valid relay, is already there, or the list is full. */
    fun addRelay(text: String): Boolean {
        val list = Relays.add(data.relays, text) ?: return false
        store.update { it.copy(relays = list) }
        return true
    }

    fun removeRelay(url: String) = store.update { it.copy(relays = it.relays - url) }

    fun resetRelays() = store.update { it.copy(relays = Relays.DEFAULTS.map { d -> d.url }, approvedRelayHints = emptyList()) }

    /** The rider explicitly allowed a safe external hint; store only its origin, never its path. */
    fun approveRelayHint(url: String): Boolean {
        val safe = Relays.safeHint(url) ?: return false
        val origin = Relays.origin(safe) ?: return false
        store.update { it.copy(approvedRelayHints = (it.approvedRelayHints + origin).distinct()) }
        return true
    }

    fun removeApprovedRelayHint(origin: String) = store.update {
        it.copy(approvedRelayHints = it.approvedRelayHints - origin)
    }

    /**
     * Publishes a public NIP-56 report (kind 1984) of the event [eventId] or the ride at
     * [coordinate] written by [author]. It carries the reporter's key and stays on relays.
     */
    suspend fun report(author: String, reason: ReportReason, eventId: String? = null, coordinate: String? = null): RelayListOutcome {
        if (!data.enabled) return RelayListOutcome.Failed(PublishError.DISABLED)
        if (checkSigner()) return RelayListOutcome.Failed(PublishError.SIGNER_GONE)
        val info = data.signer ?: return RelayListOutcome.Failed(PublishError.NO_SIGNER)
        val s = signer ?: return RelayListOutcome.Failed(PublishError.NO_SIGNER)
        val relays = data.relays.mapNotNull(Relays::normalize).distinct()
        if (relays.isEmpty()) return RelayListOutcome.Failed(PublishError.NO_RELAYS)
        val draft = runCatching { Nip56.draft(author, reason, eventId, coordinate) }.getOrNull()
            ?: return RelayListOutcome.Failed(PublishError.NOTHING_TO_SHARE)
        val createdAt = profile.time() / 1000
        val id = NostrEvent.idOf(draft, info.pubkey, createdAt)
        val answer = s.sign(draft.toUnsignedJson(createdAt, info.pubkey), id, info)
            ?: return RelayListOutcome.Failed(PublishError.CANCELLED)
        val event = Signing.signedEvent(answer, draft, info.pubkey, createdAt, verifier)
            ?: return RelayListOutcome.Failed(PublishError.BAD_SIGNATURE)
        val results = pool.publish(event, relays)
        val accepted = results.values.count { it == PublishResult.ACCEPTED }
        return if (accepted > 0) RelayListOutcome.Published(accepted, relays.size)
        else RelayListOutcome.Failed(PublishError.NOBODY_ACCEPTED)
    }

    /**
     * Reads who the user follows (NIP-02) and what those people reported (NIP-56), at most every
     * [REFRESH_MS] unless [force]. Nothing is read when sharing is off, there is no identity or
     * the hiding switch is off; a relay that does not answer leaves the last list as it was.
     */
    suspend fun refreshModeration(force: Boolean = false) {
        val m = data.moderation
        if (!data.enabled || !m.hideReported) return
        val me = data.signer?.pubkey ?: return
        val relays = data.relays
        if (relays.isEmpty()) return
        val now = profile.time()
        if (!force && now - m.refreshedAt < REFRESH_MS) return
        try {
            val list = pool.fetch(NostrFilter(kinds = listOf(Nip02.KIND), authors = listOf(me), limit = 3), relays)
            if (list.answered == 0) return
            val follows = list.events.asSequence()
                .filter { it.kind == Nip02.KIND && it.pubkey == me && it.verify(verifier) }
                .maxByOrNull { it.createdAt }
                ?.let { Nip02.follows(it) }
            val known = follows ?: m.follows
            val reports = known.take(MAX_FOLLOWS_READ).chunked(REPORT_CHUNK).flatMap { chunk ->
                val got = pool.fetch(NostrFilter(kinds = listOf(Nip56.KIND), authors = chunk, limit = REPORTS_PER_CHUNK), relays, maxEvents = REPORTS_PER_CHUNK)
                Nip56.seen(got.events, chunk.toHashSet(), verifier)
            }
            moderation.saveRefresh(follows, reports, now)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A relay failed halfway: keep what was known.
        }
    }

    fun unfollow(savedId: String) = store.update { it.copy(followed = it.followed.filter { f -> f.savedId != savedId }) }
}

private const val AUTHOR_TTL_MS = 24L * 60 * 60 * 1000
private const val REFRESH_MS = 30L * 60 * 1000
private const val MAX_FOLLOWS_READ = 500
private const val REPORT_CHUNK = 100
private const val REPORTS_PER_CHUNK = 300

/** What the signer answers, turned into an event that is checked before it leaves the phone. */
object Signing {
    /**
     * [answer]: a signed event JSON or a hex signature. The result must have exactly the content
     * that was asked to be signed, by [pubkey], with a valid signature; otherwise null.
     */
    fun signedEvent(answer: String, draft: NostrDraft, pubkey: String, createdAt: Long, verifier: SchnorrVerifier): NostrEvent? {
        val id = NostrEvent.idOf(draft, pubkey, createdAt)
        val a = answer.trim()
        val event = if (a.startsWith("{")) {
            NostrEvent.parse(a)?.takeIf {
                it.pubkey == pubkey && it.createdAt == createdAt && it.kind == draft.kind && it.tags == draft.tags && it.content == draft.content
            }
        } else {
            a.lowercase().takeIf { it.unhex(64) != null }?.let { NostrEvent(id, pubkey, createdAt, draft.kind, draft.tags, draft.content, it) }
        } ?: return null
        return event.takeIf { it.id == id && it.verify(verifier) }
    }
}
