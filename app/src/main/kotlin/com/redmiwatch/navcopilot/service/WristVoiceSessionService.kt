package com.redmiwatch.navcopilot.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeperProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Short-lived Android 14/15 compliant FGS dedicated exclusively to Wrist Gemini SCO microphone sessions.
 * Started right before AudioRecord(VOICE_COMMUNICATION) and stopped immediately inside finally {}.
 */
class WristVoiceSessionService : Service() {

    companion object {
        private const val TAG = "ScoBridge"
        const val CHANNEL_ID = "wrist_voice_sco_fgs"
        const val NOTIFICATION_ID = 4106
        const val ACTION_START_WRIST_VOICE_SCO = "com.redmiwatch.navcopilot.action.START_WRIST_VOICE_SCO"
        const val ACTION_STOP_WRIST_VOICE_SCO = "com.redmiwatch.navcopilot.action.STOP_WRIST_VOICE_SCO"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_WRIST_VOICE_SCO) {
            stopGracefully()
            return START_NOT_STICKY
        }

        val resolvedMask = ForegroundServiceTypeResolver.resolveVoiceSessionTypes(this)
        val gatekeeper = (applicationContext as? WatchConnectionGatekeeperProvider)?.gatekeeper
        val allowed = gatekeeper != null && (gatekeeper.isWatchConnectedFast || gatekeeper.isLabBypassEnabled.value)

        // Android 14+ throws SecurityException if startForeground receives 0 for a typed FGS.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && resolvedMask == 0) {
            Log.w(TAG, "WristVoiceSessionService missing BT_CONNECT/RECORD_AUDIO on API 34+, stopping safely")
            stopSelf()
            return START_NOT_STICKY
        }

        val ok = runCatching {
            ForegroundServiceTypeResolver.promoteSafely(
                service = this,
                notificationId = NOTIFICATION_ID,
                notification = buildNotification(),
                resolvedMask = resolvedMask
            )
            true
        }.getOrElse { err ->
            Log.w(TAG, "WristVoiceSessionService startForeground failed: ${err.message}")
            false
        }

        if (!ok || !allowed) {
            stopGracefully()
            return START_NOT_STICKY
        }

        _isRunning.value = true
        Log.i(TAG, "WristVoiceSessionService active fgs=${ForegroundServiceTypeResolver.describeMask(resolvedMask)}")
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        _isRunning.value = false
        Log.i(TAG, "WristVoiceSessionService destroyed (mic released)")
        super.onDestroy()
    }

    private fun stopGracefully() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        _isRunning.value = false
        stopSelf()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Phiên Micro Gemini Cổ tay (SCO)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Hoạt động ngắn hạn khi thu giọng nói từ Redmi Watch 5 Lite"
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Gemini Cổ tay (HFP SCO)")
            .setContentText("Đang mở Micro/Loa Redmi Watch 5 Lite...")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .build()
}
