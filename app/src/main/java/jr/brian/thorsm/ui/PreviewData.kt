package jr.brian.thorsm.ui

import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.script.ScriptPackage
import jr.brian.thorsm.data.script.StatusFile
import jr.brian.thorsm.domain.ActiveSource
import jr.brian.thorsm.domain.ActiveState
import jr.brian.thorsm.domain.InstalledVersion
import jr.brian.thorsm.ui.tools.WatchedEmulator
import java.time.LocalDateTime

/** Sample state for @Preview functions only. */
object PreviewData {
    private val time = LocalDateTime.of(2026, 12, 7, 11, 4, 43)

    val versions = listOf(
        InstalledVersion("8.4-auto", "8.4", ScriptPackage.AUTO, "/sdcard/Download/AynRamScript/8.4-auto", null, emptyList(), false, 0),
        InstalledVersion(
            "8.3-16gb", "8.3", ScriptPackage.GB16, "/sdcard/Download/AynRamScript/8.3-16gb",
            StatusFile(time, "running (pid 28149), plus", false, ""), emptyList(), true, 0,
        ),
    )

    /** A folder installed as 9.1 that AynRamScript updated to 9.2 from its own menu. */
    val selfUpdatedVersion = InstalledVersion(
        "9.1-auto", "9.2", ScriptPackage.AUTO, "/sdcard/Download/AynRamScript/9.1-auto",
        StatusFile(time, "updated from 9.1 to 9.2 and started again (pid 28149), plus", false, ""), emptyList(), true, 0,
        updatedFrom = "9.1",
    )

    val snapshot = ScriptSnapshot(
        loaded = true,
        storageGranted = true,
        rootAvailable = true,
        versions = versions,
        active = ActiveState("8.3-16gb", ActiveSource.RUNNING_COPY, "8.3-16gb", time, true, 28149, "plus", false, "8.3", "16gb"),
    )

    /** AynRamScript 8.6's status line after a start, naming the apps it watches by package. */
    val watchingStatus = StatusFile(
        time,
        "running (pid 18342), plus. Watching app.gamenative com.droiddeck.launcher dev.eden.eden_emulator.nightly",
        true,
        "",
    )

    /** The names those apps have on the handheld. */
    val appNames = mapOf(
        "app.gamenative" to "GameNative",
        "com.droiddeck.launcher" to "DroidDeck",
        "dev.eden.eden_emulator.nightly" to "Eden Nightly",
    )

    const val SAVESCRIPT = "SaveScript"
    const val SAVESCRIPT_FOLDER = "v0.1.2"
    const val SAVESCRIPT_CONF = "savescript.conf"
    const val SAVESCRIPT_EXAMPLE = "savescript.conf.example"
    const val SAVESCRIPT_ENABLED = "ENABLED"

    /** SaveScript's watch list on a Thor with some of the emulators installed, installed first. */
    val emulators = listOf(
        WatchedEmulator("lime3ds", "io.github.lime3ds.android", "Azahar", showId = true),
        WatchedEmulator("aethersx2", "xyz.aethersx2.android", "NetherSX2"),
        WatchedEmulator("ppsspp", "org.ppsspp.ppssppgold", "PPSSPP Gold"),
        WatchedEmulator("retroarch", "com.retroarch", "RetroArch"),
        WatchedEmulator("azahar", "org.azahar_emu.azahar", null),
        WatchedEmulator("duckstation", "com.github.stenzek.duckstation", null),
        WatchedEmulator("melonds", "me.magnum.melonds", null),
    )
    val enabledEmulators = setOf("lime3ds", "aethersx2", "ppsspp", "retroarch", "azahar", "melonds")
}
