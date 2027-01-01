package com.magiclight.pixel

import android.content.Context
import android.graphics.Color

enum class LightProtocol(val label: String) {
    MELK_ELK("MELK / ELK-BLEDOM (Default)"),
    ELK_BLEDOB("ELK-BLEDOB / LotusLamp X"),
    LEDBLE("LEDBLE / FFE0");

    companion object {
        fun detectFromName(name: String?): LightProtocol {
            val upper = name?.uppercase() ?: return MELK_ELK
            return when {
                upper.contains("BLEDOB") || upper.contains("ELK-BULB") -> ELK_BLEDOB
                upper.contains("LEDBLE") || upper.contains("LEDSTAGE") || upper.contains("LEDLIGHT") -> LEDBLE
                else -> MELK_ELK
            }
        }

        fun fromOrdinal(index: Int): LightProtocol =
            entries.getOrElse(index) { MELK_ELK }
    }
}

enum class ColorOrder(val label: String) {
    RGB("RGB (Default)"),
    RBG("RBG"),
    GRB("GRB"),
    GBR("GBR"),
    BRG("BRG"),
    BGR("BGR");

    companion object {
        fun fromOrdinal(index: Int): ColorOrder = entries.getOrElse(index) { RGB }
    }
}

object LightPrefs {
    private const val PREFS_NAME = "magic_light_prefs"
    private const val KEY_ADDRESS = "device_address"
    private const val KEY_NAME = "device_name"
    private const val KEY_PROTOCOL = "protocol_ordinal"
    private const val KEY_COLOR_ORDER = "color_order_ordinal"
    private const val KEY_GAMMA = "led_gamma_enabled"
    private const val KEY_IS_ON = "is_on"
    private const val KEY_COLOR = "last_color"
    private const val KEY_BRIGHTNESS = "brightness"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveDevice(context: Context, name: String, address: String, protocol: LightProtocol) {
        prefs(context).edit()
            .putString(KEY_NAME, name)
            .putString(KEY_ADDRESS, address)
            .putInt(KEY_PROTOCOL, protocol.ordinal)
            .apply()
    }

    fun getDeviceAddress(context: Context): String? =
        prefs(context).getString(KEY_ADDRESS, null)

    fun getDeviceName(context: Context): String =
        prefs(context).getString(KEY_NAME, null) ?: "No Light Paired"

    fun getProtocol(context: Context): LightProtocol =
        LightProtocol.fromOrdinal(prefs(context).getInt(KEY_PROTOCOL, 0))

    fun setProtocol(context: Context, protocol: LightProtocol) {
        prefs(context).edit().putInt(KEY_PROTOCOL, protocol.ordinal).apply()
    }

    fun getColorOrder(context: Context): ColorOrder =
        ColorOrder.fromOrdinal(prefs(context).getInt(KEY_COLOR_ORDER, 0))

    fun setColorOrder(context: Context, order: ColorOrder) {
        prefs(context).edit().putInt(KEY_COLOR_ORDER, order.ordinal).apply()
    }

    fun isGammaEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_GAMMA, true)

    fun setGammaEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_GAMMA, enabled).apply()
    }

    fun isOn(context: Context): Boolean =
        prefs(context).getBoolean(KEY_IS_ON, false)

    fun setOn(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_IS_ON, on).apply()
    }

    fun getLastColor(context: Context): Int =
        prefs(context).getInt(KEY_COLOR, Color.rgb(255, 196, 120))

    fun setLastColor(context: Context, color: Int) {
        prefs(context).edit().putInt(KEY_COLOR, color).apply()
    }

    fun getBrightness(context: Context): Int =
        prefs(context).getInt(KEY_BRIGHTNESS, 100)

    fun setBrightness(context: Context, brightness: Int) {
        prefs(context).edit().putInt(KEY_BRIGHTNESS, brightness.coerceIn(1, 100)).apply()
    }
}
