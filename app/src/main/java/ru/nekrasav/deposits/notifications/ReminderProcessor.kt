package ru.nekrasav.deposits.notifications

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import ru.nekrasav.deposits.data.repository.DepositRepository
import ru.nekrasav.deposits.data.settings.SettingsRepository
import ru.nekrasav.deposits.domain.ReminderPlanner

/**
 * Разовая проверка: находит открытые вклады, срок которых подходит к концу,
 * и отправляет по ним напоминания, которые ещё не отправлялись.
 */
class ReminderProcessor(
    private val depositRepository: DepositRepository,
    private val settingsRepository: SettingsRepository,
    private val notifier: ReminderNotifier,
) {
    /** Возвращает число отправленных напоминаний. */
    suspend fun process(today: LocalDate): Int {
        // Без разрешения напоминания не дойдут — не помечаем их отправленными,
        // чтобы они не потерялись после включения уведомлений.
        if (!notifier.canNotify()) return 0
        val settings = settingsRepository.settings.first()
        if (!settings.remindersEnabled) return 0

        var sent = 0
        for (account in depositRepository.getActive()) {
            // Напоминания об окончании срока — только для вкладов.
            val due = ReminderPlanner.dueOffsets(account, today, settings.reminderOffsets)
            if (due.isNotEmpty()) {
                for (offset in due) {
                    notifier.showReminder(account, offset.toLong(), today)
                    sent++
                }
                depositRepository.markNotified(account.id, account.notifiedDaysBefore + due)
            }
            // Уведомления о смене ставки — для накопительных счетов.
            for (change in ReminderPlanner.dueRateChanges(account, today)) {
                notifier.showRateChange(account, change)
                sent++
            }
        }
        return sent
    }
}
