package jr.brian.thorsm.ui.browse

import androidx.annotation.StringRes
import jr.brian.thorsm.R
import jr.brian.thorsm.data.profile.AynRamScriptProfile
import jr.brian.thorsm.data.profile.SaveScriptProfile

/** One line on what each built-in script does, by profile id. Kept here so profiles stay free of Android types. */
private val DESCRIPTIONS: Map<String, Int> = mapOf(
    AynRamScriptProfile.id to R.string.browse_description_aynramscript,
    SaveScriptProfile.id to R.string.browse_description_savescript,
)

/** What [profileId]'s script does; a script without a line of its own gets a generic one. */
@StringRes
fun scriptDescription(profileId: String): Int = DESCRIPTIONS[profileId] ?: R.string.browse_description_other
