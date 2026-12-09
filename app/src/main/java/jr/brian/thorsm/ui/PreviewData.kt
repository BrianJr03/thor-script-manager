package jr.brian.thorsm.ui

import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.script.ScriptPackage
import jr.brian.thorsm.data.script.StatusFile
import jr.brian.thorsm.domain.ActiveSource
import jr.brian.thorsm.domain.ActiveState
import jr.brian.thorsm.domain.InstalledVersion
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

    val snapshot = ScriptSnapshot(
        loaded = true,
        storageGranted = true,
        rootAvailable = true,
        versions = versions,
        active = ActiveState("8.3-16gb", ActiveSource.RUNNING_COPY, "8.3-16gb", time, true, 28149, "plus", false, "8.3", "16gb"),
    )
}
