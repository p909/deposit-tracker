package ru.nekrasav.deposits.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import ru.nekrasav.deposits.DepositsApp

/**
 * Планирование проверок напоминаний через WorkManager: ежедневная проверка
 * в [REMINDER_HOUR]:00 плюс разовая «догоняющая» проверка при запуске приложения
 * и после изменения вкладов или настроек. WorkManager сам восстанавливает
 * задачи после перезагрузки устройства.
 */
class ReminderScheduler(private val context: Context) {
    private val workManager: WorkManager get() = WorkManager.getInstance(context)

    /**
     * Перепланирует проверки. При [enabled] == false все задачи снимаются,
     * иначе ежедневная проверка сохраняется (KEEP), а разовая заменяется новой.
     */
    fun reschedule(enabled: Boolean) {
        if (!enabled) {
            workManager.cancelUniqueWork(DAILY_WORK)
            workManager.cancelUniqueWork(CATCH_UP_WORK)
            return
        }
        val daily = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(delayUntilNextRun())
            .addTag(TAG)
            .build()
        workManager.enqueueUniquePeriodicWork(DAILY_WORK, ExistingPeriodicWorkPolicy.KEEP, daily)

        val catchUp = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(catchUpDelay())
            .addTag(TAG)
            .build()
        workManager.enqueueUniqueWork(CATCH_UP_WORK, ExistingWorkPolicy.REPLACE, catchUp)
    }

    /** Ближайший ежедневный запуск: сегодня в [REMINDER_HOUR]:00 или завтра, если время прошло. */
    private fun delayUntilNextRun(): Duration {
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(REMINDER_HOUR, 0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next)
    }

    /**
     * Разовая проверка: если сегодняшнее время напоминаний ещё не наступило —
     * дождаться его, иначе выполнить сразу, чтобы не пропустить напоминание.
     */
    private fun catchUpDelay(): Duration {
        val now = LocalDateTime.now()
        val today = now.toLocalDate().atTime(REMINDER_HOUR, 0)
        return if (today.isAfter(now)) Duration.between(now, today) else Duration.ZERO
    }

    companion object {
        /** Местное время, в которое проверяются сроки вкладов. */
        const val REMINDER_HOUR = 10
        private const val TAG = "deposit-reminder"
        private const val DAILY_WORK = "deposit_reminders_daily"
        private const val CATCH_UP_WORK = "deposit_reminders_catch_up"
    }
}

/** Проверяет сроки открытых вкладов и отправляет напоминания. */
class ReminderWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as DepositsApp).container
        val sent = ReminderProcessor(
            depositRepository = container.depositRepository,
            settingsRepository = container.settingsRepository,
            notifier = container.reminderNotifier,
        ).process(LocalDate.now())
        return Result.success(workDataOf(KEY_SENT to sent))
    }

    companion object {
        const val KEY_SENT = "sent"
    }
}
