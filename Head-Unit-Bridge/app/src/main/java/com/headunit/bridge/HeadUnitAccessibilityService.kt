package com.headunit.bridge

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HeadUnitAccessibilityService : AccessibilityService() {

    private enum class Step {
        IDLE,
        OPENING_AA_SETTINGS,
        FINDING_OVERFLOW_MENU,
        INSPECTING_MENU,
        WAITING_CYCLE_DELAY,
        REOPENING_OVERFLOW_MENU,
        STARTING_AFTER_CYCLE
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var prefs: AppPrefs

    private var activeCommand: AutomationCommand = AutomationCommand.SELF_MODE
    private var step: Step = Step.IDLE
    private var actionInFlight: Boolean = false
    private var lastServerState: Boolean? = null

    private val timeoutRunnable = Runnable {
        if (step != Step.IDLE) {
            emitLog("Timed out while at step: ${step.name}")
            Toast.makeText(this, "Head Unit Bridge: timed out", Toast.LENGTH_SHORT).show()
            resetState()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = AppPrefs(this)
        instance = this
        emitLog("Accessibility service connected")
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onInterrupt() {
        emitLog("Accessibility service interrupted")
        resetState()
    }

    /**
     * Public entry point called from MainActivity, Quick Settings Tile, or BroadcastReceiver.
     */
    fun trigger(command: AutomationCommand) {
        if (step != Step.IDLE) {
            emitLog("Busy running ${activeCommand.displayName}, ignoring duplicate trigger")
            return
        }

        activeCommand = command
        actionInFlight = false

        if (command == AutomationCommand.SELF_MODE) {
            emitLog("Self Mode: checking ${prefs.selfModeHost}:${prefs.selfModePort}...")
            SelfModeHelper.isServerListeningAsync(prefs.selfModeHost, prefs.selfModePort) { isOpen ->
                if (isOpen) {
                    emitLog("Server already listening — launching OpenHeadunit directly")
                    SelfModeHelper.launchOpenHeadunit(this, prefs) { emitLog(it) }
                    resetState()
                } else {
                    emitLog("Port closed — starting Head Unit Server first")
                    beginSettingsAutomation()
                }
            }
            return
        }

        beginSettingsAutomation()
    }

    private fun beginSettingsAutomation() {
        step = Step.OPENING_AA_SETTINGS
        handler.removeCallbacks(timeoutRunnable)
        handler.postDelayed(timeoutRunnable, prefs.timeoutMs)

        emitLog("Starting: ${activeCommand.displayName}")
        launchAndroidAutoSettings()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (step == Step.IDLE || event == null) return

        val pkgName = event.packageName?.toString() ?: return
        if (pkgName != AA_PACKAGE && pkgName != SETTINGS_PACKAGE) return

        val root = rootInActiveWindow ?: return
        if (!actionInFlight) {
            processCurrentWindow(root, pkgName)
        }
    }

    private fun processCurrentWindow(root: AccessibilityNodeInfo, pkgName: String) {
        when (step) {
            Step.OPENING_AA_SETTINGS, Step.FINDING_OVERFLOW_MENU -> {
                if (pkgName == AA_PACKAGE) {
                    val moreBtn = findOverflowButton(root)
                    if (moreBtn != null) {
                        step = Step.INSPECTING_MENU
                        scheduleClick(moreBtn, "Tapped overflow menu (${prefs.moreOptionsDesc})")
                    }
                } else if (pkgName == SETTINGS_PACKAGE) {
                    // Fallback: if system Settings opened, tap the "Android Auto" row
                    val aaRow = findNodeByText(root, "Android Auto")
                    if (aaRow != null) {
                        scheduleClick(aaRow, "Opened Android Auto from Settings")
                    }
                }
            }

            Step.INSPECTING_MENU -> {
                val startNode = findNodeByText(root, prefs.startLabel)
                val stopNode = findNodeByText(root, prefs.stopLabel)

                if (startNode != null) {
                    lastServerState = false
                    emitLog("Detected stopped state (found \"${prefs.startLabel}\")")
                    scheduleClick(startNode, "Started head unit server") {
                        lastServerState = true
                        finishAutomation("Head unit server started")
                    }
                    return
                }

                if (stopNode != null) {
                    lastServerState = true
                    emitLog("Detected running state (found \"${prefs.stopLabel}\")")
                    when (activeCommand) {
                        AutomationCommand.ENSURE_ON -> {
                            performGlobalAction(GLOBAL_ACTION_BACK)
                            finishAutomation("Already running — left on", serverStarted = true)
                        }

                        AutomationCommand.SELF_MODE -> {
                            finishAutomation("Server already running — launching Self Mode", serverStarted = true)
                        }

                        AutomationCommand.TOGGLE -> {
                            scheduleClick(stopNode, "Stopped head unit server") {
                                lastServerState = false
                                finishAutomation("Head unit server stopped", serverStarted = false)
                            }
                        }

                        AutomationCommand.CYCLE -> {
                            step = Step.WAITING_CYCLE_DELAY
                            scheduleClick(stopNode, "Stopped server for cycle") {
                                lastServerState = false
                                emitLog("Waiting ${prefs.cycleDelayMs} ms before restarting...")
                                handler.postDelayed({
                                    step = Step.REOPENING_OVERFLOW_MENU
                                    val freshRoot = rootInActiveWindow
                                    if (freshRoot != null) {
                                        processCurrentWindow(freshRoot, AA_PACKAGE)
                                    }
                                }, prefs.cycleDelayMs)
                            }
                        }
                    }
                }
            }

            Step.REOPENING_OVERFLOW_MENU -> {
                val moreBtn = findOverflowButton(root)
                if (moreBtn != null) {
                    step = Step.STARTING_AFTER_CYCLE
                    scheduleClick(moreBtn, "Re-opened overflow menu")
                }
            }

            Step.STARTING_AFTER_CYCLE -> {
                val startNode = findNodeByText(root, prefs.startLabel)
                if (startNode != null) {
                    scheduleClick(startNode, "Restarted head unit server") {
                        lastServerState = true
                        finishAutomation("Head unit server cycled (off then on)")
                    }
                }
            }

            Step.WAITING_CYCLE_DELAY, Step.IDLE -> Unit
        }
    }

    private fun scheduleClick(
        node: AccessibilityNodeInfo,
        logMessage: String,
        onDone: (() -> Unit)? = null
    ) {
        actionInFlight = true
        handler.postDelayed({
            val target = findClickableAncestor(node) ?: node
            val clicked = target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            emitLog(if (clicked) logMessage else "Click failed: $logMessage")
            actionInFlight = false
            onDone?.invoke()
        }, prefs.stepDelayMs)
    }

    private fun finishAutomation(summary: String, serverStarted: Boolean = true) {
        emitLog(summary)
        Toast.makeText(this, summary, Toast.LENGTH_SHORT).show()

        val shouldLaunchSelfMode = serverStarted &&
            (activeCommand == AutomationCommand.SELF_MODE ||
                (prefs.selfModeEnabled && activeCommand != AutomationCommand.TOGGLE))

        resetState()

        if (shouldLaunchSelfMode) {
            SelfModeHelper.waitForServerAndLaunch(
                context = this,
                prefs = prefs,
                onLog = { emitLog(it) },
                onFinished = { launched ->
                    if (!launched && prefs.returnHome) {
                        performGlobalAction(GLOBAL_ACTION_HOME)
                    }
                }
            )
            return
        }

        if (prefs.returnHome) {
            handler.postDelayed({
                performGlobalAction(GLOBAL_ACTION_HOME)
            }, 300L)
        }
    }

    private fun resetState() {
        handler.removeCallbacks(timeoutRunnable)
        step = Step.IDLE
        actionInFlight = false
    }

    private fun launchAndroidAutoSettings() {
        val candidates = buildList {
            add(
                Intent(Intent.ACTION_APPLICATION_PREFERENCES).apply {
                    setPackage(AA_PACKAGE)
                }
            )
            add(
                Intent(Intent.ACTION_VIEW).apply {
                    component = ComponentName(
                        AA_PACKAGE,
                        "com.google.android.projection.gearhead.companion.settings.DefaultSettingsActivity"
                    )
                }
            )
            add(
                Intent().apply {
                    component = ComponentName(
                        AA_PACKAGE,
                        "com.google.android.projection.gearhead.companion.settings.DefaultSettingsActivity"
                    )
                }
            )
            packageManager.getLaunchIntentForPackage(AA_PACKAGE)?.let { add(it) }
            add(
                Intent().apply {
                    component = ComponentName(
                        AA_PACKAGE,
                        "com.google.android.projection.gearhead.companion.settings.SettingsActivity"
                    )
                }
            )
            add(Intent(Settings.ACTION_SETTINGS))
        }

        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val label = intent.component?.shortClassName ?: intent.action ?: "intent"
            try {
                startActivity(intent)
                step = Step.FINDING_OVERFLOW_MENU
                emitLog("Launched $label")
                return
            } catch (e: Exception) {
                Log.w(TAG, "Launch attempt failed for $label", e)
            }
        }

        emitLog("Could not open Android Auto settings")
        resetState()
    }

    private fun findOverflowButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val candidates = listOf(prefs.moreOptionsDesc, "More options", "More", "Options")
        for (label in candidates) {
            val match = findNodeByContentDesc(root, label)
            if (match != null) return match
        }
        // Fallback: check common AppCompat overflow view ID
        val byId = root.findAccessibilityNodeInfosByViewId("android:id/overflow_menu_button")
        if (!byId.isNullOrEmpty()) return byId.first()
        return null
    }

    private fun findNodeByText(root: AccessibilityNodeInfo, target: String): AccessibilityNodeInfo? {
        val nodes = root.findAccessibilityNodeInfosByText(target)
        return nodes.firstOrNull { node ->
            val t = node.text?.toString()?.trim() ?: return@firstOrNull false
            t.equals(target, ignoreCase = true) || t.contains(target, ignoreCase = true)
        }
    }

    private fun findNodeByContentDesc(
        node: AccessibilityNodeInfo,
        target: String
    ): AccessibilityNodeInfo? {
        val desc = node.contentDescription?.toString()?.trim()
        if (!desc.isNullOrEmpty() &&
            (desc.equals(target, ignoreCase = true) || desc.contains(target, ignoreCase = true))
        ) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findNodeByContentDesc(child, target)
            if (found != null) return found
        }
        return null
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 5) {
            if (current.isClickable) return current
            current = current.parent
            depth++
        }
        return null
    }

    companion object {
        private const val TAG = "HeadUnitA11y"
        private const val AA_PACKAGE = "com.google.android.projection.gearhead"
        private const val SETTINGS_PACKAGE = "com.android.settings"

        @Volatile
        var instance: HeadUnitAccessibilityService? = null
            private set

        private val logBuffer = ArrayDeque<String>(24)
        var onLogUpdated: ((List<String>) -> Unit)? = null

        fun isServiceEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val expected = "${context.packageName}/${HeadUnitAccessibilityService::class.java.name}"
            val shortName = "${context.packageName}/.${HeadUnitAccessibilityService::class.java.simpleName}"
            return enabled.contains(expected, ignoreCase = true) ||
                enabled.contains(shortName, ignoreCase = true)
        }

        fun getLogs(): List<String> = synchronized(logBuffer) { logBuffer.toList() }

        private fun emitLog(message: String) {
            val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
            val line = "[$stamp] $message"
            Log.d(TAG, line)
            val snapshot = synchronized(logBuffer) {
                logBuffer.addFirst(line)
                while (logBuffer.size > 20) logBuffer.removeLast()
                logBuffer.toList()
            }
            Handler(Looper.getMainLooper()).post {
                onLogUpdated?.invoke(snapshot)
            }
        }
    }
}
