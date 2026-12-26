package com.damda.core.data

import com.damda.core.currency.CurrencyCode
import com.damda.core.currency.ExchangeRateStore
import com.damda.core.database.DamdaDatabase
import com.damda.core.database.FolderEntity
import com.damda.core.database.ImpulseSavedEntity
import com.damda.core.database.PriceRecordEntity
import com.damda.core.database.ProductEntity
import com.damda.core.database.PurchaseRecordEntity
import com.damda.core.datastore.DamdaPreferences
import com.damda.core.model.AppThemeMode
import com.damda.core.model.DefaultFolders
import com.damda.core.model.Folder
import com.damda.core.model.ImpulseSavedRecord
import com.damda.core.model.ParsedProduct
import com.damda.core.model.PriceRecord
import com.damda.core.model.Product
import com.damda.core.model.ProductStatus
import com.damda.core.model.PurchaseRecord
import com.damda.core.model.PurchaseSourceType
import com.damda.core.model.SyncIntervalHours
import com.damda.core.model.SyncSettings
import com.damda.core.parser.RemoteParserRulesStore
import com.damda.core.parser.UrlParserEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class SyncAlertEvent(
    val productId: Long,
    val title: String,
    val mallName: String,
    val previousPrice: Long,
    val newPrice: Long,
    val targetReached: Boolean,
    val significantDrop: Boolean,
    val becameDiscontinued: Boolean,
)

data class SyncBatchSummary(
    val checkedCount: Int,
    val updatedCount: Int,
    val alerts: List<SyncAlertEvent>,
)

