package com.damda.core.parser

import com.damda.core.currency.CurrencyCode
import com.damda.core.currency.ExchangeRateStore
import com.damda.core.model.ParsedProduct
import com.damda.core.model.ProductStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URI
import java.util.concurrent.TimeUnit

data class SharePayload(
    val url: String?,
    val rawTitle: String?,
    val mallHint: String?,
    val priceHint: Long?,
)

object SharePayloadExtractor {
    private val urlRegex = Regex("""https?://[^\s<>"]+""")
    private val priceRegex = Regex("""(\d{1,3}(?:,\d{3})+)\s*원""")
    private val bracketPrefixRegex = Regex("""^\[[^\]]+]\s*""")

    fun extract(sharedText: String?, sharedSubject: String? = null): SharePayload {
        val combined = listOfNotNull(sharedSubject, sharedText).joinToString("\n").trim()
        val url = urlRegex.find(combined)?.value?.trimEnd('.', ',', ')', ']')
        val priceHint = priceRegex.find(combined)?.groupValues?.getOrNull(1)
            ?.replace(",", "")?.toLongOrNull()
        val cleanedTitle = combined
            .let { if (url != null) it.replace(url, "") else it }
            .lines()
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() && !it.startsWith("쿠팡을 추천합니다") }
            ?.replace(bracketPrefixRegex, "")
            ?.replace(priceRegex, "")
            ?.trim(' ', '-', '|', '/')
            ?.takeIf { it.isNotBlank() }
        val mallHint = url?.let { detectMallName(it) }
        return SharePayload(
            url = url,
            rawTitle = cleanedTitle,
            mallHint = mallHint,
            priceHint = priceHint,
        )
    }

    fun normalizeUrl(rawUrl: String): String {
        return runCatching {
            val uri = URI(rawUrl)
            val query = uri.rawQuery
                ?.split("&")
                ?.filterNot { param ->
                    val key = param.substringBefore("=").lowercase()
                    key.startsWith("utm_") || key in setOf(
                        "fbclid", "gclid", "napm", "nl-au", "src", "spec", "addtag", "ctag", "gate_id",
                    )
                }
                ?.joinToString("&")
                ?.takeIf { it.isNotBlank() }
            URI(uri.scheme, uri.authority, uri.path, query, null).toString()
        }.getOrDefault(rawUrl)
    }

    fun detectMallName(url: String): String {
        val host = runCatching { URI(url).host.orEmpty().lowercase() }.getOrDefault("")
        return when {
            host.contains("coupang") -> "쿠팡"
            host.contains("musinsa") -> "무신사"
            host.contains("29cm") -> "29CM"
            host.contains("ohou.se") || host.contains("ohouse") || host.contains("ozip.me") -> "오늘의집"
            host.contains("oliveyoung") -> "올리브영"
            host.contains("zigzag") -> "지그재그"
            host.contains("naver") -> "네이버"
            host.contains("11st") -> "11번가"
            host.contains("ssg") -> "SSG"
            host.contains("gmarket") -> "G마켓"
            host.contains("auction") -> "옥션"
            host.contains("kream") -> "KREAM"
            host.contains("ably") || host.contains("a-bly") -> "에이블리"
            host.contains("kurly") -> "컬리"
            host.contains("lotteon") -> "롯데온"
            host.contains("wconcept") -> "W컨셉"
            host.contains("aladin") -> "알라딘"
            host.contains("kyobobook") -> "교보문고"
            host.contains("hmall") -> "현대Hmall"
            host.contains("ikea") -> "이케아"
            host.contains("iherb") -> "아이허브"
            host.contains("ebay") -> "이베이"
            host.contains("qoo10") -> "큐텐"
            host.contains("uniqlo") -> "유니클로"
            host.contains("nike") -> "나이키"
            host.contains("adidas") -> "아디다스"
            host.contains("zara") -> "자라"
            host.contains("apple") -> "애플"
            host.contains("samsung") -> "삼성"
            host.contains("aliexpress") -> "알리익스프레스"
            host.contains("temu") -> "테무"
            host.contains("amazon.co.jp") -> "아마존 재팬"
            host.contains("amazon") || host == "a.co" || host == "amzn.to" -> "아마존"
            else -> host.removePrefix("www.").removePrefix("m.").substringBefore('.').ifBlank { "온라인몰" }
        }
    }
}

