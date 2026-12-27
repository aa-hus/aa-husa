package dev.autolocal.headunit

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.autolocal.headunit.accessibility.AutomationAction
import dev.autolocal.headunit.accessibility.AutomationState
import dev.autolocal.headunit.accessibility.HeadUnitServerAccessibilityService
import dev.autolocal.headunit.data.HeadUnitConfig
import dev.autolocal.headunit.data.SettingsStore
import dev.autolocal.headunit.protocol.HeadUnitClient
import dev.autolocal.headunit.ui.HeadUnitActivity
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF0C0F14),
                    surface = Color(0xFF141922),
                    primary = Color(0xFF3B82F6),
                    onBackground = Color(0xFFF1F5F9),
                    onSurface = Color(0xFFF1F5F9)
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AutoLocalApp()
                }
            }
        }
    }
}

@Composable
private fun AutoLocalApp() {
    val context = LocalContext.current
    val store = remember { SettingsStore(context) }
    var config by remember { mutableStateOf(store.load()) }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Launch, 1 = Options

    fun updateConfig(next: HeadUnitConfig) {
        config = next
        store.save(next)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = activeTab,
            containerColor = Color(0xFF141922),
            contentColor = Color(0xFFF1F5F9)
        ) {
            Tab(
                selected = activeTab == 0,
                onClick = { activeTab = 0 },
                text = { Text("Launcher") }
            )
            Tab(
                selected = activeTab == 1,
                onClick = { activeTab = 1 },
                text = { Text("Options") }
            )
        }

        if (activeTab == 0) {
            LauncherTab(config = config, onOpenOptions = { activeTab = 1 })
        } else {
            OptionsTab(config = config, onChange = ::updateConfig)
        }
    }
}

