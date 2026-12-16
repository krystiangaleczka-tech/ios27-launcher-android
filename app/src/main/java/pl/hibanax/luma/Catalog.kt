package pl.hibanax.luma

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import androidx.core.graphics.createBitmap
import java.text.Collator
import kotlin.math.abs
import kotlin.math.roundToInt

data class Entry(
    val key: String,
    val title: String,
    val info: LauncherActivityInfo,
    val icon: Bitmap,
    val symbol: Bitmap,
    val nativeSymbol: Boolean,
    val shortcuts: List<ShortcutInfo>,
    val profileName: String = "Praca",
) {
    val pkg
        get() = info.componentName.packageName

    val personal
        get() = info.user == Process.myUserHandle()

    val name
        get() = if (personal) title else "$title • $profileName"

    val search = title.indexKey()
    val category
        get() =
            when (info.applicationInfo.category) {
                ApplicationInfo.CATEGORY_GAME -> "Gry"
                ApplicationInfo.CATEGORY_AUDIO -> "Muzyka"
                ApplicationInfo.CATEGORY_VIDEO -> "Wideo"
                ApplicationInfo.CATEGORY_IMAGE -> "Fotografia"
                ApplicationInfo.CATEGORY_SOCIAL -> "Społeczności"
                ApplicationInfo.CATEGORY_NEWS -> "Wiadomości"
                ApplicationInfo.CATEGORY_MAPS -> "Podróże"
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Produktywność"
                else ->
                    when {
                        listOf("clock", "settings", "calculator", "tools", "file", "contacts").any {
                            it in pkg
                        } -> "Narzędzia"
                        listOf("message", "dialer", "mail", "chat", "phone").any { it in pkg } ->
                            "Komunikacja"
                        else -> "Inne"
                    }
            }
}

class Catalog(private val context: Context) {
    val launcher = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)

    fun usable(user: UserHandle) = runCatching {
        if (user == Process.myUserHandle()) users.isUserUnlocked
        else users.isUserUnlocked(user) && !users.isQuietModeEnabled(user)
    }
        .getOrDefault(false)

    fun load(reuse: Map<String, Entry> = emptyMap()): Map<String, Entry> {
        val shortcutsAllowed = runCatching {
            launcher.hasShortcutHostPermission()
        }
            .getOrDefault(false)
        val entries =
            launcher.profiles.filter(::usable).flatMap { user ->
                val serial = runCatching { users.getSerialNumberForUser(user) }.getOrDefault(-1L)
                if (serial < 0) return@flatMap emptyList()
                // Hidden profiles are excluded by Android because Luma does not request
                // ACCESS_HIDDEN_PROFILES. Also reject an explicitly identified private profile.
                val type =
                    if (Build.VERSION.SDK_INT >= 35 && user != Process.myUserHandle())
                        runCatching { launcher.getLauncherUserInfo(user)?.userType }.getOrNull()
                    else null
                if (type == UserManager.USER_TYPE_PROFILE_PRIVATE) return@flatMap emptyList()
                val profileName =
                    if (type == UserManager.USER_TYPE_PROFILE_CLONE) "Kopia" else "Praca"
                val shortcuts =
                    if (shortcutsAllowed)
                        runCatching {
                            launcher
                                .getShortcuts(
                                    LauncherApps.ShortcutQuery()
                                        .setQueryFlags(
                                            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                                                LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
                                        ),
                                    user,
                                )
                                .orEmpty()
                                .filter { it.isEnabled && !it.shortLabel.isNullOrBlank() }
                                .groupBy { it.`package` }
                        }
                            .getOrNull()
                            .orEmpty()
                    else emptyMap()
                runCatching { launcher.getActivityList(null, user) }
                    .getOrNull()
                    .orEmpty()
                    .mapNotNull { info ->
                        if (
                            info.user != user ||
                                !info.applicationInfo.enabled ||
                                info.applicationInfo.flags and ApplicationInfo.FLAG_SUSPENDED !=
                                    0 ||
                                info.componentName.packageName == context.packageName ||
                                Thread.currentThread().isInterrupted
                        )
                            return@mapNotNull null
                        runCatching {
                            val key = "$serial/${info.componentName.flattenToString()}"
                            val cached = reuse[key]
                            val icon = if (cached == null) info.getIcon(0) else null
                            val mono =
                                if (Build.VERSION.SDK_INT >= 33)
                                    (icon as? AdaptiveIconDrawable)?.monochrome
                                else null
                            val color = cached?.icon ?: renderIcon(requireNotNull(icon))
                            Entry(
                                key,
                                info.label.toString(),
                                info,
                                color,
                                cached?.symbol
                                    ?: mono?.let { renderIcon(it, true) }
                                    ?: silhouette(color),
                                cached?.nativeSymbol ?: (mono != null),
                                shortcuts[info.componentName.packageName]
                                    .orEmpty()
                                    .filter {
                                        it.activity == null || it.activity == info.componentName
                                    }
                                    .sortedBy { it.rank },
                                profileName,
                            )
                        }
                            .getOrNull()
                    }
            }
        val collator = Collator.getInstance(polish)
        return entries
            .sortedWith { a, b -> collator.compare(a.title, b.title) }
            .associateBy { it.key }
    }
}

private const val RES = 128

private fun renderIcon(drawable: Drawable, layer: Boolean = false): Bitmap {
    val out = createBitmap(RES, RES)
    val canvas = Canvas(out)
    fun draw(d: Drawable, extra: Int) {
        val old = d.copyBounds()
        d.setBounds(-extra, -extra, RES + extra, RES + extra)
        d.draw(canvas)
        d.bounds = old
    }
    if (drawable is AdaptiveIconDrawable) {
        drawable.background?.let { draw(it, RES / 4) }
        drawable.foreground?.let { draw(it, RES / 4) }
    } else {
        if (!layer) canvas.drawColor(Color.WHITE)
        draw(drawable, if (layer) RES / 4 else -8)
    }
    return out
}

// Compare each pixel with the border colour. Use chroma too, e.g. for red glyphs on white.
private fun silhouette(bitmap: Bitmap): Bitmap {
    val pixels = IntArray(RES * RES)
    bitmap.getPixels(pixels, 0, RES, 0, 0, RES, RES)
    val edge =
        (0 until RES step 8).flatMap {
            listOf(pixels[it], pixels[RES * (RES - 1) + it], pixels[it * RES])
        }
    fun channel(c: Int, shift: Int) = (c ushr shift) and 255
    val base =
        listOf(16, 8, 0).map { shift -> edge.map { channel(it, shift) }.sorted()[edge.size / 2] }
    for (i in pixels.indices) {
        val c = pixels[i]
        val delta =
            maxOf(
                abs(channel(c, 16) - base[0]),
                abs(channel(c, 8) - base[1]),
                abs(channel(c, 0) - base[2]),
            )
        pixels[i] = Color.argb(((delta - 9) * 1.65f).roundToInt().coerceIn(0, 255), 255, 255, 255)
    }
    return Bitmap.createBitmap(pixels, RES, RES, Bitmap.Config.ARGB_8888)
}

fun List<Entry>.favorites(): List<String> {
    val candidates = filter { it.personal }.toMutableList()
    val ordered = mutableListOf<String>()
    for (art in Emblem.entries) {
        val pick =
            art.packages.firstNotNullOfOrNull { pkg -> candidates.find { it.pkg == pkg } }
                ?: if (art == Emblem.Music) candidates.find { it.pkg == "com.spotify.music" }
                else null
        if (pick != null) {
            candidates.remove(pick)
            ordered += pick.key
        }
    }
    return ordered
}
