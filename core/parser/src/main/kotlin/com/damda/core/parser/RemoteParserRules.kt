package com.damda.core.parser

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.CopyOnWriteArrayList

data class RemoteMallRule(
    val hostContains: String,
    val priceSelector: String,
    val brandSelector: String? = null,
)

/**
 * Serverless remote parser rule store.
 * Allows fetching updated CSS selector rules from a static JSON URL (e.g. GitHub Raw)
 * so mall layout changes can be patched without a Play Store app update.
 */
object RemoteParserRulesStore {
    private val rules = CopyOnWriteArrayList<RemoteMallRule>()

    fun findMatchingRule(url: String): RemoteMallRule? {
        val lower = url.lowercase()
        return rules.firstOrNull { lower.contains(it.hostContains.lowercase()) }
    }

    fun loadFromJson(json: String): Int {
        val arr = JSONArray(json)
        val parsed = mutableListOf<RemoteMallRule>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val host = obj.optString("hostContains")
            val priceSel = obj.optString("priceSelector")
            if (host.isNotBlank() && priceSel.isNotBlank()) {
                parsed.add(
                    RemoteMallRule(
                        hostContains = host,
                        priceSelector = priceSel,
                        brandSelector = obj.optString("brandSelector").takeIf { it.isNotBlank() && it != "null" },
                    ),
                )
            }
        }
        rules.clear()
        rules.addAll(parsed)
        return parsed.size
    }

    suspend fun fetchFromUrl(url: String, client: OkHttpClient = OkHttpClient()): Int =
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("HTTP ${res.code}")
                val body = res.body?.string().orEmpty()
                loadFromJson(body)
            }
        }
}
