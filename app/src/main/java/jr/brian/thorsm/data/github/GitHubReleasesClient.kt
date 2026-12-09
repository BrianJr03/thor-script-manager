package jr.brian.thorsm.data.github

import jr.brian.thorsm.BuildConfig
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/** AynRamScript's GitHub releases through the public API (no auth, 60 requests an hour per IP). */
@Singleton
class GitHubReleasesClient @Inject constructor(@param:IoDispatcher private val io: CoroutineDispatcher) {

    suspend fun releases(): Result<List<Release>> = getJson(RELEASES_URL).mapCatching { json ->
        ReleaseJsonParser.parse(json) { reason -> AppLog.w(TAG) { "skipped $reason: not a safe folder or file name" } }
    }

    /** ThorSM's own latest release (not a draft or pre-release). */
    suspend fun latestAppRelease(): Result<AppRelease> = getJson(APP_LATEST_URL).mapCatching(AppReleaseParser::parse)

    private suspend fun getJson(url: String): Result<String> = withContext(io) {
        runCatching {
            val connection = open(url)
            connection.setRequestProperty(HEADER_ACCEPT, ACCEPT_GITHUB_JSON)
            try {
                val code = connection.responseCode
                if (code != HttpURLConnection.HTTP_OK) throw HttpException(code)
                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }
    }

    /** Downloads [url] into [target], reporting (bytes so far, total or -1). */
    suspend fun download(url: String, target: File, onProgress: (Long, Long) -> Unit): Result<File> = withContext(io) {
        runCatching {
            val connection = open(url)
            try {
                val code = connection.responseCode
                if (code != HttpURLConnection.HTTP_OK) throw HttpException(code)
                val total = connection.contentLengthLong
                target.parentFile?.mkdirs()
                connection.inputStream.use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        var done = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            done += n
                            onProgress(done, total)
                        }
                    }
                }
                target
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty(HEADER_USER_AGENT, "ThorSM/${BuildConfig.VERSION_NAME}")
        }

    class HttpException(val code: Int) : IOException("HTTP $code")

    private companion object {
        const val TAG = "GitHubReleases"
        const val RELEASES_URL = "https://api.github.com/repos/asa07-salihg/AynRamScript/releases?per_page=30"
        const val APP_LATEST_URL = "https://api.github.com/repos/BrianJr03/thor-script-manager/releases/latest"
        const val HEADER_ACCEPT = "Accept"
        const val HEADER_USER_AGENT = "User-Agent"
        const val ACCEPT_GITHUB_JSON = "application/vnd.github+json"
        const val TIMEOUT_MS = 20_000
        const val BUFFER_SIZE = 64 * 1024
    }
}