object CategoryAutoSuggester {
    fun suggest(mallName: String, title: String): String {
        val lower = title.lowercase()
        return when {
            listOf("운동화", "스니커즈", "부츠", "로퍼", "구두", "슬리퍼", "가방", "백팩", "지갑", "모자").any { lower.contains(it) } -> "신발·잡화"
            listOf("헤드폰", "이어폰", "에어팟", "노트북", "모니터", "키보드", "마우스", "아이패드", "청소기", "가습기").any { lower.contains(it) } -> "디지털·가전"
            listOf("소파", "테이블", "의자", "조명", "침대", "러그", "책상", "선반", "커튼").any { lower.contains(it) } || mallName == "오늘의집" -> "가구·인테리어"
            listOf("텀블러", "냄비", "프라이팬", "식기", "세제", "타월", "수건").any { lower.contains(it) } -> "생활·주방"
            listOf("와인", "위스키", "맥주", "커피", "원두", "식품", "과자", "차", "티백").any { lower.contains(it) } || mallName == "컬리" -> "식품·주류"
            listOf("크림", "세럼", "선크림", "향수", "샴푸", "영양제", "비타민", "립").any { lower.contains(it) } || mallName == "올리브영" -> "뷰티·헬스"
            listOf("캐리어", "캠핑", "텐트", "여행", "골프", "러닝", "요가").any { lower.contains(it) } -> "취미·여행"
            listOf(
                "패딩", "재킷", "자켓", "코트", "니트", "스웨터", "셔츠", "티셔츠",
                "후드", "맨투맨", "바지", "팬츠", "청바지", "데님", "원피스", "스커트", "블레이저", "다운", "점퍼",
            ).any { lower.contains(it) } || mallName in setOf("무신사", "29CM", "지그재그", "에이블리", "KREAM", "유니클로", "자라") -> "패션·의류"
            else -> "기타"
        }
    }
}

/**
 * Extracts structured product details (base sale price, brand, availability)
 * from JSON-LD Schema.org blocks, embedded KRW state JSON (e.g. Uniqlo promo/base),
 * Open Graph tags, and Korean mall HTML heuristics.
 */
