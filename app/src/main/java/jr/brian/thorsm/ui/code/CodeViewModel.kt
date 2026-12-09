package jr.brian.thorsm.ui.code

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.data.ScriptRepositories
import jr.brian.thorsm.data.code.CodeFocus
import jr.brian.thorsm.data.code.CodeFocusStore
import jr.brian.thorsm.data.code.CodeLine
import jr.brian.thorsm.data.code.ShellExplainer
import jr.brian.thorsm.data.script.ScriptFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class CodeLocal(
    val folder: String? = null,
    val file: String = CODE_FILES.first(),
    val lines: List<CodeLine> = emptyList(),
    val loading: Boolean = false,
    val missing: Boolean = false,
)

data class CodeUiState(
    val versions: List<String> = emptyList(),
    val local: CodeLocal = CodeLocal(),
    val focused: CodeFocus? = null,
)

sealed interface CodeIntent {
    data class SelectVersion(val folder: String) : CodeIntent
    data class SelectFile(val file: String) : CodeIntent
    data class Focus(val line: CodeLine) : CodeIntent
    data class Open(val open: Boolean) : CodeIntent
}

/**
 * The files the Code section shows, in the order they run: the launcher you pick, the control script it calls, the
 * script that keeps running, its limits, and the optional settings.
 */
val CODE_FILES = listOf(
    ScriptFiles.RUN_PLUS,
    ScriptFiles.CTL,
    ScriptFiles.BODY,
    ScriptFiles.TUNING,
    ScriptFiles.CONF_EXAMPLE,
)

@HiltViewModel
class CodeViewModel @Inject constructor(
    repositories: ScriptRepositories,
    private val focusStore: CodeFocusStore,
) : ViewModel() {
    // The selected script's; following a switch to another one comes with the script switcher.
    private val services = repositories.active
    private val repository = services.scripts
    private val folders = services.folders
    private val local = MutableStateFlow(CodeLocal())
    private val explainer = ShellExplainer()

    val state: StateFlow<CodeUiState> = combine(repository.state, local, focusStore.focused) { snapshot, l, f ->
        CodeUiState(snapshot.versions.map { it.folderName }, l, f)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        // Start from what is already known, so the first frame isn't an empty section.
        CodeUiState(repository.state.value.versions.map { it.folderName }, local.value, focusStore.focused.value),
    )

    init {
        viewModelScope.launch {
            val snapshot = repository.state.first { it.loaded }
            snapshot.targetFolder?.let { load(it, local.value.file) }
        }
    }

    fun onIntent(intent: CodeIntent) {
        when (intent) {
            is CodeIntent.SelectVersion -> viewModelScope.launch { load(intent.folder, local.value.file) }
            is CodeIntent.SelectFile -> local.value.folder?.let { folder -> viewModelScope.launch { load(folder, intent.file) } }
            is CodeIntent.Focus -> local.value.folder?.let { focusStore.focus(CodeFocus(it, local.value.file, intent.line)) }
            is CodeIntent.Open -> focusStore.setOpen(intent.open)
        }
    }

    private suspend fun load(folder: String, file: String) {
        local.update { it.copy(folder = folder, file = file, loading = true, missing = false) }
        focusStore.focus(null)
        val text = folders.readFile(folder, file)
        val lines = if (text == null) emptyList() else withContext(Dispatchers.Default) { explainer.explain(text) }
        local.update { it.copy(lines = lines, loading = false, missing = text == null) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
