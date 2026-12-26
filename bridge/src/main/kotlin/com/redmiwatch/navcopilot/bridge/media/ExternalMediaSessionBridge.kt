package com.redmiwatch.navcopilot.bridge.media

import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import com.redmiwatch.navcopilot.core.contract.ZeroExtraPermissionMediaSessionProvider
import com.redmiwatch.navcopilot.core.model.ExternalMediaState
import com.redmiwatch.navcopilot.core.model.MediaAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Reads and controls Spotify, YouTube Music, Zing MP3, etc. using the existing
 * NotificationListenerService ComponentName (0 extra permissions, no AccessibilityService).
 */
class ExternalMediaSessionBridge(
    private val context: Context,
    private val onMediaStateChanged: (ExternalMediaState?) -> Unit = {}
) {
    private val sessionManager = context.getSystemService(MediaSessionManager::class.java)
    private val listenerComponent = ZeroExtraPermissionMediaSessionProvider.listenerComponent(context)

    private var activeController: MediaController? = null
    private var started = false

    private val _mediaState = MutableStateFlow<ExternalMediaState?>(null)
    val mediaState: StateFlow<ExternalMediaState?> = _mediaState.asStateFlow()

    private val sessionsChangedListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        bindBestController(list.orEmpty())
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = pushCurrentState()
        override fun onPlaybackStateChanged(state: PlaybackState?) = pushCurrentState()
        override fun onSessionDestroyed() {
            activeController = null
            _mediaState.value = null
            onMediaStateChanged(null)
        }
    }

    fun start() {
        if (started) return
        val ok = runCatching {
            sessionManager?.addOnActiveSessionsChangedListener(sessionsChangedListener, listenerComponent)
            bindBestController(ZeroExtraPermissionMediaSessionProvider.getExternalActiveControllers(context))
            true
        }.getOrDefault(false)
        started = ok
    }

    fun stop() {
        if (started) {
            runCatching { sessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener) }
            started = false
        }
        runCatching { activeController?.unregisterCallback(controllerCallback) }
        activeController = null
        _mediaState.value = null
        onMediaStateChanged(null)
    }

    fun dispatch(action: MediaAction): Boolean {
        val controller = activeController ?: run {
            bindBestController(ZeroExtraPermissionMediaSessionProvider.getExternalActiveControllers(context))
            activeController
        } ?: return false
        val controls = controller.transportControls
        val isPlaying = controller.playbackState?.state == PlaybackState.STATE_PLAYING
        when (action) {
            MediaAction.PLAY_PAUSE -> if (isPlaying) controls.pause() else controls.play()
            MediaAction.PLAY -> controls.play()
            MediaAction.PAUSE -> controls.pause()
            MediaAction.NEXT -> controls.skipToNext()
            MediaAction.PREVIOUS -> controls.skipToPrevious()
        }
        return true
    }

    private fun bindBestController(controllers: List<MediaController>) {
        val candidates = controllers.filter { it.packageName != context.packageName }
        val picked = candidates.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: candidates.firstOrNull()

        if (picked?.sessionToken != activeController?.sessionToken) {
            runCatching { activeController?.unregisterCallback(controllerCallback) }
            activeController = picked
            runCatching { activeController?.registerCallback(controllerCallback) }
        }
        pushCurrentState()
    }

    private fun pushCurrentState() {
        val ctrl = activeController ?: run {
            _mediaState.value = null
            onMediaStateChanged(null)
            return
        }
        val meta = ctrl.metadata
        val pb = ctrl.playbackState
        val pkg = ctrl.packageName
        val label = runCatching {
            val ai = context.packageManager.getApplicationInfo(pkg, 0)
            context.packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(pkg.substringAfterLast('.'))

        val state = ExternalMediaState(
            packageName = pkg,
            appLabel = label,
            title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty().ifBlank { "Đang phát media" },
            artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
            isPlaying = pb?.state == PlaybackState.STATE_PLAYING,
            durationMs = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L,
            positionMs = pb?.position ?: 0L
        )
        _mediaState.value = state
        onMediaStateChanged(state)
    }
}
