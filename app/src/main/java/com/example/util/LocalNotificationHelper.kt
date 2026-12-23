package com.example.util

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
import com.example.MainActivity
import com.example.R
import com.example.data.model.AlertCategory
import com.example.data.model.PushAlert

object LocalNotificationHelper {
    private const val CHANNEL_GPS = "construction_map_gps"
    private const val CHANNEL_PAYMENTS = "construction_map_payments"
    private const val CHANNEL_DISPUTES = "construction_map_disputes"
    private const val CHANNEL_SYNC = "construction_map_sync"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channels = listOf(
            NotificationChannel(CHANNEL_GPS, "Llegadas GPS a Obra", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alertas cuando un contratista registra llegada GPS en Saltillo."
            },
            NotificationChannel(CHANNEL_PAYMENTS, "Confirmaciones de Pago Directo", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Comprobantes de transferencia previa y liquidaciones de anexos."
            },
            NotificationChannel(CHANNEL_DISPUTES, "Conteos de Disputa (48 h)", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Recordatorios críticos de ventanas de aclaración y bloqueos."
            },
            NotificationChannel(CHANNEL_SYNC, "Sincronización Offline-First", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Confirmaciones de cola local Room sincronizada."
            }
        )
        manager.createNotificationChannels(channels)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun showSystemNotification(context: Context, alert: PushAlert) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val channelId = when (alert.category) {
            AlertCategory.GPS_ARRIVAL -> CHANNEL_GPS
            AlertCategory.PAYMENT_CONFIRMED -> CHANNEL_PAYMENTS
            AlertCategory.DISPUTE_48H -> CHANNEL_DISPUTES
            AlertCategory.SYSTEM_SYNC -> CHANNEL_SYNC
            AlertCategory.MESSAGE, AlertCategory.COMMENT, AlertCategory.FOLLOWER -> CHANNEL_PAYMENTS
        }
        val priority = when (alert.category) {
            AlertCategory.GPS_ARRIVAL, AlertCategory.DISPUTE_48H -> NotificationCompat.PRIORITY_HIGH
            AlertCategory.PAYMENT_CONFIRMED, AlertCategory.MESSAGE, AlertCategory.COMMENT -> NotificationCompat.PRIORITY_DEFAULT
            AlertCategory.SYSTEM_SYNC, AlertCategory.FOLLOWER -> NotificationCompat.PRIORITY_LOW
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            alert.id.hashCode(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val fullText = if (!alert.countdownLabel.isNullOrBlank()) {
            "${alert.message} (${alert.countdownLabel})"
        } else {
            alert.message
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(alert.title)
            .setContentText(fullText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(fullText))
            .setPriority(priority)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(alert.id.hashCode(), notification)
        } catch (_: SecurityException) {
            // Permission may be revoked concurrently on Android 13+
        }
    }
}
