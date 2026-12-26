package com.damda.feature.report

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.damda.core.data.DamdaRepository
import com.damda.core.model.PurchaseSourceType
import com.damda.core.model.SyncSettings
import com.damda.core.ui.format.DamdaFormatters
import com.damda.core.ui.format.KrwNumberVisualTransformation
import com.damda.core.ui.theme.DamdaColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

private enum class SpendingPeriod(val label: String) {
    MONTHLY("월간"),
    YEARLY("연간"),
}

private data class BarBucket(val label: String, val total: Long)
private data class CategorySlice(val name: String, val color: Color, val amount: Long, val percent: Int)
private data class MallRank(val mallName: String, val count: Int, val amount: Long, val percent: Int)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportScreen(
    repository: DamdaRepository,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val purchases by repository.purchaseRecords.collectAsState(initial = emptyList())
    val impulseSavedList by repository.impulseSavedRecords.collectAsState(initial = emptyList())
    val folders by repository.folders.collectAsState(initial = emptyList())
    val settings by repository.syncSettings.collectAsState(initial = SyncSettings())

    var period by remember { mutableStateOf(SpendingPeriod.MONTHLY) }
    var showManualEntryDialog by remember { mutableStateOf(false) }

    val totalSaved = remember(purchases) {
        purchases.sumOf { record ->
            val orig = record.originalPrice ?: 0L
            (orig - record.purchasedPrice).coerceAtLeast(0L)
        }
    }
    val totalImpulseSaved = remember(impulseSavedList) {
        impulseSavedList.sumOf { it.savedAmount }
    }
    val totalSpent = remember(purchases) { purchases.sumOf { it.purchasedPrice } }

    val zone = ZoneId.systemDefault()
    val barBuckets = remember(purchases, period) {
        if (period == SpendingPeriod.MONTHLY) {
            val nowYm = YearMonth.now()
            (3 downTo 0).map { offset ->
                val ym = nowYm.minusMonths(offset.toLong())
                val sum = purchases.filter {
                    val d = Instant.ofEpochMilli(it.purchasedAt).atZone(zone).toLocalDate()
                    YearMonth.from(d) == ym
                }.sumOf { it.purchasedPrice }
                BarBucket(label = "${ym.monthValue}월", total = sum)
            }
        } else {
            val currentYear = LocalDate.now().year
            (3 downTo 0).map { offset ->
                val year = currentYear - offset
                val sum = purchases.filter {
                    Instant.ofEpochMilli(it.purchasedAt).atZone(zone).year == year
                }.sumOf { it.purchasedPrice }
                BarBucket(label = "${year}년", total = sum)
            }
        }
    }

    val categorySlices = remember(purchases, folders) {
        if (totalSpent <= 0L) return@remember emptyList<CategorySlice>()
        val folderMap = folders.associateBy { it.id }
        purchases.groupBy { purchase ->
            val folder = purchase.folderId?.let { folderMap[it] }
            folder?.name ?: "기타"
        }.map { (name, list) ->
            val firstFolder = list.firstNotNullOfOrNull { p -> p.folderId?.let { folderMap[it] } }
            val amount = list.sumOf { it.purchasedPrice }
            CategorySlice(
                name = name,
                color = firstFolder?.let { Color(it.colorHex) } ?: DamdaColors.MutedText,
                amount = amount,
                percent = ((amount * 100) / totalSpent).toInt().coerceAtLeast(1),
            )
        }.sortedByDescending { it.amount }
    }

    val mallRanks = remember(purchases) {
        if (totalSpent <= 0L) return@remember emptyList<MallRank>()
        purchases.groupBy { it.mallName }
            .map { (mall, list) ->
                val amount = list.sumOf { it.purchasedPrice }
                MallRank(
                    mallName = mall,
                    count = list.size,
                    amount = amount,
                    percent = ((amount * 100) / totalSpent).toInt().coerceAtLeast(1),
                )
            }
            .sortedByDescending { it.amount }
            .take(5)
    }

    val wishlistCount = purchases.count { it.sourceType == PurchaseSourceType.WISHLIST }
    val wishlistRatio = if (purchases.isEmpty()) 0 else (wishlistCount * 100) / purchases.size

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "소비 리포트",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Button(
                onClick = { showManualEntryDialog = true },
                shape = RoundedCornerShape(20.dp),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("수동 입력")
            }
        }

        // Savings & Impulse Defense Highlight Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "위시리스트 누적 절약 금액",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${DamdaFormatters.formatKrw(totalSaved)} 아꼈어요",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = DamdaColors.SuccessMint,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("누적 소비", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = DamdaFormatters.formatKrw(totalSpent),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "충동구매 방어 (고민 후 안 산 금액 · ${impulseSavedList.size}건)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = DamdaFormatters.formatKrw(totalImpulseSaved),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (settings.monthlyBudgetLimit > 0L) {
                    val nowYm = YearMonth.now()
                    val thisMonthSpent = purchases.filter {
                        YearMonth.from(Instant.ofEpochMilli(it.purchasedAt).atZone(zone).toLocalDate()) == nowYm
                    }.sumOf { it.purchasedPrice }
                    val usedPct = ((thisMonthSpent * 100) / settings.monthlyBudgetLimit).toInt()
                    val isOver = thisMonthSpent > settings.monthlyBudgetLimit
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "이번 달 쇼핑 예산 (${usedPct}%)",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (isOver) FontWeight.Bold else FontWeight.Normal,
                            )
                            Text(
                                text = "${DamdaFormatters.formatKrw(thisMonthSpent)} / ${DamdaFormatters.formatKrw(settings.monthlyBudgetLimit)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((usedPct / 100f).coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (isOver) MaterialTheme.colorScheme.error else DamdaColors.SuccessMint),
                            )
                        }
                    }
                }
            }
        }

        // Monthly / Yearly Spending Trend Chart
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
                    Text("소비 추이", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SpendingPeriod.entries.forEach { p ->
                            FilterChip(
                                selected = period == p,
                                onClick = { period = p },
                                label = { Text(p.label) },
                            )
                        }
                    }
                }

                val maxBar = (barBuckets.maxOfOrNull { it.total } ?: 0L).coerceAtLeast(1L)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    barBuckets.forEachIndexed { idx, bucket ->
                        val ratio = (bucket.total.toFloat() / maxBar.toFloat()).coerceIn(0.06f, 1f)
                        val isLatest = idx == barBuckets.lastIndex
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                            modifier = Modifier.fillMaxHeight(),
                        ) {
                            Text(
                                text = DamdaFormatters.formatCompactKrw(bucket.total),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isLatest) FontWeight.Bold else FontWeight.Normal,
                                color = if (isLatest) MaterialTheme.colorScheme.onSurface else DamdaColors.MutedText,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height((84 * ratio).dp)
                                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                    .background(
                                        if (isLatest) DamdaColors.AccentIndigo
                                        else DamdaColors.AccentIndigo.copy(alpha = 0.45f),
                                    ),
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = bucket.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = DamdaColors.MutedText,
                            )
                        }
                    }
                }
            }
        }

        // Category Donut Chart + Planned vs Manual Ratio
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
                Text("카테고리별 소비 비중", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (categorySlices.isEmpty()) {
                    Text(
                        text = "구매 이력이 쌓이면 카테고리별 소비 비중이 표시됩니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DamdaColors.MutedText,
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Canvas(modifier = Modifier.size(92.dp)) {
                            var startAngle = -90f
                            categorySlices.forEach { slice ->
                                val sweep = (slice.amount.toFloat() / totalSpent.toFloat()) * 360f
                                drawArc(
                                    color = slice.color,
                                    startAngle = startAngle,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    style = Stroke(width = 18.dp.toPx(), cap = StrokeCap.Butt),
                                )
                                startAngle += sweep
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            categorySlices.take(5).forEach { slice ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(slice.color),
                                        )
                                        Text(slice.name, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text(
                                        text = "${slice.percent}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "계획 소비(위시리스트) ${wishlistRatio}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "수동 입력 ${100 - wishlistRatio}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = DamdaColors.MutedText,
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            if (wishlistRatio > 0) {
                                Box(
                                    modifier = Modifier
                                        .weight(wishlistRatio.toFloat())
                                        .fillMaxHeight()
                                        .background(DamdaColors.AccentIndigo),
                                )
                            }
                            if (100 - wishlistRatio > 0) {
                                Box(
                                    modifier = Modifier
                                        .weight((100 - wishlistRatio).toFloat())
                                        .fillMaxHeight()
                                        .background(DamdaColors.MutedText.copy(alpha = 0.5f)),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top Shopping Malls Ranking
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("쇼핑몰별 소비 순위", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("금액 · 건수 기준", style = MaterialTheme.typography.labelSmall, color = DamdaColors.MutedText)
                }
                if (mallRanks.isEmpty()) {
                    Text(
                        text = "구매 이력이 등록되면 자주 이용하는 쇼핑몰 순위를 보여드립니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DamdaColors.MutedText,
                    )
                } else {
                    mallRanks.forEachIndexed { idx, rank ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${idx + 1}. ${rank.mallName} (${rank.count}건)",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "${DamdaFormatters.formatKrw(rank.amount)} · ${rank.percent}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(rank.percent / 100f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(DamdaColors.AccentIndigo),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Past Purchase History List
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("과거 구매 이력", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("총 ${purchases.size}건", style = MaterialTheme.typography.labelSmall, color = DamdaColors.MutedText)
                }

                if (purchases.isEmpty()) {
                    Text(
                        text = "아직 기록된 구매 이력이 없습니다. 상품 상세에서 '구매 완료'를 누르거나 '+ 수동 입력'으로 추가해 보세요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DamdaColors.MutedText,
                    )
                } else {
                    purchases.forEachIndexed { idx, record ->
                        if (idx > 0) HorizontalDivider(color = DamdaColors.SurfaceGray)
                        val saved = ((record.originalPrice ?: 0L) - record.purchasedPrice).coerceAtLeast(0L)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (record.sourceType == PurchaseSourceType.WISHLIST) "위시구매" else "수동입력",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (record.sourceType == PurchaseSourceType.WISHLIST) {
                                            DamdaColors.AccentIndigo
                                        } else {
                                            DamdaColors.MutedText
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "${DamdaFormatters.formatShortDate(record.purchasedAt)} · ${record.mallName}" +
                                            if (record.quantity > 1) " · ${record.quantity}개" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DamdaColors.MutedText,
                                    )
                                }
                                Text(
                                    text = record.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = DamdaFormatters.formatKrw(record.purchasedPrice),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    if (saved > 0L) {
                                        Text(
                                            text = "-${DamdaFormatters.formatKrw(saved)} 절약",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = DamdaColors.SuccessMint,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { scope.launch { repository.deletePurchaseRecord(record.id) } },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = "이력 삭제",
                                        modifier = Modifier.size(16.dp),
                                        tint = DamdaColors.MutedText,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (showManualEntryDialog) {
        var title by remember { mutableStateOf("") }
        var priceText by remember { mutableStateOf("") }
        var mall by remember { mutableStateOf("") }
        var quantity by remember { mutableStateOf(1) }
        var memo by remember { mutableStateOf("") }
        var selectedFolderId by remember { mutableStateOf(folders.firstOrNull()?.id) }

        AlertDialog(
            onDismissRequest = { showManualEntryDialog = false },
            title = { Text("수동 구매 이력 입력") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("상품명") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it.filter(Char::isDigit) },
                        label = { Text("구매 금액 (원)") },
                        visualTransformation = KrwNumberVisualTransformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = mall,
                        onValueChange = { mall = it },
                        label = { Text("쇼핑몰 (예: 쿠팡, 네이버, 오프라인)") },
                        singleLine = true,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("수량", style = MaterialTheme.typography.labelMedium)
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(onClick = { if (quantity > 1) quantity-- }, enabled = quantity > 1) { Text("-") }
                        Text("${quantity}개", fontWeight = FontWeight.Bold)
                        TextButton(onClick = { if (quantity < 99) quantity++ }) { Text("+") }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        folders.forEach { folder ->
                            FilterChip(
                                selected = selectedFolderId == folder.id,
                                onClick = { selectedFolderId = folder.id },
                                label = { Text(folder.name) },
                            )
                        }
                    }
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
                        val price = priceText.toLongOrNull() ?: 0L
                        if (title.isNotBlank() && price > 0L) {
                            scope.launch {
                                repository.addManualPurchase(
                                    title = title,
                                    purchasedPrice = price,
                                    mallName = mall.ifBlank { "기타" },
                                    folderId = selectedFolderId,
                                    quantity = quantity,
                                    memo = memo,
                                )
                                showManualEntryDialog = false
                            }
                        }
                    },
                ) {
                    Text("기록하기")
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualEntryDialog = false }) { Text("취소") }
            },
        )
    }
}