class DamdaRepository(
    private val database: DamdaDatabase,
    private val preferences: DamdaPreferences,
    private val parserEngine: UrlParserEngine,
) {
    val folders: Flow<List<Folder>> = database.folderDao().observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val activeWishlist: Flow<List<Product>> = database.productDao().observeActiveWishlist().map { list ->
        list.map { it.toDomain() }
    }

    val purchaseRecords: Flow<List<PurchaseRecord>> = database.purchaseRecordDao().observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val impulseSavedRecords: Flow<List<ImpulseSavedRecord>> = database.impulseSavedDao().observeAll().map { list ->
        list.map {
            ImpulseSavedRecord(
                id = it.id,
                title = it.title,
                mallName = it.mallName,
                savedAmount = it.savedAmount,
                deliberationDays = it.deliberationDays,
                recordedAt = it.recordedAt,
            )
        }
    }

    val syncSettings: Flow<SyncSettings> = preferences.settingsFlow

    suspend fun getSyncSettingsOnce(): SyncSettings = preferences.getCurrentSettings()

    suspend fun ensureDefaultFolders() {
        val dao = database.folderDao()
        if (dao.count() == 0) {
            val now = System.currentTimeMillis()
            dao.insertAll(
                DefaultFolders.presets.map {
                    FolderEntity(
                        name = it.name,
                        colorHex = it.colorHex,
                        iconKey = it.iconKey,
                        isDefault = it.isDefault,
                        sortOrder = it.sortOrder,
                        lastUsedAt = 0L,
                        createdAt = now,
                    )
                },
            )
        }
    }

    suspend fun parseSharedContent(text: String?, subject: String? = null): ParsedProduct? =
        parserEngine.parseFromShare(text, subject)

    suspend fun parseUrl(url: String): ParsedProduct = parserEngine.parseUrl(url)

    suspend fun addProduct(product: Product): Long {
        val existing = database.productDao().getByUrl(product.url)
        val targetId = if (existing != null) {
            val prevLowest = existing.lowestPrice.takeIf { it > 0L } ?: existing.currentPrice
            val nextLowest = if (product.currentPrice > 0L && (prevLowest <= 0L || product.currentPrice < prevLowest)) {
                product.currentPrice
            } else {
                prevLowest
            }
            val updated = existing.copy(
                folderId = product.folderId,
                brand = product.brand ?: existing.brand,
                title = product.title,
                imageUrl = product.imageUrl ?: existing.imageUrl,
                currentPrice = product.currentPrice,
                lowestPrice = nextLowest,
                targetPrice = product.targetPrice ?: existing.targetPrice,
                currencyCode = product.currencyCode,
                originalCurrencyPrice = product.originalCurrencyPrice ?: existing.originalCurrencyPrice,
                quantity = product.quantity.coerceAtLeast(1),
                optionText = product.optionText ?: existing.optionText,
                status = product.status.name,
                isPurchased = false,
                lastCheckedAt = product.lastCheckedAt,
            )
            database.productDao().update(updated)
            existing.id
        } else {
            database.productDao().insert(product.toEntity())
        }
        database.folderDao().touchLastUsed(product.folderId, System.currentTimeMillis())
        recordPriceIfNeeded(targetId, product.currentPrice, product.status, product.lastCheckedAt)
        return targetId
    }

    suspend fun updateProduct(product: Product) {
        database.productDao().update(product.toEntity())
        recordPriceIfNeeded(product.id, product.currentPrice, product.status, System.currentTimeMillis())
    }

    suspend fun updateTargetPrice(productId: Long, targetPrice: Long?) {
        val entity = database.productDao().getById(productId) ?: return
        database.productDao().update(entity.copy(targetPrice = targetPrice))
    }

    suspend fun deleteProduct(productId: Long) {
        database.productDao().deleteById(productId)
    }

    suspend fun deleteProductWithImpulseCheck(product: Product, recordAsImpulseSaved: Boolean) {
        val code = CurrencyCode.fromCode(product.currencyCode)
        val effectiveUnitPrice = if (code != CurrencyCode.KRW && product.originalCurrencyPrice != null) {
            ExchangeRateStore.toKrwTruncated(product.originalCurrencyPrice!!, code)
        } else {
            product.currentPrice
        }
        if (recordAsImpulseSaved && effectiveUnitPrice > 0L) {
            val days = ((System.currentTimeMillis() - product.createdAt) / 86_400_000L).toInt().coerceAtLeast(0)
            database.impulseSavedDao().insert(
                ImpulseSavedEntity(
                    title = product.title,
                    mallName = product.mallName,
                    savedAmount = effectiveUnitPrice * product.quantity.coerceAtLeast(1),
                    deliberationDays = days,
                    recordedAt = System.currentTimeMillis(),
                ),
            )
        }
        database.productDao().deleteById(product.id)
    }

    suspend fun deleteAllDiscontinued(): Int = database.productDao().deleteAllDiscontinued()

    suspend fun getTopPriceDropsForWidget(limit: Int = 3): List<Product> {
        return database.productDao().getAllOnce()
            .filter { !it.isPurchased && it.status != ProductStatus.DISCONTINUED.name }
            .map { it.toDomain() }
            .sortedByDescending { p ->
                val drop = if (p.initialPrice > 0) (p.initialPrice - p.currentPrice).toDouble() / p.initialPrice else 0.0
                val tp = p.targetPrice
                val targetBoost = if (tp != null && p.currentPrice in 1..tp) 1.0 else 0.0
                drop + targetBoost
            }
            .take(limit)
    }

    fun observeProduct(productId: Long): Flow<Product?> =
        database.productDao().observeById(productId).map { it?.toDomain() }

    fun observePriceRecords(productId: Long): Flow<List<PriceRecord>> =
        database.priceRecordDao().observeByProductId(productId).map { list ->
            list.map {
                PriceRecord(
                    id = it.id,
                    productId = it.productId,
                    price = it.price,
                    status = runCatching { ProductStatus.valueOf(it.status) }.getOrDefault(ProductStatus.ACTIVE),
                    recordedAt = it.recordedAt,
                )
            }
        }

    suspend fun refreshProduct(productId: Long): SyncAlertEvent? {
        val entity = database.productDao().getById(productId) ?: return null
        return refreshEntity(entity)
    }

    suspend fun refreshAllActiveProducts(): SyncBatchSummary {
        val candidates = database.productDao().getSyncCandidates()
        val alerts = mutableListOf<SyncAlertEvent>()
        var updatedCount = 0
        val lastMallCall = mutableMapOf<String, Long>()

        for (entity in candidates) {
            val prevCall = lastMallCall[entity.mallName]
            if (prevCall != null) {
                val elapsed = System.currentTimeMillis() - prevCall
                if (elapsed < 1500L) delay(1500L - elapsed)
            }
            lastMallCall[entity.mallName] = System.currentTimeMillis()

            val alert = refreshEntity(entity)
            updatedCount++
            if (alert != null) alerts.add(alert)
        }
        preferences.updateLastAutoSyncDate(LocalDate.now().toString())
        return SyncBatchSummary(
            checkedCount = candidates.size,
            updatedCount = updatedCount,
            alerts = alerts,
        )
    }

    private suspend fun refreshEntity(entity: ProductEntity): SyncAlertEvent? {
        val parsed = parserEngine.parseUrl(entity.url)
        val now = System.currentTimeMillis()
        val previousPrice = entity.currentPrice
        val previousStatus = runCatching { ProductStatus.valueOf(entity.status) }.getOrDefault(ProductStatus.ACTIVE)

        if (parsed.status == ProductStatus.PARSE_FAILED) {
            database.productDao().update(
                entity.copy(
                    consecutiveFailCount = entity.consecutiveFailCount + 1,
                    lastCheckedAt = now,
                ),
            )
            return null
        }

        val hasNewPrice = parsed.baseSalePrice != null
        val newPrice = parsed.baseSalePrice ?: previousPrice
        val prevLowest = entity.lowestPrice.takeIf { it > 0L } ?: previousPrice
        val newLowest = if (newPrice > 0L && (prevLowest <= 0L || newPrice < prevLowest)) newPrice else prevLowest
        val updated = entity.copy(
            currentPrice = newPrice,
            lowestPrice = newLowest,
            currencyCode = if (hasNewPrice) parsed.currencyCode else entity.currencyCode,
            originalCurrencyPrice = if (hasNewPrice) {
                parsed.originalCurrencyPrice ?: entity.originalCurrencyPrice
            } else {
                entity.originalCurrencyPrice
            },
            status = parsed.status.name,
            imageUrl = parsed.imageUrl ?: entity.imageUrl,
            brand = parsed.brand ?: entity.brand,
            consecutiveFailCount = 0,
            lastCheckedAt = now,
        )
        database.productDao().update(updated)
        recordPriceIfNeeded(entity.id, newPrice, parsed.status, now)

        val targetPrice = entity.targetPrice
        val targetReached = targetPrice != null &&
            newPrice in 1..targetPrice &&
            (previousPrice == 0L || previousPrice > targetPrice)
        val significantDrop = previousPrice > 0 &&
            newPrice in 1 until previousPrice &&
            ((previousPrice - newPrice).toDouble() / previousPrice.toDouble()) >= 0.05
        val becameDiscontinued = previousStatus != ProductStatus.DISCONTINUED &&
            parsed.status == ProductStatus.DISCONTINUED

        return if (targetReached || significantDrop || becameDiscontinued) {
            SyncAlertEvent(
                productId = entity.id,
                title = entity.title,
                mallName = entity.mallName,
                previousPrice = previousPrice,
                newPrice = newPrice,
                targetReached = targetReached,
                significantDrop = significantDrop,
                becameDiscontinued = becameDiscontinued,
            )
        } else {
            null
        }
    }

    private suspend fun recordPriceIfNeeded(
        productId: Long,
        price: Long,
        status: ProductStatus,
        timestamp: Long,
    ) {
        val latest = database.priceRecordDao().getLatestForProduct(productId)
        val today = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
        val latestDate = latest?.let {
            Instant.ofEpochMilli(it.recordedAt).atZone(ZoneId.systemDefault()).toLocalDate()
        }
        if (latest != null && latestDate == today && latest.price == price && latest.status == status.name) {
            return
        }
        database.priceRecordDao().insert(
            PriceRecordEntity(
                productId = productId,
                price = price,
                status = status.name,
                recordedAt = timestamp,
            ),
        )
    }

    suspend fun completeWishlistPurchase(
        product: Product,
        actualPurchasedPrice: Long,
        quantity: Int = product.quantity.coerceAtLeast(1),
        memo: String? = null,
    ): Long {
        database.productDao().markPurchased(product.id)
        val safeQty = quantity.coerceAtLeast(1)
        return database.purchaseRecordDao().insert(
            PurchaseRecordEntity(
                productId = product.id,
                folderId = product.folderId,
                title = product.title,
                mallName = product.mallName,
                brand = product.brand,
                purchasedPrice = actualPurchasedPrice,
                originalPrice = product.initialPrice * safeQty,
                quantity = safeQty,
                sourceType = PurchaseSourceType.WISHLIST.name,
                purchasedAt = System.currentTimeMillis(),
                memo = memo?.takeIf { it.isNotBlank() },
            ),
        )
    }

    suspend fun addManualPurchase(
        title: String,
        purchasedPrice: Long,
        mallName: String,
        folderId: Long?,
        brand: String? = null,
        quantity: Int = 1,
        purchasedAt: Long = System.currentTimeMillis(),
        memo: String? = null,
    ): Long = database.purchaseRecordDao().insert(
        PurchaseRecordEntity(
            productId = null,
            folderId = folderId,
            title = title.trim(),
            mallName = mallName.trim().ifBlank { "기타" },
            brand = brand?.trim()?.takeIf { it.isNotBlank() },
            purchasedPrice = purchasedPrice,
            originalPrice = null,
            quantity = quantity.coerceAtLeast(1),
            sourceType = PurchaseSourceType.MANUAL.name,
            purchasedAt = purchasedAt,
            memo = memo?.trim()?.takeIf { it.isNotBlank() },
        ),
    )

    suspend fun deletePurchaseRecord(recordId: Long) {
        database.purchaseRecordDao().deleteById(recordId)
    }

    suspend fun createFolder(name: String, colorHex: Long = 0xFF3B5BDB): Long =
        database.folderDao().insert(
            FolderEntity(
                name = name.trim(),
                colorHex = colorHex,
                iconKey = "folder",
                isDefault = false,
                sortOrder = 100,
                lastUsedAt = System.currentTimeMillis(),
                createdAt = System.currentTimeMillis(),
            ),
        )

    suspend fun updateFolder(folder: Folder) {
        database.folderDao().update(
            FolderEntity(
                id = folder.id,
                name = folder.name.trim(),
                colorHex = folder.colorHex,
                iconKey = folder.iconKey,
                isDefault = folder.isDefault,
                sortOrder = folder.sortOrder,
                lastUsedAt = folder.lastUsedAt,
                createdAt = folder.createdAt,
            ),
        )
    }

    suspend fun deleteFolder(folderId: Long) {
        val etcFolder = database.folderDao().findByName("기타")
        if (etcFolder != null && etcFolder.id != folderId) {
            database.productDao().reassignFolder(folderId, etcFolder.id)
            database.purchaseRecordDao().reassignFolder(folderId, etcFolder.id)
        }
        database.folderDao().deleteById(folderId)
    }

    suspend fun updateSyncInterval(interval: SyncIntervalHours) = preferences.updateSyncInterval(interval)
    suspend fun updateWifiOnly(wifiOnly: Boolean) = preferences.updateWifiOnly(wifiOnly)
    suspend fun updateNotifyTargetReached(enabled: Boolean) = preferences.updateNotifyTargetReached(enabled)
    suspend fun updateNotifyPriceDrop(enabled: Boolean) = preferences.updateNotifyPriceDrop(enabled)
    suspend fun updateNotifyDiscontinued(enabled: Boolean) = preferences.updateNotifyDiscontinued(enabled)
    suspend fun updateNotifyDeliberation(enabled: Boolean) = preferences.updateNotifyDeliberation(enabled)
    suspend fun updateLastAutoSyncDate(isoDate: String) = preferences.updateLastAutoSyncDate(isoDate)
    suspend fun updateThemeMode(mode: AppThemeMode) = preferences.updateThemeMode(mode)
    suspend fun updateRemoteRulesUrl(url: String) = preferences.updateRemoteRulesUrl(url)
    suspend fun updateMonthlyBudgetLimit(amount: Long) = preferences.updateMonthlyBudgetLimit(amount)
    suspend fun syncRemoteParserRules(url: String): Int = RemoteParserRulesStore.fetchFromUrl(url)

    suspend fun exportBackupJson(): String {
        val root = JSONObject()
        root.put("version", 2)
        root.put("exportedAt", System.currentTimeMillis())

        val foldersArr = JSONArray()
        database.folderDao().getAllOnce().forEach { f ->
            foldersArr.put(
                JSONObject().apply {
                    put("id", f.id)
                    put("name", f.name)
                    put("colorHex", f.colorHex)
                    put("iconKey", f.iconKey)
                    put("isDefault", f.isDefault)
                    put("sortOrder", f.sortOrder)
                },
            )
        }
        root.put("folders", foldersArr)

        val productsArr = JSONArray()
        database.productDao().getAllOnce().forEach { p ->
            productsArr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("folderId", p.folderId)
                    put("url", p.url)
                    put("mallName", p.mallName)
                    put("brand", p.brand ?: JSONObject.NULL)
                    put("title", p.title)
                    put("imageUrl", p.imageUrl ?: JSONObject.NULL)
                    put("initialPrice", p.initialPrice)
                    put("currentPrice", p.currentPrice)
                    put("lowestPrice", p.lowestPrice)
                    put("targetPrice", p.targetPrice ?: JSONObject.NULL)
                    put("currencyCode", p.currencyCode)
                    put("originalCurrencyPrice", p.originalCurrencyPrice ?: JSONObject.NULL)
                    put("quantity", p.quantity)
                    put("optionText", p.optionText ?: JSONObject.NULL)
                    put("memo", p.memo ?: JSONObject.NULL)
                    put("status", p.status)
                    put("isPurchased", p.isPurchased)
                    put("createdAt", p.createdAt)
                    put("lastCheckedAt", p.lastCheckedAt)
                },
            )
        }
        root.put("products", productsArr)

        val purchasesArr = JSONArray()
        database.purchaseRecordDao().getAllOnce().forEach { r ->
            purchasesArr.put(
                JSONObject().apply {
                    put("title", r.title)
                    put("mallName", r.mallName)
                    put("brand", r.brand ?: JSONObject.NULL)
                    put("folderId", r.folderId ?: JSONObject.NULL)
                    put("purchasedPrice", r.purchasedPrice)
                    put("originalPrice", r.originalPrice ?: JSONObject.NULL)
                    put("quantity", r.quantity)
                    put("sourceType", r.sourceType)
                    put("purchasedAt", r.purchasedAt)
                    put("memo", r.memo ?: JSONObject.NULL)
                },
            )
        }
        root.put("purchaseRecords", purchasesArr)

        val priceRecordsArr = JSONArray()
        database.priceRecordDao().getAllOnce().forEach { pr ->
            priceRecordsArr.put(
                JSONObject().apply {
                    put("productId", pr.productId)
                    put("price", pr.price)
                    put("status", pr.status)
                    put("recordedAt", pr.recordedAt)
                },
            )
        }
        root.put("priceRecords", priceRecordsArr)

        val impulseArr = JSONArray()
        database.impulseSavedDao().getAllOnce().forEach { imp ->
            impulseArr.put(
                JSONObject().apply {
                    put("title", imp.title)
                    put("mallName", imp.mallName)
                    put("savedAmount", imp.savedAmount)
                    put("deliberationDays", imp.deliberationDays)
                    put("recordedAt", imp.recordedAt)
                },
            )
        }
        root.put("impulseSavedRecords", impulseArr)

        return root.toString(2)
    }

    suspend fun importBackupJson(json: String): Int {
        val root = JSONObject(json)
        var importedCount = 0

        // 1. Restore custom folders and map old folderId -> local folderId
        val folderIdMap = mutableMapOf<Long, Long>()
        val foldersArr = root.optJSONArray("folders")
        if (foldersArr != null) {
            for (i in 0 until foldersArr.length()) {
                val obj = foldersArr.getJSONObject(i)
                val oldId = obj.optLong("id", -1L)
                val name = obj.optString("name").trim()
                if (name.isNotBlank()) {
                    val existingFolder = database.folderDao().findByName(name)
                    val localId = existingFolder?.id ?: database.folderDao().insert(
                        FolderEntity(
                            name = name,
                            colorHex = obj.optLong("colorHex", 0xFF3B5BDB),
                            iconKey = obj.optString("iconKey", "folder"),
                            isDefault = obj.optBoolean("isDefault", false),
                            sortOrder = obj.optInt("sortOrder", 100),
                            lastUsedAt = 0L,
                            createdAt = System.currentTimeMillis(),
                        ),
                    )
                    if (oldId > 0L) folderIdMap[oldId] = localId
                }
            }
        }

        // 2. Restore products preserving isPurchased & memo without cascading deletes
        val productIdMap = mutableMapOf<Long, Long>()
        val productsArr = root.optJSONArray("products")
        if (productsArr != null) {
            val defaultFolderId = database.folderDao().findByName("기타")?.id ?: 1L
            for (i in 0 until productsArr.length()) {
                val obj = productsArr.getJSONObject(i)
                val url = obj.optString("url")
                if (url.isNotBlank()) {
                    val oldProductId = obj.optLong("id", -1L)
                    val rawFolderId = obj.optLong("folderId", defaultFolderId)
                    val mappedFolderId = folderIdMap[rawFolderId] ?: defaultFolderId
                    val price = obj.optLong("currentPrice", 0L)
                    val isPurchased = obj.optBoolean("isPurchased", false)
                    val memo = obj.optString("memo").takeIf { it.isNotBlank() && it != "null" }
                    val product = Product(
                        folderId = mappedFolderId,
                        url = url,
                        mallName = obj.optString("mallName", "온라인몰"),
                        brand = obj.optString("brand").takeIf { it.isNotBlank() && it != "null" },
                        title = obj.optString("title", "복원된 상품"),
                        imageUrl = obj.optString("imageUrl").takeIf { it.isNotBlank() && it != "null" },
                        initialPrice = obj.optLong("initialPrice", price),
                        currentPrice = price,
                        lowestPrice = obj.optLong("lowestPrice", price).takeIf { it > 0L } ?: price,
                        targetPrice = if (obj.isNull("targetPrice")) null else obj.optLong("targetPrice"),
                        currencyCode = obj.optString("currencyCode", "KRW").ifBlank { "KRW" },
                        originalCurrencyPrice = if (obj.isNull("originalCurrencyPrice")) null else obj.optDouble("originalCurrencyPrice"),
                        quantity = obj.optInt("quantity", 1).coerceAtLeast(1),
                        optionText = obj.optString("optionText").takeIf { it.isNotBlank() && it != "null" },
                        memo = memo,
                        status = runCatching { ProductStatus.valueOf(obj.optString("status", "ACTIVE")) }
                            .getOrDefault(ProductStatus.ACTIVE),
                        isPurchased = isPurchased,
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        lastCheckedAt = obj.optLong("lastCheckedAt", System.currentTimeMillis()),
                    )
                    val existing = database.productDao().getByUrl(url)
                    val localProductId = if (existing != null) {
                        val nextLowest = listOf(existing.lowestPrice, product.lowestPrice, price)
                            .filter { it > 0L }.minOrNull() ?: price
                        database.productDao().update(
                            existing.copy(
                                folderId = product.folderId,
                                mallName = product.mallName,
                                brand = product.brand ?: existing.brand,
                                title = product.title,
                                imageUrl = product.imageUrl ?: existing.imageUrl,
                                currentPrice = product.currentPrice,
                                lowestPrice = nextLowest,
                                targetPrice = product.targetPrice ?: existing.targetPrice,
                                currencyCode = product.currencyCode,
                                originalCurrencyPrice = product.originalCurrencyPrice ?: existing.originalCurrencyPrice,
                                quantity = product.quantity,
                                optionText = product.optionText ?: existing.optionText,
                                memo = product.memo ?: existing.memo,
                                status = product.status.name,
                                isPurchased = existing.isPurchased || product.isPurchased,
                                lastCheckedAt = product.lastCheckedAt,
                            ),
                        )
                        existing.id
                    } else {
                        database.productDao().insert(product.toEntity())
                    }
                    if (oldProductId > 0L) productIdMap[oldProductId] = localProductId
                    importedCount++
                }
            }
        }

        // 3. Restore price history records (deduplicated)
        val priceRecordsArr = root.optJSONArray("priceRecords")
        if (priceRecordsArr != null) {
            val existingPriceKeys = database.priceRecordDao().getAllOnce()
                .map { "${it.productId}:${it.recordedAt}:${it.price}" }.toHashSet()
            for (i in 0 until priceRecordsArr.length()) {
                val obj = priceRecordsArr.getJSONObject(i)
                val localProductId = productIdMap[obj.optLong("productId", -1L)] ?: continue
                val recordedAt = obj.optLong("recordedAt", 0L)
                val price = obj.optLong("price", 0L)
                val key = "$localProductId:$recordedAt:$price"
                if (existingPriceKeys.add(key)) {
                    database.priceRecordDao().insert(
                        PriceRecordEntity(
                            productId = localProductId,
                            price = price,
                            status = obj.optString("status", ProductStatus.ACTIVE.name),
                            recordedAt = recordedAt,
                        ),
                    )
                }
            }
        }

        // 4. Restore purchase records with mapped folderId (deduplicated)
        val purchasesArr = root.optJSONArray("purchaseRecords")
        if (purchasesArr != null) {
            val existingPurchaseKeys = database.purchaseRecordDao().getAllOnce()
                .map { "${it.title}|${it.mallName}|${it.purchasedAt}|${it.purchasedPrice}" }.toHashSet()
            for (i in 0 until purchasesArr.length()) {
                val obj = purchasesArr.getJSONObject(i)
                val title = obj.optString("title", "구매 이력")
                val mallName = obj.optString("mallName", "기타")
                val purchasedAt = obj.optLong("purchasedAt", System.currentTimeMillis())
                val purchasedPrice = obj.optLong("purchasedPrice", 0L)
                val key = "$title|$mallName|$purchasedAt|$purchasedPrice"
                if (!existingPurchaseKeys.add(key)) continue
                val rawFolderId = if (obj.isNull("folderId")) null else obj.optLong("folderId")
                val mappedFolderId = rawFolderId?.let { folderIdMap[it] ?: it }
                database.purchaseRecordDao().insert(
                    PurchaseRecordEntity(
                        productId = null,
                        folderId = mappedFolderId,
                        title = title,
                        mallName = mallName,
                        brand = obj.optString("brand").takeIf { it.isNotBlank() && it != "null" },
                        purchasedPrice = purchasedPrice,
                        originalPrice = if (obj.isNull("originalPrice")) null else obj.optLong("originalPrice"),
                        quantity = obj.optInt("quantity", 1).coerceAtLeast(1),
                        sourceType = obj.optString("sourceType", PurchaseSourceType.MANUAL.name),
                        purchasedAt = purchasedAt,
                        memo = obj.optString("memo").takeIf { it.isNotBlank() && it != "null" },
                    ),
                )
                importedCount++
            }
        }

        // 5. Restore impulse-saved records (deduplicated)
        val impulseArr = root.optJSONArray("impulseSavedRecords")
        if (impulseArr != null) {
            val existingImpulseKeys = database.impulseSavedDao().getAllOnce()
                .map { "${it.title}|${it.recordedAt}|${it.savedAmount}" }.toHashSet()
            for (i in 0 until impulseArr.length()) {
                val obj = impulseArr.getJSONObject(i)
                val title = obj.optString("title", "고민 후 삭제")
                val recordedAt = obj.optLong("recordedAt", System.currentTimeMillis())
                val savedAmount = obj.optLong("savedAmount", 0L)
                val key = "$title|$recordedAt|$savedAmount"
                if (!existingImpulseKeys.add(key)) continue
                database.impulseSavedDao().insert(
                    ImpulseSavedEntity(
                        title = title,
                        mallName = obj.optString("mallName", "기타"),
                        savedAmount = savedAmount,
                        deliberationDays = obj.optInt("deliberationDays", 0),
                        recordedAt = recordedAt,
                    ),
                )
            }
        }

        return importedCount
    }
}

