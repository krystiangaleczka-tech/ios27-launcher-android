package pl.hibanax.luma

import android.Manifest
import android.app.ActivityOptions
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.app.WallpaperManager
import android.app.role.RoleManager
import android.appwidget.*
import android.content.*
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.*
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*

enum class Screen {
    Settings,
    Editor,
    Pages,
    Look,
    Glass,
    Wallpapers,
    PickColor,
    Folder,
    Menu,
    Search,
    Category,
    LibraryList,
    Gallery,
    Tools,
    ToolDetails,
    ToolGallery,
    Profiles,
    EditProfile,
    Alerts,
    Sources,
    Island,
    ConfirmImport,
    Icons,
    PickIcon,
    Stack,
    WidgetSize,
    Timer,
    Remove,
    IslandFit,
    Arrange,
}

data class Layer(
    val screen: Screen,
    val key: String = "",
    val extra: String = "",
    val at: Offset = Offset.Zero,
)

class HomeActivity : ComponentActivity() {
    val prefs by lazy { getSharedPreferences("private", MODE_PRIVATE) }
    val catalog by lazy { Catalog(this) }
    var widgetRevision by mutableIntStateOf(0)
        private set

    val host: AppWidgetHost by lazy {
        object : AppWidgetHost(this, 2701) {
            override fun onAppWidgetRemoved(appWidgetId: Int) {
                if (isDestroyed) return
                widgetRevision++
                if (pendingWidget?.widgetId == appWidgetId) finishWidget(false)
                // Keep the footprint, provider name and page for one-tap recovery.
                save(state.detachWidget(appWidgetId))
            }

            override fun onProvidersChanged() {
                widgetRevision++
            }

            override fun onProviderChanged(appWidgetId: Int, info: AppWidgetProviderInfo) {
                super.onProviderChanged(appWidgetId, info)
                widgetRevision++
            }
        }
    }
    val widgets by lazy { AppWidgetManager.getInstance(this) }
    val device by lazy { Device(this) }
    private val store by lazy { LayoutStore(filesDir) }
    private val roles by lazy { getSystemService(RoleManager::class.java) }
    private var reload: Job? = null
    var state by mutableStateOf(Layout())
        private set

    var entries by mutableStateOf<Map<String, Entry>>(emptyMap())
        private set

    var loading by mutableStateOf(true)
    var time by mutableLongStateOf(System.currentTimeMillis())
    var isHome by mutableStateOf(false)
    var welcome by mutableStateOf(false)
    var rescue by mutableStateOf(false)
    var editing by mutableStateOf(false)
    var toolGroup by mutableIntStateOf(0)
    var navigation by mutableIntStateOf(0)
    var appearance by mutableStateOf<Look?>(null)
    var pairDraft by mutableStateOf<Pairing?>(null)
    var pendingImport by mutableStateOf<Layout?>(null)
    var importing by mutableStateOf(false)
        private set

    /** Manual fit of the island to the camera hole, kept on this phone only. */
    var islandFit by mutableStateOf(IslandFit())
        private set

    var islandDraft by mutableStateOf<IslandFit?>(null)
    val island
        get() = islandDraft ?: islandFit

    fun saveIslandFit(fit: IslandFit) {
        islandFit = fit
        prefs.edit {
            putFloat("islandDy", fit.dy)
            putFloat("islandDh", fit.dh)
            putFloat("islandDw", fit.dw)
        }
    }

    /** Off by default: the home screen stays in portrait unless enabled in Luma settings. */
    var landscape by mutableStateOf(false)
        private set

