package com.headunit.bridge

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors

object SelfModeHelper {
    private const val TAG = "SelfModeHelper"
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Non-blocking TCP probe checking if the local Head Unit Server accepts connections. */
    fun isServerListeningAsync(
        host: String,
        port: Int,
        timeoutMs: Int = 500,
        callback: (Boolean) -> Unit
    ) {
        executor.execute {
            val open = isPortOpen(host, port, timeoutMs)
            mainHandler.post { callback(open) }
        }
    }

    /** Polls the loopback port until it starts listening, then invokes OpenHeadunit. */
    fun waitForServerAndLaunch(
        context: Context,
        prefs: AppPrefs,
        maxWaitMs: Long = 6000L,
        pollIntervalMs: Long = 400L,
        onLog: (String) -> Unit,
        onFinished: (Boolean) -> Unit
    ) {
        val host = prefs.selfModeHost
        val port = prefs.selfModePort
        val appContext = context.applicationContext

        executor.execute {
            val deadline = System.currentTimeMillis() + maxWaitMs
            var ready = false
            while (System.currentTimeMillis() < deadline) {
                if (isPortOpen(host, port, 450)) {
                    ready = true
                    break
                }
                try {
                    Thread.sleep(pollIntervalMs)
                } catch (_: InterruptedException) {
                    break
                }
            }

            mainHandler.post {
                if (ready) {
                    onLog("Verified $host:$port is listening")
                    val launched = launchOpenHeadunit(appContext, prefs, onLog)
                    onFinished(launched)
                } else {
                    onLog("Port $host:$port did not open in time")
                    onFinished(false)
                }
            }
        }
    }

    /**
     * Launches OpenHeadunit (com.andrerinas.headunitrevived) via headunit:// deep link
     * or falls back to the receiver app's launcher activity.
     */
    fun launchOpenHeadunit(
        context: Context,
        prefs: AppPrefs,
        onLog: (String) -> Unit
    ): Boolean {
        val pkg = prefs.selfModePackage.trim()
        val deepLink = prefs.selfModeDeepLink.trim()
        val candidates = buildList {
            if (deepLink.isNotEmpty()) {
                if (pkg.isNotEmpty()) {
                    add(
                        Intent(Intent.ACTION_VIEW, Uri.parse(deepLink)).apply {
                            setPackage(pkg)
                        }
                    )
                }
                add(Intent(Intent.ACTION_VIEW, Uri.parse(deepLink)))
            }
            if (pkg.isNotEmpty()) {
                context.packageManager.getLaunchIntentForPackage(pkg)?.let { add(it) }
            }
            // Legacy Headunit Reloaded fallback
            context.packageManager.getLaunchIntentForPackage("gb.xxy.hr")?.let { add(it) }
        }

        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val label = intent.dataString ?: intent.`package` ?: intent.component?.shortClassName ?: "receiver"
            try {
                context.startActivity(intent)
                onLog("Launched OpenHeadunit Self Mode ($label)")
                return true
            } catch (e: Exception) {
                Log.w(TAG, "Self Mode launch failed for $label", e)
            }
        }

        onLog("OpenHeadunit app not found (install com.andrerinas.headunitrevived)")
        return false
    }

    private fun isPortOpen(host: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }
}
