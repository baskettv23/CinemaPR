package com.cinemapr.dannytv.core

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
import com.cinemapr.dannytv.DannyApp
import com.cinemapr.dannytv.MainActivity
import com.cinemapr.dannytv.R
import com.cinemapr.dannytv.ui.toMeta
import java.util.concurrent.TimeUnit

/** Revisa cada pocas horas lo que sigues y avisa el día que sale. */
class ReleaseWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val prefs = DannyApp.prefs
        if (!prefs.notifyReleases || !canNotify(applicationContext)) return Result.success()
        val today = Dates.today()
        val done = prefs.str("notified").split('\n').filter { it.endsWith("|$today") }.toMutableSet()
        var n = 0
        for (f in prefs.allFollows()) {
            val r = runCatching { DannyApp.repo.releaseFor(f.toMeta()) }.getOrNull() ?: continue
            if (r.date != today) continue
            val key = "${f.key}|$today"
            if (key in done) continue
            val what = r.detail.removePrefix("Próximo: ")
            notify(
                applicationContext, key.hashCode(),
                if (r.meta.type == "tv") "📺 Hoy sale: ${r.meta.title}" else "🎬 Hoy se estrena: ${r.meta.title}",
                what
            )
            done += key
            n++
        }
        prefs.putStr("notified", done.joinToString("\n"))
        return Result.success()
    }

    companion object {
        private const val CHANNEL = "estrenos"

        fun schedule(ctx: Context) {
            createChannel(ctx)
            val req = PeriodicWorkRequestBuilder<ReleaseWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("estrenos", ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun canNotify(ctx: Context): Boolean =
            Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        private fun createChannel(ctx: Context) {
            if (Build.VERSION.SDK_INT >= 26) {
                val ch = NotificationChannel(CHANNEL, "Estrenos", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Aviso el día que sale un capítulo o película que sigues"
                }
                ctx.getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
            }
        }

        fun notify(ctx: Context, id: Int, title: String, text: String) {
            if (!canNotify(ctx)) return
            val open = PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_notif)
                .setColor(0xFFFF6A00.toInt())
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            try {
                NotificationManagerCompat.from(ctx).notify(id, n)
            } catch (e: SecurityException) {
                // sin permiso de notificaciones
            }
        }
    }
}
