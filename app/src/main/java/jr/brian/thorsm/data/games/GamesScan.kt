package jr.brian.thorsm.data.games

import jr.brian.thorsm.data.github.AppVersion
import jr.brian.thorsm.data.profile.GamesSpec
import jr.brian.thorsm.data.profile.ScriptCommandSpec

/** What the app start does about the games list ([GamesScan.startUp]). */
sealed interface StartUpScan {
    /** The list is fresh enough: nothing runs. */
    data object Skip : StartUpScan

    /** The whole list again, in one run (a version without [GamesSpec.perEmulator]). */
    data object All : StartUpScan

    /** One run per emulator, so a command the user starts meanwhile only waits for the one running. */
    data class PerEmulator(val emulators: List<String>) : StartUpScan
}

/** Which games command runs: the whole list, or one emulator's on a version that keeps the others' lines. */
object GamesScan {
    /** A list (or an emulator's part of it) made this recently isn't made again at the app start, in seconds. */
    const val FRESH_SECONDS = 10 * 60L

    /** [version] (the version folder's runtime version line) makes one emulator's games and keeps the rest. */
    fun perEmulator(spec: GamesSpec, version: String?): Boolean {
        val since = spec.perEmulator?.sinceVersion ?: return false
        return version != null && AppVersion.compare(version, since) >= 0
    }

    /**
     * The command for a picker of [emulator] (null: every emulator): `games <emulator>` when [version] can
     * ([perEmulator]) and the id is a safe word ([ScriptCommandSpec.withValues]), else [all] as it is.
     */
    fun command(all: ScriptCommandSpec, spec: GamesSpec, version: String?, emulator: String?): ScriptCommandSpec {
        val per = spec.perEmulator
        if (emulator == null || per == null || !perEmulator(spec, version)) return all
        return all.copy(args = per.args).withValues(listOf(emulator)) ?: all
    }

    /** Lines made at [scannedAt] (seconds since 1970) are under [FRESH_SECONDS] old at [nowSeconds]. */
    fun isFresh(scannedAt: Long?, nowSeconds: Long): Boolean =
        scannedAt != null && nowSeconds - scannedAt in 0 until FRESH_SECONDS

    /**
     * What the app start runs for [list] (null: none yet). One emulator at a time ([perEmulator]) for the [enabled]
     * ones whose lines aren't fresh; without that, or without a watch list, `games all` unless the list is fresh.
     */
    fun startUp(list: GamesList?, enabled: List<String>?, perEmulator: Boolean, nowSeconds: Long): StartUpScan {
        if (!perEmulator || enabled == null) {
            return if (list != null && isFresh(list.time, nowSeconds)) StartUpScan.Skip else StartUpScan.All
        }
        val stale = enabled.filter { !isFresh(list?.scannedAt(it), nowSeconds) }
        return if (stale.isEmpty()) StartUpScan.Skip else StartUpScan.PerEmulator(stale)
    }
}
