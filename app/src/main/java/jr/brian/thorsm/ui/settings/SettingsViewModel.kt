package jr.brian.thorsm.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.R
import jr.brian.thorsm.core.AppLog
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.conf.ConfKeyValue
import jr.brian.thorsm.data.conf.ConfKeys
import jr.brian.thorsm.data.root.RootShell
import jr.brian.thorsm.data.settings.AppSettings
import jr.brian.thorsm.data.settings.DefaultPackage
import jr.brian.thorsm.data.settings.SettingsStore
import jr.brian.thorsm.data.settings.StartMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val snapshot: ScriptSnapshot = ScriptSnapshot(),
    val installRoot: String = "",
    val rootError: String? = null,
    val options: ScriptOptions = ScriptOptions(),
)

/** What the script's installed versions can do that Settings offers, read from their files. */
data class ScriptOptions(
    /** An installed version can start without its menu, so "Start without the menu" shows. */
    val skipMenu: Boolean = false,
    /** The script's notification in the target version's settings file; null when that version has no such setting. */
    val notification: NotificationOption? = null,
    /** PC save backups' size cap and Steam Cloud choice in the target version; null when that version has neither. */
    val pcBackup: PcBackupOption? = null,
    /** How many app backups the target version keeps per app; null when that version has no app backups. */
    val appKeep: AppKeepOption? = null,
    /** The target version's settings that have no card of their own; null when it knows none of them. */
    val config: ConfigOption? = null,
)

/** The More settings card: [rows] as [folder]'s settings file has them, plus why the last change wasn't saved, if it wasn't. */
data class ConfigOption(val folder: String, val rows: List<ConfKeyValue>, val error: UiText? = null) {
    /** Choosing [value] for [key] changes the file: one of [rows], a value it takes, and not the one already read. */
    fun changes(key: String, value: String): Boolean {
        val row = rows.firstOrNull { it.key.key == key } ?: return false
        return value != row.value && ConfKeys.isValid(row.key.type, value)
    }

    companion object {
        /** The card for [folder]: only rows Settings has text for, null when none is left. */
        fun of(folder: String, rows: List<ConfKeyValue>): ConfigOption? =
            rows.filter { ConfKeyTexts.of(it.key.key) != null }.takeIf { it.isNotEmpty() }?.let { ConfigOption(folder, it) }
    }
}

/**
 * The App backups to keep card: [count] (one of [choices], or what [folder]'s settings file has), plus why the last
 * change wasn't saved, if it wasn't.
 */
data class AppKeepOption(val folder: String, val choices: List<Int>, val count: Int, val error: UiText? = null) {
    /** Choosing [count] changes the file: not the count already set. */
    fun changes(count: Int): Boolean = count != this.count

    companion object {
        /** The card for [folder] keeping [count]: a count set by hand that isn't one of [offered] still shows as its own chip. */
        fun of(folder: String, offered: List<Int>, count: Int): AppKeepOption = AppKeepOption(folder, (offered + count).distinct().sorted(), count)
    }
}

/** The Notification card: [on] as [folder]'s settings file has it, and why the last change wasn't saved, if it wasn't. */
data class NotificationOption(val folder: String, val on: Boolean, val error: UiText? = null)

/**
 * The PC save backups card: [sizeMb] (one of [sizeChoicesMb], or what [folder]'s settings file has) and whether games
 * with Steam Cloud are backed up ([steamCloud]), plus why the last change wasn't saved, if it wasn't.
 */
data class PcBackupOption(
    val folder: String,
    val sizeChoicesMb: List<Int>,
    val sizeMb: Int,
    val steamCloud: Boolean,
    val error: UiText? = null,
) {
    /** Choosing [mb] changes the file: not the size already set (a hand-set `0` stays as it is, ThorSM never writes it). */
    fun changesSize(mb: Int): Boolean = mb != sizeMb

    /** Choosing [backup] changes the file: not the choice already set. */
    fun changesSteamCloud(backup: Boolean): Boolean = backup != steamCloud
}

sealed interface SettingsIntent {
    data class SetDefaultPackage(val value: DefaultPackage) : SettingsIntent
    data class SetStartMode(val value: StartMode) : SettingsIntent
    data class SetStartWithoutMenu(val enabled: Boolean) : SettingsIntent
    data class SetNotification(val enabled: Boolean) : SettingsIntent
    data class SetPcSizeMb(val mb: Int) : SettingsIntent
    data class SetPcSteamCloud(val backup: Boolean) : SettingsIntent
    data class SetAppKeep(val count: Int) : SettingsIntent
    data class SetConfKey(val key: String, val value: String) : SettingsIntent
    data class SetLivePoll(val seconds: Int) : SettingsIntent
    data class SetSecondDisplay(val enabled: Boolean) : SettingsIntent
    data class SetReleaseAlerts(val enabled: Boolean) : SettingsIntent
    data class SetRestartIfStopped(val enabled: Boolean) : SettingsIntent
    data class GrantStorage(val packageName: String) : SettingsIntent
    data object Refresh : SettingsIntent
}

