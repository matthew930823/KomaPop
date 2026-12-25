package com.mangalens.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.mangalens.app.KomaPopApplication
import com.mangalens.app.MainActivity
import com.mangalens.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class TranslationForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observersStarted = false
    private var observeStatusJob: Job? = null
    private var observeEventsJob: Job? = null

    private val app: KomaPopApplication
        get() = application as KomaPopApplication

    private val coordinator: TranslationQueueCoordinator
        get() = app.coordinator

    private val notificationManager: NotificationManager
        get() = getSystemService(NotificationManager::class.java)

    override fun onCreate() {
        super.onCreate()
        ensureChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels()

        // Always satisfy Android foreground start requirement promptly
        val initialNotif = buildProgressNotification(coordinator.queueStatus.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIF_ID_PROGRESS,
                initialNotif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ServiceCompat.startForeground(this, NOTIF_ID_PROGRESS, initialNotif, 0)
        }

        if (intent?.action == ACTION_STOP) {
            coordinator.cancelAllQueued()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        if (!observersStarted) {
            observersStarted = true
            observeStatusJob = serviceScope.launch {
                coordinator.queueStatus.collect { status ->
                    if (status.isRunning) {
                        notificationManager.notify(
                            NOTIF_ID_PROGRESS,
                            buildProgressNotification(status),
                        )
                    }
                }
            }
            observeEventsJob = serviceScope.launch {
                coordinator.events.collect { event ->
                    if (event is QueueEvent.QueueFinished) {
                        val finalStatus = event.finalStatus
                        if (!event.wasCanceled && finalStatus.total > 0 && !app.isAppInForeground) {
                            notificationManager.notify(
                                NOTIF_ID_DONE,
                                buildCompletionNotification(finalStatus),
                            )
                        }
                        ServiceCompat.stopForeground(
                            this@TranslationForegroundService,
                            ServiceCompat.STOP_FOREGROUND_REMOVE,
                        )
                        stopSelf()
                    }
                }
            }
        }

        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        coordinator.cancelAllQueued()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        observeStatusJob?.cancel()
        observeEventsJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannels() {
        val mgr = notificationManager
        if (mgr.getNotificationChannel(CHANNEL_PROGRESS) == null) {
            val ch = NotificationChannel(
                CHANNEL_PROGRESS,
                "背景翻譯進度",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "顯示漫畫在背景翻譯時的即時進度"
                setShowBadge(false)
            }
            mgr.createNotificationChannel(ch)
        }
        if (mgr.getNotificationChannel(CHANNEL_DONE) == null) {
            val ch = NotificationChannel(
                CHANNEL_DONE,
                "翻譯完成通知",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "背景漫畫全部翻譯完成時提醒"
            }
            mgr.createNotificationChannel(ch)
        }
    }

    private fun buildProgressNotification(status: BackgroundQueueStatus): Notification {
        val openIntent = buildOpenReaderPendingIntent(status.bookId, status.firstPageId, requestCode = 101)
        val stopIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, TranslationForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val indeterminate = status.total <= 1
        return NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_komapop)
            .setContentTitle(BackgroundNotificationFormatter.formatProgressTitle(status))
            .setContentText(BackgroundNotificationFormatter.formatProgressText(status))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(status.total.coerceAtLeast(1), status.done.coerceAtMost(status.total.coerceAtLeast(1)), indeterminate)
            .setContentIntent(openIntent)
            .addAction(0, "停止", stopIntent)
            .build()
    }

    private fun buildCompletionNotification(status: BackgroundQueueStatus): Notification {
        val openIntent = buildOpenReaderPendingIntent(status.bookId, status.firstPageId, requestCode = 201)
        return NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_stat_komapop)
            .setContentTitle(BackgroundNotificationFormatter.formatCompletionTitle(status))
            .setContentText(BackgroundNotificationFormatter.formatCompletionText(status))
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
    }

    private fun buildOpenReaderPendingIntent(
        bookId: String,
        pageId: String?,
        requestCode: Int,
    ): PendingIntent {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (bookId.isNotBlank()) putExtra(EXTRA_OPEN_BOOK_ID, bookId)
            if (!pageId.isNullOrBlank()) putExtra(EXTRA_OPEN_PAGE_ID, pageId)
        }
        return PendingIntent.getActivity(
            this,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_PROGRESS = "komapop_bg_progress"
        const val CHANNEL_DONE = "komapop_bg_done"
        const val NOTIF_ID_PROGRESS = 1001
        const val NOTIF_ID_DONE = 1002

        const val ACTION_START = "com.matth.komapop.ACTION_START_TRANSLATION"
        const val ACTION_STOP = "com.matth.komapop.ACTION_STOP_TRANSLATION"

        const val EXTRA_OPEN_BOOK_ID = "extra_open_book_id"
        const val EXTRA_OPEN_PAGE_ID = "extra_open_page_id"

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, TranslationForegroundService::class.java).setAction(ACTION_START)
                ContextCompat.startForegroundService(context, intent)
            }
        }
    }
}
