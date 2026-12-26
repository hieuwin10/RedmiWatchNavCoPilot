package com.redmiwatch.navcopilot.bridge.listener

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Build
import android.service.notification.StatusBarNotification
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.redmiwatch.navcopilot.core.model.NotificationSnapshot
import com.redmiwatch.navcopilot.core.model.RawRgbaBitmap
import kotlin.math.max

/**
 * Safely maps Android StatusBarNotification into pure-JVM NotificationSnapshot
 * without relying on restricted RemoteViews reflection APIs on Android 14/15.
 */
class SbnSnapshotMapper {

    fun map(
        hostContext: Context,
        sbn: StatusBarNotification,
        includeRemoteViews: Boolean,
        includeBitmap: Boolean
    ): NotificationSnapshot {
        val n = sbn.notification
        val e = n.extras

        val largeIconBmp = if (includeBitmap) {
            extractIconBitmap(hostContext, n.getLargeIcon())
                ?: getParcelableBitmap(e, Notification.EXTRA_LARGE_ICON)
                ?: getParcelableBitmap(e, Notification.EXTRA_LARGE_ICON_BIG)
        } else null

        var rvTexts = emptyList<String>()
        var rvArrowBmp: Bitmap? = null

        val shouldInspectRv = includeRemoteViews &&
            (e.getCharSequence(Notification.EXTRA_TEXT).isNullOrBlank() ||
                e.getCharSequence(Notification.EXTRA_SUB_TEXT).isNullOrBlank() ||
                largeIconBmp == null)

        if (shouldInspectRv) {
            val extracted = safeExtractRemoteViews(hostContext, sbn.packageName, n)
            rvTexts = extracted.texts
            if (includeBitmap) rvArrowBmp = extracted.arrowBitmap
        }

        val lines = e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()

        val largeIconPixels = largeIconBmp?.let(::bitmapToRawRgba)
        val rvArrowPixels = rvArrowBmp?.let(::bitmapToRawRgba)
        largeIconBmp?.recycle()
        rvArrowBmp?.recycle()

        return NotificationSnapshot(
            key = sbn.key,
            packageName = sbn.packageName,
            notificationId = sbn.id,
            channelId = n.channelId,
            postTimeMs = sbn.postTime,
            isOngoing = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0,
            category = n.category,
            title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim(),
            titleBig = e.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()?.trim(),
            text = e.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim(),
            bigText = e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim(),
            subText = e.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim(),
            infoText = e.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString()?.trim(),
            textLines = lines,
            conversationTitle = e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim(),
            largeIconPixels = largeIconPixels,
            remoteViewTexts = rvTexts,
            remoteViewArrowPixels = rvArrowPixels
        )
    }

    private fun getParcelableBitmap(bundle: android.os.Bundle, key: String): Bitmap? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            bundle.getParcelable(key, Bitmap::class.java)
        } else {
            @Suppress("DEPRECATION")
            bundle.getParcelable(key) as? Bitmap
        }

    private fun bitmapToRawRgba(bmp: Bitmap): RawRgbaBitmap? {
        if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) return null
        val target = if (max(bmp.width, bmp.height) > 64) {
            val scale = 64f / max(bmp.width, bmp.height)
            Bitmap.createScaledBitmap(
                bmp,
                max(1, (bmp.width * scale).toInt()),
                max(1, (bmp.height * scale).toInt()),
                true
            )
        } else bmp
        val pixels = IntArray(target.width * target.height)
        target.getPixels(pixels, 0, target.width, 0, 0, target.width, target.height)
        val raw = RawRgbaBitmap(target.width, target.height, pixels)
        if (target !== bmp) target.recycle()
        return raw
    }

    private data class RemoteViewsResult(
        val texts: List<String>,
        val arrowBitmap: Bitmap?
    )

    @Suppress("DEPRECATION")
    private fun safeExtractRemoteViews(
        hostContext: Context,
        pkg: String,
        notification: Notification
    ): RemoteViewsResult {
        val viewsToTry = listOfNotNull(notification.bigContentView, notification.contentView)
        if (viewsToTry.isEmpty()) return RemoteViewsResult(emptyList(), null)

        val pkgCtx = runCatching {
            hostContext.createPackageContext(pkg, Context.CONTEXT_IGNORE_SECURITY)
        }.getOrElse { return RemoteViewsResult(emptyList(), null) }

        val collectedTexts = LinkedHashSet<String>()
        var bestArrow: Bitmap? = null
        var bestArrowScore = 0

        for (rv in viewsToTry) {
            runCatching {
                val root = FrameLayout(hostContext)
                val inflated = rv.apply(pkgCtx, root)
                inflated.measure(
                    View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.AT_MOST)
                )
                inflated.layout(0, 0, max(1, inflated.measuredWidth), max(1, inflated.measuredHeight))
                walkViewTree(inflated, collectedTexts) { img ->
                    val score = scoreArrowCandidate(img)
                    if (score > bestArrowScore) {
                        val bmp = drawableToBitmap(img.drawable, maxDim = 64)
                        if (bmp != null) {
                            bestArrow?.recycle()
                            bestArrow = bmp
                            bestArrowScore = score
                        }
                    }
                }
            }
        }
        return RemoteViewsResult(collectedTexts.toList(), bestArrow)
    }

    private fun walkViewTree(
        view: View,
        outTexts: MutableSet<String>,
        onImage: (ImageView) -> Unit
    ) {
        if (view.visibility != View.VISIBLE) return
        when (view) {
            is TextView -> {
                val txt = view.text?.toString()?.trim()
                if (!txt.isNullOrEmpty() && txt.length <= 180) outTexts.add(txt)
            }
            is ImageView -> if (view.drawable != null) onImage(view)
            is ViewGroup -> {
                for (i in 0 until view.childCount) {
                    walkViewTree(view.getChildAt(i), outTexts, onImage)
                }
            }
        }
    }

    private fun scoreArrowCandidate(img: ImageView): Int {
        val w = img.measuredWidth.takeIf { it > 0 } ?: img.drawable.intrinsicWidth
        val h = img.measuredHeight.takeIf { it > 0 } ?: img.drawable.intrinsicHeight
        if (w < 24 || h < 24) return 0
        val ratio = w.toFloat() / h.toFloat()
        if (ratio !in 0.65f..1.5f) return 0
        return w * h
    }

    private fun extractIconBitmap(context: Context, icon: Icon?): Bitmap? {
        if (icon == null) return null
        return runCatching { drawableToBitmap(icon.loadDrawable(context), maxDim = 64) }.getOrNull()
    }

    private fun drawableToBitmap(drawable: Drawable?, maxDim: Int): Bitmap? {
        if (drawable == null) return null
        if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
            val src = drawable.bitmap
            return if (max(src.width, src.height) <= maxDim) {
                src.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                val scale = maxDim.toFloat() / max(src.width, src.height)
                Bitmap.createScaledBitmap(
                    src,
                    max(1, (src.width * scale).toInt()),
                    max(1, (src.height * scale).toInt()),
                    true
                )
            }
        }
        val w = drawable.intrinsicWidth.coerceIn(32, maxDim)
        val h = drawable.intrinsicHeight.coerceIn(32, maxDim)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, w, h)
        drawable.draw(canvas)
        return bmp
    }
}
