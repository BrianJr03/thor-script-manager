package jr.brian.thorsm.ui.code

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import jr.brian.thorsm.R
import jr.brian.thorsm.data.code.CodeFocus
import jr.brian.thorsm.data.code.CodeLine
import jr.brian.thorsm.data.code.ShellExplainer
import jr.brian.thorsm.ui.components.ChoiceChip
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.GamepadHints
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.sectionHints
import jr.brian.thorsm.ui.focus.focusControl
import jr.brian.thorsm.ui.focus.focusState
import jr.brian.thorsm.ui.focus.focusWhenShown
import jr.brian.thorsm.ui.focus.onTap
import jr.brian.thorsm.ui.focus.thorFocus
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import kotlinx.coroutines.launch

/**
 * Read any installed version's scripts a line at a time. The focused line's explanation is on the bottom screen, or
 * under the list on a single-screen device ([inlineExplanation]). L2/R2 jump 20 lines.
 */
@Composable
fun CodeScreen(
    state: CodeUiState,
    onIntent: (CodeIntent) -> Unit,
    inlineExplanation: Boolean,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = ThorSmTheme.spacing
    DisposableEffect(Unit) {
        onIntent(CodeIntent.Open(true))
        onDispose { onIntent(CodeIntent.Open(false)) }
    }
    Column(
        modifier
            .fillMaxSize()
            .padding(spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        SectionHeader(stringResource(R.string.code_title), subtitle = stringResource(R.string.code_subtitle))
        CodePickers(state, onIntent, onLeaveLeft)
        val local = state.local
        when {
            state.versions.isEmpty() -> CodeNote(stringResource(R.string.code_no_versions))
            local.loading -> CodeNote(stringResource(R.string.code_loading))
            local.missing -> CodeNote(stringResource(R.string.code_missing, local.file))
            else -> CodeLines(
                lines = local.lines,
                onFocus = { onIntent(CodeIntent.Focus(it)) },
                onLeaveLeft = onLeaveLeft,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
        if (inlineExplanation) {
            state.focused?.let { focus ->
                CodeExplanation(
                    focus,
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = spacing.explanationHeight)
                        .testTag(CodeTags.EXPLANATION)
                        // The card stops the D-pad (it can be taller than its space), so Left leaves from it like a line.
                        .leaveLeftOnDpad(onLeaveLeft),
                )
            }
        }
        GamepadHints(
            sectionHints(GamepadHint(stringResource(R.string.glyph_triggers), stringResource(R.string.hint_jump_lines))),
        )
    }
}

@Composable
private fun CodeNote(text: String) {
    Text(text, style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
}

@Composable
private fun CodePickers(state: CodeUiState, onIntent: (CodeIntent) -> Unit, onLeaveLeft: () -> Unit) {
    val spacing = ThorSmTheme.spacing
    // One row: the version, then the file. Keeps the header short so more of the file fits.
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        state.versions.forEachIndexed { i, folder ->
            ChoiceChip(
                label = folder,
                selected = folder == state.local.folder,
                onClick = { onIntent(CodeIntent.SelectVersion(folder)) },
                modifier = Modifier
                    .testTag(CodeTags.version(folder))
                    .then(if (i == 0) Modifier.leaveLeftOnDpad(onLeaveLeft) else Modifier),
            )
        }
        Spacer(Modifier.width(spacing.lg))
        state.files.forEach { file ->
            ChoiceChip(
                label = file,
                selected = file == state.local.file,
                onClick = { onIntent(CodeIntent.SelectFile(file)) },
                modifier = Modifier.testTag(CodeTags.file(file)),
            )
        }
    }
}

/** The file, one focusable row per line. Left goes back to the rail; L2/R2 move focus 20 lines. */
@Composable
private fun CodeLines(lines: List<CodeLine>, onFocus: (CodeLine) -> Unit, onLeaveLeft: () -> Unit, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val requesters = remember(lines) { List(lines.size) { FocusRequester() } }
    var current by remember(lines) { mutableIntStateOf(0) }
    fun jump(by: Int) {
        val target = (current + by).coerceIn(0, lines.lastIndex)
        scope.launch {
            listState.scrollToItem((target - JUMP_CONTEXT).coerceAtLeast(0))
            withFrameNanos { }
            requesters[target].focusWhenShown(TAG) { "code line $target" }
        }
    }
    DisableSelection {
        LazyColumn(
            state = listState,
            modifier = modifier
                .background(ThorSmTheme.colors.surface, ThorSmTheme.shapes.card)
                .border(ThorSmTheme.spacing.border, ThorSmTheme.colors.border, ThorSmTheme.shapes.card)
                .onPreviewKeyEvent { e ->
                    val by = when (e.key) {
                        Key.ButtonL2, Key.PageUp -> -JUMP_LINES
                        Key.ButtonR2, Key.PageDown -> JUMP_LINES
                        else -> return@onPreviewKeyEvent false
                    }
                    if (e.type == KeyEventType.KeyDown && lines.isNotEmpty()) jump(by)
                    true
                },
        ) {
            itemsIndexed(lines, key = { _, line -> line.number }) { index, line ->
                CodeLineRow(
                    line = line,
                    digits = lines.size.toString().length,
                    onFocused = {
                        current = index
                        onFocus(line)
                    },
                    onLeaveLeft = onLeaveLeft,
                    modifier = Modifier
                        .testTag(CodeTags.line(line.number))
                        .focusRequester(requesters[index]),
                )
            }
        }
    }
}

@Composable
fun CodeLineRow(
    line: CodeLine,
    digits: Int,
    onFocused: () -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    val focused = focusState()
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = spacing.codeRow)
            // Lines sit flush at rest so the code reads as one block.
            .thorFocus(focused.value, ThorSmTheme.shapes.control, restingBorder = Color.Transparent)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .leaveLeftOnDpad(onLeaveLeft)
            .focusControl(focused) {}
            .onTap(onTap = onFocused)
            .padding(horizontal = spacing.md, vertical = spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Text(
            line.number.toString().padStart(digits),
            style = ThorSmTheme.type.mono,
            color = if (focused.value) colors.ram else colors.textTertiary,
        )
        Text(
            line.code.ifEmpty { " " },
            style = ThorSmTheme.type.mono,
            color = if (line.code.trimStart().startsWith("#")) colors.textSecondary else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** D-pad Left goes to the rail via [onLeaveLeft] (the first chip, every line, and the explanation under the list). */
private fun Modifier.leaveLeftOnDpad(onLeaveLeft: () -> Unit): Modifier = onKeyEvent { e ->
    if (e.key == Key.DirectionLeft && e.type == KeyEventType.KeyDown) {
        onLeaveLeft()
        true
    } else {
        false
    }
}

/** The focused line and what it does: shown on the bottom screen, or under the list on one screen. */
@Composable
fun CodeExplanation(focus: CodeFocus, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    InfoCard(modifier) {
        Text(
            stringResource(R.string.code_line_heading, focus.line.number, focus.file),
            style = ThorSmTheme.type.label,
            color = colors.ram,
        )
        Text(
            // Long runs of spaces (comments lined up in a column) only make the line wrap oddly here.
            focus.line.code.trim().replace(SPACE_RUNS, "  ").ifEmpty { stringResource(R.string.code_empty_line) },
            style = ThorSmTheme.type.mono,
            color = colors.textPrimary,
        )
        focus.line.explanation.forEach { Text(it.resolve(), style = ThorSmTheme.type.body, color = colors.textPrimary) }
        focus.line.context?.let { Text(it.resolve(), style = ThorSmTheme.type.body, color = colors.textSecondary) }
    }
}

/** Bottom screen while the Code section is open, with a long run's slim progress card on top ([progress]). */
@Composable
fun CodePanel(focus: CodeFocus?, modifier: Modifier = Modifier, progress: @Composable (Modifier) -> Unit = {}) {
    val spacing = ThorSmTheme.spacing
    Column(modifier.fillMaxSize().padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        progress(Modifier.fillMaxWidth().widthIn(max = spacing.explanationWidth))
        Text(stringResource(R.string.code_panel_title), style = ThorSmTheme.type.subtitle, color = ThorSmTheme.colors.ram)
        if (focus == null) {
            Text(stringResource(R.string.code_panel_empty), style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
        } else {
            CodeExplanation(focus, Modifier.fillMaxWidth().widthIn(max = spacing.explanationWidth))
        }
    }
}

private const val TAG = "CodeScreen"
private val SPACE_RUNS = Regex(" {3,}")
private const val JUMP_LINES = 20
/** Lines kept above the target after a jump, so it doesn't land on the very top edge. */
private const val JUMP_CONTEXT = 3

@ThemePreviews
@Composable
private fun CodeExplanationPreview() {
    PreviewSurface {
        val line = ShellExplainer().explain("dropnow() { echo 1 > \"\$DROPF\"; }   # HOOK:drop\n").first()
        CodeExplanation(CodeFocus("8.4-16gb", "dropcache_body.sh", line))
    }
}

@ThemePreviews
@Composable
private fun CodeLineRowPreview() {
    PreviewSurface {
        val line = ShellExplainer().explain("VERSION=8.4\n").first()
        CodeLineRow(line, digits = 3, onFocused = {}, onLeaveLeft = {})
    }
}
