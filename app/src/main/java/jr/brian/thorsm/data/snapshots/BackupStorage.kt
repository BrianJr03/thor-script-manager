package jr.brian.thorsm.data.snapshots

import jr.brian.thorsm.data.apps.AppBackup

/** One emulator's snapshots: how many and the space they take, in bytes. */
data class EmulatorStorage(val emulator: String, val bytes: Long, val snapshots: Int)

/** One app's whole app backups: how many and the space they take, in bytes. */
data class AppStorage(val packageName: String, val bytes: Long, val backups: Int)

/** The space SaveScript's backups take: snapshots per emulator and app backups per app (each largest first), and in total. */
data class BackupStorage(
    val emulators: List<EmulatorStorage> = emptyList(),
    val apps: List<AppStorage> = emptyList(),
) {
    /** Snapshots and app backups together. */
    val bytes: Long get() = snapshotBytes + appBytes
    val snapshotBytes: Long get() = emulators.sumOf { it.bytes }
    val appBytes: Long get() = apps.sumOf { it.bytes }
    val snapshots: Int get() = emulators.sumOf { it.snapshots }
    val appBackups: Int get() = apps.sumOf { it.backups }
    val isEmpty: Boolean get() = emulators.isEmpty() && apps.isEmpty()

    /**
     * The largest emulator's or app's size, the full length of a bar, so every bar compares with every other; at least 1
     * so an empty list divides safely.
     */
    val largestBytes: Long
        get() = maxOf(emulators.maxOfOrNull { it.bytes } ?: 0L, apps.maxOfOrNull { it.bytes } ?: 0L).coerceAtLeast(1L)

    companion object {
        /**
         * [snapshots] summed per emulator, every kind counted under its emulator (pre-restore, pre-move and imported
         * ones take space too), and [appBackups] summed per app. Largest first, then by id so the order is stable.
         */
        fun of(snapshots: List<Snapshot>, appBackups: List<AppBackup> = emptyList()): BackupStorage = BackupStorage(
            snapshots.groupBy { it.emulator }
                .map { (emulator, list) -> EmulatorStorage(emulator, list.sumOf { it.bytes.coerceAtLeast(0L) }, list.size) }
                .sortedWith(compareByDescending<EmulatorStorage> { it.bytes }.thenBy { it.emulator }),
            appBackups.groupBy { it.packageName }
                .map { (pkg, list) -> AppStorage(pkg, list.sumOf { it.bytes.coerceAtLeast(0L) }, list.size) }
                .sortedWith(compareByDescending<AppStorage> { it.bytes }.thenBy { it.packageName }),
        )
    }
}
