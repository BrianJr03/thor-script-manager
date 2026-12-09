package jr.brian.thorsm.ui.tools

import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.conf.WatchItem

/** An emulator from the watch list, with its app's name when the app is installed here (null when it isn't). */
data class WatchedEmulator(val id: String, val packageName: String, val label: String?) {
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

/** [labels] is the name of each installed app by package. The installed ones come first, each group by name. */
fun List<WatchItem>.named(labels: Map<String, String>): List<WatchedEmulator> =
    map { WatchedEmulator(it.id, it.packageName, labels[it.packageName]) }
        .sortedWith(compareByDescending<WatchedEmulator> { it.installed }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
