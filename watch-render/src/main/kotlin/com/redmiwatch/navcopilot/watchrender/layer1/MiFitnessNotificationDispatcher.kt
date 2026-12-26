package com.redmiwatch.navcopilot.watchrender.layer1

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.RenderedWatchTextCard
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import com.redmiwatch.navcopilot.watchrender.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean

data class WatchNotificationPayload(
    val notificationId: Int,
    val channelId: String,
    val title: String,
    val previewText: String,
    val bigTextWithNonce: String,
    val isSilent: Boolean,
    val isOngoing: Boolean = false,
    val isLocalOnly: Boolean = false,
    val category: String = NotificationCompat.CATEGORY_MESSAGE,
    val groupKey: String = "watch_tactical_isolated_$notificationId",
    val timeoutAfterMs: Long = 45_000L
)

/** Abstraction allowing JVM unit testing of the Ping-Pong Non-Ongoing Repost Trick. */
interface WatchNotificationPoster {
    fun ensureChannels()
    fun hasPostPermission(): Boolean
    fun post(payload: WatchNotificationPayload)
    fun cancel(notificationId: Int)
}

class AndroidWatchNotificationPoster(
    private val context: Context
) : WatchNotificationPoster {

    private val notificationManager = NotificationManagerCompat.from(context)

    override fun ensureChannels() {
        val sysNm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val navChannel = NotificationChannel(
            MiFitnessNotificationDispatcher.CHANNEL_WATCH_TACTICAL_NAV,
            "Bản đồ Chiến thuật Đồng hồ (Dẫn đường)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Đẩy thẻ mini-map hướng rẽ sang Redmi Watch 5 Lite qua Mi Fitness"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 90)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val hazardChannel = NotificationChannel(
            MiFitnessNotificationDispatcher.CHANNEL_WATCH_URGENT_HAZARD,
            "Cảnh báo Phạt nguội Waze & Tốc độ (Đồng hồ)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Cảnh báo ưu tiên tức thì camera phạt nguội, cảnh sát và quá tốc độ"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 140, 80, 140)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val geminiChannel = NotificationChannel(
            MiFitnessNotificationDispatcher.CHANNEL_WATCH_GEMINI_REPLY,
            "Trợ lý Gemini Cổ tay (Thẻ trả lời)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Hiển thị thẻ câu trả lời và địa điểm từ Gemini lên Redmi Watch 5 Lite"
            enableVibration(true)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val silentRestoreChannel = NotificationChannel(
            MiFitnessNotificationDispatcher.CHANNEL_WATCH_SILENT_RESTORE,
            "Khôi phục Nền Thẻ Dẫn đường (Không rung)",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Khôi phục thẻ dẫn đường sau khi cảnh báo Preempt hết hạn mà không gây rung lại"
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        sysNm.createNotificationChannels(
            listOf(navChannel, hazardChannel, geminiChannel, silentRestoreChannel)
        )
    }

    override fun hasPostPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    override fun post(payload: WatchNotificationPayload) {
        val notification = NotificationCompat.Builder(context, payload.channelId)
            .setSmallIcon(R.drawable.ic_watch_nav_vector)
            .setContentTitle(payload.title)
            .setContentText(payload.previewText)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(payload.title)
                    .bigText(payload.bigTextWithNonce)
            )
            .setCategory(payload.category)
            .setPriority(if (payload.isSilent) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_MAX)
            .setSilent(payload.isSilent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(false)
            .setOnlyAlertOnce(payload.isSilent)
            .setAutoCancel(true)
            .setLocalOnly(false)
            .setGroup(payload.groupKey)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setTimeoutAfter(payload.timeoutAfterMs)
            .build().apply {
                flags = flags and Notification.FLAG_ONGOING_EVENT.inv()
                flags = flags and Notification.FLAG_NO_CLEAR.inv()
            }
        runCatching { notificationManager.notify(payload.notificationId, notification) }
    }

    override fun cancel(notificationId: Int) {
        runCatching { notificationManager.cancel(notificationId) }
    }
}

/**
 * Dispatches Layer 1 tactical cards to Redmi Watch 5 Lite via stock Mi Fitness
 * using the Non-Ongoing Ping-Pong Repost Trick (cancel-before-post + ZWSP nonce).
 */
class MiFitnessNotificationDispatcher(
    private val gatekeeper: WatchConnectionGatekeeper,
    private val poster: WatchNotificationPoster,
    private val settleDelayMs: Long = CANCEL_BEFORE_POST_SETTLE_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    constructor(
        context: Context,
        gatekeeper: WatchConnectionGatekeeper
    ) : this(
        gatekeeper = gatekeeper,
        poster = AndroidWatchNotificationPoster(context.applicationContext)
    )

    companion object {
        const val CHANNEL_WATCH_TACTICAL_NAV = "watch_tactical_nav_v1"
        const val CHANNEL_WATCH_URGENT_HAZARD = "watch_urgent_hazard_v1"
        const val CHANNEL_WATCH_GEMINI_REPLY = "watch_gemini_reply_v1"
        const val CHANNEL_WATCH_SILENT_RESTORE = "watch_silent_restore_v1"

        const val NAV_SLOT_A = 2101
        const val NAV_SLOT_B = 2102
        const val HAZARD_SLOT_A = 2201
        const val HAZARD_SLOT_B = 2202
        const val GEMINI_SLOT_A = 2301
        const val GEMINI_SLOT_B = 2302

        const val CANCEL_BEFORE_POST_SETTLE_MS = 40L
        const val NONCE_ZWSP = "\u200B"
        const val NONCE_ZWNJ = "\u200C"
    }

    private val dispatchMutex = Mutex()
    private var useSlotAForNav = true
    private var useSlotAForHazard = true
    private var useSlotAForGemini = true
    private val zeroWidthToggle = AtomicBoolean(false)

    private val _lastDispatchedCard = MutableStateFlow<RenderedWatchTextCard?>(null)
    val lastDispatchedCard: StateFlow<RenderedWatchTextCard?> = _lastDispatchedCard.asStateFlow()

    private val _lastDispatchLatencyMs = MutableStateFlow(0L)
    val lastDispatchLatencyMs: StateFlow<Long> = _lastDispatchLatencyMs.asStateFlow()

    init {
        poster.ensureChannels()
    }

    suspend fun dispatchToWatch(
        card: RenderedWatchTextCard,
        shouldVibrate: Boolean = true,
        isSilentRestore: Boolean = false
    ): Boolean = dispatchMutex.withLock {
        val startedAt = clockMs()
        if (!gatekeeper.isWatchConnectedFast && !gatekeeper.isLabBypassEnabled.value) return false
        if (card.priority == DispatchPriority.SILENT_HUD_ONLY) return false
        if (!poster.hasPostPermission()) return false

        if (isSilentRestore) {
            clearPreemptWatchCards()
        }

        val (baseChannelId, prevId, nextId) = selectSlotAndChannel(card.scenario)
        val isSilentPost = !shouldVibrate || isSilentRestore || card.priority == DispatchPriority.ADVISORY_LOW
        val effectiveChannelId = if (isSilentPost) CHANNEL_WATCH_SILENT_RESTORE else baseChannelId

        // Step 1: Cancel previous ping-pong slot so Mi Fitness clears the old card on the watch.
        poster.cancel(prevId)
        if (settleDelayMs > 0L) {
            delay(settleDelayMs)
        }

        // Step 2: Alternate invisible ZWSP/ZWNJ nonce so Mi Fitness does not dedup identical warnings.
        val nonceSuffix = if (zeroWidthToggle.getAndSet(!zeroWidthToggle.get())) NONCE_ZWSP else NONCE_ZWNJ
        val payload = WatchNotificationPayload(
            notificationId = nextId,
            channelId = effectiveChannelId,
            title = card.title,
            previewText = card.bodyLines.firstOrNull().orEmpty(),
            bigTextWithNonce = card.fullBigText + nonceSuffix,
            isSilent = isSilentPost,
            isOngoing = false,
            isLocalOnly = false,
            category = NotificationCompat.CATEGORY_MESSAGE,
            groupKey = "watch_tactical_isolated_$nextId"
        )

        poster.post(payload)
        _lastDispatchedCard.value = card
        _lastDispatchLatencyMs.value = (clockMs() - startedAt).coerceAtLeast(0L)
        true
    }

    fun clearPreemptWatchCards() {
        listOf(HAZARD_SLOT_A, HAZARD_SLOT_B, GEMINI_SLOT_A, GEMINI_SLOT_B)
            .forEach { poster.cancel(it) }
    }

    fun clearAllWatchCards() {
        listOf(NAV_SLOT_A, NAV_SLOT_B, HAZARD_SLOT_A, HAZARD_SLOT_B, GEMINI_SLOT_A, GEMINI_SLOT_B)
            .forEach { poster.cancel(it) }
    }

    private fun selectSlotAndChannel(scenario: WatchCardScenario): Triple<String, Int, Int> =
        when (scenario) {
            WatchCardScenario.WAZE_HAZARD_PREEMPT,
            WatchCardScenario.OVERSPEED_WARNING -> {
                val prev = if (useSlotAForHazard) HAZARD_SLOT_B else HAZARD_SLOT_A
                val next = if (useSlotAForHazard) HAZARD_SLOT_A else HAZARD_SLOT_B
                useSlotAForHazard = !useSlotAForHazard
                Triple(CHANNEL_WATCH_URGENT_HAZARD, prev, next)
            }
            WatchCardScenario.GEMINI_ANSWER -> {
                val prev = if (useSlotAForGemini) GEMINI_SLOT_B else GEMINI_SLOT_A
                val next = if (useSlotAForGemini) GEMINI_SLOT_A else GEMINI_SLOT_B
                useSlotAForGemini = !useSlotAForGemini
                Triple(CHANNEL_WATCH_GEMINI_REPLY, prev, next)
            }
            else -> {
                val prev = if (useSlotAForNav) NAV_SLOT_B else NAV_SLOT_A
                val next = if (useSlotAForNav) NAV_SLOT_A else NAV_SLOT_B
                useSlotAForNav = !useSlotAForNav
                Triple(CHANNEL_WATCH_TACTICAL_NAV, prev, next)
            }
        }
}
