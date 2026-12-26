package com.damda.feature.share

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.damda.core.data.DamdaRepository
import com.damda.core.model.ParsedProduct
import com.damda.core.model.Product
import com.damda.core.model.ProductStatus
import com.damda.core.ui.format.KrwNumberVisualTransformation
import com.damda.core.ui.theme.DamdaColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShareSaveSheetContent(
    repository: DamdaRepository,
    sharedText: String?,
    sharedSubject: String? = null,
    onSaved: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val folders by repository.folders.collectAsState(initial = emptyList())

    var urlInput by remember { mutableStateOf(sharedText.orEmpty()) }
    var isParsing by remember { mutableStateOf(!sharedText.isNullOrBlank()) }
    var parsed by remember { mutableStateOf<ParsedProduct?>(null) }
    var parseNotice by remember { mutableStateOf<String?>(null) }

    var title by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var mallName by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var targetPriceText by remember { mutableStateOf("") }
    var optionText by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf(1) }
    var selectedFolderId by remember { mutableStateOf<Long?>(null) }
    var userManuallyPickedFolder by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }

    suspend fun runParse(text: String, subject: String? = null) {
        isParsing = true
        parseNotice = null
        val result = repository.parseSharedContent(text, subject)
        parsed = result
        if (result != null) {
            urlInput = result.url
            title = result.title
            brand = result.brand.orEmpty()
            mallName = result.mallName
            priceText = result.baseSalePrice?.toString().orEmpty()
            optionText = result.suggestedOptionText.orEmpty()
            if (result.status == ProductStatus.PARSE_FAILED) {
                parseNotice = "일부 정보를 불러오지 못했습니다. 누락된 항목만 직접 입력해 주세요."
            } else if (result.status == ProductStatus.DISCONTINUED) {
                parseNotice = "판매 중지된 상품으로 감지되었습니다."
            }
            val matchedFolder = folders.firstOrNull { it.name == result.suggestedCategoryName }
                ?: folders.firstOrNull { it.name == "기타" }
                ?: folders.firstOrNull()
            if (!userManuallyPickedFolder && matchedFolder != null) {
                selectedFolderId = matchedFolder.id
            }
        } else {
            parseNotice = "공유 내용에서 상품 URL을 찾지 못했습니다. URL을 직접 붙여넣어 주세요."
        }
        isParsing = false
    }

    LaunchedEffect(sharedText, sharedSubject) {
        if (!sharedText.isNullOrBlank()) {
            runParse(sharedText, sharedSubject)
        }
    }

    LaunchedEffect(folders, parsed) {
        if (!userManuallyPickedFolder && folders.isNotEmpty()) {
            val suggested = parsed?.suggestedCategoryName
            selectedFolderId = folders.firstOrNull { it.name == suggested }?.id
                ?: folders.firstOrNull { it.name == "기타" }?.id
                ?: folders.first().id
        }
    }

    val sortedFolders = remember(folders) {
        folders.sortedWith(compareByDescending<com.damda.core.model.Folder> { it.lastUsedAt }.thenBy { it.sortOrder })
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Damda에 상품 담기",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Outlined.Close, contentDescription = "닫기")
            }
        }

        if (sharedText.isNullOrBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("상품 URL 붙여넣기") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = { scope.launch { runParse(urlInput) } },
                    enabled = urlInput.isNotBlank() && !isParsing,
                ) {
                    Text("불러오기")
                }
            }
        }

        if (isParsing) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "공유된 상품 정보를 분석하고 있어요...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            parseNotice?.let { notice ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            // Product Preview Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!parsed?.imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = parsed?.imageUrl,
                        contentDescription = title,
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
                            .background(MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.ShoppingBag,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mallName.ifBlank { "쇼핑몰" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = title.ifBlank { "상품명을 입력해 주세요" },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                    )
                    Text(
                        text = "기본 할인 적용가 기준 추적",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("상품명") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = mallName,
                    onValueChange = { mallName = it },
                    label = { Text("판매처") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = brand,
                    onValueChange = { brand = it },
                    label = { Text("브랜드 (선택)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter(Char::isDigit) },
                    label = { Text("기본 할인 적용가 (원)") },
                    visualTransformation = KrwNumberVisualTransformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = targetPriceText,
                    onValueChange = { targetPriceText = it.filter(Char::isDigit) },
                    label = { Text("목표가 알림 (선택)") },
                    visualTransformation = KrwNumberVisualTransformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = optionText,
                    onValueChange = { optionText = it },
                    label = { Text("색상·옵션 (선택)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { if (quantity > 1) quantity-- },
                        enabled = quantity > 1,
                    ) { Text("-") }
                    Text(
                        text = "${quantity}개",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    TextButton(onClick = { if (quantity < 99) quantity++ }) { Text("+") }
                }
            }

            // Category selection + instant add
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "카테고리 선택",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    sortedFolders.forEach { folder ->
                        FilterChip(
                            selected = selectedFolderId == folder.id,
                            onClick = {
                                userManuallyPickedFolder = true
                                selectedFolderId = folder.id
                            },
                            label = { Text(folder.name) },
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = { showNewFolderDialog = true },
                        leadingIcon = {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("새 카테고리") },
                    )
                }
            }

            val parsedPrice = priceText.toLongOrNull() ?: 0L
            val canSave = title.isNotBlank() && urlInput.isNotBlank() && selectedFolderId != null

            Button(
                onClick = {
                    val folderId = selectedFolderId ?: return@Button
                    val now = System.currentTimeMillis()
                    val priceManuallyOverridden = parsed?.baseSalePrice != null && parsedPrice != parsed?.baseSalePrice
                    scope.launch {
                        repository.addProduct(
                            Product(
                                folderId = folderId,
                                url = parsed?.url ?: urlInput.trim(),
                                mallName = mallName.trim().ifBlank { "온라인몰" },
                                brand = brand.trim().takeIf { it.isNotBlank() },
                                title = title.trim(),
                                imageUrl = parsed?.imageUrl,
                                initialPrice = parsedPrice,
                                currentPrice = parsedPrice,
                                targetPrice = targetPriceText.toLongOrNull(),
                                currencyCode = if (priceManuallyOverridden) "KRW" else (parsed?.currencyCode ?: "KRW"),
                                originalCurrencyPrice = if (priceManuallyOverridden) null else parsed?.originalCurrencyPrice,
                                quantity = quantity,
                                optionText = optionText.trim().takeIf { it.isNotBlank() },
                                status = parsed?.status ?: ProductStatus.ACTIVE,
                                createdAt = now,
                                lastCheckedAt = now,
                            ),
                        )
                        onSaved()
                    }
                },
                enabled = canSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("쇼핑리스트에 저장하기", fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (showNewFolderDialog) {
        var newFolderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("새 카테고리 추가") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("예: 캠핑, 와인, 반려동물") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newFolderName.isNotBlank()) {
                            scope.launch {
                                val newId = repository.createFolder(newFolderName)
                                userManuallyPickedFolder = true
                                selectedFolderId = newId
                                showNewFolderDialog = false
                            }
                        }
                    },
                ) {
                    Text("추가")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) {
                    Text("취소")
                }
            },
        )
    }
}
