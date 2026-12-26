package com.damda.core.analytics

import com.damda.core.model.PriceRecord
import com.damda.core.model.Product
import kotlin.math.roundToInt

enum class BuyTimingGrade {
    GREAT_DEAL,
    FAIR,
    HIGH,
    COLLECTING,
}

data class PriceInsight(
    val averagePrice: Long,
    val lowestPrice: Long,
    val highestPrice: Long,
    val diffFromAveragePercent: Int,
    val isNearLowestTier: Boolean,
    val grade: BuyTimingGrade,
    val headline: String,
    val detail: String,
)

/**
 * Pure-Kotlin on-device price trend analyzer.
 * Computes average price, deviation %, lowest-tier proximity, and purchase timing advice
 * from locally accumulated PriceRecords without requiring any backend server.
 */
object PriceInsightAnalyzer {
    fun analyze(product: Product, records: List<PriceRecord>): PriceInsight {
        val validPrices = records.map { it.price }.filter { it > 0L }
        if (validPrices.size < 2 || product.currentPrice <= 0L) {
            val base = product.currentPrice.coerceAtLeast(0L)
            return PriceInsight(
                averagePrice = base,
                lowestPrice = base,
                highestPrice = base,
                diffFromAveragePercent = 0,
                isNearLowestTier = false,
                grade = BuyTimingGrade.COLLECTING,
                headline = "가격 트렌드를 수집 중이에요",
                detail = "하루 이상 가격 기록이 쌓이면 평균가 대비 구매 타이밍을 분석해 드립니다.",
            )
        }

        // Truncate decimals for KRW integer average (원화 소수점 이하 절삭)
        val avg = (validPrices.sum() / validPrices.size).coerceAtLeast(1L)
        val min = validPrices.min()
        val max = validPrices.max()
        val current = product.currentPrice
        val diffPct = (((current - avg).toDouble() / avg.toDouble()) * 100.0).toInt()
        val nearLowest = current <= (min * 103L) / 100L

        return when {
            diffPct <= -5 || (nearLowest && current < avg) -> PriceInsight(
                averagePrice = avg,
                lowestPrice = min,
                highestPrice = max,
                diffFromAveragePercent = diffPct,
                isNearLowestTier = nearLowest,
                grade = BuyTimingGrade.GREAT_DEAL,
                headline = if (nearLowest) "최저가 구간 · 지금 사기 좋아요!" else "평균가보다 ${-diffPct}% 저렴해요",
                detail = "누적 기록 ${validPrices.size}건 기준 평균가 대비 유리한 타이밍입니다.",
            )
            diffPct >= 5 -> PriceInsight(
                averagePrice = avg,
                lowestPrice = min,
                highestPrice = max,
                diffFromAveragePercent = diffPct,
                isNearLowestTier = false,
                grade = BuyTimingGrade.HIGH,
                headline = "평균가보다 ${diffPct}% 높은 편이에요",
                detail = "목표가 알림을 걸어두고 가격 하락을 기다려 보세요.",
            )
            else -> PriceInsight(
                averagePrice = avg,
                lowestPrice = min,
                highestPrice = max,
                diffFromAveragePercent = diffPct,
                isNearLowestTier = nearLowest,
                grade = BuyTimingGrade.FAIR,
                headline = "평소 평균가와 비슷한 수준이에요",
                detail = "누적 기록 ${validPrices.size}건 기준 안정적인 가격대입니다.",
            )
        }
    }
}