private fun FolderEntity.toDomain() = Folder(
    id = id,
    name = name,
    colorHex = colorHex,
    iconKey = iconKey,
    isDefault = isDefault,
    sortOrder = sortOrder,
    lastUsedAt = lastUsedAt,
    createdAt = createdAt,
)

private fun ProductEntity.toDomain() = Product(
    id = id,
    folderId = folderId,
    url = url,
    mallName = mallName,
    brand = brand,
    title = title,
    imageUrl = imageUrl,
    initialPrice = initialPrice,
    currentPrice = currentPrice,
    lowestPrice = lowestPrice.takeIf { it > 0L } ?: currentPrice,
    targetPrice = targetPrice,
    currencyCode = currencyCode,
    originalCurrencyPrice = originalCurrencyPrice,
    quantity = quantity.coerceAtLeast(1),
    optionText = optionText,
    status = runCatching { ProductStatus.valueOf(status) }.getOrDefault(ProductStatus.ACTIVE),
    consecutiveFailCount = consecutiveFailCount,
    isPurchased = isPurchased,
    memo = memo,
    createdAt = createdAt,
    lastCheckedAt = lastCheckedAt,
)

private fun Product.toEntity() = ProductEntity(
    id = id,
    folderId = folderId,
    url = url,
    mallName = mallName,
    brand = brand,
    title = title,
    imageUrl = imageUrl,
    initialPrice = initialPrice,
    currentPrice = currentPrice,
    lowestPrice = lowestPrice.takeIf { it > 0L } ?: currentPrice,
    targetPrice = targetPrice,
    currencyCode = currencyCode,
    originalCurrencyPrice = originalCurrencyPrice,
    quantity = quantity.coerceAtLeast(1),
    optionText = optionText,
    status = status.name,
    consecutiveFailCount = consecutiveFailCount,
    isPurchased = isPurchased,
    memo = memo,
    createdAt = createdAt,
    lastCheckedAt = lastCheckedAt,
)

private fun PurchaseRecordEntity.toDomain() = PurchaseRecord(
    id = id,
    productId = productId,
    folderId = folderId,
    title = title,
    mallName = mallName,
    brand = brand,
    purchasedPrice = purchasedPrice,
    originalPrice = originalPrice,
    quantity = quantity.coerceAtLeast(1),
    sourceType = runCatching { PurchaseSourceType.valueOf(sourceType) }.getOrDefault(PurchaseSourceType.MANUAL),
    purchasedAt = purchasedAt,
    memo = memo,
)
