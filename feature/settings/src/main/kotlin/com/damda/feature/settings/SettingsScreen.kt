package com.damda.feature.settings

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.damda.core.data.DamdaRepository
import com.damda.core.model.AppThemeMode
import com.damda.core.model.SyncIntervalHours
import com.damda.core.model.SyncSettings
import com.damda.core.ui.format.DamdaFormatters
import com.damda.core.ui.format.KrwNumberVisualTransformation
import com.damda.core.ui.theme.DamdaColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    repository: DamdaRepository,
    onSyncScheduleChanged: (SyncIntervalHours, Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by repository.syncSettings.collectAsState(initial = SyncSettings())
    val folders by repository.folders.collectAsState(initial = emptyList())

    var showAddFolderDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var remoteUrlInput by remember(settings.remoteRulesUrl) { mutableStateOf(settings.remoteRulesUrl) }
    var budgetInput by remember(settings.monthlyBudgetLimit) {
        mutableStateOf(if (settings.monthlyBudgetLimit > 0L) settings.monthlyBudgetLimit.toString() else "")
    }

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
        Text(
            text = "설정",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )

        statusMessage?.let { msg ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        // Theme Mode (System / Light / Dark)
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
                Text("화면 테마", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { scope.launch { repository.updateThemeMode(mode) } },
                            label = { Text(mode.label) },
                        )
                    }
                }
            }
        }

        // Monthly Shopping Budget Cap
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
                Text("월간 쇼핑 예산 한도", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    text = "예산을 설정하면 소비 리포트와 상품 상세에서 이번 달 남은 예산 및 초과 여부를 바로 알려드립니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = budgetInput,
                        onValueChange = { budgetInput = it.filter(Char::isDigit) },
                        label = { Text("월간 한도 (원, 비우면 해제)") },
                        visualTransformation = KrwNumberVisualTransformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = {
                            val amount = budgetInput.toLongOrNull() ?: 0L
                            scope.launch {
                                repository.updateMonthlyBudgetLimit(amount)
                                statusMessage = if (amount > 0L) {
                                    "월간 쇼핑 예산이 ${DamdaFormatters.formatKrw(amount)}으로 설정되었습니다."
                                } else {
                                    "월간 쇼핑 예산 한도를 해제했습니다."
                                }
                            }
                        },
                    ) {
                        Text("저장")
                    }
                }
            }
        }

        // Sync Schedule Section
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
                Text("자동 업데이트 주기", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    text = "하루 최초 앱 실행 시 자동 업데이트되며, 이후 설정한 주기로 백그라운드에서 가격을 확인합니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = DamdaColors.MutedText,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SyncIntervalHours.entries.forEach { interval ->
                        FilterChip(
                            selected = settings.interval == interval,
                            onClick = {
                                scope.launch {
                                    repository.updateSyncInterval(interval)
                                    onSyncScheduleChanged(interval, settings.wifiOnly)
                                }
                            },
                            label = { Text(interval.label) },
                        )
                    }
                }
                ToggleRow(
                    title = "Wi-Fi 연결 시에만 업데이트",
                    checked = settings.wifiOnly,
                    onCheckedChange = { wifiOnly ->
                        scope.launch {
                            repository.updateWifiOnly(wifiOnly)
                            onSyncScheduleChanged(settings.interval, wifiOnly)
                        }
                    },
                )
            }
        }

        // Notification Section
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
                Text("알림 설정", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                ToggleRow(
                    title = "목표가 도달 알림",
                    checked = settings.notifyTargetReached,
                    onCheckedChange = {
                        if (it) onRequestNotificationPermission()
                        scope.launch { repository.updateNotifyTargetReached(it) }
                    },
                )
                ToggleRow(
                    title = "5% 이상 가격 하락 알림",
                    checked = settings.notifyPriceDrop,
                    onCheckedChange = {
                        if (it) onRequestNotificationPermission()
                        scope.launch { repository.updateNotifyPriceDrop(it) }
                    },
                )
                ToggleRow(
                    title = "판매 중지 감지 알림",
                    checked = settings.notifyDiscontinued,
                    onCheckedChange = {
                        if (it) onRequestNotificationPermission()
                        scope.launch { repository.updateNotifyDiscontinued(it) }
                    },
                )
                ToggleRow(
                    title = "다시 생각하기 (고민 타이머) 알림",
                    checked = settings.notifyDeliberation,
                    onCheckedChange = {
                        if (it) onRequestNotificationPermission()
                        scope.launch { repository.updateNotifyDeliberation(it) }
                    },
                )
            }
        }

        // Category Management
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("카테고리 관리", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { showAddFolderDialog = true }) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("추가")
                    }
                }
                folders.forEachIndexed { idx, folder ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(folder.name, style = MaterialTheme.typography.bodyMedium)
                        if (folder.name != "기타") {
                            IconButton(
                                onClick = { scope.launch { repository.deleteFolder(folder.id) } },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "카테고리 삭제",
                                    modifier = Modifier.size(18.dp),
                                    tint = DamdaColors.MutedText,
                                )
                            }
                        } else {
                            Text("기본", style = MaterialTheme.typography.labelSmall, color = DamdaColors.MutedText)
                        }
                    }
                }
            }
        }

        // Backup & Restore (Serverless Safety)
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
                Text("데이터 백업 및 복원", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    text = "온디바이스 전용 앱이므로 기기 변경 전 JSON 백업을 권장합니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = DamdaColors.MutedText,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val json = repository.exportBackupJson()
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Damda 백업 JSON")
                                    putExtra(Intent.EXTRA_TEXT, json)
                                }
                                context.startActivity(Intent.createChooser(intent, "백업 데이터 내보내기"))
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("JSON 내보내기")
                    }
                    OutlinedButton(
                        onClick = { showImportDialog = true },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("JSON 복원")
                    }
                }
            }
        }

        // Remote Parser Rules JSON (Serverless Hotfix)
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
                Text("원격 파서 규칙 (무서버 JSON)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    text = "쇼핑몰 구조 변경 시 앱 업데이트 없이 GitHub Raw JSON 등으로 파서 셀렉터를 갱신할 수 있습니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = remoteUrlInput,
                    onValueChange = { remoteUrlInput = it },
                    label = { Text("규칙 JSON URL (선택)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            repository.updateRemoteRulesUrl(remoteUrlInput)
                            if (remoteUrlInput.isNotBlank()) {
                                runCatching { repository.syncRemoteParserRules(remoteUrlInput.trim()) }
                                    .onSuccess { count -> statusMessage = "원격 파서 규칙 ${count}건을 적용했습니다." }
                                    .onFailure { statusMessage = "규칙 JSON을 불러오지 못했습니다. URL을 확인해 주세요." }
                            } else {
                                statusMessage = "원격 파서 규칙 URL을 초기화했습니다."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("규칙 저장 및 동기화")
                }
            }
        }
        }
    }

    if (showAddFolderDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddFolderDialog = false },
            title = { Text("새 카테고리 추가") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("카테고리 이름") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (name.isNotBlank()) {
                            scope.launch {
                                repository.createFolder(name)
                                showAddFolderDialog = false
                            }
                        }
                    },
                ) { Text("추가") }
            },
            dismissButton = {
                TextButton(onClick = { showAddFolderDialog = false }) { Text("취소") }
            },
        )
    }

    if (showImportDialog) {
        var jsonInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("JSON 백업 복원") },
            text = {
                OutlinedTextField(
                    value = jsonInput,
                    onValueChange = { jsonInput = it },
                    label = { Text("백업 JSON 텍스트 붙여넣기") },
                    minLines = 4,
                    maxLines = 8,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            runCatching { repository.importBackupJson(jsonInput) }
                                .onSuccess { count ->
                                    statusMessage = "총 ${count}건의 데이터를 복원했습니다."
                                    showImportDialog = false
                                }
                                .onFailure {
                                    statusMessage = "JSON 형식을 확인해 주세요."
                                }
                        }
                    },
                ) { Text("복원") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("취소") }
            },
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
