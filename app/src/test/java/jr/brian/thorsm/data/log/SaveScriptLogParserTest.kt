package jr.brian.thorsm.data.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** Sample lines are the formats SaveScript's `log "..."` calls write (savescript_ctl.sh, _watch.sh, _restore.sh, ...). */
class SaveScriptLogParserTest {
    private val now = LocalDateTime.of(2026, 12, 14, 12, 0)
    private val parser = SaveScriptLogParser(now)

    private fun one(body: String): TimelineEvent? = parser.parse("12-13 10:00:00 $body").events.singleOrNull()

    @Test
    fun `a backup line keeps the emulator, size, file count and reason`() {
        val event = one("backup psp snap=20261213-100000 files=14 changed=3 bytes=4194304 reason=close")
        assertEquals(
            TimelineEvent(LocalDateTime.of(2026, 12, 13, 10, 0), TimelineKind.BACKUP, "psp", bytes = 4_194_304, files = 14, reason = BackupReason.CLOSE, id = "20261213-100000"),
            event,
        )
    }

    @Test
    fun `bytes is the snapshot's own size in bytes, as its meta and the list have it, past 2 GB too`() {
        // savescript_ctl.sh: wc -c of the .tar.gz (or the files' sizes for a folder snapshot), also written to its .meta.
        val event = one("backup gamenative snap=2026-12-13_100000 files=1842 changed=1842 bytes=6764573491 reason=interval")
        assertEquals(6_764_573_491L, event?.bytes)
        assertEquals(1842, event?.files)
        assertEquals(BackupReason.INTERVAL, event?.reason)
        assertEquals("2026-12-13_100000", event?.id)
    }

    @Test
    fun `an app backup and an export keep their size`() {
        val app = one("appbackup com.example.game id=20261213-100000 bytes=52428800 read=52428800 gamefiles=3 ext=1")
        assertEquals(TimelineKind.APP_BACKUP, app?.kind)
        assertEquals("com.example.game", app?.subject)
        assertEquals(52_428_800L, app?.bytes)
        assertEquals("20261213-100000", app?.id)

        val export = one("export psp 20261213-100000 file=psp-20261213-100000.ssx bytes=2048")
        assertEquals(TimelineKind.EXPORT, export?.kind)
        assertEquals(2048L, export?.bytes)
    }

    @Test
    fun `skips, missing saves, warnings and errors keep the script's own words`() {
        assertEquals(TimelineEvent(T, TimelineKind.SKIPPED, "ps2", "unchanged"), one("skip ps2 unchanged"))
        assertEquals(TimelineEvent(T, TimelineKind.SKIPPED, "pc", "Hades II over PC_MAX_MB=200 (350 MB)"), one("skip pc Hades II over PC_MAX_MB=200 (350 MB)"))
        assertEquals(TimelineEvent(T, TimelineKind.MISSING, "gc", "not installed"), one("missing gc not installed"))
        assertEquals(TimelineEvent(T, TimelineKind.UNSTABLE, "ps2"), one("unstable ps2"))
        assertEquals(
            TimelineEvent(T, TimelineKind.WARNING, detail = "psp snapshot 20261213-100000 has no hashes to check, checked sizes"),
            one("warn psp snapshot 20261213-100000 has no hashes to check, checked sizes"),
        )
        assertEquals(TimelineEvent(T, TimelineKind.ERROR, detail = "start: the watcher did not come up"), one("error start: the watcher did not come up"))
    }

    @Test
    fun `restores, copies and imports`() {
        assertEquals(TimelineEvent(T, TimelineKind.RESTORE, "psp"), one("restore psp snap=20261213-100000 pre=20261213-095959 warn=0"))
        assertEquals(TimelineEvent(T, TimelineKind.APP_RESTORE, "com.example.game"), one("apprestore com.example.game id=20261213-100000 pre=- uid=10234 perms=3/3 games=1"))
        assertEquals(
            TimelineEvent(T, TimelineKind.MOVE, "pc", "pc2", files = 7),
            one("move pc steam:Hades II -> pc2 steam files=7 pre=20261213-095959 warn=none"),
        )
        assertEquals(
            TimelineEvent(T, TimelineKind.IMPORT, "psp", "ppsspp"),
            one("import psp 20261213-100000 -> ppsspp 20261213-100000-imported as=- profile=- rewrite=0"),
        )
    }

    @Test
    fun `the watcher starting, stopping and the emulators it sees`() {
        assertEquals(TimelineKind.STARTED, one("watch: started (pid 4120)")?.kind)
        assertEquals(TimelineKind.STOPPED, one("stopped")?.kind)
        assertEquals(TimelineKind.ENDED_UNEXPECTEDLY, one("watch: ended unexpectedly (pid 4120)")?.kind)
        assertEquals(TimelineEvent(T, TimelineKind.OPENED, "psp"), one("open psp"))
        assertEquals(TimelineEvent(T, TimelineKind.CLOSED, "psp"), one("closed psp"))
    }

