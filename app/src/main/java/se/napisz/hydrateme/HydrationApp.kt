package se.napisz.hydrateme

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

internal val Ink = Color(0xFF142A4B)
internal val Muted = Color(0xFF46617E)
internal val Ocean = Color(0xFF1757C4)
private val Sky = Color(0xFFECF7FF)
private val Wave = Color(0xFFCAE8FC)
private val CardBorder = Color(0xFFD8E9F8)
private val CardShape = RoundedCornerShape(24.dp)
private val polish = Locale.forLanguageTag("pl-PL")
private val dateFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM", polish)
private val clockFormat = DateTimeFormatter.ofPattern("HH:mm")

private enum class WaterTab(val label: String, val glyph: Glyph) {
    TODAY("Dziś", Glyph.HOME),
    STATS("Statystyki", Glyph.CHART),
    AWARDS("Osiągnięcia", Glyph.TROPHY),
    HABITS("Nawyki", Glyph.CLOCK)
}

@Composable
internal fun HydrationApp(
    state: DashboardState,
    onSave: (HydrationSettings) -> Unit,
    onRecord: (Int) -> LocalDate,
    onUndo: (LocalDate, Int) -> Unit,
    onAllowNotifications: () -> Unit
) {
    var tab by rememberSaveable { mutableStateOf(WaterTab.TODAY) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val settings = state.settings
    val inSettings = settings == null || editing
    val record: (Int) -> Unit = { ml ->
        val date = onRecord(ml)
        snackbar.currentSnackbarData?.dismiss()
        scope.launch {
            if (snackbar.showSnackbar("Zapisano $ml ml", "Cofnij") == SnackbarResult.ActionPerformed) {
                onUndo(date, ml)
            }
        }
    }

    BackHandler(enabled = editing || tab != WaterTab.TODAY) {
        if (editing) editing = false else tab = WaterTab.TODAY
    }

    Scaffold(
        containerColor = Sky,
        contentColor = Ink,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (!inSettings) {
                NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
                    WaterTab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = item == tab,
                            onClick = { tab = item },
                            icon = { WaterGlyph(item.glyph) },
                            label = { Text(item.label, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Ocean,
                                selectedTextColor = Ocean,
                                indicatorColor = Wave,
                                unselectedIconColor = Muted,
                                unselectedTextColor = Muted
                            )
                        )
                    }
                }
            }
        }
    ) { insets ->
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0xFFDDF2FF), Sky, Color(0xFFF6FBFF)))
            ).padding(insets).imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            key(inSettings, tab) {
                Column(
                    Modifier.widthIn(max = 540.dp).fillMaxWidth()
                        .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (inSettings) {
                        Header(
                            title = if (settings == null) "Hydrate Me" else "Ustawienia",
                            back = if (editing) ({ editing = false }) else null
                        )
                        HydrationSettingsForm(settings, state.canNotify, {
                            onSave(it)
                            editing = false
                        }, onAllowNotifications)
                    } else {
                        val day = settings.dayAt(state.now)
                        Header(
                            title = if (tab == WaterTab.TODAY) "Hydrate Me" else tab.label,
                            subtitle = if (tab == WaterTab.TODAY) day.format(dateFormat)
                                .replaceFirstChar { it.titlecase(polish) } else null,
                            onSettings = { editing = true }
                        )
                        when (tab) {
                            WaterTab.TODAY -> Today(state, settings, day, record, onAllowNotifications)
                            WaterTab.STATS -> Statistics(day, state.history)
                            WaterTab.AWARDS -> Achievements(day, state.history)
                            WaterTab.HABITS -> Habits(state, settings, day) { editing = true }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(
    title: String,
    subtitle: String? = null,
    back: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (back != null) {
            IconButton(onClick = back, modifier = Modifier.semantics { contentDescription = "Wróć" }) {
                WaterGlyph(Glyph.BACK, tint = Ink)
            }
        } else if (title == "Hydrate Me") {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(Ocean),
                contentAlignment = Alignment.Center
            ) {
                WaterGlyph(Glyph.DROP, tint = Color.White)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
        if (onSettings != null) {
            IconButton(
                onClick = onSettings,
                modifier = Modifier.background(Color.White.copy(alpha = 0.75f), CircleShape)
                    .semantics { contentDescription = "Ustawienia" }
            ) {
                WaterGlyph(Glyph.SETTINGS, tint = Ink)
            }
        }
    }
}

@Composable
private fun Today(
    state: DashboardState,
    settings: HydrationSettings,
    day: LocalDate,
    onRecord: (Int) -> Unit,
    onAllowNotifications: () -> Unit
) {
    val total = state.history.days[day]?.ml ?: 0
    val remaining = (settings.goalMl - total).coerceAtLeast(0)
    val ratio = total.toFloat() / settings.goalMl

    Box(
        Modifier.fillMaxWidth().heightIn(min = 192.dp).clip(CardShape).background(Wave)
    ) {
        Image(
            painterResource(R.drawable.hydration_hero),
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(
                    0f to Color(0xFFE0F4FF),
                    0.36f to Color(0xFFE0F4FF).copy(alpha = 0.9f),
                    0.65f to Color.Transparent
                )
            )
        )
        Column(
            Modifier.align(Alignment.CenterStart).fillMaxWidth(0.52f).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text(
                if (remaining > 0) "Czas na łyk wody!" else "Cel osiągnięty!",
                fontSize = 25.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                if (remaining > 0) "Mała przerwa, kilka łyków." else "Dobra robota!",
                style = MaterialTheme.typography.bodyMedium,
                color = Ink
            )
        }
    }

    WaterCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Dzisiejszy cel", Modifier.weight(1f))
            Text(liters(settings.goalMl), color = Ocean, fontWeight = FontWeight.Bold)
        }
        Text(liters(total), color = Ocean, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
        LinearProgressIndicator(
            progress = { ratio.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(12.dp).clip(CircleShape),
            color = Ocean,
            trackColor = Wave
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(if (remaining > 0) "Pozostało $remaining ml" else "Plan na dziś zrealizowany", color = Muted)
            Text("${(ratio * 100).roundToInt()}%", color = Ocean, fontWeight = FontWeight.Bold)
        }
    }

    Button(
        onClick = { onRecord(250) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
    ) {
        WaterGlyph(Glyph.DROP, modifier = Modifier.size(20.dp))
        Text("Wypiłem/am wodę · 250 ml", Modifier.padding(start = 8.dp), fontWeight = FontWeight.SemiBold)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(250, 500, 750).forEach { amount ->
            OutlinedButton(
                onClick = { onRecord(amount) },
                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
            ) {
                Text("+$amount ml", textAlign = TextAlign.Center)
            }
        }
    }

    WaterCard {
        val next = state.next
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            WaterGlyph(Glyph.CLOCK, tint = Ocean)
            SectionTitle("Następna przerwa")
        }
        when {
            !settings.reminders -> Text("Przypomnienia są wyłączone.", color = Muted)
            !state.canNotify -> TextButton(onClick = onAllowNotifications) { Text("Zezwól na powiadomienia") }
            next != null -> {
                val local = next.at.atZone(state.now.zone)
                val relative = when (local.toLocalDate()) {
                    state.now.toLocalDate() -> "Dziś"
                    state.now.toLocalDate().plusDays(1) -> "Jutro"
                    else -> local.toLocalDate().format(dateFormat)
                }
                val nextAmount = next.amount(settings.goalMl, state.history.days[next.day]?.ml ?: 0)
                val time = if (next.at <= state.now.toInstant()) "Wkrótce" else "$relative o ${local.format(clockFormat)}"
                Text("$time · $nextAmount ml", color = Muted)
            }
        }
    }
}

@Composable
private fun Statistics(day: LocalDate, history: HydrationHistory) {
    val week = history.recent(day, 7)
    val fortnight = history.recent(day, 14)
    val totals = fortnight.map { history.days[it]?.ml ?: 0 }
    val average = if (totals.isEmpty()) 0 else totals.average().roundToInt()
    val reached = fortnight.count { history.days[it]?.reached == true }
    WaterCard {
        SectionTitle("Ostatnie 7 dni")
        val scale = week.maxOfOrNull { maxOf(history.days[it]?.ml ?: 0, history.days[it]?.goalMl ?: 0) }
            ?.coerceAtLeast(1) ?: 1
        val shortDate = DateTimeFormatter.ofPattern("dd.MM")
        val allDays = (6 downTo 0).map { day.minusDays(it.toLong()) }
        val values = allDays.map { history.days[it]?.takeIf { _ -> it in week }?.ml ?: 0 }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            allDays.zip(values).forEach { (date, value) ->
                Column(
                    Modifier.weight(1f).semantics(mergeDescendants = true) {
                        contentDescription = "${date.format(dateFormat)}: $value ml"
                    },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(108.dp).clip(RoundedCornerShape(8.dp)).background(Sky),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            Modifier.fillMaxWidth().fillMaxHeight((value.toFloat() / scale).coerceIn(0f, 1f))
                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)).background(Ocean)
                        )
                    }
                    Text(date.format(shortDate), color = Muted, fontSize = 10.sp, maxLines = 1)
                }
            }
        }
    }
    WaterCard {
        SectionTitle("Podsumowanie ostatnich 14 dni")
        Metric("Średnio dziennie", liters(average))
        HorizontalDivider(color = CardBorder)
        Metric("Dni z osiągniętym celem", "$reached / ${fortnight.size}")
    }
}

