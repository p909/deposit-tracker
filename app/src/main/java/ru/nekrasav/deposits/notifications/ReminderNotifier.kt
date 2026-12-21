package ru.nekrasav.deposits.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import ru.nekrasav.deposits.MainActivity
import ru.nekrasav.deposits.R
import ru.nekrasav.deposits.domain.DepositCalculator
import ru.nekrasav.deposits.domain.model.Deposit
import ru.nekrasav.deposits.domain.model.RateChange
import ru.nekrasav.deposits.util.Formatters

/** Показ уведомлений о приближении срока закрытия вклада. */
class ReminderNotifier(private val context: Context) {

    /** Создаёт канал уведомлений (идемпотентно). */
    fun createChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_description)
        }
        manager.createNotificationChannel(channel)
    }

    /** Приложению разрешено показывать уведомления. */
    fun canNotify(): Boolean =
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Тестовое уведомление для проверки разрешения и канала. */
    @SuppressLint("MissingPermission") // разрешение проверяет вызывающий код через canNotify()
    fun showTestNotification() {
        createChannel()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_deposit)
            .setContentTitle(context.getString(R.string.notification_test_title))
            .setContentText(context.getString(R.string.notification_test_text))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(TEST_NOTIFICATION_ID, notification)
    }

    /**
     * Напоминание о вкладе.
     *
     * @param daysLeft сколько дней осталось до окончания: больше 1, 1 («завтра») или 0 (срок истёк)
     */
    @SuppressLint("MissingPermission") // разрешение проверяет вызывающий код через canNotify()
    fun showReminder(deposit: Deposit, daysLeft: Long, today: LocalDate) {
        createChannel()
        val title: String
        val lines: List<String>
        when {
            daysLeft > 1 -> {
                title = context.getString(
                    R.string.notification_title_days_left,
                    deposit.name,
                    Formatters.days(daysLeft),
                )
                lines = payoutLines(deposit, today)
            }

            daysLeft == 1L -> {
                title = context.getString(R.string.notification_title_tomorrow, deposit.name)
                lines = payoutLines(deposit, today)
            }

            else -> {
                title = context.getString(R.string.notification_title_expired, deposit.name)
                lines = listOf(context.getString(R.string.notification_text_expired))
            }
        }
        val text = lines.joinToString("\n")

        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_DEPOSIT_ID, deposit.id)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            deposit.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_deposit)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        NotificationManagerCompat.from(context).notify(deposit.id.toInt(), notification)
    }

    private fun payoutLines(deposit: Deposit, today: LocalDate): List<String> {
        val payout = DepositCalculator.project(deposit, today).payoutMinor
        return listOf(
            context.getString(R.string.notification_text_ends_on, Formatters.date(deposit.endDate)),
            context.getString(R.string.notification_text_payout, Formatters.moneyRounded(payout, deposit.currency)),
        )
    }

    /** Уведомление накопительного счёта о предстоящем изменении ставки. */
    @SuppressLint("MissingPermission") // разрешение проверяет вызывающий код через canNotify()
    fun showRateChange(account: Deposit, change: RateChange) {
        createChannel()
        val title = context.getString(R.string.notification_rate_title, account.name)
        val text = context.getString(
            R.string.notification_rate_text,
            Formatters.date(change.effectiveDate),
            Formatters.percent(change.ratePercent),
        )
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_DEPOSIT_ID, account.id)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            (account.id + change.effectiveDate.toEpochDay()).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_deposit)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        NotificationManagerCompat.from(context).notify(
            (account.id + change.effectiveDate.toEpochDay()).toInt(),
            notification,
        )
    }

    companion object {
        const val CHANNEL_ID = "deposit_reminders"
        private const val TEST_NOTIFICATION_ID = Int.MAX_VALUE
    }
}
