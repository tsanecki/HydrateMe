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
import androidx.compose.ui.platform.LocalContext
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
    var weight by rememberSaveable { mutableStateOf(defaults.weight) }
    var age by rememberSaveable { mutableStateOf(defaults.age) }
    var physical by rememberSaveable { mutableStateOf(defaults.physicalWork) }
    var goal by rememberSaveable { mutableStateOf(defaults.goalMl.toString()) }
    var manualGoal by rememberSaveable { mutableStateOf(initial != null) }
    var wake by rememberSaveable { mutableIntStateOf(defaults.wakeMinute) }
    var sleep by rememberSaveable { mutableIntStateOf(defaults.sleepMinute) }
    var enabled by rememberSaveable { mutableStateOf(defaults.reminders) }
    var submitted by rememberSaveable { mutableStateOf(false) }

    val validWeight = weight.replace(',', '.').toDoubleOrNull()?.takeIf { it in 30.0..300.0 }
    val validAge = age.toIntOrNull()?.takeIf { it in 18..120 }
    val suggestion = if (validWeight != null && validAge != null) {
        suggestedGoal(sex, validWeight, validAge, physical)
    } else null
    val goalText = if (manualGoal) goal else suggestion?.toString() ?: goal
    val goalMl = goalText.toIntOrNull()?.takeIf { it in MIN_GOAL..MAX_GOAL }
    val validSchedule = Math.floorMod(sleep - wake, 1440) >= 120

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (initial == null) {
            Text("Twój rytm picia wody", style = MaterialTheme.typography.headlineMedium)
            Text("Ustaw cel i godziny, w których chcesz dostawać przypomnienia.", color = Muted)
        }
        WaterCard {
            SectionTitle("Podpowiedź celu")
            Text("Opcjonalny profil dla osób dorosłych.", color = Muted)
            Text("Płeć", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProfileSex.entries.forEach { choice ->
                    FilterChip(
                        selected = sex == choice,
                        onClick = { sex = choice },
                        label = { Text(choice.label) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = weight,
                    onValueChange = { weight = it.take(6) },
                    modifier = Modifier.weight(1f),
                    label = { Text("Waga (kg)") },
                    singleLine = true,
                    isError = submitted && weight.isNotBlank() && validWeight == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    value = age,
                    onValueChange = { age = it.filter(Char::isDigit).take(3) },
                    modifier = Modifier.weight(1f),
                    label = { Text("Wiek") },
                    singleLine = true,
                    isError = submitted && age.isNotBlank() && validAge == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
            if (submitted && (weight.isNotBlank() && validWeight == null || age.isNotBlank() && validAge == null)) {
                Text("Wpisz wagę od 30 do 300 kg i wiek od 18 do 120 lat lub pomiń te pola.", color = MaterialTheme.colorScheme.error)
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Praca fizyczna", modifier = Modifier.weight(1f))
                FilterChip(selected = !physical, onClick = { physical = false }, label = { Text("Nie") })
                FilterChip(selected = physical, onClick = { physical = true }, label = { Text("Tak") })
            }
        }
        WaterCard {
            SectionTitle("Dzienny cel")
            OutlinedTextField(
                value = goalText,
                onValueChange = {
                    manualGoal = true
                    goal = it.filter(Char::isDigit).take(4)
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Ilość wody (ml)") },
                singleLine = true,
                isError = submitted && goalMl == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                supportingText = { Text("Od $MIN_GOAL do $MAX_GOAL ml") }
            )
            if (suggestion != null) {
                TextButton(onClick = {
                    manualGoal = false
                    goal = suggestion.toString()
                }) {
                    Text("Użyj podpowiedzi · $suggestion ml")
                }
                Text("To szacunkowy cel do samodzielnej korekty.", color = Muted)
            }
        }
        WaterCard {
            SectionTitle("Godziny aktywności")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TimeButton("Pobudka", wake, Modifier.weight(1f)) { wake = it }
                TimeButton("Sen", sleep, Modifier.weight(1f)) { sleep = it }
            }
            if (submitted && !validSchedule) {
                Text("Między pobudką a snem ustaw co najmniej 2 godziny.", color = MaterialTheme.colorScheme.error)
            } else if (sleep < wake) {
                Text("Godzina snu przypada następnego dnia.", color = Muted)
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Przypomnienia", style = MaterialTheme.typography.titleSmall)
                    Text("Powiadomienia w godzinach aktywności", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
            if (enabled && !canNotify && initial != null) {
                TextButton(onClick = onAllowNotifications) { Text("Zezwól na powiadomienia") }
            }
        }
        Button(
            onClick = {
                submitted = true
                if (goalMl != null && validSchedule && (weight.isBlank() || validWeight != null) &&
                    (age.isBlank() || validAge != null)
                ) {
                    onSave(HydrationSettings(sex, weight, age, physical, goalMl, wake, sleep, enabled))
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
            Text(if (initial == null) "Zapisz i zacznij" else "Zapisz ustawienia")
        }
    }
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
