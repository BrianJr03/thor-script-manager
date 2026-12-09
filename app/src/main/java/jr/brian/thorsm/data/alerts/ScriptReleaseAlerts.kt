package jr.brian.thorsm.data.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import jr.brian.thorsm.MainActivity
import jr.brian.thorsm.R
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.github.GitHubReleasesClient
import jr.brian.thorsm.data.github.Release
import jr.brian.thorsm.data.profile.ProfileRegistry
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.settings.SettingsStore
import jr.brian.thorsm.ui.top.TopSection
import kotlinx.coroutines.flow.first
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Checks the releases of every script with release alerts on, and posts one notification per script for any published
 * since the newest one that script has seen (see [checkReleases]).
 */
@Singleton
class ScriptReleaseAlerts @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val github: GitHubReleasesClient,
    private val repositories: ScriptRepositories,
    private val settings: SettingsStore,
    private val registry: ProfileRegistry,
) {
    private val steps = object : ReleaseCheckSteps {
        override suspend fun alertsOn(profile: ScriptProfile): Boolean = settings.settingsFor(profile.id).first().releaseAlerts

        override suspend fun fetch(profile: ScriptProfile): Result<List<Release>> =
            github.releases(profile)
                .onSuccess { AppLog.i(TAG) { "checked ${it.size} releases for ${profile.id}" } }
                .onFailure { AppLog.w(TAG, it) { "release check failed for ${profile.id}" } }

        override suspend fun seenUpTo(profile: ScriptProfile): Instant? = repositories.get(profile.id).releases.seen.seenUpTo()

        // Browse shows the new list without fetching it again; this also marks it seen.
        override suspend fun offer(profile: ScriptProfile, releases: List<Release>) =
            repositories.get(profile.id).releases.offer(releases)

        override fun notify(profile: ScriptProfile, fresh: List<Release>, notificationId: Int) =
            postAlert(profile, fresh, notificationId)
    }

    suspend fun check(): Result<Unit> = checkReleases(registry.profiles, steps)

    private fun postAlert(profile: ScriptProfile, fresh: List<Release>, notificationId: Int) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            AppLog.w(TAG) { "notifications not allowed, skipping alert for ${profile.id}" }
            return
        }
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.notif_channel_releases), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.notif_channel_releases_body) },
        )
        val open = PendingIntent.getActivity(
            context,
            // One request code per script, so each alert keeps its own script in the intent. It opens that script's
            // page in Browse without making it the active script.
            notificationId,
            MainActivity.openSectionIntent(context, TopSection.BROWSE, profile.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val newest = fresh.first()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_release)
            .setContentTitle(context.getString(R.string.notif_release_title, profile.name, newest.tag))
            .setContentText(context.resources.getQuantityString(R.plurals.notif_release_body, fresh.size, fresh.size))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(notificationId, notification)
    }

    private companion object {
        const val TAG = "ReleaseAlerts"
        const val CHANNEL_ID = "script_releases"
    }
}
