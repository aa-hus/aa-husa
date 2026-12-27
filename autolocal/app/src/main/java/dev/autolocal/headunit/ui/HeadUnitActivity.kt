package dev.autolocal.headunit.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import dev.autolocal.headunit.accessibility.AutomationAction
import dev.autolocal.headunit.accessibility.HeadUnitServerAccessibilityService
import dev.autolocal.headunit.data.SettingsStore
import dev.autolocal.headunit.media.VideoDecoderSurface
import dev.autolocal.headunit.protocol.HeadUnitClient
import dev.autolocal.headunit.service.HeadUnitForegroundService
import kotlinx.coroutines.launch

class HeadUnitActivity : ComponentActivity(), SurfaceHolder.Callback {

    private lateinit var settingsStore: SettingsStore
    private lateinit var client: HeadUnitClient
    private lateinit var decoder: VideoDecoderSurface
    private lateinit var surfaceView: SurfaceView

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settingsStore = SettingsStore(this)
        val config = settingsStore.load()

        requestedOrientation = when (config.orientation) {
            "landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            "portrait" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        }

        if (config.keepScreenAwake) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        decoder = VideoDecoderSurface(config.videoWidth, config.videoHeight)
        client = HeadUnitClient(port = config.loopbackPort) { nal ->
            decoder.queueNalUnit(nal)
        }

        surfaceView = SurfaceView(this).apply {
            holder.addCallback(this@HeadUnitActivity)
            setOnTouchListener { view, event ->
                forwardTouch(view, event, config.videoWidth, config.videoHeight)
                true
            }
        }

        setContentView(FrameLayout(this).apply {
            addView(surfaceView)
        })

        if (config.immersiveFullscreen) {
            enterImmersiveMode()
        }
        startForegroundService(Intent(this, HeadUnitForegroundService::class.java))
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        decoder.start(holder.surface)
        lifecycleScope.launch {
            client.connectAndStream()
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        client.disconnect()
        decoder.stop()
    }

    override fun onDestroy() {
        val stopOnExit = settingsStore.load().stopServerOnExit
        stopService(Intent(this, HeadUnitForegroundService::class.java).apply {
            action = HeadUnitForegroundService.ACTION_STOP
        })
        if (stopOnExit) {
            HeadUnitServerAccessibilityService.instance?.startAutomation(AutomationAction.STOP)
        }
        super.onDestroy()
    }

    private fun forwardTouch(view: View, event: MotionEvent, videoW: Int, videoH: Int) {
        val scaledX = (event.x / view.width.coerceAtLeast(1)) * videoW
        val scaledY = (event.y / view.height.coerceAtLeast(1)) * videoH
        client.sendTouchEvent(event.actionMasked, scaledX, scaledY)
    }

    private fun enterImmersiveMode() {
        window.insetsController?.let { controller ->
            controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
            controller.systemBarsBehavior =
                WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}
