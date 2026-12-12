package jr.brian.thorsm.ui.tools

import jr.brian.thorsm.data.games.EmulatorScan
import jr.brian.thorsm.data.games.GameKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GamesPickerTest {
    private val ppsspp = WatchedEmulator("ppsspp", "org.ppsspp.ppssppgold", "PPSSPP Gold")
    private val rows = listOf(
        row("ULUS10041DATA00", "Daxter", new = true, ticked = false, bytes = 100),
        row("NPUH10091", "Patapon 3", new = false, ticked = true, bytes = 20),
        row("UCUS98632", null, new = false, ticked = false, bytes = 3),
        row("_shared", null, new = false, ticked = true, bytes = 4, kind = GameKind.SHARED),
    )
    private val chosen = GamesState("ppsspp", rows, noChoiceYet = false, listed = true)

    @Test
    fun `the picker starts from the saved choice, or the shared data before a first save`() {
        assertEquals(setOf("NPUH10091", "_shared"), GamesPickerView(GamesPicker(ppsspp), chosen).selection)
        val first = chosen.copy(noChoiceYet = true, rows = rows.map { it.copy(ticked = false) })
        val view = GamesPickerView(GamesPicker(ppsspp), first)
        assertEquals(setOf("_shared"), view.selection)
        assertFalse(view.changed)
        // A draft picks up where B left it.
        assertEquals(setOf("UCUS98632"), GamesPickerView(GamesPicker(ppsspp, selected = setOf("UCUS98632")), chosen).selection)
    }

    @Test
    fun `ticking changes the selection and tells it apart from what is saved`() {
        val picker = GamesPicker(ppsspp).toggled("ULUS10041DATA00", chosen)
        val view = GamesPickerView(picker, chosen)
        assertEquals(setOf("NPUH10091", "_shared", "ULUS10041DATA00"), view.selection)
        assertTrue(view.changed)
        assertEquals(3, view.selectedCount)
        assertEquals(124L, view.selectedBytes)
        val back = picker.toggled("ULUS10041DATA00", chosen)
        assertFalse(GamesPickerView(back, chosen).changed)
    }

    @Test
    fun `filters list ticked, unticked and new games, and a row changed under one stays until the filter changes`() {
        val ticked = GamesPicker(ppsspp).filtered(GamesFilter.TICKED)
        assertEquals(listOf("NPUH10091", "_shared"), GamesPickerView(ticked, chosen).rows.map { it.key })
        val unticked = GamesPicker(ppsspp).filtered(GamesFilter.UNTICKED)
        assertEquals(listOf("ULUS10041DATA00", "UCUS98632"), GamesPickerView(unticked, chosen).rows.map { it.key })
        assertEquals(listOf("ULUS10041DATA00"), GamesPickerView(GamesPicker(ppsspp).filtered(GamesFilter.NEW), chosen).rows.map { it.key })
        // Unticked under Ticked: still listed, so focus doesn't jump.
        val changed = ticked.toggled("NPUH10091", chosen)
        assertEquals(listOf("NPUH10091", "_shared"), GamesPickerView(changed, chosen).rows.map { it.key })
        assertEquals(listOf("_shared"), GamesPickerView(changed.filtered(GamesFilter.TICKED), chosen).rows.map { it.key })
    }

    @Test
    fun `counts per filter ignore the search`() {
        val view = GamesPickerView(GamesPicker(ppsspp, query = "dax"), chosen)
        assertEquals(listOf(4, 2, 2, 1), GamesFilter.entries.map { view.count(it) })
        assertEquals(listOf("ULUS10041DATA00"), view.rows.map { it.key })
    }

    @Test
    fun `search matches the name or the key, ignoring case`() {
        assertEquals(listOf("NPUH10091"), GamesPickerView(GamesPicker(ppsspp, query = "  PATAPON "), chosen).rows.map { it.key })
        assertEquals(listOf("UCUS98632"), GamesPickerView(GamesPicker(ppsspp, query = "ucus"), chosen).rows.map { it.key })
        assertEquals(4, GamesPickerView(GamesPicker(ppsspp, query = " "), chosen).rows.size)
        val none = GamesPickerView(GamesPicker(ppsspp, query = "zelda"), chosen)
        assertEquals(GamesEmpty.NO_MATCH, none.empty)
        // A new search starts clean.
        assertEquals(emptySet<String>(), GamesPicker(ppsspp, pinned = setOf("a")).searched("x").pinned)
    }

    @Test
    fun `tick and untick shown change only the rows the filter and search show`() {
        val picker = GamesPicker(ppsspp, query = "u")
        val shown = GamesPickerView(picker, chosen).rows
        assertEquals(listOf("ULUS10041DATA00", "NPUH10091", "UCUS98632"), shown.map { it.key })
        val ticked = picker.withAll(shown, tick = true, games = chosen)
        assertEquals(setOf("ULUS10041DATA00", "NPUH10091", "UCUS98632", "_shared"), GamesPickerView(ticked, chosen).selection)
        val unticked = picker.withAll(shown, tick = false, games = chosen)
        assertEquals(setOf("_shared"), GamesPickerView(unticked, chosen).selection)
    }

    @Test
    fun `sizes under a megabyte round up to whole KB, and nothing is 0 KB`() {
        assertEquals(listOf(0, 1, 1, 2, 43), listOf(0L, 1L, 1_024L, 1_025L, 44_032L).map(::kilobytes))
    }

    @Test
    fun `the one tick button unticks once every shown game is ticked`() {
        assertFalse(GamesPickerView(GamesPicker(ppsspp), chosen).allShownTicked)
        assertTrue(GamesPickerView(GamesPicker(ppsspp, filter = GamesFilter.TICKED), chosen).allShownTicked)
        assertTrue(GamesPickerView(GamesPicker(ppsspp, query = "patapon"), chosen).allShownTicked)
        // Nothing shown: nothing to untick.
        assertFalse(GamesPickerView(GamesPicker(ppsspp, query = "zelda"), chosen).allShownTicked)
    }

    @Test
    fun `the notes get a place in the list only when they have something to say`() {
        assertFalse(hasNotes(GamesPickerView(GamesPicker(ppsspp), chosen), showUnchosen = true))
        val first = chosen.copy(noChoiceYet = true, rows = rows.map { it.copy(ticked = false) })
        // The gold note: here on one screen, on the bottom screen when there is one.
        assertTrue(hasNotes(GamesPickerView(GamesPicker(ppsspp), first), showUnchosen = true))
        assertFalse(hasNotes(GamesPickerView(GamesPicker(ppsspp), first), showUnchosen = false))
        assertTrue(hasNotes(GamesPickerView(GamesPicker(ppsspp, selected = emptySet()), chosen), showUnchosen = false))
        assertTrue(hasNotes(GamesPickerView(GamesPicker(ppsspp), GamesState("ppsspp", listed = true)), showUnchosen = false))
    }

    @Test
    fun `before a first choice there are no New pills or New filter`() {
        val first = chosen.copy(noChoiceYet = true)
        val view = GamesPickerView(GamesPicker(ppsspp, filter = GamesFilter.NEW), first)
        assertFalse(view.showNew)
        assertEquals(GamesFilter.ALL, view.filter)
        assertEquals(4, view.rows.size)
        assertFalse(GamesFilter.NEW in view.filters)
        assertTrue(GamesFilter.NEW in GamesPickerView(GamesPicker(ppsspp), chosen).filters)
    }

    @Test
    fun `save needs a tick and waits for a save in progress`() {
        assertTrue(GamesPickerView(GamesPicker(ppsspp), chosen).canSave)
        assertFalse(GamesPickerView(GamesPicker(ppsspp, selected = emptySet()), chosen).canSave)
        // Keys the list doesn't have don't count.
        assertFalse(GamesPickerView(GamesPicker(ppsspp, selected = setOf("gone")), chosen).canSave)
        assertFalse(GamesPickerView(GamesPicker(ppsspp), chosen.copy(saving = true)).canSave)
    }

    @Test
    fun `an empty list says why`() {
        fun empty(state: GamesState) = GamesPickerView(GamesPicker(ppsspp), state).empty
        assertEquals(GamesEmpty.NO_LIST, empty(GamesState("ppsspp")))
        assertEquals(GamesEmpty.NOT_INSTALLED, empty(GamesState("ppsspp", listed = true, scan = EmulatorScan.NOT_INSTALLED)))
        assertEquals(GamesEmpty.NO_FOLDER, empty(GamesState("ppsspp", listed = true, scan = EmulatorScan.NO_FOLDER)))
        assertEquals(GamesEmpty.DISABLED, empty(GamesState("ppsspp", listed = true, scan = EmulatorScan.DISABLED)))
        assertEquals(GamesEmpty.NO_SAVES, empty(GamesState("ppsspp", listed = true, scan = EmulatorScan.SCANNED)))
        assertEquals(GamesEmpty.NO_SAVES, empty(GamesState("ppsspp", listed = true)))
        assertNull(empty(chosen))
    }

    @Test
    fun `the search shows from 10 games`() {
        val nine = chosen.copy(rows = List(9) { row("k$it", null, new = false, ticked = false, bytes = 1) })
        assertFalse(GamesPickerView(GamesPicker(ppsspp), nine).showSearch)
        val ten = nine.copy(rows = nine.rows + row("k9", null, new = false, ticked = false, bytes = 1))
        assertTrue(GamesPickerView(GamesPicker(ppsspp), ten).showSearch)
    }

    @Test
    fun `the focused row is the one the picker names`() {
        assertEquals("Patapon 3", GamesPickerView(GamesPicker(ppsspp, focused = "NPUH10091"), chosen).focusedRow?.name)
        assertNull(GamesPickerView(GamesPicker(ppsspp, focused = "gone"), chosen).focusedRow)
    }

    @Test
    fun `an emulator needs a first choice only when SaveScript lists games and found some to back up`() {
        val retroarch = WatchedEmulator("retroarch", "com.retroarch", "RetroArch")
        val unlisted = WatchedEmulator("azahar", "org.azahar_emu.azahar", null)
        val overview = GamesOverview(
            mapOf(
                "ppsspp" to chosen,
                "retroarch" to GamesState("retroarch", rows.take(1), noChoiceYet = true, listed = true),
                "azahar" to GamesState("azahar", noChoiceYet = true, listed = true),
                "melonds" to GamesState("melonds", noChoiceYet = true, listed = true, scan = EmulatorScan.NO_FOLDER),
                "eden" to GamesState("eden", noChoiceYet = true, listed = true, scan = EmulatorScan.SCANNED),
                "dolphin" to GamesState("dolphin", noChoiceYet = true, listed = false),
            ),
        )
        assertFalse(overview.needsChoice(ppsspp))
        assertTrue(overview.needsChoice(retroarch))
        // Not installed here and the list doesn't say: nothing to choose.
        assertFalse(overview.needsChoice(unlisted))
        assertFalse(overview.needsChoice(WatchedEmulator("melonds", "me.magnum.melonds", "melonDS")))
        // SaveScript looked: an emulator with no saves yet still needs a choice, so it's backed up once it has some.
        assertTrue(overview.needsChoice(WatchedEmulator("eden", "dev.eden.eden_emulator", null)))
        // An older SaveScript that writes no list reads no games lines either.
        assertFalse(overview.needsChoice(WatchedEmulator("dolphin", "org.dolphinemu.dolphinemu", "Dolphin")))
    }

    @Test
    fun `the card sums up choices to make first, then new games left out, then what is backed up`() {
        val retroarch = WatchedEmulator("retroarch", "com.retroarch", "RetroArch")
        val unchosen = GamesState("retroarch", rows.take(1), noChoiceYet = true, listed = true)
        val states = mapOf("ppsspp" to chosen, "retroarch" to unchosen)
        assertEquals(GamesSummary.Unchosen(1), GamesOverview(states).summary(listOf(ppsspp, retroarch)))
        // Without RetroArch: PPSSPP leaves one new game out.
        assertEquals(GamesSummary.NewNotBackedUp(1), GamesOverview(states).summary(listOf(ppsspp)))
        // Nothing new: what is backed up, not counting the shared data.
        val seen = chosen.copy(rows = rows.map { it.copy(new = false) })
        assertEquals(GamesSummary.BackingUp(1), GamesOverview(mapOf("ppsspp" to seen)).summary(listOf(ppsspp)))
        // No list yet: nothing to say.
        assertNull(GamesOverview(mapOf("ppsspp" to GamesState("ppsspp"))).summary(listOf(ppsspp)))
    }

    @Test
    fun `the bottom screen's note is the card's warning, opening the first emulator it's about`() {
        val retroarch = WatchedEmulator("retroarch", "com.retroarch", "RetroArch")
        val dolphin = WatchedEmulator("dolphin", "org.dolphinemu.dolphinemu", "Dolphin")
        val unchosen = GamesState("retroarch", rows.take(1), noChoiceYet = true, listed = true)
        val states = mapOf("ppsspp" to chosen, "retroarch" to unchosen, "dolphin" to unchosen.copy(emulator = "dolphin"))
        // Choices first, in the card's order.
        assertEquals(GamesNote(GamesSummary.Unchosen(2), "dolphin"), GamesOverview(states).note(listOf(ppsspp, dolphin, retroarch)))
        assertEquals(GamesNote(GamesSummary.Unchosen(2), "retroarch"), GamesOverview(states).note(listOf(retroarch, ppsspp, dolphin)))
        // Then new games left out: PPSSPP has one.
        assertEquals(GamesNote(GamesSummary.NewNotBackedUp(1), "ppsspp"), GamesOverview(states).note(listOf(ppsspp)))
        // Nothing to warn about, or no list yet: no note.
        val seen = chosen.copy(rows = rows.map { it.copy(new = false) })
        assertNull(GamesOverview(mapOf("ppsspp" to seen)).note(listOf(ppsspp)))
        assertNull(GamesOverview(mapOf("ppsspp" to GamesState("ppsspp"))).note(listOf(ppsspp)))
        assertNull(GamesOverview(emptyMap()).note(emptyList()))
    }

    @Test
    fun `an open request is taken once, by the screen for its script`() {
        val store = GamesFocusStore()
        val request = GamesOpen("savescript", "retroarch")
        store.requestOpen(request)
        assertEquals(request, store.open.value)
        assertFalse(store.take(GamesOpen("savescript", "dolphin")))
        assertTrue(store.take(request))
        assertNull(store.open.value)
        assertFalse(store.take(request))
    }

    @Test
    fun `a draft's ticks count in place of the saved ones`() {
        val overview = GamesOverview(mapOf("ppsspp" to chosen), drafts = mapOf("ppsspp" to setOf("ULUS10041DATA00", "UCUS98632", "gone")))
        assertEquals(2, overview.tickedCount("ppsspp"))
        assertEquals(2, GamesOverview(mapOf("ppsspp" to chosen)).tickedCount("ppsspp"))
        assertEquals(0, overview.tickedCount("nothing"))
    }

    @Test
    fun `while the list is made again, a cached list shows a bar and no list a centered indicator`() {
        assertEquals(GamesProgress.IDLE, GamesPickerView(GamesPicker(ppsspp), chosen).progress)
        assertEquals(GamesProgress.UPDATING, GamesPickerView(GamesPicker(ppsspp), chosen.copy(loading = true)).progress)
        assertEquals(GamesProgress.LOADING, GamesPickerView(GamesPicker(ppsspp), GamesState("ppsspp", loading = true)).progress)
        // A search that hides every row still has a list to show.
        val searched = GamesPickerView(GamesPicker(ppsspp, query = "nothing like it"), chosen.copy(loading = true))
        assertEquals(GamesProgress.UPDATING, searched.progress)
    }

    @Test
    fun `Save stays usable while the list updates`() {
        assertTrue(GamesPickerView(GamesPicker(ppsspp), chosen.copy(loading = true)).canSave)
        assertFalse(GamesPickerView(GamesPicker(ppsspp), chosen.copy(loading = true, saving = true)).canSave)
    }

    private fun row(key: String, name: String?, new: Boolean, ticked: Boolean, bytes: Long, kind: GameKind = GameKind.SAVE) =
        GameRow(key, kind, name, bytes, playedAtMillis = 1_000, path = "/p/$key", new = new, ticked = ticked)
}
