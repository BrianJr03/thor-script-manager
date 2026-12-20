package jr.brian.thorsm.ui.versions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.ReleasesState
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.ScriptSnapshot
import jr.brian.thorsm.data.github.Release
import jr.brian.thorsm.data.install.FolderLockedException
import jr.brian.thorsm.data.integrity.DownloadMismatchException
import jr.brian.thorsm.data.meminfo.MemInfoReader
import jr.brian.thorsm.data.script.ReleasePackage
import jr.brian.thorsm.data.script.packages
import jr.brian.thorsm.data.script.releasePackage
import jr.brian.thorsm.data.settings.SettingsStore
import jr.brian.thorsm.domain.NotRunningYet
import jr.brian.thorsm.domain.StartNewVersion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class InstallDialog(
    val release: Release,
    /** The packages [release] ships for this profile, in the profile's order. */
    val packages: List<ReleasePackage>,
    val selected: ReleasePackage,
    val recommended: ReleasePackage,
    /** The profile has variants to pick from; without them the dialog shows no package choice. */
    val choosePackage: Boolean,
    /** The install root's name on disk (AynRamScript, or AYNRAMSCRIPT when a manual install made it). */
    val rootName: String,
)

/** After an install: offer to copy the settings file [configFile] from [from] into [to]. */
data class CopyConfOffer(val to: String, val from: String, val configFile: String)

data class VersionsLocal(
    val install: InstallDialog? = null,
    val copyConf: CopyConfOffer? = null,
    /** After an install: the new version isn't running yet. Shown once [copyConf] is answered, so settings come first. */
    val startNew: NotRunningYet? = null,
    val deleteFolder: String? = null,
    /** After an install, once [copyConf] and [startNew] are answered: remove the other versions? */
    val cleanup: CleanupOffer? = null,
    val message: UiText? = null,
    val memTotalKb: Long = 0,
)

data class VersionsUiState(
    val snapshot: ScriptSnapshot = ScriptSnapshot(),
    val releases: ReleasesState = ReleasesState(),
    val local: VersionsLocal = VersionsLocal(),
    /** The version folder the script has locked (the legacy folder for the install root), or null. */
    val lockedFolder: String? = null,
) {
    /** [folder]'s files are locked by the script: it is the locked folder, or the locked install root holds it. */
    fun isLocked(folder: String): Boolean =
        lockedFolder != null && (folder == lockedFolder || lockedFolder == snapshot.profile.legacyFolder)
}

sealed interface VersionsIntent {
    data class LoadReleases(val force: Boolean) : VersionsIntent
    data class OpenInstall(val release: Release) : VersionsIntent
    data class SelectPackage(val pkg: ReleasePackage) : VersionsIntent
    data object ConfirmInstall : VersionsIntent
    data object CancelInstall : VersionsIntent
    data object AcceptCopyConf : VersionsIntent
    data object DeclineCopyConf : VersionsIntent

    /** The start-the-new-version offer was answered: [started] with Start (which runs through the control intents). */
    data class DismissStartNew(val started: Boolean) : VersionsIntent

    data class ToggleCleanup(val folder: String) : VersionsIntent
    data object ConfirmCleanup : VersionsIntent
    data object DismissCleanup : VersionsIntent

    data class RequestDelete(val folder: String) : VersionsIntent
    data object ConfirmDelete : VersionsIntent
    data object CancelDelete : VersionsIntent
    data object DismissMessage : VersionsIntent
}

