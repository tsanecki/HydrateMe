package se.napisz.hydrateme

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import se.napisz.hydrateme.ui.theme.HydrateMeTheme
import java.time.LocalDate
import java.time.ZonedDateTime

class MainActivity : ComponentActivity() {
    private lateinit var store: HydrationStore
    private lateinit var reminders: HydrationReminders
    private lateinit var permissionState: SharedPreferences
    private var dashboard by mutableStateOf<DashboardState?>(null)
    private val onHydrationChange = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        refresh()
    }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted || !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                permissionState.edit().putBoolean("notification_requested", true).apply()
            }
            reminders.sync()
            refresh()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        store = HydrationStore(this)
        reminders = HydrationReminders(this)
        permissionState = getSharedPreferences("permission_state", MODE_PRIVATE)
        reminders.createChannel()
        refresh()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    refresh()
                    delay(30_000)
                }
            }
        }
        setContent {
            HydrateMeTheme(darkTheme = false, dynamicColor = false) {
                val state = dashboard
                if (state != null) {
                    HydrationApp(state, ::saveSettings, ::recordWater, ::undoWater, ::allowNotifications, ::allowExactAlarms)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        store.preferences.registerOnSharedPreferenceChangeListener(onHydrationChange)
    }

    override fun onResume() {
        super.onResume()
        reminders.sync(rearm = true)
        refresh()
    }

    override fun onStop() {
        store.preferences.unregisterOnSharedPreferenceChangeListener(onHydrationChange)
        super.onStop()
    }

    private fun saveSettings(settings: HydrationSettings) {
        val firstRun = store.settings() == null
        store.save(settings, settings.dayAt(ZonedDateTime.now()))
        reminders.sync(reset = true)
        refresh()
        if (firstRun && settings.reminders && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun recordWater(ml: Double): LocalDate {
        val now = ZonedDateTime.now()
        val settings = checkNotNull(store.settings())
        val day = settings.dayAt(now)
        store.add(day, ml, settings.goalMl)
        reminders.sync(consumedWater = true)
        refresh()
        return day
    }

    private fun undoWater(day: LocalDate, ml: Double) {
        val storedDay = store.day(day) ?: return
        store.add(day, -ml, storedDay.goalMl)
        reminders.sync(reset = true)
        refresh()
    }

    private fun allowNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            (!permissionState.getBoolean("notification_requested", false) ||
                shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val manager = getSystemService(NotificationManager::class.java)
            val systemSettings = if (manager.areNotificationsEnabled()) {
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, reminders.channelId)
            } else {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            }
            startActivity(systemSettings.putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }
    }

    private fun allowExactAlarms() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !reminders.canSchedulePrecisely()) {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", packageName, null)))
        }
    }

    private fun refresh() {
        val now = ZonedDateTime.now()
        dashboard = DashboardState(store.settings(), store.history(), now, reminders.canNotify(), reminders.next(now), reminders.canSchedulePrecisely())
    }
}

internal data class DashboardState(
    val settings: HydrationSettings?,
    val history: HydrationHistory,
    val now: ZonedDateTime,
    val canNotify: Boolean,
    val next: DrinkSlot?,
    val canSchedulePrecisely: Boolean = true
)
