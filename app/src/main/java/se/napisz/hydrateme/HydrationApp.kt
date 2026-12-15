package se.napisz.hydrateme

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.annotation.StringRes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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

private enum class WaterTab(
    @param:StringRes val labelRes: Int,
    @param:StringRes val titleRes: Int,
    val glyph: Glyph
) {
    TODAY(R.string.tab_today, R.string.app_name, Glyph.HOME),
    STATS(R.string.tab_stats, R.string.tab_stats_title, Glyph.CHART),
    AWARDS(R.string.tab_awards, R.string.tab_awards_title, Glyph.TROPHY),
    HABITS(R.string.tab_habits, R.string.tab_habits, Glyph.CLOCK)
}

@Composable
internal fun HydrationApp(
    state: DashboardState,
    onSave: (HydrationSettings) -> Unit,
    onRecord: (Double) -> LocalDate,
    onUndo: (LocalDate, Double) -> Unit,
    onAllowNotifications: () -> Unit,
    onAllowExactAlarms: () -> Unit
) {
    var tab by rememberSaveable { mutableStateOf(WaterTab.TODAY) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val configuration = LocalConfiguration.current
    val locale = remember(configuration) { activeLocale(configuration.locales[0]) }
    val datePattern = stringResource(R.string.date_pattern)
    val dateFormat = remember(datePattern, locale) { DateTimeFormatter.ofPattern(datePattern, locale) }
    val clockFormat = remember(locale) { DateTimeFormatter.ofPattern("HH:mm", locale) }
    val settings = state.settings
    val inSettings = settings == null || editing
    val record: (Double) -> Unit = { ml ->
        val date = onRecord(ml)
        snackbar.currentSnackbarData?.dismiss()
        val amount = (settings?.units ?: HydrationUnits.METRIC).volume(resources, ml)
        val message = resources.getString(R.string.snackbar_logged, amount)
        val undoLabel = resources.getString(R.string.snackbar_undo)
        scope.launch {
            if (snackbar.showSnackbar(message, undoLabel) == SnackbarResult.ActionPerformed) {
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
                            label = { Text(stringResource(item.labelRes), style = MaterialTheme.typography.labelSmall) },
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
                            title = stringResource(if (settings == null) R.string.app_name else R.string.settings_title),
                            showLogo = settings == null,
                            back = if (editing) ({ editing = false }) else null
                        )
                        HydrationSettingsForm(settings, state.canNotify, {
                            onSave(it)
                            editing = false
                        }, onAllowNotifications)
                    } else {
                        val day = settings.dayAt(state.now)
                        Header(
                            title = stringResource(tab.titleRes),
                            showLogo = tab == WaterTab.TODAY,
                            subtitle = if (tab == WaterTab.TODAY) day.format(dateFormat)
                                .replaceFirstChar { it.titlecase(locale) } else null,
                            onSettings = { editing = true }
                        )
                        when (tab) {
                            WaterTab.TODAY -> Today(state, settings, day, dateFormat, clockFormat, record, onAllowNotifications, onAllowExactAlarms)
                            WaterTab.STATS -> Statistics(day, state.history, dateFormat, locale, settings.units)
                            WaterTab.AWARDS -> Achievements(day, state.history)
                            WaterTab.HABITS -> Habits(state, settings, day, clockFormat) { editing = true }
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
    showLogo: Boolean = false,
    subtitle: String? = null,
    back: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null
) {
    val backCd = stringResource(R.string.action_back)
    val settingsCd = stringResource(R.string.action_settings)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (back != null) {
            IconButton(onClick = back, modifier = Modifier.semantics { contentDescription = backCd }) {
                WaterGlyph(Glyph.BACK, tint = Ink)
            }
        } else if (showLogo) {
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
                    .semantics { contentDescription = settingsCd }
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
    dateFormat: DateTimeFormatter,
    clockFormat: DateTimeFormatter,
    onRecord: (Double) -> Unit,
    onAllowNotifications: () -> Unit,
    onAllowExactAlarms: () -> Unit
) {
    val resources = LocalResources.current
    val units = settings.units
    val glassMl = settings.glassMl
    val total = state.history.days[day]?.ml ?: 0.0
    val remaining = (settings.goalMl - total).coerceAtLeast(0.0)
    val ratio = (total / settings.goalMl).toFloat()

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
                stringResource(if (remaining > 0) R.string.hero_title_active else R.string.hero_title_done),
                fontSize = 25.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                stringResource(if (remaining > 0) R.string.hero_subtitle_active else R.string.hero_subtitle_done),
                style = MaterialTheme.typography.bodyMedium,
                color = Ink
            )
        }
    }

    WaterCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(stringResource(R.string.today_goal_title), Modifier.weight(1f))
            Text(settings.units.volume(resources, settings.goalMl, large = true), color = Ocean, fontWeight = FontWeight.Bold)
        }
        Text(units.volume(resources, total, large = true), color = Ocean, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
        LinearProgressIndicator(
            progress = { ratio.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(12.dp).clip(CircleShape),
            color = Ocean,
            trackColor = Wave
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                if (remaining > 0) stringResource(R.string.today_remaining, units.volume(resources, remaining))
                else stringResource(R.string.today_completed),
                color = Muted
            )
            Text("${(ratio * 100).roundToInt()}%", color = Ocean, fontWeight = FontWeight.Bold)
        }
    }

    Button(
        onClick = { onRecord(glassMl) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
    ) {
        WaterGlyph(Glyph.DROP, modifier = Modifier.size(20.dp))
        val label = when (settings.sex) {
            ProfileSex.FEMALE -> R.string.log_water_button_female
            ProfileSex.MALE -> R.string.log_water_button_male
            ProfileSex.UNSPECIFIED -> R.string.log_water_button
        }
        Text(
            stringResource(label, units.volume(resources, glassMl)),
            Modifier.padding(start = 8.dp),
            fontWeight = FontWeight.SemiBold
        )
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        units.quickPortionsMl(glassMl).forEach { amount ->
            OutlinedButton(
                onClick = { onRecord(amount) },
                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
            ) {
                Text(stringResource(R.string.add_volume, units.volume(resources, amount)), textAlign = TextAlign.Center)
            }
        }
    }

    WaterCard {
        val next = state.next
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            WaterGlyph(Glyph.CLOCK, tint = Ocean)
            SectionTitle(stringResource(R.string.next_break_title))
        }
        when {
            !settings.reminders -> Text(stringResource(R.string.reminders_disabled_message), color = Muted)
            !state.canNotify -> TextButton(onClick = onAllowNotifications) {
                Text(stringResource(R.string.allow_notifications))
            }
            next != null -> {
                val local = next.at.atZone(state.now.zone)
                val relative = when (local.toLocalDate()) {
                    state.now.toLocalDate() -> stringResource(R.string.relative_today)
                    state.now.toLocalDate().plusDays(1) -> stringResource(R.string.relative_tomorrow)
                    else -> local.toLocalDate().format(dateFormat)
                }
                val nextAmount = next.amount(settings.goalMl, state.history.days[next.day]?.ml ?: 0.0)
                val time = if (next.at <= state.now.toInstant()) {
                    stringResource(R.string.time_soon)
                } else {
                    stringResource(R.string.relative_time_at, relative, local.format(clockFormat))
                }
                Text(stringResource(R.string.next_break_detail, time, units.volume(resources, nextAmount)), color = Muted)
            }
        }
        if (settings.reminders && state.canNotify && !state.canSchedulePrecisely) {
            Text(stringResource(R.string.exact_alarms_explanation), color = Muted)
            TextButton(onClick = onAllowExactAlarms) {
                Text(stringResource(R.string.allow_exact_alarms))
            }
        }
    }
}

@Composable
private fun Statistics(
    day: LocalDate,
    history: HydrationHistory,
    dateFormat: DateTimeFormatter,
    locale: Locale,
    units: HydrationUnits
) {
    val resources = LocalResources.current
    val week = history.recent(day, 7)
    val fortnight = history.recent(day, 14)
    val totals = fortnight.map { history.days[it]?.ml ?: 0.0 }
    val average = if (totals.isEmpty()) 0.0 else totals.average()
    val reached = fortnight.count { history.days[it]?.reached == true }
    val shortPattern = stringResource(R.string.short_date_pattern)
    val shortDate = remember(shortPattern, locale) { DateTimeFormatter.ofPattern(shortPattern, locale) }

    WaterCard {
        SectionTitle(stringResource(R.string.stats_last_7_days))
        val scale = week.maxOfOrNull { maxOf(history.days[it]?.ml ?: 0.0, history.days[it]?.goalMl?.toDouble() ?: 0.0) }
            ?.coerceAtLeast(1.0) ?: 1.0
        val allDays = (6 downTo 0).map { day.minusDays(it.toLong()) }
        val values = allDays.map { history.days[it]?.takeIf { _ -> it in week }?.ml ?: 0.0 }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            allDays.zip(values).forEach { (date, value) ->
                val barCd = stringResource(R.string.stats_day_bar_cd, date.format(dateFormat), units.volume(resources, value))
                Column(
                    Modifier.weight(1f).semantics(mergeDescendants = true) {
                        contentDescription = barCd
                    },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(108.dp).clip(RoundedCornerShape(8.dp)).background(Sky),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            Modifier.fillMaxWidth().fillMaxHeight((value / scale).toFloat().coerceIn(0f, 1f))
                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)).background(Ocean)
                        )
                    }
                    Text(date.format(shortDate), color = Muted, fontSize = 10.sp, maxLines = 1)
                }
            }
        }
    }
    WaterCard {
        SectionTitle(stringResource(R.string.stats_last_14_days))
        Metric(stringResource(R.string.stats_daily_average), units.volume(resources, average, large = true))
        HorizontalDivider(color = CardBorder)
        Metric(
            stringResource(R.string.stats_days_goal_reached),
            stringResource(R.string.ratio_count, reached, fortnight.size)
        )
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
        Text(stringResource(R.string.awards_your_streak), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        Text(dayCount(current), color = Ocean, style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.awards_longest_streak, dayCount(longest)), color = Muted)
    }
    WaterCard {
        SectionTitle(stringResource(R.string.awards_badges))
        listOf(
            1 to R.string.badge_first_goal,
            3 to R.string.badge_three_days,
            7 to R.string.badge_seven_days,
            30 to R.string.badge_thirty_days
        ).forEach { (target, titleRes) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WaterGlyph(Glyph.TROPHY, tint = if (longest >= target) Ocean else Muted)
                Text(stringResource(titleRes), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Text(
                    if (longest >= target) stringResource(R.string.badge_earned)
                    else stringResource(R.string.ratio_count, longest, target),
                    color = Muted
                )
            }
        }
    }
}

