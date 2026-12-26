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

    @Test
    fun parseDocument_doesNotFalsePositiveOutOfStockOnOptionRestockText() {
        val html = """
            <html>
            <head>
              <meta property="og:title" content="[W CONCEPT]" />
              <script type="application/ld+json">
                {
                  "@type": "Product",
                  "name": "캐시미어 블렌드 코트 블랙",
                  "offers": { "price": "257000", "priceCurrency": "KRW", "availability": "https://schema.org/InStock" }
                }
              </script>
            </head>
            <body>
              <div>품절 옵션 재입고 알림 신청</div>
              <footer>일부 상품은 판매종료 될 수 있습니다.</footer>
            </body>
            </html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://m.wconcept.co.kr/Product/301062004")
        val result = HtmlProductExtractor.parseDocument(doc, "https://m.wconcept.co.kr/Product/301062004")

        assertEquals("W컨셉", result.mallName)
        assertEquals("캐시미어 블렌드 코트 블랙", result.title)
        assertEquals(257_000L, result.baseSalePrice)
        assertEquals(ProductStatus.ACTIVE, result.status)
        assertEquals("블랙", result.suggestedOptionText)
    }

    @Test
    fun parseDocument_parsesDecimalMetaPriceForOverseasSites() {
        val html = """
            <html>
            <head>
              <meta property="og:title" content="Vitamin C 1000mg" />
              <meta property="product:price:amount" content="12.50" />
              <meta property="product:price:currency" content="USD" />
            </head>
            <body>In stock</body>
            </html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://kr.iherb.com/pr/vitamin-c/61864")
        val result = HtmlProductExtractor.parseDocument(doc, "https://kr.iherb.com/pr/vitamin-c/61864")

        assertEquals("아이허브", result.mallName)
        assertEquals("USD", result.currencyCode)
        assertEquals(12.50, result.originalCurrencyPrice!!, 0.001)
        assertEquals(18_125L, result.baseSalePrice)
    }

    @Test
    fun detectMallName_mapsAdditionalMallsAndShortRedirectDomains() {
        assertEquals("롯데온", SharePayloadExtractor.detectMallName("https://www.lotteon.com/p/product/LO1"))
        assertEquals("알라딘", SharePayloadExtractor.detectMallName("https://www.aladin.co.kr/shop/wproduct.aspx?ItemId=1"))
        assertEquals("교보문고", SharePayloadExtractor.detectMallName("https://product.kyobobook.co.kr/detail/S001"))
        assertEquals("이케아", SharePayloadExtractor.detectMallName("https://www.ikea.com/kr/ko/p/malm-1/"))
        assertEquals("오늘의집", SharePayloadExtractor.detectMallName("https://ozip.me/abc123"))
        assertEquals("아마존", SharePayloadExtractor.detectMallName("https://a.co/d/abc123"))
    }

    @Test
    fun parseDocument_preservesUnformattedFourPlusDigitMetaAndForeignPrices() {
        val krHtml = """
            <html>
            <head>
              <meta property="og:title" content="무신사 스탠다드 슬랙스" />
              <meta property="product:price:amount" content="39900" />
            </head>
            <body>정상 판매중</body>
            </html>
        """.trimIndent()
        val krResult = HtmlProductExtractor.parseDocument(
            Jsoup.parse(krHtml, "https://www.musinsa.com/products/100"),
            "https://www.musinsa.com/products/100",
        )
        assertEquals(39_900L, krResult.baseSalePrice)

        val usHtml = """
            <html>
            <head>
              <meta property="og:title" content="MacBook Air" />
              <meta property="product:price:currency" content="USD" />
            </head>
            <body>Special deal $1299.99 today</body>
            </html>
        """.trimIndent()
        val usResult = HtmlProductExtractor.parseDocument(
            Jsoup.parse(usHtml, "https://www.amazon.com/dp/B0TEST"),
            "https://www.amazon.com/dp/B0TEST",
        )
        assertEquals(1299.99, usResult.originalCurrencyPrice!!, 0.001)
    }
}
