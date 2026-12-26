package com.damda.feature.home

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.damda.core.data.DamdaRepository
import com.damda.core.model.Product
import com.damda.core.model.ProductStatus
import com.damda.core.ui.format.DamdaFormatters
import com.damda.core.ui.theme.DamdaColors
import kotlinx.coroutines.launch

private enum class HomeSortOption(val label: String) {
    LATEST("최신순"),
    LOW_PRICE("가격 낮은순"),
    DROP_RATE("할인율순"),
}

private val clipboardUrlRegex = Regex("""https?://[^\s<>"]+""")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    repository: DamdaRepository,
    isDailySyncing: Boolean,
    onProductClick: (Long) -> Unit,
    onAddUrlClick: () -> Unit,
    onClipboardUrlAdd: (String) -> Unit,
    onShareWishlistClick: () -> Unit,
    onManualRefreshAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val products by repository.activeWishlist.collectAsState(initial = emptyList())
    val folders by repository.folders.collectAsState(initial = emptyList())

    var selectedFolderId by remember { mutableStateOf<Long?>(null) }
    var selectedMall by remember { mutableStateOf<String?>(null) }
    var sortOption by remember { mutableStateOf(HomeSortOption.LATEST) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var clipboardSuggestionUrl by remember { mutableStateOf<String?>(null) }
    var dismissedClipboardUrl by remember { mutableStateOf<String?>(null) }

    val checkedIds = remember { mutableStateMapOf<Long, Boolean>() }
    var pendingDeleteProduct by remember { mutableStateOf<Product?>(null) }
    var showCompareSheet by remember { mutableStateOf(false) }
    var resumeTick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Detect copied product URL in clipboard on launch & every ON_RESUME (safe when itemCount == 0)
    LaunchedEffect(products, resumeTick) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = cm?.primaryClip
        val clipText = if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0)?.coerceToText(context)?.toString()
        } else {
            null
        }
        val foundUrl = clipText?.let { clipboardUrlRegex.find(it)?.value }
        val alreadySaved = foundUrl != null && products.any { it.url == foundUrl }
        clipboardSuggestionUrl = if (foundUrl != null && !alreadySaved && foundUrl != dismissedClipboardUrl) {
            foundUrl
        } else {
            null
        }
    }

    val discontinuedCount = remember(products) { products.count { it.status == ProductStatus.DISCONTINUED } }
    val populatedFolderIds = remember(products) { products.map { it.folderId }.toSet() }
    val visibleFolders = remember(folders, populatedFolderIds) {
        folders.filter { it.id in populatedFolderIds }
    }
    val visibleMalls = remember(products) {
        products.map { it.mallName }.distinct().sorted()
    }

    // Reset stale filter selection if its last item was deleted or purchased
    LaunchedEffect(populatedFolderIds, visibleMalls) {
        if (selectedFolderId != null && selectedFolderId !in populatedFolderIds) {
            selectedFolderId = null
        }
        if (selectedMall != null && selectedMall !in visibleMalls) {
            selectedMall = null
        }
    }

    val filteredProducts = remember(products, selectedFolderId, selectedMall, sortOption, searchQuery) {
        val q = searchQuery.trim().lowercase()
        products
            .filter { selectedFolderId == null || it.folderId == selectedFolderId }
            .filter { selectedMall == null || it.mallName == selectedMall }
            .filter { p ->
                q.isBlank() ||
                    p.title.lowercase().contains(q) ||
                    p.mallName.lowercase().contains(q) ||
                    (p.brand?.lowercase()?.contains(q) == true) ||
                    (p.memo?.lowercase()?.contains(q) == true)
            }
            .let { list ->
                when (sortOption) {
                    HomeSortOption.LATEST -> list.sortedByDescending { it.createdAt }
                    HomeSortOption.LOW_PRICE -> list.sortedBy { it.currentPrice }
                    HomeSortOption.DROP_RATE -> list.sortedByDescending { product ->
                        if (product.initialPrice > 0) {
                            (product.initialPrice - product.currentPrice).toDouble() / product.initialPrice
                        } else {
                            0.0
                        }
                    }
                }
            }
    }

    val selectedProducts = filteredProducts.filter {
        checkedIds[it.id] == true && it.status != ProductStatus.DISCONTINUED
    }
    val budgetTotal = selectedProducts.sumOf { DamdaFormatters.effectiveKrwUnitPrice(it) * it.quantity }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Damda",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = if (isDailySyncing) "오늘 가격 업데이트 중..." else "담아둔 상품 ${products.size}개",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        showSearch = !showSearch
                        if (!showSearch) searchQuery = ""
                    },
                ) {
                    Icon(
                        if (showSearch) Icons.Outlined.Close else Icons.Outlined.Search,
                        contentDescription = "상품 검색",
                    )
                }
                if (products.isNotEmpty()) {
                    IconButton(onClick = onShareWishlistClick) {
                        Icon(Icons.Outlined.Share, contentDescription = "위시리스트 공유")
                    }
                }
                if (isDailySyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(20.dp)
                            .padding(end = 4.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    IconButton(onClick = onManualRefreshAll) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "전체 가격 새로고침")
                    }
                }
                IconButton(onClick = onAddUrlClick) {
                    Icon(Icons.Outlined.Add, contentDescription = "URL 직접 추가")
                }
            }
        }

        // Inline Search Bar
        if (showSearch) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("상품명, 브랜드, 판매처, 메모 검색") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(14.dp),
            )
        }

        // Clipboard URL Auto-Detect Banner
        clipboardSuggestionUrl?.let { url ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Outlined.ContentPaste,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "복사한 상품 링크를 Damda에 담을까요?",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = { onClipboardUrlAdd(url) }) {
                        Text("담기", fontWeight = FontWeight.Bold)
                    }
                    IconButton(
                        onClick = {
                            dismissedClipboardUrl = url
                            clipboardSuggestionUrl = null
                        },
                        modifier = Modifier.size(24.dp),
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "닫기", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Discontinued Bulk Cleanup Banner
        if (discontinuedCount > 0) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "판매 중지된 상품 ${discontinuedCount}개가 있어요",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Medium,
                    )
                    TextButton(
                        onClick = { scope.launch { repository.deleteAllDiscontinued() } },
                    ) {
                        Text("일괄 정리", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Dynamic Category Filter Chips (fixed left label + scrollable chips)
        if (visibleFolders.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "카테고리",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.width(56.dp),
                )
                LazyRow(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(end = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item(key = "cat_all") {
                        FilterChip(
                            selected = selectedFolderId == null,
                            onClick = { selectedFolderId = null },
                            label = { Text("전체") },
                        )
                    }
                    items(visibleFolders, key = { "cat_${it.id}" }) { folder ->
                        FilterChip(
                            selected = selectedFolderId == folder.id,
                            onClick = {
                                selectedFolderId = if (selectedFolderId == folder.id) null else folder.id
                            },
                            label = { Text(folder.name) },
                        )
                    }
                }
            }
        }

        // Dynamic Mall Filter Strip + Sort Toggle (fixed left label + scrollable chips)
        if (visibleMalls.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, top = 2.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "판매처",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.width(56.dp),
                )
                LazyRow(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(end = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item(key = "mall_all") {
                        FilterChip(
                            selected = selectedMall == null,
                            onClick = { selectedMall = null },
                            label = { Text("전체") },
                        )
                    }
                    items(visibleMalls, key = { "mall_$it" }) { mall ->
                        FilterChip(
                            selected = selectedMall == mall,
                            onClick = { selectedMall = if (selectedMall == mall) null else mall },
                            label = { Text(mall) },
                        )
                    }
                    item(key = "mall_sort") {
                        FilterChip(
                            selected = false,
                            onClick = {
                                val nextIdx = (sortOption.ordinal + 1) % HomeSortOption.entries.size
                                sortOption = HomeSortOption.entries[nextIdx]
                            },
                            label = { Text("정렬: ${sortOption.label}") },
                        )
                    }
                }
            }
        }

        // Product List
        if (filteredProducts.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Outlined.ShoppingBag,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (products.isEmpty()) {
                            "아직 담아둔 상품이 없어요"
                        } else {
                            "선택한 조건에 맞는 상품이 없어요"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "쇼핑몰 앱에서 '공유하기 → Damda'를 누르거나\n우측 상단 + 버튼으로 URL을 추가해 보세요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // Account for 80dp NavigationRail on 600dp+ foldables so 600..679dp still uses 2 columns
                val isFoldableExpanded = maxWidth >= 500.dp
                if (isFoldableExpanded) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        gridItems(filteredProducts, key = { it.id }) { product ->
                            WishlistProductCard(
                                product = product,
                                checked = checkedIds[product.id] == true,
                                onCheckedChange = { checkedIds[product.id] = it },
                                onCardClick = { onProductClick(product.id) },
                                onShareClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "[${product.mallName}] ${product.title} (${DamdaFormatters.formatKrw(product.currentPrice)})\n${product.url}",
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "상품 공유하기"))
                                },
                                onOpenSiteClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(product.url)))
                                    }
                                },
                                onDeleteClick = { pendingDeleteProduct = product },
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(filteredProducts, key = { it.id }) { product ->
                            WishlistProductCard(
                                product = product,
                                checked = checkedIds[product.id] == true,
                                onCheckedChange = { checkedIds[product.id] = it },
                                onCardClick = { onProductClick(product.id) },
                                onShareClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "[${product.mallName}] ${product.title} (${DamdaFormatters.formatKrw(product.currentPrice)})\n${product.url}",
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "상품 공유하기"))
                                },
                                onOpenSiteClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(product.url)))
                                    }
                                },
                                onDeleteClick = { pendingDeleteProduct = product },
                            )
                        }
                    }
                }
            }
        }

        // Budget Summary Bar + 2~3 Item Compare Button
        if (products.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = if (selectedProducts.isEmpty()) "체크박스로 예산 합계 계산" else "선택한 상품 예상 합계",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = DamdaFormatters.formatKrw(
                                if (selectedProducts.isEmpty()) {
                                    filteredProducts.filter { it.status != ProductStatus.DISCONTINUED }
                                        .sumOf { DamdaFormatters.effectiveKrwUnitPrice(it) * it.quantity }
                                } else {
                                    budgetTotal
                                },
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (selectedProducts.size in 2..3) {
                            OutlinedButton(
                                onClick = { showCompareSheet = true },
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.Outlined.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("비교", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(20.dp),
                        ) {
                            Text(
                                text = if (selectedProducts.isEmpty()) {
                                    "전체 ${filteredProducts.size}개"
                                } else {
                                    "${selectedProducts.size}개 선택"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDeleteProduct?.let { target ->
        var recordImpulseDefense by remember(target.id) { mutableStateOf(true) }
        val targetTotal = DamdaFormatters.effectiveKrwUnitPrice(target) * target.quantity
        AlertDialog(
            onDismissRequest = { pendingDeleteProduct = null },
            title = { Text("상품 삭제") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("'${target.title}'을(를) 쇼핑리스트에서 삭제할까요?")
                    if (targetTotal > 0L) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { recordImpulseDefense = !recordImpulseDefense },
                        ) {
                            Checkbox(
                                checked = recordImpulseDefense,
                                onCheckedChange = { recordImpulseDefense = it },
                            )
                            Text(
                                text = "고민 끝에 안 산 금액(${DamdaFormatters.formatKrw(targetTotal)})을 충동구매 방어 리포트에 기록",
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
                            repository.deleteProductWithImpulseCheck(target, recordImpulseDefense)
                            checkedIds.remove(target.id)
                            pendingDeleteProduct = null
                        }
                    },
                ) {
                    Text("삭제", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteProduct = null }) {
                    Text("취소")
                }
            },
        )
    }

    if (showCompareSheet && selectedProducts.size in 2..3) {
        ModalBottomSheet(onDismissRequest = { showCompareSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "선택 상품 나란히 비교 (${selectedProducts.size}개)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val cheapest = selectedProducts.minOfOrNull { DamdaFormatters.effectiveKrwUnitPrice(it) } ?: 0L
                    selectedProducts.forEach { p ->
                        val unitKrw = DamdaFormatters.effectiveKrwUnitPrice(p)
                        val days = ((System.currentTimeMillis() - p.createdAt) / 86_400_000L).toInt().coerceAtLeast(0)
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = p.mallName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = p.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                HorizontalDivider()
                                Text(
                                    text = "단가 ${DamdaFormatters.formatKrw(unitKrw)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (unitKrw == cheapest) DamdaColors.SuccessMint else MaterialTheme.colorScheme.onSurface,
                                )
                                if (p.quantity > 1) {
                                    Text(
                                        text = "${p.quantity}개 합계 ${DamdaFormatters.formatKrw(unitKrw * p.quantity)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                                Text(
                                    text = if (unitKrw == cheapest) "단가 최저" else "단가 +${DamdaFormatters.formatKrw(unitKrw - cheapest)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (unitKrw == cheapest) DamdaColors.SuccessMint else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "D+${days}일 고민",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun WishlistProductCard(
    product: Product,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onCardClick: () -> Unit,
    onShareClick: () -> Unit,
    onOpenSiteClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val isDiscontinued = product.status == ProductStatus.DISCONTINUED
    val targetPrice = product.targetPrice
    val isTargetReached = targetPrice != null && product.currentPrice in 1..targetPrice
    val isAllTimeLow = product.currentPrice in 1..product.lowestPrice && product.currentPrice < product.initialPrice
    val deliberationDays = ((System.currentTimeMillis() - product.createdAt) / 86_400_000L).toInt().coerceAtLeast(0)
    val dropPercent = if (product.initialPrice > 0 && product.currentPrice < product.initialPrice) {
        (((product.initialPrice - product.currentPrice) * 100) / product.initialPrice).toInt()
    } else {
        0
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isDiscontinued) 0.65f else 1f)
            .clickable(onClick = onCardClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = !isDiscontinued,
                modifier = Modifier.size(24.dp),
            )

            if (!product.imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = product.imageUrl,
                    contentDescription = product.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.ShoppingBag, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = listOfNotNull(product.mallName, product.brand).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(onClick = onShareClick, modifier = Modifier.size(28.dp)) {
                            Icon(
                                Icons.Outlined.Share,
                                contentDescription = "공유하기",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!isDiscontinued) {
                            IconButton(onClick = onOpenSiteClick, modifier = Modifier.size(28.dp)) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = "사이트 이동",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        IconButton(onClick = onDeleteClick, modifier = Modifier.size(28.dp)) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "삭제",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                Text(
                    text = product.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                val optionQtySummary = listOfNotNull(
                    product.optionText?.takeIf { it.isNotBlank() },
                    if (product.quantity > 1) "${product.quantity}개" else null,
                ).joinToString(" · ")
                if (optionQtySummary.isNotBlank()) {
                    Text(
                        text = optionQtySummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (isDiscontinued) "판매 중지됨" else DamdaFormatters.formatNativeProductPrice(product),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isDiscontinued) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                        if (!isDiscontinued) {
                            DamdaFormatters.formatTodayKrwEquivalent(product)?.let { approxKrw ->
                                Text(
                                    text = approxKrw,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Text(
                            text = "D+${deliberationDays}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    val (badgeText, badgeColor) = when {
                        isDiscontinued -> "판매 중지" to MaterialTheme.colorScheme.error
                        product.status == ProductStatus.OUT_OF_STOCK -> "일시 품절" to MaterialTheme.colorScheme.error
                        isTargetReached -> "목표가 도달" to MaterialTheme.colorScheme.primary
                        isAllTimeLow -> "역대 최저가" to DamdaColors.SuccessMint
                        dropPercent > 0 -> "▼ ${dropPercent}%" to DamdaColors.SuccessMint
                        else -> "변동 없음" to MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeColor,
                    )
                }
            }
        }
    }
}