object HtmlProductExtractor {
    private val jsonLdNameRegex = Regex(""""name"\s*:\s*"([^"]{2,180})"""")
    private val jsonLdPriceRegex = Regex(""""price"\s*:\s*"?(\d+(?:\.\d+)?)"?""")
    private val jsonLdCurrencyRegex = Regex(""""priceCurrency"\s*:\s*"([A-Z]{3})"""")
    private val jsonLdBrandRegex = Regex(""""brand"\s*:\s*(?:\{[^}]*"name"\s*:\s*"([^"]+)"|"([^"]+)")""")
    private val jsonLdAvailabilityRegex = Regex(""""availability"\s*:\s*"([^"]+)"""")
    private val embeddedPromoKrwRegex = Regex(""""promo"\s*:\s*\{\s*"currency"\s*:\s*\{[^{}]*"KRW"[^{}]*\}\s*,\s*"value"\s*:\s*(\d+)""")
    private val embeddedBaseKrwRegex = Regex(""""base"\s*:\s*\{\s*"currency"\s*:\s*\{[^{}]*"KRW"[^{}]*\}\s*,\s*"value"\s*:\s*(\d+)""")
    private val gmarketCouponPriceRegex = Regex("""(?:"|&quot;)coupon_price(?:"|&quot;)\s*:\s*(?:"|&quot;)?(\d+)(?:"|&quot;)?""")
    private val gmarketDcPriceRegex = Regex("""(?:"|&quot;)(?:DCPRICE|promotion_price)(?:"|&quot;)\s*:\s*(?:"|&quot;)?(\d+)(?:"|&quot;)?""")
    private val krwPriceRegex = Regex("""(\d{1,3}(?:,\d{3})+)\s*원""")
    private val foreignPriceRegex = Regex("""(\$|US\$|USD\s*|€|£|¥)\s*(\d{1,3}(?:,\d{3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)""")

    private val titleSuffixCleanups = listOf(
        Regex("""\s*-\s*사이즈\s*&\s*후기\s*\|\s*무신사.*$"""),
        Regex("""\s*\|\s*UNIQLO\s*KR.*$""", RegexOption.IGNORE_CASE),
        Regex("""\s*:\s*네이버\s*스마트스토어.*$"""),
        Regex("""\s*-\s*쿠팡.*$"""),
        Regex("""\s*\|\s*29CM.*$""", RegexOption.IGNORE_CASE),
    )

    private val singleBrandMalls = setOf("유니클로", "나이키", "아디다스", "자라", "애플", "삼성", "이케아")

    private val genericOgTitles = setOf(
        "[w concept]", "w concept", "11번가", "ssg.com", "g마켓", "옥션", "쿠팡", "롯데온", "알라딘", "교보문고",
    )

    private val strongDiscontinuedKeywords = listOf(
        "판매가 종료된 상품", "삭제된 상품", "존재하지 않는 상품", "상품을 찾을 수 없습니다",
    )
    private val weakDiscontinuedKeywords = listOf("판매가 종료", "판매종료", "판매 중지", "판매중지")
    private val strongOutOfStockKeywords = listOf("품절된 상품")
    private val weakOutOfStockKeywords = listOf("일시품절", "일시 품절")

    fun parseDocument(doc: Document, finalUrl: String, fallback: SharePayload? = null): ParsedProduct {
        val mallName = SharePayloadExtractor.detectMallName(finalUrl)
        val rawHtml = doc.outerHtml()
        val remoteRule = RemoteParserRulesStore.findMatchingRule(finalUrl)
        val remoteRulePrice = remoteRule?.let { rule ->
            doc.selectFirst(rule.priceSelector)?.text()
                ?.replace(Regex("[^0-9]"), "")?.toLongOrNull()?.takeIf { it > 0L }
        }
        val remoteRuleBrand = remoteRule?.brandSelector?.let { sel ->
            doc.selectFirst(sel)?.text()?.trim()?.takeIf { it.isNotBlank() }
        }
        val jsonLdRaw = doc.select("script[type=application/ld+json]").joinToString("\n") { it.data() }

        val jsonLdName = jsonLdNameRegex.find(jsonLdRaw)?.groupValues?.getOrNull(1)?.trim()
        val jsonLdPriceDouble = jsonLdPriceRegex.find(jsonLdRaw)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        val jsonLdCurrency = jsonLdCurrencyRegex.find(jsonLdRaw)?.groupValues?.getOrNull(1)
        val metaCurrency = listOf(
            "meta[property=product:price:currency]",
            "meta[property=og:price:currency]",
        ).firstNotNullOfOrNull { doc.selectFirst(it)?.attr("content")?.trim()?.takeIf { c -> c.length == 3 } }

        val jsonLdPrice = jsonLdPriceDouble?.toLong()
        val brandMatch = jsonLdBrandRegex.find(jsonLdRaw)
        val jsonLdBrand = brandMatch?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
            ?: brandMatch?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() }
        val availability = jsonLdAvailabilityRegex.find(jsonLdRaw)?.groupValues?.getOrNull(1).orEmpty()

        val ogTitle = doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
        val ogImage = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()
        val metaPriceDouble = listOf(
            "meta[property=product:price:amount]",
            "meta[property=og:price:amount]",
            "meta[name=twitter:data1]",
        ).firstNotNullOfOrNull { selector ->
            doc.selectFirst(selector)?.attr("content")?.let { parseDecimalAmount(it) }
        }
        val metaPrice = metaPriceDouble?.toLong()
        val metaBrand = doc.selectFirst("meta[property=product:brand]")?.attr("content")?.trim()

        // Embedded mall-specific sale prices (Uniqlo KRW promo/base, Gmarket immediate DC/promotion price first)
        val gmarketPrice = if (mallName == "G마켓") {
            gmarketDcPriceRegex.find(rawHtml)?.groupValues?.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }
                ?: gmarketCouponPriceRegex.find(rawHtml)?.groupValues?.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }
                ?: doc.selectFirst("span.gds-text-red-600.gds-fs-xxl")?.text()
                    ?.replace(Regex("[^0-9]"), "")?.toLongOrNull()?.takeIf { it > 0L }
        } else {
            null
        }
        val embeddedPrice = gmarketPrice
            ?: embeddedPromoKrwRegex.find(rawHtml)?.groupValues?.getOrNull(1)?.toLongOrNull()
            ?: embeddedBaseKrwRegex.find(rawHtml)?.groupValues?.getOrNull(1)?.toLongOrNull()

        // Strip strikethrough / original (list) price elements on a clone so we never pick crossed-out 정가 (e.g. 56,300원)
        val saleDoc = doc.clone()
        saleDoc.select(
            "del, s, strike, [class*=origin], [class*=original], [class*=before], [class*=cancel], [class*=strike], [class*=regular_price], [class*=normal_price]",
        ).remove()

        // Mall-specific price selector fallback (displayed sale price — supports SSR & WebView DOM)
        val selectorPrice = listOf(
            ".price_real",
            "strong.price_real",
            "[class*=price_real]",
            "[class*=text__price]",
            "[class*=box__price] strong",
            "[class*=box__price] em",
            // 29CM / Ohouse / OliveYoung / 11st / SSG selectors
            "[class*=production-selling-header__price] [class*=number]",
            ".price-2 strong",
            ".c_product_price_sale .value",
            ".cdtl_new_price .ssg_price",
            ".total-price strong",
            ".sale-price",
            "[class*=salePrice]",
            "[class*=finalPrice]",
            "[class*=product_price]",
            "[class*=lowest_price]",
            "[class*=price] strong",
            "[class*=price] em",
        ).firstNotNullOfOrNull { selector ->
            saleDoc.select(selector)
                .asSequence()
                .map { it.text().trim() }
                .filterNot { text ->
                    text.contains("배송") || text.contains("적립") || text.contains("포인트") || text.contains("카드")
                }
                .mapNotNull { text ->
                    krwPriceRegex.find(text)?.groupValues?.getOrNull(1)?.replace(",", "")?.toLongOrNull()
                        ?: text.replace(Regex("[^0-9]"), "").toLongOrNull()?.takeIf { it in 500L..100_000_000L }
                }
                .firstOrNull()
        }

        // Last-resort body KRW price scan on saleDoc (excluding crossed-out 정가 & delivery/point lines)
        val saleBodyText = saleDoc.body().text()
        val bodyFallbackPrice = if (jsonLdPrice == null && metaPrice == null && embeddedPrice == null && selectorPrice == null) {
            krwPriceRegex.findAll(saleBodyText)
                .mapNotNull { match ->
                    val start = (match.range.first - 14).coerceAtLeast(0)
                    val prefix = saleBodyText.substring(start, match.range.first)
                    if (listOf("배송", "적립", "무료", "카드", "포인트").any { prefix.contains(it) }) {
                        null
                    } else {
                        match.groupValues[1].replace(",", "").toLongOrNull()?.takeIf { it in 1_000L..100_000_000L }
                    }
                }
                .firstOrNull()
        } else {
            null
        }

        val meaningfulOgTitle = ogTitle?.takeIf { it.isNotBlank() && it.lowercase() !in genericOgTitles }
        val rawTitle = meaningfulOgTitle
            ?: jsonLdName?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("h1")?.text()?.trim()?.takeIf { it.length in 2..160 }
            ?: doc.title().takeIf { it.isNotBlank() }
            ?: fallback?.rawTitle
            ?: "상품명 입력 필요"
        val cleanTitle = cleanTitle(rawTitle)

        // Foreign currency detection (Amazon / AliExpress / Temu / iHerb) from currency metadata or price symbol
        val detectedCurrency = detectCurrency(
            explicitCode = jsonLdCurrency ?: metaCurrency,
            finalUrl = finalUrl,
            saleDoc = saleDoc,
        )

        val foreignAmount = if (detectedCurrency != CurrencyCode.KRW) {
            jsonLdPriceDouble
                ?: metaPriceDouble
                ?: listOf(
                    ".a-price .a-offscreen",
                    "#priceblock_ourprice",
                    "#priceblock_dealprice",
                    "[class*=price--current]",
                    "[class*=sale-price]",
                ).firstNotNullOfOrNull { sel ->
                    saleDoc.selectFirst(sel)?.text()?.let { parseDecimalAmount(it) }
                }
                ?: foreignPriceRegex.find(saleBodyText)?.groupValues?.getOrNull(2)
                    ?.replace(",", "")?.toDoubleOrNull()
        } else {
            null
        }

        val krwBasePrice = if (detectedCurrency != CurrencyCode.KRW) {
            foreignAmount?.let { ExchangeRateStore.toKrwTruncated(it, detectedCurrency) }
        } else {
            remoteRulePrice
                ?: gmarketPrice
                ?: jsonLdPrice
                ?: metaPrice
                ?: embeddedPrice
                ?: selectorPrice
                ?: bodyFallbackPrice
                ?: fallback?.priceHint
        }

        val status = detectStatus(availability, doc, hasPrice = krwBasePrice != null && krwBasePrice > 0L)

        val brand = remoteRuleBrand
            ?: jsonLdBrand
            ?: metaBrand?.takeIf { it.isNotBlank() }
            ?: if (mallName in singleBrandMalls) mallName else null

        return ParsedProduct(
            url = SharePayloadExtractor.normalizeUrl(finalUrl),
            mallName = mallName,
            brand = brand,
            title = cleanTitle,
            imageUrl = ogImage?.takeIf { it.isNotBlank() },
            baseSalePrice = krwBasePrice,
            currencyCode = detectedCurrency.name,
            originalCurrencyPrice = if (detectedCurrency != CurrencyCode.KRW) foreignAmount else null,
            suggestedOptionText = detectColorKeyword(cleanTitle),
            status = status,
            suggestedCategoryName = CategoryAutoSuggester.suggest(mallName, cleanTitle),
        )
    }

