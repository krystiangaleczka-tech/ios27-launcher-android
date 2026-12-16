package pl.hibanax.luma

import android.Manifest
import android.app.ActivityOptions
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
    val host by lazy { AppWidgetHost(this, 2701) }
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
    val stack = mutableStateListOf<Layer>()
    val layer
        get() = stack.lastOrNull()

    val look
        get() = if (rescue) Look(still = true, solid = true) else appearance ?: state.profile.look

    fun open(screen: Screen, key: String = "", extra: String = "", at: Offset = Offset.Zero) {
        if (screen == Screen.Look || screen == Screen.Glass) appearance = state.profile.look
        if (screen == Screen.Tools) toolGroup = 0
        if (screen == Screen.Wallpapers) pairDraft = state.profile.pairing
        stack.add(Layer(screen, key, extra, at))
    }

    fun back() {
        when (layer?.screen) {
            Screen.Look,
            Screen.Glass -> appearance = null
            Screen.Wallpapers -> pairDraft = null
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
        editing = false
        navigation++
    }

    fun save(next: Layout, importing: Boolean = false) {
        if (next == state && !importing) return
        if (runCatching { next.verified() }.isFailure) {
            message("Nie można zastosować tego układu")
            return
        }
        val former = state
        state = next
        store.save(next, importing) {
            runOnUiThread { message("Zapis nie powiódł się. Zachowano poprzednią kopię.") }
        }
        if (former.active != next.active) desktop()
        if (former.timer != next.timer) Live.timer(next.timer)
        val keep = next.tiles.mapNotNull { it.widgetId }.toSet()
        former.tiles.mapNotNull { it.widgetId }.filterNot { it in keep }.forEach { freeWidget(it) }
    }

    fun message(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        rescue = savedInstanceState == null && prefs.getBoolean("starting", false)
        prefs.edit().putBoolean("starting", true).apply()
        state = store.load()
        rescue = rescue || store.recovered
        isHome = roles.isRoleHeld(RoleManager.ROLE_HOME)
        welcome = !isHome && !prefs.getBoolean("seen", false)
        pendingWidget =
            savedInstanceState?.getString("pending")?.let { json.decodeFromString<Tile>(it) }
        photoTarget = savedInstanceState?.getString("photo")
        pairDraft =
            savedInstanceState?.getString("pair")?.let { json.decodeFromString<Pairing>(it) }
        if (pairDraft != null) stack.add(Layer(Screen.Wallpapers))
        val keep = state.tiles.mapNotNull { it.widgetId } + pendingWidget?.widgetId
        if (!rescue)
            runCatching { host.appWidgetIds.filterNot { it in keep }.forEach { freeWidget(it) } }
        Live.timer(state.timer)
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
                if (!isDestroyed) prefs.edit().putBoolean("starting", false).apply()
            },
            1200,
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingWidget?.let { outState.putString("pending", json.encodeToString(it)) }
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

    fun tick() {
        time = System.currentTimeMillis()
        if (state.until in 1..time || state.timer in 1..time) save(state.expire(time))
        device.readAudio()
    }

    fun refreshRole() {
        isHome = roles.isRoleHeld(RoleManager.ROLE_HOME)
        if (isHome) preview()
        if (!isHome && prefs.getBoolean("overlay", false))
            prefs.edit().putBoolean("overlay", false).apply()
    }

    fun preview() {
        welcome = false
        prefs.edit().putBoolean("seen", true).apply()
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
            override fun onPackageAdded(pkg: String, user: UserHandle) = refresh()

            override fun onPackageRemoved(pkg: String, user: UserHandle) = refresh(true)

            override fun onPackageChanged(pkg: String, user: UserHandle) = refresh(true)

            override fun onPackagesAvailable(
                pkgs: Array<String>,
                user: UserHandle,
                replacing: Boolean,
            ) = refresh()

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

    fun refresh(invalidate: Boolean = false) {
        reload?.cancel()
        if (invalidate) {
            loading = true
            entries = emptyMap()
        } else entries = entries.filterValues { it.personal || catalog.usable(it.info.user) }
        reload = lifecycleScope.launch {
            val reuse = entries
            val result = withContext(Dispatchers.IO) { runCatching { catalog.load(reuse) } }
            result
                .onSuccess { map ->
                    entries = map.filterValues { it.personal || catalog.usable(it.info.user) }
                    val personal = entries.values.filter { it.personal }
                    save(state.reconcile(personal.map { it.key }, personal.favorites()))
                }
                .onFailure { message("Lista aplikacji jest niedostępna") }
            loading = false
        }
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
            if (it) device.toggleTorch() else message("Latarka wymaga dostępu do aparatu")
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

    fun applyWallpaper(targets: List<Int>) {
        val pair = state.profile.pairing
        val rect = windowManager.currentWindowMetrics.bounds
        lifecycleScope.launch {
            val result =
                withContext(Dispatchers.IO) {
                    val manager = getSystemService(WallpaperManager::class.java)
                    targets.joinToString("\n") { flag ->
                        val lock = flag == WallpaperManager.FLAG_LOCK
                        val saved = runCatching {
                            val image =
                                Pictures.render(
                                    this@HomeActivity,
                                    if (lock) pair.lock else pair.home,
                                    rect.width(),
                                    rect.height(),
                                )
                            manager.setBitmap(image.image, null, false, flag) > 0
                        }
                            .getOrDefault(false)
                        (if (lock) "Blokada" else "Ekran główny") +
                            if (saved) " — zapisano" else " — błąd zapisu"
                    }
                }
            message(result)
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

    private fun finishWidget(success: Boolean) {
        val tile = pendingWidget ?: return
        val widget = tile.widgetId ?: return
        pendingWidget = null
        val info = widgets.getAppWidgetInfo(widget)
        if (
            !success ||
                info?.provider?.flattenToString() != tile.provider ||
                info.profile != android.os.Process.myUserHandle()
        ) {
            freeWidget(widget)
            message("Nie dodano widżetu")
            return
        }
        val destination = tile.page.takeIf { it == TODAY || it in state.pages } ?: state.current
        val next =
            if (state.tiles.any { it.id == tile.id } && state.free(tile)) state.replace(tile)
            else state.insert(tile, destination)
        save(next)
        if (state.tiles.none { it.widgetId == widget }) freeWidget(widget) else afterAdding(tile.id)
    }

    private val bindResult =
        registerForActivityResult(StartActivityForResult()) {
            if (it.resultCode == RESULT_OK) configureWidget() else finishWidget(false)
        }
    private val configResult =
        registerForActivityResult(StartActivityForResult()) {
            finishWidget(it.resultCode == RESULT_OK)
        }

    private fun configureWidget() {
        val widget = pendingWidget?.widgetId ?: return
        val info = widgets.getAppWidgetInfo(widget) ?: return finishWidget(false)
        val configure = info.configure ?: return finishWidget(true)
        runCatching {
            configResult.launch(
                Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                    .setComponent(configure)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
            )
        }
            .onFailure { finishWidget(false) }
    }

    fun bind(tile: Tile, info: AppWidgetProviderInfo) {
        if (pendingWidget != null || info.profile != android.os.Process.myUserHandle()) return
        runCatching {
            val widget = host.allocateAppWidgetId()
            pendingWidget = tile.copy(widgetId = widget, provider = info.provider.flattenToString())
            if (widgets.bindAppWidgetIdIfAllowed(widget, info.provider)) configureWidget()
            else
                bindResult.launch(
                    Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                )
        }
            .onFailure { finishWidget(false) }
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
