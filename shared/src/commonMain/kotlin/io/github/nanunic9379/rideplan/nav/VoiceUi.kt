package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.StopTag
import io.github.nanunic9379.rideplan.resources.fuel_stop_n
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.nav_stop_number
import io.github.nanunic9379.rideplan.resources.voice_confirm_end
import io.github.nanunic9379.rideplan.resources.voice_duration_hours
import io.github.nanunic9379.rideplan.resources.voice_duration_min
import io.github.nanunic9379.rideplan.resources.voice_ending
import io.github.nanunic9379.rideplan.resources.voice_how_far
import io.github.nanunic9379.rideplan.resources.voice_how_far_no_time
import io.github.nanunic9379.rideplan.resources.voice_nearest_fuel
import io.github.nanunic9379.rideplan.resources.voice_nearest_fuel_unnamed
import io.github.nanunic9379.rideplan.resources.voice_next_stop
import io.github.nanunic9379.rideplan.resources.voice_next_stop_no_time
import io.github.nanunic9379.rideplan.resources.voice_no_fuel
import io.github.nanunic9379.rideplan.resources.voice_no_language
import io.github.nanunic9379.rideplan.resources.voice_no_next_stop
import io.github.nanunic9379.rideplan.resources.voice_no_permission
import io.github.nanunic9379.rideplan.resources.voice_no_position
import io.github.nanunic9379.rideplan.resources.voice_not_ending
import io.github.nanunic9379.rideplan.resources.voice_not_understood
import io.github.nanunic9379.rideplan.resources.voice_no_sharing
import io.github.nanunic9379.rideplan.resources.voice_on
import io.github.nanunic9379.rideplan.resources.voice_sharing_off
import io.github.nanunic9379.rideplan.resources.voice_sharing_on
import io.github.nanunic9379.rideplan.resources.voice_skipped
import org.jetbrains.compose.resources.getString
import kotlin.math.roundToInt

/** "Stop 3" or "Fuel stop A", for a stop without a name. */
private suspend fun stopText(tag: StopTag): String =
    if (tag.letter != null) getString(Res.string.fuel_stop_n, tag.letter.toString()) else getString(Res.string.nav_stop_number, tag.number ?: 0)

/** What the voice says in answer to a command (#227), in the app language and [units]. */
internal suspend fun voiceText(reply: VoiceReply, units: Units): String = when (reply) {
    is VoiceReply.NextStop -> {
        val name = reply.name ?: stopText(reply.tag)
        val distance = spokenText(reply.distanceM, units)
        reply.seconds?.let { getString(Res.string.voice_next_stop, name, distance, spokenDuration(it)) }
            ?: getString(Res.string.voice_next_stop_no_time, name, distance)
    }
    VoiceReply.NoNextStop -> getString(Res.string.voice_no_next_stop)
    is VoiceReply.NearestFuel -> {
        val distance = spokenText(reply.distanceM, units)
        reply.label?.let { getString(Res.string.voice_nearest_fuel, it, distance) } ?: getString(Res.string.voice_nearest_fuel_unnamed, distance)
    }
    VoiceReply.NoFuel -> getString(Res.string.voice_no_fuel)
    is VoiceReply.HowFar -> {
        val distance = spokenText(reply.remainingM, units)
        reply.seconds?.let { getString(Res.string.voice_how_far, distance, spokenDuration(it)) }
            ?: getString(Res.string.voice_how_far_no_time, distance)
    }
    is VoiceReply.Skipped -> getString(Res.string.voice_skipped, reply.name ?: stopText(reply.tag))
    VoiceReply.VoiceOn -> getString(Res.string.voice_on)
    VoiceReply.SharingOn -> getString(Res.string.voice_sharing_on)
    VoiceReply.SharingOff -> getString(Res.string.voice_sharing_off)
    VoiceReply.NoSharing -> getString(Res.string.voice_no_sharing)
    VoiceReply.ConfirmEnd -> getString(Res.string.voice_confirm_end)
    VoiceReply.Ending -> getString(Res.string.voice_ending)
    VoiceReply.NotEnding -> getString(Res.string.voice_not_ending)
    VoiceReply.NotUnderstood -> getString(Res.string.voice_not_understood)
    VoiceReply.NoPosition -> getString(Res.string.voice_no_position)
    VoiceReply.PermissionDenied -> getString(Res.string.voice_no_permission)
    VoiceReply.LanguageMissing -> getString(Res.string.voice_no_language)
}

private suspend fun spokenDuration(seconds: Double): String {
    val total = (seconds / 60).roundToInt().coerceAtLeast(1)
    return if (total < 60) getString(Res.string.voice_duration_min, total)
    else getString(Res.string.voice_duration_hours, total / 60, total % 60)
}
