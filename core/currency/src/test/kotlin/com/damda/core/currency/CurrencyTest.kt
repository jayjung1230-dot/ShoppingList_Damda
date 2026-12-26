package com.damda.core.currency

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrencyTest {
    @Test
    fun formatNative_formatsKrwAndUsdCorrectly() {
        assertEquals("139,000원", CurrencyFormatter.formatNative(139_000.99, CurrencyCode.KRW))
        assertEquals("$29.99", CurrencyFormatter.formatNative(29.99, CurrencyCode.USD))
        assertEquals("¥4,800", CurrencyFormatter.formatNative(4800.0, CurrencyCode.JPY))
    }

    @Test
    fun toKrwTruncated_truncatesDecimals() {
        val krw = ExchangeRateStore.toKrwTruncated(29.99, CurrencyCode.USD)
        assertTrue(krw > 30_000L)
    }
}
