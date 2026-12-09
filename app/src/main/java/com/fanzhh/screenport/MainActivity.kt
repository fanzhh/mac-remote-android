package com.fanzhh.screenport

import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.fanzhh.screenport.ui.AppRoot
import com.fanzhh.screenport.ui.ScreenPortTheme
import com.fanzhh.screenport.ui.SessionWindowState
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(I18n.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        I18n.install(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, 0xFFF5F8FC.toInt()),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, 0xFFF5F8FC.toInt()),
        )
        setContent {
            ScreenPortTheme {
                AppRoot()
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            SessionWindowState.windowFocusCount++
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (SessionWindowState.active &&
            SessionWindowState.autoPip &&
            !isInPictureInPictureMode
        ) {
            enterSessionPip()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        SessionWindowState.inPip = isInPictureInPictureMode
    }

    /** Called from the session menu and from [onUserLeaveHint]. */
    fun enterSessionPip() {
        if (isInPictureInPictureMode) return
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        val ratio = SessionWindowState.aspectRatio
            .takeIf { it.isFinite() && it > 0f } ?: 1.6f
        val numerator = (ratio * 1000f).roundToInt().coerceIn(420, 2390)
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(numerator, 1000))
            .build()
        runCatching { enterPictureInPictureMode(params) }
    }
}