    private val colorKeywords = listOf(
        "블랙", "화이트", "아이보리", "그레이", "차콜", "네이비", "베이지", "오트밀",
        "브라운", "카키", "올리브", "그린", "블루", "스카이블루", "레드", "버건디",
        "핑크", "옐로우", "오렌지", "퍼플", "실버", "골드", "크림",
        "Black", "White", "Gray", "Grey", "Navy", "Beige", "Brown", "Silver", "Gold",
    )

    private fun detectColorKeyword(title: String): String? {
        return colorKeywords.firstOrNull { kw -> title.contains(kw, ignoreCase = true) }
    }

    private fun detectCurrency(explicitCode: String?, finalUrl: String, saleDoc: Document): CurrencyCode {
        if (!explicitCode.isNullOrBlank()) return CurrencyCode.fromCode(explicitCode)
        val priceText = saleDoc.selectFirst(".a-price .a-offscreen, [class*=price--current], [class*=price]")?.text().orEmpty()
        return when {
            priceText.contains("원") || priceText.contains("₩") -> CurrencyCode.KRW
            priceText.contains("$") || priceText.contains("USD") -> CurrencyCode.USD
            priceText.contains("€") -> CurrencyCode.EUR
            priceText.contains("£") -> CurrencyCode.GBP
            priceText.contains("¥") && finalUrl.contains(".co.jp") -> CurrencyCode.JPY
            finalUrl.contains("amazon.co.jp") -> CurrencyCode.JPY
            finalUrl.contains("amazon.co.uk") -> CurrencyCode.GBP
            finalUrl.contains("amazon.de") -> CurrencyCode.EUR
            finalUrl.contains("amazon.com") -> CurrencyCode.USD
            else -> CurrencyCode.KRW
        }
    }

