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

    @SuppressLint("MissingPermission")
    suspend fun sendPackets(
        context: Context,
        packets: List<ByteArray>
    ): SendResult = sendMutex.withLock {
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
            val writeAck = CompletableDeferred<Boolean>()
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

                override fun onCharacteristicWrite(
                    gatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    status: Int
                ) {
                    if (!writeAck.isCompleted) {
                        writeAck.complete(status == BluetoothGatt.GATT_SUCCESS)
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

                // Brief pause so the light processes the final packet before releasing the BLE slot.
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
        // 1. Standard MELK / ELK-BLEDOM characteristic (FFF0 -> FFF3)
        gatt.getService(MagicLanternProtocol.SERVICE_FFF0)
            ?.getCharacteristic(MagicLanternProtocol.CHAR_FFF3)
            ?.let { return it }

        // 2. LEDBLE / FFE0 characteristic (FFE0 -> FFE1)
        gatt.getService(MagicLanternProtocol.SERVICE_FFE0)
            ?.getCharacteristic(MagicLanternProtocol.CHAR_FFE1)
            ?.let { return it }

        // 3. Fallback: first writable characteristic on any custom service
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
