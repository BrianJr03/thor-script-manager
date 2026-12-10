package jr.brian.thorsm.ui.browse

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import jr.brian.thorsm.R
import jr.brian.thorsm.data.github.Release
import jr.brian.thorsm.data.profile.AynRamScriptCommands
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.domain.NotRunningYet
import jr.brian.thorsm.ui.ControlIntent
import jr.brian.thorsm.ui.ControlViewModel
import jr.brian.thorsm.ui.components.ButtonKind
import jr.brian.thorsm.ui.components.FocusCard
import jr.brian.thorsm.ui.components.GamepadHint
import jr.brian.thorsm.ui.components.InfoRow
import jr.brian.thorsm.ui.components.NotRunningYetCard
import jr.brian.thorsm.ui.components.SectionHeader
import jr.brian.thorsm.ui.components.StatusDot
import jr.brian.thorsm.ui.components.StatusPill
import jr.brian.thorsm.ui.components.StoppedUnexpectedlyCard
import jr.brian.thorsm.ui.components.ThorButton
import jr.brian.thorsm.ui.components.runningLabel
import jr.brian.thorsm.ui.components.sectionHints
import jr.brian.thorsm.ui.focus.LocalFocusedBounds
import jr.brian.thorsm.ui.focus.focusWhenShown
import jr.brian.thorsm.ui.focus.gamepadActions
import jr.brian.thorsm.ui.focus.requestFocusOrLog
import jr.brian.thorsm.ui.formatDate
import jr.brian.thorsm.ui.profileViewModel
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.top.SectionPane
import jr.brian.thorsm.ui.versions.VersionsScreen
import jr.brian.thorsm.ui.versions.VersionsViewModel
import java.time.Instant

/** Browse with its view models: the list's, and the opened script's own versions and controls (keyed by its id). */
@Composable
fun BrowseRoute(onLeaveLeft: () -> Unit, modifier: Modifier = Modifier) {
    val vm: BrowseViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    BrowseScreen(state, vm::onIntent, onLeaveLeft, modifier) { profileId, actions ->
        val versions = profileViewModel<VersionsViewModel, VersionsViewModel.Factory>(profileId) { factory, id -> factory.create(id) }
        val control = profileViewModel<ControlViewModel, ControlViewModel.Factory>(profileId) { factory, id -> factory.create(id) }
        val versionsState by versions.state.collectAsStateWithLifecycle()
        val controlState by control.state.collectAsStateWithLifecycle()
        VersionsScreen(versionsState, controlState, versions::onIntent, control::onIntent, onLeaveLeft, pageActions = actions)
        // Start on the list's notice opened this page: run it here, so its Replace warning, window and result show.
        val start = state.nav.start
        LaunchedEffect(start) {
            if (start != null) {
                control.onIntent(ControlIntent.Run(start.folder, start.start))
                vm.onIntent(BrowseIntent.StartHandled)
            }
        }
    }
}

/**
 * Every script ThorSM supports, one card each, and the page of the one opened with A ([page]: its versions and
 * releases, under [PageActions]). Separate from the active script: opening a page never switches, Make active does.
 * The page replaces the list; B closes it and focus goes back to its card.
 */
@Composable
fun BrowseScreen(
    state: BrowseUiState,
    onIntent: (BrowseIntent) -> Unit,
    onLeaveLeft: () -> Unit,
    modifier: Modifier = Modifier,
    page: @Composable (profileId: String, actions: @Composable ColumnScope.() -> Unit) -> Unit,
) {
    var paneHasFocus by remember { mutableStateOf(false) }
    val nav = state.nav
    val browsed = nav.browsedId?.let { id -> state.cards.firstOrNull { it.profileId == id } }
    Box(
        modifier
            .onFocusChanged { paneHasFocus = it.hasFocus }
            .focusGroup(),
    ) {
        if (browsed == null) {
            BrowseList(state.cards, nav, onIntent, onLeaveLeft)
        } else {
            key(browsed.profileId) {
                ScriptPage(browsed, nav, paneHasFocus = { paneHasFocus }, onIntent, page)
            }
        }
    }
}

