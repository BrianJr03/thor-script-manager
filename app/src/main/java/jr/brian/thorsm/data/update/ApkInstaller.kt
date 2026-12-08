package jr.brian.thorsm.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import jr.brian.thorsm.core.AppLog
import java.io.File

/** Hands a downloaded APK to Android's package installer, for devices without the Thor's root shell. */
object ApkInstaller {
    private const val TAG = "ApkInstaller"
    private const val MIME_APK = "application/vnd.android.package-archive"
    private const val FILE_PROVIDER_SUFFIX = ".files"
    private const val SCHEME_PACKAGE = "package"

    /** Whether the user has allowed ThorSM to install apps ("Install unknown apps"). */
    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Opens the "Install unknown apps" switch for ThorSM. */
    fun openPermissionSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts(SCHEME_PACKAGE, context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { AppLog.w(TAG, it) { "cannot open install permission settings" } }
    }

    fun launch(context: Context, apk: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, context.packageName + FILE_PROVIDER_SUFFIX, apk)
            context.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, MIME_APK)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { AppLog.w(TAG, it) { "cannot open the package installer for $apk" } }
    }
}
