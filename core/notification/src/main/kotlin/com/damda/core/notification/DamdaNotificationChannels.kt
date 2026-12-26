package com.damda.core.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object DamdaNotificationChannels {
    const val PRICE_ALERT_CHANNEL_ID = "damda_price_alerts"

    fun registerChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            PRICE_ALERT_CHANNEL_ID,
            "가격 변동 및 목표가 알림",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "목표가 도달, 가격 하락, 판매 중지 알림을 제공합니다."
        }
        manager.createNotificationChannel(channel)
    }
}

object DamdaNotifier {
    fun notifyPriceEvent(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val notification = NotificationCompat.Builder(context, DamdaNotificationChannels.PRICE_ALERT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }
}
