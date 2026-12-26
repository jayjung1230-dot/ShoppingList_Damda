package com.damda.core.currency

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.DecimalFormat
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class CurrencyCode(val symbol: String, val hasDecimals: Boolean) {
    KRW("원", false),
    USD("$", true),
    JPY("¥", false),
    EUR("€", true),
    GBP("£", true),
    CNY("¥", true);

    companion object {
        fun fromCode(code: String?): CurrencyCode =
            entries.firstOrNull { it.name.equals(code?.trim(), ignoreCase = true) } ?: KRW
    }
}

object CurrencyFormatter {
    private val krwIntFormat: NumberFormat
        get() = NumberFormat.getNumberInstance(Locale.KOREA).apply {
            maximumFractionDigits = 0
            isParseIntegerOnly = true
        }

    fun formatNative(amount: Double, code: CurrencyCode): String {
        return when (code) {
            CurrencyCode.KRW -> "${krwIntFormat.format(amount.toLong())}원"
            CurrencyCode.JPY -> "¥${krwIntFormat.format(amount.toLong())}"
            else -> {
                val df = DecimalFormat("#,##0.00")
                "${code.symbol}${df.format(amount)}"
            }
        }
    }
}

/**
 * Serverless daily exchange-rate cache (KRW per 1 unit of foreign currency).
 * Fetches once per day from open.er-api.com (free, no API key) and falls back
 * to sensible reference rates when offline.
 */
object ExchangeRateStore {
    // KRW per 1 foreign unit (fallback reference values if offline)
    private val krwPerUnit = ConcurrentHashMap<CurrencyCode, Double>().apply {
        put(CurrencyCode.KRW, 1.0)
        put(CurrencyCode.USD, 1450.0)
        put(CurrencyCode.JPY, 9.5)
        put(CurrencyCode.EUR, 1550.0)
        put(CurrencyCode.GBP, 1830.0)
        put(CurrencyCode.CNY, 200.0)
    }

    @Volatile
    private var lastFetchedDate: String? = null

    fun toKrwTruncated(amount: Double, currency: CurrencyCode): Long {
        if (currency == CurrencyCode.KRW) return amount.toLong()
        val rate = krwPerUnit[currency] ?: 1.0
        return (amount * rate).toLong()
    }

    fun getRateToKrw(currency: CurrencyCode): Double = krwPerUnit[currency] ?: 1.0

    suspend fun refreshDailyRatesIfNeeded(
        client: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build(),
    ): Boolean = withContext(Dispatchers.IO) {
        val today = LocalDate.now().toString()
        if (lastFetchedDate == today) return@withContext false

        runCatching {
            // Base = KRW -> returns how many foreign units equal 1 KRW; invert to get KRW per 1 foreign unit
            val req = Request.Builder()
                .url("https://open.er-api.com/v6/latest/KRW")
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext false
                val body = res.body?.string().orEmpty()
                for (code in CurrencyCode.entries) {
                    if (code == CurrencyCode.KRW) continue
                    val match = Regex(""""${code.name}"\s*:\s*(\d+(?:\.\d+)?)""").find(body)
                    val perKrw = match?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                    if (perKrw != null && perKrw > 0.0) {
                        krwPerUnit[code] = 1.0 / perKrw
                    }
                }
                lastFetchedDate = today
                true
            }
        }.getOrDefault(false)
    }
}
