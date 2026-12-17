package jr.brian.thorsm.ui.tools.sync

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncNotificationsTest {
    @Test
    fun linkAndResumeAskWhileNotificationsAreOff() {
        assertTrue(shouldAskForNotifications(SyncIntent.Link, allowed = false, askedAlready = false))
        assertTrue(shouldAskForNotifications(SyncIntent.SetPaused("g1", paused = false), allowed = false, askedAlready = false))
    }

    @Test
    fun pauseAndOtherIntentsNeverAsk() {
        assertFalse(shouldAskForNotifications(SyncIntent.SetPaused("g1", paused = true), allowed = false, askedAlready = false))
        assertFalse(shouldAskForNotifications(SyncIntent.OpenEditor, allowed = false, askedAlready = false))
        assertFalse(shouldAskForNotifications(SyncIntent.AskUnlink("g1"), allowed = false, askedAlready = false))
        assertFalse(shouldAskForNotifications(SyncIntent.PickWinner("g1", "bananative"), allowed = false, askedAlready = false))
    }

    @Test
    fun noAskWhenAllowedOrAskedAlready() {
        assertFalse(shouldAskForNotifications(SyncIntent.Link, allowed = true, askedAlready = false))
        assertFalse(shouldAskForNotifications(SyncIntent.Link, allowed = false, askedAlready = true))
    }

    @Test
    fun noteShowsOnlyWithLinkedGamesWhileNotificationsAreOff() {
        assertTrue(showNotificationsOff(PreviewSync.state, allowed = false))
        assertFalse(showNotificationsOff(PreviewSync.state, allowed = true))
        assertFalse(showNotificationsOff(PreviewSync.empty, allowed = false))
        assertFalse(showNotificationsOff(PreviewSync.state.copy(supported = false), allowed = false))
    }
}
