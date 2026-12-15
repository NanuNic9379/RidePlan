package io.github.nanunic9379.rideplan.social

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What a rider chose to show on Nostr (#193). Every field is empty or off by default: nothing is
 * published unless the rider fills it in and, for a link, switches it on.
 */
@Serializable
data class OwnProfile(
    val nickname: String = "",
    val bike: String = "",
    val instagram: String = "",
    val facebook: String = "",
    val website: String = "",
    val shareInstagram: Boolean = false,
    val shareFacebook: Boolean = false,
    val shareWebsite: Boolean = false,
) {
    /** The links that would be published: filled in, valid and switched on. */
    val publicLinks: List<ProfileLink>
        get() = buildList {
            if (shareInstagram) ProfileEvent.link(ProfileLink.INSTAGRAM, instagram)?.let(::add)
            if (shareFacebook) ProfileEvent.link(ProfileLink.FACEBOOK, facebook)?.let(::add)
            if (shareWebsite) ProfileEvent.link(ProfileLink.WEBSITE, website)?.let(::add)
        }

    /** Something would go out: a nickname, a bike or a link. */
    val hasAnything: Boolean
        get() = ProfileEvent.cleanText(nickname, ProfileEvent.MAX_NAME).isNotEmpty() ||
            ProfileEvent.cleanText(bike, ProfileEvent.MAX_BIKE).isNotEmpty() || publicLinks.isNotEmpty()
}

/** A checked social link: [kind] is one of [INSTAGRAM], [FACEBOOK], [WEBSITE]; [value] the handle or host; [url] always https. */
@Serializable
data class ProfileLink(val kind: String, val value: String, val url: String) {
    companion object {
        const val INSTAGRAM = "instagram"
        const val FACEBOOK = "facebook"
        const val WEBSITE = "website"
    }
}

/** Another rider's profile as read from a kind 0 event, cached on the phone. */
@Serializable
data class AuthorProfile(
    val pubkey: String,
    val nickname: String = "",
    val bike: String = "",
    val links: List<ProfileLink> = emptyList(),
    /** When it was read, milliseconds. */
    val fetchedAt: Long = 0,
) {
    val isEmpty: Boolean get() = nickname.isEmpty() && bike.isEmpty() && links.isEmpty()
}

/**
 * Nostr profile (NIP-01 kind 0), with a `bike` field next to the usual `name`, and Instagram and
 * Facebook as NIP-39 style `i` tags. Kind 0 replaces the previous one, so [draft] keeps every field
 * RidePlan does not own (a picture or bio set in another app) from `previous`.
 * The photo (`picture`) is never written by this version.
 */
object ProfileEvent {
    const val KIND = 0
    const val MAX_NAME = 40
    const val MAX_BIKE = 60
    private val json = Json { ignoreUnknownKeys = true }
    private val instagramHandle = Regex("[A-Za-z0-9._]{1,30}")
    private val facebookHandle = Regex("[A-Za-z0-9.]{5,50}")
    private val host = Regex("[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?(\\.[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+")

    internal fun cleanText(s: String, max: Int): String =
        NostrDraft.clean(s).replace('\n', ' ').replace('\r', ' ').replace('\t', ' ').trim().take(max).trim()

    /** A safe link of [kind] from what the rider typed (a handle, `@handle` or a full URL), or null. */
    fun link(kind: String, input: String): ProfileLink? {
        val text = input.trim().removeSuffix("/")
        return when (kind) {
            ProfileLink.INSTAGRAM -> handle(text, "instagram.com", instagramHandle)?.let { ProfileLink(kind, it, "https://www.instagram.com/$it") }
            ProfileLink.FACEBOOK -> handle(text, "facebook.com", facebookHandle)?.let { ProfileLink(kind, it, "https://www.facebook.com/$it") }
            ProfileLink.WEBSITE -> website(text)?.let { ProfileLink(kind, it.substringAfter("://"), it) }
            else -> null
        }
    }

    private fun handle(text: String, domain: String, ok: Regex): String? {
        val tail = text.substringAfter("://", text).removePrefix("www.").removePrefix("m.")
        val h = if (tail.startsWith("$domain/")) tail.removePrefix("$domain/").substringBefore('?').substringBefore('/') else text.removePrefix("@")
        return h.takeIf { ok.matches(it) }
    }

    private fun website(text: String): String? {
        val withScheme = if ("://" in text) text else "https://$text"
        if (!withScheme.startsWith("https://") || withScheme.length > 200) return null
        val rest = withScheme.removePrefix("https://")
        val hostPart = rest.substringBefore('/').substringBefore('?').substringBefore('#')
        if (!host.matches(hostPart) || rest.any { it <= ' ' || it == '"' || it == '\\' || it == '<' || it == '>' }) return null
        return withScheme
    }

    /**
     * The kind 0 to publish. [previous] is the rider's current kind 0 content, if a relay has one;
     * its fields other than `name`, `bike` and `website` are kept as they are.
     */
    fun draft(own: OwnProfile, previous: String? = null): NostrDraft {
        val old: Map<String, JsonElement> = previous?.let { runCatching { json.parseToJsonElement(it) as? JsonObject }.getOrNull() }.orEmpty()
        val name = cleanText(own.nickname, MAX_NAME)
        val bike = cleanText(own.bike, MAX_BIKE)
        val links = own.publicLinks
        val fields = LinkedHashMap<String, JsonElement>(old)
        fun put(key: String, value: String?) { if (value.isNullOrEmpty()) fields.remove(key) else fields[key] = JsonPrimitive(value) }
        put("name", name)
        if (old.containsKey("display_name")) put("display_name", name)
        put("bike", bike)
        put("website", links.firstOrNull { it.kind == ProfileLink.WEBSITE }?.url)
        val tags = links.filter { it.kind != ProfileLink.WEBSITE }.map { listOf("i", "${it.kind}:${it.value}", "") }
        return NostrDraft(KIND, tags, JsonObject(fields).toString())
    }

    /** The content of a signed kind 0 by [pubkey], for [draft] to keep its other fields; null if it is not one. */
    fun content(event: NostrEvent, pubkey: String, verifier: SchnorrVerifier = Secp256k1Verifier): String? =
        event.content.takeIf { event.kind == KIND && event.pubkey == pubkey && event.verify(verifier) }

    /** The profile in a signed kind 0, or null when the event is not a valid one. Everything is re-checked and shortened. */
    fun parse(event: NostrEvent, now: Long, verifier: SchnorrVerifier = Secp256k1Verifier): AuthorProfile? {
        if (event.kind != KIND || !event.verify(verifier)) return null
        val obj = runCatching { json.parseToJsonElement(event.content) as? JsonObject }.getOrNull() ?: return null
        fun str(key: String) = (obj[key] as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.content
        val nickname = cleanText(str("name") ?: str("display_name") ?: "", MAX_NAME)
        val bike = cleanText(str("bike") ?: "", MAX_BIKE)
        val links = buildList<ProfileLink> {
            for (tag in event.tags) {
                if (tag.size < 2 || tag[0] != "i") continue
                val kind = tag[1].substringBefore(':', "")
                if (kind != ProfileLink.INSTAGRAM && kind != ProfileLink.FACEBOOK) continue
                link(kind, tag[1].substringAfter(':', ""))?.takeIf { l -> none { it.kind == l.kind } }?.let(::add)
            }
            str("website")?.let { link(ProfileLink.WEBSITE, it) }?.let(::add)
        }
        return AuthorProfile(event.pubkey, nickname, bike, links, now)
    }
}
