package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.social.Nip44
import io.github.nanunic9379.rideplan.social.NostrDraft
import io.github.nanunic9379.rideplan.social.NostrEvent
import io.github.nanunic9379.rideplan.social.SchnorrVerifier
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The decrypted "I am riding to you" notice (#893). Short names, like the other group messages. */
@Serializable
internal data class RidingToPayload(
    @SerialName("v") val version: Int,
    /** The sender's throwaway key. */
    @SerialName("pk") val pubkey: String,
    @SerialName("q") val sequence: Long,
    @SerialName("t") val sentAt: Long,
    /** The target's throwaway key: inside the ciphertext only, and tied to the tag so the notice cannot be redirected. */
    @SerialName("to") val target: String,
    @SerialName("re") val etaS: Int? = null,
    @SerialName("rd") val distanceM: Int? = null,
    /** 1 = the sender no longer rides to the target (arrived, cancelled, or the rider turned the switch off). */
    @SerialName("cl") val cleared: Int = 0,
    /** Member tag ([LiveGroupKeys.sign] of [macMessage]): a follow link cannot make a notice. */
    @SerialName("g") val tag: String? = null,
) {
    fun macMessage(): ByteArray =
        listOf("rideto", version, pubkey, sequence, sentAt, target, etaS ?: "-", distanceM ?: "-", cleared)
            .joinToString("|").encodeToByteArray()
}

/** A notice that was for this phone's rider: [riding] is null when it says the sender stopped riding to them. */
internal class RidingToHeard(val sender: String, val riding: RidingToMe?)

/**
 * "I am riding to you", readable by the rider it is for and nobody else (#893).
 *
 * The group key is the wrong key for this: every member holds it and could read who reaches whom.
 * So the payload is encrypted with a NIP-44 v2 conversation key from the ECDH of the sender's and
 * the target's throwaway keys (the ones they sign positions with, so the sender already knows the
 * target's public key from its positions). A member who is neither of the two cannot compute it.
 *
 * Its own kind (old apps do not subscribe to it) and the same outer shape as every group event:
 * the group's rotating topic tag and the sender's throwaway key as signer. The outer event holds
 * no tag naming the target, so a relay or another member cannot see who it is for; every member
 * who hears it tries one ECDH with the sender's key and drops it when it does not decrypt. The
 * rate is bounded by the sender ([RidingToSender]), so that costs nothing noticeable.
 *
 * A member tag inside the payload (under the write key) keeps a follower, who holds the read keys
 * and could compute the ECDH with a public key too, from inventing a notice.
 */
internal class RidingToCodec(private val keys: LiveGroupKeys, private val key: ThrowawayKey) {

    /** A notice for [target]; [riding] null = clear. Null when [target] is no key. */
    fun seal(target: String, riding: RidingToMe?, sequence: Long, now: Long): NostrEvent? {
        if (!keys.canWrite || !RidingToYou.isMemberId(target)) return null
        val shared = key.sharedX(target) ?: return null
        val payload = RidingToPayload(
            version = 1, pubkey = key.pubkey, sequence = sequence, sentAt = now, target = target,
            etaS = riding?.etaSeconds, distanceM = riding?.distanceM, cleared = if (riding == null) 1 else 0,
        )
        val signed = payload.copy(tag = keys.sign(payload.macMessage()))
        val content = Nip44.encrypt(json.encodeToString(RidingToPayload.serializer(), signed), Nip44.conversationKey(shared))
        val topic = keys.topic(LiveGroupKeys.windowOf(now))
        return key.sign(NostrDraft(KIND, listOf(listOf("t", topic)), content), now)
    }

    /** The notice in [event] when it is genuine, fresh, from a member and for this phone's rider; else null (including every notice for someone else). */
    fun open(event: NostrEvent, now: Long, guard: ReplayGuard, verifier: SchnorrVerifier): RidingToHeard? {
        if (event.kind != KIND || event.pubkey == key.pubkey || !keys.canWrite) return null
        val w = LiveGroupKeys.windowOf(now)
        val topic = event.tag("t") ?: return null
        if (topic != keys.topic(w) && topic != keys.topic(w - 1) && topic != keys.topic(w + 1)) return null
        if (!event.verify(verifier)) return null
        val shared = key.sharedX(event.pubkey) ?: return null
        val text = Nip44.decrypt(event.content, Nip44.conversationKey(shared)) ?: return null
        val p = runCatching { json.decodeFromString(RidingToPayload.serializer(), text) }.getOrNull() ?: return null
        if (p.version != 1 || p.pubkey != event.pubkey || !RidingToYou.forMe(p.target, key.pubkey)) return null
        if (p.tag == null || !keys.verifies(p.macMessage(), p.tag)) return null
        if (p.sentAt < now - MAX_AGE_SECONDS || p.sentAt > now + PositionCodec.MAX_FUTURE_SECONDS || p.sequence < 0) return null
        val riding = if (p.cleared == 1) null else RidingToYou.sane(p.etaS, p.distanceM) ?: return null
        if (!guard.accept(event.pubkey, p.sequence)) return null
        return RidingToHeard(event.pubkey, riding)
    }

    companion object {
        /** Ephemeral like [PositionCodec.KIND]; 24711 positions, 24712 pictures, 24713 renewals, 24714 presence requests. */
        const val KIND = 24715

        /** As old as a position may be (and the same clock skew is tolerated); the receiver's [RidingToSender.HOLD_MS] decides when it stops counting and the replay guard stops a replay. */
        const val MAX_AGE_SECONDS = 600L

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}

/**
 * What a rider sends about the member they ride to, at a bounded rate (#893): the first notice at
 * once, then one every [REFRESH_MS] (the receiver forgets a notice after [HOLD_MS]), at once again
 * when the target changes, and one clear when it ends. Pure bookkeeping, no clock and no sending.
 */
internal class RidingToSender {
    sealed interface Act {
        data class Notify(val target: String, val riding: RidingToMe) : Act
        data class Clear(val target: String) : Act
    }

    private var target: String? = null
    private var lastMs = 0L

    /** [to]: the target and figures to tell now (null = tell nothing). */
    fun next(to: Pair<String, RidingToMe>?, nowMs: Long): List<Act> {
        val out = ArrayList<Act>()
        val old = target
        if (old != null && old != to?.first) { out += Act.Clear(old); target = null }
        if (to != null && (target == null || nowMs - lastMs >= REFRESH_MS)) {
            out += Act.Notify(to.first, to.second)
            target = to.first
            lastMs = nowMs
        }
        return out
    }

    /** Forgets the target without a clear: for a private zone, where nothing is sent. */
    fun forget() { target = null }

    /** The clear to send when sharing ends or the notice is no longer allowed; null when nothing was told. */
    fun end(): Act.Clear? = target?.let { Act.Clear(it) }.also { target = null }

    companion object {
        const val REFRESH_MS = 15_000L

        /** How long the receiver keeps a notice without news: a refresh or two may be lost. */
        const val HOLD_MS = 50_000L
    }
}
