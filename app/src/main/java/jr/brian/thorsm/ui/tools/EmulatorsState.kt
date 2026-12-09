package jr.brian.thorsm.ui.tools

import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.apps.AppLabels
import jr.brian.thorsm.data.conf.WatchItem
import jr.brian.thorsm.data.install.VersionFolders

/**
 * An emulator from the watch list, with its app's name when the app is installed here (null when it isn't).
 * [showId] is set when another emulator in the same list goes by the same name, so screens add the id to tell them
 * apart (Lime3DS's app is called "Azahar", next to the `azahar` emulator).
 */
data class WatchedEmulator(val id: String, val packageName: String, val label: String?, val showId: Boolean = false) {
    val installed: Boolean get() = label != null

    /** What the screens call it: the app's name, else the id. */
    val name: String get() = label ?: id
}

/** The watched-emulators picker for one version folder. */
data class EmulatorsPicker(
    val folder: String,
    /** The settings file Save writes, and the line in it that changes. */
    val file: String,
    val key: String,
    /** Set when [file] isn't there yet: Save makes it from this example first. */
    val createsFrom: String? = null,
    val loading: Boolean = true,
    /** Every emulator in the settings file, the installed ones first, each group by name. */
    val emulators: List<WatchedEmulator> = emptyList(),
    val selected: Set<String> = emptySet(),
    /** The ids in the order of their lines in the file, the order Save writes them in. */
    val order: List<String> = emptyList(),
    /** Ids in the enabled line with no line of their own: not shown, and kept as they are at Save. */
    val unknown: List<String> = emptyList(),
    val saving: Boolean = false,
    val error: UiText? = null,
) {
    /** An empty enabled line means every emulator to the script, so at least one has to be chosen. */
    val canSave: Boolean get() = !loading && !saving && selected.isNotEmpty()

    /** The enabled line Save writes: every chosen id (all of them when all are chosen), then the unknown ones. */
    val toWrite: List<String> get() = order.filter { it in selected } + unknown
}

/** [folder]'s enabled emulators as the Watched emulators card lists them: named after their installed apps, installed first. */
suspend fun enabledEmulators(folders: VersionFolders, labels: AppLabels, folder: String): List<WatchedEmulator> {
    val enabled = folders.watchList(folder)?.enabled.orEmpty()
    val names = labels.installed(enabled.map { it.packageName }.distinct()).associate { it.packageName to it.label }
    return enabled.named(names)
}

/**
 * [labels] is the name of each installed app by package. The installed ones come first, each group by name. An
 * emulator whose name is the same as another's (ignoring case) gets [WatchedEmulator.showId], unless its name already
 * is its id.
 */
fun List<WatchItem>.named(labels: Map<String, String>): List<WatchedEmulator> {
    val emulators = map { WatchedEmulator(it.id, it.packageName, labels[it.packageName]) }
    val counts = emulators.groupingBy { it.name.lowercase() }.eachCount()
    return emulators
        .map { it.copy(showId = it.name != it.id && (counts[it.name.lowercase()] ?: 0) > 1) }
        .sortedWith(compareByDescending<WatchedEmulator> { it.installed }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
}
