package com.apkforge.v6.domain.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.apkforge.v6.ui.MainActivity

/**
 * BuildNotificationManager — sends a notification when a build finishes.
 *
 * User can close the app while the build runs in the background.
 * When the APK is ready (or build fails), a system notification appears.
 *
 * Uses only AndroidX — no extra permissions needed on Android 12 and below.
 * On Android 13+ the POST_NOTIFICATIONS permission is requested on first use.
 */
object BuildNotificationManager {

    private const val CHANNEL_ID   = "apkforge_builds"
    private const val CHANNEL_NAME = "Build Updates"
    private const val CHANNEL_DESC = "Notifies when your APK build finishes"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = CHANNEL_DESC
                enableVibration(true)
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun notifySuccess(
        context: Context,
        projectName: String,
        apkSizeKb: Long,
        projectId: Long,
        notifId: Int = projectId.toInt().coerceAtLeast(1)
    ) {
        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("navigate_to", "build/$projectId")
        }
        val pi = PendingIntent.getActivity(
            context, notifId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("✅ $projectName — APK Ready!")
            .setContentText("Build succeeded · APK is ${apkSizeKb} KB · Tap to install")
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText("Your app \"$projectName\" compiled successfully.\nAPK size: ${apkSizeKb} KB\nTap to open and install."))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setColor(0xFF10B981.toInt())
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notifId, notif)
        } catch (_: SecurityException) { /* POST_NOTIFICATIONS not granted yet */ }
    }

    fun notifyFailure(
        context: Context,
        projectName: String,
        errorSummary: String,
        projectId: Long,
        attempt: Int,
        notifId: Int = (projectId.toInt().coerceAtLeast(1)) + 10_000
    ) {
        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("navigate_to", "build/$projectId")
        }
        val pi = PendingIntent.getActivity(
            context, notifId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val fixText = if (attempt > 1) " (AI tried $attempt fixes)" else ""
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("❌ $projectName — Build Failed$fixText")
            .setContentText(errorSummary.take(100))
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText("Build failed$fixText.\n\n$errorSummary\n\nTap to open and try again."))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setColor(0xFFEF4444.toInt())
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notifId, notif)
        } catch (_: SecurityException) {}
    }

    fun notifyProgress(
        context: Context,
        projectName: String,
        stage: String,
        projectId: Long,
        notifId: Int = (projectId.toInt().coerceAtLeast(1)) + 20_000
    ) {
        ensureChannel(context)
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentTitle("🔨 Building $projectName…")
            .setContentText(stage)
            .setProgress(0, 0, true)   // indeterminate
            .setOngoing(true)          // can't be swiped away
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setColor(0xFF7C3AED.toInt())
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notifId, notif)
        } catch (_: SecurityException) {}
    }

    fun cancelProgress(context: Context, projectId: Long) {
        val notifId = (projectId.toInt().coerceAtLeast(1)) + 20_000
        NotificationManagerCompat.from(context).cancel(notifId)
    }
}
