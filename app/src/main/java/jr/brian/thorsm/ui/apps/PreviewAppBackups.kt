package jr.brian.thorsm.ui.apps

import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.data.apps.AppFlag
import jr.brian.thorsm.data.apps.InstalledApp
import jr.brian.thorsm.data.progress.ProgressRun
import jr.brian.thorsm.data.progress.RunCommand
import jr.brian.thorsm.data.progress.RunEnd
import jr.brian.thorsm.data.progress.RunProgress

/** Previews only: a few listed apps and backups at each stage. */
internal object PreviewAppBackups {
    private const val MB = 1024L * 1024L
    private const val NOW = 1_796_872_904L
    private const val PID = 4242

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

    val running = ProgressRun(
        "v0.1.8", RunCommand.APP_BACKUP, "gamehub.lite", NOW,
        progress = progress("data", 640 * MB, NOW + 60),
        first = progress("apk", 40 * MB, NOW + 10),
    )

    val done = running.copy(end = RunEnd.Done("appbackup: gamehub.lite backed up (2026-12-13_101500, ${1_240 * MB} bytes)"))

    val failed = running.copy(end = RunEnd.Failed(UiText.Raw("not enough free space in /sdcard/SaveBackups")))

    private fun progress(phase: String, done: Long, time: Long) =
        RunProgress(time, "0.1.8", PID, RunCommand.APP_BACKUP, "gamehub.lite", "2026-12-13_101500", phase, done, 1_900 * MB)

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
