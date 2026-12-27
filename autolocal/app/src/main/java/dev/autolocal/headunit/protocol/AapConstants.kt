package dev.autolocal.headunit.protocol

object AapConstants {
    const val LOOPBACK_HOST = "127.0.0.1"
    const val DEFAULT_PORT = 5277

    // Channel identifiers used inside AAP framed headers
    const val CHANNEL_CONTROL: Byte = 0x00
    const val CHANNEL_VIDEO: Byte = 0x01
    const val CHANNEL_INPUT: Byte = 0x02
    const val CHANNEL_MEDIA_AUDIO: Byte = 0x03
    const val CHANNEL_GUIDANCE_AUDIO: Byte = 0x04
    const val CHANNEL_SYSTEM_AUDIO: Byte = 0x05
    const val CHANNEL_SENSOR: Byte = 0x06

    // Framing flags
    const val FLAG_FIRST_FRAME: Byte = 0x01
    const val FLAG_LAST_FRAME: Byte = 0x02
    const val FLAG_BULK_FRAME: Byte = 0x03
    const val FLAG_ENCRYPTED: Byte = 0x08

    // Control message IDs
    const val MSG_VERSION_REQUEST: Short = 0x0001
    const val MSG_VERSION_RESPONSE: Short = 0x0002
    const val MSG_SSL_HANDSHAKE: Short = 0x0003
    const val MSG_AUTH_COMPLETE: Short = 0x0004
    const val MSG_SERVICE_DISCOVERY_REQ: Short = 0x0005
    const val MSG_SERVICE_DISCOVERY_RES: Short = 0x0006
    const val MSG_PING_REQUEST: Short = 0x000B
    const val MSG_PING_RESPONSE: Short = 0x000C
    const val MSG_BYEBYE_REQUEST: Short = 0x000F

    // Protocol version advertised by the head unit client
    const val PROTOCOL_MAJOR: Short = 1
    const val PROTOCOL_MINOR: Short = 7
}
