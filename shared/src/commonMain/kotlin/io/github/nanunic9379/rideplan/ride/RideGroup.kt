package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.social.Sha256
import kotlinx.serialization.Serializable
import kotlin.io.encoding.Base64

/**
 * The key of a ride group (#197, part of #16): 32 random bytes made by the organizer and handed
 * to the group only inside the ride's QR and link, after the "#" (never sent to a server).
 * Everyone who opened the same QR holds the same key and so the same [id].
 *
 * The key is not tied to any identity (no Nostr key is used): it only lets the group's phones
 * recognise and, later (#198), read each other's positions.
 */
class RideGroupKey private constructor(private val bytes: ByteArray) {
    /** A copy of the 32 secret bytes. */
    val secret: ByteArray get() = bytes.copyOf()

    /** The form carried in the link: base64url without padding (43 characters). */
    val code: String get() = b64.encode(bytes)

    /**
     * Short id of the group, 8 hex characters: a hash prefix of the key, safe to show and to
     * match on, from which the key cannot be found again.
     */
    val id: String by lazy {
        Sha256.hash(ID_DOMAIN.encodeToByteArray() + bytes).take(ID_BYTES).joinToString("") {
            (it.toInt() and 0xff).toString(16).padStart(2, '0')
        }
    }

    /** [id] as shown to the rider: "A1B2-C3D4". */
    val displayId: String get() = id.uppercase().let { it.take(4) + "-" + it.drop(4) }

    override fun equals(other: Any?): Boolean = other is RideGroupKey && other.bytes.contentEquals(bytes)
    override fun hashCode(): Int = bytes.contentHashCode()

    /** Never the secret: keys end up in logs and crash reports through toString. */
    override fun toString(): String = "RideGroupKey($id)"

    companion object {
        const val SIZE = 32
        private const val ID_BYTES = 4
        private const val ID_DOMAIN = "rideplan-group-id:"
        private val b64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

        /** A new key from the platform's secure random generator. */
        fun random(): RideGroupKey = RideGroupKey(secureRandomBytes(SIZE).also { check(it.size == SIZE) })

        fun of(secret: ByteArray): RideGroupKey {
            require(secret.size == SIZE) { "A group key is $SIZE bytes" }
            return RideGroupKey(secret.copyOf())
        }

        /** The key in a link ([code]); null for anything that is not exactly 32 bytes. */
        fun parse(code: String): RideGroupKey? {
            if (code.isEmpty() || code.length > 64) return null
            val bytes = runCatching { b64.decode(code) }.getOrNull() ?: return null
            return if (bytes.size == SIZE) RideGroupKey(bytes) else null
        }
    }
}

/**
 * A ride group (#197, #835): the key and the name the others will see, kept only on this phone,
 * next to the Nostr settings (never in the backup, never in a published ride). Leaving the group
 * deletes it, key included.
 *
 * [savedId] is the group's own id. A group made before groups existed on their own (#835) was
 * saved under the id of its ride, so old files keep the same field; [GroupMigration] gives each
 * of them an id of its own ([GROUP_PREFIX]) and links the ride to it ([SocialData.groupLinks]).
 * A ride only holds an optional link to a group; a group never depends on a ride.
 */
@Serializable
data class RideGroup(
    val savedId: String,
    /** [RideGroupKey.code]. */
    val key: String,
    val nickname: String = "",
    /** True on the phone that created the group. */
    val organizer: Boolean = false,
    val joinedAt: Long = 0,
    /** The name shown in the lists and on the map (#835); blank for a group not named yet. */
    val name: String = "",
    /** Whether this phone draws the group's members on the map (#835); local to this phone. */
    val onMap: Boolean = true,
) {
    val groupKey: RideGroupKey get() = RideGroupKey.parse(key) ?: error("Broken group key")

    /** The group's own id; see [savedId]. */
    val groupId: String get() = savedId

    /** The 32 secret bytes, for the encryption of positions (#198). */
    val secret: ByteArray get() = groupKey.secret

    /** See [RideGroupKey.id]. */
    val id: String get() = groupKey.id

    /** Never the secret. */
    override fun toString(): String = "RideGroup(groupId=$savedId, id=$id, organizer=$organizer)"

    companion object {
        const val MAX_NICKNAME = 40
        const val MAX_NAME = 40

        /** Prefix of the ids of groups of their own; a ride's saved id never starts with it. */
        const val GROUP_PREFIX = "g-"

        fun cleanNickname(name: String): String =
            name.filter { it >= ' ' }.trim().take(MAX_NICKNAME)

        fun cleanName(name: String): String =
            name.filter { it >= ' ' }.trim().take(MAX_NAME)

        /** A new id for a group of its own: 8 random bytes in hex. */
        fun newId(): String = GROUP_PREFIX + secureRandomBytes(8).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    }
}

/** Cryptographically secure random bytes from the platform (SecureRandom, arc4random). */
internal expect fun secureRandomBytes(size: Int): ByteArray
