package jr.brian.thorsm.ui.tools.sync

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.ui.focus.FocusOrderTestKit
import jr.brian.thorsm.ui.top.TOP_SCREEN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * D-pad focus in Link a game and on the Linked games card: Back while games load, then the first game (or Refresh or
 * Try again when there's none); the review starts on Link; the card puts focus on the row a pane closed over.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TOP_SCREEN)
class SyncFocusOrderTest {
    @get:Rule
    val rule = createComposeRule()

    private val kit = FocusOrderTestKit(rule)

    @Test
    fun gameStepStartsOnBackWhileLoadingThenMovesToTheFirstGame() {
        var editor by mutableStateOf(SyncEditor())
        kit.setContent { SyncGroupEditorPane(editor, PreviewSync.apps, onIntent = {}, onLeaveLeft = {}) }
        assertEquals(SyncTags.EDITOR_BACK, kit.focused())

        editor = PreviewSync.editorGames
        rule.waitForIdle()

        assertEquals(SyncTags.game(PreviewSync.editorGames.candidates.first().key), kit.focused())
    }

    @Test
    fun emptyGameStepStartsOnRefresh() {
        kit.setContent { SyncGroupEditorPane(PreviewSync.editorEmpty, PreviewSync.apps, onIntent = {}, onLeaveLeft = {}) }
        assertEquals(SyncTags.EDITOR_REFRESH, kit.focused())
    }

    @Test
    fun failedGameStepStartsOnTryAgain() {
        val failed = PreviewSync.editorEmpty.copy(error = UiText.Res(R.string.sync_needs_root))
        kit.setContent { SyncGroupEditorPane(failed, PreviewSync.apps, onIntent = {}, onLeaveLeft = {}) }
        assertEquals(SyncTags.EDITOR_TRY_AGAIN, kit.focused())
    }

    @Test
    fun reviewStartsOnLink() {
        kit.setContent { SyncGroupEditorPane(PreviewSync.editorReviewOneSide, PreviewSync.apps, onIntent = {}, onLeaveLeft = {}) }
        assertEquals(SyncTags.EDITOR_LINK, kit.focused())
    }

    @Test
    fun reviewWithTwoSavesStartsOnTheFirstSaveThenMovesOnAfterAPick() {
        var editor by mutableStateOf(PreviewSync.editorReviewBoth)
        kit.setContent { SyncGroupEditorPane(editor, PreviewSync.apps, onIntent = {}, onLeaveLeft = {}) }
        assertEquals(SyncTags.useSave(PreviewSync.banana.id), kit.focused())

        // A smaller-looking pick goes to Copy it anyway, the confirm to Link.
        editor = PreviewSync.editorReviewShrink
        rule.waitForIdle()
        assertEquals(SyncTags.SHRINK_CONFIRM, kit.focused())
        editor = PreviewSync.editorReviewShrinkConfirmed
        rule.waitForIdle()
        assertEquals(SyncTags.EDITOR_LINK, kit.focused())
    }

    @Test
    fun shrinkRowNamesTheSmallerSave() {
        kit.setContent { SyncGroupRow(PreviewSync.shrinkRow, enabled = true, onIntent = {}) }
        rule.onNodeWithText("Asterwake's save looks smaller than the other app's, so nothing was copied. Choose which save to keep.").assertExists()
        rule.onNodeWithTag(SyncTags.choose(PreviewSync.shrinkRow.id)).assertExists()
    }

    @Test
    fun cardFocusesTheRowsFirstButtonThenReportsDone() {
        val intents = mutableListOf<SyncIntent>()
        val state = PreviewSync.state.copy(focus = SyncFocus.Row("g2"))
        kit.setContent { SyncGroupsCard(state, PreviewSync.SCRIPT, PreviewSync.CONF, enabled = true, onIntent = { intents += it }) }
        rule.waitForIdle()
        assertEquals(SyncTags.choose("g2"), kit.focused())
        assertTrue(SyncIntent.FocusDone in intents)
    }

    @Test
    fun undoneRowAsksForAChoice() {
        val row = PreviewSync.rows[1].copy(knownReason = SyncReason.UNDONE)
        kit.setContent { SyncGroupRow(row, enabled = true, onIntent = {}) }
        rule.onNodeWithText("You undid the last sync. Choose which save to keep.").assertExists()
        rule.onNodeWithTag(SyncTags.choose(row.id)).assertExists()
    }

    @Test
    fun excludedFilesRowExplainsWhy() {
        val row = PreviewSync.failedRow.copy(reason = null, knownReason = SyncReason.EXCLUDED_FILES)
        kit.setContent { SyncGroupRow(row, enabled = true, onIntent = {}) }
        rule.onNodeWithText("Some of this game's files are excluded from backups, so it can't sync.").assertExists()
        rule.onNodeWithTag(SyncTags.syncNow(row.id)).assertExists()
    }

    @Test
    fun cardFallsBackToLinkAGameForARowThatIsGone() {
        val state = PreviewSync.state.copy(focus = SyncFocus.Row("gone"))
        kit.setContent { SyncGroupsCard(state, PreviewSync.SCRIPT, PreviewSync.CONF, enabled = true, onIntent = {}) }
        rule.waitForIdle()
        assertEquals(SyncTags.LINK_GAME, kit.focused())
    }

    @Test
    fun notificationsOffNoteOpensSettingsAndTheDpadReachesIt() {
        var opened = false
        kit.setContent {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SyncGroupsCard(
                    PreviewSync.state, PreviewSync.SCRIPT, PreviewSync.CONF, enabled = true, onIntent = {},
                    notificationsOff = true, onOpenNotificationSettings = { opened = true },
                )
            }
        }
        rule.onNodeWithText(
            "Notifications are off for ThorSM, so ${PreviewSync.SCRIPT}'s sync messages won't pop up. " +
                "Turn them on to see when a game syncs or needs a look.",
        ).assertExists()
        kit.focusTag(SyncTags.LINK_GAME)
        kit.walk(Key.DirectionUp).let { assertTrue(it.toString(), SyncTags.OPEN_NOTIFICATION_SETTINGS in it) }
        rule.onNodeWithTag(SyncTags.OPEN_NOTIFICATION_SETTINGS).performClick()
        assertTrue(opened)
    }

    @Test
    fun cardWithLinkOffFallsBackToAFirstRowButton() {
        val state = PreviewSync.state.copy(apps = listOf(PreviewSync.banana, PreviewSync.asterwake.copy(label = null)), focus = SyncFocus.Link)
        kit.setContent { SyncGroupsCard(state, PreviewSync.SCRIPT, PreviewSync.CONF, enabled = true, onIntent = {}) }
        rule.waitForIdle()
        assertEquals(SyncTags.undo("g1"), kit.focused())
    }
}
