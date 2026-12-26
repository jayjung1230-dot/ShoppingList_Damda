package com.damda.core.analytics

import com.damda.core.model.PriceRecord
import com.damda.core.model.Product
import com.damda.core.model.ProductStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PriceInsightAnalyzerTest {

    private fun sampleProduct(currentPrice: Long) = Product(
        id = 1L,
        folderId = 1L,
        url = "https://www.musinsa.com/products/1",
        mallName = "무신사",
        title = "패딩",
        initialPrice = 100_000L,
        currentPrice = currentPrice,
        createdAt = 0L,
        lastCheckedAt = 0L,
    )

    @Test
    fun analyze_returnsGreatDealWhenBelowAverageAndNearLowest() {
        val records = listOf(100_000L, 98_000L, 95_000L, 84_000L).mapIndexed { idx, price ->
            PriceRecord(id = idx.toLong(), productId = 1L, price = price, status = ProductStatus.ACTIVE, recordedAt = idx.toLong())
        }
        val insight = PriceInsightAnalyzer.analyze(sampleProduct(84_000L), records)

        assertEquals(BuyTimingGrade.GREAT_DEAL, insight.grade)
        assertTrue(insight.isNearLowestTier)
        assertTrue(insight.diffFromAveragePercent <= -10)
    }

    @Test
    fun analyze_returnsCollectingWhenSingleRecord() {
        val records = listOf(
            PriceRecord(id = 1L, productId = 1L, price = 50_000L, status = ProductStatus.ACTIVE, recordedAt = 1L),
        )
        val insight = PriceInsightAnalyzer.analyze(sampleProduct(50_000L), records)
        assertEquals(BuyTimingGrade.COLLECTING, insight.grade)
    }
}
