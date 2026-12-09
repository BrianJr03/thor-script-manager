package jr.brian.thorsm.ui.trust

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.data.integrity.TrustAnswer
import jr.brian.thorsm.data.integrity.TrustPrompts
import jr.brian.thorsm.data.integrity.TrustRequest
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** The trust question to show, if any: a version ThorSM didn't install, about to run. */
data class TrustPromptUiState(val request: TrustRequest? = null)

sealed interface TrustPromptIntent {
    data object Trust : TrustPromptIntent

    /** Don't run; the screen opens the script's page in Browse. */
    data object Reinstall : TrustPromptIntent
    data object Cancel : TrustPromptIntent
}

/** The trust question for whichever script asked ([TrustPrompts]), on the screen that hosts it. */
@HiltViewModel
class TrustPromptViewModel @Inject constructor(private val prompts: TrustPrompts) : ViewModel() {
    val state: StateFlow<TrustPromptUiState> = prompts.request
        .map(::TrustPromptUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), TrustPromptUiState())

    fun onIntent(intent: TrustPromptIntent) {
        val request = state.value.request ?: return
        val answer = when (intent) {
            TrustPromptIntent.Trust -> TrustAnswer.TRUST
            TrustPromptIntent.Reinstall -> TrustAnswer.REINSTALL
            TrustPromptIntent.Cancel -> TrustAnswer.CANCEL
        }
        prompts.answer(request, answer)
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
