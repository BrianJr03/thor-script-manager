package jr.brian.thorsm.ui.apps

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.apps.AppBackup
import jr.brian.thorsm.data.apps.AppBackupRequest
import jr.brian.thorsm.data.apps.AppBackupResult
import jr.brian.thorsm.data.apps.AppList
import jr.brian.thorsm.data.apps.AppsRead
import jr.brian.thorsm.data.apps.appBackupResult
import jr.brian.thorsm.data.progress.ProgressRun
import jr.brian.thorsm.data.progress.RunCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AppBackupsIntent {
    /** Opens the picker and makes the app list again. */
    data object Open : AppBackupsIntent
    data object Refresh : AppBackupsIntent

    /** B: closes the confirmation, else the picker. */
    data object Back : AppBackupsIntent
    data object Close : AppBackupsIntent
    data class Filter(val filter: AppsFilter) : AppBackupsIntent
    data class Search(val query: String) : AppBackupsIntent
    data class Focus(val packageName: String) : AppBackupsIntent

    /** A on an app: opens the confirmation. Ignored for an app that can't be backed up, or while a backup runs. */
    data class AskBackup(val packageName: String) : AppBackupsIntent
    data object ToggleGameFiles : AppBackupsIntent
    data object CancelBackup : AppBackupsIntent

    /** Starts the confirmed backup in the background. */
    data object ConfirmBackup : AppBackupsIntent

    /** Hides the last backup's result and why one didn't start. */
    data object DismissResult : AppBackupsIntent

    /** The pane came on screen or left it (another section). */
    data class PaneShown(val shown: Boolean) : AppBackupsIntent
}

/** What the app backup picker needs from a script ([ServicesAppBackupsSource] in the app); a test passes its own. */
interface AppBackupsSource {
    /** The script's shared state: the version the screens act on and whether a command runs. */
    val scripts: StateFlow<ScriptSnapshot>

    /** The long run started last (the app backups repository's run): a backup, or another command's run. */
    val run: StateFlow<ProgressRun?>

    /** The apps whose data holds game installs a backup can leave out. */
    val gameFilesApps: Set<String>

    /** [folder]'s version has the app commands. */
    suspend fun supported(folder: String): Boolean

    /** [folder]'s last app list, without making it again. */
    suspend fun read(folder: String): AppList?
    suspend fun refresh(folder: String): AppsRead

    /** The app backups in [folder]'s last snapshots list. */
    suspend fun backups(folder: String): List<AppBackup>

    /** App names for [packages], by package; an app ThorSM can't see is left out. */
    suspend fun labels(packages: List<String>): Map<String, String>

    /** Free bytes where the backups go; null when that can't be told. */
    suspend fun freeBytes(folder: String): Long?

    /** Starts the backup; null when it started, else why not. */
    suspend fun start(folder: String, request: AppBackupRequest): UiText?

    /** Follows a backup that runs now in [folder], started before ThorSM opened again. */
    suspend fun resume(folder: String)
    fun dismiss()
}

/**
 * The app backup picker's flows, apart from the ViewModel so they can be tested: reads the target version's last app
 * list when the version changes, makes it again when the picker opens or Refresh is pressed, and starts the confirmed
 * backup, reading the backups again once it's done. The bottom screen follows the pane through [focus].
 */
