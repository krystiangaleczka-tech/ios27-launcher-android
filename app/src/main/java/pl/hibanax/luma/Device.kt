package pl.hibanax.luma

import android.content.*
import android.content.pm.PackageManager
import android.hardware.camera2.*
import android.media.*
import android.os.*
import android.provider.Settings
import androidx.compose.runtime.*
import androidx.core.content.edit
import kotlin.math.roundToInt

class Device(private val home: HomeActivity) {
    private val camera = home.getSystemService(CameraManager::class.java)
    private val audio = home.getSystemService(AudioManager::class.java)
    val flashSupported = home.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
    private var knownRear: String? = null
    private val rear: String?
        get() =
            knownRear
                ?: runCatching {
                    camera.cameraIdList.firstOrNull {
                        val info = camera.getCameraCharacteristics(it)
                        info.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                            info.get(CameraCharacteristics.LENS_FACING) ==
                                CameraCharacteristics.LENS_FACING_BACK
                    }
                }
                    .getOrNull()
                    ?.also { knownRear = it }

    private val routeChanges =
        object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>) = readAudio(true)

            override fun onAudioDevicesRemoved(removedDevices: Array<AudioDeviceInfo>) =
                readAudio(true)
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
        runCatching {
            audio.registerAudioDeviceCallback(routeChanges, Handler(Looper.getMainLooper()))
        }
        if (flashSupported)
            runCatching { camera.registerTorchCallback(callback, Handler(Looper.getMainLooper())) }
    }

    fun stop() {
        home.unregisterReceiver(power)
        runCatching { audio.unregisterAudioDeviceCallback(routeChanges) }
        if (flashSupported) runCatching { camera.unregisterTorchCallback(callback) }
    }

    fun refresh() {
        listener = Live.granted(home)
        overlayAllowed = Settings.canDrawOverlays(home)
        overlayOn = home.prefs.getBoolean("overlay", false)
        if (overlayOn && (!overlayAllowed || !home.isHome || !listener)) setOverlay(false)
        brightness =
            home.window.attributes.screenBrightness.takeIf { it >= 0f }
                ?: (Settings.System.getInt(
                        home.contentResolver,
                        Settings.System.SCREEN_BRIGHTNESS,
                        128,
                    ) / 255f)
                    .coerceIn(.02f, 1f)
        readAudio(true)
    }

    fun setOverlay(on: Boolean) {
        overlayOn = on
        home.prefs.edit { putBoolean("overlay", on) }
        Live.refresh(home)
    }

    fun toggleTorch() {
        val cameraId = rear
        if (torch == null || cameraId == null)
            return home.message("Latarka jest obecnie niedostępna")
        runCatching { camera.setTorchMode(cameraId, torch != true) }
            .onFailure { home.message("Aparat jest zajęty lub niedostępny") }
    }

    fun readAudio(checkRoute: Boolean = false) {
        runCatching {
            val stream = AudioManager.STREAM_MUSIC
            val min = audio.getStreamMinVolume(stream)
            val max = audio.getStreamMaxVolume(stream)
            fixed = audio.isVolumeFixed || max <= min
            if (!fixed)
                volume =
                    ((audio.getStreamVolume(stream) - min) / (max - min).toFloat()).coerceIn(0f, 1f)
        }
            .onFailure { fixed = true }
        if (!checkRoute) return
        val available = runCatching {
            audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type }.toSet()
        }
            .getOrDefault(emptySet())
        output =
            when {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP in available ||
                    AudioDeviceInfo.TYPE_BLE_HEADSET in available -> "Dostępne audio Bluetooth"
                AudioDeviceInfo.TYPE_WIRED_HEADSET in available ||
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES in available ||
                    AudioDeviceInfo.TYPE_USB_HEADSET in available -> "Podłączono słuchawki"
                else -> "Multimedia"
            }
    }

    fun sound(value: Float) {
        if (fixed || !value.isFinite()) return
        runCatching {
            val stream = AudioManager.STREAM_MUSIC
            val min = audio.getStreamMinVolume(stream)
            val max = audio.getStreamMaxVolume(stream)
            if (max > min && !audio.isVolumeFixed)
                audio.setStreamVolume(
                    stream,
                    min + ((max - min) * value.coerceIn(0f, 1f)).roundToInt(),
                    0,
                )
        }
            .onFailure { home.message("Zmień głośność w ustawieniach Androida") }
        readAudio()
    }

    fun light(value: Float) {
        home.window.attributes =
            home.window.attributes.apply {
                screenBrightness = if (value < 0f) -1f else value.coerceIn(.02f, 1f)
            }
        if (value < 0f) refresh() else brightness = value.coerceIn(.02f, 1f)
    }
}
