package pl.hibanax.luma

import android.content.ComponentName
import android.content.Context
import android.content.pm.*
import android.os.*
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowLauncherApps

@Implements(LauncherApps::class)
class RecordingLauncher : ShadowLauncherApps() {
    val starts = mutableListOf<Pair<ComponentName, UserHandle>>()
    val hidden = mutableSetOf<Pair<ComponentName, UserHandle>>()

    @Implementation
    fun startMainActivity(
        component: ComponentName,
        user: UserHandle,
        bounds: android.graphics.Rect?,
        options: Bundle?,
    ) {
        starts += component to user
    }

    @Implementation
    override fun getActivityList(pkg: String?, user: UserHandle) =
        super.getActivityList(pkg, user).filterNot { it.componentName to it.user in hidden }
}

internal fun launcherRecord(
    context: Context,
    activity: ActivityInfo,
    user: UserHandle,
): LauncherActivityInfo {
    val record = Class.forName("android.content.pm.LauncherActivityInfoInternal")
    val info =
        record.getDeclaredConstructor(
            ActivityInfo::class.java,
            Class.forName("android.content.pm.IncrementalStatesInfo"),
            UserHandle::class.java,
            Boolean::class.javaPrimitiveType,
        )
    val ctor =
        LauncherActivityInfo::class.java.getDeclaredConstructor(Context::class.java, record).also {
            it.isAccessible = true
        }
    return ctor.newInstance(context, info.newInstance(activity, null, user, false))
}
