package jr.brian.thorsm.ui.snapshots

import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.CommandOutcome
import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.data.games.PcLocation
import jr.brian.thorsm.data.games.containerLabel
import jr.brian.thorsm.data.snapshots.Snapshot
import jr.brian.thorsm.data.snapshots.CopyRequest
import jr.brian.thorsm.data.snapshots.SnapshotGames
import jr.brian.thorsm.data.snapshots.SnapshotsData
import jr.brian.thorsm.data.snapshots.byEmulator
import jr.brian.thorsm.ui.tools.WatchedEmulator

/** One game a snapshot holds: its [name] from the games list (null: show the [key]), or the shared system data. */
data class SnapshotGame(val key: String, val name: String?, val shared: Boolean)

/** What a snapshot's header says it holds. */
sealed interface SnapshotContents {
    /** The header couldn't be read or didn't say. */
    data object Unknown : SnapshotContents

    /** Everything the emulator had: a pre-restore snapshot. */
    data object Everything : SnapshotContents

    data class Games(val games: List<SnapshotGame>) : SnapshotContents
}

/** An emulator with snapshots: named after its app when installed, its snapshots newest first. */
data class SnapshotEmulator(
    val emulator: WatchedEmulator,
    val snapshots: List<Snapshot>,
    /** Game names by key, from the games list. */
    val gameNames: Map<String, String> = emptyMap(),
    /** The key of the emulator's shared system data in a games line (SaveScript's `_shared`); null when it has none. */
    val sharedKey: String? = null,
) {
    val id: String get() = emulator.id
    val newest: Snapshot? get() = snapshots.firstOrNull()
    val oldest: Snapshot? get() = snapshots.lastOrNull()
    val bytes: Long get() = snapshots.sumOf { it.bytes }

    fun snapshot(id: String?): Snapshot? = snapshots.firstOrNull { it.id == id }

    fun contentsOf(snapshot: Snapshot): SnapshotContents = when (val games = snapshot.games) {
        null -> SnapshotContents.Unknown
        SnapshotGames.Everything -> SnapshotContents.Everything
        is SnapshotGames.Chosen -> SnapshotContents.Games(onePerGame(games.keys.map { SnapshotGame(it, gameNames[it], it == sharedKey) }))
    }
}

/**
 * [games] with a PC game listed once: its save folders are separate keys (`compatdata/3855761928:AppData/...` twice
 * for GTA IV), so the ones in the same container with the same name read as one game. Only keys in a known PC container
 * ([containerLabel] names it) are merged; every other emulator's list stays as it is.
 */
fun onePerGame(games: List<SnapshotGame>): List<SnapshotGame> = games.distinctBy { game ->
    val pc = PcLocation.of(game.key)?.takeIf { game.name != null && containerLabel(it.container) !is UiText.Raw }
    if (pc == null) game.key else "${pc.container}$PC_GAME_SEPARATOR${game.name}"
}

/** Between a PC game's container and name in [onePerGame]'s grouping; no container or name holds a NUL. */
private const val PC_GAME_SEPARATOR = '\u0000'

/** Which list the pane shows: the emulators (and apps), one emulator's snapshots, or one app's backups. */
enum class SnapshotsStep { EMULATORS, SNAPSHOTS, APP_BACKUPS }

/**
 * The snapshot browser of one script as the screens show it: the card's summary, and while it is [open] the pane, with
 * the emulators or the [selected] one's snapshots, the [confirm]ation, the running restore and its result.
 */