@Composable
private fun Achievements(day: LocalDate, history: HydrationHistory) {
    val current = history.currentStreak(day)
    val longest = history.longestStreak(day)
    WaterCard {
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFFFFE7B2)),
            contentAlignment = Alignment.Center
        ) {
            WaterGlyph(Glyph.TROPHY, Modifier.size(30.dp), Color(0xFF785107))
        }
        Text("Twoja seria", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        Text(dayCount(current), color = Ocean, style = MaterialTheme.typography.headlineMedium)
        Text("Najdłuższa seria · ${dayCount(longest)}", color = Muted)
    }
    WaterCard {
        SectionTitle("Odznaki")
        listOf(1 to "Pierwszy cel", 3 to "Trzy dni z rzędu", 7 to "Tydzień z wodą", 30 to "Mistrz nawodnienia")
            .forEach { (target, title) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WaterGlyph(Glyph.TROPHY, tint = if (longest >= target) Ocean else Muted)
                    Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Text(if (longest >= target) "Zdobyta" else "$longest / $target", color = Muted)
                }
            }
    }
}

@Composable
private fun Habits(state: DashboardState, settings: HydrationSettings, day: LocalDate, onSettings: () -> Unit) {
    WaterCard {
        SectionTitle("Harmonogram picia")
        Metric("Godziny aktywności", "${minuteLabel(settings.wakeMinute)} – ${minuteLabel(settings.sleepMinute)}")
        Metric("Dzienny cel", liters(settings.goalMl))
        Metric("Przypomnienia", if (settings.reminders && state.canNotify) "Włączone" else "Wyłączone")
        TextButton(onClick = onSettings) { Text("Edytuj harmonogram") }
    }
    WaterCard {
        SectionTitle("Plan na dziś")
        val slots = settings.plan(day, state.now.zone)
        var plannedTotal = 0
        slots.forEachIndexed { index, slot ->
            val start = slot.at.atZone(state.now.zone)
            val label = start.format(clockFormat) + if (start.toLocalDate() != day) " (+1 dzień)" else ""
            val amount = slot.amount(settings.goalMl, plannedTotal)
            plannedTotal += amount
            Metric(label, "$amount ml")
            if (index < slots.lastIndex) HorizontalDivider(color = CardBorder)
        }
        Text("W powiadomieniu porcja uwzględnia to, ile wody zostało do celu.", color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun WaterCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, CardBorder, CardShape),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = Color.White, contentColor = Ink)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            content()
        }
    }
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Ink)
}

