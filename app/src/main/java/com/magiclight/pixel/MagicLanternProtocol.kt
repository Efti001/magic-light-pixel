package com.magiclight.pixel

import android.graphics.Color
import java.util.UUID

object MagicLanternProtocol {
    val SERVICE_FFF0: UUID = UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb")
    val CHAR_FFF3: UUID = UUID.fromString("0000fff3-0000-1000-8000-00805f9b34fb")

    val SERVICE_FFE0: UUID = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")
    val CHAR_FFE1: UUID = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")

    fun powerCommand(protocol: LightProtocol, on: Boolean): ByteArray = when (protocol) {
        LightProtocol.MELK_ELK -> if (on) {
            byteArrayOf(0x7e, 0x00, 0x04, 0xf0.toByte(), 0x00, 0x01, 0xff.toByte(), 0x00, 0xef.toByte())
        } else {
            byteArrayOf(0x7e, 0x00, 0x04, 0x00, 0x00, 0x00, 0xff.toByte(), 0x00, 0xef.toByte())
        }
        LightProtocol.ELK_BLEDOB -> if (on) {
            byteArrayOf(0x7e, 0x07, 0x04, 0xff.toByte(), 0x00, 0x01, 0x02, 0x01, 0xef.toByte())
        } else {
            byteArrayOf(0x7e, 0x07, 0x04, 0x00, 0x00, 0x00, 0x02, 0x01, 0xef.toByte())
        }
        LightProtocol.LEDBLE -> if (on) {
            byteArrayOf(0x7e, 0x00, 0x04, 0x01, 0x00, 0x00, 0x00, 0x00, 0xef.toByte())
        } else {
            byteArrayOf(0x7e, 0x00, 0x04, 0x00, 0x00, 0x00, 0x00, 0x00, 0xef.toByte())
        }
    }

    fun colorCommand(protocol: LightProtocol, colorInt: Int): ByteArray {
        val r = Color.red(colorInt).toByte()
        val g = Color.green(colorInt).toByte()
        val b = Color.blue(colorInt).toByte()
        return when (protocol) {
            LightProtocol.ELK_BLEDOB ->
                byteArrayOf(0x7e, 0x07, 0x05, 0x03, r, g, b, 0x10, 0xef.toByte())
            LightProtocol.MELK_ELK, LightProtocol.LEDBLE ->
                byteArrayOf(0x7e, 0x00, 0x05, 0x03, r, g, b, 0x00, 0xef.toByte())
        }
    }

    fun brightnessCommand(protocol: LightProtocol, percent: Int): ByteArray {
        val level = percent.coerceIn(0, 100).toByte()
        return when (protocol) {
            LightProtocol.ELK_BLEDOB ->
                byteArrayOf(0x7e, 0x07, 0x01, level, 0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0x00, 0xef.toByte())
            LightProtocol.MELK_ELK, LightProtocol.LEDBLE ->
                byteArrayOf(0x7e, 0x00, 0x01, level, 0x00, 0x00, 0x00, 0x00, 0xef.toByte())
        }
    }
}