    private fun parseDecimalAmount(text: String): Double? =
        Regex("""(\d{1,3}(?:,\d{3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)""")
            .find(text)?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()

    private fun cleanTitle(raw: String): String {
        var result = raw.trim()
        for (regex in titleSuffixCleanups) {
            result = result.replace(regex, "")
        }
        return result.trim()
    }

    private fun detectStatus(availability: String, doc: Document, hasPrice: Boolean): ProductStatus {
        val availLower = availability.lowercase()
        if (availLower.contains("instock")) return ProductStatus.ACTIVE
        if (availLower.contains("discontinued")) return ProductStatus.DISCONTINUED
        if (availLower.contains("outofstock")) return ProductStatus.OUT_OF_STOCK

        val mainDoc = doc.clone()
        mainDoc.select("script, style, footer, nav, [class*=recommend], [class*=related], [class*=footer], [class*=banner]").remove()
        val mainText = mainDoc.body().text().lowercase()
        return when {
            strongDiscontinuedKeywords.any { mainText.contains(it) } -> ProductStatus.DISCONTINUED
            !hasPrice && weakDiscontinuedKeywords.any { mainText.contains(it) } -> ProductStatus.DISCONTINUED
            strongOutOfStockKeywords.any { mainText.contains(it) } -> ProductStatus.OUT_OF_STOCK
            !hasPrice && weakOutOfStockKeywords.any { mainText.contains(it) } -> ProductStatus.OUT_OF_STOCK
            else -> ProductStatus.ACTIVE
        }
    }
}

