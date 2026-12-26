package com.damda.core.ui.format

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.damda.core.currency.CurrencyCode
import com.damda.core.currency.CurrencyFormatter
import com.damda.core.currency.ExchangeRateStore
import com.damda.core.model.Product
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object DamdaFormatters {
    private val krwFormat: NumberFormat
        get() = NumberFormat.getNumberInstance(Locale.KOREA).apply {
            maximumFractionDigits = 0
            isParseIntegerOnly = true
        }

    private val shortDateFmt = DateTimeFormatter.ofPattern("MM.dd")
    private val fullDateFmt = DateTimeFormatter.ofPattern("yyyy.MM.dd")

    /** Formats KRW integer with thousand-separator commas and zero decimals. */
    fun formatNumber(amount: Long): String = krwFormat.format(amount)

    /** Formats KRW amount as "139,000원" with zero decimals. */
    fun formatKrw(amount: Long): String = "${krwFormat.format(amount)}원"

    /** Formats KRW Double by truncating decimals (원화 소수점 이하 절삭). */
    fun formatKrw(amount: Double): String = formatKrw(amount.toLong())

    /** Compact chart label with thousand-separator commas (e.g. "1,250만", "8,500원"). */
    fun formatCompactKrw(amount: Long): String =
        if (amount >= 10_000L) "${krwFormat.format(amount / 10_000L)}만" else formatKrw(amount)

    /** Primary price text in the site's native currency (e.g. "$29.99" or "39,990원"). */
    fun formatNativeProductPrice(product: Product): String {
        val code = CurrencyCode.fromCode(product.currencyCode)
        val orig = product.originalCurrencyPrice
        return if (code != CurrencyCode.KRW && orig != null) {
            CurrencyFormatter.formatNative(orig, code)
        } else {
            formatKrw(product.currentPrice)
        }
    }

    /** Effective 1-item KRW price using today's FX rate for foreign items, or cached KRW price. */
    fun effectiveKrwUnitPrice(product: Product): Long {
        val code = CurrencyCode.fromCode(product.currencyCode)
        val orig = product.originalCurrencyPrice
        return if (code != CurrencyCode.KRW && orig != null) {
            ExchangeRateStore.toKrwTruncated(orig, code)
        } else {
            product.currentPrice
        }
    }

    /** Secondary KRW conversion using today's exchange rate for foreign-currency items, or null for KRW. */
    fun formatTodayKrwEquivalent(product: Product): String? {
        val code = CurrencyCode.fromCode(product.currencyCode)
        val orig = product.originalCurrencyPrice ?: return null
        if (code == CurrencyCode.KRW) return null
        val krw = ExchangeRateStore.toKrwTruncated(orig, code)
        return "≈ ${formatKrw(krw)}"
    }

    fun formatShortDate(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(shortDateFmt)

    fun formatFullDate(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(fullDateFmt)
}

/**
 * Live thousand-separator comma formatter for KRW integer TextFields (e.g. "139000" -> "139,000").
 */
object KrwNumberVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text.filter(Char::isDigit)
        if (digits.isEmpty()) {
            return TransformedText(AnnotatedString(""), OffsetMapping.Identity)
        }
        val formatted = digits.toLongOrNull()?.let { DamdaFormatters.formatNumber(it) } ?: digits
        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, digits.length)
                if (clamped == 0) return 0
                var digitCount = 0
                for (i in formatted.indices) {
                    if (formatted[i].isDigit()) {
                        digitCount++
                        if (digitCount == clamped) return i + 1
                    }
                }
                return formatted.length
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, formatted.length)
                var digitCount = 0
                for (i in 0 until clamped) {
                    if (formatted[i].isDigit()) digitCount++
                }
                return digitCount.coerceIn(0, digits.length)
            }
        }
        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }
}
