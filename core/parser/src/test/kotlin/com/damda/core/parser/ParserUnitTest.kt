package com.damda.core.parser

import com.damda.core.model.ProductStatus
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ParserUnitTest {

    @Test
    fun extractSharePayload_parsesMusinsaMixedText() {
        val shared = "[무신사] 나이키 에어포스 1 '07 로우 화이트 - 139,000원 https://www.musinsa.com/products/312894?utm_source=share"
        val payload = SharePayloadExtractor.extract(shared)

        assertEquals("https://www.musinsa.com/products/312894?utm_source=share", payload.url)
        assertEquals("무신사", payload.mallHint)
        assertEquals(139_000L, payload.priceHint)
        assertEquals("나이키 에어포스 1 '07 로우 화이트", payload.rawTitle)
        assertEquals("https://www.musinsa.com/products/312894", SharePayloadExtractor.normalizeUrl(payload.url!!))
    }

    @Test
    fun parseDocument_extractsJsonLdBasePriceBrandAndStatus() {
        val html = """
            <html>
            <head>
              <meta property="og:title" content="WH-1000XM5 무선 헤드폰" />
              <meta property="og:image" content="https://img.example.com/xm5.jpg" />
              <script type="application/ld+json">
                {
                  "@type": "Product",
                  "brand": { "@type": "Brand", "name": "소니" },
                  "offers": { "price": "389000", "availability": "https://schema.org/InStock" }
                }
              </script>
            </head>
            <body>정상 판매중</body>
            </html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://www.coupang.com/vp/products/12345")
        val result = HtmlProductExtractor.parseDocument(doc, "https://www.coupang.com/vp/products/12345")

        assertEquals("쿠팡", result.mallName)
        assertEquals("소니", result.brand)
        assertEquals("WH-1000XM5 무선 헤드폰", result.title)
        assertEquals(389_000L, result.baseSalePrice)
        assertEquals(ProductStatus.ACTIVE, result.status)
        assertEquals("디지털·가전", result.suggestedCategoryName)
    }

    @Test
    fun parseDocument_detectsDiscontinuedProduct() {
        val html = "<html><head><title>안내</title></head><body>판매가 종료된 상품입니다.</body></html>"
        val doc = Jsoup.parse(html, "https://ohou.se/productions/999")
        val result = HtmlProductExtractor.parseDocument(doc, "https://ohou.se/productions/999")

        assertEquals(ProductStatus.DISCONTINUED, result.status)
        assertEquals("오늘의집", result.mallName)
        assertNull(result.baseSalePrice)
    }

    @Test
    fun parseDocument_extractsGmarketRenderedSalePriceIgnoringCrossedOutOriginal() {
        val html = """
            <html>
            <head>
              <meta property="og:title" content="순면 무지 티셔츠 3장세트" />
            </head>
            <body>
              <div class="box__price">
                <span class="text__discount">78%</span>
                <del class="text__price-original">56,300원</del>
                <strong class="text__price">12,350원</strong>
                <span>쿠폰가</span>
              </div>
            </body>
            </html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://m.gmarket.co.kr/vi/product/4187453617")
        val result = HtmlProductExtractor.parseDocument(doc, "https://m.gmarket.co.kr/vi/product/4187453617")

        assertEquals("G마켓", result.mallName)
        assertEquals(12_350L, result.baseSalePrice)
        assertEquals("패션·의류", result.suggestedCategoryName)
    }

    @Test
    fun parseDocument_detectsAmazonUsdCurrencyAndConvertsToKrw() {
        val html = """
            <html>
            <head>
              <meta property="og:title" content="Anker Nano Power Bank" />
              <script type="application/ld+json">
                { "@type": "Product", "offers": { "price": "29.99", "priceCurrency": "USD" } }
              </script>
            </head>
            <body><span class="a-price"><span class="a-offscreen">$29.99</span></span></body>
            </html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://www.amazon.com/dp/B0C123456")
        val result = HtmlProductExtractor.parseDocument(doc, "https://www.amazon.com/dp/B0C123456")

        assertEquals("아마존", result.mallName)
        assertEquals("USD", result.currencyCode)
        assertEquals(29.99, result.originalCurrencyPrice!!, 0.001)
        assertEquals(43_485L, result.baseSalePrice)
    }
}
