package jr.brian.thorsm.ui.apps

import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.data.apps.AppBackupPhase
import jr.brian.thorsm.data.apps.AppBackupProgress
import jr.brian.thorsm.data.apps.AppBackupResult
import jr.brian.thorsm.data.apps.AppBackupRun
import jr.brian.thorsm.data.apps.AppFlag
import jr.brian.thorsm.data.apps.InstalledApp

/** Previews only: a few listed apps and backups at each stage. */
internal object PreviewAppBackups {
    private const val MB = 1024L * 1024L
    private const val NOW = 1_796_872_904L

    private val gameHub = InstalledApp(
        "gamehub.lite", 10_231, 52, "5.1.2", "com.android.vending", 182 * MB, 19_400 * MB, 310 * MB, setOf(AppFlag.SPLIT),
    )

    val rows: List<AppRow> = listOf(
        AppRow(InstalledApp("org.dolphinemu.dolphinemu", 10_190, 2609, "2609b", null, 48 * MB, 620 * MB, 12 * MB), "Dolphin", null),
        AppRow(gameHub, "GameHub Lite", AppBackup("gamehub.lite", "2026-12-09_222144", NOW, 1_240 * MB, "5.1.2")),
        AppRow(InstalledApp("com.example.shared", 10_300, 3, "1.0", null, 4 * MB, 2 * MB, 0, setOf(AppFlag.SHARED_UID)), "Shared Tools", null),
        AppRow(InstalledApp("jr.brian.thorsm", 10_400, 1902, "1.9.2", null, 9 * MB, 3 * MB, 1 * MB, setOf(AppFlag.THORSM)), "ThorSM", null),
        AppRow(InstalledApp("xyz.aethersx2.android", 10_210, 1, null, null, null, null, null), "xyz.aethersx2.android", null),
    )

    val gameHubRow: AppRow get() = rows[1]

    val running = AppBackupRun(
        "v0.1.8", "gamehub.lite", NOW,
        progress = AppBackupProgress(NOW + 60, "0.1.8", "gamehub.lite", "2026-12-13_101500", AppBackupPhase.DATA, 640 * MB, 1_900 * MB),
        first = AppBackupProgress(NOW + 10, "0.1.8", "gamehub.lite", "2026-12-13_101500", AppBackupPhase.APK, 40 * MB, 1_900 * MB),
    )

    val done = running.copy(result = AppBackupResult.Done("2026-12-13_101500", 1_240 * MB))

    val failed = running.copy(result = AppBackupResult.Failed(UiText.Raw("not enough free space in /sdcard/SaveBackups")))

    fun state(open: Boolean = true) = AppBackupsUiState(
        available = true,
        folder = "v0.1.8",
        supported = true,
        open = open,
        listed = true,
        apps = rows,
        gameFilesApps = setOf("gamehub.lite", "app.gamenative"),
    )
}
