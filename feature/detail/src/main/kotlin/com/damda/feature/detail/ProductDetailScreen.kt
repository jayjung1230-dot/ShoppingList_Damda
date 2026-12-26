package com.damda.feature.detail

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.damda.core.analytics.BuyTimingGrade
import com.damda.core.analytics.PriceInsightAnalyzer
import com.damda.core.data.DamdaRepository
import com.damda.core.data.SyncAlertEvent
import com.damda.core.model.PriceRecord
import com.damda.core.model.Product
import com.damda.core.model.ProductStatus
import com.damda.core.model.SyncSettings
import com.damda.core.ui.format.DamdaFormatters
import com.damda.core.ui.format.KrwNumberVisualTransformation
import com.damda.core.ui.theme.DamdaColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.concurrent.TimeUnit

private enum class PriceChartRange(val label: String, val days: Long?) {
    WEEK("주간", 7L),
    MONTH("월간", 30L),
    ALL("전체", null),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductDetailScreen(
    repository: DamdaRepository,
    productId: Long,
    onBack: () -> Unit,
    onRequestNotificationPermission: () -> Unit = {},
    onScheduleDeliberationReminder: (Product, Int) -> Unit = { _, _ -> },
    onSyncAlert: (SyncAlertEvent) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val product by repository.observeProduct(productId).collectAsState(initial = null)
    val allRecords by repository.observePriceRecords(productId).collectAsState(initial = emptyList())
    val folders by repository.folders.collectAsState(initial = emptyList())
    val settings by repository.syncSettings.collectAsState(initial = SyncSettings())
    val purchases by repository.purchaseRecords.collectAsState(initial = emptyList())

    val thisMonthSpent = remember(purchases) {
        val nowYm = YearMonth.now()
        val zone = ZoneId.systemDefault()
        purchases.filter {
            YearMonth.from(Instant.ofEpochMilli(it.purchasedAt).atZone(zone).toLocalDate()) == nowYm
        }.sumOf { it.purchasedPrice }
    }

    var selectedRange by remember { mutableStateOf(PriceChartRange.MONTH) }
    var isRefreshing by remember { mutableStateOf(false) }
    var showTargetDialog by remember { mutableStateOf(false) }
    var showPurchaseDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var scheduledTimerDays by remember { mutableStateOf<Int?>(null) }

    // Return-from-mall purchase prompt
    var visitedExternalSite by remember { mutableStateOf(false) }
    var showReturnPurchaseBanner by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && visitedExternalSite) {
                visitedExternalSite = false
                showReturnPurchaseBanner = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val currentProduct = product
    if (currentProduct == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val filteredRecords = remember(allRecords, selectedRange) {
        val days = selectedRange.days ?: return@remember allRecords
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days)
        allRecords.filter { it.recordedAt >= cutoff }.ifEmpty { allRecords.takeLast(1) }
    }

    val minPrice = filteredRecords.minOfOrNull { it.price } ?: currentProduct.currentPrice
    val maxPrice = filteredRecords.maxOfOrNull { it.price } ?: currentProduct.currentPrice
    val priceDiff = currentProduct.currentPrice - currentProduct.initialPrice
    val priceInsight = remember(currentProduct, allRecords) {
        PriceInsightAnalyzer.analyze(currentProduct, allRecords)
    }
    val deliberationDays = ((System.currentTimeMillis() - currentProduct.createdAt) / 86_400_000L).toInt().coerceAtLeast(0)
    val isAllTimeLow = currentProduct.currentPrice in 1..currentProduct.lowestPrice &&
        currentProduct.currentPrice < currentProduct.initialPrice

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "뒤로")
                }
                Text(
                    text = "상품 상세",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { showEditDialog = true }) {
                    Icon(Icons.Outlined.Edit, contentDescription = "상품 정보 편집")
                }
                if (isRefreshing) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    IconButton(
                        onClick = {
                            scope.launch {
                                isRefreshing = true
                                val alert = repository.refreshProduct(currentProduct.id)
                                if (alert != null) onSyncAlert(alert)
                                isRefreshing = false
                            }
                        },
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "가격 새로고침")
                    }
                }
                IconButton(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "[${currentProduct.mallName}] ${currentProduct.title} (${DamdaFormatters.formatKrw(currentProduct.currentPrice)})\n${currentProduct.url}",
                            )
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "상품 공유하기"))
                    },
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = "공유하기")
                }
                IconButton(onClick = { showDeleteDialog = true }) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "삭제", tint = MaterialTheme.colorScheme.error)
                }
            }
        }

        // Return-from-mall Purchase Prompt Banner
        if (showReturnPurchaseBanner) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "방금 보신 상품을 구매하셨나요?",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row {
                        TextButton(
                            onClick = {
                                showReturnPurchaseBanner = false
                                showPurchaseDialog = true
                            },
                        ) {
                            Text("구매 기록", fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { showReturnPurchaseBanner = false }) {
                            Text("닫기")
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
            // Product Summary Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!currentProduct.imageUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = currentProduct.imageUrl,
                            contentDescription = currentProduct.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(14.dp)),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.ShoppingBag, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = listOfNotNull(currentProduct.mallName, currentProduct.brand).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "D+${deliberationDays}일 고민 중",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Text(
                            text = currentProduct.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = if (currentProduct.status == ProductStatus.DISCONTINUED) {
                                    "판매 중지됨"
                                } else {
                                    DamdaFormatters.formatNativeProductPrice(currentProduct)
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (currentProduct.status == ProductStatus.DISCONTINUED) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                            if (currentProduct.status != ProductStatus.DISCONTINUED) {
                                DamdaFormatters.formatTodayKrwEquivalent(currentProduct)?.let { approxKrw ->
                                    Text(
                                        text = "$approxKrw (당일 환율)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                            if (isAllTimeLow) {
                                Text(
                                    text = "역대 최저가",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DamdaColors.SuccessMint,
                                    fontWeight = FontWeight.Bold,
                                )
                            } else if (priceDiff < 0) {
                                Text(
                                    text = "최초 대비 ${DamdaFormatters.formatKrw(priceDiff)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DamdaColors.SuccessMint,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        Text(
                            text = "기본 할인 적용가(1개 단가) · 마지막 확인 ${DamdaFormatters.formatFullDate(currentProduct.lastCheckedAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 4.dp),
                        ) {
                            currentProduct.optionText?.takeIf { it.isNotBlank() }?.let { opt ->
                                Text(
                                    text = "옵션: $opt",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(
                                text = "수량",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(
                                onClick = {
                                    if (currentProduct.quantity > 1) {
                                        scope.launch {
                                            repository.updateProduct(currentProduct.copy(quantity = currentProduct.quantity - 1))
                                        }
                                    }
                                },
                                enabled = currentProduct.quantity > 1,
                            ) { Text("-") }
                            Text(
                                text = "${currentProduct.quantity}개",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            TextButton(
                                onClick = {
                                    if (currentProduct.quantity < 99) {
                                        scope.launch {
                                            repository.updateProduct(currentProduct.copy(quantity = currentProduct.quantity + 1))
                                        }
                                    }
                                },
                            ) { Text("+") }
                        }
                    }
                }
            }

            // Optional Memo Card
            if (!currentProduct.memo.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "내 메모",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = currentProduct.memo!!,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }

            // Price Timing Insight Card (:core:analytics)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "가격 타이밍 인사이트",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = priceInsight.headline,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = when (priceInsight.grade) {
                            BuyTimingGrade.GREAT_DEAL -> DamdaColors.SuccessMint
                            BuyTimingGrade.HIGH -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                    )
                    Text(
                        text = priceInsight.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (priceInsight.grade != BuyTimingGrade.COLLECTING) {
                        Text(
                            text = "누적 평균가 ${DamdaFormatters.formatKrw(priceInsight.averagePrice)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            // Price Trend Chart Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "가격 변동 트렌드",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PriceChartRange.entries.forEach { range ->
                                FilterChip(
                                    selected = selectedRange == range,
                                    onClick = { selectedRange = range },
                                    label = { Text(range.label) },
                                )
                            }
                        }
                    }

                    PriceTrendLineChart(
                        records = filteredRecords,
                        targetPrice = currentProduct.targetPrice,
                        lineColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatPill("최저가", DamdaFormatters.formatKrw(minPrice), DamdaColors.SuccessMint, Modifier.weight(1f))
                        StatPill("최고가", DamdaFormatters.formatKrw(maxPrice), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                        StatPill("최초 저장", DamdaFormatters.formatKrw(currentProduct.initialPrice), MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
                    }
                }
            }

            // Target Price Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "목표가 알림",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = currentProduct.targetPrice?.let { "${DamdaFormatters.formatKrw(it)} 이하 시 알림" }
                                ?: "목표가가 설정되지 않았습니다",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    TextButton(onClick = { showTargetDialog = true }) {
                        Text(if (currentProduct.targetPrice == null) "설정" else "변경")
                    }
                }
            }

            // Monthly Budget Impact Card (when monthlyBudgetLimit > 0)
            if (settings.monthlyBudgetLimit > 0L) {
                val totalOrderAmount = DamdaFormatters.effectiveKrwUnitPrice(currentProduct) * currentProduct.quantity
                val remainingBefore = settings.monthlyBudgetLimit - thisMonthSpent
                val remainingAfter = remainingBefore - totalOrderAmount
                val isOverBudget = remainingAfter < 0L
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "이번 달 쇼핑 예산 연동",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (isOverBudget) {
                                "구매 시 이번 달 예산을 ${DamdaFormatters.formatKrw(-remainingAfter)} 초과합니다"
                            } else {
                                "구매 후 이번 달 예산이 ${DamdaFormatters.formatKrw(remainingAfter)} 남아요"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isOverBudget) MaterialTheme.colorScheme.error else DamdaColors.SuccessMint,
                        )
                        Text(
                            text = "이번 달 사용 ${DamdaFormatters.formatKrw(thisMonthSpent)} / 한도 ${DamdaFormatters.formatKrw(settings.monthlyBudgetLimit)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Cooling-off / Deliberation Timer Card (3 days / 7 days)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "다시 생각하기 알림 (충동구매 방지)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = scheduledTimerDays?.let { "${it}일 뒤 스마트폰 알림으로 다시 물어볼게요!" }
                            ?: "목표가 알림과는 별개로, 며칠 뒤에도 여전히 필요한지 스마트폰 알림으로 다시 알려드립니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (scheduledTimerDays != null) DamdaColors.SuccessMint else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (scheduledTimerDays != null) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 3, 7).forEach { days ->
                            FilterChip(
                                selected = scheduledTimerDays == days,
                                onClick = {
                                    onRequestNotificationPermission()
                                    onScheduleDeliberationReminder(currentProduct, days)
                                    scheduledTimerDays = days
                                },
                                label = { Text("${days}일 뒤") },
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            }
        }

        // Bottom Pinned Action Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        visitedExternalSite = true
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentProduct.url)))
                        }
                    },
                    enabled = currentProduct.status != ProductStatus.DISCONTINUED,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("사이트 이동")
                }
                Button(
                    onClick = { showPurchaseDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("구매 완료", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showEditDialog) {
        var editTitle by remember { mutableStateOf(currentProduct.title) }
        var editBrand by remember { mutableStateOf(currentProduct.brand.orEmpty()) }
        var editMall by remember { mutableStateOf(currentProduct.mallName) }
        var editPrice by remember { mutableStateOf(currentProduct.currentPrice.toString()) }
        var editOption by remember { mutableStateOf(currentProduct.optionText.orEmpty()) }
        var editMemo by remember { mutableStateOf(currentProduct.memo.orEmpty()) }
        var editFolderId by remember { mutableStateOf(currentProduct.folderId) }

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("상품 정보 편집") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text("상품명") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = editMall,
                        onValueChange = { editMall = it },
                        label = { Text("판매처") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = editBrand,
                        onValueChange = { editBrand = it },
                        label = { Text("브랜드 (선택)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = editPrice,
                        onValueChange = { editPrice = it.filter(Char::isDigit) },
                        label = { Text("현재 가격 (원)") },
                        visualTransformation = KrwNumberVisualTransformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = editOption,
                        onValueChange = { editOption = it },
                        label = { Text("색상·옵션 (선택)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = editMemo,
                        onValueChange = { editMemo = it },
                        label = { Text("메모 (선택)") },
                        singleLine = true,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        folders.forEach { folder ->
                            FilterChip(
                                selected = editFolderId == folder.id,
                                onClick = { editFolderId = folder.id },
                                label = { Text(folder.name) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updatedPrice = editPrice.toLongOrNull() ?: currentProduct.currentPrice
                        val priceManuallyChanged = updatedPrice != currentProduct.currentPrice
                        scope.launch {
                            repository.updateProduct(
                                currentProduct.copy(
                                    title = editTitle.trim().ifBlank { currentProduct.title },
                                    brand = editBrand.trim().takeIf { it.isNotBlank() },
                                    mallName = editMall.trim().ifBlank { currentProduct.mallName },
                                    currentPrice = updatedPrice,
                                    lowestPrice = minOf(currentProduct.lowestPrice, updatedPrice),
                                    currencyCode = if (priceManuallyChanged) "KRW" else currentProduct.currencyCode,
                                    originalCurrencyPrice = if (priceManuallyChanged) null else currentProduct.originalCurrencyPrice,
                                    folderId = editFolderId,
                                    optionText = editOption.trim().takeIf { it.isNotBlank() },
                                    memo = editMemo.trim().takeIf { it.isNotBlank() },
                                ),
                            )
                            showEditDialog = false
                        }
                    },
                ) { Text("저장") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("취소") }
            },
        )
    }

    if (showTargetDialog) {
        var input by remember { mutableStateOf(currentProduct.targetPrice?.toString().orEmpty()) }
        AlertDialog(
            onDismissRequest = { showTargetDialog = false },
            title = { Text("목표가 설정") },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.filter(Char::isDigit) },
                    label = { Text("목표 가격 (원, 비우면 해제)") },
                    visualTransformation = KrwNumberVisualTransformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val newTarget = input.toLongOrNull()
                        if (newTarget != null) onRequestNotificationPermission()
                        scope.launch {
                            repository.updateTargetPrice(currentProduct.id, newTarget)
                            showTargetDialog = false
                        }
                    },
                ) {
                    Text("저장")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTargetDialog = false }) { Text("취소") }
            },
        )
    }

    if (showPurchaseDialog) {
        val defaultTotal = DamdaFormatters.effectiveKrwUnitPrice(currentProduct) * currentProduct.quantity
        var actualPriceText by remember { mutableStateOf(defaultTotal.toString()) }
        var memo by remember { mutableStateOf(currentProduct.memo.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showPurchaseDialog = false },
            title = { Text("구매 완료 기록 (${currentProduct.quantity}개)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "소비 리포트에 구매 이력이 기록되고 절약 금액이 자동 계산됩니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = actualPriceText,
                        onValueChange = { actualPriceText = it.filter(Char::isDigit) },
                        label = { Text("실제 구매 가격 (원)") },
                        visualTransformation = KrwNumberVisualTransformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = memo,
                        onValueChange = { memo = it },
                        label = { Text("메모 (선택)") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val paid = actualPriceText.toLongOrNull() ?: defaultTotal
                        scope.launch {
                            repository.completeWishlistPurchase(
                                product = currentProduct,
                                actualPurchasedPrice = paid,
                                quantity = currentProduct.quantity,
                                memo = memo,
                            )
                            showPurchaseDialog = false
                            onBack()
                        }
                    },
                ) {
                    Text("기록하기")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPurchaseDialog = false }) { Text("취소") }
            },
        )
    }

    if (showDeleteDialog) {
        var recordImpulseDefense by remember(currentProduct.id) { mutableStateOf(true) }
        val deleteTotal = DamdaFormatters.effectiveKrwUnitPrice(currentProduct) * currentProduct.quantity
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("상품 삭제") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("이 상품과 가격 기록을 모두 삭제할까요?")
                    if (deleteTotal > 0L) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { recordImpulseDefense = !recordImpulseDefense },
                        ) {
                            Checkbox(
                                checked = recordImpulseDefense,
                                onCheckedChange = { recordImpulseDefense = it },
                            )
                            Text(
                                text = "고민 끝에 안 산 금액(${DamdaFormatters.formatKrw(deleteTotal)})을 충동구매 방어 리포트에 기록",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            repository.deleteProductWithImpulseCheck(currentProduct, recordAsImpulseSaved = recordImpulseDefense)
                            showDeleteDialog = false
                            onBack()
                        }
                    },
                ) {
                    Text("삭제", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("취소") }
            },
        )
    }
}

