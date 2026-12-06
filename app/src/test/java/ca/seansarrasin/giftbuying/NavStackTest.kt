package ca.seansarrasin.giftbuying

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavStackTest {

    @Test
    fun emptyStack_isRoot_andPopsNull() {
        val nav = NavStack()
        assertTrue(nav.isEmpty)
        assertNull(nav.pop())
    }

    @Test
    fun pushThenPop_returnsThePersonLeft() {
        val nav = NavStack()
        nav.push(current = "sean", next = "paige")
        assertEquals("sean", nav.pop())
        assertTrue(nav.isEmpty)
        assertNull(nav.pop())
    }

    @Test
    fun pushSamePerson_isNoOp() {
        val nav = NavStack()
        nav.push(current = "sean", next = "sean")
        assertTrue(nav.isEmpty)
    }

    @Test
    fun popsComeBackInReverseVisitOrder() {
        val nav = NavStack()
        nav.push(current = "sean", next = "paige")
        nav.push(current = "paige", next = "norma")
        nav.push(current = "norma", next = "sean")
        assertEquals(3, nav.size)
        assertEquals("norma", nav.pop())
        assertEquals("paige", nav.pop())
        assertEquals("sean", nav.pop())
        assertNull(nav.pop())
    }
}