@Composable
private fun LauncherTab(
    config: HeadUnitConfig,
    onOpenOptions: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val client = remember(config.loopbackPort) { HeadUnitClient(port = config.loopbackPort) }

    var serverListening by remember { mutableStateOf(false) }
    var accessibilityEnabled by remember {
        mutableStateOf(runCatching { HeadUnitServerAccessibilityService.isEnabledInSettings(context) }.getOrDefault(false))
    }
    var statusText by remember { mutableStateOf("Ready on 127.0.0.1:${config.loopbackPort}") }
    val automation by HeadUnitServerAccessibilityService.snapshot.collectAsState()

    fun safeLaunchHeadUnit() {
        runCatching {
            context.startActivity(Intent(context, HeadUnitActivity::class.java))
        }.onFailure { err ->
            statusText = "Launch failed: ${err.localizedMessage ?: err.javaClass.simpleName}"
        }
    }

    DisposableEffect(lifecycleOwner, config.loopbackPort) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityEnabled = runCatching {
                    HeadUnitServerAccessibilityService.isEnabledInSettings(context)
                }.getOrDefault(false)
                scope.launch {
                    serverListening = client.isServerListening()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(config.loopbackPort) {
        serverListening = client.isServerListening()
        accessibilityEnabled = runCatching {
            HeadUnitServerAccessibilityService.isEnabledInSettings(context)
        }.getOrDefault(false)
        if (config.autoLaunchOnOpen && serverListening) {
            safeLaunchHeadUnit()
        }
    }

    LaunchedEffect(automation.state) {
        statusText = automation.message
        if (automation.state == AutomationState.COMPLETED &&
            automation.targetAction == AutomationAction.START
        ) {
            serverListening = client.isServerListening()
            if (serverListening) {
                safeLaunchHeadUnit()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text(text = "AutoLocal", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(
            text = "Run Android Auto directly on this phone. Accessibility Service starts the Head Unit Server automatically if stopped.",
            color = Color(0xFF94A3B8),
            fontSize = 14.sp
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF141922)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ReadinessRow(
                    "Head Unit Server",
                    if (serverListening) "Listening (${config.loopbackPort})" else "Stopped"
                )
                HorizontalDivider(color = Color(0xFF222938))
                ReadinessRow(
                    "Accessibility Service",
                    if (accessibilityEnabled) "Enabled" else "Permission needed"
                )
                HorizontalDivider(color = Color(0xFF222938))
                ReadinessRow(
                    "Display profile",
                    "${config.videoWidth}x${config.videoHeight} · ${config.videoDpi} dpi"
                )
                HorizontalDivider(color = Color(0xFF222938))
                ReadinessRow(
                    "Stop server on exit",
                    if (config.stopServerOnExit) "On" else "Off"
                )
            }
        }

        Text(text = statusText, color = Color(0xFF94A3B8), fontSize = 13.sp)

        Button(
            onClick = {
                scope.launch {
                    val listening = client.isServerListening()
                    serverListening = listening
                    if (listening) {
                        safeLaunchHeadUnit()
                    } else if (accessibilityEnabled && HeadUnitServerAccessibilityService.instance != null) {
                        HeadUnitServerAccessibilityService.instance?.startAutomation(AutomationAction.START)
                    } else {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }.onFailure { err ->
                            statusText = "Could not open Accessibility settings: ${err.localizedMessage ?: err.javaClass.simpleName}"
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                text = when {
                    serverListening -> "Launch Android Auto"
                    accessibilityEnabled -> "Enable Server & Launch"
                    else -> "Open Accessibility Settings"
                },
                fontWeight = FontWeight.SemiBold
            )
        }

        OutlinedButton(
            onClick = onOpenOptions,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Edit Resolution, DPI & Options")
        }
    }
}

@Composable
private fun OptionsTab(
    config: HeadUnitConfig,
    onChange: (HeadUnitConfig) -> Unit
) {
    val resolutions = listOf(
        1920 to 1080,
        1280 to 720,
        1024 to 600,
        800 to 480
    )
    val dpiOptions = listOf(120, 160, 200, 240)
    val orientations = listOf("landscape" to "Landscape", "sensor" to "Auto", "portrait" to "Portrait")
    val nightModes = listOf("system" to "System", "dark" to "Night", "light" to "Day")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        OptionSection("Display") {
            Text("Resolution", color = Color(0xFF94A3B8), fontSize = 12.sp)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                resolutions.forEach { (w, h) ->
                    val selected = config.videoWidth == w && config.videoHeight == h
                    FilterChip(
                        selected = selected,
                        onClick = { onChange(config.copy(videoWidth = w, videoHeight = h)) },
                        label = { Text("${w}x${h}", fontSize = 11.sp) }
                    )
                }
            }

            Text("Display density (DPI)", color = Color(0xFF94A3B8), fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dpiOptions.forEach { dpi ->
                    FilterChip(
                        selected = config.videoDpi == dpi,
                        onClick = { onChange(config.copy(videoDpi = dpi)) },
                        label = { Text("$dpi", fontSize = 12.sp) }
                    )
                }
            }

            Text("Orientation", color = Color(0xFF94A3B8), fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                orientations.forEach { (value, label) ->
                    FilterChip(
                        selected = config.orientation == value,
                        onClick = { onChange(config.copy(orientation = value)) },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
            }

            Text("Day / Night theme", color = Color(0xFF94A3B8), fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                nightModes.forEach { (value, label) ->
                    FilterChip(
                        selected = config.defaultNightMode == value,
                        onClick = { onChange(config.copy(defaultNightMode = value)) },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
            }
        }

        OptionSection("Behavior & Power") {
            SwitchOption(
                title = "Stop server when exiting",
                subtitle = "Run Accessibility stop action when closing projection",
                checked = config.stopServerOnExit,
                onCheckedChange = { onChange(config.copy(stopServerOnExit = it)) }
            )
            SwitchOption(
                title = "Keep screen awake",
                subtitle = "Prevent phone display from sleeping while driving",
                checked = config.keepScreenAwake,
                onCheckedChange = { onChange(config.copy(keepScreenAwake = it)) }
            )
            SwitchOption(
                title = "Immersive fullscreen",
                subtitle = "Hide status and navigation bars during projection",
                checked = config.immersiveFullscreen,
                onCheckedChange = { onChange(config.copy(immersiveFullscreen = it)) }
            )
            SwitchOption(
                title = "Auto-launch when ready",
                subtitle = "Jump straight into Android Auto if port is already open",
                checked = config.autoLaunchOnOpen,
                onCheckedChange = { onChange(config.copy(autoLaunchOnOpen = it)) }
            )
        }

        OptionSection("Accessibility Automation") {
            SwitchOption(
                title = "Auto-unlock developer mode",
                subtitle = "Tap Version 10 times if Developer settings is hidden",
                checked = config.autoUnlockDeveloperMode,
                onCheckedChange = { onChange(config.copy(autoUnlockDeveloperMode = it)) }
            )
            OutlinedTextField(
                value = config.loopbackPort.toString(),
                onValueChange = { raw ->
                    raw.toIntOrNull()?.takeIf { it in 1024..65535 }?.let { port ->
                        onChange(config.copy(loopbackPort = port))
                    }
                },
                label = { Text("Loopback port") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = config.developerSettingsLabel,
                onValueChange = { onChange(config.copy(developerSettingsLabel = it)) },
                label = { Text("Developer settings label") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = config.startServerLabel,
                onValueChange = { onChange(config.copy(startServerLabel = it)) },
                label = { Text("Start server menu label") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun OptionSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF141922)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = {
                Text(text = title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                content()
            }
        )
    }
}

@Composable
private fun SwitchOption(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, fontSize = 14.sp, color = Color(0xFFF1F5F9))
            Text(text = subtitle, fontSize = 12.sp, color = Color(0xFF94A3B8))
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ReadinessRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = Color(0xFFF1F5F9), fontSize = 14.sp)
        Text(text = value, color = Color(0xFF94A3B8), fontSize = 14.sp)
    }
}
