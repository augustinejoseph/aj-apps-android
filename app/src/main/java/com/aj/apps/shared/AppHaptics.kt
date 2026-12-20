package com.aj.apps.shared

import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

internal object AppHaptics {
    private fun preferences(context: Context) = context.applicationContext.getSharedPreferences("app-feedback", Context.MODE_PRIVATE)
    fun enabled(context: Context) = preferences(context).getBoolean("haptics", true)
    fun setEnabled(context: Context, enabled: Boolean) { preferences(context).edit().putBoolean("haptics", enabled).apply() }
    private var lastFeedbackAt = 0L
    fun perform(view: View) {
        val now = android.os.SystemClock.uptimeMillis()
        if (enabled(view.context) && now - lastFeedbackAt >= 60) {
            lastFeedbackAt = now
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }
}

// Observe handled taps after children, without taking gestures away from buttons, scrolling or selection.
internal fun Modifier.appActionHaptics(view: View) = pointerInput(view) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
        var moved = false
        var multiple = false
        var handled = down.isConsumed
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Final)
            multiple = multiple || event.changes.size > 1
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            moved = moved || (change.position - down.position).getDistance() > viewConfiguration.touchSlop
            handled = handled || change.isConsumed
            if (!change.pressed) {
                if (handled && !moved && !multiple && change.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis) AppHaptics.perform(view)
                break
            }
        }
    }
}
