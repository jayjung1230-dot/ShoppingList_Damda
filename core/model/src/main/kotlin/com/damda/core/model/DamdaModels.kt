package com.damda.core.model

enum class ProductStatus {
    ACTIVE,
    OUT_OF_STOCK,
    DISCONTINUED,
    PARSE_FAILED,
}

enum class PurchaseSourceType {
    WISHLIST,
    MANUAL,
}

enum class AppThemeMode(val label: String) {
    SYSTEM("시스템 설정"),
    LIGHT("라이트"),
    DARK("다크"),
}

data class Folder(
    val id: Long = 0L,
    val name: String,
    val colorHex: Long,
    val iconKey: String,
    val isDefault: Boolean = false,
    val sortOrder: Int = 0,
    val lastUsedAt: Long = 0L,
    val createdAt: Long = 0L,
)

object DefaultFolders {
    val presets: List<Folder> = listOf(
        Folder(name = "패션·의류", colorHex = 0xFF3B5BDB, iconKey = "apparel", isDefault = true, sortOrder = 0),
        Folder(name = "신발·잡화", colorHex = 0xFF5C7CFA, iconKey = "shoes", isDefault = true, sortOrder = 1),
        Folder(name = "디지털·가전", colorHex = 0xFF152242, iconKey = "devices", isDefault = true, sortOrder = 2),
        Folder(name = "가구·인테리어", colorHex = 0xFF2B8A3E, iconKey = "chair", isDefault = true, sortOrder = 3),
        Folder(name = "생활·주방", colorHex = 0xFF0B7285, iconKey = "home", isDefault = true, sortOrder = 4),
        Folder(name = "식품·주류", colorHex = 0xFFD9480F, iconKey = "restaurant", isDefault = true, sortOrder = 5),
        Folder(name = "뷰티·헬스", colorHex = 0xFFC2255C, iconKey = "spa", isDefault = true, sortOrder = 6),
        Folder(name = "취미·여행", colorHex = 0xFF7048E8, iconKey = "luggage", isDefault = true, sortOrder = 7),
        Folder(name = "선물", colorHex = 0xFFE67700, iconKey = "gift", isDefault = true, sortOrder = 8),
        Folder(name = "기타", colorHex = 0xFF647087, iconKey = "more", isDefault = true, sortOrder = 9),
    )
}

data class Product(
    val id: Long = 0L,
    val folderId: Long,
    val url: String,
    val mallName: String,
    val brand: String? = null,
    val title: String,
    val imageUrl: String? = null,
    val initialPrice: Long,
    val currentPrice: Long,
    val lowestPrice: Long = currentPrice,
    val targetPrice: Long? = null,
    val currencyCode: String = "KRW",
    val originalCurrencyPrice: Double? = null,
    val quantity: Int = 1,
    val optionText: String? = null,
    val status: ProductStatus = ProductStatus.ACTIVE,
    val consecutiveFailCount: Int = 0,
    val isPurchased: Boolean = false,
    val memo: String? = null,
    val createdAt: Long,
    val lastCheckedAt: Long,
)

data class ImpulseSavedRecord(
    val id: Long = 0L,
    val title: String,
    val mallName: String,
    val savedAmount: Long,
    val deliberationDays: Int,
    val recordedAt: Long,
)

data class PriceRecord(
    val id: Long = 0L,
    val productId: Long,
    val price: Long,
    val status: ProductStatus,
    val recordedAt: Long,
)

data class PurchaseRecord(
    val id: Long = 0L,
    val productId: Long? = null,
    val folderId: Long? = null,
    val title: String,
    val mallName: String,
    val brand: String? = null,
    val purchasedPrice: Long,
    val originalPrice: Long? = null,
    val quantity: Int = 1,
    val sourceType: PurchaseSourceType,
    val purchasedAt: Long,
    val memo: String? = null,
)

data class ParsedProduct(
    val url: String,
    val mallName: String,
    val brand: String? = null,
    val title: String,
    val imageUrl: String? = null,
    val baseSalePrice: Long? = null,
    val currencyCode: String = "KRW",
    val originalCurrencyPrice: Double? = null,
    val suggestedOptionText: String? = null,
    val status: ProductStatus = ProductStatus.ACTIVE,
    val suggestedCategoryName: String = "기타",
)

enum class SyncIntervalHours(val hours: Long, val label: String) {
    SIX(6L, "6시간마다"),
    TWELVE(12L, "12시간마다"),
    DAILY(24L, "매일"),
    THREE_DAYS(72L, "3일마다"),
}

data class SyncSettings(
    val interval: SyncIntervalHours = SyncIntervalHours.DAILY,
    val wifiOnly: Boolean = false,
    val notifyTargetReached: Boolean = true,
    val notifyPriceDrop: Boolean = true,
    val notifyDiscontinued: Boolean = true,
    val notifyDeliberation: Boolean = true,
    val lastAutoSyncDate: String? = null,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val remoteRulesUrl: String = "",
    val monthlyBudgetLimit: Long = 0L,
)
