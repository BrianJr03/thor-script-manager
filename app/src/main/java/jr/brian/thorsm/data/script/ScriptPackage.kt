package jr.brian.thorsm.data.script

import androidx.annotation.StringRes
import jr.brian.thorsm.R

/** The four release packages. [key] is the asset suffix (`AynRamScript-<key>.zip`) and the TUNING= value. */
enum class ScriptPackage(val key: String, @param:StringRes val labelRes: Int) {
    AUTO("auto", R.string.package_auto),
    GB16("16gb", R.string.package_16gb),
    GB12("12gb", R.string.package_12gb),
    GB8("8gb", R.string.package_8gb);

    companion object {
        fun fromKey(key: String?): ScriptPackage? = entries.firstOrNull { it.key == key }

        /** The package the `auto` tuning would pick for this MemTotal (same limits as dropcache_tuning.sh). */
        fun forMemTotal(memTotalKb: Long): ScriptPackage = when {
            memTotalKb <= 0 -> AUTO
            memTotalKb < 10_000_000 -> GB8
            memTotalKb < 14_000_000 -> GB12
            else -> GB16
        }
    }
}
