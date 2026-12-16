package pl.hibanax.luma

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Rect
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowWallpaperManager

@Implements(WallpaperManager::class)
class OneFailedWallpaper : ShadowWallpaperManager() {
    val targets = mutableListOf<Int>()

    @Implementation
    override fun setBitmap(bitmap: Bitmap, crop: Rect?, allowBackup: Boolean, which: Int): Int {
        targets += which
        if (which == WallpaperManager.FLAG_LOCK && targets.count { it == which } == 1) return 0
        return super.setBitmap(bitmap, crop, allowBackup, which)
    }
}
