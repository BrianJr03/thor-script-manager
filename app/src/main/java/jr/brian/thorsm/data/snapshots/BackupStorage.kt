package jr.brian.thorsm.data.snapshots

/** One emulator's snapshots: how many and the space they take, in bytes. */
data class EmulatorStorage(val emulator: String, val bytes: Long, val snapshots: Int)

/** The space SaveScript's snapshots take, per emulator (largest first) and in total. */
data class BackupStorage(val emulators: List<EmulatorStorage> = emptyList()) {
    val bytes: Long get() = emulators.sumOf { it.bytes }
    val snapshots: Int get() = emulators.sumOf { it.snapshots }

    /** The largest emulator's size, the full length of a bar; at least 1 so an empty list divides safely. */
    val largestBytes: Long get() = (emulators.maxOfOrNull { it.bytes } ?: 0L).coerceAtLeast(1L)

    companion object {
        /**
         * [snapshots] summed per emulator, every kind counted under its emulator (pre-restore, pre-move and imported
         * ones take space too). Largest first, then by emulator id so the order is stable.
         */
        fun of(snapshots: List<Snapshot>): BackupStorage = BackupStorage(
            snapshots.groupBy { it.emulator }
                .map { (emulator, list) -> EmulatorStorage(emulator, list.sumOf { it.bytes.coerceAtLeast(0L) }, list.size) }
                .sortedWith(compareByDescending<EmulatorStorage> { it.bytes }.thenBy { it.emulator }),
        )
    }
}
