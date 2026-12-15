package se.napisz.hydrateme

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
internal fun HydrationSettingsForm(
    initial: HydrationSettings?,
    canNotify: Boolean,
    onSave: (HydrationSettings) -> Unit,
    onAllowNotifications: () -> Unit
) {
    val defaults = initial ?: HydrationSettings()
    var sex by rememberSaveable { mutableStateOf(defaults.sex) }
    val resources = LocalResources.current
    val locale = activeLocale(resources.configuration.locales[0])
    var units by rememberSaveable { mutableStateOf(defaults.units) }
    var glass by rememberSaveable { mutableStateOf(defaults.customGlassMl?.toString()) }
    var glassInputUnits by rememberSaveable { mutableStateOf<HydrationUnits?>(null) }
    var weight by rememberSaveable { mutableStateOf(defaults.weight) }
    var weightUnits by rememberSaveable { mutableStateOf(HydrationUnits.METRIC) }
    var age by rememberSaveable { mutableStateOf(defaults.age) }
    var physical by rememberSaveable { mutableStateOf(defaults.physicalWork) }
    var goal by rememberSaveable { mutableStateOf(defaults.goalMl.toString()) }
    var goalUnits by rememberSaveable { mutableStateOf(HydrationUnits.METRIC) }
    var manualGoal by rememberSaveable { mutableStateOf(initial != null) }
    var wake by rememberSaveable { mutableIntStateOf(defaults.wakeMinute) }
    var sleep by rememberSaveable { mutableIntStateOf(defaults.sleepMinute) }
    var enabled by rememberSaveable { mutableStateOf(defaults.reminders) }
    var submitted by rememberSaveable { mutableStateOf(false) }

    val weightKg = parseMeasurement(weight)?.let(weightUnits::weightInKg)
    val weightText = if (units == weightUnits || weightKg == null) weight else units.weightInput(weightKg, locale)
    val validWeight = parseMeasurement(weight)?.let(weightUnits::validatedWeightInKg)
    val validAge = age.toIntOrNull()?.takeIf { it in 18..120 }
    val suggestion = if (validWeight != null && validAge != null) {
        suggestedGoal(sex, validWeight, validAge, physical)
    } else null
    val draftGoalMl = parseMeasurement(goal)?.let(goalUnits::volumeInMl)
    val goalMl = (if (manualGoal) draftGoalMl else suggestion ?: draftGoalMl)
        ?.takeIf { it in MIN_GOAL..MAX_GOAL }
    val goalText = when {
        !manualGoal && suggestion != null -> units.volumeInput(suggestion, locale)
        units != goalUnits && draftGoalMl != null -> units.volumeInput(draftGoalMl, locale)
        else -> goal
    }
    val glassMl = glass?.let(::parseMeasurement)?.let((glassInputUnits ?: HydrationUnits.METRIC)::exactVolumeInMl)
    val customGlassMl = glassMl?.takeIf(::isValidGlassMl)
    val glassText = when {
        glass == null -> units.volumeInput(units.defaultGlassMl, locale)
        glassInputUnits == units || glassMl == null -> glass.orEmpty()
        else -> units.volumeInput(glassMl, locale)
    }
    val validSchedule = Math.floorMod(sleep - wake, 1440) >= 120

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (initial == null) {
            Text(stringResource(R.string.onboarding_title), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.onboarding_subtitle), color = Muted)
        }
        WaterCard {
            SectionTitle(stringResource(R.string.units_title))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HydrationUnits.entries.forEach { choice ->
                    FilterChip(
                        selected = units == choice,
                        onClick = { units = choice },
                        label = {
                            Text(stringResource(if (choice.isMetric) R.string.units_metric else R.string.units_imperial))
                        }
                    )
                }
            }
        }
        WaterCard {
            SectionTitle(stringResource(R.string.goal_suggestion_title))
            Text(stringResource(R.string.goal_suggestion_subtitle), color = Muted)
            Text(stringResource(R.string.sex_label), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProfileSex.entries.forEach { choice ->
                    FilterChip(
                        selected = sex == choice,
                        onClick = { sex = choice },
                        label = { Text(stringResource(choice.labelRes())) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = weightText,
                    onValueChange = {
                        weight = it.take(10)
                        weightUnits = units
                    },
                    modifier = Modifier.weight(1f),
                    label = { Text(stringResource(if (units.isMetric) R.string.weight_label else R.string.weight_lb_label)) },
                    singleLine = true,
                    isError = submitted && weight.isNotBlank() && validWeight == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    value = age,
                    onValueChange = { age = it.filter(Char::isDigit).take(3) },
                    modifier = Modifier.weight(1f),
                    label = { Text(stringResource(R.string.age_label)) },
                    singleLine = true,
                    isError = submitted && age.isNotBlank() && validAge == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
            if (submitted && (weight.isNotBlank() && validWeight == null || age.isNotBlank() && validAge == null)) {
                val weightUnit = stringResource(if (units.isMetric) R.string.kg_unit else R.string.lb_unit)
                Text(
                    stringResource(
                        R.string.profile_validation_error,
                        units.weightInput(MIN_WEIGHT_KG, locale),
                        units.weightInput(MAX_WEIGHT_KG, locale),
                        weightUnit
                    ),
                    color = MaterialTheme.colorScheme.error
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.physical_work_label), modifier = Modifier.weight(1f))
                FilterChip(selected = !physical, onClick = { physical = false }, label = { Text(stringResource(R.string.no)) })
                FilterChip(selected = physical, onClick = { physical = true }, label = { Text(stringResource(R.string.yes)) })
            }
        }
        WaterCard {
            SectionTitle(stringResource(R.string.daily_goal_label))
            OutlinedTextField(
                value = goalText,
                onValueChange = {
                    manualGoal = true
                    goal = it.take(10)
                    goalUnits = units
                },
                modifier = Modifier.fillMaxWidth(),
                label = {
                    Text(stringResource(if (units.isMetric) R.string.water_amount_label else R.string.water_imperial_label))
                },
                singleLine = true,
                isError = submitted && goalMl == null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (units.isMetric) KeyboardType.Number else KeyboardType.Decimal
                ),
                supportingText = {
                    Text(stringResource(R.string.goal_range_hint, units.volume(resources, MIN_GOAL), units.volume(resources, MAX_GOAL)))
                }
            )
            if (suggestion != null) {
                TextButton(onClick = {
                    manualGoal = false
                    goal = suggestion.toString()
                    goalUnits = HydrationUnits.METRIC
                }) {
                    Text(stringResource(R.string.use_suggestion, units.volume(resources, suggestion)))
                }
                Text(stringResource(R.string.suggestion_disclaimer), color = Muted)
            }
        }
        WaterCard {
            SectionTitle(stringResource(R.string.glass_size_title))
            OutlinedTextField(
                value = glassText,
                onValueChange = {
                    glass = it.take(10)
                    glassInputUnits = units
                },
                modifier = Modifier.fillMaxWidth(),
                label = {
                    Text(stringResource(if (units.isMetric) R.string.water_amount_label else R.string.water_imperial_label))
                },
                singleLine = true,
                isError = submitted && glass != null && customGlassMl == null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (units.isMetric) KeyboardType.Number else KeyboardType.Decimal
                ),
                supportingText = {
                    if (submitted && glass != null && customGlassMl == null) {
                        Text(
                            stringResource(
                                R.string.goal_range_hint,
                                units.volume(resources, 1),
                                units.volume(resources, MAX_GOAL)
                            )
                        )
                    }
                }
            )
            if (glass != null) {
                TextButton(onClick = { glass = null }) {
                    Text(stringResource(R.string.reset_glass_size))
                }
            }
        }
        WaterCard {
            SectionTitle(stringResource(R.string.active_hours_label))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TimeButton(stringResource(R.string.wake_up_label), wake, Modifier.weight(1f)) { wake = it }
                TimeButton(stringResource(R.string.bedtime_label), sleep, Modifier.weight(1f)) { sleep = it }
            }
            if (submitted && !validSchedule) {
                Text(stringResource(R.string.schedule_validation_error), color = MaterialTheme.colorScheme.error)
            } else if (sleep < wake) {
                Text(stringResource(R.string.bedtime_next_day_note), color = Muted)
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.reminders_label), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.reminders_subtitle), color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
            if (enabled && !canNotify && initial != null) {
                TextButton(onClick = onAllowNotifications) { Text(stringResource(R.string.allow_notifications)) }
            }
        }
        Button(
            onClick = {
                submitted = true
                if (goalMl != null && validSchedule && (weight.isBlank() || validWeight != null) &&
                    (age.isBlank() || validAge != null) && (glass == null || customGlassMl != null)
                ) {
                    onSave(
                        HydrationSettings(
                            sex = sex,
                            weight = validWeight?.toString().orEmpty(),
                            age = age,
                            physicalWork = physical,
                            goalMl = goalMl,
                            wakeMinute = wake,
                            sleepMinute = sleep,
                            reminders = enabled,
                            units = units,
                            customGlassMl = customGlassMl
                        )
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
            Text(stringResource(if (initial == null) R.string.save_and_start else R.string.save_settings))
        }
    }
}

@StringRes
private fun ProfileSex.labelRes(): Int = when (this) {
    ProfileSex.FEMALE -> R.string.sex_female
    ProfileSex.MALE -> R.string.sex_male
    ProfileSex.UNSPECIFIED -> R.string.sex_unspecified
}

@Composable
private fun TimeButton(label: String, minute: Int, modifier: Modifier, onChange: (Int) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(
        modifier = modifier.heightIn(min = 58.dp),
        onClick = {
            TimePickerDialog(
                context,
                { _, hour, minuteOfHour -> onChange(hour * 60 + minuteOfHour) },
                minute / 60,
                minute % 60,
                true
            ).show()
        }
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(minuteLabel(minute), style = MaterialTheme.typography.titleMedium)
        }
    }
}
