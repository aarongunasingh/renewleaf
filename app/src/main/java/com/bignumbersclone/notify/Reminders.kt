package com.bignumbersclone.notify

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
import com.bignumbersclone.MainActivity
import com.bignumbersclone.R
import com.bignumbersclone.data.AppDatabase
import com.bignumbersclone.data.Prefs
import com.bignumbersclone.data.Subscription
import com.bignumbersclone.domain.money
import com.bignumbersclone.domain.renewals
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** One notification a day, at about 9 am, listing what renews tomorrow. */
object Reminders {
    const val WORK = "renewal-reminder"
    private const val CHANNEL = "renewals"

    fun allowed(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Settings move to a new phone but scheduled work does not, so a missing job is put back at launch. */
    fun restore(context: Context, on: Boolean) { if (on) schedule(context, true, policy = ExistingPeriodicWorkPolicy.KEEP) }

    fun schedule(context: Context, on: Boolean, now: LocalDateTime = LocalDateTime.now(), policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.UPDATE) {
        val work = WorkManager.getInstance(context)
        if (!on) { work.cancelUniqueWork(WORK); return }
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(untilNine(now)).build()
        work.enqueueUniquePeriodicWork(WORK, policy, request)
    }

    fun untilNine(now: LocalDateTime): Duration {
        val today = now.toLocalDate().atTime(LocalTime.of(9, 0))
        return Duration.between(now, if (now < today) today else today.plusDays(1))
    }

    /** Title and text for renewals on the day after [today], or null when there are none. */
    fun message(subscriptions: List<Subscription>, today: LocalDate, symbol: String): Pair<String, String>? {
        val tomorrow = today.plusDays(1)
        val due = subscriptions.filter { !it.hidden && it.renewals(tomorrow, tomorrow).isNotEmpty() }.sortedByDescending { it.amountCents }
        return when (due.size) {
            0 -> null
            1 -> "${due[0].name} renews tomorrow" to "${money(due[0].amountCents, symbol)} will be charged."
            else -> "${due.size} subscriptions renew tomorrow" to "${due.joinToString { it.name }}. ${money(due.sumOf { it.amountCents }, symbol)} in total."
        }
    }

    fun show(context: Context, title: String, text: String) {
        if (!allowed(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Renewal reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(
            1, NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification).setColor(context.getColor(R.color.ink))
                .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
                // Amounts stay off a locked screen.
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setContentIntent(open).setAutoCancel(true).build(),
        )
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val settings = Prefs(applicationContext).settings.value
        if (settings.reminders) {
            Reminders.message(AppDatabase.get(applicationContext).dao().subscriptionsNow(), LocalDate.now(), settings.symbol)
                ?.let { (title, text) -> Reminders.show(applicationContext, title, text) }
        }
        return Result.success()
    }
}
