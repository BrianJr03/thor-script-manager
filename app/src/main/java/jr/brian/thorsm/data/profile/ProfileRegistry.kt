package jr.brian.thorsm.data.profile

import javax.inject.Inject
import javax.inject.Singleton

/** The scripts ThorSM can manage. Every profile is checked by [ProfileValidator] when the registry is created. */
@Singleton
class ProfileRegistry(val profiles: List<ScriptProfile>) {
    @Inject
    constructor() : this(BUILT_IN)

    init {
        require(profiles.isNotEmpty()) { "no script profiles" }
        val problems = ProfileValidator.problems(profiles)
        check(problems.isEmpty()) { "invalid script profiles:\n" + problems.joinToString("\n") }
    }

    /**
     * The profile selected when nothing else is (a fresh install, or a stored id no longer here): SaveScript when this
     * registry has it, else the first one.
     */
    val default: ScriptProfile get() = get(SaveScriptProfile.id) ?: profiles.first()

    fun get(id: String?): ScriptProfile? = profiles.firstOrNull { it.id == id }

    companion object {
        /** The profiles built into the app. */
        val BUILT_IN: List<ScriptProfile> = listOf(AynRamScriptProfile, SaveScriptProfile)
    }
}
