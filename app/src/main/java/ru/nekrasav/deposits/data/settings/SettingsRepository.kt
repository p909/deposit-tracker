package ru.nekrasav.deposits.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import java.time.LocalDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import ru.nekrasav.deposits.domain.ReminderPlanner
import ru.nekrasav.deposits.domain.model.Currency

/** Настройки приложения. */
data class AppSettings(
    /** За сколько дней до окончания вклада напоминать (0 — в день окончания). */
    val reminderOffsets: Set<Int> = ReminderPlanner.ALL_OFFSETS.toSet(),
    /** Ставка НДФЛ, %. */
    val taxRatePercent: Double = 13.0,
    /** Ключевая ставка ЦБ для лет, у которых она не задана на экране налогов. */
    val defaultKeyRatePercent: Double = 16.0,
    /** Курс доллара, рублей за $1. */
    val fxUsd: Double = 92.0,
    /** Курс юаня, рублей за ¥1. */
    val fxCny: Double = 12.5,
    /** Курс евро, рублей за €1. */
    val fxEur: Double = 100.0,
    /** Когда в последний раз курсы получены с ЦБ РФ; null — ни разу. */
    val fxUpdatedOn: LocalDateTime? = null,
) {
    val remindersEnabled: Boolean get() = reminderOffsets.isNotEmpty()

    /** Курсы валют к рублю: рублей за единицу валюты. */
    val fxRates: Map<Currency, Double>
        get() = mapOf(Currency.RUB to 1.0, Currency.USD to fxUsd, Currency.CNY to fxCny, Currency.EUR to fxEur)
}

private object Keys {
    val REMINDER_OFFSETS = stringPreferencesKey("reminder_offsets")
    val TAX_RATE = doublePreferencesKey("tax_rate")
    val DEFAULT_KEY_RATE = doublePreferencesKey("default_key_rate")
    val FX_USD = doublePreferencesKey("fx_usd")
    val FX_CNY = doublePreferencesKey("fx_cny")
    val FX_EUR = doublePreferencesKey("fx_eur")
    val FX_UPDATED_ON = stringPreferencesKey("fx_updated_on")
}

private fun Preferences.toSettings(): AppSettings {
    val defaults = AppSettings()
    return AppSettings(
        reminderOffsets = this[Keys.REMINDER_OFFSETS]
            ?.split(';')
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.toSet()
            ?: defaults.reminderOffsets,
        taxRatePercent = this[Keys.TAX_RATE] ?: defaults.taxRatePercent,
        defaultKeyRatePercent = this[Keys.DEFAULT_KEY_RATE] ?: defaults.defaultKeyRatePercent,
        fxUsd = this[Keys.FX_USD] ?: defaults.fxUsd,
        fxCny = this[Keys.FX_CNY] ?: defaults.fxCny,
        fxEur = this[Keys.FX_EUR] ?: defaults.fxEur,
        fxUpdatedOn = this[Keys.FX_UPDATED_ON]?.let {
            runCatching { LocalDateTime.parse(it) }.getOrNull()
        },
    )
}

class SettingsRepository(private val dataStore: DataStore<Preferences>) {
    val settings: Flow<AppSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { it.toSettings() }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs ->
            val updated = transform(prefs.toSettings())
            prefs[Keys.REMINDER_OFFSETS] = updated.reminderOffsets.sorted().joinToString(";")
            prefs[Keys.TAX_RATE] = updated.taxRatePercent
            prefs[Keys.DEFAULT_KEY_RATE] = updated.defaultKeyRatePercent
            prefs[Keys.FX_USD] = updated.fxUsd
            prefs[Keys.FX_CNY] = updated.fxCny
            prefs[Keys.FX_EUR] = updated.fxEur
            updated.fxUpdatedOn?.let { prefs[Keys.FX_UPDATED_ON] = it.toString() }
        }
    }

    /** Записывает полученные курсы и время обновления. */
    suspend fun updateFxRates(rates: Map<Currency, Double>, updatedOn: LocalDateTime) {
        update { settings ->
            settings.copy(
                fxUsd = rates[Currency.USD] ?: settings.fxUsd,
                fxCny = rates[Currency.CNY] ?: settings.fxCny,
                fxEur = rates[Currency.EUR] ?: settings.fxEur,
                fxUpdatedOn = updatedOn,
            )
        }
    }
}
