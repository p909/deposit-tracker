package ru.nekrasav.deposits.data

import java.io.IOException
import java.net.HttpURLConnection
import java.time.LocalDate
import java.net.URL
import java.time.Duration
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.export.JsonNumber
import ru.nekrasav.deposits.export.JsonObject
import ru.nekrasav.deposits.export.JsonParser
import ru.nekrasav.deposits.export.JsonString

/** Актуальные курсы ЦБ РФ: рублей за единицу валюты, и дата котировок. */
data class FxRates(
    val rates: Map<Currency, Double>,
    /** Дата котировок ЦБ; null, если в ответе нет даты. */
    val cbrDate: LocalDate?,
)

/**
 * Загрузка актуальных курсов с ЦБ РФ (сервис cbr-xml-daily.ru, зеркало
 * официальных котировок): без ключей и дополнительных зависимостей — ответ
 * разбирается собственным [JsonParser]. Разбор и загрузка разделены, чтобы
 * парсинг покрывался JVM-тестами.
 */
class FxRateFetcher(private val url: String = DEFAULT_URL) {

    suspend fun fetch(): FxRates = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            if (connection.responseCode != 200) {
                throw IOException("Курсов нет: сервер вернул ${connection.responseCode}")
            }
            val body = connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            parse(body)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val DEFAULT_URL = "https://cbr-xml-daily.ru/daily_json.js"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 10_000

        /**
         * Разбирает ответ ЦБ РФ: `Valute.{CODE}.{Value, Nominal}` — рублей за
         * [Nominal] единиц валюты, поэтому курс = Value / Nominal. Валюты без
         * нужных полей пропускаются; лишние не мешают.
         */
        fun parse(json: String): FxRates {
            val root = try {
                JsonParser.parse(json)
            } catch (e: JsonParser.Exception) {
                throw IOException("Ответ сервера не разобрался (${e.message})")
            }
            if (root !is JsonObject) throw IOException("в ответе ожидался объект")
            val valutes = root["Valute"] as? JsonObject ?: throw IOException("в ответе нет котировок")

            val rates = enumValues<Currency>().mapNotNull { currency ->
                if (currency == Currency.RUB) return@mapNotNull currency to 1.0
                val entry = valutes[currency.name] as? JsonObject ?: return@mapNotNull null
                val value = (entry["Value"] as? JsonNumber)?.literal?.toDoubleOrNull() ?: return@mapNotNull null
                val nominal = (entry["Nominal"] as? JsonNumber)?.literal?.toIntOrNull() ?: 1
                if (nominal <= 0 || !value.isFinite()) return@mapNotNull null
                currency to value / nominal
            }.toMap()
            if (rates.size <= 1) throw IOException("в ответе нет нужных валют")

            val cbrDate = (root["Date"] as? JsonString)?.value
                ?.takeIf { it.length >= 10 }
                ?.let { runCatching { LocalDate.parse(it.substring(0, 10)) }.getOrNull() }
            return FxRates(rates = rates, cbrDate = cbrDate)
        }

        /**
         * Нужна ли автозагрузка при запуске: да, если курсы ещё не обновлялись,
         * запись не разобралась или обновление было дольше [maxAge] назад.
         */
        fun shouldAutoRefresh(lastUpdated: LocalDateTime?, now: LocalDateTime, maxAge: Duration = AUTO_REFRESH_AFTER): Boolean =
            lastUpdated == null || Duration.between(lastUpdated, now).compareTo(maxAge) > 0

        /** Автозагрузка не чаще, чем раз в 12 часов. */
        val AUTO_REFRESH_AFTER: Duration = Duration.ofHours(12)
    }
}
