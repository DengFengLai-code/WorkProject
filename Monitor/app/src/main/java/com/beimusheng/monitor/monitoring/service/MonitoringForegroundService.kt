package com.beimusheng.monitor.monitoring.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.beimusheng.monitor.R

/**
 * 可见的前台服务骨架。Android 会持续显示通知，当前版本不进行屏幕、聊天或文件采集。
 */
class MonitoringForegroundService : Service() {
    /** 服务启动时创建通知渠道并将自己提升为前台服务。 */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        return START_STICKY
    }

    /** 本服务不提供绑定接口。 */
    override fun onBind(intent: Intent?): IBinder? = null

    /** 服务关闭时移除持续通知。 */
    override fun onDestroy() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    /** 创建 Android 8+ 必需的通知渠道。 */
    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(CHANNEL_ID, getString(R.string.monitor_notification_channel), NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** 构造员工始终可见的运行通知。 */
    private fun buildNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_monitor_notification)
        .setContentTitle(getString(R.string.monitor_notification_title))
        .setContentText(getString(R.string.monitor_notification_text))
        .setOngoing(true)
        .build()

    companion object {
        private const val CHANNEL_ID = "monitoring_status"
        private const val NOTIFICATION_ID = 1001

        /** 由界面启动可见的前台服务。 */
        fun start(context: Context) {
            val intent = Intent(context, MonitoringForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent) else context.startService(intent)
        }

        /** 由界面停止服务。 */
        fun stop(context: Context) = context.stopService(Intent(context, MonitoringForegroundService::class.java))
    }
}
