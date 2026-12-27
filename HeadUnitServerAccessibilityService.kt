package dev.autolocal.headunit.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import dev.autolocal.headunit.data.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AutomationState {
    IDLE,
    OPENING_AA_SETTINGS,
    UNLOCKING_DEV_MODE,
    OPENING_OVERFLOW_MENU,
    TAPPING_START_SERVER,
    RETURNING_TO_APP,
    COMPLETED,
    FAILED
}

data class AutomationSnapshot(
    val state: AutomationState = AutomationState.IDLE,
    val message: String = "Ready",
    val targetAction: AutomationAction = AutomationAction.START
)

enum class AutomationAction { START, STOP }

/**
 * Automates enabling or stopping Android Auto's Head Unit Server strictly
 * inside package com.google.android.projection.gearhead when explicitly triggered.
 */
class HeadUnitServerAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeAction: AutomationAction = AutomationAction.START
    private var scrollAttempts = 0
    private var versionTapCount = 0
    private var timeoutRunnable: Runnable? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _serviceConnected.value = true
    }

    override fun onUnbind(intent: Intent?): Boolean {
        cancelAutomation("Accessibility service disconnected")
        instance = null
        _serviceConnected.value = false
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val current = _snapshot.value
        if (current.state == AutomationState.IDLE ||
            current.state == AutomationState.COMPLETED ||
            current.state == AutomationState.FAILED
        ) {
            return
        }

        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return
        if (runCatching { root.packageName?.toString() }.getOrNull() != GEARHEAD_PACKAGE) return

        val config = SettingsStore(this).load()

        when (current.state) {
            AutomationState.OPENING_AA_SETTINGS -> {
                val devNode = findNodeByText(root, config.developerSettingsLabel)
                if (devNode != null) {
                    clickNodeOrParent(devNode)
                    updateState(AutomationState.OPENING_OVERFLOW_MENU, "Opening Developer settings")
                } else if (scrollAttempts < MAX_SCROLL_ATTEMPTS) {
                    val scrollable = findScrollableContainer(root)
                    if (scrollable != null) {
                        scrollAttempts++
                        scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                    } else if (config.autoUnlockDeveloperMode) {
                        updateState(AutomationState.UNLOCKING_DEV_MODE, "Unlocking Android Auto developer mode")
                    }
                } else if (config.autoUnlockDeveloperMode) {
                    updateState(AutomationState.UNLOCKING_DEV_MODE, "Developer settings hidden; tapping Version")
                } else {
                    fail("Could not locate ${config.developerSettingsLabel} in Android Auto settings")
                }
            }

            AutomationState.UNLOCKING_DEV_MODE -> {
                val versionNode = findNodeByText(root, "Version")
                if (versionNode != null && versionTapCount < 10) {
                    versionTapCount++
                    clickNodeOrParent(versionNode)
                    mainHandler.postDelayed({
                        val refreshed = rootInActiveWindow ?: return@postDelayed
                        val okButton = findNodeByText(refreshed, "OK")
                            ?: findNodeByText(refreshed, "Allow")
                        if (okButton != null) {
                            clickNodeOrParent(okButton)
                            scrollAttempts = 0
                            updateState(AutomationState.OPENING_OVERFLOW_MENU, "Developer mode unlocked")
                        }
                    }, 350L)
                } else if (versionTapCount >= 10) {
                    scrollAttempts = 0
                    updateState(AutomationState.OPENING_OVERFLOW_MENU, "Opening overflow menu")
                }
            }

            AutomationState.OPENING_OVERFLOW_MENU -> {
                val startNode = findNodeByText(root, config.startServerLabel)
                val stopNode = findNodeByText(root, STOP_SERVER_LABEL)

                if (activeAction == AutomationAction.START && stopNode != null) {
                    // Server is already active; nothing left to tap.
                    finishWithSuccess("Head unit server is already running")
                    return
                }

                if (activeAction == AutomationAction.START && startNode != null) {
                    clickNodeOrParent(startNode)
                    finishWithSuccess("Head unit server started")
                    return
                }

                if (activeAction == AutomationAction.STOP && stopNode != null) {
                    clickNodeOrParent(stopNode)
                    finishWithSuccess("Head unit server stopped")
                    return
                }

                val overflow = findNodeByContentDesc(root, "More options")
                    ?: findNodeByContentDesc(root, "Overflow")
                if (overflow != null) {
                    clickNodeOrParent(overflow)
                    updateState(AutomationState.TAPPING_START_SERVER, "Locating Head Unit Server toggle")
                } else {
                    val devRow = findNodeByText(root, config.developerSettingsLabel)
                    if (devRow != null) {
                        clickNodeOrParent(devRow)
                    }
                }
            }

            AutomationState.TAPPING_START_SERVER -> {
                val targetLabel = if (activeAction == AutomationAction.START) {
                    config.startServerLabel
                } else {
                    STOP_SERVER_LABEL
                }
                val alreadyRunningNode = findNodeByText(root, STOP_SERVER_LABEL)
                if (activeAction == AutomationAction.START && alreadyRunningNode != null) {
                    finishWithSuccess("Head unit server already running")
                    return
                }

                val targetNode = findNodeByText(root, targetLabel)
                if (targetNode != null) {
                    clickNodeOrParent(targetNode)
                    finishWithSuccess(
                        if (activeAction == AutomationAction.START) "Head unit server started"
                        else "Head unit server stopped"
                    )
                }
            }

            else -> Unit
        }
    }

    override fun onInterrupt() {
        cancelAutomation("Accessibility interaction interrupted")
    }

    fun startAutomation(action: AutomationAction = AutomationAction.START): Boolean {
        activeAction = action
        scrollAttempts = 0
        versionTapCount = 0
        scheduleTimeout()

        val launchIntent = buildAndroidAutoSettingsIntent(this) ?: run {
            fail("Android Auto (gearhead) is not installed on this device")
            return false
        }

        updateState(
            AutomationState.OPENING_AA_SETTINGS,
            "Launching Android Auto settings",
            action
        )
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return runCatching {
            startActivity(launchIntent)
            true
        }.getOrElse { error ->
            fail("Could not open Android Auto settings: ${error.localizedMessage ?: error.javaClass.simpleName}")
            false
        }
    }

    private fun finishWithSuccess(reason: String) {
        clearTimeout()
        updateState(AutomationState.RETURNING_TO_APP, reason, activeAction)
        mainHandler.postDelayed({
            runCatching { performGlobalAction(GLOBAL_ACTION_BACK) }
            runCatching { performGlobalAction(GLOBAL_ACTION_BACK) }
            _snapshot.value = AutomationSnapshot(
                state = AutomationState.COMPLETED,
                message = reason,
                targetAction = activeAction
            )
            // Bring AutoLocal back to foreground
            packageManager.getLaunchIntentForPackage(packageName)?.let { returnIntent ->
                returnIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                runCatching { startActivity(returnIntent) }
            }
        }, 450L)
    }

    private fun fail(reason: String) {
        clearTimeout()
        _snapshot.value = AutomationSnapshot(
            state = AutomationState.FAILED,
            message = reason,
            targetAction = activeAction
        )
    }

    fun cancelAutomation(reason: String = "Cancelled by user") {
        clearTimeout()
        _snapshot.value = AutomationSnapshot(
            state = AutomationState.IDLE,
            message = reason,
            targetAction = activeAction
        )
    }

    private fun scheduleTimeout() {
        clearTimeout()
        val runnable = Runnable {
            if (_snapshot.value.state != AutomationState.COMPLETED &&
                _snapshot.value.state != AutomationState.IDLE
            ) {
                fail("Timed out waiting for Android Auto Head Unit Server menu")
            }
        }
        timeoutRunnable = runnable
        mainHandler.postDelayed(runnable, AUTOMATION_TIMEOUT_MS)
    }

    private fun clearTimeout() {
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
    }

    private fun updateState(
        state: AutomationState,
        message: String,
        action: AutomationAction = activeAction
    ) {
        _snapshot.value = AutomationSnapshot(state, message, action)
    }

    private fun findNodeByText(root: AccessibilityNodeInfo, text: String): AccessibilityNodeInfo? {
        val matches = root.findAccessibilityNodeInfosByText(text)
        return matches.firstOrNull { node ->
            node.text?.toString()?.contains(text, ignoreCase = true) == true
        }
    }

    private fun findNodeByContentDesc(
        node: AccessibilityNodeInfo?,
        desc: String
    ): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.contentDescription?.toString()?.contains(desc, ignoreCase = true) == true) {
            return node
        }
        for (i in 0 until node.childCount) {
            val found = findNodeByContentDesc(node.getChild(i), desc)
            if (found != null) return found
        }
        return null
    }

    private fun findScrollableContainer(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val found = findScrollableContainer(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo) {
        var target: AccessibilityNodeInfo? = node
        while (target != null && !target.isClickable) {
            target = target.parent
        }
        target?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    companion object {
        const val GEARHEAD_PACKAGE = "com.google.android.projection.gearhead"
        private const val STOP_SERVER_LABEL = "Stop head unit server"
        private const val MAX_SCROLL_ATTEMPTS = 6
        private const val AUTOMATION_TIMEOUT_MS = 14_000L

        @Volatile
        var instance: HeadUnitServerAccessibilityService? = null
            private set

        private val _serviceConnected = MutableStateFlow(false)
        val serviceConnected: StateFlow<Boolean> = _serviceConnected.asStateFlow()

        private val _snapshot = MutableStateFlow(AutomationSnapshot())
        val snapshot: StateFlow<AutomationSnapshot> = _snapshot.asStateFlow()

        fun isEnabledInSettings(context: Context): Boolean {
            val expected = "${context.packageName}/${HeadUnitServerAccessibilityService::class.java.name}"
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabled)
            while (splitter.hasNext()) {
                if (splitter.next().equals(expected, ignoreCase = true)) return true
            }
            return false
        }

        fun buildAndroidAutoSettingsIntent(context: Context): Intent? {
            val explicit = Intent().apply {
                setClassName(
                    GEARHEAD_PACKAGE,
                    "com.google.android.projection.gearhead.companion.settings.DefaultSettingsActivity"
                )
            }
            return if (context.packageManager.resolveActivity(explicit, 0) != null) {
                explicit
            } else {
                context.packageManager.getLaunchIntentForPackage(GEARHEAD_PACKAGE)
            }
        }
    }
}