    fun allowLandscape(on: Boolean) {
        landscape = on
        prefs.edit { putBoolean("landscape", on) }
        requestedOrientation =
            if (on) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER
            else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    val stack = mutableStateListOf<Layer>()
    val layer
        get() = stack.lastOrNull()

    val look
        get() = if (rescue) Look(still = true, solid = true) else appearance ?: state.profile.look

    fun open(screen: Screen, key: String = "", extra: String = "", at: Offset = Offset.Zero) {
        if (screen == Screen.Look || screen == Screen.Glass) appearance = state.profile.look
        if (screen == Screen.Tools) toolGroup = 0
        if (screen == Screen.IslandFit) islandDraft = islandFit
        if (screen == Screen.Wallpapers) {
            pairDraft = state.profile.pairing
            wallpaperResults = emptyMap()
        }
        stack.add(Layer(screen, key, extra, at))
    }

    fun back() {
        if (importing) return
        when (layer?.screen) {
            Screen.Look,
            Screen.Glass -> appearance = null
            Screen.Wallpapers -> pairDraft = null
            Screen.IslandFit -> islandDraft = null
            Screen.ConfirmImport -> pendingImport = null
            null -> {
                editing = false
                return
            }
            else -> Unit
        }
        stack.removeAt(stack.lastIndex)
    }

    fun desktop() {
        stack.clear()
        appearance = null
        pendingImport = null
        pairDraft = null
        islandDraft = null
        editing = false
        navigation++
    }

    fun save(next: Layout, fromBackup: Boolean = false) {
        if (importing || next == state && !fromBackup) return
        if (runCatching { next.verified() }.isFailure) {
            message("Nie można zastosować tego układu")
            return
        }
        val former = state
        val keep = next.tiles.mapNotNull { it.widgetId }.toSet()
        val released = former.tiles.mapNotNull { it.widgetId }.filterNot { it in keep }
        fun display() {
            state = next
            if (former.profile.pairing != next.profile.pairing) wallpaperResults = emptyMap()
            if (fromBackup || former.active != next.active) desktop()
            if (former.timer != next.timer || former.pausedMillis != next.pausedMillis)
                Live.timer(next.timer, next.pausedMillis > 0)
        }
        // Keep the existing desktop and provider IDs intact until an imported file is durable.
        importing = fromBackup
        store.save(
            next,
            replaceCorrupt = fromBackup,
            onSaved = {
                released.forEach(::freeWidget)
                if (fromBackup)
                    runOnUiThread {
                        if (!isDestroyed) {
                            importing = false
                            display()
                        }
                    }
            },
        ) {
            runOnUiThread {
                if (!isDestroyed) {
                    if (fromBackup) importing = false
                    message(
                        if (fromBackup) "Import nie powiódł się. Układ pozostaje bez zmian."
                        else "Zapis nie powiódł się. Zachowano poprzednią kopię."
                    )
                }
            }
        }
        if (!fromBackup) display()
    }

    fun message(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        rescue = savedInstanceState == null && prefs.getBoolean("starting", false)
        prefs.edit { putBoolean("starting", true) }
        islandFit =
            IslandFit(
                prefs.getFloat("islandDy", 0f),
                prefs.getFloat("islandDh", 0f),
                prefs.getFloat("islandDw", 0f),
            )
        allowLandscape(prefs.getBoolean("landscape", false))
        state = store.load()
        rescue = rescue || store.recovered
        isHome = roles.isRoleHeld(RoleManager.ROLE_HOME)
        welcome = !isHome && !prefs.getBoolean("seen", false)
        pendingWidget =
            savedInstanceState?.getString("pending")?.let { json.decodeFromString<Tile>(it) }
        pendingOriginal =
            savedInstanceState?.getString("pendingOriginal")?.let {
                json.decodeFromString<Tile>(it)
            }
        photoTarget = savedInstanceState?.getString("photo")
        pairDraft =
            savedInstanceState?.getString("pair")?.let { json.decodeFromString<Pairing>(it) }
        if (pairDraft != null) stack.add(Layer(Screen.Wallpapers))
        val keep = state.tiles.mapNotNull { it.widgetId } + pendingWidget?.widgetId
        if (!rescue)
            runCatching { host.appWidgetIds.filterNot { it in keep }.forEach { freeWidget(it) } }
        Live.timer(state.timer, state.pausedMillis > 0)
        catalog.launcher.registerCallback(changes)
        ContextCompat.registerReceiver(
            this,
            profiles,
            IntentFilter().apply {
                addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
                addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
                addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
                addAction(Intent.ACTION_MANAGED_PROFILE_UNLOCKED)
                addAction(Intent.ACTION_USER_UNLOCKED)
                addAction(Intent.ACTION_TIME_CHANGED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        if (intent.action == ACTION_TIMER && !welcome) open(Screen.Timer)
        setContent { Launcher() }
        window.decorView.postDelayed(
            {
                if (!isDestroyed) prefs.edit { putBoolean("starting", false) }
            },
            1200,
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingWidget?.let { outState.putString("pending", json.encodeToString(it)) }
        pendingOriginal?.let { outState.putString("pendingOriginal", json.encodeToString(it)) }
        outState.putString("photo", photoTarget)
        pairDraft?.let { outState.putString("pair", json.encodeToString(it)) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        desktop()
        if (intent.action == ACTION_TIMER) open(Screen.Timer)
    }

    override fun onStart() {
        super.onStart()
        Live.foreground(this, true)
        if (!rescue) runCatching { host.startListening() }
        device.start()
    }

    override fun onResume() {
        super.onResume()
        refreshRole()
        widgetRevision++
        refresh()
        tick()
        device.refresh()
        Live.refresh(this)
    }

    override fun onStop() {
        if (!rescue) runCatching { host.stopListening() }
        device.stop()
        Live.foreground(this, false)
        super.onStop()
    }

    override fun onDestroy() {
        reload?.cancel()
        unregisterReceiver(profiles)
        catalog.launcher.unregisterCallback(changes)
        super.onDestroy()
    }

    fun tick(audio: Boolean = true) {
        time = System.currentTimeMillis()
        if (state.until in 1..time || state.timer in 1..time) save(state.expire(time))
        // Asking the audio service each second is only worth it with the volume on screen.
        if (audio) device.readAudio()
    }

    fun refreshRole() {
        isHome = roles.isRoleHeld(RoleManager.ROLE_HOME)
        if (isHome) preview()
        if (!isHome && prefs.getBoolean("overlay", false))
            prefs.edit { putBoolean("overlay", false) }
    }

    fun preview() {
        welcome = false
        prefs.edit { putBoolean("seen", true) }
    }

    private val askHome =
        registerForActivityResult(StartActivityForResult()) {
            refreshRole()
            preview()
            if (!isHome) message("Pozostajesz w podglądzie")
        }

    fun requestHome() {
        preview()
        if (!isHome && roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
            runCatching { askHome.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME)) }
                .onFailure { launch(Intent(Settings.ACTION_HOME_SETTINGS)) }
        } else launch(Intent(Settings.ACTION_HOME_SETTINGS))
    }

    private val profiles =
        object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_TIME_CHANGED) tick() else refresh(true)
            }
        }
    private val changes =
        object : LauncherApps.Callback() {
            override fun onPackageAdded(pkg: String, user: UserHandle) = refresh(true)

            override fun onPackageRemoved(pkg: String, user: UserHandle) = refresh(true)

            override fun onPackageChanged(pkg: String, user: UserHandle) = refresh(true)

            override fun onPackagesAvailable(
                pkgs: Array<String>,
                user: UserHandle,
                replacing: Boolean,
            ) = refresh(true)

            override fun onPackagesSuspended(pkgs: Array<String>, user: UserHandle) = refresh(true)

            override fun onPackagesUnsuspended(pkgs: Array<String>, user: UserHandle) =
                refresh(true)

            override fun onPackagesUnavailable(
                pkgs: Array<String>,
                user: UserHandle,
                replacing: Boolean,
            ) = refresh(true)

            override fun onShortcutsChanged(
                pkg: String,
                shortcuts: MutableList<android.content.pm.ShortcutInfo>,
                user: UserHandle,
            ) = refresh()
        }

    private fun available(apps: Map<String, Entry>): Map<String, Entry> {
        val usable = apps.values.map { it.info.user }.distinct().filter(catalog::usable).toSet()
        return apps.filterValues { it.info.user in usable }
    }

    fun refresh(invalidate: Boolean = false) {
        reload?.cancel()
        if (invalidate) {
            loading = true
            entries = emptyMap()
        } else entries = available(entries)
        reload = lifecycleScope.launch {
            val reuse = entries
            val result = withContext(Dispatchers.IO) { runCatching { catalog.load(reuse) } }
            result
                .onSuccess { map ->
                    entries = available(map)
                    val personal = entries.values.filter { it.personal }
                    save(state.reconcile(ranked(personal, newest = true), personal.favorites()))
                }
                .onFailure { message("Lista aplikacji jest niedostępna") }
            loading = false
        }
    }

    /** Time each app was in front over the last 30 days, or null without usage access. */
    fun usage(): Map<String, Long>? {
        val ops = getSystemService(AppOpsManager::class.java) ?: return null
        val mode =
            runCatching {
                    ops.unsafeCheckOpNoThrow(
                        AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(),
                        packageName,
                    )
                }
                .getOrDefault(AppOpsManager.MODE_ERRORED)
        val allowed =
            if (mode == AppOpsManager.MODE_DEFAULT)
                checkSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) ==
                    PackageManager.PERMISSION_GRANTED
            else mode == AppOpsManager.MODE_ALLOWED
        if (!allowed) return null
        val stats = getSystemService(UsageStatsManager::class.java) ?: return null
        val now = System.currentTimeMillis()
        return runCatching {
                stats.queryAndAggregateUsageStats(now - 30L * 24 * 60 * 60 * 1000, now).mapValues {
                    it.value.totalTimeInForeground
                }
            }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
    }

