package com.damda.feature.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.damda.core.currency.ExchangeRateStore
import com.damda.core.data.DamdaRepository
import com.damda.core.data.SyncAlertEvent
import com.damda.core.data.SyncBatchSummary
import com.damda.core.model.SyncIntervalHours
import com.damda.core.model.SyncSettings
import com.damda.core.notification.DamdaNotifier
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Implemented by Application so :feature:sync can access DamdaRepository without depending on :app.
 */
interface DamdaSyncRepositoryProvider {
    fun provideDamdaRepository(): DamdaRepository
}

object SyncAlertDispatcher {
    private val krw = NumberFormat.getNumberInstance(Locale.KOREA)

    fun dispatch(context: Context, settings: SyncSettings, alerts: List<SyncAlertEvent>) {
        alerts.forEach { event ->
            val message = when {
                event.targetReached && settings.notifyTargetReached ->
                    "목표가 도달! [${event.mallName}] ${event.title} → ${krw.format(event.newPrice)}원"
                event.significantDrop && settings.notifyPriceDrop ->
                    "가격 하락! [${event.mallName}] ${event.title} (${krw.format(event.previousPrice)}원 → ${krw.format(event.newPrice)}원)"
                event.becameDiscontinued && settings.notifyDiscontinued ->
                    "판매 중지 알림: [${event.mallName}] ${event.title} 상품이 판매 종료되었습니다."
                else -> null
            }
            if (message != null) {
                DamdaNotifier.notifyPriceEvent(
                    context = context,
                    notificationId = event.productId.toInt(),
                    title = "Damda 가격 알림",
                    body = message,
                    productId = event.productId,
                )
            }
        }
    }
}

object DailyLaunchSyncManager {
    suspend fun syncIfFirstLaunchToday(
        context: Context,
        repository: DamdaRepository,
    ): SyncBatchSummary? {
        val settings = repository.getSyncSettingsOnce()
        val today = LocalDate.now().toString()
        if (settings.lastAutoSyncDate == today) return null
        ExchangeRateStore.refreshDailyRatesIfNeeded()
        val summary = repository.refreshAllActiveProducts()
        SyncAlertDispatcher.dispatch(context, settings, summary.alerts)
        return summary
    }
}

class PeriodicPriceSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val provider = applicationContext as? DamdaSyncRepositoryProvider ?: return Result.success()
        val repository = provider.provideDamdaRepository()
        val settings = repository.getSyncSettingsOnce()
        ExchangeRateStore.refreshDailyRatesIfNeeded()
        val summary = repository.refreshAllActiveProducts()
        SyncAlertDispatcher.dispatch(applicationContext, settings, summary.alerts)
        return Result.success()
    }
}

object DamdaSyncScheduler {
    private const val UNIQUE_WORK_NAME = "damda_periodic_price_sync"

    fun schedule(
        context: Context,
        interval: SyncIntervalHours,
        wifiOnly: Boolean,
    ) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<PeriodicPriceSyncWorker>(
            interval.hours,
            TimeUnit.HOURS,
        ).setConstraints(constraints).build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }
}
