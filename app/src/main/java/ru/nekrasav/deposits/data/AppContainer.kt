package ru.nekrasav.deposits.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import ru.nekrasav.deposits.data.db.AppDatabase
import ru.nekrasav.deposits.data.repository.DepositRepository
import ru.nekrasav.deposits.data.repository.ImportRepository
import ru.nekrasav.deposits.data.repository.TaxRepository
import ru.nekrasav.deposits.data.settings.SettingsRepository
import ru.nekrasav.deposits.export.FileExporter
import ru.nekrasav.deposits.notifications.ReminderNotifier
import ru.nekrasav.deposits.notifications.ReminderScheduler
import java.time.LocalDate
import java.time.LocalDateTime

internal val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Вручную собранный набор зависимостей приложения. */
class AppContainer(context: Context) {
    private val database = AppDatabase.build(context)

    val depositRepository = DepositRepository(database.depositDao())
    val taxRepository = TaxRepository(database.taxYearDao())
    val settingsRepository = SettingsRepository(context.settingsDataStore)
    val portfolioStore = PortfolioStore(depositRepository, settingsRepository, taxRepository)
    val importRepository = ImportRepository(database, depositRepository, taxRepository)
    val reminderNotifier = ReminderNotifier(context)
    val reminderScheduler = ReminderScheduler(context)
    val fileExporter = FileExporter(context)
    val fxRateFetcher = FxRateFetcher()

    /** Перепланирует напоминания с учётом текущих настроек уведомлений. */
    suspend fun rescheduleReminders() {
        val settings = settingsRepository.settings.first()
        reminderScheduler.reschedule(settings.remindersEnabled)
    }

    /**
     * Автозагрузка курсов ЦБ РФ при запуске: не чаще раза в 12 часов, любые
     * сетевые проблемы игнорируются — остаются последние известные курсы.
     * Возвращает дату котировок или null, если обновление не состоялось.
     */
    suspend fun autoRefreshFxRates(now: LocalDateTime = LocalDateTime.now()): LocalDate? {
        val last = settingsRepository.settings.first().fxUpdatedOn
        if (!FxRateFetcher.shouldAutoRefresh(last, now)) return last?.toLocalDate()
        return runCatching { fxRateFetcher.fetch() }.getOrNull()?.also { fetched ->
            settingsRepository.updateFxRates(fetched.rates, now)
        }?.cbrDate
    }
}
