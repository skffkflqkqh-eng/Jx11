package com.example.jx11mapper

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

class Jx11AccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var currentPkg: String = ""

    private val longPressTimeoutMs = 450L
    private val doubleTapWindowMs = 260L

    private val longPressFired = mutableSetOf<Int>()
    private val longPressRunnables = mutableMapOf<Int, Runnable>()
    private val pendingSingleRunnables = mutableMapOf<Int, Runnable>()

    override fun onInterrupt() {
        handler.removeCallbacksAndMessages(null)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString().orEmpty()
            if (pkg.isNotEmpty() && pkg != packageName && !pkg.startsWith("com.android.systemui")) {
                currentPkg = pkg
                Jx11Prefs.saveLastForegroundPkg(this, pkg)
            }
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val devName = event.device?.name.orEmpty().uppercase()
        if (!devName.contains("JX-11") && !devName.contains("JX11")) {
            return false
        }

        val code = event.keyCode
        val profile = Jx11Prefs.resolveProfile(this, currentPkg)
        val hasCustom = Jx11Prefs.hasAnyMapping(this, profile, code)

        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.repeatCount > 0) return hasCustom
            Jx11Prefs.saveLastKeyCode(this, code)
            if (!hasCustom) return false

            val longAction = Jx11Prefs.getMapping(this, profile, code, PressType.LONG)
            if (longAction != ButtonAction.PASS_THROUGH) {
                val lpTask = Runnable {
                    longPressFired.add(code)
                    executeAction(longAction, profile)
                }
                longPressRunnables[code] = lpTask
                handler.postDelayed(lpTask, longPressTimeoutMs)
            }
            return true
        }

        if (event.action == KeyEvent.ACTION_UP) {
            longPressRunnables.remove(code)?.let { handler.removeCallbacks(it) }
            if (longPressFired.remove(code)) return true
            if (!hasCustom) return false

            val singleAction = Jx11Prefs.getMapping(this, profile, code, PressType.SINGLE)
            val doubleAction = Jx11Prefs.getMapping(this, profile, code, PressType.DOUBLE)

            if (doubleAction == ButtonAction.PASS_THROUGH) {
                executeAction(singleAction, profile)
                return true
            }

            val waiting = pendingSingleRunnables.remove(code)
            if (waiting != null) {
                handler.removeCallbacks(waiting)
                executeAction(doubleAction, profile)
            } else {
                val singleTask = Runnable {
                    pendingSingleRunnables.remove(code)
                    executeAction(singleAction, profile)
                }
                pendingSingleRunnables[code] = singleTask
                handler.postDelayed(singleTask, doubleTapWindowMs)
            }
            return true
        }
        return false
    }

    private fun executeAction(action: ButtonAction, profile: String) {
        val cfg = Jx11Prefs.getScrollProfile(this, profile)
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        when (action) {
            ButtonAction.PASS_THROUGH -> Unit
            ButtonAction.SCROLL_DOWN -> swipeVertical(fromBottom = !cfg.invertWheel, cfg = cfg)
            ButtonAction.SCROLL_UP -> swipeVertical(fromBottom = cfg.invertWheel, cfg = cfg)
            ButtonAction.PAGE_NEXT -> swipeHorizontal(fromRight = !cfg.invertWheel, cfg = cfg)
            ButtonAction.PAGE_PREV -> swipeHorizontal(fromRight = cfg.invertWheel, cfg = cfg)
            ButtonAction.VOL_UP -> audio.adjustVolume(AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            ButtonAction.VOL_DOWN -> audio.adjustVolume(AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            ButtonAction.MEDIA_PLAY_PAUSE -> {
                audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
                audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            }
            ButtonAction.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            ButtonAction.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    private fun swipeVertical(fromBottom: Boolean, cfg: ScrollProfile) {
        val dm = resources.displayMetrics
        val x = dm.widthPixels * 0.5f
        val halfSpan = (dm.heightPixels * cfg.distanceRatio) / 2f
        val centerY = dm.heightPixels * 0.5f
        val startY = if (fromBottom) centerY + halfSpan else centerY - halfSpan
        val endY = if (fromBottom) centerY - halfSpan else centerY + halfSpan
        dispatchLine(x, startY, x, endY, cfg.durationMs)
    }

    private fun swipeHorizontal(fromRight: Boolean, cfg: ScrollProfile) {
        val dm = resources.displayMetrics
        val y = dm.heightPixels * 0.5f
        val halfSpan = (dm.widthPixels * cfg.distanceRatio) / 2f
        val centerX = dm.widthPixels * 0.5f
        val startX = if (fromRight) centerX + halfSpan else centerX - halfSpan
        val endX = if (fromRight) centerX - halfSpan else centerX + halfSpan
        dispatchLine(startX, y, endX, y, cfg.durationMs)
    }

    private fun dispatchLine(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long) {
        val path = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }
}
