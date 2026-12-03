package com.fortresslife.foundlife.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.fortresslife.foundlife.FortressApp
import com.fortresslife.foundlife.MainActivity
import com.fortresslife.foundlife.R
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.LogicalDay
import java.time.Instant
import java.time.ZoneId as JavaZoneId
import java.util.concurrent.TimeUnit

/**
 * 每日本地提醒（WorkManager）。
 *
 * 红线仍然成立：
 * - 没有任何网络调用；Manifest 依旧不声明 INTERNET。
 * - 提醒只是「今天的防守还没记」这一句话，不制造连续天数压力，
 *   达标日不发通知（不催人刷满）。
 * - 用户不打开开关就不排任务；关闭时取消唯一工作。
 */
class ReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? FortressApp ?: return Result.success()
        val container = app.container
        val save = runCatching { container.store.load().save }.getOrNull() ?: return Result.success()

        // 与 App 内一致：用落库的 ClockState 建立可信时间，再取逻辑日
        val now = container.clock.refresh(save.clock).effectiveNowMillis
        val today = LogicalDay.of(now, save.settings.logicalDayCutHour)
        val record = save.dailyRecords.firstOrNull { it.logicalDate == today.toString() }
        val required = record?.baselineRequired
            ?: if (save.emergency.isOn(today)) Balance.BASELINE_REQUIRED_EMERGENCY
            else Balance.BASELINE_REQUIRED_NORMAL
        val done = record?.baselineDone ?: 0

        // 已经达标就不打扰
        if (done >= required && required > 0) return Result.success()
        notifyUser(applicationContext, done, required, record != null)
        return Result.success()
    }

    private fun notifyUser(context: Context, done: Int, required: Int, hasRecord: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ReminderScheduler.ensureChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = if (hasRecord) {
            context.getString(R.string.reminder_title_done, done, required)
        } else {
            context.getString(R.string.reminder_title)
        }
        val body = if (hasRecord) {
            context.getString(R.string.reminder_body_progress, (required - done).coerceAtLeast(1))
        } else {
            context.getString(R.string.reminder_body_due)
        }

        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.notify(ReminderScheduler.NOTIFICATION_ID, notification) }
    }
}

/** 提醒的排程入口。开关变化、冷启动时各调用一次；重复调用是幂等的。 */
object ReminderScheduler {

    const val WORK_NAME = "fortresslife-daily-reminder"
    const val CHANNEL_ID = "daily_reminder"
    const val NOTIFICATION_ID = 4101
    const val DEFAULT_HOUR = 20

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.reminder_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.reminder_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun sync(context: Context, enabled: Boolean, hour: Int = DEFAULT_HOUR) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }
        ensureChannel(context)

        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(millisUntil(hour), TimeUnit.MILLISECONDS)
            .build()
        workManager.enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    /**
     * 距离下一个整点提醒还有多久。
     *
     * 这是基础设施代码：排程必须知道「现在几点」，而游戏时钟在 WorkManager
     * 冷启动时尚未建立可信基准。业务层的侵蚀/关卡/记录仍然只走 GameClock。
     */
    private fun millisUntil(hour: Int): Long {
        val now = System.currentTimeMillis()
        val zoned = Instant.ofEpochMilli(now).atZone(JavaZoneId.systemDefault())
        var next = zoned.withHour(hour).withMinute(0).withSecond(0).withNano(0)
        if (!next.isAfter(zoned)) next = next.plusDays(1)
        return (next.toInstant().toEpochMilli() - now).coerceAtLeast(0L)
    }
}