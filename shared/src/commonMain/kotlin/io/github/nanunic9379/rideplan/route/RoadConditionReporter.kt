package io.github.nanunic9379.rideplan.route

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import io.github.nanunic9379.rideplan.profile.RoadConditionBackup
import io.github.nanunic9379.rideplan.ride.LatLon

/**
 * Making and finishing road-condition reports while riding (#732, #733) on top of the
 * [RoadConditionStore]. One tap saves a PENDING report with the position and the direction of
 * travel; a category can be picked right away and everything else is filled in later, when
 * stopped. [revision] makes the lists observable by Compose, the store itself is plain.
 */
@Stable
class RoadConditionReporter(
    private val store: RoadConditionStore,
    private val authorId: () -> String?,
    private val now: () -> Long,
    private val newId: () -> String,
) {
    private var revision by mutableIntStateOf(0)

    /** Every stored report, finished or not. */
    val conditions: List<RoadCondition> get() {
        revision
        return store.conditions
    }

    /** Live reports at this moment. */
    fun live(): List<RoadCondition> {
        revision
        return store.live()
    }

    /** One-tap reports waiting for their details, newest first. */
    fun pending(): List<RoadCondition> =
        live().filter { it.status == ConditionStatus.PENDING }.sortedByDescending { it.createdAt }

    /**
     * Saves a one-tap report here, facing [headingDeg]. A second tap within [DOUBLE_TAP_MS] of the
     * last one (a thumb in a glove) returns that report instead of making another.
     */
    fun report(position: LatLon, headingDeg: Double?): RoadCondition {
        val t = now()
        val recent = store.conditions.filter { it.status == ConditionStatus.PENDING && t - it.createdAt in 0 until DOUBLE_TAP_MS }
            .maxByOrNull { it.createdAt }
        if (recent != null) return recent
        val fresh = RoadCondition.pending(newId(), position.lat, position.lon, headingDeg, t, authorId())
        store.add(fresh)
        revision++
        return fresh
    }

    /** "Undo": takes back a report that is still waiting for its details. Returns whether it was removed. */
    fun undo(id: String): Boolean {
        val c = store.conditions.firstOrNull { it.id == id } ?: return false
        if (c.status != ConditionStatus.PENDING) return false
        store.remove(id)
        revision++
        return true
    }

    /** The quick category after the tap: the report stays pending (severity and note still to give). */
    fun pick(id: String, category: ConditionCategory): Boolean {
        val changed = store.update(id) { c ->
            if (c.status == ConditionStatus.PENDING && c.category != category) c.copy(category = category) else null
        }
        if (changed) revision++
        return changed
    }

    /** Finishes a pending report: it becomes active and, from now on, warns. Returns whether it changed. */
    fun complete(id: String, category: ConditionCategory, severity: ConditionSeverity, note: String?): Boolean {
        val t = now()
        val changed = store.update(id) { it.complete(category, severity, t, note) }
        if (changed) revision++
        return changed
    }

    /** Changes a stored report (confirm, dispute, resolve: #737); [change] returns null to leave it as it is. */
    fun update(id: String, change: (RoadCondition) -> RoadCondition?): Boolean {
        val changed = store.update(id, change)
        if (changed) revision++
        return changed
    }

    /** The rider throws a pending report away. */
    fun discard(id: String): Boolean = undo(id)

    /** The conditions for the profile backup and restore. */
    val backup: RoadConditionBackup = object : RoadConditionBackup {
        override fun export(): List<RoadCondition> = store.conditions

        override fun import(items: List<RoadCondition>) {
            val have = store.conditions.map { it.id }.toSet()
            store.addAll(items.filter { it.id !in have }.distinctBy { it.id })
            revision++
        }

        override fun clear() {
            store.conditions.map { it.id }.forEach(store::remove)
            revision++
        }
    }

    companion object {
        const val DOUBLE_TAP_MS = 3_000L
    }
}
