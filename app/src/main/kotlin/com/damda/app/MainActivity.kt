package com.damda.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.damda.core.data.DamdaRepository
import com.damda.core.model.SyncSettings
import com.damda.core.ui.splash.DamdaSplashScreen
import com.damda.core.ui.theme.DamdaTheme
import com.damda.feature.detail.ProductDetailScreen
import com.damda.feature.home.HomeScreen
import com.damda.feature.report.ReportScreen
import com.damda.feature.settings.SettingsScreen
import com.damda.feature.share.ShareSaveSheetContent
import com.damda.feature.social.FolderShareSheetContent
import com.damda.feature.sync.DailyLaunchSyncManager
import com.damda.feature.sync.DamdaDeliberationScheduler
import com.damda.feature.sync.DamdaSyncScheduler
import com.damda.feature.sync.SyncAlertDispatcher
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = (application as DamdaApplication).container.repository
        setContent {
            val settings by repository.syncSettings.collectAsState(initial = SyncSettings())
            DamdaTheme(themeMode = settings.themeMode) {
                DamdaRoot(repository = repository)
            }
        }
    }
}

private enum class MainTab(val label: String, val icon: ImageVector) {
    HOME("홈", Icons.Outlined.Home),
    REPORT("소비 리포트", Icons.Outlined.BarChart),
    SETTINGS("설정", Icons.Outlined.Settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DamdaRoot(repository: DamdaRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* User choice respected by DamdaNotifier */ }

    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    var showSplash by rememberSaveable { mutableStateOf(true) }
    var currentTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var selectedProductId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showAddUrlSheet by rememberSaveable { mutableStateOf(false) }
    var showFolderShareSheet by rememberSaveable { mutableStateOf(false) }
    var pendingShareText by rememberSaveable { mutableStateOf<String?>(null) }
    var isSyncing by rememberSaveable { mutableStateOf(false) }

    // Daily first-launch automatic price update
    LaunchedEffect(Unit) {
        isSyncing = true
        runCatching {
            DailyLaunchSyncManager.syncIfFirstLaunchToday(context, repository)
        }
        isSyncing = false
    }

    if (showSplash) {
        DamdaSplashScreen(onSplashFinished = { showSplash = false })
        return
    }

    val activeDetailId = selectedProductId
    if (activeDetailId != null) {
        BackHandler { selectedProductId = null }
        ProductDetailScreen(
            repository = repository,
            productId = activeDetailId,
            onBack = { selectedProductId = null },
            onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded,
            onScheduleDeliberationReminder = { product, days ->
                DamdaDeliberationScheduler.schedule(context, product, days)
            },
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar {
                        MainTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail {
                        MainTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
                val contentModifier = Modifier.weight(1f)
                when (currentTab) {
                    MainTab.HOME -> HomeScreen(
                        repository = repository,
                        isDailySyncing = isSyncing,
                        onProductClick = { selectedProductId = it },
                        onAddUrlClick = {
                            pendingShareText = null
                            showAddUrlSheet = true
                        },
                        onClipboardUrlAdd = { copiedUrl ->
                            pendingShareText = copiedUrl
                            showAddUrlSheet = true
                        },
                        onShareWishlistClick = { showFolderShareSheet = true },
                        onManualRefreshAll = {
                            scope.launch {
                                isSyncing = true
                                runCatching {
                                    val settings = repository.getSyncSettingsOnce()
                                    val summary = repository.refreshAllActiveProducts()
                                    SyncAlertDispatcher.dispatch(context, settings, summary.alerts)
                                }
                                isSyncing = false
                            }
                        },
                        modifier = contentModifier,
                    )
                    MainTab.REPORT -> ReportScreen(
                        repository = repository,
                        modifier = contentModifier,
                    )
                    MainTab.SETTINGS -> SettingsScreen(
                        repository = repository,
                        onSyncScheduleChanged = { interval, wifiOnly ->
                            DamdaSyncScheduler.schedule(context, interval, wifiOnly)
                        },
                        onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded,
                        modifier = contentModifier,
                    )
                }
            }
        }
    }

    if (showAddUrlSheet) {
        ModalBottomSheet(onDismissRequest = { showAddUrlSheet = false }) {
            ShareSaveSheetContent(
                repository = repository,
                sharedText = pendingShareText,
                onSaved = {
                    showAddUrlSheet = false
                    pendingShareText = null
                },
                onDismiss = {
                    showAddUrlSheet = false
                    pendingShareText = null
                },
            )
        }
    }

    if (showFolderShareSheet) {
        ModalBottomSheet(onDismissRequest = { showFolderShareSheet = false }) {
            FolderShareSheetContent(
                repository = repository,
                onDismiss = { showFolderShareSheet = false },
            )
        }
    }
}
