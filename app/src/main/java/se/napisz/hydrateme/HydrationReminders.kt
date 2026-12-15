package se.napisz.hydrateme

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.UUID

internal class HydrationReminders(private val context: Context) {
    private val store = HydrationStore(context)
    private val state = context.getSharedPreferences("reminder_schedule", Context.MODE_PRIVATE)
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)

    val channelId: String
        get() = notifications.getNotificationChannel(CHANNEL_ID)?.id ?: LEGACY_CHANNEL_ID

    fun createChannel() {
        val channelName = context.getString(R.string.notification_channel_name)
        val existing = notifications.getNotificationChannel(CHANNEL_ID)
        if (existing != null) {
            if (existing.name != channelName) {
                existing.name = channelName
                notifications.createNotificationChannel(existing)
            }
            return
        }

        // Android fixes the sound on channel creation. Keep an explicitly chosen sound in place.
        val legacy = notifications.getNotificationChannel(LEGACY_CHANNEL_ID)
        if (legacy != null) {
            val userChoseSound = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                legacy.hasUserSetSound()
            } else {
                legacy.sound != Settings.System.DEFAULT_NOTIFICATION_URI
            }
            if (userChoseSound) return
        }

        val channel = NotificationChannel(
            CHANNEL_ID,
            channelName,
            legacy?.importance ?: NotificationManager.IMPORTANCE_HIGH
        )
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        if (legacy != null) {
            channel.setShowBadge(legacy.canShowBadge())
            channel.lightColor = legacy.lightColor
            channel.enableLights(legacy.shouldShowLights())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                channel.vibrationEffect = legacy.vibrationEffect
            } else {
                channel.vibrationPattern = legacy.vibrationPattern
            }
            channel.enableVibration(legacy.shouldVibrate())
        }

        val sound = Uri.Builder()
            .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
            .authority(context.packageName)
            .appendPath("raw")
            .appendPath(context.resources.getResourceEntryName(R.raw.water_pour))
            .build()
        channel.setSound(sound, attributes)

        notifications.createNotificationChannel(channel)
        if (legacy != null) notifications.deleteNotificationChannel(LEGACY_CHANNEL_ID)
    }

    fun canNotify(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        return notifications.areNotificationsEnabled() &&
            notifications.getNotificationChannel(channelId)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun canSchedulePrecisely(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    fun next(now: ZonedDateTime = ZonedDateTime.now()): DrinkSlot? {
        val settings = store.settings()?.takeIf { it.reminders && canNotify() } ?: return null
        return pendingSlot(now, settings) ?: nextRegular(now, settings)
    }

    fun sync(reset: Boolean = false, consumedWater: Boolean = false, rearm: Boolean = false) {
        val now = ZonedDateTime.now()
        val settings = store.settings()
        if (reset || consumedWater) dismiss()
        if (settings == null || !settings.reminders || !canNotify()) {
            dismiss()
            replaceAlarm(null)
            return
        }

        val pending = if (reset) null else pendingSlot(now, settings, skipSnoozed = consumedWater)
        if (!rearm && pending != null &&
            PendingIntent.getBroadcast(context, 0, alarmIntent(), PendingIntent.FLAG_NO_CREATE or IMMUTABLE) != null
        ) return

        replaceAlarm(pending ?: nextRegular(now, settings))
    }

    fun onAlarm(token: String?) {
        if (token == null || token != state.getString("alarm_token", null)) return
        val slot = readSlot("scheduled") ?: return
        val now = ZonedDateTime.now()
        val settings = store.settings()?.takeIf { it.reminders && canNotify() }
        if (settings == null) {
            sync(reset = true)
            return
        }
        if (now.toInstant() < slot.at) {
            replaceAlarm(slot)
            return
        }
        replaceAlarm(nextRegular(now, settings))
        val current = settings.slotForDelivery(slot, now) ?: return
        if (isRelevant(current, now, settings)) {
            val total = store.day(current.day)?.ml ?: 0.0
            show(current, current.amount(settings.goalMl, total), now.toInstant(), settings.units)
        }
    }

    fun onAction(action: String?, token: String?) {
        if (token == null || token != state.getString("visible_token", null)) return
        val slot = readSlot("visible") ?: return
        val amount = state.getInt("visible_amount", 0)
        dismiss()

        val settings = store.settings()?.takeIf { it.reminders } ?: return
        val now = ZonedDateTime.now()
        if (!isRelevant(slot, now, settings)) return

        when (action) {
            ACTION_DRINK -> {
                val remaining = settings.goalMl - (store.day(slot.day)?.ml ?: 0.0)
                if (amount > 0) store.add(slot.day, minOf(amount.toDouble(), remaining), settings.goalMl)
                sync(consumedWater = true)
            }
            ACTION_SNOOZE -> {
                val later = now.toInstant().plusSeconds(SNOOZE_SECONDS)
                if (later < slot.expiresAt && canNotify()) {
                    replaceAlarm(slot.copy(at = later, snoozed = true))
                }
            }
        }
    }

    private fun pendingSlot(
        now: ZonedDateTime,
        settings: HydrationSettings,
        skipSnoozed: Boolean = false
    ): DrinkSlot? {
        val saved = readSlot("scheduled") ?: return null
        if (skipSnoozed && saved.snoozed) return null
        val slot = if (now.toInstant() < saved.at) saved else settings.slotForDelivery(saved, now)
        return slot?.takeIf { isRelevant(it, now, settings) }
    }

    private fun nextRegular(now: ZonedDateTime, settings: HydrationSettings): DrinkSlot? {
        val today = now.toLocalDate()
        return (-1L..1L).asSequence()
            .map(today::plusDays)
            .filter { (store.day(it)?.ml ?: 0.0) < settings.goalMl }
            .flatMap { settings.plan(it, now.zone).asSequence() }
            .filter { it.at > now.toInstant() }
            .minByOrNull { it.at }
    }

    private fun isRelevant(slot: DrinkSlot, now: ZonedDateTime, settings: HydrationSettings): Boolean =
        now.toInstant() < slot.expiresAt && (store.day(slot.day)?.ml ?: 0.0) < settings.goalMl

    private fun alarmIntent() = Intent(context, ReminderReceiver::class.java).setAction(ACTION_ALARM)

    private fun replaceAlarm(slot: DrinkSlot?) {
        val intent = alarmIntent()
        if (slot == null) {
            PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_NO_CREATE or IMMUTABLE)
                ?.let {
                    alarms.cancel(it)
                    it.cancel()
                }
            state.edit().remove("alarm_token").remove("scheduled").apply()
            return
        }
        val token = UUID.randomUUID().toString()
        val pending = PendingIntent.getBroadcast(
            context, 0, intent.putExtra("token", token), PendingIntent.FLAG_UPDATE_CURRENT or IMMUTABLE
        )
        state.edit().putString("alarm_token", token).putString("scheduled", encode(slot)).apply()
        val triggerAt = slot.at.toEpochMilli()
        if (canSchedulePrecisely()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                return
            } catch (_: SecurityException) {
                // Permission may have changed; fall back to an inexact alarm.
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
    }

    @SuppressLint("MissingPermission")
    private fun show(slot: DrinkSlot, amount: Int, now: Instant, units: HydrationUnits) {
        if (!canNotify() || amount <= 0) return
        val displayedAmount = units.volume(context.resources, amount)
        val token = UUID.randomUUID().toString()
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_water_drop)
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(context.getString(R.string.notification_body, displayedAmount))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setTimeoutAfter(slot.expiresAt.toEpochMilli() - now.toEpochMilli())
            .addAction(
                R.drawable.ic_water_drop,
                context.getString(R.string.notification_action_log, displayedAmount),
                actionIntent(ACTION_DRINK, token)
            )
        if (now.plusSeconds(SNOOZE_SECONDS) < slot.expiresAt) {
            notification.addAction(0, context.getString(R.string.notification_action_snooze), actionIntent(ACTION_SNOOZE, token))
        }
        try {
            state.edit().putString("visible_token", token).putString("visible", encode(slot))
                .putInt("visible_amount", amount).apply()
            notifications.notify(NOTIFICATION_ID, notification.build())
        } catch (_: SecurityException) {
            dismiss()
        }
    }

    private fun actionIntent(action: String, token: String): PendingIntent =
        PendingIntent.getBroadcast(
            context, 0, Intent(context, ReminderReceiver::class.java).setAction(action)
                .setData(Uri.fromParts("hydrate", token, null)),
            IMMUTABLE or PendingIntent.FLAG_ONE_SHOT
        )

    private fun dismiss() {
        state.edit().remove("visible_token").remove("visible").remove("visible_amount").apply()
        notifications.cancel(NOTIFICATION_ID)
    }

    private fun encode(slot: DrinkSlot) =
        "${slot.day.toEpochDay()},${slot.at.toEpochMilli()},${slot.expiresAt.toEpochMilli()},${slot.remainingSlots},${slot.snoozed}"

    private fun readSlot(key: String): DrinkSlot? {
        val values = state.getString(key, null)?.split(',') ?: return null
        if (values.size != 5) return null
        return DrinkSlot(
            LocalDate.ofEpochDay(values[0].toLong()),
            Instant.ofEpochMilli(values[1].toLong()),
            Instant.ofEpochMilli(values[2].toLong()),
            values[3].toInt(),
            values[4].toBoolean()
        )
    }

    companion object {
        private const val CHANNEL_ID = "water_reminders_pour"
        private const val LEGACY_CHANNEL_ID = "water_reminders"
        const val ACTION_ALARM = "se.napisz.hydrateme.REMINDER"
        const val ACTION_DRINK = "se.napisz.hydrateme.DRINK"
        const val ACTION_SNOOZE = "se.napisz.hydrateme.SNOOZE"
        private const val NOTIFICATION_ID = 1
        private const val IMMUTABLE = PendingIntent.FLAG_IMMUTABLE
        private const val SNOOZE_SECONDS = 15 * 60L
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminders = HydrationReminders(context)
        reminders.createChannel()
        when (intent.action) {
            HydrationReminders.ACTION_ALARM -> reminders.onAlarm(intent.getStringExtra("token"))
            HydrationReminders.ACTION_DRINK, HydrationReminders.ACTION_SNOOZE ->
                reminders.onAction(intent.action, intent.data?.schemeSpecificPart)
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                if (reminders.canSchedulePrecisely()) reminders.sync(rearm = true)
            }
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> reminders.sync(reset = true)
        }
    }
}
