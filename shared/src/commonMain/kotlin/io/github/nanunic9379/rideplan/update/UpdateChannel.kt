package io.github.nanunic9379.rideplan.update

/** Which versions RidePlan looks at when it checks for updates (#183). */
enum class UpdateChannel {
    /** Releases promoted from a tested beta: not a GitHub pre-release. */
    STABLE,

    /** Every build as soon as it is published: a GitHub pre-release. */
    BETA,
    ;

    companion object {
        fun parse(name: String?): UpdateChannel? = entries.firstOrNull { it.name == name }
    }
}

/** How this copy of RidePlan got onto the phone, recorded once at the first start with channels. */
enum class InstallOrigin { EXISTING, NEW }

/** What a check found, in terms the screens can show. */
sealed interface UpdateOutcome {
    /** The newest version of the channel is the one installed. */
    data object UpToDate : UpdateOutcome

    /** A higher version code than the installed one, with the APK for this phone. */
    data class Available(val release: ManifestRelease) : UpdateOutcome

    /** Stable was chosen but the installed build is newer than the latest Stable: nothing to install, never a downgrade. */
    data object WaitingForStable : UpdateOutcome

    /** Stable was chosen and no Stable version has been published yet. */
    data object NoStableYet : UpdateOutcome

    /** A newer version exists but has no APK for this phone's processor: no error, looked at again next time. */
    data object NoApkForThisPhone : UpdateOutcome
}

/** The rules of the two channels, without platform code. */
object UpdateChannels {
    /**
     * Stable and Beta are on (#891): betas are published as pre-releases with a `channel: beta`
     * manifest, Stable Releases come from promote.yml, and the channel choice is shown. Until the first
     * Stable exists a new install follows Beta.
     */
    const val ENABLED: Boolean = true

    /** At most one background notification for betas in this time. */
    const val BETA_NOTIFICATION_INTERVAL_MS: Long = 24 * 60 * 60 * 1000L

    /** The channel in force plus what has to be remembered about it. */
    data class Resolution(val channel: UpdateChannel, val persist: Boolean, val showMigrationNotice: Boolean)

    /**
     * The channel to use now. A stored choice always wins. An install that already had the app
     * (it followed the betas of the time) stays on Beta and is told once. A new install starts on
     * Stable only once a Stable version exists; until then it follows Beta without storing it.
     * [noticeSeen]: the rider already dismissed the notice; it is never queued a second time, even
     * if the stored channel was lost and resolved again (#943).
     */
    fun resolve(stored: UpdateChannel?, origin: InstallOrigin, stableExists: Boolean, noticeSeen: Boolean = false): Resolution = when {
        stored != null -> Resolution(stored, persist = false, showMigrationNotice = false)
        origin == InstallOrigin.EXISTING -> Resolution(UpdateChannel.BETA, persist = true, showMigrationNotice = !noticeSeen)
        stableExists -> Resolution(UpdateChannel.STABLE, persist = true, showMigrationNotice = false)
        else -> Resolution(UpdateChannel.BETA, persist = false, showMigrationNotice = false)
    }

    /**
     * Whether the switch from [from] to [to] asks for a confirmation. Stable to Beta always does.
     * Beta to Stable does only when the installed build is newer than the latest Stable (it keeps
     * the build and waits); when it is not, or when nothing is known, the switch is instant.
     */
    fun needsConfirmation(from: UpdateChannel, to: UpdateChannel, installedVersionCode: Int, latestStableVersionCode: Int?): Boolean =
        when {
            from == to -> false
            to == UpdateChannel.BETA -> true
            else -> latestStableVersionCode != null && installedVersionCode > latestStableVersionCode
        }

    /**
     * The full What's New sheet (and the tour offer) shows on both channels (#891): with no Stable
     * yet everyone is on Beta, and a daily beta brings every entry since the last version seen in one
     * sheet. Beta riders also get "See changes" in the update banner.
     */
    @Suppress("UNUSED_PARAMETER")
    fun showsFullWhatsNew(channel: UpdateChannel): Boolean = true

    /**
     * The channel stored by the channels-off era (the old Beta switch, "stable" or "beta") is dropped
     * once, the first time the channels are on, so that an existing install resolves to Beta (#891).
     */
    fun storedChannelAfterMigration(stored: UpdateChannel?, alreadyMigrated: Boolean): UpdateChannel? =
        if (alreadyMigrated) stored else null

    /**
     * Whether the background check may post a notification for [foundCode]. Never twice for the
     * same version. On Beta also at most one in [BETA_NOTIFICATION_INTERVAL_MS] (betas arrive
     * several times a week); a clock that went backwards counts as "long ago".
     */
    fun mayNotify(channel: UpdateChannel, foundCode: Int, lastNotifiedCode: Int?, lastNotifiedMs: Long?, nowMs: Long): Boolean {
        if (foundCode == lastNotifiedCode) return false
        if (channel == UpdateChannel.STABLE || lastNotifiedMs == null) return true
        return nowMs < lastNotifiedMs || nowMs - lastNotifiedMs >= BETA_NOTIFICATION_INTERVAL_MS
    }

    enum class DayRelation { TODAY, YESTERDAY, EARLIER }

    /** Whether [thenMs] fell today, yesterday or earlier, by the phone's local days ([offsetMinutes]: its UTC offsets). */
    fun dayRelation(thenMs: Long, nowMs: Long, thenOffsetMinutes: Int, nowOffsetMinutes: Int): DayRelation {
        val day = 86_400_000L
        val a = Math.floorDiv(thenMs + thenOffsetMinutes * 60_000L, day)
        val b = Math.floorDiv(nowMs + nowOffsetMinutes * 60_000L, day)
        return when {
            a >= b -> DayRelation.TODAY
            a == b - 1 -> DayRelation.YESTERDAY
            else -> DayRelation.EARLIER
        }
    }

    /** Where "See changes" goes: the Release page of the offered version. */
    fun changesUrl(tag: String): String = "https://github.com/NanuNic9379/RidePlan/releases/tag/$tag"
}
