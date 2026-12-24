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
        ThemeState.index = getSharedPreferences("orbit", MODE_PRIVATE).getInt("theme", 0)
        setContent {
            OrbitTheme {
                BrowserScreen(incoming) { incoming = null }
            }
        }
    }

    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        Gaze.look(event.x, event.y)
        return super.dispatchTouchEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: android.view.MotionEvent): Boolean {
        Gaze.look(event.x, event.y)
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        incoming = intent.dataString
    }
}
