package com.magiclight.pixel

import android.Manifest
import android.annotation.SuppressLint
import android.appwidget.AppWidgetManager
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ImageButton
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private lateinit var tvDeviceName: TextView
    private lateinit var tvStatus: TextView
    private lateinit var spinnerProtocol: Spinner
    private lateinit var seekBrightness: SeekBar
    private lateinit var tvBrightnessLabel: TextView
    private lateinit var colorWheel: ColorWheelView
    private lateinit var viewColorPreview: View
    private lateinit var tvColorHex: TextView

    private var pendingModeAfterMic: LightMode? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            startBleScanDialog()
        } else {
            tvStatus.text = "Bluetooth permission required to scan & control your light."
        }
    }

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val mode = pendingModeAfterMic
        pendingModeAfterMic = null
        if (granted && mode != null) {
            ensureBlePermissionsThen { LightEffectsEngine.start(this, mode) }
        } else {
            tvStatus.text = "Microphone permission is required for Music Beat Sync."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvDeviceName = findViewById(R.id.tv_device_name)
        tvStatus = findViewById(R.id.tv_status)
        spinnerProtocol = findViewById(R.id.spinner_protocol)
        seekBrightness = findViewById(R.id.seek_brightness)
        tvBrightnessLabel = findViewById(R.id.tv_brightness_label)
        colorWheel = findViewById(R.id.color_wheel)
        viewColorPreview = findViewById(R.id.view_color_preview)
        tvColorHex = findViewById(R.id.tv_color_hex)

        setupProtocolSpinner()
        setupColorCalibration()
        setupColorWheel()
        setupModes()
        setupControls()
        setupVoiceTriggersSwitch()
        refreshHeader()
    }

    override fun onDestroy() {
        super.onDestroy()
        LightEffectsEngine.onStateChanged = null
        scope.cancel()
    }

    private fun setupModes() {
        val modeButtons = listOf(
            R.id.btn_mode_wavy to LightMode.WAVY,
            R.id.btn_mode_rainbow to LightMode.RAINBOW,
            R.id.btn_mode_jump to LightMode.JUMP_7,
            R.id.btn_mode_sunset to LightMode.SUNSET,
            R.id.btn_mode_candle to LightMode.CANDLE,
            R.id.btn_mode_strobe to LightMode.STROBE,
            R.id.btn_mode_beat_jump to LightMode.MUSIC_BEAT_JUMP,
            R.id.btn_mode_music_wave to LightMode.MUSIC_WAVE
        )
        for ((btnId, mode) in modeButtons) {
            findViewById<Button>(btnId).setOnClickListener {
                startLightMode(mode)
            }
        }

        findViewById<Button>(R.id.btn_mode_stop).setOnClickListener {
            LightEffectsEngine.stop()
            tvStatus.text = "Mode stopped"
        }

        val tvSpeed = findViewById<TextView>(R.id.tv_speed_label)
        val seekSpeed = findViewById<SeekBar>(R.id.seek_speed)
        seekSpeed.progress = LightEffectsEngine.speed
        tvSpeed.text = "Effect Speed: ${LightEffectsEngine.speed}%"
        seekSpeed.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val p = progress.coerceAtLeast(1)
                LightEffectsEngine.speed = p
                tvSpeed.text = "Effect Speed: $p%"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        val tvSens = findViewById<TextView>(R.id.tv_sensitivity_label)
        val seekSens = findViewById<SeekBar>(R.id.seek_sensitivity)
        seekSens.progress = LightEffectsEngine.sensitivity
        tvSens.text = "Music Beat Sensitivity: ${LightEffectsEngine.sensitivity}%"
        seekSens.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val p = progress.coerceAtLeast(1)
                LightEffectsEngine.sensitivity = p
                tvSens.text = "Music Beat Sensitivity: $p%"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        LightEffectsEngine.onStateChanged = { _, status, color ->
            tvStatus.text = status
            if (color != null) {
                updateColorPreview(color)
            }
        }
    }

    private fun startLightMode(mode: LightMode) {
        if (mode.usesMic) {
            val hasMic = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasMic) {
                pendingModeAfterMic = mode
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                return
            }
        }
        ensureBlePermissionsThen {
            LightEffectsEngine.start(this, mode)
        }
    }

    private fun refreshHeader() {
        val name = LightPrefs.getDeviceName(this)
        val addr = LightPrefs.getDeviceAddress(this)
        tvDeviceName.text = if (addr != null) "$name ($addr)" else "No light paired yet"
        val brightness = LightPrefs.getBrightness(this)
        seekBrightness.progress = brightness
        tvBrightnessLabel.text = "Brightness: $brightness%"

        val savedColor = LightPrefs.getLastColor(this)
        colorWheel.setColor(savedColor)
        updateColorPreview(savedColor)
    }

    private fun updateColorPreview(colorInt: Int) {
        viewColorPreview.setBackgroundColor(colorInt)
        val hex = String.format("#%02X%02X%02X", Color.red(colorInt), Color.green(colorInt), Color.blue(colorInt))
        tvColorHex.text = hex
    }

    private fun setupColorWheel() {
        colorWheel.onColorChanged = { colorInt, isFinal ->
            updateColorPreview(colorInt)
            if (isFinal) {
                runCommand("Setting color ${tvColorHex.text}...") {
                    BleLightController.setColor(this, colorInt, ensureOn = true)
                }
            } else {
                if (LightPrefs.getDeviceAddress(this) != null && hasBlePermissions()) {
                    scope.launch {
                        BleLightController.setColor(this@MainActivity, colorInt, ensureOn = false)
                    }
                }
            }
        }
    }

    private fun setupProtocolSpinner() {
        val labels = LightProtocol.entries.map { it.label }
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        spinnerProtocol.adapter = adapter
        spinnerProtocol.setSelection(LightPrefs.getProtocol(this).ordinal, false)
        spinnerProtocol.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                LightPrefs.setProtocol(this@MainActivity, LightProtocol.fromOrdinal(pos))
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun setupColorCalibration() {
        val spinnerOrder = findViewById<Spinner>(R.id.spinner_color_order)
        val orderLabels = ColorOrder.entries.map { it.label }
        spinnerOrder.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, orderLabels)
        spinnerOrder.setSelection(LightPrefs.getColorOrder(this).ordinal, false)
        spinnerOrder.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                LightPrefs.setColorOrder(this@MainActivity, ColorOrder.fromOrdinal(pos))
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        val swGamma = findViewById<Switch>(R.id.switch_gamma)
        swGamma.isChecked = LightPrefs.isGammaEnabled(this)
        swGamma.setOnCheckedChangeListener { _, checked ->
            LightPrefs.setGammaEnabled(this, checked)
        }
    }

    private fun setupVoiceTriggersSwitch() {
        val sw = findViewById<Switch>(R.id.switch_voice_triggers)
        sw.isChecked = VoiceTriggerManager.isEnabled(this)
        sw.setOnCheckedChangeListener { _, checked ->
            VoiceTriggerManager.setEnabled(this, checked)
            val msg = if (checked) {
                "Enabled: say \"Hey Google, open Light On\" or \"open Light Off\""
            } else {
                "Google Voice Triggers hidden"
            }
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        }
    }

    private fun setupControls() {
        findViewById<Button>(R.id.btn_scan).setOnClickListener {
            ensureBlePermissionsThen { startBleScanDialog() }
        }

        findViewById<ImageButton>(R.id.btn_voice_mic).setOnClickListener {
            startActivity(Intent(this, VoiceListenActivity::class.java))
        }

        findViewById<Button>(R.id.btn_power_on).setOnClickListener {
            runCommand("Turning ON...") { BleLightController.setPower(this, true) }
        }

        findViewById<Button>(R.id.btn_power_off).setOnClickListener {
            runCommand("Turning OFF...") { BleLightController.setPower(this, false) }
        }

        val colorButtons = listOf(
            R.id.btn_color_warm to Color.rgb(255, 196, 120),
            R.id.btn_color_cool to Color.rgb(255, 255, 255),
            R.id.btn_color_red to Color.rgb(255, 0, 0),
            R.id.btn_color_orange to Color.rgb(255, 120, 0),
            R.id.btn_color_green to Color.rgb(0, 255, 0),
            R.id.btn_color_cyan to Color.rgb(0, 255, 255),
            R.id.btn_color_blue to Color.rgb(0, 0, 255),
            R.id.btn_color_purple to Color.rgb(160, 0, 255)
        )
        for ((viewId, colorInt) in colorButtons) {
            findViewById<View>(viewId).setOnClickListener {
                colorWheel.setColor(colorInt)
                updateColorPreview(colorInt)
                runCommand("Setting color...") { BleLightController.setColor(this, colorInt) }
            }
        }

        seekBrightness.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val p = progress.coerceAtLeast(1)
                tvBrightnessLabel.text = "Brightness: $p%"
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val p = (seekBar?.progress ?: 100).coerceAtLeast(1)
                runCommand("Setting brightness to $p%...") {
                    BleLightController.setBrightness(this@MainActivity, p)
                }
            }
        })

        findViewById<Button>(R.id.btn_pin_widget).setOnClickListener {
            showWidgetPickerDialog()
        }
    }

    private fun showWidgetPickerDialog() {
        val options = arrayOf(
            "Compact Pill (3×1) — Toggle, Warm White & Mic",
            "Quick Bar (4×2) — ON/OFF, 6 Colors & Mic",
            "Full Palette & Dimmer (4×3) — 12 Colors, 4 Brightness & Mic"
        )
        val classes = arrayOf(
            CompactWidgetProvider::class.java,
            LightWidgetProvider::class.java,
            PaletteWidgetProvider::class.java
        )
        AlertDialog.Builder(this)
            .setTitle("Choose Widget Style")
            .setItems(options) { _, which ->
                val mgr = AppWidgetManager.getInstance(this)
                val provider = ComponentName(this, classes[which])
                if (mgr.isRequestPinAppWidgetSupported) {
                    mgr.requestPinAppWidget(provider, null, null)
                } else {
                    Toast.makeText(
                        this,
                        "Long-press Pixel Home Screen → Widgets → Magic Light",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun runCommand(progressLabel: String, block: suspend () -> BleLightController.SendResult) {
        ensureBlePermissionsThen {
            tvStatus.text = progressLabel
            scope.launch {
                val res = block()
                tvStatus.text = if (res.success) "✓ ${res.message}" else "✗ ${res.message}"
            }
        }
    }

    private fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    private fun hasBlePermissions(): Boolean =
        requiredPermissions().all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }

    private fun ensureBlePermissionsThen(onReady: () -> Unit) {
        val missing = requiredPermissions().filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            onReady()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    @SuppressLint("MissingPermission")
    private fun startBleScanDialog() {
        val btManager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        val scanner = adapter?.bluetoothLeScanner
        if (adapter == null || !adapter.isEnabled || scanner == null) {
            tvStatus.text = "Please turn on Bluetooth first."
            return
        }

        val discovered = linkedMapOf<String, String>()
        val listItems = mutableListOf<String>()
        val addresses = mutableListOf<String>()
        val listAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, listItems)

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val dev = result.device ?: return
                val addr = dev.address ?: return
                val name = dev.name ?: result.scanRecord?.deviceName ?: return
                if (name.isBlank() || discovered.containsKey(addr)) return
                discovered[addr] = name

                val upper = name.uppercase()
                val isLikelyLed = upper.contains("MELK") || upper.contains("ELK") ||
                    upper.contains("LED") || upper.contains("BLEDOM") || upper.contains("MAGIC")
                val display = if (isLikelyLed) "★ $name  ($addr)" else "$name  ($addr)"

                runOnUiThread {
                    if (isLikelyLed) {
                        listItems.add(0, display)
                        addresses.add(0, addr)
                    } else {
                        listItems.add(display)
                        addresses.add(addr)
                    }
                    listAdapter.notifyDataSetChanged()
                }
            }
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("Scanning for Magic Lantern Light...")
            .setAdapter(listAdapter) { d, which ->
                scanner.stopScan(callback)
                val addr = addresses[which]
                val name = discovered[addr] ?: "Magic Light"
                val detected = LightProtocol.detectFromName(name)
                LightPrefs.saveDevice(this, name, addr, detected)
                spinnerProtocol.setSelection(detected.ordinal, false)
                refreshHeader()
                LightWidgetProvider.updateAllWidgets(this)
                LightQuickTileService.requestRefresh(this)
                tvStatus.text = "Paired with $name (${detected.label})"
                d.dismiss()
            }
            .setNegativeButton("Cancel") { d, _ ->
                scanner.stopScan(callback)
                d.dismiss()
            }
            .setOnDismissListener {
                try {
                    scanner.stopScan(callback)
                } catch (_: Exception) {
                }
            }
            .create()

        dialog.show()
        scanner.startScan(callback)

        scope.launch {
            delay(10_000L)
            try {
                scanner.stopScan(callback)
                if (dialog.isShowing) {
                    dialog.setTitle(
                        if (listItems.isEmpty()) "No Bluetooth devices found" else "Select your light"
                    )
                }
            } catch (_: Exception) {
            }
        }
    }
}
