package jr.brian.thorsm.data.code

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** The line focused in the Code section, with the file it's from. */
data class CodeFocus(val folder: String, val file: String, val line: CodeLine)

/**
 * Shares the Code section's focused line with the bottom screen, which shows its explanation. [open] is true while
 * the Code section is on the top screen.
 */
@Singleton
class CodeFocusStore @Inject constructor() {
    private val _open = MutableStateFlow(false)
    val open: StateFlow<Boolean> = _open.asStateFlow()

    private val _focused = MutableStateFlow<CodeFocus?>(null)
    val focused: StateFlow<CodeFocus?> = _focused.asStateFlow()

    fun setOpen(open: Boolean) {
        _open.value = open
        if (!open) _focused.value = null
    }

    fun focus(focus: CodeFocus?) {
        _focused.value = focus
    }
}
