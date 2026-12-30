package ir.mounes.quran

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.util.Calendar









object NotificationScheduler {

    const val CHANNEL_ID = "daily_verse"
    private const val BASE_REQUEST = 3000
    private const val MAX_SLOTS = 24
    const val EXTRA_OPEN_DAILY = "open_daily"

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return am.canScheduleExactAlarms()
    }

    fun scheduleAll(context: Context, times: List<String>, enabled: Boolean) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (i in 0 until MAX_SLOTS) {
            am.cancel(slotIntent(context, i))
        }
        if (!enabled) return
        times.sorted().take(MAX_SLOTS).forEachIndexed { i, time ->
            scheduleSlot(context, time, i, am)
        }
    }

    private fun scheduleSlot(context: Context, time: String, slot: Int, am: AlarmManager) {
        val parts = time.split(":")
        if (parts.size != 2) return
        val hour = parts[0].toIntOrNull() ?: return
        val minute = parts[1].toIntOrNull() ?: return
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        val pi = slotIntent(context, slot)
        if (canScheduleExact(context)) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
            } catch (e: SecurityException) {
                
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
            }
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        }
    }

    private fun slotIntent(context: Context, slot: Int): PendingIntent {
        val intent = Intent(context, DailyVerseReceiver::class.java).apply {
            action = "ir.mounes.quran.DAILY_VERSE_$slot"
            putExtra("slot", slot)
        }
        return PendingIntent.getBroadcast(
            context, BASE_REQUEST + slot, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "آیه روز", NotificationManager.IMPORTANCE_DEFAULT)
                )
            }
        }
    }

    fun showDailyNotification(context: Context, slot: Int) {
        ensureChannel(context)
        val storage = StorageManager(context, QuranRepository(context))
        val settings = storage.loadSettings()
        if (!settings.dailyVerseEnabled) return
        val daily = DailyVerseManager(context, storage, QuranRepository(context))
        val verseId = daily.getOrCreateTodayVerse() ?: return
        val repo = QuranRepository(context)
        val verse = repo.getVersesByIds(listOf(verseId))[verseId] ?: return
        val translation = TranslationRepository(context, MushafRepository(context))
            .getTranslation(verseId, settings.translationKey) ?: verse.translation

        val openIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(EXTRA_OPEN_DAILY, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context, 4000 + slot, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val body = "${verse.arabicText}\n\n$translation\n\nسوره ${verse.surahName} • آیه ${TextNormalizer.toPersianDigits(verse.verseNumber.toString())}"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("آیه امروز • مونس")
            .setContentText("سوره ${verse.surahName} • آیه ${TextNormalizer.toPersianDigits(verse.verseNumber.toString())}")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(5000 + slot, notification)
        } catch (e: SecurityException) {
            
        }
    }
}

class DailyVerseReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val slot = intent.getIntExtra("slot", 0)
        val result = goAsync()
        Thread {
            try {
                val storage = StorageManager(context, QuranRepository(context))
                val settings = storage.loadSettings()
                if (settings.notificationsEnabled && settings.dailyVerseEnabled) {
                    NotificationScheduler.showDailyNotification(context, slot)
                    NotificationScheduler.scheduleAll(context, settings.notificationTimes, true)
                }
            } catch (e: Exception) {
                Log.w("MounesNotify", "daily verse notification failed: ${e.javaClass.simpleName}")
            } finally {
                result.finish()
            }
        }.start()
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val handled = action == Intent.ACTION_BOOT_COMPLETED ||
                action == Intent.ACTION_MY_PACKAGE_REPLACED ||
                action == Intent.ACTION_TIME_CHANGED ||
                action == Intent.ACTION_TIMEZONE_CHANGED ||
                action == "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
        if (!handled) return
        try {
            val storage = StorageManager(context, QuranRepository(context))
            val settings = storage.loadSettings()
            NotificationScheduler.scheduleAll(
                context,
                settings.notificationTimes,
                settings.notificationsEnabled && settings.dailyVerseEnabled
            )
        } catch (e: Exception) {
            Log.w("MounesNotify", "rescheduling after system event failed: ${e.javaClass.simpleName}")
        }
    }
}