class UrlParserEngine(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build(),
    private val webViewFetcher: WebViewHtmlFetcher? = null,
) {
    suspend fun parseFromShare(sharedText: String?, sharedSubject: String? = null): ParsedProduct? =
        withContext(Dispatchers.IO) {
            val payload = SharePayloadExtractor.extract(sharedText, sharedSubject)
            val targetUrl = payload.url ?: return@withContext null
            parseUrl(targetUrl, payload)
        }

    suspend fun parseUrl(url: String, fallback: SharePayload? = null): ParsedProduct =
        withContext(Dispatchers.IO) {
            val cleanedRequestUrl = SharePayloadExtractor.normalizeUrl(url)
            val stage1 = parseViaHttp(cleanedRequestUrl, fallback)

            val needsWebViewFallback = webViewFetcher != null &&
                stage1.status != ProductStatus.DISCONTINUED &&
                (stage1.baseSalePrice == null || stage1.status == ProductStatus.PARSE_FAILED)

            if (!needsWebViewFallback) return@withContext stage1

            val rendered = runCatching { webViewFetcher!!.fetchRenderedHtml(cleanedRequestUrl) }.getOrNull()
                ?: return@withContext stage1

            if (isLoginRedirect(rendered.finalUrl)) return@withContext stage1

            val stage2Doc = Jsoup.parse(rendered.html, rendered.finalUrl)
            val stage2 = HtmlProductExtractor.parseDocument(stage2Doc, rendered.finalUrl, fallback)
            mergeResults(stage1, stage2)
        }

    private fun parseViaHttp(cleanedRequestUrl: String, fallback: SharePayload?): ParsedProduct {
        val request = Request.Builder()
            .url(cleanedRequestUrl)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
            )
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "ko-KR,ko;q=0.9,en-US;q=0.8")
            .build()

        return runCatching {
            client.newCall(request).execute().use { response ->
                val finalUrl = SharePayloadExtractor.normalizeUrl(response.request.url.toString())
                val mallName = SharePayloadExtractor.detectMallName(finalUrl)

                if (response.code == 404 || response.code == 410) {
                    val title = fallback?.rawTitle ?: "판매 중지된 상품"
                    return ParsedProduct(
                        url = cleanedRequestUrl,
                        mallName = mallName,
                        title = title,
                        baseSalePrice = fallback?.priceHint,
                        status = ProductStatus.DISCONTINUED,
                        suggestedCategoryName = CategoryAutoSuggester.suggest(mallName, title),
                    )
                }

                if (response.code == 401 || response.code == 403 || response.code == 429 ||
                    response.code >= 500 || isLoginRedirect(finalUrl)
                ) {
                    val title = fallback?.rawTitle ?: "상품 정보 확인 필요"
                    return ParsedProduct(
                        url = cleanedRequestUrl,
                        mallName = mallName,
                        title = title,
                        baseSalePrice = fallback?.priceHint,
                        status = ProductStatus.PARSE_FAILED,
                        suggestedCategoryName = CategoryAutoSuggester.suggest(mallName, title),
                    )
                }

                val html = response.body?.string().orEmpty()
                val doc = Jsoup.parse(html, finalUrl)
                HtmlProductExtractor.parseDocument(doc, finalUrl, fallback)
            }
        }.getOrElse {
            val mallName = fallback?.mallHint ?: SharePayloadExtractor.detectMallName(cleanedRequestUrl)
            val title = fallback?.rawTitle ?: "상품 정보 확인 필요"
            ParsedProduct(
                url = cleanedRequestUrl,
                mallName = mallName,
                title = title,
                baseSalePrice = fallback?.priceHint,
                status = ProductStatus.PARSE_FAILED,
                suggestedCategoryName = CategoryAutoSuggester.suggest(mallName, title),
            )
        }
    }

    private fun isLoginRedirect(url: String): Boolean =
        url.contains("nidlogin") || url.contains("nid.naver.com") || url.contains("/login")

    private fun isShortRedirectUrl(url: String): Boolean {
        val host = runCatching { URI(url).host.orEmpty().lowercase() }.getOrDefault("")
        return host in setOf("ozip.me", "a.co", "amzn.to", "11st.kr", "naver.me", "s.gmarket.co.kr", "s.click.aliexpress.com", "link.coupang.com")
    }

    private fun mergeResults(stage1: ParsedProduct, stage2: ParsedProduct): ParsedProduct {
        val useStage2Identity = stage1.status == ProductStatus.PARSE_FAILED || isShortRedirectUrl(stage1.url)
        val mergedUrl = if (useStage2Identity && stage2.url.isNotBlank()) stage2.url else stage1.url
        val mergedMall = if (useStage2Identity && stage2.mallName.isNotBlank()) stage2.mallName else stage1.mallName
        val stage1TitleInvalid = stage1.status == ProductStatus.PARSE_FAILED ||
            stage1.title == "상품 정보 확인 필요" ||
            stage1.title == "상품명 입력 필요"
        val mergedTitle = if (!stage1TitleInvalid) {
            stage1.title
        } else {
            stage2.title
        }
        val useStage2Price = stage1.baseSalePrice == null || stage1.status == ProductStatus.PARSE_FAILED
        return ParsedProduct(
            url = mergedUrl,
            mallName = mergedMall,
            brand = stage1.brand ?: stage2.brand,
            title = mergedTitle,
            imageUrl = stage1.imageUrl ?: stage2.imageUrl,
            baseSalePrice = if (useStage2Price) stage2.baseSalePrice else stage1.baseSalePrice,
            currencyCode = if (useStage2Price) stage2.currencyCode else stage1.currencyCode,
            originalCurrencyPrice = if (useStage2Price) stage2.originalCurrencyPrice else stage1.originalCurrencyPrice,
            suggestedOptionText = stage1.suggestedOptionText ?: stage2.suggestedOptionText,
            status = if (useStage2Price) stage2.status else stage1.status,
            suggestedCategoryName = CategoryAutoSuggester.suggest(mergedMall, mergedTitle),
        )
    }
}
