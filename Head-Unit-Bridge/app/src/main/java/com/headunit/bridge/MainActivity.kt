package com.headunit.bridge

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.headunit.bridge.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: AppPrefs
    private val autoToggleHandler = Handler(Looper.getMainLooper())
    private var autoToggleFired = false

    private val autoToggleRunnable = Runnable {
        if (prefs.autoRunToggle && HeadUnitAccessibilityService.instance != null) {
            runCommand(AutomationCommand.TOGGLE)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        prefs = AppPrefs(this)

        binding.switchReturnHome.isChecked = prefs.returnHome
        binding.switchReturnHome.setOnCheckedChangeListener { _, checked ->
            prefs.returnHome = checked
        }

        binding.cbAutoToggleOnLaunch.isChecked = prefs.autoRunToggle
        binding.cbAutoToggleOnLaunch.setOnCheckedChangeListener { _, checked ->
            prefs.autoRunToggle = checked
            if (!checked) {
                autoToggleHandler.removeCallbacks(autoToggleRunnable)
                refreshServiceStatus()
            } else if (!autoToggleFired) {
                scheduleAutoToggleIfReady()
            }
        }

        binding.cbSelfModeEnabled.isChecked = prefs.selfModeEnabled
        binding.cbSelfModeEnabled.setOnCheckedChangeListener { _, checked ->
            prefs.selfModeEnabled = checked
        }

        binding.btnCheckPort.setOnClickListener { refreshSelfModePort() }
        binding.btnSelfMode.setOnClickListener {
            autoToggleHandler.removeCallbacks(autoToggleRunnable)
            startSelfMode()
        }

        binding.btnOpenAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        binding.btnCycle.setOnClickListener {
            autoToggleHandler.removeCallbacks(autoToggleRunnable)
            runCommand(AutomationCommand.CYCLE)
        }
        binding.btnEnsureOn.setOnClickListener {
            autoToggleHandler.removeCallbacks(autoToggleRunnable)
            runCommand(AutomationCommand.ENSURE_ON)
        }
        binding.btnToggle.setOnClickListener {
            autoToggleHandler.removeCallbacks(autoToggleRunnable)
            runCommand(AutomationCommand.TOGGLE)
        }

        HeadUnitAccessibilityService.onLogUpdated = { lines ->
            renderLogs(lines)
        }
        renderLogs(HeadUnitAccessibilityService.getLogs())
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        autoToggleFired = false
    }

    override fun onResume() {
        super.onResume()
        refreshServiceStatus()
        refreshSelfModePort()
        scheduleAutoToggleIfReady()
    }

    override fun onPause() {
        autoToggleHandler.removeCallbacks(autoToggleRunnable)
        super.onPause()
    }

    override fun onDestroy() {
        autoToggleHandler.removeCallbacksAndMessages(null)
        HeadUnitAccessibilityService.onLogUpdated = null
        super.onDestroy()
    }

    private fun startSelfMode() {
        val service = HeadUnitAccessibilityService.instance
        if (service != null) {
            service.trigger(AutomationCommand.SELF_MODE)
            return
        }
        // Even without Accessibility enabled, launch OpenHeadunit directly if port is already open
        SelfModeHelper.isServerListeningAsync(prefs.selfModeHost, prefs.selfModePort) { open ->
            if (open) {
                SelfModeHelper.launchOpenHeadunit(this, prefs) { msg ->
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(
                    this,
                    "Enable Accessibility Service so the app can start the server",
                    Toast.LENGTH_SHORT
                ).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
    }

    private fun refreshSelfModePort() {
        binding.tvSelfModeStatus.text = "${prefs.selfModeHost}:${prefs.selfModePort} · Checking..."
        binding.tvSelfModeStatus.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
        SelfModeHelper.isServerListeningAsync(prefs.selfModeHost, prefs.selfModePort) { open ->
            if (open) {
                binding.tvSelfModeStatus.text = "${prefs.selfModeHost}:${prefs.selfModePort} · Listening"
                binding.tvSelfModeStatus.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
            } else {
                binding.tvSelfModeStatus.text = "${prefs.selfModeHost}:${prefs.selfModePort} · Stopped"
                binding.tvSelfModeStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warn))
            }
        }
    }

    private fun scheduleAutoToggleIfReady() {
        if (!prefs.autoRunToggle || autoToggleFired) return
        if (HeadUnitAccessibilityService.instance == null) return

        autoToggleFired = true
        binding.tvServiceHint.text = "Running Toggle automatically in 1 second..."
        autoToggleHandler.removeCallbacks(autoToggleRunnable)
        autoToggleHandler.postDelayed(autoToggleRunnable, AUTO_TOGGLE_DELAY_MS)
    }

    private fun runCommand(command: AutomationCommand) {
        val service = HeadUnitAccessibilityService.instance
        if (service == null) {
            Toast.makeText(
                this,
                "Enable Accessibility Service first",
                Toast.LENGTH_SHORT
            ).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }
        service.trigger(command)
    }

    private fun refreshServiceStatus() {
        val enabled = HeadUnitAccessibilityService.isServiceEnabled(this)
        if (enabled) {
            binding.tvServiceStatus.text = "Accessibility Service: Enabled"
            binding.tvServiceStatus.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
            binding.tvServiceHint.text = if (prefs.autoRunToggle && !autoToggleFired) {
                "Running Toggle automatically in 1 second..."
            } else {
                "Ready to automate Android Auto Head Unit Server."
            }
        } else {
            binding.tvServiceStatus.text = "Accessibility Service: Disabled"
            binding.tvServiceStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warn))
            binding.tvServiceHint.text = "Enable this service in Android Accessibility Settings to allow automation."
        }
    }

    private fun renderLogs(lines: List<String>) {
        binding.tvLog.text = if (lines.isEmpty()) {
            "Ready. Tap an action above to run."
        } else {
            lines.joinToString("\n")
        }
    }

    companion object {
        private const val AUTO_TOGGLE_DELAY_MS = 1000L
    }
}
