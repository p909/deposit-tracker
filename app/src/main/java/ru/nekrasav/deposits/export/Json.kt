package ru.nekrasav.deposits.export

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/**
 * Значение JSON в виде дерева. Собственная реализация вместо библиотеки: нужны
 * устойчивый порядок ключей, суммы без потери точности и читаемая раскладка.
 */
sealed interface JsonValue

data class JsonObject(val fields: Map<String, JsonValue>) : JsonValue {
    operator fun get(name: String): JsonValue? = fields[name]
}

data class JsonArray(val items: List<JsonValue>) : JsonValue

data class JsonString(val value: String) : JsonValue

/** Число уже в виде готового литерала: с десятичной точкой и без экспоненты. */
data class JsonNumber(val literal: String) : JsonValue

data class JsonBoolean(val value: Boolean) : JsonValue

data object JsonNull : JsonValue

/** Построение значений [JsonValue] и запись их текстом по RFC 8259. */
object Json {
    private const val INDENT = "  "

    /** Объект с заданным порядком полей; поля со значением null пропускаются. */
    fun obj(vararg fields: Pair<String, JsonValue?>): JsonObject = JsonObject(
        fields.mapNotNull { (key, value) -> value?.let { key to it } }.toMap(LinkedHashMap()),
    )

    fun array(items: Iterable<JsonValue>): JsonArray = JsonArray(items.toList())

    fun string(value: String): JsonString = JsonString(value)

    fun number(value: Long): JsonNumber = JsonNumber(value.toString())

    fun number(value: Int): JsonNumber = JsonNumber(value.toString())

    /** Дробное число: до шести знаков после запятой, без незначащих нулей. */
    fun number(value: Double): JsonNumber = JsonNumber(
        BigDecimal.valueOf(value).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(),
    )

    /** Сумма из копеек — числом в рублях с двумя знаками: 100000050 → 1000000.50. */
    fun money(minor: Long): JsonNumber = JsonNumber(BigDecimal.valueOf(minor, 2).toPlainString())

    /** Дата в формате ISO 8601: 2026-12-21. */
    fun date(date: LocalDate): JsonString = JsonString(date.toString())

    fun render(value: JsonValue): String = buildString { writeTo(value, depth = 0) }

    private fun StringBuilder.writeTo(value: JsonValue, depth: Int) {
        when (value) {
            is JsonObject -> if (value.fields.isEmpty()) {
                append("{}")
            } else {
                val pad = INDENT.repeat(depth + 1)
                append("{\n")
                value.fields.entries.forEachIndexed { index, entry ->
                    append(pad)
                    writeString(entry.key)
                    append(": ")
                    writeTo(entry.value, depth + 1)
                    if (index < value.fields.size - 1) append(',')
                    append('\n')
                }
                append(INDENT.repeat(depth)).append('}')
            }

            is JsonArray -> if (value.items.isEmpty()) {
                append("[]")
            } else {
                val pad = INDENT.repeat(depth + 1)
                append("[\n")
                value.items.forEachIndexed { index, item ->
                    append(pad)
                    writeTo(item, depth + 1)
                    if (index < value.items.size - 1) append(',')
                    append('\n')
                }
                append(INDENT.repeat(depth)).append(']')
            }

            is JsonString -> writeString(value.value)
            is JsonNumber -> append(value.literal)
            is JsonBoolean -> append(value.value)
            JsonNull -> append("null")
        }
    }

    /** Строка в кавычках; управляющие символы и суррогаты записываются escape-последовательностями. */
    private fun StringBuilder.writeString(value: String) {
        append('"')
        for (char in value) {
            when (char) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> if (char < ' ' || char.isSurrogate()) {
                    append("\\u").append(char.code.toString(16).padStart(4, '0'))
                } else {
                    append(char)
                }
            }
        }
        append('"')
    }
}
