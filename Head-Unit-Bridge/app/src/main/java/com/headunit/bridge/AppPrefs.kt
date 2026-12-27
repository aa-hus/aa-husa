package com.headunit.bridge

import android.content.Context

class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("head_unit_bridge_prefs", Context.MODE_PRIVATE)

    var returnHome: Boolean
        get() = prefs.getBoolean(KEY_RETURN_HOME, true)
        set(value) = prefs.edit().putBoolean(KEY_RETURN_HOME, value).apply()

    var autoRunToggle: Boolean
        get() = prefs.getBoolean(KEY_AUTO_RUN_TOGGLE, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_RUN_TOGGLE, value).apply()

    var cycleDelayMs: Long
        get() = prefs.getLong(KEY_CYCLE_DELAY, 1200L)
        set(value) = prefs.edit().putLong(KEY_CYCLE_DELAY, value).apply()

    var stepDelayMs: Long
        get() = prefs.getLong(KEY_STEP_DELAY, 450L)
        set(value) = prefs.edit().putLong(KEY_STEP_DELAY, value).apply()

    var timeoutMs: Long
        get() = prefs.getLong(KEY_TIMEOUT, 12000L)
        set(value) = prefs.edit().putLong(KEY_TIMEOUT, value).apply()

    var startLabel: String
        get() = prefs.getString(KEY_START_LABEL, "Start head unit server") ?: "Start head unit server"
        set(value) = prefs.edit().putString(KEY_START_LABEL, value).apply()

    var stopLabel: String
        get() = prefs.getString(KEY_STOP_LABEL, "Stop head unit server") ?: "Stop head unit server"
        set(value) = prefs.edit().putString(KEY_STOP_LABEL, value).apply()

    var moreOptionsDesc: String
        get() = prefs.getString(KEY_MORE_OPTIONS, "More options") ?: "More options"
        set(value) = prefs.edit().putString(KEY_MORE_OPTIONS, value).apply()

    var selfModeEnabled: Boolean
        get() = prefs.getBoolean(KEY_SELF_MODE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_SELF_MODE_ENABLED, value).apply()

    var selfModeHost: String
        get() = prefs.getString(KEY_SELF_MODE_HOST, "127.0.0.1") ?: "127.0.0.1"
        set(value) = prefs.edit().putString(KEY_SELF_MODE_HOST, value).apply()

    var selfModePort: Int
        get() = prefs.getInt(KEY_SELF_MODE_PORT, 5277)
        set(value) = prefs.edit().putInt(KEY_SELF_MODE_PORT, value).apply()

    var selfModePackage: String
        get() = prefs.getString(KEY_SELF_MODE_PACKAGE, "com.andrerinas.headunitrevived") ?: "com.andrerinas.headunitrevived"
        set(value) = prefs.edit().putString(KEY_SELF_MODE_PACKAGE, value).apply()

    var selfModeDeepLink: String
        get() = prefs.getString(KEY_SELF_MODE_DEEP_LINK, "headunit://connect?ip=127.0.0.1") ?: "headunit://connect?ip=127.0.0.1"
        set(value) = prefs.edit().putString(KEY_SELF_MODE_DEEP_LINK, value).apply()

    companion object {
        private const val KEY_RETURN_HOME = "return_home"
        private const val KEY_AUTO_RUN_TOGGLE = "auto_run_toggle"
        private const val KEY_CYCLE_DELAY = "cycle_delay_ms"
        private const val KEY_STEP_DELAY = "step_delay_ms"
        private const val KEY_TIMEOUT = "timeout_ms"
        private const val KEY_START_LABEL = "start_label"
        private const val KEY_STOP_LABEL = "stop_label"
        private const val KEY_MORE_OPTIONS = "more_options_desc"
        private const val KEY_SELF_MODE_ENABLED = "self_mode_enabled"
        private const val KEY_SELF_MODE_HOST = "self_mode_host"
        private const val KEY_SELF_MODE_PORT = "self_mode_port"
        private const val KEY_SELF_MODE_PACKAGE = "self_mode_package"
        private const val KEY_SELF_MODE_DEEP_LINK = "self_mode_deep_link"
    }
}
