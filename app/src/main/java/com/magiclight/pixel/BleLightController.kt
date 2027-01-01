package com.magiclight.pixel

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object BleLightController {
    private const val TAG = "BleLightController"
    private val sendMutex = Mutex()

    data class SendResult(val success: Boolean, val message: String)

    /**
     * Persistent BLE session used by animated effects and music beat sync
     * so we can stream smooth color updates (~12-15 Hz) without reconnecting every frame.
     */
    class StreamSession internal constructor(
        private val gatt: BluetoothGatt,
        private val characteristic: BluetoothGattCharacteristic,
        private val writeType: Int,
        private val context: Context
    ) {
        @Volatile
        var isConnected: Boolean = true
            internal set

        @SuppressLint("MissingPermission")
        fun sendColorFrame(colorInt: Int): Boolean {
            if (!isConnected) return false
            return try {
                val protocol = LightPrefs.getProtocol(context)
                val order = LightPrefs.getColorOrder(context)
                val gamma = LightPrefs.isGammaEnabled(context)
                val payload = MagicLanternProtocol.colorCommand(protocol, colorInt, order, gamma)
                writeBytes(gatt, characteristic, payload, writeType)
                true
            } catch (e: Exception) {
                Log.w(TAG, "Stream write failed: ${e.message}")
                false
            }
        }

        @SuppressLint("MissingPermission")
        fun sendRaw(payload: ByteArray): Boolean {
            if (!isConnected) return false
            return try {
                writeBytes(gatt, characteristic, payload, writeType)
                true
            } catch (_: Exception) {
                false
            }
        }

        @SuppressLint("MissingPermission")
        fun close() {
            isConnected = false
            try {
                gatt.disconnect()
                gatt.close()
            } catch (_: Exception) {
            }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun openStreamSession(context: Context): Pair<StreamSession?, String> = withContext(Dispatchers.IO) {
        val address = LightPrefs.getDeviceAddress(context)
            ?: return@withContext null to "No light paired yet"

        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            return@withContext null to "Bluetooth is turned off"
        }

        val device = try {
            adapter.getRemoteDevice(address)
        } catch (e: IllegalArgumentException) {
            return@withContext null to "Invalid device address"
        }

        val ready = CompletableDeferred<StreamSession?>()
        var sessionRef: StreamSession? = null
        var gattRef: BluetoothGatt? = null

        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                    gatt.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    sessionRef?.isConnected = false
                    if (!ready.isCompleted) ready.complete(null)
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    if (!ready.isCompleted) ready.complete(null)
                    return
                }
                val ch = findWriteCharacteristic(gatt)
                if (ch == null) {
                    if (!ready.isCompleted) ready.complete(null)
                    return
                }
                val supportsNoResp =
                    (ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                val writeType = if (supportsNoResp) {
                    BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                } else {
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                }
                val session = StreamSession(gatt, ch, writeType, context.applicationContext)
                sessionRef = session
                if (!ready.isCompleted) ready.complete(session)
            }
        }

        try {
            gattRef = device.connectGatt(
                context.applicationContext,
                false,
                callback,
                BluetoothDevice.TRANSPORT_LE
            )
            val session = withTimeoutOrNull(8000L) { ready.await() }
            if (session == null) {
                try {
                    gattRef?.disconnect()
                    gattRef?.close()
                } catch (_: Exception) {
                }
                return@withContext null to "Could not connect to light (check range / close Magic Lantern app)"
            }
            // Ensure light is turned ON when starting a live mode
            val protocol = LightPrefs.getProtocol(context)
            session.sendRaw(MagicLanternProtocol.powerCommand(protocol, true))
            delay(80L)
            LightPrefs.setOn(context, true)
            LightWidgetProvider.updateAllWidgets(context)
            LightQuickTileService.requestRefresh(context)
            session to "Connected"
        } catch (e: SecurityException) {
            null to "Grant Nearby Devices permission in app"
        } catch (e: Exception) {
            null to "BLE error: ${e.message}"
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun sendPackets(
        context: Context,
        packets: List<ByteArray>
    ): SendResult = sendMutex.withLock {
        // Stop any running live mode so it releases the BLE slot cleanly before a manual command.
        LightEffectsEngine.stop()
        withContext(Dispatchers.IO) {
            val address = LightPrefs.getDeviceAddress(context)
                ?: return@withContext SendResult(false, "No light paired yet")

            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = manager?.adapter
            if (adapter == null || !adapter.isEnabled) {
                return@withContext SendResult(false, "Bluetooth is turned off")
            }

            val device = try {
                adapter.getRemoteDevice(address)
            } catch (e: IllegalArgumentException) {
                return@withContext SendResult(false, "Invalid device address")
            }

            val readyChar = CompletableDeferred<Pair<BluetoothGatt, BluetoothGattCharacteristic>?>()
            var gattRef: BluetoothGatt? = null

            val callback = object : BluetoothGattCallback() {
                override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                        gatt.discoverServices()
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        if (!readyChar.isCompleted) readyChar.complete(null)
                    }
                }

                override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        if (!readyChar.isCompleted) readyChar.complete(null)
                        return
                    }
                    val targetChar = findWriteCharacteristic(gatt)
                    if (!readyChar.isCompleted) {
                        readyChar.complete(if (targetChar != null) gatt to targetChar else null)
                    }
                }
            }

            try {
                gattRef = device.connectGatt(
                    context.applicationContext,
                    false,
                    callback,
                    BluetoothDevice.TRANSPORT_LE
                )

                val pair = withTimeoutOrNull(8000L) { readyChar.await() }
                if (pair == null) {
                    return@withContext SendResult(false, "Could not connect to light (check range / close Magic Lantern app)")
                }

                val (gatt, char) = pair
                val supportsNoResp =
                    (char.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                val writeType = if (supportsNoResp) {
                    BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                } else {
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                }

                for (packet in packets) {
                    writeBytes(gatt, char, packet, writeType)
                    delay(80L)
                }

                delay(120L)
                SendResult(true, "Sent")
            } catch (e: SecurityException) {
                Log.e(TAG, "Missing BLE permission", e)
                SendResult(false, "Grant Nearby Devices permission in app")
            } catch (e: Exception) {
                Log.e(TAG, "BLE error", e)
                SendResult(false, "BLE error: ${e.message}")
            } finally {
                try {
                    gattRef?.disconnect()
                    gattRef?.close()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun findWriteCharacteristic(gatt: BluetoothGatt): BluetoothGattCharacteristic? {
        gatt.getService(MagicLanternProtocol.SERVICE_FFF0)
            ?.getCharacteristic(MagicLanternProtocol.CHAR_FFF3)
            ?.let { return it }

        gatt.getService(MagicLanternProtocol.SERVICE_FFE0)
            ?.getCharacteristic(MagicLanternProtocol.CHAR_FFE1)
            ?.let { return it }

        for (service in gatt.services) {
            val uuidStr = service.uuid.toString().lowercase()
            if (uuidStr.startsWith("00001800") || uuidStr.startsWith("00001801")) continue
            for (ch in service.characteristics) {
                val props = ch.properties
                if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0 ||
                    (props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
                ) {
                    return ch
                }
            }
        }
        return null
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun writeBytes(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        payload: ByteArray,
        writeType: Int
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(characteristic, payload, writeType)
        } else {
            characteristic.writeType = writeType
            characteristic.value = payload
            gatt.writeCharacteristic(characteristic)
        }
    }

    suspend fun setPower(context: Context, on: Boolean): SendResult {
        val protocol = LightPrefs.getProtocol(context)
        val res = sendPackets(context, listOf(MagicLanternProtocol.powerCommand(protocol, on)))
        if (res.success) {
            LightPrefs.setOn(context, on)
            LightWidgetProvider.updateAllWidgets(context)
            LightQuickTileService.requestRefresh(context)
        }
        return res
    }

    suspend fun togglePower(context: Context): SendResult {
        val next = !LightPrefs.isOn(context)
        return setPower(context, next)
    }

    suspend fun setColor(context: Context, colorInt: Int, ensureOn: Boolean = true): SendResult {
        val protocol = LightPrefs.getProtocol(context)
        val order = LightPrefs.getColorOrder(context)
        val gamma = LightPrefs.isGammaEnabled(context)
        val packets = mutableListOf<ByteArray>()
        if (ensureOn) {
            packets.add(MagicLanternProtocol.powerCommand(protocol, true))
        }
        packets.add(MagicLanternProtocol.colorCommand(protocol, colorInt, order, gamma))
        val res = sendPackets(context, packets)
        if (res.success) {
            if (ensureOn) LightPrefs.setOn(context, true)
            LightPrefs.setLastColor(context, colorInt)
            LightWidgetProvider.updateAllWidgets(context)
            LightQuickTileService.requestRefresh(context)
        }
        return res
    }

    suspend fun setBrightness(context: Context, percent: Int): SendResult {
        val protocol = LightPrefs.getProtocol(context)
        val clamped = percent.coerceIn(1, 100)
        val res = sendPackets(context, listOf(MagicLanternProtocol.brightnessCommand(protocol, clamped)))
        if (res.success) {
            LightPrefs.setBrightness(context, clamped)
            LightWidgetProvider.updateAllWidgets(context)
        }
        return res
    }
}