data class SnapshotsUiState(
    /** The script keeps snapshots; without, there's no card and nothing opens. */
    val available: Boolean = false,
    val folder: String? = null,
    val open: Boolean = false,
    /** The list is being made or read. */
    val loading: Boolean = false,
    /** Why the list couldn't be made again; the last one still shows. */
    val error: UiText? = null,
    /** The folder has a list; false before the first one is made. */
    val listed: Boolean = false,
    /** Every emulator with snapshots, by name. */
    val emulators: List<SnapshotEmulator> = emptyList(),
    val selected: SnapshotEmulator? = null,
    /** The focused snapshot of [selected]. */
    val focused: Snapshot? = null,
    /** The snapshot the confirmation asks about; null while none is open. */
    val confirm: Snapshot? = null,
    /** The snapshot being put back right now. */
    val restoring: Snapshot? = null,
    /** A command of the script is running (a restore, or a button on either screen): Restore waits for it. */
    val busy: Boolean = false,
    /** A long run (a backup, restore, copy, export, import or app backup) goes on in the background: Restore waits. */
    val longRun: Boolean = false,
    /** No root shell: the list can't be made again and nothing can be put back. */
    val rootMissing: Boolean = false,
    /** The last restore's result, until it's dismissed or another command runs. */
    val outcome: CommandOutcome? = null,
    /** The emulator whose row takes focus back now that its snapshots have closed. */
    val focusBack: String? = null,
    /** The open Copy save to… flow; null while none is. */
    val copy: CopyFlow? = null,
    /** The PC apps a save can be copied to, the selected one first. */
    val copyApps: List<WatchedEmulator> = emptyList(),
    /** A copy is running. */
    val copying: Boolean = false,
    /** The last copy's result, until it's dismissed or another copy starts. */
    val copyResult: CopyResult? = null,
    /** The selected emulator runs PC games, so X on a snapshot copies a game's save. */
    val selectedIsPc: Boolean = false,
    /** The script can export and import snapshots. */
    val transferable: Boolean = false,
    /** The open Import flow; null while none is. */
    val import: ImportFlow? = null,
    /** The emulator whose snapshot is being imported right now. */
    val importing: String? = null,
    /** The last import's result, until it's dismissed or another starts. */
    val importResult: ImportResult? = null,
    /** The snapshot being exported right now. */
    val exporting: Snapshot? = null,
    /** The last export's result, until it's dismissed or another starts. */
    val exportResult: ExportResult? = null,
    /** The snapshot row that takes focus once the list shows it (the one just imported). */
    val focusSnapshot: String? = null,
    /** The script has whole app backups, so the emulators step lists the backed-up apps too. */
    val appsAvailable: Boolean = false,
    /** The version knows app backups (an older one shows that it needs an update). */
    val appsSupported: Boolean = true,
    /** Backups kept per app; null when that can't be told. */
    val appKeep: Int? = null,
    /** Every app with backups, A to Z. */
    val apps: List<SnapshotApp> = emptyList(),
    val selectedApp: SnapshotApp? = null,
    /** The focused backup of [selectedApp]. */
    val focusedAppBackup: AppBackup? = null,
    /** The app backup the confirmation asks about; null while none is open. */
    val confirmApp: AppBackup? = null,
    /** The app backup being put back right now. */
    val restoringApp: AppBackup? = null,
) {
    val step: SnapshotsStep
        get() = when {
            selectedApp != null -> SnapshotsStep.APP_BACKUPS
            selected != null -> SnapshotsStep.SNAPSHOTS
            else -> SnapshotsStep.EMULATORS
        }
    val canRestore: Boolean
        get() = !busy && !longRun && !rootMissing && restoring == null && restoringApp == null && !copying && exporting == null && importing == null

    /** A copy can run: nothing else runs and there's root. */
    val canCopy: Boolean get() = canRestore

    /** An export or import can run: the script has them, nothing else runs and there's root. */
    val canTransfer: Boolean get() = transferable && canRestore
    val total: Int get() = emulators.sumOf { it.snapshots.size }
    val newest: Snapshot? get() = emulators.mapNotNull { it.newest }.maxWithOrNull(compareBy<Snapshot> { it.time }.thenBy { it.id })
}

/** What the bottom screen shows while the pane is on screen. */
data class SnapshotsPanelState(
    val step: SnapshotsStep,
    /** The selected emulator, or in the emulators step the focused one; null before one has focus. */
    val emulator: SnapshotEmulator?,
    /** The focused snapshot, in the snapshots step. */
    val focused: Snapshot?,
    /** The emulator runs PC games, so X copies one of its snapshot's games to another app. */
    val copyable: Boolean = false,
    /** Import is open: the bottom screen shows its file or note instead. */
    val import: ImportPanel? = null,
    /** The script can export, so Select on a snapshot exports it. */
    val exportable: Boolean = false,
    /** The focused app (emulators step) or the open one (app backups step); null for an emulator. */
    val app: SnapshotApp? = null,
    /** The focused backup of [app], in the app backups step. */
    val appBackup: AppBackup? = null,
)

/**
 * The browser's own state, apart from the script's: the folder's last [data] and its emulators' names, and where the
 * user is. Its changes are pure, so the flows can be tested without a device.
 */
