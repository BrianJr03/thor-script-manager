package jr.brian.thorsm.data.alerts

import jr.brian.thorsm.data.github.Release
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.ScriptProfile
import java.time.Instant

/** What one script's release check does. [ScriptReleaseAlerts] wires GitHub, the settings and notifications to it. */
interface ReleaseCheckSteps {
    suspend fun alertsOn(profile: ScriptProfile): Boolean
    suspend fun fetch(profile: ScriptProfile): Result<List<Release>>
    suspend fun seenUpTo(profile: ScriptProfile): Instant?

    /** Hands [releases] to the script's page in Browse and marks them seen. */
    suspend fun offer(profile: ScriptProfile, releases: List<Release>)
    fun notify(profile: ScriptProfile, fresh: List<Release>, notificationId: Int)
}

/**
 * Checks every script in [profiles] that has release alerts on, and notifies for each one's new releases under its own
 * notification id ([releaseNotificationId]). One script failing doesn't stop the others; the result is the first
 * failure, so the whole check is retried.
 */
suspend fun checkReleases(profiles: List<ScriptProfile>, steps: ReleaseCheckSteps): Result<Unit> {
    var failure: Throwable? = null
    profiles.forEach { profile ->
        if (!steps.alertsOn(profile)) return@forEach
        steps.fetch(profile)
            .onSuccess { list ->
                val fresh = newReleases(list, steps.seenUpTo(profile))
                if (fresh.isNotEmpty()) steps.notify(profile, fresh, releaseNotificationId(profile.id))
                steps.offer(profile, list)
            }
            .onFailure { if (failure == null) failure = it }
    }
    return failure?.let { Result.failure(it) } ?: Result.success(Unit)
}

/**
 * The release alert's notification id for [profileId], fixed by the id alone so it never moves when the registry's
 * order changes. AynRamScript keeps the id it always had; any other script gets one from its id's hash
 * (String.hashCode is fixed by the language) in a range of its own, away from the app's other notifications.
 */
fun releaseNotificationId(profileId: String): Int =
    FIXED_RELEASE_NOTIFICATION_IDS[profileId] ?: (HASHED_ID_START + Math.floorMod(profileId.hashCode(), HASHED_ID_RANGE))

private val FIXED_RELEASE_NOTIFICATION_IDS: Map<String, Int> = mapOf(AynRamScriptProfile.id to 1)
private const val HASHED_ID_START = 1_000
private const val HASHED_ID_RANGE = 100_000
