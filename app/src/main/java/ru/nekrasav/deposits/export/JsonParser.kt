package ru.nekrasav.deposits.export

/**
 * Разбор текста JSON в дерево [JsonValue] по RFC 8259 — дополнение к [Json.render]:
 * дерево, построенное рендером и разобранное отсюда, совпадает с исходным.
 * Расширения не допускаются: комментарии, запятая после последнего элемента и т. п. — ошибки.
 */
object JsonParser {
    /** Ограничение глубины вложенности защищает от переполнения стека на искуственных файлах. */
    private const val MAX_DEPTH = 100

    /** Ошибка разбора: позиция указана строкой и колонкой (с единицы). */
    class Exception(message: String, val line: Int, val column: Int) :
        RuntimeException("строка $line, колонка $column: $message")

    /** Разбирает текст целиком; в конце не должно оставаться ничего, кроме пробелов. */
    fun parse(text: String): JsonValue {
        // Метку порядка байтов разрешено игнорировать (RFC 8259, раздел 8.1).
        val body = if (text.startsWith("\uFEFF")) text.substring(1) else text
        val reader = Reader(body)
        reader.skipWhitespace()
        val value = reader.readValue(0)
        reader.skipWhitespace()
        if (!reader.atEnd) reader.fail("лишние символы после конца документа")
        return value
    }

    private class Reader(private val text: String) {
        private var pos = 0
        private var line = 1
        private var column = 0

        val atEnd: Boolean get() = pos >= text.length

        fun skipWhitespace() {
            while (pos < text.length && text[pos] in " \t\r\n") advance()
        }

        fun readValue(depth: Int): JsonValue {
            if (depth > MAX_DEPTH) fail("слишком глубокая вложенность")
            skipWhitespace()
            if (atEnd) fail("неожиданный конец документа")
            return when (val char = text[pos]) {
                '{' -> readObject(depth)
                '[' -> readArray(depth)
                '"' -> Json.string(readString())
                '-', in '0'..'9' -> readNumber()
                't' -> readLiteral("true", JsonBoolean(true))
                'f' -> readLiteral("false", JsonBoolean(false))
                'n' -> readLiteral("null", JsonNull)
                else -> fail("непонятный символ «$char»")
            }
        }

        private fun readObject(depth: Int): JsonObject {
            expect('{')
            skipWhitespace()
            if (takeIfPresent('}')) return JsonObject(emptyMap())
            val fields = LinkedHashMap<String, JsonValue>()
            while (true) {
                skipWhitespace()
                if (charAt(pos) != '"') fail("ожидалось имя поля в кавычках")
                val name = readString()
                skipWhitespace()
                expect(':')
                fields[name] = readValue(depth + 1)
                skipWhitespace()
                when {
                    takeIfPresent(',') -> {}
                    takeIfPresent('}') -> return JsonObject(fields)
                    else -> fail("ожидалась «,» или «}»")
                }
            }
        }

        private fun readArray(depth: Int): JsonArray {
            expect('[')
            skipWhitespace()
            if (takeIfPresent(']')) return JsonArray(emptyList())
            val items = mutableListOf<JsonValue>()
            while (true) {
                items += readValue(depth + 1)
                skipWhitespace()
                when {
                    takeIfPresent(',') -> {}
                    takeIfPresent(']') -> return JsonArray(items)
                    else -> fail("ожидалась «,» или «]»")
                }
            }
        }

        private fun readString(): String {
            expect('"')
            val builder = StringBuilder()
            while (true) {
                if (atEnd) fail("строка не закрыта кавычкой")
                when (val char = text[pos]) {
                    '"' -> {
                        advance()
                        return builder.toString()
                    }
                    '\\' -> builder.append(readEscape())
                    in '\u0000'..'\u001F' -> fail("управляющий символ внутри строки")
                    else -> {
                        builder.append(char)
                        advance()
                    }
                }
            }
        }

        /** Читает escape-последовательность; [pos] указывает на «\». */
        private fun readEscape(): Char {
            advance()
            if (atEnd) fail("строка не закрыта кавычкой")
            when (val char = text[pos]) {
                '"' -> return simple(char)
                '\\' -> return simple(char)
                '/' -> return simple(char)
                'b' -> return simple('\b')
                'f' -> return simple('\u000C')
                'n' -> return simple('\n')
                'r' -> return simple('\r')
                't' -> return simple('\t')
                'u' -> {
                    advance()
                    val hex = text.substringOrNull(pos, pos + 4)
                        ?: fail("неполная escape-последовательность")
                    val code = hex.toIntOrNull(16) ?: fail("в «\\u» не четыре шестнадцатеричные цифры")
                    repeat(4) { advance() }
                    return code.toChar()
                }
                else -> fail("неизвестная escape-последовательность «\\$char»")
            }
        }

        private fun simple(char: Char): Char {
            advance()
            return char
        }

        private fun readNumber(): JsonNumber {
            val start = pos
            if (charAt(pos) == '-') advance()
            when (charAt(pos)) {
                '0' -> advance()
                in '1'..'9' -> while (pos < text.length && text[pos] in '0'..'9') advance()
                else -> fail("ожидалось число")
            }
            if (charAt(pos) == '.') {
                advance()
                if (!readDigits()) fail("после точки нет цифр")
            }
            // Внутри числа пробелов не бывает: точку и экспоненту проверяем без пропуска пробелов.
            if (charAt(pos) in "eE") {
                advance()
                if (charAt(pos) in "+-") advance()
                if (!readDigits()) fail("в показателе степени нет цифр")
            }
            return JsonNumber(text.substring(start, pos))
        }

        private fun readDigits(): Boolean {
            if (atEnd || text[pos] !in '0'..'9') return false
            while (pos < text.length && text[pos] in '0'..'9') advance()
            return true
        }

        private fun readLiteral(word: String, value: JsonValue): JsonValue {
            if (!text.startsWith(word, pos)) fail("ожидалось «$word»")
            repeat(word.length) { advance() }
            return value
        }

        private fun expect(char: Char) {
            skipWhitespace()
            if (charAt(pos) != char) fail("ожидалось «$char»")
            advance()
        }

        private fun takeIfPresent(char: Char): Boolean {
            skipWhitespace()
            if (charAt(pos) == char) {
                advance()
                return true
            }
            return false
        }

        /** Символ под курсором или пробел, если документ кончился. */
        private fun charAt(index: Int): Char = text.getOrElse(index) { ' ' }

        // internal-видимость не нужна: Reader приватный, а fail зовётся и снаружи (конец документа).
        fun fail(message: String): Nothing = throw Exception(message, line, column + 1)

        private fun advance() {
            if (text[pos] == '\n') {
                line++
                column = 0
            } else {
                column++
            }
            pos++
        }

        private fun String.substringOrNull(start: Int, end: Int): String? =
            if (end <= length) substring(start, end) else null
    }
}