    @Test
    fun `lines that aren't events are left out`() {
        listOf(
            "watch: watching psp ps2 gc",
            "watch config /sdcard/Download/SaveScript/v0.2.0/savescript.conf",
            "stop: watcher pid 4120 ended",
            "stop: not running",
            "prune psp removed=2",
            "owner psp fixed=3 skipped=0 label=chcon",
            "new psp ULUS10336",
            "config: added STATES=1",
            "autostart on",
            "tools: no md5sum or sha1sum, changes are found by size and modified time",
            "apprestore com.example.game installed 3 APKs",
            "apprestore com.example.game removed a leftover /data/local/tmp/x",
            "backup psp without fields",
            "restore psp",
            "open psp extra",
            "skip",
            "",
        ).forEach { body -> assertEquals(body, emptyList<TimelineEvent>(), parser.parse("12-13 10:00:00 $body").events) }
    }

    @Test
    fun `lines without a timestamp, bad numbers and CRLF endings don't break the rest`() {
        val log = listOf(
            "not a log line",
            "12-13 10:00:00 backup psp snap=a files=x changed=0 bytes=lots reason=manual\r",
            "13-45 99:00:00 backup psp snap=b files=1 changed=0 bytes=1 reason=manual",
            "12-13 10:05:00 skip ps2 unchanged\r",
        ).joinToString("\n")

        val events = parser.parse(log).events

        assertEquals(listOf(TimelineKind.BACKUP, TimelineKind.SKIPPED), events.map { it.kind })
        assertEquals(null, events[0].bytes)
        assertEquals(BackupReason.MANUAL, events[0].reason)
        assertEquals("unchanged", events[1].detail)
    }

    @Test
    fun `years count back from now across New Year`() {
        val log = """
            12-31 23:50:00 backup psp snap=a files=1 changed=1 bytes=10 reason=interval
            01-01 00:10:00 backup psp snap=b files=1 changed=1 bytes=20 reason=interval
        """.trimIndent()

        val events = SaveScriptLogParser(LocalDateTime.of(2027, 1, 2, 0, 0)).parse(log).events

        assertEquals(listOf(2026, 2027), events.map { it.time.year })
    }

    @Test
    fun `backups are the events that wrote a backup, oldest first`() {
        val log = """
            12-13 09:00:00 watch: started (pid 1)
            12-13 10:00:00 backup psp snap=a files=1 changed=1 bytes=10 reason=close
            12-13 10:05:00 skip psp unchanged
            12-13 11:00:00 appbackup com.example.game id=b bytes=30 read=30 gamefiles=0 ext=0
            12-13 12:00:00 export psp a file=psp-a.ssx bytes=10
        """.trimIndent()

        val backups = parser.parse(log).backups

        assertEquals(listOf(10L, 30L), backups.map { it.bytes })
        assertTrue(backups.all { it.kind == TimelineKind.BACKUP || it.kind == TimelineKind.APP_BACKUP })
    }

    private companion object {
        val T: LocalDateTime = LocalDateTime.of(2026, 12, 13, 10, 0)
    }

    @Test
    fun `a sync line keeps the source, target, file count and the target's pre-sync snapshot`() {
        val event = one("sync g1 0100ABCD12345000 bananative -> asterwake pre=2026-12-13_100000-presync files=3")
        assertEquals(
            TimelineEvent(LocalDateTime.of(2026, 12, 13, 10, 0), TimelineKind.SYNC, "bananative", "asterwake", files = 3, id = "2026-12-13_100000-presync"),
            event,
        )
    }

    @Test
    fun `a first link's sync with an empty pre-sync snapshot still reads as a sync`() {
        val event = one("sync g1 0100ABCD12345000 asterwake -> bananative pre=2026-12-13_100000-presync files=0")
        assertEquals(TimelineKind.SYNC, event?.kind)
        assertEquals(0, event?.files)
        assertEquals("bananative", event?.detail)
    }

    @Test
    fun `a sync waiting for its target to close names the target`() {
        assertEquals(TimelineEvent(LocalDateTime.of(2026, 12, 13, 10, 0), TimelineKind.SYNC_WAITING, "asterwake"), one("skip sync g1 asterwake open"))
        // Any other skip stays a skip.
        assertEquals(TimelineKind.SKIPPED, one("skip psp unchanged")?.kind)
    }

    @Test
    fun `a sync conflict keeps the game key and group, other sync lines stay warnings and errors`() {
        assertEquals(
            TimelineEvent(LocalDateTime.of(2026, 12, 13, 10, 0), TimelineKind.SYNC_CONFLICT, detail = "0100ABCD12345000", id = "g1"),
            one("warn sync g1 0100ABCD12345000 conflict"),
        )
        assertEquals(TimelineKind.WARNING, one("warn sync g1 something else")?.kind)
        assertEquals(TimelineEvent(LocalDateTime.of(2026, 12, 13, 10, 0), TimelineKind.ERROR, detail = "sync g2 not in ENABLED"), one("error sync g2 not in ENABLED"))
    }

    @Test
    fun `a pre-sync backup has the presync reason, a sync line without an arrow is left out`() {
        assertEquals(BackupReason.PRE_SYNC, one("backup asterwake snap=2026-12-13_100000-presync files=3 changed=3 bytes=2048 reason=presync")?.reason)
        assertNull(one("sync g1 close"))
    }
}
