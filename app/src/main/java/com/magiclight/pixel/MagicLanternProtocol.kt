package com.magiclight.pixel

import android.graphics.Color
import java.util.UUID
import kotlin.math.pow
import kotlin.math.roundToInt

object MagicLanternProtocol {
    val SERVICE_FFF0: UUID = UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb")
    val CHAR_FFF3: UUID = UUID.fromString("0000fff3-0000-1000-8000-00805f9b34fb")

    val SERVICE_FFE0: UUID = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")
    val CHAR_FFE1: UUID = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")

    private const val LED_GAMMA = 2.6

    private fun applyGamma(channel: Int, enabled: Boolean): Int {
        if (!enabled || channel <= 0) return channel.coerceIn(0, 255)
        if (channel >= 255) return 255
        val normalized = channel / 255.0
        return (normalized.pow(LED_GAMMA) * 255.0).roundToInt().coerceIn(0, 255)
    }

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

    fun colorCommand(
        protocol: LightProtocol,
        colorInt: Int,
        order: ColorOrder = ColorOrder.RGB,
        gammaCorrection: Boolean = true
    ): ByteArray {
        val r = applyGamma(Color.red(colorInt), gammaCorrection).toByte()
        val g = applyGamma(Color.green(colorInt), gammaCorrection).toByte()
        val b = applyGamma(Color.blue(colorInt), gammaCorrection).toByte()

        val (c1, c2, c3) = when (order) {
            ColorOrder.RGB -> Triple(r, g, b)
            ColorOrder.RBG -> Triple(r, b, g)
            ColorOrder.GRB -> Triple(g, r, b)
            ColorOrder.GBR -> Triple(g, b, r)
            ColorOrder.BRG -> Triple(b, r, g)
            ColorOrder.BGR -> Triple(b, g, r)
        }

        return when (protocol) {
            LightProtocol.ELK_BLEDOB ->
                byteArrayOf(0x7e, 0x07, 0x05, 0x03, c1, c2, c3, 0x10, 0xef.toByte())
            LightProtocol.MELK_ELK, LightProtocol.LEDBLE ->
                byteArrayOf(0x7e, 0x00, 0x05, 0x03, c1, c2, c3, 0x00, 0xef.toByte())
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