@Composable
private fun Metric(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), color = Muted)
        Text(value, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
    }
}

private fun liters(ml: Int): String = String.format(polish, "%,.2f", ml / 1000.0)
    .trimEnd('0').trimEnd(',') + " l"

private fun dayCount(days: Int): String = if (days == 1) "1 dzień" else "$days dni"

private enum class Glyph(val path: String) {
    DROP("M12 1C10 5 4 10.5 4 15a8 8 0 0 0 16 0c0-4.5-6-10-8-14Z"),
    HOME("M12 3 2 12h3v9h5v-6h4v6h5v-9h3Z"),
    CHART("M3 13h4v8H3ZM10 3h4v18h-4ZM17 8h4v13h-4Z"),
    TROPHY("M19 5V2H5v3H2v3c0 3 2 5 5 5.8a7 7 0 0 0 4 2.1V20H7v2h10v-2h-4v-4.1a7 7 0 0 0 4-2.1c3-.8 5-2.8 5-5.8V5ZM4 8V7h1v2c0 .7.1 1.4.3 2C4.5 10.4 4 9.3 4 8Zm16 0c0 1.3-.5 2.4-1.3 3 .2-.6.3-1.3.3-2V7h1Z"),
    CLOCK("M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20Zm0 2a8 8 0 1 1 0 16 8 8 0 0 1 0-16Zm-1 2v7l5 3 1-1.7-4-2.3V6Z"),
    BACK("m20 11-12.2 0 5.6-5.6L12 4l-8 8 8 8 1.4-1.4L7.8 13H20Z"),
    SETTINGS("M19.4 13a8 8 0 0 0 0-2l2-1.6-2-3.4-2.4 1a7 7 0 0 0-1.7-1L15 3H9l-.3 3a7 7 0 0 0-1.7 1L4.6 6l-2 3.4 2 1.6a8 8 0 0 0 0 2l-2 1.6 2 3.4 2.4-1a7 7 0 0 0 1.7 1l.3 3h6l.3-3a7 7 0 0 0 1.7-1l2.4 1 2-3.4ZM12 8a4 4 0 1 1 0 8 4 4 0 0 1 0-8Z")
}

@Composable
private fun WaterGlyph(glyph: Glyph, modifier: Modifier = Modifier.size(24.dp), tint: Color = LocalContentColor.current) {
    val path = remember(glyph) { PathParser().parsePathString(glyph.path).toPath() }
    Canvas(modifier) {
        scale(size.width / 24f, size.height / 24f, Offset.Zero) { drawPath(path, tint) }
    }
}
