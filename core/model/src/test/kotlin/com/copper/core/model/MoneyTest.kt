package com.copper.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MoneyTest {

    @Test
    fun `groups digits the Indian way`() {
        assertEquals("₹0", Money.ZERO.format())
        assertEquals("₹999", Money(999_00).format())
        assertEquals("₹1,000", Money(1_000_00).format())
        assertEquals("₹12,345", Money(12_345_00).format())
        assertEquals("₹1,23,456", Money(1_23_456_00).format())
        assertEquals("₹1,23,45,678", Money(1_23_45_678_00).format())
    }

    @Test
    fun `shows paise only when there are any`() {
        assertEquals("₹0.05", Money(5).format())
        assertEquals("₹49.50", Money(49_50).format())
        assertEquals("₹49", Money(49_00).format())
    }

    @Test
    fun `formats negative amounts including the smallest Long`() {
        assertEquals("-₹1,500.25", Money(-1_500_25).format())
        assertEquals("-₹92,23,37,20,36,85,47,758.08", Money(Long.MIN_VALUE).format())
    }

    @Test
    fun `adds and subtracts exactly`() {
        assertEquals(Money(30), Money(10) + Money(20))
        assertEquals(Money(-10), Money(10) - Money(20))
    }

    @Test
    fun `overflow fails instead of wrapping`() {
        assertThrows(ArithmeticException::class.java) { Money(Long.MAX_VALUE) + Money(1) }
    }
}
