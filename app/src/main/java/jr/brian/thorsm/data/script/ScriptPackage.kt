package jr.brian.thorsm.data.script

import androidx.annotation.StringRes
import jr.brian.thorsm.R
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.AynRamScriptVariants
import jr.brian.thorsm.data.profile.ScriptProfile
import jr.brian.thorsm.data.profile.ScriptVariant

/**
 * One installable package of a release: a variant of a profile that has variants ([ScriptPackage]), or the only
 * package of a profile without them ([SinglePackage]).
 */
sealed interface ReleasePackage {
    /** The variant key (asset suffix, folder suffix and TUNING= value), or null when the profile has no variants. */
    val key: String?

    @get:StringRes
    val labelRes: Int
}

/** AynRamScript's release packages, one per [AynRamScriptProfile] variant. [key] is the asset suffix and TUNING= value. */
enum class ScriptPackage(val variant: ScriptVariant, @param:StringRes override val labelRes: Int) : ReleasePackage {
    AUTO(AynRamScriptVariants.AUTO, R.string.package_auto),
    GB16(AynRamScriptVariants.GB16, R.string.package_16gb),
    GB12(AynRamScriptVariants.GB12, R.string.package_12gb),
    GB8(AynRamScriptVariants.GB8, R.string.package_8gb);

    override val key: String get() = variant.key

    companion object {
        fun fromKey(key: String?): ScriptPackage? = entries.firstOrNull { it.key == key }

        /** The package the `auto` tuning would pick for this MemTotal (the variants' RAM ranges). */
        fun forMemTotal(memTotalKb: Long): ScriptPackage =
            fromKey(AynRamScriptProfile.variantForMemTotal(memTotalKb)) ?: AUTO
    }
}

/** The one package of a profile without variants (SaveScript.zip). Its version folders are named by the tag alone. */
data object SinglePackage : ReleasePackage {
    override val key: String? = null
    override val labelRes: Int = R.string.package_single
}

/**
 * This profile's packages in the order screens show them: [SinglePackage] when it has no variants, else the
 * [ScriptPackage] of each variant (a variant with no [ScriptPackage] is left out until profiles carry their own labels).
 */
val ScriptProfile.packages: List<ReleasePackage>
    get() = if (variants.isEmpty()) listOf(SinglePackage) else variants.mapNotNull { ScriptPackage.fromKey(it.key) }

/** The package [variantKey] stands for in this profile; [SinglePackage] for a null key when it has no variants. */
fun ScriptProfile.releasePackage(variantKey: String?): ReleasePackage? =
    if (variants.isEmpty()) {
        SinglePackage.takeIf { variantKey == null }
    } else {
        variant(variantKey)?.let { ScriptPackage.fromKey(it.key) }
    }
