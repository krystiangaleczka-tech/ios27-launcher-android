package pl.hibanax.luma

import android.app.PendingIntent
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.media.session.MediaSession
import android.view.*
import android.widget.TextView
import androidx.core.view.ViewCompat
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Identity checked again on tap. Only an explicit tap may open an activity, never a transport
 * command.
 */
internal sealed interface OverlayItem {
    data class Countdown(val until: Long) : OverlayItem

    data class Player(val token: MediaSession.Token, val action: PendingIntent) : OverlayItem
}

internal fun overlayItem(now: Long): OverlayItem? {
    val end = Live.deadline ?: 0L
    val player = Live.music?.takeIf { it.playing && it.open?.isActivity == true }
    return when {
        end > now && (player == null || Live.pinned !is ActivityKey.Media) ->
            OverlayItem.Countdown(end)
        player != null -> OverlayItem.Player(player.token, requireNotNull(player.open))
        else -> null
    }
}

/** A single small window. Android owns the status bar, PiP windows and overlay visibility. */
internal class CapsuleWindow(
    service: Context,
    private val dismiss: () -> Unit,
    disable: () -> Unit,
    open: (OverlayItem) -> Unit,
) {
    private val context =
        service.createWindowContext(
            service
                .getSystemService(DisplayManager::class.java)
                .getDisplay(Display.DEFAULT_DISPLAY),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            null,
        )
    private val windows = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private var item: OverlayItem? = null
    private var closed = false
    private var suspended = false
    private val pill =
        object : TextView(context) {
                private var startX = 0f
                private var startY = 0f
                private var moved = false
                private var pressedItem: OverlayItem? = null
                private val slop = ViewConfiguration.get(context).scaledTouchSlop

                // Filter swipes before dispatch. Android's ordinary TextView handling owns
                // clicks, long presses and accessibility activation.
                override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            startX = event.rawX
                            startY = event.rawY
                            pressedItem = item
                            moved = false
                        }
                        MotionEvent.ACTION_POINTER_DOWN,
                        MotionEvent.ACTION_CANCEL -> pressedItem = null
                    }
                    val dx = abs(event.rawX - startX)
                    val dy = abs(event.rawY - startY)
                    if (
                        !moved &&
                            (maxOf(dx, dy) > slop || item != pressedItem || pressedItem == null)
                    ) {
                        moved = true
                        val cancel = MotionEvent.obtain(event)
                        try {
                            cancel.action = MotionEvent.ACTION_CANCEL
                            super.dispatchTouchEvent(cancel)
                        } finally {
                            cancel.recycle()
                        }
                    }
                    if (!moved) return super.dispatchTouchEvent(event)
                    if (
                        event.actionMasked == MotionEvent.ACTION_UP &&
                            item == pressedItem &&
                            pressedItem != null &&
                            dx >= 36 * density &&
                            dx > dy
                    )
                        dismiss()
                    return true
                }

                // Some window managers detach or hide an overlay instead of rejecting addView.
                // Do not repeatedly attach it over the protected window.
                override fun onWindowVisibilityChanged(visibility: Int) {
                    super.onWindowVisibilityChanged(visibility)
                    if (visibility != VISIBLE) suspendedBySystem()
                }

                override fun onDetachedFromWindow() {
                    super.onDetachedFromWindow()
                    suspendedBySystem()
                }
            }
            .apply {
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                textSize = 14f
                isSingleLine = true
                background =
                    GradientDrawable().apply {
                        setColor(0xFA050507.toInt())
                        cornerRadius = 32 * density
                    }
                setOnClickListener {
                    if (!closed && !suspended && isShown && isAttachedToWindow) item?.let(open)
                }
                setOnLongClickListener {
                    if (!closed) disable()
                    true
                }
                ViewCompat.addAccessibilityAction(this, "Ukryj do powrotu na pulpit") { _, _ ->
                    if (!closed) dismiss()
                    true
                }
            }

    private fun suspendedBySystem() {
        if (closed || suspended) return
        suspended = true
        android.os.Handler(context.mainLooper).post { if (!closed) dismiss() }
    }

    fun attach() {
        windows.addView(
            pill,
            WindowManager.LayoutParams(
                    (164 * density).roundToInt(),
                    (48 * density).roundToInt(),
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT,
                )
                .apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = (6 * density).roundToInt()
                },
        )
    }

    fun update(next: OverlayItem, now: Long) {
        item = next
        val label =
            when (next) {
                is OverlayItem.Countdown -> "◷   " + countdown(next.until, now)
                is OverlayItem.Player -> "♫   Muzyka"
            }
        if (pill.text.toString() != label) {
            pill.text = label
            pill.contentDescription =
                (if (next is OverlayItem.Countdown) "Minutnik " + countdown(next.until, now)
                else "Muzyka") + ". Przytrzymaj, aby wyłączyć nakładkę"
        }
    }

    fun close() {
        closed = true
        item = null
        pill.visibility = View.GONE
        runCatching { windows.removeViewImmediate(pill) }
    }
}