class AppBackupsController(
    private val source: AppBackupsSource,
    private val focus: AppBackupsFocusStore,
    private val scope: CoroutineScope,
    started: SharingStarted = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
) {
    private val picker = MutableStateFlow(AppBackupsUiState(available = true, gameFilesApps = source.gameFilesApps))

    /** The backup confirmed last, in its folder, until it's known whether SaveScript refused it. */
    private var confirmed: Pair<String, String>? = null

    val state: StateFlow<AppBackupsUiState> = combine(source.scripts, source.run, picker, ::uiState)
        .stateIn(scope, started, uiState(source.scripts.value, source.run.value, picker.value))

    init {
        scope.launch {
            source.scripts.map { it.targetFolder }.distinctUntilChanged().collect { folder ->
                picker.update { it.copy(folder = folder, supported = null, listed = false, apps = emptyList(), error = null, confirm = null) }
                folder?.let { load(it) }
            }
        }
        scope.launch {
            // A backup that just ended added one: read the backups again.
            source.run.map { it?.appBackupResult is AppBackupResult.Done }.distinctUntilChanged().collect { done ->
                if (done) picker.value.folder?.let { reloadBackups(it) }
            }
        }
        scope.launch {
            // The backup asked for was refused, and the run that held the lock is followed instead: say it didn't start.
            source.run.map { it?.insteadOf }.distinctUntilChanged().collect { refused ->
                if (refused != null && refused.command == RunCommand.APP_BACKUP && confirmed == (refused.folder to refused.subject)) {
                    confirmed = null
                    picker.update { it.copy(startError = UiText.Res(R.string.progress_end_refused)) }
                }
            }
        }
        scope.launch {
            state.map { it.panelState() }.distinctUntilChanged().collect { focus.show(it) }
        }
    }

    fun onIntent(intent: AppBackupsIntent) {
        when (intent) {
            AppBackupsIntent.Open -> {
                picker.update { it.copy(open = true, filter = AppsFilter.ALL, query = "", confirm = null) }
                refresh()
            }
            AppBackupsIntent.Refresh -> refresh()
            AppBackupsIntent.Back -> picker.update { if (it.confirm != null) it.copy(confirm = null) else closed(it) }
            AppBackupsIntent.Close -> picker.update(::closed)
            is AppBackupsIntent.Filter -> picker.update { it.copy(filter = intent.filter) }
            is AppBackupsIntent.Search -> picker.update { it.copy(query = intent.query) }
            is AppBackupsIntent.Focus -> picker.update { it.copy(focused = intent.packageName) }
            is AppBackupsIntent.AskBackup -> ask(intent.packageName)
            AppBackupsIntent.ToggleGameFiles -> picker.update { p ->
                p.copy(confirm = p.confirm?.let { c -> c.copy(skipGameFiles = c.skipGameFiles?.let { !it }) })
            }
            AppBackupsIntent.CancelBackup -> picker.update { it.copy(confirm = null) }
            AppBackupsIntent.ConfirmBackup -> confirm()
            AppBackupsIntent.DismissResult -> {
                picker.update { it.copy(startError = null) }
                source.dismiss()
            }
            is AppBackupsIntent.PaneShown -> picker.update { it.copy(shown = intent.shown) }
        }
    }

    private fun closed(state: AppBackupsUiState): AppBackupsUiState = state.copy(open = false, confirm = null, focused = null)

    private fun current(): AppBackupsUiState = state.value

    /** The version's last list, whether it has the commands, and a backup that runs now. */
    private suspend fun load(folder: String) {
        val supported = source.supported(folder)
        picker.update { if (it.folder == folder) it.copy(supported = supported) else it }
        if (!supported) return
        source.resume(folder)
        val list = source.read(folder)
        val rows = rowsOf(folder, list)
        picker.update { if (it.folder == folder) it.copy(listed = list != null, apps = rows) else it }
    }

    private fun refresh() {
        val asked = picker.value
        val folder = asked.folder ?: return
        if (asked.loading || asked.supported != true) return
        picker.update { it.copy(loading = true) }
        scope.launch {
            try {
                val read = source.refresh(folder)
                val rows = rowsOf(folder, read.list)
                picker.update { if (it.folder == folder) it.copy(listed = read.list != null, apps = rows, error = read.error) else it }
            } finally {
                picker.update { it.copy(loading = false) }
            }
        }
    }

    private suspend fun reloadBackups(folder: String) {
        val backups = source.backups(folder)
        picker.update { p ->
            if (p.folder != folder) return@update p
            val labels = p.apps.associate { it.packageName to it.label }
            p.copy(apps = appRows(p.apps.map { it.app }, labels, backups))
        }
    }

    private suspend fun rowsOf(folder: String, list: AppList?): List<AppRow> {
        val apps = list?.apps.orEmpty()
        if (apps.isEmpty()) return emptyList()
        return appRows(apps, source.labels(apps.map { it.packageName }), source.backups(folder))
    }

    /** The confirmation for [packageName], then the free space where the backups go. */
    private fun ask(packageName: String) {
        val now = current()
        val folder = now.folder ?: return
        val row = now.apps.firstOrNull { it.packageName == packageName } ?: return
        // A touch tap opens the prompt without moving focus: the bottom screen shows the app asked for.
        picker.update { it.copy(focused = packageName) }
        if (!now.canStart || !row.app.canBackUp) return
        val gameFiles = if (packageName in source.gameFilesApps) true else null
        picker.update { it.copy(confirm = AppConfirm(row, skipGameFiles = gameFiles), startError = null) }
        scope.launch {
            val free = source.freeBytes(folder)
            picker.update { p -> p.copy(confirm = p.confirm?.takeIf { it.row.packageName == packageName }?.copy(freeBytes = free) ?: p.confirm) }
        }
    }

    private fun confirm() {
        val now = current()
        val folder = now.folder ?: return
        val asked = now.confirm ?: return
        if (!now.canStart) return
        picker.update { it.copy(confirm = null, startError = null) }
        source.dismiss()
        confirmed = folder to asked.row.packageName
        scope.launch {
            val error = source.start(folder, AppBackupRequest(asked.row.packageName, keepGameFiles = asked.skipGameFiles == false))
            if (error != null) picker.update { it.copy(startError = UiText.Res(R.string.app_backups_start_failed, listOf(error))) }
        }
    }

    private fun uiState(scripts: ScriptSnapshot, run: ProgressRun?, picker: AppBackupsUiState): AppBackupsUiState =
        picker.copy(
            run = run?.takeIf { it.folder == picker.folder && it.command == RunCommand.APP_BACKUP },
            busy = scripts.busy != null,
            longRun = scripts.longRun,
        )

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
