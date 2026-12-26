package com.damda.core.parser

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.junit.Ignore
import org.junit.Test
import java.util.concurrent.TimeUnit

@Ignore("Live network diagnostic test - run manually with --tests")
class LiveUrlParserDiagnosticTest {

    private val testUrls = listOf(
        "Naver SmartStore" to "https://smartstore.naver.com/hirschworkshop/products/2486373165?nl-au=c0fda9f2d2b04b45be657ff588550db5&NaPm=ct%3Dmy4b00wa%7Cci%3Dcheckout%7Ctr%3Dnslsl_myc%7Ctrx%3Dnull%7Chk%3D3fb68fe0a6448e4677fcf954ecef1502fe6cfd6d",
        "Uniqlo KR" to "https://www.uniqlo.com/kr/ko/products/E492179-000/00?colorDisplayCode=56&sizeDisplayCode=005",
        "Nike KR" to "https://www.nike.com/kr/t/나이키-스포츠웨어-클럽-남성-써마-핏-다운-패딩-재킷-7JfQ1Qbe/IB2976-010",
        "Gmarket" to "https://item.gmarket.co.kr/item?goodsCode=4187453617&gate_id=41C21969-061E-4500-B4E9-32705E035E9F",
        "Musinsa" to "https://www.musinsa.com/products/3378514",
    )

    @Test
    fun runLiveParserDiagnostics() = runBlocking {
        val engine = UrlParserEngine()
        val client = OkHttpClient.Builder()
            .followRedirects(true)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

        println("================ LIVE PARSER DIAGNOSTICS ================")
        for ((label, url) in testUrls) {
            println("\n--- [$label] ---")
            val result = engine.parseUrl(url)
            println("  normalizedUrl : ${result.url}")
            println("  mallName      : ${result.mallName}")
            println("  brand         : ${result.brand}")
            println("  title         : ${result.title}")
            println("  baseSalePrice : ${result.baseSalePrice}")
            println("  imageUrl      : ${result.imageUrl?.take(90)}")
            println("  status        : ${result.status}")
            println("  category      : ${result.suggestedCategoryName}")

            // Inspect raw HTTP status & available metadata clues when price or brand is missing
            if (result.baseSalePrice == null || result.brand == null || result.status.name != "ACTIVE") {
                runCatching {
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")
                        .header("Accept-Language", "ko-KR,ko;q=0.9")
                        .build()
                    client.newCall(req).execute().use { res ->
                        val html = res.body?.string().orEmpty()
                        val doc = Jsoup.parse(html, res.request.url.toString())
                        println("  [DEBUG] http=${res.code}, htmlLen=${html.length}, title='${doc.title()}'")
                        val metas = doc.select("meta[property], meta[name]")
                            .mapNotNull { el ->
                                val k = el.attr("property").ifBlank { el.attr("name") }
                                val v = el.attr("content")
                                if (k.contains("og:") || k.contains("price") || k.contains("brand") || k.contains("title") || k.contains("description")) {
                                    "$k=${v.take(80)}"
                                } else null
                            }.take(8)
                        println("  [DEBUG] metas=$metas")
                        val ldCount = doc.select("script[type=application/ld+json]").size
                        println("  [DEBUG] ldJsonCount=$ldCount")
                        val priceHints = Regex(""""(?:salePrice|finalPrice|discountedSalePrice|price|lowPrice|mobileDiscountPrice|goodsPrice|sellPrice|normalPrice)"\s*:\s*"?(\d+)"?""")
                            .findAll(html)
                            .map { "${it.value}" }
                            .distinct()
                            .take(6)
                            .toList()
                        println("  [DEBUG] jsonPriceHints=$priceHints")
                    }
                }.onFailure { e ->
                    println("  [DEBUG] raw fetch error: ${e.javaClass.simpleName}: ${e.message}")
                }
            }
        }
        println("\n=========================================================")
    }
}