    /**
     * App keys in home screen order: most used first when usage access is on, otherwise (or with
     * [newest] and no usage data) the latest installs first, then by name.
     */
    fun ranked(list: List<Entry>, newest: Boolean = false): List<String> {
        val used = usage()
        val byName = list.sortedBy { it.title.indexKey() }
        return when {
            used != null -> byName.sortedByDescending { used[it.pkg] ?: 0L }
            newest ->
                byName.sortedByDescending {
                    runCatching { it.info.firstInstallTime }.getOrDefault(0L)
                }
            else -> byName
        }.map { it.key }
    }

    fun arrange(by: Int) {
        val personal = entries.values.filter { it.personal }
        val order =
            when (by) {
                0 -> ranked(personal)
                1 ->
                    personal
                        .sortedByDescending {
                            runCatching { it.info.firstInstallTime }.getOrDefault(0L)
                        }
                        .map { it.key }
                else -> personal.sortedBy { it.title.indexKey() }.map { it.key }
            }
        save(state.arrange(order))
        desktop()
        message("Ułożono ${order.size} aplikacji na ${state.visible.size} stronach")
    }

    fun launch(intent: Intent, fallback: String? = null) {
        runCatching { startActivity(intent) }
            .onFailure {
                if (fallback != null) launch(Intent(fallback))
                else message("Funkcja niedostępna na tym urządzeniu")
            }
    }

