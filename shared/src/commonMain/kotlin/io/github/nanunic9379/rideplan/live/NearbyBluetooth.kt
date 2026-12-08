package io.github.nanunic9379.rideplan.live

import androidx.compose.runtime.Stable
import io.github.nanunic9379.rideplan.social.Nip44
import io.github.nanunic9379.rideplan.social.hex
import io.github.nanunic9379.rideplan.social.unhex
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * One Bluetooth advertisement heard nearby (#201): the 128-bit service id it was sent under
 * ([serviceId], 16 bytes) and its service data ([data]). Nothing else of the radio packet (address,
 * signal strength, name) is handed over: it is not needed and must not end up anywhere.
 */
class NearbyAdvert(val serviceId: ByteArray, val data: ByteArray)

/** What the phone's Bluetooth can do for positions between nearby bikes right now (#201). */
enum class NearbyState {
    READY,
    /** Bluetooth is turned off in the phone's settings. */
    BLUETOOTH_OFF,
    /** The rider has not allowed the app to find and advertise to nearby devices. */
    NO_PERMISSION,
    /** No Bluetooth LE extended advertising on this phone: the frame does not fit a legacy advertisement. */
    UNSUPPORTED,
}

/**
 * The phone's Bluetooth LE radio as the group positions use it (#201): broadcasting one frame and
 * listening for frames under a few service ids. The platform never looks inside a frame: it carries
 * only what [NearbyFrame] encrypted.
 */
interface NearbyRadio {
    val state: StateFlow<NearbyState>

    /** Broadcasts [data] under [serviceId] until replaced by the next call or [stopAdvertising]. */
    fun advertise(serviceId: ByteArray, data: ByteArray)

    fun stopAdvertising()

    /** Frames heard under any of [serviceIds] while collected; cancelling stops the scan. */
    fun listen(serviceIds: List<ByteArray>): Flow<NearbyAdvert>

    companion object {
        /** Service data of the largest frame, in bytes; the advertisement adds 18 (header and 128-bit id). */
        const val MAX_FRAME_BYTES: Int = NearbyFrame.MAX_SIZE
    }
}

/**
 * The platform side of "Riders nearby over Bluetooth" (#201); null in [io.github.nanunic9379.rideplan.personal.PlatformActions]
 * where the phone or the platform cannot (iOS for now), and the switch is not shown.
 */
@Stable
class NearbyBluetoothActions(
    val radio: NearbyRadio,
    /** The Bluetooth permissions are granted (Android 12+: nearby devices; before: location). */
    val hasPermission: () -> Boolean,
    /** Asks for them when missing, only when the rider turns the switch on; true when granted. */
    val requestPermission: suspend () -> Boolean,
    /** Opens the phone's Bluetooth settings, to turn it on. */
    val openSettings: () -> Unit,
)

/**
 * The group position as a Bluetooth LE advertisement (#201).
 *
 * A relay event (#198) is a signed Nostr event with a JSON payload in base64: about 400 bytes,
 * far over the 31 bytes of a legacy advertisement and over the 245 or so that fit one extended
 * advertising packet without chaining (chained packets are not received reliably by every phone).
 * The same position therefore goes over Bluetooth in a compact binary form, encrypted with the
 * same NIP-44 v2 algorithm and the same group conversation key ([LiveGroupKeys]); only the text
 * encoding and the Nostr signature are left out.
 *
 * Service id: the group's topic of the current window ([LiveGroupKeys.topic], 16 bytes), so it
 * changes every [LiveGroupKeys.WINDOW_SECONDS] like on the relays and a scanner can filter on the
 * group without understanding it. Service data:
 * ```
 * 0    1   frame version (1)
 * 1    n   NIP-44 v2 payload, raw: 0x02, nonce (32), ciphertext (2 + padded plaintext), MAC (32)
 * ```
 * Plaintext, always 96 bytes (NIP-44 would pad 49-64 bytes to 64, so the nickname field is
 * filled with zero bytes to keep every frame the same size whatever the name):
 * ```
 * 0    32  the rider's throwaway key of this ride (the same id as on the relays)
 * 32   4   sent at, unix seconds, unsigned big-endian
 * 36   4   sequence, unsigned big-endian (the same counter as on the relays)
 * 40   3   latitude, 1e-4 degrees, signed big-endian
 * 43   3   longitude, 1e-4 degrees, signed big-endian
 * 46   1   speed bucket ([PositionCodec.SPEED_BUCKET_KMH] wide), 0xFF = unknown
 * 47   1   heading sector (of [PositionCodec.HEADING_SECTORS]), 0xFF = unknown
 * 48   1   flags: bit 0 = stopped
 * 49   47  nickname, UTF-8, then zero bytes (a cleaned nickname has no control characters)
 * ```
 * Service data 164 bytes, the whole advertisement 182: one extended advertising packet.
 *
 * Over the air: the rotating service id and ciphertext only. The throwaway key is inside the
 * ciphertext, so a stranger nearby cannot even tell two frames come from the same rider. Without
 * the signature, any member of the group could send a frame under another member's key; members
 * already share the secret, so they are trusted with the group's positions anyway.
 */
internal object NearbyFrame {
    const val VERSION: Byte = 1
    const val PLAIN_HEADER = 49
    const val MAX_NICKNAME_BYTES = 47
    /** Service data of the largest frame: version, then NIP-44 of a 96-byte padded plaintext. */
    const val MAX_SIZE = 1 + 1 + 32 + 2 + 96 + 32
    private const val UNKNOWN = 0xFF

    /** The service id of [window]: the topic of the relays, as 16 bytes. */
    fun serviceId(keys: LiveGroupKeys, window: Long): ByteArray = keys.topic(window).unhex(16)!!

    /** Service ids to listen to at [now]: the previous, current and next window (a clock off by a few minutes still meets). */
    fun listeningIds(keys: LiveGroupKeys, now: Long): List<ByteArray> {
        val w = LiveGroupKeys.windowOf(now)
        return listOf(serviceId(keys, w - 1), serviceId(keys, w), serviceId(keys, w + 1))
    }

    fun seal(keys: LiveGroupKeys, pubkey: String, nickname: String, fix: LiveFix, sequence: Long, now: Long): NearbyAdvert {
        require(fix.lat.isFinite() && fix.lon.isFinite()) { "position must be finite" }
        val key = requireNotNull(pubkey.unhex(32)) { "pubkey must be 32 bytes of hex" }
        val name = utf8Prefix(PositionCodec.cleanNickname(nickname), MAX_NICKNAME_BYTES)
        val plain = ByteArray(PLAIN_HEADER + MAX_NICKNAME_BYTES)
        key.copyInto(plain, 0)
        putInt(plain, 32, now.coerceIn(0, 0xFFFF_FFFFL), 4)
        putInt(plain, 36, sequence.coerceIn(0, 0xFFFF_FFFFL), 4)
        putInt(plain, 40, PositionCodec.latUnits(fix.lat).toLong(), 3)
        putInt(plain, 43, PositionCodec.lonUnits(fix.lon).toLong(), 3)
        plain[46] = (PositionCodec.speedBucket(fix.speedKmh) ?: UNKNOWN).toByte()
        plain[47] = (fix.headingDeg?.takeIf { it.isFinite() }?.let(PositionCodec::headingSector) ?: UNKNOWN).toByte()
        plain[48] = if (fix.stopped) 1 else 0
        name.copyInto(plain, PLAIN_HEADER)
        val data = byteArrayOf(VERSION) + Nip44.encryptBytes(plain, keys.conversationKey)
        return NearbyAdvert(serviceId(keys, LiveGroupKeys.windowOf(now)), data)
    }

    /**
     * The position in [advert], or null when it is not for this group, tampered with, malformed,
     * stale, sent by [self], or older than what [guard] already let through (from either channel).
     */
    fun open(keys: LiveGroupKeys, advert: NearbyAdvert, now: Long, guard: ReplayGuard, self: String? = null): ReceivedPosition? {
        val data = advert.data
        if (data.size < 2 || data.size > MAX_SIZE || data[0] != VERSION) return null
        if (listeningIds(keys, now).none { it.contentEquals(advert.serviceId) }) return null
        val plain = Nip44.decryptBytes(data.copyOfRange(1, data.size), keys.conversationKey) ?: return null
        if (plain.size < PLAIN_HEADER || plain.size > PLAIN_HEADER + MAX_NICKNAME_BYTES) return null
        val rider = plain.copyOfRange(0, 32).hex()
        if (rider == self) return null
        val sentAt = getUnsigned(plain, 32, 4)
        val sequence = getUnsigned(plain, 36, 4)
        val lat = getSigned(plain, 40, 3)
        val lon = getSigned(plain, 43, 3)
        val speed = plain[46].toInt() and 0xFF
        val heading = plain[47].toInt() and 0xFF
        val flags = plain[48].toInt() and 0xFF
        if (sentAt < now - PositionCodec.MAX_AGE_SECONDS || sentAt > now + PositionCodec.MAX_FUTURE_SECONDS) return null
        val scale = PositionCodec.COORD_SCALE
        if (lat !in -90 * scale..90 * scale || lon !in -180 * scale..180 * scale) return null
        if (speed != UNKNOWN && speed > PositionCodec.MAX_SPEED_BUCKET) return null
        if (heading != UNKNOWN && heading >= PositionCodec.HEADING_SECTORS) return null
        if ((flags and 1.inv()) != 0) return null
        var end = plain.size
        while (end > PLAIN_HEADER && plain[end - 1] == 0.toByte()) end--
        val nickname = runCatching { plain.copyOfRange(PLAIN_HEADER, end).decodeToString(throwOnInvalidSequence = true) }.getOrNull() ?: return null
        if (!guard.accept(rider, sequence)) return null
        return ReceivedPosition(
            rider = rider,
            nickname = PositionCodec.cleanNickname(nickname),
            lat = lat / scale.toDouble(),
            lon = lon / scale.toDouble(),
            speedKmh = speed.takeIf { it != UNKNOWN }?.let { it * PositionCodec.SPEED_BUCKET_KMH },
            headingDeg = heading.takeIf { it != UNKNOWN }?.let { it * 360.0 / PositionCodec.HEADING_SECTORS },
            stopped = (flags and 1) != 0,
            sequence = sequence,
            sentAt = sentAt,
            nearby = true,
        )
    }

    /** The nonce of a frame: unique per message, so the same advertisement heard again is skipped cheaply. */
    fun nonceOf(advert: NearbyAdvert): String? =
        advert.data.takeIf { it.size >= 34 }?.copyOfRange(2, 34)?.hex()

    /** The UTF-8 bytes of [text], cut to at most [max] bytes without splitting a character. */
    fun utf8Prefix(text: String, max: Int): ByteArray {
        val bytes = text.encodeToByteArray()
        if (bytes.size <= max) return bytes
        var end = max
        // Back up over continuation bytes (10xxxxxx) to the start of the cut character.
        while (end > 0 && (bytes[end].toInt() and 0xC0) == 0x80) end--
        return bytes.copyOf(end)
    }

    private fun putInt(out: ByteArray, at: Int, value: Long, size: Int) {
        for (i in 0 until size) out[at + i] = (value ushr (8 * (size - 1 - i))).toByte()
    }

    private fun getUnsigned(b: ByteArray, at: Int, size: Int): Long {
        var v = 0L
        for (i in 0 until size) v = (v shl 8) or (b[at + i].toLong() and 0xFF)
        return v
    }

    private fun getSigned(b: ByteArray, at: Int, size: Int): Int {
        val v = getUnsigned(b, at, size)
        val bits = 8 * size
        return ((v shl (64 - bits)) shr (64 - bits)).toInt()
    }
}
