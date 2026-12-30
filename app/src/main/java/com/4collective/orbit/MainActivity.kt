package com.fourcollective.orbit

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {
    private var incoming by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        incoming = intent?.dataString
        AppLock.load(this)
        Glass.clarity = getSharedPreferences("orbit", MODE_PRIVATE).getFloat("glass", 0.55f)
        ThemeState.index = getSharedPreferences("orbit", MODE_PRIVATE).getInt("theme", 0)
        setContent {
            OrbitTheme {
                BrowserScreen(incoming) { incoming = null }
            }
        }
    }

    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        Gaze.look(event.x, event.y)
        if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
            mouse = event.isFromSource(android.view.InputDevice.SOURCE_MOUSE) &&
                event.buttonState and (android.view.MotionEvent.BUTTON_SECONDARY or android.view.MotionEvent.BUTTON_TERTIARY) == 0
        }
        if (!mouse) return super.dispatchTouchEvent(event)
        val finger = asTouch(event)
        val handled = super.dispatchTouchEvent(finger)
        finger.recycle()
        return handled
    }

    private var mouse = false

    private fun asTouch(event: android.view.MotionEvent): android.view.MotionEvent {
        val properties = Array(event.pointerCount) { index ->
            android.view.MotionEvent.PointerProperties().also {
                event.getPointerProperties(index, it)
                it.toolType = android.view.MotionEvent.TOOL_TYPE_FINGER
            }
        }
        val coordinates = Array(event.pointerCount) { index ->
            android.view.MotionEvent.PointerCoords().also { event.getPointerCoords(index, it) }
        }
        return android.view.MotionEvent.obtain(
            event.downTime, event.eventTime, event.action, event.pointerCount, properties, coordinates, event.metaState, 0,
            event.xPrecision, event.yPrecision, event.deviceId, event.edgeFlags, android.view.InputDevice.SOURCE_TOUCHSCREEN, event.flags
        )
    }

    override fun dispatchGenericMotionEvent(event: android.view.MotionEvent): Boolean {
        Gaze.look(event.x, event.y)
        val press = event.actionMasked == android.view.MotionEvent.ACTION_BUTTON_PRESS || event.actionMasked == android.view.MotionEvent.ACTION_BUTTON_RELEASE
        if (press && event.actionButton == android.view.MotionEvent.BUTTON_PRIMARY) return true
        return super.dispatchGenericMotionEvent(event)
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        Gaze.lastInput = android.os.SystemClock.uptimeMillis()
        if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0 && Shortcuts.handler?.invoke(event) == true) return true
        return super.dispatchKeyEvent(event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        }
        WindowCompat.getInsetsController(window, window.decorView).run {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private var away = 0L

    override fun onStop() {
        super.onStop()
        away = System.currentTimeMillis()
        Browser.current?.saveTabs()
        android.webkit.CookieManager.getInstance().flush()
    }

    override fun onStart() {
        super.onStart()
        Updates.tick++
        if (AppLock.kind != "none" && away > 0 && System.currentTimeMillis() - away > 10000) AppLock.locked = true
    }

    override fun onDestroy() {
        if (isFinishing) Player.stop()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        incoming = intent.dataString
    }
}
