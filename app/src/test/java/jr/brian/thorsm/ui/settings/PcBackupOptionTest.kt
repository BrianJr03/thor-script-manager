package jr.brian.thorsm.ui.settings

import jr.brian.thorsm.data.conf.PcBackupValues
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Choosing what is already set on the PC save backups card writes nothing. */
class PcBackupOptionTest {
    private val choices = listOf(10, 20, 50, 100, 200)

    @Test
    fun `the selected size writes nothing, another one does`() {
        val option = PcBackupOption("1.4.0", choices, sizeMb = 50, steamCloud = true)
        assertFalse(option.changesSize(50))
        assertTrue(option.changesSize(100))
    }

    @Test
    fun `a hand-set no limit stays when its chip is chosen again`() {
        val option = PcBackupOption("1.4.0", listOf(PcBackupValues.NO_LIMIT) + choices, PcBackupValues.NO_LIMIT, steamCloud = true)
        assertFalse(option.changesSize(PcBackupValues.NO_LIMIT))
        assertTrue(option.changesSize(50))
    }

    @Test
    fun `the selected Steam Cloud choice writes nothing, the other one does`() {
        val option = PcBackupOption("1.4.0", choices, sizeMb = 50, steamCloud = false)
        assertFalse(option.changesSteamCloud(false))
        assertTrue(option.changesSteamCloud(true))
    }
}
