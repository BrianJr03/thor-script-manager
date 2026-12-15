package jr.brian.thorsm.ui.settings

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import jr.brian.thorsm.R
import jr.brian.thorsm.data.conf.ConfKeyValue
import jr.brian.thorsm.data.profile.ConfKeyType
import jr.brian.thorsm.data.profile.SaveScriptProfile
import jr.brian.thorsm.ui.components.ChoiceChip
import jr.brian.thorsm.ui.components.ControlsCard
import jr.brian.thorsm.ui.focus.rightFocusTrap
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme

/**
 * Settings' words for one generic setting: its [title], what it does ([body]), how a number reads ([number], plain
 * without it) and how each [ConfKeyType.Choice] value reads ([values], the value itself without one).
 */
data class ConfKeyText(
    @param:StringRes val title: Int,
    @param:StringRes val body: Int,
    @param:PluralsRes val number: Int? = null,
    val values: Map<String, Int> = emptyMap(),
)

/** The words for every key the built-in profiles declare, by key name. A key without words isn't shown. */
object ConfKeyTexts {
    private val TEXTS = mapOf(
        "STATES" to ConfKeyText(R.string.conf_key_states, R.string.conf_key_states_body),
        "KEEP" to ConfKeyText(R.string.conf_key_keep, R.string.conf_key_keep_body),
        "KEEP_DAILY" to ConfKeyText(R.string.conf_key_keep_daily, R.string.conf_key_keep_daily_body, number = R.plurals.conf_value_days),
        "INTERVAL" to ConfKeyText(R.string.conf_key_interval, R.string.conf_key_interval_body, number = R.plurals.conf_value_minutes),
        "AZAHAR_FULL_SDMC" to ConfKeyText(R.string.conf_key_azahar_full_sdmc, R.string.conf_key_azahar_full_sdmc_body),
        "PLUS_ZONE" to ConfKeyText(
            R.string.conf_key_plus_zone,
            R.string.conf_key_plus_zone_body,
            values = mapOf("normal" to R.string.conf_value_zone_normal, "movable" to R.string.conf_value_zone_movable),
        ),
        "PLUS_RESTORE" to ConfKeyText(R.string.conf_key_plus_restore, R.string.conf_key_plus_restore_body),
    )

    fun of(key: String): ConfKeyText? = TEXTS[key]
}

/**
 * The settings of [scriptName] that have no card of their own, one row of chips each, as [option]'s version folder has
 * them in its settings file. Only shown when that version knows at least one ([ScriptOptions.config]).
 */
@Composable
fun ConfigCard(scriptName: String, option: ConfigOption, onSet: (key: String, value: String) -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    ControlsCard(modifier) {
        Text(stringResource(R.string.settings_config, scriptName), style = ThorSmTheme.type.subtitle, color = colors.textPrimary)
        Text(stringResource(R.string.settings_config_body, scriptName, option.folder), style = ThorSmTheme.type.body, color = colors.textSecondary)
        option.rows.forEach { row ->
            ConfKeyTexts.of(row.key.key)?.let { text -> ConfKeyRow(scriptName, row, text, { onSet(row.key.key, it) }) }
        }
        option.error?.let { Text(it.resolve(), style = ThorSmTheme.type.body, color = colors.danger) }
    }
}

/** One setting: its name, what it does, and a chip per value. A value set by hand that the script doesn't read selects no chip. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConfKeyRow(scriptName: String, row: ConfKeyValue, text: ConfKeyText, onSet: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = ThorSmTheme.colors
    val spacing = ThorSmTheme.spacing
    Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Text(stringResource(text.title), style = ThorSmTheme.type.label, color = colors.textPrimary)
        Text(stringResource(text.body), style = ThorSmTheme.type.body, color = colors.textSecondary)
        FlowRow(
            Modifier.rightFocusTrap(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            row.choices.forEach { value ->
                ChoiceChip(
                    valueLabel(row.key.type, text, value),
                    row.valid && row.value == value,
                    { onSet(value) },
                    Modifier.testTag(SettingsTags.confKey(row.key.key, value)),
                )
            }
        }
        if (!row.valid) {
            Text(stringResource(R.string.settings_config_invalid, row.value, scriptName), style = ThorSmTheme.type.body, color = colors.warning)
        }
    }
}

@Composable
private fun valueLabel(type: ConfKeyType, text: ConfKeyText, value: String): String = when (type) {
    is ConfKeyType.Toggle -> stringResource(if (value == type.on) R.string.value_on else R.string.value_off)
    is ConfKeyType.Choice -> text.values[value]?.let { stringResource(it) } ?: value
    is ConfKeyType.Number -> {
        val n = value.toInt()
        when {
            n == 0 && type.zeroIsOff -> stringResource(R.string.value_off)
            text.number != null -> pluralStringResource(text.number, n, n)
            else -> value
        }
    }
}

@ThemePreviews
@Composable
private fun ConfigCardPreview() {
    val keys = requireNotNull(SaveScriptProfile.config).keys
    val rows = keys.map { ConfKeyValue(it, it.default, inFile = true) }.toMutableList()
    rows[1] = ConfKeyValue(keys[1], "ten", inFile = true)
    PreviewSurface { ConfigCard(SaveScriptProfile.name, ConfigOption("v0.1.8", rows), onSet = { _, _ -> }) }
}
