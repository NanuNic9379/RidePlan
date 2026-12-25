package io.github.nanunic9379.rideplan.ride

/** What "Ride together" does with the ride's group (#973): make a new one or use one the rider already has. */
sealed interface GroupChoice {
    data object New : GroupChoice
    data class Existing(val groupId: String) : GroupChoice
}

/** A group the rider can pick when sharing or changing: its id, name and how many are in it. */
data class GroupOption(val id: String, val name: String, val people: Int)

/**
 * The choice a list of [groupIds] (newest first) starts on: the ride's own group, else the group
 * used last for a share ([lastUsedId]), else the newest one; [GroupChoice.New] when the rider has none.
 */
fun preselectedGroup(groupIds: List<String>, attachedId: String?, lastUsedId: String?): GroupChoice = when {
    attachedId != null && attachedId in groupIds -> GroupChoice.Existing(attachedId)
    lastUsedId != null && lastUsedId in groupIds -> GroupChoice.Existing(lastUsedId)
    groupIds.isNotEmpty() -> GroupChoice.Existing(groupIds.first())
    else -> GroupChoice.New
}

/** The name on the share button: "Share with <group>" only for a group already held and found in [options]. */
fun chosenGroupName(options: List<GroupOption>, choice: GroupChoice): String? =
    (choice as? GroupChoice.Existing)?.let { c -> options.firstOrNull { it.id == c.groupId }?.name }

/** The ride would leave its group for another: the "will no longer see this ride" note applies. */
fun leavesGroup(attachedId: String?, choice: GroupChoice): Boolean =
    attachedId != null && choice != GroupChoice.Existing(attachedId)
