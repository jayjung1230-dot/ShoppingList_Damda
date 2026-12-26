package com.damda.feature.social

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.TextSnippet
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.damda.core.data.DamdaRepository
import com.damda.core.model.ProductStatus
import com.damda.core.ui.format.DamdaFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FolderShareSheetContent(
    repository: DamdaRepository,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val products by repository.activeWishlist.collectAsState(initial = emptyList())
    val folders by repository.folders.collectAsState(initial = emptyList())

    val populatedFolders = remember(products, folders) {
        val ids = products.map { it.folderId }.toSet()
        folders.filter { it.id in ids }
    }
    var selectedFolderId by remember { mutableStateOf<Long?>(null) }

    val targetProducts = remember(products, selectedFolderId) {
        products
            .filter { it.status != ProductStatus.DISCONTINUED }
            .filter { selectedFolderId == null || it.folderId == selectedFolderId }
    }
    val folderTitle = remember(selectedFolderId, folders) {
        folders.firstOrNull { it.id == selectedFolderId }?.name ?: "전체 위시리스트"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "위시리스트 · 선물 리스트 공유",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "선택한 카테고리를 카톡 텍스트 목록이나 깔끔한 위시보드 이미지 카드로 바로 공유할 수 있습니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FilterChip(
                selected = selectedFolderId == null,
                onClick = { selectedFolderId = null },
                label = { Text("전체 (${products.size})") },
            )
            populatedFolders.forEach { folder ->
                val count = products.count { it.folderId == folder.id }
                FilterChip(
                    selected = selectedFolderId == folder.id,
                    onClick = { selectedFolderId = folder.id },
                    label = { Text("${folder.name} ($count)") },
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "$folderTitle · ${targetProducts.size}개 상품",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "예상 합계 ${DamdaFormatters.formatKrw(targetProducts.sumOf { DamdaFormatters.effectiveKrwUnitPrice(it) * it.quantity })}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = {
                    val text = WishlistShareFormatter.buildShareText(folderTitle, targetProducts)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "[Damda] $folderTitle")
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    context.startActivity(Intent.createChooser(intent, "텍스트 위시리스트 공유"))
                    onDismiss()
                },
                enabled = targetProducts.isNotEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Outlined.TextSnippet, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("텍스트 공유")
            }

            Button(
                onClick = {
                    scope.launch {
                        val file = withContext(Dispatchers.IO) {
                            WishlistShareFormatter.generateWishboardPng(context, folderTitle, targetProducts)
                        }
                        WishlistShareFormatter.shareWishboardImage(context, file, folderTitle)
                        onDismiss()
                    }
                },
                enabled = targetProducts.isNotEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("이미지 카드", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
