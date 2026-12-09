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
import jr.brian.thorsm.data.ReleasesRepository
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.github.GitHubReleasesClient
import jr.brian.thorsm.data.github.Release
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.settings.SettingsStore
import jr.brian.thorsm.ui.top.TopSection
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Checks the selected script's releases and posts a notification for any published since the newest one already seen.
 * Per-profile checks for every script come with the release alerts ticket.
 */
@Singleton
class ScriptReleaseAlerts @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val github: GitHubReleasesClient,
    private val repositories: ScriptRepositories,
    private val settings: SettingsStore,
) {
    suspend fun check(): Result<Unit> {
        val services = repositories.active
        return check(services.releases, services.profile)
    }

    private suspend fun check(releases: ReleasesRepository, profile: ScriptProfile): Result<Unit> =
        github.releases(profile).map { list ->
            val fresh = newReleases(list, releases.seen.seenUpTo())
            AppLog.i(TAG) { "checked ${list.size} releases, ${fresh.size} new" }
            if (fresh.isNotEmpty() && settings.settingsFor(profile.id).first().releaseAlerts) notify(fresh)
            // Versions shows the new list without fetching it again; this also marks it seen.
            releases.offer(list)
        }.onFailure { AppLog.w(TAG, it) { "release check failed for ${profile.id}" } }

    private fun notify(fresh: List<Release>) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            AppLog.w(TAG) { "notifications not allowed, skipping alert" }
            return
        }
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.notif_channel_releases), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.notif_channel_releases_body) },
        )
        val open = PendingIntent.getActivity(
            context,
            0,
            MainActivity.openSectionIntent(context, TopSection.VERSIONS),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val newest = fresh.first()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_release)
            .setContentTitle(context.getString(R.string.notif_release_title, newest.tag))
            .setContentText(context.resources.getQuantityString(R.plurals.notif_release_body, fresh.size, fresh.size))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    private companion object {
        const val TAG = "ReleaseAlerts"
        const val CHANNEL_ID = "script_releases"
        const val NOTIFICATION_ID = 1
    }
}