@HiltViewModel(assistedFactory = SettingsViewModel.Factory::class)
class SettingsViewModel @AssistedInject constructor(
    @Assisted private val profileId: String,
    private val store: SettingsStore,
    repositories: ScriptRepositories,
    private val root: RootShell,
) : ViewModel() {
    private val services = repositories.get(profileId)
    private val repository = services.scripts
    private val folders = services.folders
    private val profile = services.profile

    /** Bumped after a card writes the settings file, so it is read again. */
    private val confWrites = MutableStateFlow(0)
    private val notificationError = MutableStateFlow<UiText?>(null)
    private val pcBackupError = MutableStateFlow<UiText?>(null)
    private val appKeepError = MutableStateFlow<UiText?>(null)
    private val configError = MutableStateFlow<UiText?>(null)

    /** Read again only when the installed versions, the target version or its settings file change, not on every poll. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val options: Flow<ScriptOptions> =
        combine(
            repository.state.map { snapshot -> snapshot.versions.map { it.folderName } to snapshot.targetFolder }.distinctUntilChanged(),
            confWrites,
        ) { versions, _ -> versions }
            .mapLatest { (names, target) ->
                ScriptOptions(
                    skipMenu = names.any { folders.takesWindowSkip(it) },
                    notification = notificationOf(target),
                    pcBackup = pcBackupOf(target),
                    appKeep = appKeepOf(target),
                    config = target?.let { ConfigOption.of(it, folders.confKeys(it)) },
                )
            }
            .onStart { emit(ScriptOptions()) }
            .combine(notificationError) { options, error -> options.copy(notification = options.notification?.copy(error = error)) }
            .combine(pcBackupError) { options, error -> options.copy(pcBackup = options.pcBackup?.copy(error = error)) }
            .combine(appKeepError) { options, error -> options.copy(appKeep = options.appKeep?.copy(error = error)) }
            .combine(configError) { options, error -> options.copy(config = options.config?.copy(error = error)) }

    val state: StateFlow<SettingsUiState> = combine(store.settingsFor(profileId), repository.state, options) { s, snapshot, options ->
        SettingsUiState(s, snapshot, folders.root.absolutePath, root.lastError, options)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        // Start from what is already known, so the first frame doesn't report a missing root shell.
        SettingsUiState(snapshot = repository.state.value, installRoot = folders.root.absolutePath, rootError = root.lastError),
    )

    /** Whether the control panel belongs on the bottom display; null until the setting is read. */
    val useSecondDisplay: StateFlow<Boolean?> = store.settings.map<AppSettings, Boolean?> { it.useSecondDisplay }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun onIntent(intent: SettingsIntent) {
        viewModelScope.launch {
            when (intent) {
                is SettingsIntent.SetDefaultPackage -> store.setDefaultPackage(intent.value, profileId)
                is SettingsIntent.SetStartMode -> store.setStartMode(intent.value, profileId)
                is SettingsIntent.SetStartWithoutMenu -> store.setStartWithoutMenu(intent.enabled, profileId)
                is SettingsIntent.SetNotification -> setNotification(intent.enabled)
                is SettingsIntent.SetPcSizeMb -> if (state.value.options.pcBackup?.changesSize(intent.mb) == true) {
                    setPcBackup("size cap ${intent.mb} MB") { folders.writePcSizeMb(it, intent.mb) }
                }
                is SettingsIntent.SetPcSteamCloud -> if (state.value.options.pcBackup?.changesSteamCloud(intent.backup) == true) {
                    setPcBackup("Steam Cloud ${if (intent.backup) "backup" else "skip"}") { folders.writePcSteamCloud(it, intent.backup) }
                }
                is SettingsIntent.SetAppKeep -> if (state.value.options.appKeep?.changes(intent.count) == true) setAppKeep(intent.count)
                is SettingsIntent.SetConfKey -> if (state.value.options.config?.changes(intent.key, intent.value) == true) {
                    setConfKey(intent.key, intent.value)
                }
                is SettingsIntent.SetLivePoll -> store.setLivePollSeconds(intent.seconds)
                is SettingsIntent.SetSecondDisplay -> store.setUseSecondDisplay(intent.enabled)
                is SettingsIntent.SetReleaseAlerts -> store.setReleaseAlerts(intent.enabled, profileId)
                is SettingsIntent.SetRestartIfStopped -> store.setRestartIfStopped(intent.enabled, profileId)
                is SettingsIntent.GrantStorage -> repository.grantStorageWithRoot(intent.packageName)
                SettingsIntent.Refresh -> repository.refresh()
            }
        }
    }

    /** The Notification card for [folder]: shown when its version knows the setting. */
    private suspend fun notificationOf(folder: String?): NotificationOption? {
        val switch = profile.notification ?: return null
        if (folder == null || !folders.knows(folder, switch)) return null
        return NotificationOption(folder, folders.switchOn(folder, switch))
    }

    /** Writes the notification setting into the target version's settings file; it applies on the next start. */
    private suspend fun setNotification(enabled: Boolean) {
        val switch = profile.notification ?: return
        val folder = state.value.options.notification?.folder ?: return
        folders.writeSwitch(folder, switch, enabled)
            .onSuccess { notificationError.value = null }
            .onFailure { e ->
                AppLog.w(TAG, e) { "could not turn the notification ${if (enabled) "on" else "off"} in $folder" }
                val file = profile.config?.file.orEmpty()
                notificationError.value = UiText.Res(R.string.settings_save_failed, listOf(file, e.message.orEmpty()))
            }
        confWrites.update { it + 1 }
        // A new settings file changes what the version folder holds.
        repository.refresh()
    }

    /** The PC save backups card for [folder]: shown when its version knows the settings. */
    private suspend fun pcBackupOf(folder: String?): PcBackupOption? {
        val spec = profile.pcBackup ?: return null
        val values = folder?.let { folders.pcBackup(it) } ?: return null
        // A size set by hand that isn't one of the choices still shows, as its own chip.
        val choices = (spec.sizeChoicesMb + values.sizeMb).distinct().sorted()
        return PcBackupOption(folder, choices, values.sizeMb, values.steamCloud)
    }

    /** Writes one PC backup setting ([what], for the log) into the target version's settings file with [write]. */
    private suspend fun setPcBackup(what: String, write: suspend (String) -> Result<Unit>) {
        val folder = state.value.options.pcBackup?.folder ?: return
        write(folder)
            .onSuccess { pcBackupError.value = null }
            .onFailure { e ->
                AppLog.w(TAG, e) { "could not save the PC $what in $folder" }
                val file = profile.config?.file.orEmpty()
                pcBackupError.value = UiText.Res(R.string.settings_save_failed, listOf(file, e.message.orEmpty()))
            }
        confWrites.update { it + 1 }
        // A new settings file changes what the version folder holds.
        repository.refresh()
    }

    /** The App backups to keep card for [folder]: shown when its version has app backups. */
    private suspend fun appKeepOf(folder: String?): AppKeepOption? {
        val spec = profile.appBackups ?: return null
        val count = folder?.let { folders.appKeep(it) } ?: return null
        return AppKeepOption.of(folder, spec.keepChoices, count)
    }

    /** Writes how many app backups to keep into the target version's settings file; it applies to the next backup. */
    private suspend fun setAppKeep(count: Int) {
        val folder = state.value.options.appKeep?.folder ?: return
        folders.writeAppKeep(folder, count)
            .onSuccess { appKeepError.value = null }
            .onFailure { e ->
                AppLog.w(TAG, e) { "could not save app backups to keep ($count) in $folder" }
                val file = profile.config?.file.orEmpty()
                appKeepError.value = UiText.Res(R.string.settings_save_failed, listOf(file, e.message.orEmpty()))
            }
        confWrites.update { it + 1 }
        // A new settings file changes what the version folder holds.
        repository.refresh()
    }

    /** Writes one generic setting into the target version's settings file. */
    private suspend fun setConfKey(name: String, value: String) {
        val folder = state.value.options.config?.folder ?: return
        val key = profile.config?.keys?.firstOrNull { it.key == name } ?: return
        folders.writeConfKey(folder, key, value)
            .onSuccess { configError.value = null }
            .onFailure { e ->
                AppLog.w(TAG, e) { "could not save $name=$value in $folder" }
                val file = profile.config?.file.orEmpty()
                configError.value = UiText.Res(R.string.settings_save_failed, listOf(file, e.message.orEmpty()))
            }
        confWrites.update { it + 1 }
        // A new settings file changes what the version folder holds.
        repository.refresh()
    }

    @AssistedFactory
    interface Factory {
        fun create(profileId: String): SettingsViewModel
    }

    private companion object {
        const val TAG = "SettingsViewModel"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
