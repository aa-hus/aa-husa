package dev.autolocal.headunit.data

import android.content.Context
import android.content.SharedPreferences

data class HeadUnitConfig(
    val loopbackPort: Int = 5277,
    val videoWidth: Int = 1280,
    val videoHeight: Int = 720,
    val videoDpi: Int = 160,
    val orientation: String = "landscape",
    val startServerLabel: String = "Start head unit server",
    val developerSettingsLabel: String = "Developer settings",
    val autoUnlockDeveloperMode: Boolean = true,
    val stopServerOnExit: Boolean = false,
    val keepScreenAwake: Boolean = true,
    val immersiveFullscreen: Boolean = true,
    val autoLaunchOnOpen: Boolean = false,
    val defaultNightMode: String = "system"
)

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("autolocal_prefs", Context.MODE_PRIVATE)

    fun load(): HeadUnitConfig = HeadUnitConfig(
        loopbackPort = prefs.getInt(KEY_PORT, 5277),
        videoWidth = prefs.getInt(KEY_WIDTH, 1280),
        videoHeight = prefs.getInt(KEY_HEIGHT, 720),
        videoDpi = prefs.getInt(KEY_DPI, 160),
        orientation = prefs.getString(KEY_ORIENTATION, "landscape")
            ?: "landscape",
        startServerLabel = prefs.getString(KEY_START_LABEL, "Start head unit server")
            ?: "Start head unit server",
        developerSettingsLabel = prefs.getString(KEY_DEV_LABEL, "Developer settings")
            ?: "Developer settings",
        autoUnlockDeveloperMode = prefs.getBoolean(KEY_AUTO_UNLOCK, true),
        stopServerOnExit = prefs.getBoolean(KEY_STOP_ON_EXIT, false),
        keepScreenAwake = prefs.getBoolean(KEY_KEEP_AWAKE, true),
        immersiveFullscreen = prefs.getBoolean(KEY_FULLSCREEN, true),
        autoLaunchOnOpen = prefs.getBoolean(KEY_AUTO_LAUNCH, false),
        defaultNightMode = prefs.getString(KEY_NIGHT_MODE, "system")
            ?: "system"
    )

    fun save(config: HeadUnitConfig) {
        prefs.edit()
            .putInt(KEY_PORT, config.loopbackPort)
            .putInt(KEY_WIDTH, config.videoWidth)
            .putInt(KEY_HEIGHT, config.videoHeight)
            .putInt(KEY_DPI, config.videoDpi)
            .putString(KEY_ORIENTATION, config.orientation)
            .putString(KEY_START_LABEL, config.startServerLabel)
            .putString(KEY_DEV_LABEL, config.developerSettingsLabel)
            .putBoolean(KEY_AUTO_UNLOCK, config.autoUnlockDeveloperMode)
            .putBoolean(KEY_STOP_ON_EXIT, config.stopServerOnExit)
            .putBoolean(KEY_KEEP_AWAKE, config.keepScreenAwake)
            .putBoolean(KEY_FULLSCREEN, config.immersiveFullscreen)
            .putBoolean(KEY_AUTO_LAUNCH, config.autoLaunchOnOpen)
            .putString(KEY_NIGHT_MODE, config.defaultNightMode)
            .apply()
    }

    companion object {
        private const val KEY_PORT = "loopback_port"
        private const val KEY_WIDTH = "video_width"
        private const val KEY_HEIGHT = "video_height"
        private const val KEY_DPI = "video_dpi"
        private const val KEY_ORIENTATION = "orientation"
        private const val KEY_START_LABEL = "start_server_label"
        private const val KEY_DEV_LABEL = "developer_settings_label"
        private const val KEY_AUTO_UNLOCK = "auto_unlock_dev_mode"
        private const val KEY_STOP_ON_EXIT = "stop_server_on_exit"
        private const val KEY_KEEP_AWAKE = "keep_screen_awake"
        private const val KEY_FULLSCREEN = "immersive_fullscreen"
        private const val KEY_AUTO_LAUNCH = "auto_launch_on_open"
        private const val KEY_NIGHT_MODE = "default_night_mode"
    }
}
