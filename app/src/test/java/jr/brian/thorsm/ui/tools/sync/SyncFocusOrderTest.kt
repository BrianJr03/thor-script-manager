package jr.brian.thorsm.ui.tools.sync

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import jr.brian.thorsm.ui.focus.FocusOrderTestKit
import jr.brian.thorsm.ui.top.TOP_SCREEN
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** D-pad focus in Link a game: Back while games load, then the first game; the review starts on Link. */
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
    fun emptyGameStepStaysOnBack() {
        kit.setContent { SyncGroupEditorPane(PreviewSync.editorEmpty, PreviewSync.apps, onIntent = {}, onLeaveLeft = {}) }
        assertEquals(SyncTags.EDITOR_BACK, kit.focused())
    }

    @Test
    fun reviewStartsOnLink() {
        kit.setContent { SyncGroupEditorPane(PreviewSync.editorReviewOneSide, PreviewSync.apps, onIntent = {}, onLeaveLeft = {}) }
        assertEquals(SyncTags.EDITOR_LINK, kit.focused())
    }
}
