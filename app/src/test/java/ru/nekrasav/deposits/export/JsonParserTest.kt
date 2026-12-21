package ru.nekrasav.deposits.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class JsonParserTest {
    @Test
    fun `разбираются все виды значений`() {
        assertEquals(Json.obj("a" to Json.number(1L)), JsonParser.parse(""" {"a":1} """))
        assertEquals(Json.array(listOf(JsonNull, JsonBoolean(false))), JsonParser.parse("[ null, false ]"))
        assertEquals(Json.string("текст"), JsonParser.parse("\"\u0442\u0435\u043A\u0441\u0442\""))
        assertEquals(JsonBoolean(true), JsonParser.parse("true"))
        assertEquals(JsonNumber("-0.25"), JsonParser.parse("-0.25"))
        assertEquals(JsonNumber("1.5e10"), JsonParser.parse("1.5e10"))
        assertEquals(JsonNumber("1E-2"), JsonParser.parse("1E-2"))
        assertEquals(Json.obj(), JsonParser.parse("{}"))
        assertEquals(Json.array(emptyList()), JsonParser.parse("[]"))
    }

    @Test
    fun `числа соблюдают грамматику RFC 8259`() {
        listOf("01", "1.", ".5", "+1", "1e", "-", "0e+", "1.2.3").forEach { bad ->
            try {
                JsonParser.parse(bad)
                fail("должна быть ошибка для «$bad»")
            } catch (_: JsonParser.Exception) {
                // ожидаемо
            }
        }
    }

    @Test
    fun `escape-последовательности раскрываются, включая суррогатные пары`() {
        assertEquals("a\\\n\t", (JsonParser.parse("\"a\\\\\\n\\t\"") as JsonString).value)
        assertEquals("\u0430", (JsonParser.parse("\"\\u0430\"") as JsonString).value)
        assertEquals("\uD83D\uDE00", (JsonParser.parse("\"\\ud83d\\ude00\"") as JsonString).value)
    }

    @Test
    fun `ошибки сообщают позицию`() {
        try {
            JsonParser.parse("{\n  \"a\": 1,\n}")
            fail("должна быть ошибка: висячая запятая")
        } catch (e: JsonParser.Exception) {
            assertEquals(3, e.line)
            assertTrue("сообщение должно быть понятным: ${e.message}", e.message!!.contains("ожидалось"))
        }
        try {
            JsonParser.parse("{\"a\": 1")
            fail("должна быть ошибка: незакрытый объект")
        } catch (e: JsonParser.Exception) {
            assertTrue(e.message!!.contains("«}»"))
        }
        try {
            JsonParser.parse("{\"a\": 1} x")
            fail("должна быть ошибка: мусор после документа")
        } catch (e: JsonParser.Exception) {
            assertTrue(e.message!!.contains("лишние символы"))
        }
    }

    @Test
    fun `глубокая вложенность отвергается`() {
        try {
            JsonParser.parse("[".repeat(200))
            fail("должна быть ошибка вложенности")
        } catch (e: JsonParser.Exception) {
            assertTrue(e.message!!.contains("вложенность"))
        }
    }

    @Test
    fun `метка порядка байтов пропускается`() {
        assertEquals(Json.number(1L), JsonParser.parse("﻿1"))
    }

    @Test
    fun `дерево из рендера разбирается в равное дерево`() {
        val value = Json.obj(
            "format" to Json.string("deposit-tracker"),
            "schemaVersion" to Json.number(1),
            "notes" to Json.string("Заметка \"с кавычками\"\nи переносом"),
            "emoji" to Json.string("✅"),
            "numbers" to Json.array(listOf(Json.money(1_000_000_50L), Json.number(16.5), Json.number(-3))),
            "taxByYear" to Json.array(listOf(Json.obj("year" to Json.number(2027), "rate" to Json.number(16.0)))),
            "empty" to Json.obj(),
        )
        assertEquals(value, JsonParser.parse(Json.render(value)))
    }
}