    fun launchApp(key: String, bounds: Rect? = null, shortcut: String? = null) {
        val app = entries[key] ?: return message("Aplikacja lub profil są niedostępne")
        if (!catalog.usable(app.info.user)) {
            refresh(true)
            return
        }
        val options =
            if (look.still || bounds == null) null
            else
                ActivityOptions.makeScaleUpAnimation(
                        window.decorView,
                        bounds.left,
                        bounds.top,
                        bounds.width(),
                        bounds.height(),
                    )
                    .toBundle()
        runCatching {
            if (shortcut == null)
                catalog.launcher.startMainActivity(
                    app.info.componentName,
                    app.info.user,
                    bounds,
                    options,
                )
            else catalog.launcher.startShortcut(app.pkg, shortcut, bounds, options, app.info.user)
        }
            .onSuccess {
                if (app.personal)
                    save(state.copy(recent = (listOf(key) + state.recent).distinct().take(16)))
                desktop()
            }
            .onFailure {
                message("Nie udało się otworzyć aplikacji")
                refresh(true)
            }
    }

    val askCamera =
        registerForActivityResult(RequestPermission()) {
            if (it) device.toggleTorch()
            else if (layer?.screen != Screen.ToolDetails || layer?.key != Tool.Flash.name)
                open(Screen.ToolDetails, Tool.Flash.name)
        }

