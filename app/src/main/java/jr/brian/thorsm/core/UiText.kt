package jr.brian.thorsm.core

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

/** User-facing text held in state: a string resource, or raw text that came from outside (a status line, an error). */
sealed interface UiText {
    data class Res(@param:StringRes val id: Int, val args: List<Any> = emptyList()) : UiText
    data class Raw(val text: String) : UiText

    /** A plurals resource picked by [count], formatted with [args]. */
    data class Plural(@param:PluralsRes val id: Int, val count: Int, val args: List<Any> = emptyList()) : UiText

    @Composable
    fun resolve(): String = when (this) {
        is Res -> stringResource(id, *args.map { if (it is UiText) it.resolve() else it }.toTypedArray())
        is Raw -> text
        is Plural -> pluralStringResource(id, count, *args.map { if (it is UiText) it.resolve() else it }.toTypedArray())
    }
}
