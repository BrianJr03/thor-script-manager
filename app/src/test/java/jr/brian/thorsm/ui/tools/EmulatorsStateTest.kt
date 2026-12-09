package jr.brian.thorsm.ui.tools

import jr.brian.thorsm.data.conf.WatchItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmulatorsStateTest {
    private val items = listOf(
        WatchItem("retroarch", "com.retroarch"),
        WatchItem("duckstation", "com.github.stenzek.duckstation"),
        WatchItem("ppsspp", "org.ppsspp.ppssppgold"),
        WatchItem("aethersx2", "xyz.aethersx2.android"),
    )
    private val labels = mapOf("com.retroarch" to "RetroArch", "org.ppsspp.ppssppgold" to "PPSSPP Gold", "xyz.aethersx2.android" to "NetherSX2")

    @Test
    fun `installed emulators come first, each group by name`() {
        val named = items.named(labels)
        assertEquals(listOf("aethersx2", "ppsspp", "retroarch", "duckstation"), named.map { it.id })
        assertEquals(listOf("NetherSX2", "PPSSPP Gold", "RetroArch", "duckstation"), named.map { it.name })
        assertFalse(named.last().installed)
    }

    @Test
    fun `Save writes the chosen ids in the file's order, then the unknown ones`() {
        val picker = picker(selected = setOf("ppsspp", "retroarch"), unknown = listOf("citron"))
        assertEquals(listOf("retroarch", "ppsspp", "citron"), picker.toWrite)
    }

    @Test
    fun `with every emulator chosen Save writes every id by name`() {
        assertEquals(items.map { it.id }, picker(selected = items.map { it.id }.toSet()).toWrite)
    }

    @Test
    fun `Save needs at least one emulator, a loaded list and no save in progress`() {
        assertTrue(picker(selected = setOf("ppsspp")).canSave)
        assertFalse(picker(selected = emptySet()).canSave)
        assertFalse(picker(selected = setOf("ppsspp")).copy(loading = true).canSave)
        assertFalse(picker(selected = setOf("ppsspp")).copy(saving = true).canSave)
    }

    private fun picker(selected: Set<String>, unknown: List<String> = emptyList()) = EmulatorsPicker(
        folder = "v0.1.2",
        file = "savescript.conf",
        key = "ENABLED",
        loading = false,
        emulators = items.named(labels),
        selected = selected,
        order = items.map { it.id },
        unknown = unknown,
    )
}
