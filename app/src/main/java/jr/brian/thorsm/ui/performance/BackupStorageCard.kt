package jr.brian.thorsm.ui.performance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import jr.brian.thorsm.R
import jr.brian.thorsm.core.UiText
import jr.brian.thorsm.data.snapshots.AppStorage
import jr.brian.thorsm.data.snapshots.BackupStorage
import jr.brian.thorsm.data.snapshots.EmulatorStorage
import jr.brian.thorsm.ui.components.InfoCard
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import jr.brian.thorsm.ui.tools.WatchedEmulator
import jr.brian.thorsm.ui.tools.emulatorName
import jr.brian.thorsm.ui.tools.formatBytes

/**
 * The space the script's backups take: the total, then a bar per emulator and, with app backups, a bar per app under
 * Apps, each group largest first. Every bar is measured against the largest of all.
 */
@Composable
fun BackupStorageCard(card: StorageCard, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    InfoCard(modifier.fillMaxWidth().testTag(PerformanceTags.STORAGE)) {
        Text(stringResource(R.string.backup_storage_title), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        val storage = card.storage
        when {
            card.loading && !card.listed -> StorageNote(stringResource(R.string.backup_storage_reading))
            !card.listed -> StorageNote(card.error?.resolve() ?: stringResource(R.string.backup_storage_empty))
            storage.isEmpty -> StorageNote(stringResource(R.string.backup_storage_empty))
            else -> {
                StorageTotal(storage)
                val grouped = storage.apps.isNotEmpty()
                if (grouped && storage.emulators.isNotEmpty()) StorageGroupLabel(stringResource(R.string.backup_storage_emulators))
                storage.emulators.forEach { emulator -> EmulatorStorageRow(emulator, card.emulators[emulator.emulator], storage.largestBytes) }
                if (grouped) StorageGroupLabel(stringResource(R.string.backup_storage_apps))
                storage.apps.forEach { app -> AppStorageRow(app, card.appNames[app.packageName], storage.largestBytes) }
            }
        }
        if (card.listed) card.error?.let { StorageCaption(stringResource(R.string.backup_storage_last_list, it.resolve())) }
    }
}

@Composable
private fun StorageGroupLabel(text: String) {
    Text(text, style = ThorSmTheme.type.label, color = ThorSmTheme.colors.textSecondary)
}

@Composable
private fun StorageNote(text: String) {
    Text(text, style = ThorSmTheme.type.body, color = ThorSmTheme.colors.textSecondary)
}

@Composable
private fun StorageCaption(text: String) {
    Text(text, style = ThorSmTheme.type.caption, color = ThorSmTheme.colors.textTertiary)
}

/** "2.4 GB in 19 snapshots", or with app backups "3.6 GB in 19 snapshots and 4 app backups". */
@Composable
private fun StorageTotal(storage: BackupStorage) {
    val text = if (storage.apps.isEmpty()) {
        pluralStringResource(R.plurals.backup_storage_total, storage.snapshots, formatBytes(storage.bytes), storage.snapshots)
    } else {
        stringResource(
            R.string.backup_storage_total_all,
            formatBytes(storage.bytes),
            pluralStringResource(R.plurals.backup_storage_snapshots, storage.snapshots, storage.snapshots),
            pluralStringResource(R.plurals.backup_storage_app_backups, storage.appBackups, storage.appBackups),
        )
    }
    Text(text, style = ThorSmTheme.type.metric, color = ThorSmTheme.colors.accent)
}

/** One emulator: its name and size with its snapshot count, over a bar as long as its share of the largest. */
@Composable
private fun EmulatorStorageRow(emulator: EmulatorStorage, watched: WatchedEmulator?, largestBytes: Long) {
    StorageRow(
        name = watched?.let { emulatorName(it) } ?: emulator.emulator,
        amount = pluralStringResource(R.plurals.backup_storage_row, emulator.snapshots, formatBytes(emulator.bytes), emulator.snapshots),
        fraction = emulator.bytes.toFloat() / largestBytes,
    )
}

/** One app: its name (its package without one) and size with its backup count, over a bar like an emulator's. */
@Composable
private fun AppStorageRow(app: AppStorage, name: String?, largestBytes: Long) {
    StorageRow(
        name = name ?: app.packageName,
        amount = pluralStringResource(R.plurals.backup_storage_app_row, app.backups, formatBytes(app.bytes), app.backups),
        fraction = app.bytes.toFloat() / largestBytes,
        mono = name == null,
    )
}

/** A name and an amount over a [SizeBar] filled to [fraction]; [mono] sets the name in the monospace font. */
@Composable
private fun StorageRow(name: String, amount: String, fraction: Float, mono: Boolean = false) {
    val colors = ThorSmTheme.colors
    val label = ThorSmTheme.type.label
    Column(verticalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ThorSmTheme.spacing.md)) {
            Text(
                name,
                style = if (mono) label.copy(fontFamily = ThorSmTheme.type.mono.fontFamily) else label,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(amount, style = label, color = colors.textSecondary)
        }
        SizeBar(fraction)
    }
}

/** A bar filled to [fraction] (0 to 1) of its width: a size next to the largest one. */
@Composable
fun SizeBar(fraction: Float, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val shape = ThorSmTheme.shapes.pill
    Box(modifier.fillMaxWidth().height(ThorSmTheme.spacing.sizeBar).background(colors.surfaceHigh, shape)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(ThorSmTheme.spacing.sizeBar).background(colors.accent, shape))
    }
}

private const val MB = 1024L * 1024L

private fun previewCard(error: UiText? = null) = StorageCard(
    loading = false,
    listed = true,
    storage = BackupStorage(
        listOf(
            EmulatorStorage("dolphin", 1_840 * MB, 12),
            EmulatorStorage("aethersx2", 620 * MB, 6),
            EmulatorStorage("retroarch", 48 * MB, 1),
        ),
    ),
    emulators = mapOf("dolphin" to WatchedEmulator("dolphin", "org.dolphinemu.dolphinemu", "Dolphin")),
    error = error,
)

@ThemePreviews
@Composable
private fun BackupStorageCardPreview() {
    PreviewSurface {
        BackupStorageCard(previewCard())
    }
}

/** With app backups: the emulators, then the apps, every bar against the largest of all. */
@ThemePreviews
@Composable
private fun BackupStorageCardAppsPreview() {
    PreviewSurface {
        val card = previewCard()
        BackupStorageCard(
            card.copy(
                storage = card.storage.copy(apps = listOf(AppStorage("gamehub.lite", 2_480 * MB, 2), AppStorage("com.example.gone", 48 * MB, 1))),
                appNames = mapOf("gamehub.lite" to "GameHub Lite"),
            ),
        )
    }
}

@ThemePreviews
@Composable
private fun BackupStorageCardLastListPreview() {
    PreviewSurface {
        BackupStorageCard(previewCard(error = UiText.Res(R.string.snapshots_needs_root)))
    }
}

@ThemePreviews
@Composable
private fun BackupStorageCardEmptyPreview() {
    PreviewSurface {
        BackupStorageCard(StorageCard(loading = false, listed = true))
    }
}
