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
import jr.brian.thorsm.data.meminfo.MemInfoReader
import jr.brian.thorsm.data.script.ScriptPackage
import jr.brian.thorsm.data.settings.SettingsStore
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
    val selected: ScriptPackage,
    val recommended: ScriptPackage,
    /** The install root's name on disk (AynRamScript, or AYNRAMSCRIPT when a manual install made it). */
    val rootName: String,
)

/** After an install: offer to copy dropcache.conf from [from] into [to]. */
data class CopyConfOffer(val to: String, val from: String)

data class VersionsLocal(
    val install: InstallDialog? = null,
    val copyConf: CopyConfOffer? = null,
    val deleteFolder: String? = null,
    val message: UiText? = null,
    val memTotalKb: Long = 0,
)

data class VersionsUiState(
    val snapshot: ScriptSnapshot = ScriptSnapshot(),
    val releases: ReleasesState = ReleasesState(),
    val local: VersionsLocal = VersionsLocal(),
)

sealed interface VersionsIntent {
    data class LoadReleases(val force: Boolean) : VersionsIntent
    data class OpenInstall(val release: Release) : VersionsIntent
    data class SelectPackage(val pkg: ScriptPackage) : VersionsIntent
    data object ConfirmInstall : VersionsIntent
    data object CancelInstall : VersionsIntent
    data object AcceptCopyConf : VersionsIntent
    data object DeclineCopyConf : VersionsIntent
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

    val state: StateFlow<VersionsUiState> = combine(scripts.state, releases.state, local) { s, r, l ->
        VersionsUiState(s, r, l)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        // Start from what is already known, so the first frame isn't an empty section.
        VersionsUiState(scripts.state.value, releases.state.value, local.value),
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
            VersionsIntent.DeclineCopyConf -> local.update { it.copy(copyConf = null) }
            is VersionsIntent.RequestDelete -> requestDelete(intent.folder)
            VersionsIntent.ConfirmDelete -> delete()
            VersionsIntent.CancelDelete -> local.update { it.copy(deleteFolder = null) }
            VersionsIntent.DismissMessage -> local.update { it.copy(message = null) }
        }
    }

    private suspend fun openInstall(release: Release) {
        val available = ScriptPackage.entries.filter { it in release.assets }
        if (available.isEmpty()) return
        val memTotalKb = local.value.memTotalKb
        val byRam = ScriptPackage.forMemTotal(memTotalKb)
        val defaultPackage = settings.settingsFor(profileId).first().defaultPackage
        val preferred = ScriptPackage.fromKey(defaultPackage.variantKey(folders.profile, memTotalKb)) ?: ScriptPackage.AUTO
        val selected = preferred.takeIf { it in available } ?: available.first()
        local.update { it.copy(install = InstallDialog(release, selected, byRam, folders.root.name)) }
    }

    private fun install() {
        val dialog = local.value.install ?: return
        if (releases.state.value.install != null) return
        viewModelScope.launch {
            // The folder to offer dropcache.conf from: the active version, else the last one run, else the newest other.
            val before = scripts.state.value
            releases.install(dialog.release, dialog.selected)
                .onSuccess { folder ->
                    local.update { it.copy(install = null, message = UiText.Res(R.string.versions_installed, listOf(folder))) }
                    scripts.refresh()
                    val source = listOfNotNull(before.active.activeFolder, before.active.lastRanFolder)
                        .plus(before.versions.map { it.folderName })
                        .firstOrNull { it != folder && before.version(it)?.hasConf == true }
                    val targetHasConf = scripts.state.value.version(folder)?.hasConf == true
                    if (source != null && !targetHasConf) local.update { it.copy(copyConf = CopyConfOffer(folder, source)) }
                }
                .onFailure { e ->
                    local.update {
                        it.copy(install = null, message = UiText.Res(R.string.versions_install_failed, listOf(e.message.orEmpty())))
                    }
                }
        }
    }

    private fun copyConf() {
        val offer = local.value.copyConf ?: return
        local.update { it.copy(copyConf = null) }
        viewModelScope.launch {
            val message = folders.copyConf(offer.from, offer.to).fold(
                onSuccess = { UiText.Res(R.string.versions_conf_copied, listOf(offer.from, offer.to)) },
                onFailure = { UiText.Res(R.string.versions_conf_copy_failed, listOf(it.message.orEmpty())) },
            )
            local.update { it.copy(message = message) }
            scripts.refresh()
        }
    }

    private fun requestDelete(folder: String) {
        val snapshot = scripts.state.value
        val blocked = when {
            folder == folders.profile.legacyFolder -> UiText.Res(R.string.versions_delete_legacy)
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
            val message = folders.delete(folder).fold(
                onSuccess = { UiText.Res(R.string.versions_deleted, listOf(folder)) },
                onFailure = { UiText.Res(R.string.versions_delete_failed, listOf(it.message.orEmpty())) },
            )
            local.update { it.copy(message = message) }
            scripts.refresh()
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
