package com.damda.core.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object DamdaNotificationChannels {
    const val PRICE_ALERT_CHANNEL_ID = "damda_price_alerts"
    const val DELIBERATION_CHANNEL_ID = "damda_deliberation_alerts"

    fun registerChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val priceChannel = NotificationChannel(
            PRICE_ALERT_CHANNEL_ID,
            "목표가 · 가격 변동 알림",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "아이템 가격이 목표가에 도달하거나 하락·판매 중지될 때 알려줍니다."
        }
        val deliberationChannel = NotificationChannel(
            DELIBERATION_CHANNEL_ID,
            "다시 생각하기 알림",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "설정해 둔 며칠 뒤 다시 생각하기(충동구매 방지) 알림을 제공합니다."
        }
        manager.createNotificationChannel(priceChannel)
        manager.createNotificationChannel(deliberationChannel)
    }
}

object DamdaNotifier {
    const val EXTRA_PRODUCT_ID = "damda_product_id"

    fun notifyPriceEvent(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        productId: Long? = null,
    ) {
        postNotification(
            context = context,
            channelId = DamdaNotificationChannels.PRICE_ALERT_CHANNEL_ID,
            priority = NotificationCompat.PRIORITY_HIGH,
            notificationId = notificationId,
            title = title,
            body = body,
            productId = productId,
        )
    }

    fun notifyDeliberationEvent(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        productId: Long? = null,
    ) {
        postNotification(
            context = context,
            channelId = DamdaNotificationChannels.DELIBERATION_CHANNEL_ID,
            priority = NotificationCompat.PRIORITY_DEFAULT,
            notificationId = notificationId,
            title = title,
            body = body,
            productId = productId,
        )
    }

    private fun postNotification(
        context: Context,
        channelId: String,
        priority: Int,
        notificationId: Int,
        title: String,
        body: String,
        productId: Long?,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (productId != null) putExtra(EXTRA_PRODUCT_ID, productId)
        }
        val contentIntent = launchIntent?.let {
            PendingIntent.getActivity(
                context,
                notificationId,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(priority)
            .setAutoCancel(true)
            .apply { if (contentIntent != null) setContentIntent(contentIntent) }
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }
}
