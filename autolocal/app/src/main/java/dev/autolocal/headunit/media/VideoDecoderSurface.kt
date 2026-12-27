package dev.autolocal.headunit.media

import android.media.MediaCodec
import android.media.MediaFormat
import android.view.Surface

class VideoDecoderSurface(
    private val width: Int,
    private val height: Int
) {
    private var codec: MediaCodec? = null
    private val bufferInfo = MediaCodec.BufferInfo()

    fun start(surface: Surface) {
        stop()
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, width * height)
        }
        val decoder = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        decoder.configure(format, surface, null, 0)
        decoder.start()
        codec = decoder
    }

    fun queueNalUnit(data: ByteArray, presentationTimeUs: Long = System.nanoTime() / 1000L) {
        val decoder = codec ?: return
        val inputIndex = decoder.dequeueInputBuffer(TIMEOUT_US)
        if (inputIndex >= 0) {
            decoder.getInputBuffer(inputIndex)?.apply {
                clear()
                put(data)
            }
            decoder.queueInputBuffer(inputIndex, 0, data.size, presentationTimeUs, 0)
        }

        var outputIndex = decoder.dequeueOutputBuffer(bufferInfo, 0)
        while (outputIndex >= 0) {
            decoder.releaseOutputBuffer(outputIndex, true)
            outputIndex = decoder.dequeueOutputBuffer(bufferInfo, 0)
        }
    }

    fun stop() {
        runCatching {
            codec?.stop()
            codec?.release()
        }
        codec = null
    }

    companion object {
        private const val TIMEOUT_US = 8_000L
    }
}
