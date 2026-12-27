package com.headunit.bridge

import android.content.Context

class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("head_unit_bridge_prefs", Context.MODE_PRIVATE)

    var returnHome: Boolean
        get() = prefs.getBoolean(KEY_RETURN_HOME, true)
        set(value) = prefs.edit().putBoolean(KEY_RETURN_HOME, value).apply()

    var autoRunToggle: Boolean
        get() = prefs.getBoolean(KEY_AUTO_RUN_TOGGLE, false)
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

    companion object {
        private const val KEY_RETURN_HOME = "return_home"
        private const val KEY_AUTO_RUN_TOGGLE = "auto_run_toggle"
        private const val KEY_CYCLE_DELAY = "cycle_delay_ms"
        private const val KEY_STEP_DELAY = "step_delay_ms"
        private const val KEY_TIMEOUT = "timeout_ms"
        private const val KEY_START_LABEL = "start_label"
        private const val KEY_STOP_LABEL = "stop_label"
        private const val KEY_MORE_OPTIONS = "more_options_desc"
    }
}
