package ca.seansarrasin.giftbuying

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MiniJsonTest {

    @Test
    fun parsesNestedStructures() {
        val v = MiniJson.parse("""{"a": [1, 2.5, "x", true, null], "b": {"c": -3}}""")
        val root = v as Map<*, *>
        val a = root["a"] as List<*>
        assertEquals(1L, a[0])
        assertEquals(2.5, a[1])
        assertEquals("x", a[2])
        assertEquals(true, a[3])
        assertNull(a[4])
        assertEquals(-3L, (root["b"] as Map<*, *>)["c"])
    }

    @Test
    fun parsesEscapesAndUnicode() {
        val v = MiniJson.parse("""{"s": "a\"b\\c\/d\neé"}""") as Map<*, *>
        assertEquals("a\"b\\c/d\neé", v["s"])
    }

    @Test
    fun stringifyRoundTrip() {
        val value = mapOf(
            "name" to "Café \"gift\"",
            "price" to 2499L,
            "tags" to listOf("a", "b"),
            "note" to null,
            "ok" to true,
        )
        val text = MiniJson.stringify(value)
        assertEquals(value, MiniJson.parse(text))
    }

    @Test
    fun rejectsMalformed() {
        for (bad in listOf("", "{", "[1,", "{\"a\":}", "tru", "12x")) {
            var threw = false
            try {
                MiniJson.parse(bad)
            } catch (e: MiniJson.JsonException) {
                threw = true
            }
            assertTrue("expected JsonException for: $bad", threw)
        }
    }
}