data class SnapshotsBrowser(
    val folder: String? = null,
    val data: SnapshotsData = SnapshotsData(),
    /** The watch list's emulators, named; an emulator with snapshots but no line here shows by its id. */
    val names: Map<String, WatchedEmulator> = emptyMap(),
    val sharedKey: String? = null,
    val loading: Boolean = false,
    val error: UiText? = null,
    val open: Boolean = false,
    val selected: String? = null,
    val focusedEmulator: String? = null,
    val focused: String? = null,
    val confirm: String? = null,
    val restoring: Snapshot? = null,
    val focusBack: String? = null,
    /** The pane is on screen (not another section), so the bottom screen follows it. */
    val shown: Boolean = false,
    /** The emulators that run PC games, whose snapshots can be copied to another app. */
    val pcEmulators: Set<String> = emptySet(),
    val copy: CopyFlow? = null,
    val copying: CopyRequest? = null,
    val copyResult: CopyResult? = null,
    /** The script can export and import snapshots. */
    val transferable: Boolean = false,
    val import: ImportFlow? = null,
    /** The file in Import's list with focus, for the bottom screen. */
    val importFocused: String? = null,
    val importing: String? = null,
    val importResult: ImportResult? = null,
    val exporting: Snapshot? = null,
    val exportResult: ExportResult? = null,
    val focusSnapshot: String? = null,
    /** The script has whole app backups. */
    val appsAvailable: Boolean = false,
    val appsInfo: AppsInfo = AppsInfo(),
    val selectedApp: String? = null,
    /** The app row with focus in the emulators step; null while an emulator row has it. */
    val focusedApp: String? = null,
    val focusedAppBackup: String? = null,
    val confirmApp: String? = null,
    val restoringApp: AppBackup? = null,
) {
    /** Every app with backups, A to Z, each with its backups newest first. */
    val apps: List<SnapshotApp> by lazy { SnapshotApp.of(data.appBackups, appsInfo.installed) }

    fun app(packageName: String?): SnapshotApp? = apps.firstOrNull { it.packageName == packageName }

    /** Every emulator with snapshots, by name (then id), each with its snapshots newest first. */
    val emulators: List<SnapshotEmulator> by lazy {
        byEmulator(data.snapshots).map { (id, snapshots) ->
            SnapshotEmulator(names[id] ?: WatchedEmulator(id, packageName = "", label = null), snapshots, data.gameNames[id].orEmpty(), sharedKey)
        }.sortedWith(compareBy<SnapshotEmulator, String>(String.CASE_INSENSITIVE_ORDER) { it.emulator.name }.thenBy { it.id })
    }

    fun emulator(id: String?): SnapshotEmulator? = emulators.firstOrNull { it.id == id }

    /** The browser for [folder]: this one when it's the same folder, else a fresh one (another version has its own list). */
    fun forFolder(folder: String?): SnapshotsBrowser =
        if (folder == this.folder) this else SnapshotsBrowser(
            folder = folder, sharedKey = sharedKey, open = open, shown = shown, pcEmulators = pcEmulators, transferable = transferable,
            appsAvailable = appsAvailable,
        )

    fun opened(): SnapshotsBrowser = copy(
        open = true, selected = null, focused = null, confirm = null, focusBack = null, copy = null, import = null, focusSnapshot = null,
        selectedApp = null, focusedAppBackup = null, confirmApp = null,
    )

    fun closed(): SnapshotsBrowser = copy(
        open = false, selected = null, focused = null, confirm = null, focusBack = null, copy = null, import = null, focusSnapshot = null,
        selectedApp = null, focusedAppBackup = null, confirmApp = null,
    )

    /** [emulator]'s snapshots, when it has any. */
    fun selecting(emulator: String): SnapshotsBrowser =
        if (emulator(emulator) == null) this else copy(selected = emulator, focusedEmulator = emulator, focused = null, focusBack = null)

    /**
     * B: goes back a step of an open import (from its first step, to the Import button) or copy, else closes the
     * confirmation, else goes back from the snapshots or an app's backups to the emulators (focusing that row), else
     * closes.
     */
    fun back(): SnapshotsBrowser = when {
        import != null -> import.back()?.let { copy(import = it) } ?: copy(import = null, importFocused = null, focusBack = IMPORT_FOCUS)
        copy != null -> copy(copy = copy.back())
        confirm != null -> copy(confirm = null)
        confirmApp != null -> copy(confirmApp = null)
        selectedApp != null -> copy(selectedApp = null, focusedAppBackup = null, focusBack = appFocusKey(selectedApp))
        selected != null -> copy(selected = null, focused = null, focusBack = selected)
        else -> closed()
    }

    /** Opens Copy save to… for [id], one of the selected PC emulator's snapshots that holds PC games. */
    fun copying(id: String): SnapshotsBrowser {
        val emulator = emulator(selected)?.takeIf { it.id in pcEmulators } ?: return this
        val flow = CopyFlow.start(emulator, id) ?: return this
        return copy(copy = flow, focused = id, copyResult = null)
    }

    /** Opens Import on the emulators, looking for export files. */
    fun openingImport(): SnapshotsBrowser =
        copy(import = ImportFlow(), importFocused = null, importResult = null, selected = null, focused = null, confirm = null, copy = null)

    /** Opens the confirmation for [id], one of the selected emulator's snapshots. */
    fun asking(id: String): SnapshotsBrowser = if (emulator(selected)?.snapshot(id) == null) this else copy(confirm = id, focused = id)

    /** A new list: the selection, focus and confirmation stay while what they point at is still in it. */
    fun withData(data: SnapshotsData, error: UiText?, appsInfo: AppsInfo = this.appsInfo): SnapshotsBrowser {
        val next = copy(data = data, error = error, loading = false, appsInfo = appsInfo).keepingApps(this)
        val selected = next.emulator(selected)
        return next.copy(
            selected = selected?.id,
            focused = focused?.takeIf { selected?.snapshot(it) != null },
            confirm = confirm?.takeIf { selected?.snapshot(it) != null },
            copy = copy?.takeIf { selected?.id == it.source && selected.snapshot(it.snapshot) != null },
            focusBack = if (selected == null && this.selected != null) this.selected else next.focusBack,
        )
    }

    /**
     * The screens' view, with the script's [busy] state, whether a [longRun] goes on, [rootMissing] and its last
     * restore [outcome].
     */
    fun uiState(busy: Boolean, rootMissing: Boolean, outcome: CommandOutcome?, longRun: Boolean = false): SnapshotsUiState {
        val selected = emulator(selected)
        val selectedApp = app(selectedApp)
        return SnapshotsUiState(
            available = true,
            folder = folder,
            open = open,
            loading = loading,
            error = error,
            listed = data.listed,
            emulators = emulators,
            selected = selected,
            focused = selected?.snapshot(focused),
            confirm = selected?.snapshot(confirm),
            restoring = restoring,
            busy = busy,
            longRun = longRun,
            rootMissing = rootMissing,
            outcome = outcome,
            focusBack = focusBack,
            copy = copy,
            copyApps = copy?.let { copyTargets(names, pcEmulators, it.source) }.orEmpty(),
            copying = copying != null,
            copyResult = copyResult,
            selectedIsPc = selected != null && selected.id in pcEmulators,
            transferable = transferable,
            import = import,
            importing = importing,
            importResult = importResult,
            exporting = exporting,
            exportResult = exportResult,
            focusSnapshot = focusSnapshot,
            appsAvailable = appsAvailable,
            appsSupported = appsInfo.supported,
            appKeep = appsInfo.keep,
            apps = apps,
            selectedApp = selectedApp,
            focusedAppBackup = selectedApp?.backup(focusedAppBackup),
            confirmApp = selectedApp?.backup(confirmApp),
            restoringApp = restoringApp,
        )
    }

    /** The bottom screen's view, while the pane is open and on screen; null otherwise. */
    fun panelState(): SnapshotsPanelState? {
        if (!open || !shown) return null
        import?.let { flow ->
            val panel = when (flow.step) {
                ImportStep.FILE -> ImportPanel.FileFocused((flow.files as? ImportFiles.Ready)?.files?.firstOrNull { it.path == importFocused })
                ImportStep.REVIEW -> ImportPanel.Reviewing
            }
            return SnapshotsPanelState(SnapshotsStep.EMULATORS, emulator = null, focused = null, import = panel)
        }
        app(selectedApp)?.let { app ->
            return SnapshotsPanelState(SnapshotsStep.APP_BACKUPS, emulator = null, focused = null, app = app, appBackup = app.backup(focusedAppBackup))
        }
        val selected = emulator(selected)
        return if (selected != null) {
            SnapshotsPanelState(
                SnapshotsStep.SNAPSHOTS, selected, selected.snapshot(focused), copyable = selected.id in pcEmulators, exportable = transferable,
            )
        } else {
            SnapshotsPanelState(SnapshotsStep.EMULATORS, emulator(focusedEmulator), focused = null, app = app(focusedApp))
        }
    }
}

/** [SnapshotsBrowser.focusBack] for the Import button, after Import closes; emulator ids never hold a NUL. */
const val IMPORT_FOCUS = "\u0000import"
