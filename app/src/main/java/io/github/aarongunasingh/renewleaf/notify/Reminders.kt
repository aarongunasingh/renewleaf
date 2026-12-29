package io.github.aarongunasingh.renewleaf.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.aarongunasingh.renewleaf.MainActivity
import io.github.aarongunasingh.renewleaf.R
import io.github.aarongunasingh.renewleaf.data.AppDatabase
import io.github.aarongunasingh.renewleaf.data.Prefs
import io.github.aarongunasingh.renewleaf.data.Subscription
import io.github.aarongunasingh.renewleaf.domain.money
import io.github.aarongunasingh.renewleaf.domain.renewals
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** One notification a day, at about 9 am, listing what renews tomorrow. */
object Reminders {
    const val WORK = "renewal-reminder"
    private const val CHANNEL = "renewals"

    fun allowed(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    /** Settings move to a new phone but scheduled work does not, so a missing job is put back at launch. */
    fun restore(context: Context, on: Boolean) { if (on) schedule(context, true, policy = ExistingPeriodicWorkPolicy.KEEP) }

    fun schedule(context: Context, on: Boolean, now: LocalDateTime = LocalDateTime.now(), policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.UPDATE) {
        val work = WorkManager.getInstance(context)
        if (!on) { work.cancelUniqueWork(WORK); return }
        // Each run aims the next one, so a late run or a new time zone never shifts the following days.
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setNextScheduleTimeOverride(nextNine(now).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()).build()
        work.enqueueUniquePeriodicWork(WORK, policy, request)
    }

    fun nextNine(now: LocalDateTime): LocalDateTime {
        val today = now.toLocalDate().atTime(9, 0)
        return if (now < today) today else today.plusDays(1)
    }

    /**
     * Title and text for renewals on the day after [now], or null when there are none. With the app locked, only how many.
     * Also null before nine: a phone switched on early, or flown west, gets its reminder from the next run instead of twice.
     */
    fun message(subscriptions: List<Subscription>, now: LocalDateTime, symbol: String, locked: Boolean): Pair<String, String>? {
        val tomorrow = now.toLocalDate().plusDays(1)
        val due = subscriptions.filter { !it.hidden && it.renewals(tomorrow, tomorrow).isNotEmpty() }.sortedByDescending { it.amountCents }
        return when {
            due.isEmpty() || now.hour < 9 -> null
            locked -> (if (due.size == 1) "A subscription renews tomorrow" else "${due.size} subscriptions renew tomorrow") to "Open Renewleaf to see the details."
            due.size == 1 -> "${due[0].name} renews tomorrow" to "${money(due[0].amountCents, symbol)} will be charged."
            else -> "${due.size} subscriptions renew tomorrow" to "${due.joinToString { it.name }}. ${money(due.sumOf { it.amountCents }, symbol)} in total."
        }
    }

    fun show(context: Context, title: String, text: String) {
        if (!allowed(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Renewal reminders", NotificationManager.IMPORTANCE_DEFAULT))
        // The same request as the app icon, so the open app comes forward as it was left and never opens twice.
        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClass(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val open = PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_IMMUTABLE)
        manager.notify(
            1, NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification).setColor(context.getColor(R.color.ink))
                .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
                // On the lock screen this shows only if the phone is set to show everything there.
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setContentIntent(open).setAutoCancel(true).build(),
        )
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val settings = Prefs(applicationContext).settings.value
        if (settings.reminders) {
            Reminders.message(AppDatabase.get(applicationContext).dao().subscriptionsNow(), LocalDateTime.now(), settings.symbol, settings.appLock)
                ?.let { (title, text) -> Reminders.show(applicationContext, title, text) }
            Reminders.schedule(applicationContext, on = true)
        }
        return Result.success()
    }
}
