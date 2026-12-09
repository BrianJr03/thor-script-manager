package jr.brian.thorsm.data.script

import androidx.annotation.StringRes
import jr.brian.thorsm.R
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.AynRamScriptVariants
import jr.brian.thorsm.data.profile.ScriptVariant

/** AynRamScript's release packages, one per [AynRamScriptProfile] variant. [key] is the asset suffix and TUNING= value. */
enum class ScriptPackage(val variant: ScriptVariant, @param:StringRes val labelRes: Int) {
    AUTO(AynRamScriptVariants.AUTO, R.string.package_auto),
    GB16(AynRamScriptVariants.GB16, R.string.package_16gb),
    GB12(AynRamScriptVariants.GB12, R.string.package_12gb),
    GB8(AynRamScriptVariants.GB8, R.string.package_8gb);

    val key: String get() = variant.key

    companion object {
        fun fromKey(key: String?): ScriptPackage? = entries.firstOrNull { it.key == key }

        /** The package the `auto` tuning would pick for this MemTotal (the variants' RAM ranges). */
        fun forMemTotal(memTotalKb: Long): ScriptPackage =
            fromKey(AynRamScriptProfile.variantForMemTotal(memTotalKb)) ?: AUTO
    }
}
