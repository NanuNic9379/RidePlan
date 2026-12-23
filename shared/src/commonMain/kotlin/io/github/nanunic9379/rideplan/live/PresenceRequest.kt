package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.social.Nip44
import io.github.nanunic9379.rideplan.social.NostrDraft
import io.github.nanunic9379.rideplan.social.NostrEvent
import io.github.nanunic9379.rideplan.social.SchnorrVerifier
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The decrypted "who is there?" request (#861); it carries no position and no name. */
@Serializable
internal data class PresenceRequestPayload(
    @SerialName("v") val version: Int,
    @SerialName("pk") val pubkey: String,
    @SerialName("t") val sentAt: Long,
    /** Always 1: marks the message as a request. */
    @SerialName("wh") val who: Int,
)

/**
 * "Who is sharing right now?": sent by a rider who starts listening to a group, because positions
 * are ephemeral (no replay) and a rider who stands still sends only once a minute. Every member who
 * is sharing answers at once with a normal position ([LiveShareHub] decides, with the usual private
 * zone and precision rules). Same encryption, topic and throwaway-key signing as a position, but its
 * own kind: apps from before this one do not subscribe to the kind, so they never see it. It asks
 * for nothing but an answer a member would send anyway, so followers (who cannot make a member tag)
 * may send it too.
 */
internal class PresenceRequestCodec(private val keys: LiveGroupKeys, private val key: ThrowawayKey) {

    fun seal(now: Long): NostrEvent {
        val payload = PresenceRequestPayload(1, key.pubkey, now, 1)
        val content = Nip44.encrypt(json.encodeToString(PresenceRequestPayload.serializer(), payload), keys.conversationKey)
        val topic = keys.topic(LiveGroupKeys.windowOf(now))
        return key.sign(NostrDraft(KIND, listOf(listOf("t", topic)), content), now)
    }

    /** True when [event] is a genuine, fresh request on this group's topic. */
    fun open(event: NostrEvent, now: Long, verifier: SchnorrVerifier): Boolean {
        if (event.kind != KIND) return false
        val w = LiveGroupKeys.windowOf(now)
        val topic = event.tag("t") ?: return false
        if (topic != keys.topic(w) && topic != keys.topic(w - 1) && topic != keys.topic(w + 1)) return false
        if (!event.verify(verifier)) return false
        val text = Nip44.decrypt(event.content, keys.conversationKey) ?: return false
        val p = runCatching { json.decodeFromString(PresenceRequestPayload.serializer(), text) }.getOrNull() ?: return false
        if (p.version != 1 || p.who != 1 || p.pubkey != event.pubkey) return false
        return p.sentAt >= now - MAX_AGE_SECONDS && p.sentAt <= now + PositionCodec.MAX_FUTURE_SECONDS
    }

    companion object {
        /** Ephemeral like [PositionCodec.KIND]; 24711 positions, 24712 pictures, 24713 renewal notices. */
        const val KIND = 24714

        /** An answer is only worth it now: an old request is dropped. */
        const val MAX_AGE_SECONDS = 30L

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}