    fun flashlight() {
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
            device.toggleTorch()
        else askCamera.launch(Manifest.permission.CAMERA)
    }

    private var photoTarget: String? = null
    private val picker =
        registerForActivityResult(PickVisualMedia()) { uri ->
            val target = photoTarget
            photoTarget = null
            if (uri != null && target != null)
                lifecycleScope.launch {
                    val result =
                        withContext(Dispatchers.IO) {
                            runCatching { Pictures.import(this@HomeActivity, uri) }
                        }
                    result
                        .onSuccess { hash ->
                            when (target) {
                                "home" -> pairDraft = pairDraft?.copy(home = Paper(hash))
                                "lock" -> pairDraft = pairDraft?.copy(lock = Paper(hash))
                                else ->
                                    state.tiles
                                        .find { it.id == target }
                                        ?.let { save(state.replace(it.copy(photo = hash))) }
                            }
                        }
                        .onFailure { message("Nie można wczytać zdjęcia. Wybierz inny plik.") }
                }
        }

    fun pick(target: String) {
        photoTarget = target
        picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
    }

    internal var wallpaperBusy by mutableStateOf(false)
        private set

    internal var wallpaperResults by mutableStateOf<Map<Int, WallpaperResult>>(emptyMap())
        private set

    fun applyWallpaper(targets: List<Int>) {
        val pair = state.profile.pairing
        if (wallpaperBusy || pairDraft != pair || layer?.screen != Screen.Wallpapers) return
        val rect = windowManager.currentWindowMetrics.bounds
        val requested =
            targets.distinct().filter {
                it == WallpaperManager.FLAG_SYSTEM || it == WallpaperManager.FLAG_LOCK
            }
        if (requested.isEmpty()) return
        wallpaperBusy = true
        lifecycleScope.launch {
            try {
                for (flag in requested) {
                    val p = if (flag == WallpaperManager.FLAG_LOCK) pair.lock else pair.home
                    val result =
                        withContext(Dispatchers.IO) {
                            writeWallpaper(p, flag, rect.width(), rect.height())
                        }
                    if (pairDraft == pair) wallpaperResults = wallpaperResults + (flag to result)
                }
                if (pairDraft != pair) message("Zakończono próbę ustawienia tapety")
            } finally {
                wallpaperBusy = false
            }
        }
    }

