package jr.brian.thorsm.ui.tools

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.ManualRun
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.StatusWarning
import jr.brian.thorsm.data.WindowRun
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.ui.PreviewData
import org.junit.Assert.assertEquals
import org.junit.Test

/** How the apps list run's result, or the wait for the user's run without root, becomes the apps picker's state. */
class AppsListResultTest {

    @Test
    fun doneReadsTheList() {
        assertEquals(AppsListResult.Done, appsListResult(CommandOutcome.Done(FOLDER, APPS, null)))
    }

    @Test
    fun aDeniedOrFailedRootCallSaysWhy() {
        val why = UiText.Res(R.string.error_root_failed, listOf("PServerBinder is not available"))

        val result = appsListResult(CommandOutcome.Failed(FOLDER, APPS, why))

        assertEquals(AppsListResult.Failed(UiText.Res(R.string.apps_list_failed, listOf(why))), result)
    }

    @Test
    fun filesNotTrustedSaysWhy() {
        val why = UiText.Res(R.string.error_files_not_trusted)

        val result = appsListResult(CommandOutcome.Failed(FOLDER, APPS, why))

        assertEquals(AppsListResult.Failed(UiText.Res(R.string.apps_list_failed, listOf(why))), result)
    }

    @Test
    fun aWarningGivesItsAdvice() {
        val result = appsListResult(CommandOutcome.Warning(FOLDER, APPS, PreviewData.watchingStatus, StatusWarning.BUSY))

        assertEquals(AppsListResult.Failed(UiText.Res(R.string.apps_list_failed, listOf(StatusWarning.BUSY.advice))), result)
    }

    @Test
    fun withoutRootItWaitsForTheUsersRun() {
        val snapshot = ScriptSnapshot(manualRun = ManualRun(FOLDER, APPS, "/sdcard/$FOLDER/dropcache_apps.sh", null))

        assertEquals(AppsListResult.Waiting, appsListResult(snapshot, FOLDER, APPS))
    }

    @Test
    fun itWaitsWhileAynRamScriptsWindowIsOpen() {
        val snapshot = ScriptSnapshot(windowRun = WindowRun(FOLDER, APPS, null))

        assertEquals(AppsListResult.Waiting, appsListResult(snapshot, FOLDER, APPS))
    }

    @Test
    fun cancelingTheNoRootDialogFails() {
        assertEquals(
            AppsListResult.Failed(UiText.Res(R.string.apps_list_canceled)),
            appsListResult(ScriptSnapshot(), FOLDER, APPS),
        )
    }

    @Test
    fun anotherCommandsRunOrResultIsNotTheList() {
        val other = ScriptSnapshot(
            manualRun = ManualRun(FOLDER, AynRamScriptCommands.REPORT, "/sdcard/$FOLDER/dropcache_report.sh", null),
            lastOutcome = CommandOutcome.Done(FOLDER, AynRamScriptCommands.REPORT, null),
        )

        assertEquals(AppsListResult.Failed(UiText.Res(R.string.apps_list_canceled)), appsListResult(other, FOLDER, APPS))
    }

    @Test
    fun theUsersRunFinishingReadsTheList() {
        val snapshot = ScriptSnapshot(lastOutcome = CommandOutcome.Done(FOLDER, APPS, PreviewData.watchingStatus))

        assertEquals(AppsListResult.Done, appsListResult(snapshot, FOLDER, APPS))
    }

    @Test
    fun theUsersRunTimingOutSaysWhy() {
        val why = UiText.Res(R.string.error_manual_timeout, listOf("dropcache_status.txt"))
        val snapshot = ScriptSnapshot(lastOutcome = CommandOutcome.Failed(FOLDER, APPS, why))

        assertEquals(AppsListResult.Failed(UiText.Res(R.string.apps_list_failed, listOf(why))), appsListResult(snapshot, FOLDER, APPS))
    }

    @Test
    fun noLauncherInTheFolderSaysWhy() {
        val why = UiText.Res(R.string.error_no_launcher)
        val snapshot = ScriptSnapshot(lastOutcome = CommandOutcome.Failed(FOLDER, APPS, why))

        assertEquals(AppsListResult.Failed(UiText.Res(R.string.apps_list_failed, listOf(why))), appsListResult(snapshot, FOLDER, APPS))
    }

    private companion object {
        const val FOLDER = "8.4-auto"
        val APPS = AynRamScriptCommands.APPS
    }
}
