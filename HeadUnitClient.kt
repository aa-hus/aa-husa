package dev.autolocal.headunit.protocol

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class SessionState {
    DISCONNECTED,
    PROBING_PORT,
    CONNECTING,
    HANDSHAKING,
    STREAMING,
    ERROR
}

/**
 * Loopback TCP client that verifies the local Android Auto Head Unit Server
 * is reachable and exchanges framed AAP version & ping control packets off the UI thread.
 */
class HeadUnitClient(
    private val port: Int = AapConstants.DEFAULT_PORT,
    private val onVideoFrame: (ByteArray) -> Unit = {}
) {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var socket: Socket? = null

    @Volatile
    private var output: DataOutputStream? = null

    private val _state = MutableStateFlow(SessionState.DISCONNECTED)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    suspend fun isServerListening(): Boolean = withContext(Dispatchers.IO) {
        try {
            Socket().use { probe ->
                probe.connect(
                    InetSocketAddress(AapConstants.LOOPBACK_HOST, port),
                    PROBE_TIMEOUT_MS
                )
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun connectAndStream() = withContext(Dispatchers.IO) {
        try {
            _lastError.value = null
            _state.value = SessionState.CONNECTING
            val tcp = Socket()
            tcp.tcpNoDelay = true
            tcp.soTimeout = 5_000
            tcp.connect(InetSocketAddress(AapConstants.LOOPBACK_HOST, port), CONNECT_TIMEOUT_MS)
            socket = tcp
            output = DataOutputStream(tcp.getOutputStream())
            val input = DataInputStream(tcp.getInputStream())

            _state.value = SessionState.HANDSHAKING
            sendVersionRequest()

            while (!tcp.isClosed && tcp.isConnected) {
                val channel = input.readByte()
                val flags = input.readByte()
                val length = input.readUnsignedShort()
                if (length <= 0 || length > MAX_FRAME_BYTES) continue

                val payload = ByteArray(length)
                input.readFully(payload)

                when (channel) {
                    AapConstants.CHANNEL_CONTROL -> handleControlPayload(payload)
                    AapConstants.CHANNEL_VIDEO -> {
                        if ((flags.toInt() and AapConstants.FLAG_FIRST_FRAME.toInt()) != 0) {
                            _state.value = SessionState.STREAMING
                        }
                        onVideoFrame(payload)
                    }
                }
            }
        } catch (error: Exception) {
            _lastError.value = error.localizedMessage ?: error.javaClass.simpleName
            _state.value = SessionState.ERROR
        } finally {
            closeSocket()
        }
    }

    private fun sendVersionRequest() {
        val body = ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(AapConstants.MSG_VERSION_REQUEST)
            putShort(AapConstants.PROTOCOL_MAJOR)
            putShort(AapConstants.PROTOCOL_MINOR)
        }.array()
        writeFrame(AapConstants.CHANNEL_CONTROL, AapConstants.FLAG_BULK_FRAME, body)
    }

    private fun handleControlPayload(payload: ByteArray) {
        if (payload.size < 2) return
        val msgId = ByteBuffer.wrap(payload, 0, 2).order(ByteOrder.BIG_ENDIAN).short
        if (msgId == AapConstants.MSG_PING_REQUEST) {
            val response = payload.copyOf()
            ByteBuffer.wrap(response, 0, 2)
                .order(ByteOrder.BIG_ENDIAN)
                .putShort(AapConstants.MSG_PING_RESPONSE)
            writeFrame(AapConstants.CHANNEL_CONTROL, AapConstants.FLAG_BULK_FRAME, response)
        }
    }

    fun sendTouchEvent(action: Int, x: Float, y: Float, pointerId: Int = 0) {
        val payload = ByteBuffer.allocate(16).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(action)
            putInt(pointerId)
            putFloat(x)
            putFloat(y)
        }.array()
        // Never perform socket writes on the Android main UI thread
        ioScope.launch {
            runCatching {
                writeFrame(AapConstants.CHANNEL_INPUT, AapConstants.FLAG_BULK_FRAME, payload)
            }
        }
    }

    @Synchronized
    private fun writeFrame(channel: Byte, flags: Byte, payload: ByteArray) {
        val out = output ?: return
        out.writeByte(channel.toInt())
        out.writeByte(flags.toInt())
        out.writeShort(payload.size)
        out.write(payload)
        out.flush()
    }

    fun disconnectAsync() {
        ioScope.launch { closeSocket() }
    }

    fun disconnect() {
        closeSocket()
    }

    private fun closeSocket() {
        runCatching { socket?.close() }
        socket = null
        output = null
        if (_state.value != SessionState.ERROR) {
            _state.value = SessionState.DISCONNECTED
        }
    }

    companion object {
        private const val PROBE_TIMEOUT_MS = 350
        private const val CONNECT_TIMEOUT_MS = 2_000
        private const val MAX_FRAME_BYTES = 2 * 1024 * 1024
    }
}
