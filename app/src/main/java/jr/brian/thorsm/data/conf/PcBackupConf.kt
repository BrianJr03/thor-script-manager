package jr.brian.thorsm.data.conf

import jr.brian.thorsm.data.profile.PcBackupSpec

/**
 * The PC backup settings as the script reads them: each game's size cap in MB ([NO_LIMIT] when set by hand to 0), and
 * whether Steam Cloud games are backed up.
 */
data class PcBackupValues(val sizeMb: Int, val steamCloud: Boolean) {
    companion object {
        /** `PC_MAX_MB=0`: SaveScript backs up every game whatever its size. ThorSM never writes it. */
        const val NO_LIMIT = 0
    }
}

/**
 * Reads and writes the PC backup lines of a settings file ([PcBackupSpec]). A missing or unreadable value reads as the
 * default, the way the script falls back; only the one line a change is about is ever rewritten ([ConfEditor.withValue]).
 */
object PcBackupConf {
    /** [spec]'s values in the settings text [conf] (null: no settings file, so the defaults). */
    fun read(conf: String?, spec: PcBackupSpec): PcBackupValues {
        val size = conf?.let { ConfEditor.value(it, spec.sizeKey) }?.trim()?.toIntOrNull()?.takeIf { it >= 0 }
        val cloud = conf?.let { ConfEditor.value(it, spec.steamCloudKey) }?.trim()
        return PcBackupValues(
            sizeMb = size ?: spec.defaultSizeMb,
            steamCloud = cloud != spec.steamCloudSkip,
        )
    }

    /** [conf] with the size cap set to [mb]. Fails on a value the script wouldn't read as a size. */
    fun withSizeMb(conf: String, spec: PcBackupSpec, mb: Int): String {
        require(mb > 0) { "size cap must be positive, was $mb" }
        return ConfEditor.withValue(conf, spec.sizeKey, mb.toString())
    }

    /** [conf] with Steam Cloud games backed up ([backup]) or skipped. */
    fun withSteamCloud(conf: String, spec: PcBackupSpec, backup: Boolean): String =
        ConfEditor.withValue(conf, spec.steamCloudKey, if (backup) spec.steamCloudBackup else spec.steamCloudSkip)
}