@Composable
private fun StatPill(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = valueColor)
    }
}

@Composable
private fun PriceTrendLineChart(
    records: List<PriceRecord>,
    targetPrice: Long?,
    lineColor: Color,
    modifier: Modifier = Modifier,
) {
    val prices = records.map { it.price }.ifEmpty { listOf(0L) }
    val allValues = if (targetPrice != null) prices + targetPrice else prices
    val minVal = (allValues.minOrNull() ?: 0L).toFloat()
    val maxVal = (allValues.maxOrNull() ?: 1L).toFloat()
    val range = (maxVal - minVal).coerceAtLeast(1000f)

    Canvas(modifier = modifier.padding(vertical = 8.dp, horizontal = 8.dp)) {
        val w = size.width
        val h = size.height

        fun toY(price: Long): Float {
            val normalized = (price - minVal) / range
            return h - (normalized * h * 0.8f + h * 0.1f)
        }

        if (targetPrice != null) {
            val ty = toY(targetPrice)
            drawLine(
                color = DamdaColors.SuccessMint,
                start = Offset(0f, ty),
                end = Offset(w, ty),
                strokeWidth = 3f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
            )
        }

        val stepX = if (prices.size > 1) w / (prices.size - 1) else 0f
        val path = Path()
        prices.forEachIndexed { idx, price ->
            val x = if (prices.size == 1) w / 2f else idx * stepX
            val y = toY(price)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        if (prices.size > 1) {
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        prices.forEachIndexed { idx, price ->
            val x = if (prices.size == 1) w / 2f else idx * stepX
            val y = toY(price)
            drawCircle(color = lineColor, radius = 8f, center = Offset(x, y))
        }
    }
}
