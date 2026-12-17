package jr.brian.thorsm.ui.performance

import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.log.TimelineEvent
import jr.brian.thorsm.data.log.TimelineKind
import jr.brian.thorsm.ui.components.ChartPoint
import jr.brian.thorsm.ui.tools.WatchedEmulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class TimelineDataTest {
    private val day1: LocalDateTime = LocalDateTime.of(2026, 12, 12, 8, 0)
    private val day2: LocalDateTime = LocalDateTime.of(2026, 12, 13, 8, 0)

    private fun events(start: LocalDateTime, count: Int) =
        (0 until count).map { TimelineEvent(start.plusMinutes(it.toLong()), TimelineKind.SKIPPED, "psp", "unchanged") }

    @Test
    fun `the newest events come first, one day per card, a busy day split`() {
        val page = timelinePage(events(day1, 3) + events(day2, 12), limit = 60, perCard = 10)

        assertEquals(listOf(LocalDate.of(2026, 12, 13), LocalDate.of(2026, 12, 13), LocalDate.of(2026, 12, 12)), page.cards.map { it.day })
        assertEquals(listOf(10, 2, 3), page.cards.map { it.events.size })
        assertEquals(day2.plusMinutes(11), page.cards.first().events.first().time)
        assertEquals(day1, page.cards.last().events.last().time)
        assertEquals(15, page.shown)
        assertEquals(15, page.total)
    }

    @Test
    fun `only the newest events up to the limit show`() {
        val page = timelinePage(events(day1, 5) + events(day2, 5), limit = 4, perCard = 10)

        assertEquals(4, page.shown)
        assertEquals(10, page.total)
        assertEquals(listOf(LocalDate.of(2026, 12, 13)), page.cards.map { it.day })
    }

    @Test
    fun `no events, no cards`() {
        assertEquals(TimelinePage(emptyList(), 0, 0), timelinePage(emptyList()))
    }

    private val sizeEvents = listOf(
        TimelineEvent(day1, TimelineKind.BACKUP, "psp", bytes = 100, id = "s1"),
        TimelineEvent(day1.plusMinutes(1), TimelineKind.SKIPPED, "psp", "unchanged"),
        TimelineEvent(day1.plusMinutes(2), TimelineKind.EXPORT, "psp", bytes = 999),
        TimelineEvent(day1.plusMinutes(3), TimelineKind.BACKUP, "ps2", bytes = null, id = "s2"),
        TimelineEvent(day1.plusMinutes(4), TimelineKind.APP_BACKUP, "com.example.game", bytes = 50, id = "a1"),
        TimelineEvent(day1.plusMinutes(5), TimelineKind.BACKUP, "gamenative", bytes = 6_764_573_491, id = "s3"),
    )

    @Test
    fun `the snapshot size series is each kept snapshot and app backup at its own size`() {
        val kept = setOf(BackupKey("psp", "s1"), BackupKey("ps2", "s2"), BackupKey("com.example.game", "a1"))

        assertEquals(
            listOf(ChartPoint(day1.chartX(), 100f), ChartPoint(day1.plusMinutes(4).chartX(), 50f)),
            snapshotSizeSeries(sizeEvents, kept),
        )
    }

    @Test
    fun `a pruned snapshot is left out, and an id only counts under its own emulator`() {
        val kept = setOf(BackupKey("psp", "s3"), BackupKey("com.example.game", "a1"))

        assertEquals(listOf(ChartPoint(day1.plusMinutes(4).chartX(), 50f)), snapshotSizeSeries(sizeEvents, kept))
    }

    @Test
    fun `with no snapshot list yet, or an empty one, nothing is charted`() {
        assertEquals(emptyList<ChartPoint>(), snapshotSizeSeries(sizeEvents, kept = null))
        assertEquals(emptyList<ChartPoint>(), snapshotSizeSeries(sizeEvents, kept = emptySet()))
    }

    @Test
    fun `restores, copies and imports are marked on the chart, exports are not`() {
        assertTrue(isRestore(TimelineKind.RESTORE))
        assertTrue(isRestore(TimelineKind.APP_RESTORE))
        assertTrue(isRestore(TimelineKind.MOVE))
        assertTrue(isRestore(TimelineKind.IMPORT))
        assertFalse(isRestore(TimelineKind.EXPORT))
        assertFalse(isRestore(TimelineKind.BACKUP))
    }

    @Test
    fun `the ids are each subject and a copy's or import's target`() {
        val events = listOf(
            TimelineEvent(day1, TimelineKind.STARTED),
            TimelineEvent(day1, TimelineKind.SKIPPED, "peanuts", "unchanged"),
            TimelineEvent(day1, TimelineKind.APP_BACKUP, "gamehub.lite", id = "b1"),
            TimelineEvent(day1, TimelineKind.MOVE, "psp", "ppsspp.gold"),
            TimelineEvent(day1, TimelineKind.IMPORT, "ps2", "nethersx2"),
            TimelineEvent(day1, TimelineKind.ERROR, detail = "cannot write"),
        )

        assertEquals(setOf("peanuts", "gamehub.lite", "psp", "ppsspp.gold", "ps2", "nethersx2"), timelineIds(events))
    }

    @Test
    fun `emulators take their app's name and packages their label, the rest are left out`() {
        val emulators = mapOf(
            "peanuts" to WatchedEmulator("peanuts", "com.peanuts", "Peanuts Native"),
            "azahar" to WatchedEmulator("azahar", "org.azahar", "Azahar", showId = true),
            "gc" to WatchedEmulator("gc", "org.dolphin", label = null),
        )
        val names = timelineNames(
            setOf("peanuts", "azahar", "gc", "gamehub.lite", "com.gone"),
            emulators,
            appNames = mapOf("gamehub.lite" to "GameHub Lite"),
        )

        assertEquals(
            mapOf(
                "peanuts" to UiText.Raw("Peanuts Native"),
                "azahar" to UiText.Res(R.string.emulator_name_with_id, listOf("Azahar", "azahar")),
                "gamehub.lite" to UiText.Raw("GameHub Lite"),
            ),
            names,
        )
    }

    @Test
    fun `a sync is marked like a copy and names both apps`() {
        val events = listOf(
            TimelineEvent(day1, TimelineKind.SYNC, "bananative", "asterwake", files = 3, id = "s-presync"),
            TimelineEvent(day1, TimelineKind.SYNC_WAITING, "eden"),
            TimelineEvent(day1, TimelineKind.SYNC_CONFLICT, detail = "0100ABCD12345000", id = "g1"),
        )

        assertTrue(isRestore(TimelineKind.SYNC))
        assertFalse(isRestore(TimelineKind.SYNC_CONFLICT))
        assertFalse(isRestore(TimelineKind.SYNC_WAITING))
        assertEquals(setOf("bananative", "asterwake", "eden"), timelineIds(events))
        // A sync's id is the target's safety snapshot, never charted as the source's.
        assertEquals(emptyList<ChartPoint>(), snapshotSizeSeries(events, setOf(BackupKey("bananative", "s-presync"))))
    }
}
