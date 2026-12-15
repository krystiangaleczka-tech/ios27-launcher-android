package pl.hibanax.luma

import android.content.*
import android.content.pm.PackageManager
import android.hardware.camera2.*
import android.media.*
import android.os.*
import android.provider.Settings
import androidx.compose.runtime.*
import kotlin.math.roundToInt

class Device(private val home: HomeActivity) {
    private val camera = home.getSystemService(CameraManager::class.java)
    private val audio = home.getSystemService(AudioManager::class.java)
    val flashSupported = home.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
    private val rear by lazy {
        runCatching {
                camera.cameraIdList.firstOrNull {
                    val info = camera.getCameraCharacteristics(it)
                    info.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                        info.get(CameraCharacteristics.LENS_FACING) ==
                            CameraCharacteristics.LENS_FACING_BACK
                }
            }
            .getOrNull()
    }
    var torch by mutableStateOf<Boolean?>(null)
    var battery by mutableIntStateOf(-1)
    var charging by mutableStateOf(false)
    var chargingUntil by mutableLongStateOf(0L)
    var volume by mutableFloatStateOf(0f)
    var output by mutableStateOf("")
    var fixed by mutableStateOf(true)
    var brightness by mutableFloatStateOf(.5f)
    var listener by mutableStateOf(false)
    var overlayAllowed by mutableStateOf(false)
    var overlayOn by mutableStateOf(home.prefs.getBoolean("overlay", false))

    private val callback =
        object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == rear) torch = enabled
            }

            override fun onTorchModeUnavailable(cameraId: String) {
                if (cameraId == rear) torch = null
            }
        }
    private val power =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val before = charging
                charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                if (charging && !before && battery >= 0)
                    chargingUntil = System.currentTimeMillis() + 4000
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                battery =
                    if (level >= 0 && scale > 0) (level * 100 / scale).coerceIn(0, 100) else -1
            }
        }

    fun start() {
        home.registerReceiver(power, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (flashSupported)
            runCatching { camera.registerTorchCallback(callback, Handler(Looper.getMainLooper())) }
    }

    fun stop() {
        home.unregisterReceiver(power)
        if (flashSupported) runCatching { camera.unregisterTorchCallback(callback) }
    }

    fun refresh() {
        listener = Live.granted(home)
        overlayAllowed = Settings.canDrawOverlays(home)
        if (!overlayAllowed || !home.isHome || !listener) setOverlay(false)
        brightness =
            home.window.attributes.screenBrightness.takeIf { it >= 0f }
                ?: (Settings.System.getInt(
                        home.contentResolver,
                        Settings.System.SCREEN_BRIGHTNESS,
                        128,
                    ) / 255f)
                    .coerceIn(.02f, 1f)
        readAudio()
    }

    fun setOverlay(on: Boolean) {
        overlayOn = on
        home.prefs.edit().putBoolean("overlay", on).apply()
        Live.refresh(home)
    }

    fun toggleTorch() {
        val cameraId = rear
        if (torch == null || cameraId == null)
            return home.message("Latarka jest obecnie niedostępna")
        runCatching { camera.setTorchMode(cameraId, torch != true) }
            .onFailure { home.message("Aparat jest zajęty lub niedostępny") }
    }

    fun readAudio() {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        fixed = audio.isVolumeFixed || max <= 0
        if (!fixed)
            volume =
                (audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()).coerceIn(0f, 1f)
        output =
            when {
                audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                    it.type in
                        listOf(
                            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                            AudioDeviceInfo.TYPE_BLE_HEADSET,
                        )
                } -> "Dostępne audio Bluetooth"
                audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                    it.type in
                        listOf(
                            AudioDeviceInfo.TYPE_WIRED_HEADSET,
                            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                            AudioDeviceInfo.TYPE_USB_HEADSET,
                        )
                } -> "Podłączono słuchawki"
                else -> "Multimedia"
            }
    }

    fun sound(value: Float) {
        if (!fixed)
            runCatching {
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (max * value).roundToInt(), 0)
                readAudio()
            }
    }

    fun light(value: Float) {
        home.window.attributes =
            home.window.attributes.apply {
                screenBrightness = if (value < 0f) -1f else value.coerceIn(.02f, 1f)
            }
        if (value < 0f) refresh() else brightness = value.coerceIn(.02f, 1f)
    }
}
