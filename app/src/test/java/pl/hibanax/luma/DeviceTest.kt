package pl.hibanax.luma

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowCameraCharacteristics

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class DeviceTest {
    @Test
    fun flashlightRequiresPermissionAndAnAvailableRearCamera() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_CAMERA_FLASH, true)
        val camera = shadowOf(app.getSystemService(CameraManager::class.java))
        val info = ShadowCameraCharacteristics.newCameraCharacteristics()
        shadowOf(info).set(CameraCharacteristics.FLASH_INFO_AVAILABLE, true)
        shadowOf(info)
            .set(CameraCharacteristics.LENS_FACING, CameraCharacteristics.LENS_FACING_BACK)
        camera.addCamera("rear", info)
        val activity = Robolectric.buildActivity(HomeActivity::class.java).setup()
        val home = activity.get()
        assertTrue(home.device.flashSupported)
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        home.device.torch = false
        home.flashlight()
        assertTrue(camera.getTorchMode("rear"))
        home.device.torch = true
        home.flashlight()
        assertFalse(camera.getTorchMode("rear"))
        home.device.torch = null
        home.flashlight()
        assertFalse(camera.getTorchMode("rear"))
        shadowOf(app).denyPermissions(Manifest.permission.CAMERA)
        home.device.torch = false
        home.flashlight()
        assertFalse(camera.getTorchMode("rear"))
        activity.pause().stop().destroy()
    }
}
