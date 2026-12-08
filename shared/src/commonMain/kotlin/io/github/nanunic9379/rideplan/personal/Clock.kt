package io.github.nanunic9379.rideplan.personal

import androidx.compose.runtime.Composable

/** The phone's clock setting (#82): true for "20:30", false for "8:30 PM". */
@Composable
expect fun is24HourClock(): Boolean

/** Minutes after midnight on the phone's clock now (#107). */
expect fun localMinutesOfDay(): Int

/** Minutes the phone's time zone is ahead of UTC at [epochMillis], daylight saving included (#231). */
expect fun localUtcOffsetMinutes(epochMillis: Long): Int
