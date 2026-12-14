package com.splitworse.app.data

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
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.splitworse.app.MainActivity
import com.splitworse.app.R
import com.splitworse.app.SplitworseApp
import com.splitworse.app.domain.Activity
import java.util.concurrent.TimeUnit

/**
 * Shows "Ravi added Dinner ₹1,200" style notifications. They're built on the phone after
 * decrypting, so the text never passes through Google's servers.
 */
object Notifier {
    private const val CHANNEL = "activity"
    const val EXTRA_GROUP = "groupId"

    fun canNotify(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(ctx: Context, items: List<Activity>) {
        if (items.isEmpty() || !canNotify(ctx)) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Group activity", NotificationManager.IMPORTANCE_DEFAULT))

        for ((groupId, list) in items.groupBy { it.groupId }) {
            val sorted = list.sortedBy { it.millis }
            val open = PendingIntent.getActivity(
                ctx, groupId.hashCode(),
                Intent(ctx, MainActivity::class.java)
                    .putExtra(EXTRA_GROUP, groupId)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val style = NotificationCompat.InboxStyle()
            sorted.takeLast(6).forEach { style.addLine(it.text) }
            if (sorted.size > 6) style.setSummaryText("+${sorted.size - 6} more")
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(sorted.last().groupName)
                .setContentText(sorted.last().text)
                .setStyle(style)
                .setNumber(sorted.size)
                .setWhen(sorted.last().millis)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            try {
                NotificationManagerCompat.from(ctx).notify(groupId.hashCode(), n)
            } catch (_: SecurityException) {
                // permission revoked in the meantime
            }
        }
    }
}

/** Runs about every 15 minutes (Android's minimum) to fetch friends' changes while the app is closed. */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as SplitworseApp
        if (app.nextRoute() != "groups") return Result.success() // signed out or locked: nothing to do
        return runCatching { app.sync.fetchOnce() }.fold({ Result.success() }, { Result.retry() })
    }

    companion object {
        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("sync", ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun cancel(ctx: Context) = WorkManager.getInstance(ctx).cancelUniqueWork("sync")
    }
}