@HiltViewModel(assistedFactory = VersionsViewModel.Factory::class)
class VersionsViewModel @AssistedInject constructor(
    @Assisted private val profileId: String,
    repositories: ScriptRepositories,
    private val settings: SettingsStore,
    private val memInfo: MemInfoReader,
) : ViewModel() {
    private val services = repositories.get(profileId)
    private val scripts = services.scripts
    private val releases = services.releases
    private val folders = services.folders
    private val local = MutableStateFlow(VersionsLocal())
    private val cleanup = VersionsCleanup(FolderCleanupSource(), local, viewModelScope)

    val state: StateFlow<VersionsUiState> = combine(scripts.state, releases.state, local, scripts.lockedFolder) { s, r, l, locked ->
        VersionsUiState(s, r, l, locked)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        // Start from what is already known, so the first frame isn't an empty section.
        VersionsUiState(scripts.state.value, releases.state.value, local.value, scripts.lockedFolder.value),
    )

    init {
        viewModelScope.launch {
            local.update { it.copy(memTotalKb = memInfo.read()?.totalKb ?: 0) }
            releases.load()
        }
    }

    fun onIntent(intent: VersionsIntent) {
        when (intent) {
            is VersionsIntent.LoadReleases -> viewModelScope.launch { releases.load(intent.force) }
            is VersionsIntent.OpenInstall -> viewModelScope.launch { openInstall(intent.release) }
            is VersionsIntent.SelectPackage -> local.update { l -> l.copy(install = l.install?.copy(selected = intent.pkg)) }
            VersionsIntent.ConfirmInstall -> install()
            VersionsIntent.CancelInstall -> local.update { it.copy(install = null) }
            VersionsIntent.AcceptCopyConf -> copyConf()
            VersionsIntent.DeclineCopyConf -> declineCopyConf()
            is VersionsIntent.DismissStartNew -> dismissStartNew(intent.started)
            is VersionsIntent.ToggleCleanup -> cleanup.toggle(intent.folder)
            VersionsIntent.ConfirmCleanup -> cleanup.confirm()
            VersionsIntent.DismissCleanup -> cleanup.dismiss()
            is VersionsIntent.RequestDelete -> requestDelete(intent.folder)
            VersionsIntent.ConfirmDelete -> delete()
            VersionsIntent.CancelDelete -> local.update { it.copy(deleteFolder = null) }
            VersionsIntent.DismissMessage -> local.update { it.copy(message = null) }
        }
    }

    private suspend fun openInstall(release: Release) {
        val profile = folders.profile
        val available = profile.packages.filter { it in release.assets }
        if (available.isEmpty()) return
        val memTotalKb = local.value.memTotalKb
        val defaultPackage = settings.settingsFor(profileId).first().defaultPackage
        val preferred = profile.releasePackage(defaultPackage.variantKey(profile, memTotalKb))
        val selected = preferred?.takeIf { it in available } ?: available.first()
        val byRam = profile.releasePackage(profile.variantForMemTotal(memTotalKb)) ?: selected
        val dialog = InstallDialog(release, available, selected, byRam, profile.variants.isNotEmpty(), folders.root.name)
        local.update { it.copy(install = dialog) }
    }

    private fun install() {
        val dialog = local.value.install ?: return
        if (releases.state.value.install != null) return
        viewModelScope.launch {
            // The folder to offer the settings file from: the active version, else the last one run, else the newest other.
            val before = scripts.state.value
            releases.install(dialog.release, dialog.selected)
                .onSuccess { folder ->
                    local.update { it.copy(install = null, message = UiText.Res(R.string.versions_installed, listOf(folder))) }
                    scripts.refresh()
                    val source = listOfNotNull(before.active.activeFolder, before.active.lastRanFolder)
                        .plus(before.versions.map { it.folderName })
                        .firstOrNull { it != folder && before.version(it)?.hasConf == true }
                    val after = scripts.state.value
                    val targetHasConf = after.version(folder)?.hasConf == true
                    val configFile = folders.profile.config?.file
                    val copyOffer = if (configFile != null && source != null && !targetHasConf) {
                        CopyConfOffer(folder, source, configFile)
                    } else {
                        null
                    }
                    val startOffer = StartNewVersion.afterInstall(folder, dialog.release.tag, after.active, folders.profile)
                    local.update { it.copy(copyConf = copyOffer, startNew = startOffer) }
                    if (copyOffer == null && startOffer == null) cleanup.open(folder, startedNew = false)
                }
                .onFailure { e ->
                    val message = when (e) {
                        is DownloadMismatchException -> UiText.Res(R.string.versions_install_mismatch, listOf(e.assetName))
                        is FolderLockedException -> lockedMessage()
                        else -> UiText.Res(R.string.versions_install_failed, listOf(e.message.orEmpty()))
                    }
                    local.update { it.copy(install = null, message = message) }
                }
        }
    }

    private fun copyConf() {
        val offer = local.value.copyConf ?: return
        // The start offer waits for the copy, so the new version starts with the settings in place.
        val startNext = local.value.startNew
        local.update { it.copy(copyConf = null, startNew = null) }
        viewModelScope.launch {
            val message = folders.copyConf(offer.from, offer.to).fold(
                onSuccess = { UiText.Res(R.string.versions_conf_copied, listOf(offer.from, offer.to)) },
                onFailure = { UiText.Res(R.string.versions_conf_copy_failed, listOf(it.message.orEmpty())) },
            )
            local.update { it.copy(message = message, startNew = startNext) }
            scripts.refresh()
            if (startNext == null) cleanup.open(offer.to, startedNew = false)
        }
    }

    private fun lockedMessage(): UiText = UiText.Res(R.string.error_folder_locked, listOf(folders.profile.name))

    private fun declineCopyConf() {
        val offer = local.value.copyConf ?: return
        local.update { it.copy(copyConf = null) }
        if (local.value.startNew == null) cleanup.open(offer.to, startedNew = false)
    }

    private fun dismissStartNew(started: Boolean) {
        val offer = local.value.startNew ?: return
        local.update { it.copy(startNew = null) }
        cleanup.open(offer.folder, started)
    }

    private fun requestDelete(folder: String) {
        val snapshot = scripts.state.value
        val blocked = when {
            folder == folders.profile.legacyFolder -> UiText.Res(R.string.versions_delete_legacy, listOf(folder))
            folder == snapshot.active.activeFolder -> UiText.Res(R.string.versions_delete_active, listOf(folder))
            else -> null
        }
        local.update { if (blocked != null) it.copy(message = blocked) else it.copy(deleteFolder = folder) }
    }

    private fun delete() {
        val folder = local.value.deleteFolder ?: return
        local.update { it.copy(deleteFolder = null) }
        viewModelScope.launch {
            // Checked again: the active version may have changed while the dialog was open.
            if (folder == scripts.state.value.active.activeFolder) {
                local.update { it.copy(message = UiText.Res(R.string.versions_delete_active, listOf(folder))) }
                return@launch
            }
            val message = scripts.withUnlocked(folder) { folders.delete(folder) }.fold(
                onSuccess = {
                    // A folder copied in later under this name is then asked about, not blocked as changed.
                    services.hashes.forget(folder)
                    UiText.Res(R.string.versions_deleted, listOf(folder))
                },
                onFailure = {
                    if (it is FolderLockedException) lockedMessage() else UiText.Res(R.string.versions_delete_failed, listOf(it.message.orEmpty()))
                },
            )
            local.update { it.copy(message = message) }
            scripts.refresh()
        }
    }

    /** The cleanup's view of this script's folders. */
    private inner class FolderCleanupSource : CleanupSource {
        override val scripts get() = this@VersionsViewModel.scripts.state
        override val legacyFolder get() = folders.profile.legacyFolder
        override suspend fun sizeOf(folder: String) = folders.sizeOf(folder)
        override suspend fun delete(folder: String) = this@VersionsViewModel.scripts.withUnlocked(folder) { folders.delete(folder) }
        override suspend fun forget(folder: String) = services.hashes.forget(folder)
        override suspend fun refresh() {
            this@VersionsViewModel.scripts.refresh()
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(profileId: String): VersionsViewModel
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
