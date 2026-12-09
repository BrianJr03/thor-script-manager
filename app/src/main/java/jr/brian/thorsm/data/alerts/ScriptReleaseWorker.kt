package jr.brian.thorsm.data.alerts

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/** The background release check. Failed checks (offline, GitHub's rate limit) retry with WorkManager's backoff. */
class ScriptReleaseWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun alerts(): ScriptReleaseAlerts
    }

    override suspend fun doWork(): Result {
        val alerts = EntryPointAccessors.fromApplication(applicationContext, Dependencies::class.java).alerts()
        return if (alerts.check().isSuccess) Result.success() else Result.retry()
    }
}
