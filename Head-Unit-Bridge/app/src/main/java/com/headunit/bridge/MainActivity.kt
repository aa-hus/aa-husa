package com.headunit.bridge

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.headunit.bridge.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: AppPrefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        prefs = AppPrefs(this)

        binding.switchReturnHome.isChecked = prefs.returnHome
        binding.switchReturnHome.setOnCheckedChangeListener { _, checked ->
            prefs.returnHome = checked
        }

        binding.btnOpenAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        binding.btnCycle.setOnClickListener { runCommand(AutomationCommand.CYCLE) }
        binding.btnEnsureOn.setOnClickListener { runCommand(AutomationCommand.ENSURE_ON) }
        binding.btnToggle.setOnClickListener { runCommand(AutomationCommand.TOGGLE) }

        HeadUnitAccessibilityService.onLogUpdated = { lines ->
            renderLogs(lines)
        }
        renderLogs(HeadUnitAccessibilityService.getLogs())
    }

    override fun onResume() {
        super.onResume()
        refreshServiceStatus()
    }

    override fun onDestroy() {
        HeadUnitAccessibilityService.onLogUpdated = null
        super.onDestroy()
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
            binding.tvServiceHint.text = "Ready to automate Android Auto Head Unit Server."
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
}
