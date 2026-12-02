package com.workbuddy.luxsoundmeter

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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 前台服务：让测量在切换页面或锁屏后仍能持续进行，并在通知栏显示实时值。
 */
class MeterService : Service() {

    companion object {
        const val ACTION_START_LIGHT = "com.workbuddy.meter.START_LIGHT"
        const val ACTION_START_SOUND = "com.workbuddy.meter.START_SOUND"
        const val ACTION_STOP_LIGHT = "com.workbuddy.meter.STOP_LIGHT"
        const val ACTION_STOP_SOUND = "com.workbuddy.meter.STOP_SOUND"
        const val ACTION_STOP_ALL = "com.workbuddy.meter.STOP_ALL"

        private const val CHANNEL_ID = "meter_channel"
        private const val NOTIF_ID = 1001
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var currentType: MeterType? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        MeterEngine.init(this)
        applySettings()
        observeEngine()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_LIGHT -> startMeter(MeterType.LIGHT)
            ACTION_START_SOUND -> startMeter(MeterType.SOUND)
            ACTION_STOP_LIGHT -> stopMeter(MeterType.LIGHT)
            ACTION_STOP_SOUND -> stopMeter(MeterType.SOUND)
            ACTION_STOP_ALL -> stopAllAndFinish()
        }
        return START_NOT_STICKY
    }

    private fun applySettings() {
        val settings = SessionStore.loadSettings(this)
        MeterEngine.alertEnabled = settings.alertEnabled
        MeterEngine.lightAlertThreshold = settings.lightThreshold
        MeterEngine.soundAlertThreshold = settings.soundThreshold
    }

    private fun startMeter(type: MeterType) {
        applySettings()
        if (!MeterEngine.start(type)) {
            // 启动失败时只在没有任何测量运行的情况下结束服务，避免误停另一路测量
            if (!MeterEngine.isRecording(MeterType.LIGHT) &&
                !MeterEngine.isRecording(MeterType.SOUND)
            ) {
                stopSelf()
            }
            return
        }
        currentType = type
        val title = if (type == MeterType.LIGHT)
            getString(R.string.notification_title_light)
        else
            getString(R.string.notification_title_sound)
        showForeground(title)
    }

    private fun stopMeter(type: MeterType) {
        val snapshot = MeterEngine.stop(type)
        MeterEngine.buildSession(snapshot)?.let { SessionStore.addSession(this, it) }
        if (!MeterEngine.isRecording(MeterType.LIGHT) && !MeterEngine.isRecording(MeterType.SOUND)) {
            stopSelf()
        }
    }

    private fun stopAllAndFinish() {
        listOf(MeterType.LIGHT, MeterType.SOUND).forEach { type ->
            if (MeterEngine.isRecording(type)) {
                val snapshot = MeterEngine.stop(type)
                MeterEngine.buildSession(snapshot)?.let { SessionStore.addSession(this, it) }
            }
        }
        stopSelf()
    }

    private fun observeEngine() {
        scope.launch {
            MeterEngine.light.collect { snap ->
                if (snap.isRecording && currentType == MeterType.LIGHT) {
                    updateNotification("${formatValue(snap.current)} ${getString(R.string.unit_lux)}")
                }
            }
        }
        scope.launch {
            MeterEngine.sound.collect { snap ->
                if (snap.isRecording && currentType == MeterType.SOUND) {
                    updateNotification("${formatValue(snap.current)} ${getString(R.string.unit_db)}")
                }
            }
        }
    }

    private fun showForeground(content: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID, buildNotification(content),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIF_ID, buildNotification(content))
        }
    }

    private fun updateNotification(content: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIF_ID, buildNotification(content))
    }

    private fun buildNotification(content: String): Notification {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(this, 0, openIntent, flags)

        val stopIntent = Intent(this, MeterService::class.java).apply { action = ACTION_STOP_ALL }
        val stopPending = PendingIntent.getService(this, 1, stopIntent, flags)

        val title = when (currentType) {
            MeterType.LIGHT -> getString(R.string.notification_title_light)
            MeterType.SOUND -> getString(R.string.notification_title_sound)
            else -> getString(R.string.measuring)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_light)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(openPending)
            .addAction(
                R.drawable.ic_stop,
                getString(R.string.notification_stop),
                stopPending
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun formatValue(value: Float): String =
        String.format(Locale.getDefault(), "%.1f", value)

    override fun onDestroy() {
        // 兜底：服务意外销毁时保存正在进行的数据，避免丢失记录
        listOf(MeterType.LIGHT, MeterType.SOUND).forEach { type ->
            if (MeterEngine.isRecording(type)) {
                val snapshot = MeterEngine.stop(type)
                MeterEngine.buildSession(snapshot)?.let { SessionStore.addSession(this, it) }
            }
        }
        scope.cancel()
        super.onDestroy()
    }
}
