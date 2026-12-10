package jr.brian.thorsm.ui.tools

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListEntryFocusTest {

    @Test
    fun entersTheListWhenRowsArriveWhileStillWaiting() {
        assertTrue(entersList(hasRows = true, onWaiting = true))
    }

    @Test
    fun keepsTheUsersPlaceWhenTheyMovedOff() {
        assertFalse(entersList(hasRows = true, onWaiting = false))
    }

    @Test
    fun staysOnTheWayOutWithoutRows() {
        assertFalse(entersList(hasRows = false, onWaiting = true))
        assertFalse(entersList(hasRows = false, onWaiting = false))
    }
}
