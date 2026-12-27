package com.headunit.bridge

enum class AutomationCommand(val displayName: String) {
    /** Starts the server only if it is currently stopped. */
    ENSURE_ON("Ensure On"),

    /** Flips the server state: starts if stopped, stops if running. */
    TOGGLE("Toggle On / Off"),

    /** If already running, stops the server, pauses briefly, and starts it back up. */
    CYCLE("Cycle (Off then On)");

    companion object {
        fun fromAction(action: String?): AutomationCommand = when (action) {
            ACTION_ENSURE_ON -> ENSURE_ON
            ACTION_TOGGLE -> TOGGLE
            ACTION_CYCLE -> CYCLE
            else -> CYCLE
        }

        const val ACTION_ENSURE_ON = "com.headunit.bridge.ACTION_ENSURE_ON"
        const val ACTION_TOGGLE = "com.headunit.bridge.ACTION_TOGGLE"
        const val ACTION_CYCLE = "com.headunit.bridge.ACTION_CYCLE"
    }
}