    val exportLayout =
        registerForActivityResult(CreateDocument("application/json")) { uri ->
            if (uri != null) {
                val snapshot = state.portable()
                lifecycleScope.launch {
                    val ok =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                requireNotNull(contentResolver.openOutputStream(uri, "wt")).use {
                                    it.write(json.encodeToString(snapshot).encodeToByteArray())
                                }
                            }
                                .isSuccess
                        }
                    message(if (ok) "Zapisano układ" else "Nie udało się zapisać kopii")
                }
            }
        }
    val importLayout =
        registerForActivityResult(OpenDocument()) { uri ->
            if (uri != null)
                lifecycleScope.launch {
                    val result =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                val data =
                                    requireNotNull(contentResolver.openInputStream(uri)).use {
                                        stream ->
                                        val buffer = ByteArray(MAX_LAYOUT + 1)
                                        var size = 0
                                        while (size < buffer.size) {
                                            val n = stream.read(buffer, size, buffer.size - size)
                                            if (n <= 0) break
                                            size += n
                                        }
                                        buffer.copyOf(size)
                                    }
                                decodeLayout(data, external = true)
                            }
                        }
                    result
                        .onSuccess {
                            pendingImport = it
                            open(Screen.ConfirmImport)
                        }
                        .onFailure {
                            message("Nieprawidłowa kopia. Bieżący układ pozostaje bez zmian.")
                        }
                }
        }

    fun freeWidget(widget: Int) {
        runCatching { host.deleteAppWidgetId(widget) }
    }

    private var pendingWidget: Tile? = null
    private var pendingOriginal: Tile? = null

    fun boundProvider(tile: Tile): AppWidgetProviderInfo? {
        val widget = tile.widgetId ?: return null
        return runCatching {
            widgets.getAppWidgetInfo(widget)?.takeIf {
                it.profile == android.os.Process.myUserHandle() &&
                    it.provider.flattenToString() == tile.provider
            }
        }
            .getOrNull()
    }

    private fun finishWidget(success: Boolean) {
        val tile = pendingWidget ?: return
        val widget = tile.widgetId ?: return
        val original = pendingOriginal
        pendingWidget = null
        pendingOriginal = null
        if (
            !success ||
                boundProvider(tile) == null ||
                original != state.tiles.find { it.id == tile.id } ||
                (tile.page != TODAY && tile.page !in state.pages)
        ) {
            freeWidget(widget)
            message("Nie dodano widżetu")
            return
        }
        val next =
            if (original != null && state.free(tile)) state.replace(tile)
            else state.insert(tile, tile.page)
        save(next)
        if (state.tiles.none { it.widgetId == widget }) freeWidget(widget) else afterAdding(tile.id)
    }

    private fun validResult(result: androidx.activity.result.ActivityResult): Boolean {
        val expected = pendingWidget?.widgetId ?: return false
        if (result.resultCode != RESULT_OK) return false
        // Some providers omit the result extra. Never trust a substituted identifier.
        return runCatching {
                (result.data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, expected)
                    ?: expected) == expected
            }
            .getOrDefault(false)
    }

    private val bindResult =
        registerForActivityResult(StartActivityForResult()) {
            if (validResult(it)) configureWidget() else finishWidget(false)
        }
    private val configResult =
        registerForActivityResult(StartActivityForResult()) {
            finishWidget(validResult(it))
        }

    private fun configureWidget() {
        val tile = pendingWidget ?: return
        val info = boundProvider(tile) ?: return finishWidget(false)
        val configure = info.configure ?: return finishWidget(true)
        runCatching {
            configResult.launch(
                Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                    .setComponent(configure)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, requireNotNull(tile.widgetId))
            )
        }
            .onFailure { finishWidget(false) }
    }

    fun bind(tile: Tile, info: AppWidgetProviderInfo) {
        if (pendingWidget != null) return message("Dokończ poprzednie dodawanie widżetu")
        if (store.unreadable) return message("Najpierw przywróć układ z kopii")
        runCatching {
            require(tile.host && info.profile == android.os.Process.myUserHandle())
            val component = info.provider.flattenToString()
            val widget = host.allocateAppWidgetId()
            check(widget > 0 && state.tiles.none { it.widgetId == widget })
            pendingWidget = tile.copy(widgetId = widget, provider = component)
            pendingOriginal = state.tiles.find { it.id == tile.id }
            if (widgets.bindAppWidgetIdIfAllowed(widget, info.provider)) configureWidget()
            else
                bindResult.launch(
                    Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                )
        }
            .onFailure {
                if (pendingWidget != null) finishWidget(false)
                else message("Nie można połączyć widżetu")
            }
    }

    fun afterAdding(tileId: String) {
        val dest = state.tiles.find { it.id == tileId }?.page ?: return
        if (dest == TODAY) {
            stack.clear()
        } else {
            save(state.select(dest))
            desktop()
        }
    }

    companion object {
        const val ACTION_TIMER = "pl.hibanax.luma.TIMER"
    }
}
