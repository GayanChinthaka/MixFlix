package com.pokerlanka.mixflix.core.sync

/** A profile as the merge sees it. */
data class MergeProfile(
    val id: String,
    val name: String,
    val createdAt: Long,
    /** True when the profile has anything in its lists or progress. */
    val hasData: Boolean
)

/**
 * What happens to each profile on this device when it first connects to a Google account
 * that already has profiles from another device.
 */
data class ProfileMergePlan(
    /**
     * Local profile id to the profile its lists move to. The same id means the profile is
     * kept as it is and uploaded (or, if the account already has that id, merged with it).
     */
    val target: Map<String, String>,
    /** Empty local profiles that match nothing in the account. They are removed. */
    val dropped: Set<String>
)

object SyncMerge {

    /** Names match when they are the same apart from case and spaces. */
    fun sameName(a: String, b: String): Boolean = normalize(a) == normalize(b)

    private fun normalize(name: String) = name.trim().lowercase().replace(Regex("\\s+"), " ")

    /**
     * Decides where each local profile goes. Nothing is lost: every list item ends up in
     * some profile. In order of [MergeProfile.createdAt], each local profile:
     * 1. keeps its id if the account already has that id (this device was connected before);
     * 2. else joins the account profile with the same name;
     * 3. else, if it is empty, is dropped (a fresh device's first profile, for example);
     * 4. else is added to the account, while the account has fewer than [maxProfiles];
     * 5. else joins the account's oldest profile.
     */
    fun planProfiles(local: List<MergeProfile>, cloud: List<MergeProfile>, maxProfiles: Int): ProfileMergePlan {
        if (cloud.isEmpty()) {
            return ProfileMergePlan(target = local.associate { it.id to it.id }, dropped = emptySet())
        }
        val cloudIds = cloud.mapTo(HashSet()) { it.id }
        val oldestCloud = cloud.minWith(compareBy<MergeProfile> { it.createdAt }.thenBy { it.id })
        val target = LinkedHashMap<String, String>()
        val dropped = LinkedHashSet<String>()
        var profileCount = cloud.size
        for (profile in local.sortedWith(compareBy<MergeProfile> { it.createdAt }.thenBy { it.id })) {
            val byName = cloud.firstOrNull { sameName(it.name, profile.name) }
            when {
                profile.id in cloudIds -> target[profile.id] = profile.id
                byName != null -> target[profile.id] = byName.id
                !profile.hasData -> dropped += profile.id
                profileCount < maxProfiles -> {
                    target[profile.id] = profile.id
                    profileCount++
                }
                else -> target[profile.id] = oldestCloud.id
            }
        }
        return ProfileMergePlan(target, dropped)
    }

    /**
     * Last change wins. A copy replaces the one held only when it is strictly newer, so a
     * device's own change coming back from the cloud changes nothing.
     */
    fun isNewer(incoming: Long, existing: Long?): Boolean = existing == null || incoming > existing
}