@Composable
private fun Habits(
    state: DashboardState,
    settings: HydrationSettings,
    day: LocalDate,
    clockFormat: DateTimeFormatter,
    onSettings: () -> Unit
) {
    val resources = LocalResources.current
    WaterCard {
        SectionTitle(stringResource(R.string.habits_schedule_title))
        Metric(
            stringResource(R.string.active_hours_label),
            stringResource(R.string.active_hours_range, minuteLabel(settings.wakeMinute), minuteLabel(settings.sleepMinute))
        )
        Metric(stringResource(R.string.daily_goal_label), settings.units.volume(resources, settings.goalMl, large = true))
        Metric(
            stringResource(R.string.reminders_label),
            stringResource(if (settings.reminders && state.canNotify) R.string.reminders_enabled else R.string.reminders_disabled)
        )
        TextButton(onClick = onSettings) { Text(stringResource(R.string.edit_schedule)) }
    }
    WaterCard {
        SectionTitle(stringResource(R.string.habits_today_plan))
        val slots = settings.plan(day, state.now.zone)
        val nextDaySuffix = stringResource(R.string.next_day_suffix)
        var plannedTotal = 0.0
        slots.forEachIndexed { index, slot ->
            val start = slot.at.atZone(state.now.zone)
            val label = start.format(clockFormat) + if (start.toLocalDate() != day) nextDaySuffix else ""
            val amount = slot.amount(settings.goalMl, plannedTotal)
            plannedTotal += amount
            Metric(label, settings.units.volume(resources, amount))
            if (index < slots.lastIndex) HorizontalDivider(color = CardBorder)
        }
        Text(stringResource(R.string.habits_portion_note), color = Muted, style = MaterialTheme.typography.bodySmall)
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

@Composable
private fun dayCount(days: Int): String = pluralStringResource(R.plurals.days_count, days, days)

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
