package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.social.Nip44
import io.github.nanunic9379.rideplan.social.NostrDraft
import io.github.nanunic9379.rideplan.social.NostrEvent
import io.github.nanunic9379.rideplan.social.SchnorrVerifier
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The decrypted "this group's link was renewed" message; the new link is never in it. */
@Serializable
internal data class RenewedPayload(
    @SerialName("v") val version: Int,
    @SerialName("pk") val pubkey: String,
    @SerialName("t") val sentAt: Long,
    /** Always 1: tells this message apart from a position under the same keys. */
    @SerialName("rn") val renewed: Int,
    @SerialName("g") val tag: String,
) {
    fun macMessage(): ByteArray = listOf("renewed", version, pubkey, sentAt).joinToString("|").encodeToByteArray()
}

/**
 * The best-effort message the organiser publishes on the old link when they make a new one: the
 * riders still listening on it can then say "ask the organiser for the new link" instead of just
 * seeing nobody. Same encryption, topic and throwaway-key signing as a position, but another
 * kind and a member tag that followers cannot make, so a follow link cannot announce a renewal.
 * Relays do not store it: a rider who was not listening at that moment never hears it.
 */
internal class RenewedNoticeCodec(private val keys: LiveGroupKeys, private val key: ThrowawayKey) {

    fun seal(now: Long): NostrEvent {
        val payload = RenewedPayload(1, key.pubkey, now, 1, "")
        val signed = payload.copy(tag = keys.sign(payload.macMessage()))
        val content = Nip44.encrypt(json.encodeToString(RenewedPayload.serializer(), signed), keys.conversationKey)
        val topic = keys.topic(LiveGroupKeys.windowOf(now))
        return key.sign(NostrDraft(KIND, listOf(listOf("t", topic)), content), now)
    }

    /** True when [event] is a genuine renewal notice from a member of this group. */
    fun open(event: NostrEvent, now: Long, verifier: SchnorrVerifier): Boolean {
        if (event.kind != KIND || !keys.canWrite) return false
        val w = LiveGroupKeys.windowOf(now)
        val topic = event.tag("t") ?: return false
        if (topic != keys.topic(w) && topic != keys.topic(w - 1) && topic != keys.topic(w + 1)) return false
        if (!event.verify(verifier)) return false
        val text = Nip44.decrypt(event.content, keys.conversationKey) ?: return false
        val p = runCatching { json.decodeFromString(RenewedPayload.serializer(), text) }.getOrNull() ?: return false
        if (p.version != 1 || p.renewed != 1 || p.pubkey != event.pubkey) return false
        if (p.sentAt < now - PositionCodec.MAX_AGE_SECONDS || p.sentAt > now + PositionCodec.MAX_FUTURE_SECONDS) return false
        return keys.verifies(p.macMessage(), p.tag)
    }

    companion object {
        /** Ephemeral like [PositionCodec.KIND] (relays forward and do not store); 24712 is [PictureCodec.KIND]. */
        const val KIND = 24713

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}
