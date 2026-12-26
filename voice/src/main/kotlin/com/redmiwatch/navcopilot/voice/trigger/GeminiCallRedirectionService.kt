package com.redmiwatch.navcopilot.voice.trigger

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telecom.CallRedirectionService
import android.telecom.PhoneAccountHandle
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeperProvider
import com.redmiwatch.navcopilot.core.contract.WristTriggerSource
import com.redmiwatch.navcopilot.core.contract.WristVoiceTriggerProvider

/** Pure-JVM matcher for virtual favorite contact numbers triggering Wrist Gemini at 0ms. */
object GeminiMagicNumberMatcher {
    val MAGIC_GEMINI_NUMBERS: Set<String> = setOf("*999", "0000", "00000999", "#999")
    private val STRIP_RE = Regex("[\\s\\-()]")

    fun normalize(rawSchemeSpecificPart: String?): String =
        rawSchemeSpecificPart.orEmpty().replace(STRIP_RE, "").trim()

    fun isMagicGeminiNumber(rawSchemeSpecificPart: String?): Boolean =
        normalize(rawSchemeSpecificPart) in MAGIC_GEMINI_NUMBERS
}

/**
 * Intercepts calls placed to the watch favorite contact "🤖 Gemini" (*999 / 0000 / #999),
 * cancels them at 0ms before any carrier ring/charge, waits 250ms for HFP IDLE settle,
 * and triggers the Wrist Gemini SCO voice session.
 * Real phone calls pass through unmodified via placeCallUnmodified().
 */
class GeminiCallRedirectionService : CallRedirectionService() {

    companion object {
        const val HFP_SETTLE_DELAY_MS = 250L

        fun isRoleAvailable(context: Context): Boolean = runCatching {
            val rm = context.getSystemService(RoleManager::class.java)
            rm?.isRoleAvailable(RoleManager.ROLE_CALL_REDIRECTION) == true
        }.getOrDefault(false)

        fun isRoleHeld(context: Context): Boolean = runCatching {
            val rm = context.getSystemService(RoleManager::class.java)
            rm?.isRoleHeld(RoleManager.ROLE_CALL_REDIRECTION) == true
        }.getOrDefault(false)

        fun createRoleRequestIntent(context: Context): Intent? = runCatching {
            val rm = context.getSystemService(RoleManager::class.java) ?: return null
            if (rm.isRoleAvailable(RoleManager.ROLE_CALL_REDIRECTION) &&
                !rm.isRoleHeld(RoleManager.ROLE_CALL_REDIRECTION)
            ) {
                rm.createRequestRoleIntent(RoleManager.ROLE_CALL_REDIRECTION)
            } else {
                null
            }
        }.getOrNull()
    }

    override fun onPlaceCall(
        handle: Uri,
        initialPhoneAccount: PhoneAccountHandle,
        allowInteractiveResponse: Boolean
    ) {
        val decoded = Uri.decode(handle.schemeSpecificPart.orEmpty())
        if (!GeminiMagicNumberMatcher.isMagicGeminiNumber(decoded)) {
            placeCallUnmodified()
            return
        }

        // Cancel immediately before modem dials (0ms ring, 0 VND cost).
        cancelCall()

        val gatekeeper = (applicationContext as? WatchConnectionGatekeeperProvider)?.gatekeeper
        val triggerSink = (applicationContext as? WristVoiceTriggerProvider)?.wristVoiceTriggerSink
        val allowed = gatekeeper != null && (gatekeeper.isWatchConnectedFast || gatekeeper.isLabBypassEnabled.value)
        if (allowed && triggerSink != null) {
            triggerSink.onWristTriggerActivated(
                source = WristTriggerSource.WATCH_FAVORITE_CONTACT,
                initialSettleDelayMs = HFP_SETTLE_DELAY_MS
            )
        }
    }
}
