package com.damda.feature.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.damda.core.currency.CurrencyCode
import com.damda.core.currency.ExchangeRateStore
import com.damda.core.model.Product
import com.damda.core.notification.DamdaNotifier
import kotlinx.coroutines.flow.firstOrNull
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

class DeliberationReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val productId = inputData.getLong(KEY_PRODUCT_ID, -1L)
        val days = inputData.getInt(KEY_DAYS, 3)
        if (productId <= 0L) return Result.success()

        val provider = applicationContext as? DamdaSyncRepositoryProvider ?: return Result.success()
        val repository = provider.provideDamdaRepository()
        val settings = repository.getSyncSettingsOnce()
        if (!settings.notifyDeliberation) return Result.success()

        val product = repository.observeProduct(productId).firstOrNull()
        // Only remind if the item is still in the active wishlist (not purchased or deleted)
        if (product == null || product.isPurchased) return Result.success()

        ExchangeRateStore.refreshDailyRatesIfNeeded()
        val code = CurrencyCode.fromCode(product.currencyCode)
        val effectiveUnitPrice = if (code != CurrencyCode.KRW && product.originalCurrencyPrice != null) {
            ExchangeRateStore.toKrwTruncated(product.originalCurrencyPrice!!, code)
        } else {
            product.currentPrice
        }
        val priceSuffix = if (effectiveUnitPrice > 0L) {
            " (${NumberFormat.getNumberInstance(Locale.KOREA).format(effectiveUnitPrice)}원)"
        } else {
            ""
        }
        DamdaNotifier.notifyDeliberationEvent(
            context = applicationContext,
            notificationId = 50_000 + productId.toInt(),
            title = "Damda 다시 생각하기 (${days}일 경과)",
            body = "${days}일 전 담아둔 [${product.mallName}] ${product.title}$priceSuffix, 지금도 꼭 필요하신가요?",
            productId = product.id,
        )
        return Result.success()
    }

    companion object {
        const val KEY_PRODUCT_ID = "product_id"
        const val KEY_DAYS = "days"
    }
}

object DamdaDeliberationScheduler {
    fun schedule(
        context: Context,
        product: Product,
        days: Int,
    ) {
        val data = Data.Builder()
            .putLong(DeliberationReminderWorker.KEY_PRODUCT_ID, product.id)
            .putInt(DeliberationReminderWorker.KEY_DAYS, days)
            .build()

        val request = OneTimeWorkRequestBuilder<DeliberationReminderWorker>()
            .setInitialDelay(days.toLong(), TimeUnit.DAYS)
            .setInputData(data)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "damda_deliberation_${product.id}",
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }
}