@Composable
private fun BrowseList(
    cards: List<BrowseCard>,
    nav: BrowseNav,
    onIntent: (BrowseIntent) -> Unit,
    onLeaveLeft: () -> Unit,
) {
    val tracker = LocalFocusedBounds.current
    val ids = cards.map { it.profileId }
    val cardFocus = remember(ids) { ids.associateWith { FocusRequester() } }
    // Each time the list shows: read every script once (no watching), and fetch releases not fetched yet.
    LaunchedEffect(Unit) { onIntent(BrowseIntent.Load) }
    LaunchedEffect(nav.returnTo) {
        val closed = nav.returnTo?.let(cardFocus::get)
        when {
            closed != null && nav.focusCard -> closed.focusWhenShown(TAG) { "the card of the closed page" }
            // B on the rail closed the page: Right goes back to its card.
            closed != null -> tracker?.lastInPane = closed
            // Right from the rail starts on the active script's card.
            tracker?.lastInPane == null -> tracker?.lastInPane = cards.firstOrNull { it.active }?.let { cardFocus[it.profileId] }
        }
        if (nav.returnTo != null) onIntent(BrowseIntent.FocusHandled)
    }
    val hints = sectionHints(GamepadHint(stringResource(R.string.glyph_x), stringResource(R.string.action_refresh)))
    SectionPane(onLeaveLeft, hints) {
        BrowseHeader(onRefresh = { onIntent(BrowseIntent.Refresh()) })
        cards.forEach { card ->
            key(card.profileId) {
                ScriptCard(
                    card = card,
                    onOpen = { onIntent(BrowseIntent.Open(card.profileId)) },
                    modifier = Modifier
                        .testTag(BrowseTags.script(card.profileId))
                        .focusRequester(cardFocus.getValue(card.profileId))
                        .gamepadActions(onX = { onIntent(BrowseIntent.Refresh(card.profileId)) }),
                )
                if (card.stoppedUnexpectedly) {
                    StoppedUnexpectedlyCard(
                        onStartAgain = { onIntent(BrowseIntent.StartAgain(card.profileId)) },
                        modifier = Modifier.fillMaxWidth(),
                        scriptName = card.name,
                    )
                }
                card.notRunningYet?.let { notice ->
                    NotRunningYetCard(
                        notice = notice,
                        onStart = { onIntent(BrowseIntent.StartNotRunningYet(card.profileId, notice)) },
                        onHide = { onIntent(BrowseIntent.HideNotRunningYet(card.profileId, notice.tag)) },
                        modifier = Modifier.fillMaxWidth(),
                        scriptName = card.name,
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowseHeader(onRefresh: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md),
    ) {
        SectionHeader(stringResource(R.string.browse_title), Modifier.weight(1f), subtitle = stringResource(R.string.browse_subtitle))
        ThorButton(stringResource(R.string.action_refresh), onRefresh, Modifier.testTag(BrowseTags.REFRESH), icon = Icons.Filled.Refresh)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScriptCard(card: BrowseCard, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    FocusCard(onOpen, modifier.fillMaxWidth(), highlighted = card.active) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(card.name, style = ThorSmTheme.type.title, color = colors.textPrimary)
            CardPills(card)
        }
        Text(stringResource(scriptDescription(card.profileId)), style = ThorSmTheme.type.body, color = colors.textSecondary)
        InfoRow(stringResource(R.string.browse_label_repo), card.repo, valueStyle = ThorSmTheme.type.mono)
        LatestRow(card.latest)
        InfoRow(
            label = stringResource(R.string.browse_label_status),
            value = if (card.loaded) runningLabel(card.running, card.stoppedUnexpectedly) else stringResource(R.string.browse_checking),
            valueColor = if (card.stoppedUnexpectedly) colors.warning else colors.textPrimary,
            valueLeading = { StatusDot(card.running, stoppedUnexpectedly = card.stoppedUnexpectedly) },
        )
    }
}

@Composable
private fun CardPills(card: BrowseCard) {
    val colors = ThorSmTheme.colors
    if (card.active) StatusPill(stringResource(R.string.pill_active), colors.accent)
    if (card.updateAvailable) StatusPill(stringResource(R.string.browse_pill_update), colors.warning)
    val installed = card.installedTag
    when {
        !card.loaded -> Unit
        installed == null -> StatusPill(stringResource(R.string.browse_pill_not_installed), colors.textTertiary)
        else -> StatusPill(stringResource(R.string.browse_pill_installed, installed), colors.success)
    }
}

@Composable
private fun LatestRow(latest: LatestRelease) {
    val colors = ThorSmTheme.colors
    val label = stringResource(R.string.browse_label_latest)
    when (latest) {
        LatestRelease.Checking -> InfoRow(label, stringResource(R.string.browse_checking), valueColor = colors.textSecondary)
        LatestRelease.Unreachable -> InfoRow(label, stringResource(R.string.browse_latest_error), valueColor = colors.danger)
        LatestRelease.None -> InfoRow(label, stringResource(R.string.browse_latest_none), valueColor = colors.textSecondary)
        is LatestRelease.Found -> InfoRow(label, releaseLine(latest.release))
    }
}

/** `8.6 · Dec 1, 2026`, with pre-releases marked. */
@Composable
private fun releaseLine(release: Release): String {
    val tag = if (release.prerelease) stringResource(R.string.browse_latest_prerelease, release.tag) else release.tag
    return release.publishedAt?.let { stringResource(R.string.browse_latest_value, tag, formatDate(it)) } ?: tag
}

@Composable
private fun ScriptPage(
    card: BrowseCard,
    nav: BrowseNav,
    paneHasFocus: () -> Boolean,
    onIntent: (BrowseIntent) -> Unit,
    page: @Composable (profileId: String, actions: @Composable ColumnScope.() -> Unit) -> Unit,
) {
    val back = remember { FocusRequester() }
    // Registered after the top screen's handlers, so B closes the page first, from the rail too.
    BackHandler { onIntent(BrowseIntent.Close(focusCard = paneHasFocus())) }
    page(card.profileId) {
        PageActions(
            card = card,
            madeActive = nav.madeActive == card.profileId,
            backFocus = back,
            onBack = { onIntent(BrowseIntent.Close(focusCard = true)) },
            onMakeActive = {
                // Make active goes away once it's done: hand focus to the way back first.
                back.requestFocusOrLog(TAG) { "the page's Back button" }
                onIntent(BrowseIntent.MakeActive(card.profileId))
            },
        )
    }
    LaunchedEffect(nav.focusPage) {
        if (nav.focusPage) {
            back.focusWhenShown(TAG) { "the page's Back button" }
            onIntent(BrowseIntent.FocusHandled)
        }
    }
}

/** The way back to the list, and Make active (an Active pill once it is), with a line once it's made active. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PageActions(
    card: BrowseCard,
    madeActive: Boolean,
    backFocus: FocusRequester,
    onBack: () -> Unit,
    onMakeActive: () -> Unit,
) {
    val colors = ThorSmTheme.colors
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.sm),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        ThorButton(
            stringResource(R.string.browse_all_scripts),
            onBack,
            Modifier.testTag(BrowseTags.ALL_SCRIPTS),
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            focusRequester = backFocus,
        )
        if (card.active) {
            StatusPill(stringResource(R.string.pill_active), colors.accent)
        } else {
            ThorButton(stringResource(R.string.browse_make_active), onMakeActive, Modifier.testTag(BrowseTags.MAKE_ACTIVE), kind = ButtonKind.Primary)
        }
    }
    if (madeActive) {
        Text(stringResource(R.string.browse_made_active, card.name), style = ThorSmTheme.type.body, color = colors.success)
    }
}

private const val TAG = "BrowseScreen"

private val PREVIEW_RELEASE = Release("8.6", "8.6", Instant.parse("2026-12-01T10:00:00Z"), "", prerelease = false, assets = emptyMap())
private val PREVIEW_SAVE_RELEASE = Release("v0.1.0", "v0.1.0", Instant.parse("2026-12-08T10:00:00Z"), "", prerelease = false, assets = emptyMap())

private val PREVIEW_CARDS = listOf(
    BrowseCard(
        AynRamScriptProfile.id, AynRamScriptProfile.name, AynRamScriptProfile.repo, active = true, loaded = true,
        installedTag = "8.5", latest = LatestRelease.Found(PREVIEW_RELEASE), updateAvailable = true, running = true,
    ),
    BrowseCard(
        SaveScriptProfile.id, SaveScriptProfile.name, SaveScriptProfile.repo, active = false, loaded = true,
        installedTag = null, latest = LatestRelease.Found(PREVIEW_SAVE_RELEASE), updateAvailable = false, running = false,
    ),
)

@ThemePreviews
@Composable
private fun BrowseListPreview() {
    PreviewSurface {
        BrowseScreen(BrowseUiState(PREVIEW_CARDS), onIntent = {}, onLeaveLeft = {}) { _, _ -> }
    }
}

@ThemePreviews
@Composable
private fun BrowseStoppedUnexpectedlyPreview() {
    PreviewSurface {
        val cards = listOf(PREVIEW_CARDS[0], PREVIEW_CARDS[1].copy(installedTag = "v0.1.1", stoppedUnexpectedly = true))
        BrowseScreen(BrowseUiState(cards), onIntent = {}, onLeaveLeft = {}) { _, _ -> }
    }
}

@ThemePreviews
@Composable
private fun BrowseNotRunningYetPreview() {
    PreviewSurface {
        val notice = NotRunningYet("8.6-16gb", "8.6", "8.5-16gb", activeRuns = true, AynRamScriptCommands.START_PLUS)
        val cards = listOf(PREVIEW_CARDS[0].copy(installedTag = "8.6", updateAvailable = false, notRunningYet = notice), PREVIEW_CARDS[1])
        BrowseScreen(BrowseUiState(cards), onIntent = {}, onLeaveLeft = {}) { _, _ -> }
    }
}

@ThemePreviews
@Composable
private fun BrowseLoadingPreview() {
    PreviewSurface {
        BrowseScreen(
            BrowseUiState(
                listOf(
                    PREVIEW_CARDS[0].copy(loaded = false, installedTag = null, latest = LatestRelease.Checking, updateAvailable = false, running = null),
                    PREVIEW_CARDS[1].copy(latest = LatestRelease.Unreachable),
                ),
            ),
            onIntent = {},
            onLeaveLeft = {},
        ) { _, _ -> }
    }
}

@ThemePreviews
@Composable
private fun PageActionsPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            PageActions(PREVIEW_CARDS[1], madeActive = false, backFocus = remember { FocusRequester() }, onBack = {}, onMakeActive = {})
            PageActions(PREVIEW_CARDS[1].copy(active = true), madeActive = true, backFocus = remember { FocusRequester() }, onBack = {}, onMakeActive = {})
        }
    }
}
