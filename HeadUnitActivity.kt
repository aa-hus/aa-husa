package dev.autolocal.headunit.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import dev.autolocal.headunit.accessibility.AutomationAction
import dev.autolocal.headunit.accessibility.HeadUnitServerAccessibilityService
import dev.autolocal.headunit.data.SettingsStore
import dev.autolocal.headunit.media.VideoDecoderSurface
import dev.autolocal.headunit.protocol.HeadUnitClient
import dev.autolocal.headunit.protocol.SessionState
import dev.autolocal.headunit.service.HeadUnitForegroundService
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class HeadUnitActivity : ComponentActivity(), SurfaceHolder.Callback {

    private lateinit var settingsStore: SettingsStore
    private lateinit var client: HeadUnitClient
    private lateinit var decoder: VideoDecoderSurface
    private lateinit var surfaceView: SurfaceView
    private lateinit var overlayPanel: LinearLayout
    private lateinit var statusLabel: TextView
    private var decoderError: String? = null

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

        statusLabel = TextView(this).apply {
            text = "Connecting to 127.0.0.1:${config.loopbackPort}..."
            setTextColor(Color.WHITE)
            textSize = 14f
        }

        val reconnectButton = Button(this).apply {
            text = "Reconnect"
            setOnClickListener {
                lifecycleScope.launch {
                    client.disconnectAsync()
                    client.connectAndStream()
                }
            }
        }

        val exitButton = Button(this).apply {
            text = "Exit"
            setOnClickListener { finish() }
        }

        overlayPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#CC0C0F14"))
            setPadding(48, 36, 48, 36)
            addView(statusLabel)
            addView(LinearLayout(this@HeadUnitActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, 24, 0, 0)
                addView(reconnectButton)
                addView(exitButton)
            })
        }

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(
                surfaceView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            addView(
                overlayPanel,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            )
        }
        setContentView(root)

        if (config.immersiveFullscreen) {
            root.post { enterImmersiveMode() }
        }

        lifecycleScope.launch {
            combine(client.state, client.lastError) { state, error -> state to error }
                .collect { (state, error) ->
                    if (state == SessionState.STREAMING) {
                        overlayPanel.visibility = View.GONE
                    } else {
                        overlayPanel.visibility = View.VISIBLE
                        statusLabel.text = when {
                            decoderError != null -> "Video decoder unavailable: $decoderError"
                            state == SessionState.CONNECTING -> "Connecting to 127.0.0.1:${config.loopbackPort}..."
                            state == SessionState.HANDSHAKING -> "Connected to port ${config.loopbackPort}. Waiting for TLS/H.264 stream."
                            state == SessionState.ERROR -> "Connection closed: ${error ?: "Head unit server not responding"}"
                            else -> "Disconnected from 127.0.0.1:${config.loopbackPort}"
                        }
                    }
                }
        }

        runCatching {
            startForegroundService(Intent(this, HeadUnitForegroundService::class.java))
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        decoderError = decoder.start(holder.surface)
        if (decoderError != null) {
            statusLabel.text = "Video decoder unavailable: $decoderError"
        }
        lifecycleScope.launch {
            client.connectAndStream()
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        client.disconnectAsync()
        decoder.stop()
    }

    override fun onDestroy() {
        val stopOnExit = runCatching { settingsStore.load().stopServerOnExit }.getOrDefault(false)
        runCatching {
            stopService(Intent(this, HeadUnitForegroundService::class.java).apply {
                action = HeadUnitForegroundService.ACTION_STOP
            })
        }
        if (stopOnExit) {
            runCatching {
                HeadUnitServerAccessibilityService.instance?.startAutomation(AutomationAction.STOP)
            }
        }
        super.onDestroy()
    }

    private fun forwardTouch(view: View, event: MotionEvent, videoW: Int, videoH: Int) {
        val scaledX = (event.x / view.width.coerceAtLeast(1)) * videoW
        val scaledY = (event.y / view.height.coerceAtLeast(1)) * videoH
        client.sendTouchEvent(event.actionMasked, scaledX, scaledY)
    }

    private fun enterImmersiveMode() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.insetsController?.let { controller ->
                    controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                    controller.systemBarsBehavior =
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            } else {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        or View.SYSTEM_UI_FLAG_FULLSCREEN
                        or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    )
            }
        }
    }
}
