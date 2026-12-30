package app.matn

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator

val BLUE = Color.parseColor("#0EA5E9")
val SKY = Color.parseColor("#38BDF8")
val DARK = Color.parseColor("#0F172A")
val CARD = Color.parseColor("#1E293B")
val MUTED = Color.parseColor("#94A3B8")
val SUCCESS = Color.parseColor("#10B981")
val BG = Color.parseColor("#020617")

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()
fun Context.dpF(v: Float) = v * resources.displayMetrics.density

fun Context.round(r: Int, vararg colors: Int) = GradientDrawable(
    GradientDrawable.Orientation.TL_BR,
    if (colors.size == 1) intArrayOf(colors[0], colors[0]) else colors
).apply {
    cornerRadius = dp(r).toFloat()
}

fun View.press(scale: Float = 0.96f) = setOnTouchListener { v, e ->
    when (e.action) {
        MotionEvent.ACTION_DOWN -> v.animate().scaleX(scale).scaleY(scale).setDuration(90).start()
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
            v.animate().scaleX(1f).scaleY(1f).setDuration(160)
                .setInterpolator(OvershootInterpolator(1.4f)).start()
    }
    false
}

fun View.fadeIn(delay: Long = 0, duration: Long = 420) {
    alpha = 0f
    translationY = 36f
    animate()
        .alpha(1f)
        .translationY(0f)
        .setStartDelay(delay)
        .setDuration(duration)
        .setInterpolator(DecelerateInterpolator(1.4f))
        .start()
}

fun View.slideUp(delay: Long = 0) {
    alpha = 0f
    translationY = 80f
    animate()
        .alpha(1f)
        .translationY(0f)
        .setStartDelay(delay)
        .setDuration(380)
        .setInterpolator(DecelerateInterpolator(1.5f))
        .start()
}
