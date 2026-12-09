package io.github.nanunic9379.rideplan.track

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.nanunic9379.rideplan.log.Circuit
import io.github.nanunic9379.rideplan.log.CircuitSession
import io.github.nanunic9379.rideplan.log.Lap
import io.github.nanunic9379.rideplan.log.LapKind
import io.github.nanunic9379.rideplan.log.LapSplit
import io.github.nanunic9379.rideplan.log.MotionSamples
import io.github.nanunic9379.rideplan.log.TrackRecorder
import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.nav.NavNotice
import io.github.nanunic9379.rideplan.nav.NavigationPlatform
import io.github.nanunic9379.rideplan.nav.leanOf
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One track session on a circuit (#476): records the GPS (and the lean, when the rider keeps the
 * lean statistics) like an outing, and splits it into laps at the end. It starts only near the
 * circuit's line and ends by itself when the bike leaves the circuit: never a stopwatch for the road.
 * Nothing is shown while riding: the last lap time only once the bike stands in the pits (#475).
 */
@Stable
class CircuitSessionRunner(
    val circuit: Circuit,
    private val platform: NavigationPlatform,
    private val store: ProfileStore,
    recordLean: Boolean,
    private val notice: NavNotice,
) {
    enum class State {
        /** Waiting for the first good fix to know where the bike is. */
        STARTING,
        NO_PERMISSION,
        /** The bike is not at the circuit: no session. */
        NOT_HERE,
        RUNNING,
        SAVING,
        ENDED,
    }

    var state by mutableStateOf(State.STARTING)
        private set

    /** The last timed lap, only while the bike stands in the pits; null otherwise. */
    var pitLap by mutableStateOf<Lap?>(null)
        private set

    /** Where the saved session is (ride id and day), to open it; null until saved or when too short. */
    var saved by mutableStateOf<Pair<String, Long>?>(null)
        private set

    /** The session ended because the bike left the circuit. */
    var leftCircuit by mutableStateOf(false)
        private set

    private val scope = MainScope()
    private val recorder = TrackRecorder()
    private val motion: MotionSamples? = if (recordLean) MotionSamples() else null
    private var noSensors = false
    private var stillSince: Long? = null
    private var shownFor: Long? = null

    val active: Boolean get() = state == State.STARTING || state == State.RUNNING

    fun start() {
        scope.launch {
            if (!platform.requestLocation()) {
                state = State.NO_PERMISSION
                return@launch
            }
            if (state != State.STARTING) return@launch
            platform.startLocation(::onFix)
            platform.background(notice)
        }
    }

    private fun onFix(fix: Fix) {
        if (!active) return
        val fromLine = distanceKm(fix.point, circuit.line.point)
        if (state == State.STARTING) {
            if ((fix.accuracyM ?: 0.0) > TrackRecorder.MAX_ACCURACY_M) return
            if (fromLine > START_KM) {
                release()
                state = State.NOT_HERE
                return
            }
            state = State.RUNNING
            motion?.let { if (!platform.startMotion(it)) noSensors = true }
        }
        if (fromLine > LEAVE_KM) {
            leftCircuit = true
            finish()
            return
        }
        recorder.add(fix)
        val speed = fix.speedMps ?: return
        if (speed < LapSplit.STILL_MPS) {
            val since = stillSince ?: fix.timeMs.also { stillSince = it }
            if (fix.timeMs - since >= PIT_SHOW_MS && shownFor != since) {
                shownFor = since
                pitLap = LapSplit.split(recorder.all, circuit.line).laps.lastOrNull { it.kind == LapKind.TIMED }
            }
        } else {
            stillSince = null
            pitLap = null
        }
    }

    /**
     * Ends the session and saves it as an outing. [release]: stop the GPS, the sensors and the
     * notification; false when navigation has just taken them over.
     */
    fun finish(release: Boolean = true) {
        if (!active) return
        if (release) release()
        if (state == State.STARTING) {
            state = State.ENDED
            scope.cancel()
            return
        }
        state = State.SAVING
        pitLap = null
        val fixes = recorder.all.toList()
        val counters = recorder.counters()
        val samples = motion
        val missing = noSensors
        scope.launch {
            val now = store.time()
            val outing = withContext(Dispatchers.Default) {
                val split = LapSplit.split(fixes, circuit.line)
                val lean = leanOf(samples, missing, fixes)
                TrackRecorder.build(fixes, rideId = "", day = now, now = now, lean = lean, counters = counters)
                    ?.copy(circuit = CircuitSession(circuit.id, circuit.name, split.line, split.laps, split.pitStops))
            }
            if (outing != null) {
                var where: Pair<String, Long>? = null
                store.update { data ->
                    val (fresh, at) = data.saveCircuitSession(circuit, outing, now)
                    where = at
                    fresh
                }
                saved = where
            }
            state = State.ENDED
        }
    }

    /** Leaving the screen before the GPS answered, or after the result: nothing to save. */
    fun close() {
        if (active) finish() else if (state != State.SAVING) scope.cancel()
    }

    private fun release() {
        platform.stopLocation()
        platform.stopMotion()
        platform.background(null)
    }

    companion object {
        /** A session starts only this close to the line: inside the circuit, not on the way there. */
        const val START_KM = 2.0
        /** Farther than this from the line the bike has left the circuit: the session ends. */
        const val LEAVE_KM = 5.0
        /** Standing this long the bike is in the pits: the last lap may be shown. */
        const val PIT_SHOW_MS = 5_000L
    }
}
