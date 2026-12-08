package jr.brian.thorsm.ui.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import jr.brian.thorsm.data.update.AppUpdateRepository
import jr.brian.thorsm.data.update.AppUpdateState
import jr.brian.thorsm.data.update.UpdateStatus
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface AppUpdateIntent {
    data object CheckNow : AppUpdateIntent
    data object Update : AppUpdateIntent
    data object Later : AppUpdateIntent
}

@HiltViewModel
class AppUpdateViewModel @Inject constructor(private val repository: AppUpdateRepository) : ViewModel() {
    val state: StateFlow<AppUpdateState> = repository.state
    val canInstall: Boolean = repository.canInstall

    init {
        viewModelScope.launch { repository.checkOnLaunch() }
    }

    fun onIntent(intent: AppUpdateIntent) {
        when (intent) {
            AppUpdateIntent.CheckNow -> viewModelScope.launch { repository.check() }
            AppUpdateIntent.Update -> (state.value.status as? UpdateStatus.Available)?.let { available ->
                viewModelScope.launch { repository.install(available.release) }
            }
            AppUpdateIntent.Later -> repository.dismiss()
        }
    }
}
