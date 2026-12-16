package pl.hibanax.luma

import android.content.Context
import android.content.pm.*
import android.graphics.Bitmap
import android.os.Process
import android.os.UserHandle
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], qualifiers = "pl-rPL-w412dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeTest {
    @get:Rule val ui = createAndroidComposeRule<HomeActivity>()
    private val home
        get() = ui.activity

    private fun capture(name: String) {
        ui.waitForIdle()
        ui.mainClock.advanceTimeBy(300)
        val output = File("build/screenshots/$name.png")
        output.parentFile!!.mkdirs()
        val bitmap = ui.runOnIdle {
            val view = home.window.decorView
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(android.graphics.Canvas(it))
            }
        }
        output.outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    private fun seed() {
        // Construct the framework records used by LauncherApps on the pinned Robolectric SDK.
        val record = Class.forName("android.content.pm.LauncherActivityInfoInternal")
        val info =
            record.getDeclaredConstructor(
                ActivityInfo::class.java,
                Class.forName("android.content.pm.IncrementalStatesInfo"),
                UserHandle::class.java,
                Boolean::class.javaPrimitiveType,
            )
        val ctor =
            LauncherActivityInfo::class
                .java
                .getDeclaredConstructor(Context::class.java, record)
                .also { it.isAccessible = true }
        val user = Process.myUserHandle()
        val system = shadowOf(home.catalog.launcher)
        val icons =
            listOf(
                android.R.drawable.ic_menu_call,
                android.R.drawable.ic_menu_compass,
                android.R.drawable.ic_dialog_email,
                android.R.drawable.ic_media_play,
                android.R.drawable.ic_menu_camera,
                android.R.drawable.ic_menu_gallery,
                android.R.drawable.ic_menu_my_calendar,
                android.R.drawable.ic_menu_mylocation,
            )
        val fixtures =
            Emblem.entries.map { it.label to it.packages.first() } +
                listOf("Łódź" to "demo.boat", "Radio" to "demo.radio")
        fixtures.forEachIndexed { n, (label, pkg) ->
            val activity =
                ActivityInfo().apply {
                    packageName = pkg
                    name = "${packageName}.Activity"
                    applicationInfo =
                        ApplicationInfo().also {
                            it.packageName = packageName
                            it.category = n % 8
                        }
                    nonLocalizedLabel = label
                    icon = icons[n % icons.size]
                }
            shadowOf(home.packageManager)
                .addDrawableResolution(
                    activity.packageName,
                    activity.icon,
                    SampleIcons.make(n, home.resources),
                )
            system.addActivity(
                user,
                ctor.newInstance(home, info.newInstance(activity, null, user, false)),
            )
        }
        val launcher = home.catalog.launcher
        val userManager = home.getSystemService(android.os.UserManager::class.java)
        shadowOf(userManager).setUserUnlocked(true)
        assertEquals(fixtures.size, launcher.getActivityList(null, user).size)
        home.refresh(true)
    }

    private fun preview() {
        ui.runOnIdle { seed() }
        ui.waitUntil(10000) { !home.loading }
        ui.onNodeWithText("Otwórz podgląd").performClick()
        ui.waitForIdle()
        assertTrue("Katalog z danymi testowymi: ${home.entries.size}", home.entries.size >= 20)
    }

    @Test
    fun previewSearchAndAlerts() {
        ui.waitUntil(7500) {
            ui.onAllNodesWithTag("paper-dusk", true).fetchSemanticsNodes().isNotEmpty()
        }
        capture("start")
        preview()
        capture("home")
        assertTrue("native icons", home.entries.values.any { it.nativeSymbol })
        ui.onNodeWithText("Szukaj").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("lodz")
        ui.onNodeWithText("Łódź").assertIsDisplayed()
        ui.onNode(hasSetTextAction()).performTextReplacement("niewystepujacafraza")
        ui.onNodeWithText("Brak wyników").assertIsDisplayed()
        ui.onNodeWithContentDescription("Zamknij").performClick()
        ui.onNodeWithContentDescription("Powiadomienia").performClick()
        ui.onNodeWithText("Pomiń").performClick()
        ui.onNodeWithText("Szukaj").assertIsDisplayed()
    }

    @Test
    fun stylePreviewCancelAndRestart() {
        preview()
        val before = home.state
        ui.onNodeWithContentDescription("Ustawienia Luma").performClick()
        ui.onNodeWithText("Dostosuj ikony").performScrollTo().performClick()
        ui.onNodeWithText("Duże bez etykiet").performClick()
        ui.onNodeWithText("Barwione").performClick()
        capture("appearance")
        ui.onNodeWithContentDescription("Zamknij").performClick()
        ui.runOnIdle { assertEquals(before, home.state) }
        ui.onNodeWithText("Dostosuj ikony").performScrollTo().performClick()
        ui.onNodeWithText("Barwione").performClick()
        ui.onNodeWithText("Duże bez etykiet").performClick()
        ui.onNodeWithContentDescription("Zapisz").performClick()
        ui.runOnIdle {
            assertTrue(home.state.profile.look.large)
            assertEquals(Style.Tint, home.state.profile.look.style)
            assertEquals(before.tiles, home.state.tiles)
            assertEquals(home.state, LayoutStore(home.filesDir).load())
        }
        capture("large")
        ui.onNodeWithContentDescription("Telefon").assertExists()
    }

    @Test
    fun pagesLibraryAndControlPanel() {
        preview()
        ui.onRoot().performTouchInput { swipeLeft() }
        ui.waitForIdle()
        ui.onRoot().performTouchInput { swipeLeft() }
        ui.waitForIdle()
        ui.onNodeWithText("Biblioteka aplikacji").assertIsDisplayed()
        capture("library")
        ui.onRoot().performTouchInput { swipeRight() }
        ui.waitForIdle()
        ui.onNodeWithContentDescription("Narzędzia").performClick()
        capture("tools")
        ui.onNodeWithText("Ustawienia Luma").performClick()
        ui.onNodeWithText("Tapety i blokada").performScrollTo().performClick()
        ui.waitUntil(5000) {
            ui.onAllNodesWithTag("lock-ready", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        capture("wallpaper")
        ui.onNodeWithText("Blokada").performClick()
        ui.onNodeWithText("Podgląd blokady").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun editAndMoveWithoutLosingShortcuts() {
        preview()
        val before = home.state
        val icons = before.tiles.filter { it.page == before.current && it.isApp }
        fun center(index: Int) =
            ui.onNodeWithContentDescription(home.entries.getValue(icons[index].apps.single()).name)
                .fetchSemanticsNode()
                .boundsInRoot
                .center
        val from = center(0)
        val to = center(1)
        ui.onRoot().performTouchInput { longClick(from) }
        ui.onNodeWithText("Edytuj ekran główny").performScrollTo().performClick()
        ui.onRoot().performTouchInput { swipe(from, to, 450) }
        ui.waitForIdle()
        ui.runOnIdle {
            assertEquals(1, home.state.tiles.count { it.folder != null })
            assertEquals(
                before.tiles.flatMap { it.apps }.sorted(),
                home.state.tiles.flatMap { it.apps }.sorted(),
            )
        }
        ui.onNodeWithContentDescription("Gotowe").performClick()
        ui.onRoot().performTouchInput { click(to) }
        ui.onNodeWithText("Folder").assertIsDisplayed()
    }

    @org.junit.After
    fun clearLiveData() {
        Live.clear()
    }

    @Test
    fun iconMatrix() {
        preview()
        val before = home.state
        val tiles =
            before.tiles.filter { it.isApp && (it.page == before.current || it.page == DOCK) }
        assertEquals(20, tiles.size)
        val providers = home.entries.values.sortedBy { it.title }
        assertEquals(26, providers.size)
        assertEquals(9, providers.count { !it.nativeSymbol })
        val report = File("build/reports/ikony-testowe.tsv")
        report.parentFile?.mkdirs()
        report.printWriter().use { out ->
            out.println("Dane testowe\tIdentyfikator pakietu\tKolor\tWarstwa monochromatyczna")
            providers.forEach { entry ->
                val pixels = IntArray(entry.symbol.width * entry.symbol.height)
                entry.symbol.getPixels(
                    pixels,
                    0,
                    entry.symbol.width,
                    0,
                    0,
                    entry.symbol.width,
                    entry.symbol.height,
                )
                assertTrue(entry.title, pixels.any { (it ushr 24) > 100 })
                assertTrue(entry.title, pixels.any { (it ushr 24) == 0 })
                out.println(
                    listOf(
                            entry.title,
                            entry.pkg,
                            home.look.emblem(entry.key, entry.pkg)?.label ?: "Z aplikacji",
                            if (entry.nativeSymbol) "Dostawca" else "Zamiennik",
                        )
                        .joinToString("\t")
                )
            }
        }
        val marked = tiles.filter { it.slot == 3 || it.slot == 9 }
        assertEquals(2, marked.size)
        ui.runOnIdle {
            Live.alerts = marked.flatMapIndexed { index, t ->
                val pkg = home.entries.getValue(t.apps.single()).pkg
                List(if (index == 0) 105 else 3) { n ->
                    Alert("$pkg-$n", pkg, pkg, 1L, null, null, null, null, true)
                }
            }
        }
        val width = ui.onRoot().fetchSemanticsNode().boundsInRoot.width
        val matcher =
            SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.TestTag)
        for (paper in papers) for (large in listOf(false, true)) for (style in Style.entries) {
            val p =
                before.profile.copy(
                    pairing = Pairing(home = Paper(paper)),
                    look = Look(large = large, style = style, tone = Tone.Dark),
                )
            ui.runOnIdle { home.save(before.update(p)) }
            ui.waitUntil(7500) {
                ui.onAllNodesWithTag("paper-" + paper, true).fetchSemanticsNodes().isNotEmpty()
            }
            val tagged =
                ui.onAllNodes(matcher, true).fetchSemanticsNodes().associateBy {
                    it.config[androidx.compose.ui.semantics.SemanticsProperties.TestTag]
                }
            val icons = tiles.map { t ->
                assertEquals(!large && t.page != DOCK, tagged.containsKey("label-" + t.id))
                tagged.getValue("icon-" + t.id).boundsInRoot
            }
            icons.forEachIndexed { index, rect ->
                assertEquals(if (large) .191f else .164f, rect.width / width, .003f)
                assertFalse(icons.drop(index + 1).any { it.overlaps(rect) })
            }
            for (t in marked) {
                val badge = tagged.getValue("badge-" + t.apps.single()).boundsInRoot
                val index = tiles.indexOf(t)
                val rect = icons[index]
                assertTrue(badge.center.x > rect.center.x && badge.center.y < rect.center.y)
                assertTrue(badge.right <= width && badge.top >= 0)
                assertTrue(badge.overlaps(rect))
                assertFalse(icons.filterIndexed { i, _ -> i != index }.any { it.overlaps(badge) })
            }
            assertEquals(
                if (style == Style.Normal) 20 else 0,
                tagged.keys.count { it.startsWith("emblem-") },
            )
            val described =
                ui.onAllNodes(
                        SemanticsMatcher.keyIsDefined(
                            androidx.compose.ui.semantics.SemanticsProperties.ContentDescription
                        )
                    )
                    .fetchSemanticsNodes()
                    .flatMap {
                        it.config[
                                androidx.compose.ui.semantics.SemanticsProperties
                                    .ContentDescription]
                    }
                    .toSet()
            assertTrue(
                tiles.map { home.entries.getValue(it.apps.single()).name }.all { it in described }
            )
            assertEquals(before.tiles, home.state.tiles)
            assertEquals(p.look, LayoutStore(home.filesDir).load().profile.look)
            capture("matrix/" + paper + "-" + style.name + "-" + if (large) "large" else "small")
        }
    }

    @Test
    fun downwardGestureHasOneTarget() {
        preview()
        fun down(x: Float, y: Float, expect: Screen) {
            ui.onRoot().performTouchInput {
                swipe(
                    androidx.compose.ui.geometry.Offset(width * x, height * y),
                    androidx.compose.ui.geometry.Offset(width * x, height * (y + .23f)),
                    320,
                )
            }
            ui.waitForIdle()
            ui.runOnIdle {
                assertEquals(listOf(expect), home.stack.map { it.screen })
                home.back()
            }
        }
        down(.22f, .054f, Screen.Alerts)
        down(.83f, .054f, Screen.Tools)
        down(.51f, .40f, Screen.Search)
    }

    @Test
    fun fullColorPickerSavesOnlyAfterConfirmation() {
        preview()
        val before = home.state
        val phone = home.entries.values.first { it.title == "Telefon" }
        fun openPicker() {
            ui.onNodeWithContentDescription("Telefon").performTouchInput { longClick() }
            ui.onNodeWithText("Wybierz ikonę").performScrollTo().performClick()
        }
        ui.onNodeWithTag("emblem-Phone", true).assertIsDisplayed()
        openPicker()
        ui.onNodeWithTag("choose-Phone").performClick()
        capture("picker")
        ui.onNodeWithTag("choose-Photos").performClick()
        ui.onNodeWithContentDescription("Zamknij").performClick()
        ui.onNodeWithContentDescription("Zamknij").performClick()
        ui.runOnIdle { assertEquals(before, home.state) }
        openPicker()
        ui.onNodeWithTag("choose-Recorder").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Zapisz").performClick()
        ui.runOnIdle {
            assertEquals(Emblem.Recorder, home.look.emblem(phone.key, phone.pkg))
            assertEquals(before.tiles, home.state.tiles)
            assertEquals(home.state, LayoutStore(home.filesDir).load())
        }
        ui.onNodeWithTag("emblem-Recorder", true).assertIsDisplayed()
        openPicker()
        ui.onNodeWithText("Z aplikacji").performClick()
        ui.onNodeWithContentDescription("Zapisz").performClick()
        ui.runOnIdle { assertNull(home.look.emblem(phone.key, phone.pkg)) }
        openPicker()
        ui.onNodeWithText("Auto").performClick()
        ui.onNodeWithContentDescription("Zapisz").performClick()
        ui.runOnIdle { assertEquals(before, home.state) }
    }

    @Test
    fun liveGlassCanBeCancelledAndReloaded() {
        preview()
        val before = home.state
        ui.onNodeWithContentDescription("Ustawienia Luma").performClick()
        fun edit() = ui.onNodeWithText("Wygląd i szkło").performScrollTo().performClick()
        fun opacity(v: Float) {
            ui.onNodeWithContentDescription("Krycie szkła").performSemanticsAction(
                androidx.compose.ui.semantics.SemanticsActions.SetProgress
            ) {
                it(v)
            }
            ui.runOnIdle {
                assertEquals(v, home.look.opacity, .01f)
                assertEquals(before, home.state)
            }
        }
        edit()
        opacity(0f)
        opacity(.5f)
        opacity(1f)
        ui.onNodeWithContentDescription("Zamknij").performClick()
        ui.runOnIdle { assertEquals(before.profile.look, home.look) }
        edit()
        opacity(.72f)
        ui.onNodeWithContentDescription("Zapisz").performClick()
        ui.runOnIdle {
            val reloaded = LayoutStore(home.filesDir).load()
            assertEquals(.72f, reloaded.profile.look.opacity, .01f)
            assertEquals(before.tiles, reloaded.tiles)
        }
        ui.activityRule.scenario.recreate()
        ui.waitForIdle()
        ui.runOnIdle { assertEquals(.72f, home.look.opacity, .01f) }
    }

    @Test
    fun editingToolsPreservesOrderSizeAndGroup() {
        preview()
        fun open() {
            ui.onNodeWithContentDescription("Narzędzia").performClick()
            ui.onNodeWithContentDescription("Edytuj narzędzia").performClick()
        }
        open()
        val from = ui.onNodeWithText("Łączność").fetchSemanticsNode().boundsInRoot.center
        val to = ui.onNodeWithText("Multimedia").fetchSemanticsNode().boundsInRoot.center
        ui.onRoot().performTouchInput { swipe(from, to, 420) }
        ui.runOnIdle { assertEquals(Tool.Music, home.state.controls.first().tool) }
        ui.onNodeWithText("Łączność").performClick()
        ui.onNodeWithText("Zmniejsz").performClick()
        ui.onNodeWithText("Przenieś").performClick()
        ui.onNodeWithContentDescription("Gotowe").performClick()
        ui.onNodeWithContentDescription("Zamknij").performClick()
        open()
        ui.onNodeWithContentDescription("Grupa 2").performClick()
        ui.onNodeWithText("Łączność").assertIsDisplayed()
        ui.runOnIdle {
            val reloaded = LayoutStore(home.filesDir).load()
            assertEquals(home.state.controls, reloaded.controls)
            assertEquals(Tool.Music, reloaded.controls.first().tool)
            assertEquals(
                Control(Tool.Network, 1, 1),
                reloaded.controls.first { it.tool == Tool.Network },
            )
        }
    }

    @Test
    fun homeAndTodayHaveIndependentStacks() {
        preview()
        val before = home.state
        val id = before.tiles.single { it.page == "one" && it.card == Card.Clock }.id
        fun open(name: String) {
            ui.onNodeWithContentDescription("Widżet $name").performTouchInput { longClick() }
            ui.onNodeWithText("Połącz w stos").performScrollTo().performClick()
        }
        open("Zegar")
        ui.onNodeWithText("Kalendarz").performClick()
        ui.onNodeWithContentDescription("Przenieś niżej, pozycja 1").performClick()
        capture("stack")
        ui.onNodeWithContentDescription("Zamknij").performClick()
        ui.runOnIdle { assertEquals(before, home.state) }
        open("Zegar")
        ui.onNodeWithText("Kalendarz").performClick()
        ui.onNodeWithContentDescription("Przenieś niżej, pozycja 1").performClick()
        ui.onNodeWithContentDescription("Zapisz").performClick()
        ui.runOnIdle {
            val stack = home.state.tiles.single { it.id == id }
            assertEquals(listOf(Card.Calendar, Card.Clock), stack.cards)
            assertEquals(1, stack.index)
            assertEquals(
                before.tiles.filter { it.page == TODAY },
                home.state.tiles.filter { it.page == TODAY },
            )
        }
        ui.onNodeWithContentDescription("Widżet Zegar").performTouchInput { swipeUp() }
        ui.onNodeWithContentDescription("Widżet Kalendarz").assertIsDisplayed()
        ui.onRoot().performTouchInput { swipeRight() }
        ui.onNodeWithText("Dzisiaj").assertIsDisplayed()
        open(Card.Battery.title)
        ui.onNodeWithText("Kalendarz").performClick()
        ui.onNodeWithText("Odwróć kolejność").performClick()
        ui.onNodeWithContentDescription("Zapisz").performClick()
        ui.runOnIdle {
            val restored = LayoutStore(home.filesDir).load()
            assertEquals(home.state, restored)
            assertEquals(
                Card.Battery,
                restored.tiles.single { it.page == TODAY && it.cards.size == 2 }.card,
            )
            assertEquals(Card.Calendar, restored.tiles.single { it.id == id }.card)
        }
        ui.onRoot().performTouchInput { swipeLeft() }
        ui.onNodeWithContentDescription("Widżet Kalendarz").performTouchInput { longClick() }
        ui.onNodeWithText("Edytuj stos").performScrollTo().performClick()
        ui.onNodeWithText("Wyjmij ze stosu").performScrollTo().performClick()
        ui.runOnIdle {
            assertEquals(2, home.state.tiles.count { it.page == "one" && it.card != null })
            assertEquals(1, home.state.tiles.count { it.cards.size == 2 && it.page == TODAY })
        }
    }

    @Test
    fun largerSystemTextAndColorSwitchKeepEveryAccessibleName() {
        preview()
        val before = home.state
        val oldScale = org.robolectric.RuntimeEnvironment.getFontScale()
        try {
            ui.runOnIdle { org.robolectric.RuntimeEnvironment.setFontScale(1.3f) }
            ui.activityRule.scenario.recreate()
            ui.waitUntil(7500) { !home.loading }
            assertEquals(1.3f, home.resources.configuration.fontScale, .01f)
            ui.onNodeWithContentDescription("Ustawienia Luma").performClick()
            ui.onNodeWithText("Dostosuj ikony").performScrollTo().performClick()
            ui.onNodeWithText("Z aplikacji").performScrollTo().performClick()
            ui.onNodeWithText("Duże bez etykiet").performScrollTo().performClick()
            ui.onNodeWithContentDescription("Zapisz").performClick()
            ui.runOnIdle {
                assertTrue(home.look.large)
                assertFalse(home.look.lumaIcons)
                assertEquals(before.tiles, home.state.tiles)
            }
            ui.onNodeWithTag("emblem-Phone", true).assertDoesNotExist()
            before.tiles
                .filter { it.isApp && (it.page == DOCK || it.page == before.current) }
                .forEach {
                    val name = home.entries.getValue(it.apps.single()).name
                    ui.onNodeWithContentDescription(name).assertIsDisplayed()
                }
        } finally {
            ui.runOnIdle { org.robolectric.RuntimeEnvironment.setFontScale(oldScale) }
        }
    }

    @Test
    fun homeIntentAndReversedSwipeDoNotChangeTheDesktop() {
        preview()
        val before = home.state
        ui.onRoot().performTouchInput {
            val point = androidx.compose.ui.geometry.Offset(width * .77f, height * .58f)
            down(point)
            // Deliver continuous motion before the system long-press timeout.
            for (step in 1..25) moveTo(point.copy(x = point.x - width * .02f * step), 16L)
            for (step in 24 downTo 0) moveTo(point.copy(x = point.x - width * .02f * step), 16L)
            up()
        }
        ui.waitForIdle()
        ui.runOnIdle {
            assertEquals(before, home.state)
            assertTrue(home.stack.toString(), home.stack.isEmpty())
            assertFalse(home.editing)
        }
        ui.onNodeWithContentDescription("Narzędzia").performClick()
        ui.runOnIdle {
            val controller = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            controller.callActivityOnNewIntent(
                home,
                android.content
                    .Intent(android.content.Intent.ACTION_MAIN)
                    .addCategory(android.content.Intent.CATEGORY_HOME),
            )
            assertTrue(home.stack.isEmpty())
            assertEquals(before, home.state)
        }
        ui.onNodeWithText("Szukaj").assertIsDisplayed()
    }

    @Test
    fun tintEyedropperAndLargeFullColorRemainIndependent() {
        preview()
        val before = home.state
        fun openStyle() {
            ui.onNodeWithContentDescription("Ustawienia Luma").performClick()
            ui.onNodeWithText("Dostosuj ikony").performScrollTo().performClick()
        }
        openStyle()
        ui.onNodeWithText("Duże bez etykiet").performClick()
        ui.onNodeWithText("Barwione").performClick()
        ui.onNodeWithContentDescription("Nasycenie").performScrollTo().performSemanticsAction(
            androidx.compose.ui.semantics.SemanticsActions.SetProgress
        ) {
            it(0f)
        }
        ui.runOnIdle { assertEquals(0f, home.look.saturation, .01f) }
        ui.onNodeWithText("Pobierz kolor z tapety").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Dotknij wybranego koloru").performTouchInput {
            click(center)
        }
        ui.onNodeWithText("Użyj #", substring = true).performClick()
        ui.runOnIdle { assertTrue(home.look.saturation > 0f) }
        ui.onNodeWithContentDescription("Zapisz").performClick()
        val tint = ui.runOnIdle { home.look }
        ui.activityRule.scenario.recreate()
        ui.waitUntil(7500) { !home.loading }
        ui.runOnIdle {
            assertEquals(Style.Tint, tint.style)
            assertEquals(tint, home.look)
        }
        openStyle()
        ui.onNodeWithText("Domyślne").performClick()
        ui.onNodeWithContentDescription("Zapisz").performClick()
        ui.runOnIdle {
            assertTrue(home.look.large)
            assertEquals(Style.Normal, home.look.style)
            assertEquals(before.tiles, home.state.tiles)
        }
        ui.onNodeWithTag("emblem-Phone", true).assertIsDisplayed()
        capture("normal-large")
    }

    @Test
    fun exportAndImportUseDocumentPickerAndWaitForConfirmation() {
        preview()
        val uri = android.net.Uri.parse("content://test.documents/backup.json")
        val data = java.io.ByteArrayOutputStream()
        val before = home.state
        val updated =
            before.update(before.profile.copy(look = Look(large = true))).addPage("custom")
        fun answer(expectedAction: String) {
            ui.runOnIdle {
                val request = shadowOf(home).nextStartedActivityForResult
                assertEquals(expectedAction, request.intent.action)
                shadowOf(home)
                    .receiveResult(
                        request.intent,
                        android.app.Activity.RESULT_OK,
                        android.content.Intent().setData(uri),
                    )
            }
        }
        ui.runOnIdle { shadowOf(home.contentResolver).registerOutputStream(uri, data) }
        ui.onNodeWithContentDescription("Ustawienia Luma").performClick()
        ui.onNodeWithText("Eksportuj układ").performScrollTo().performClick()
        answer(android.content.Intent.ACTION_CREATE_DOCUMENT)
        ui.waitUntil(5000) { data.size() > 0 }
        assertEquals(before.portable(), decodeLayout(data.toByteArray(), external = true))
        ui.runOnIdle { home.save(updated) }
        fun importFile() {
            ui.runOnIdle {
                shadowOf(home.contentResolver)
                    .registerInputStream(uri, data.toByteArray().inputStream())
            }
            ui.onNodeWithText("Importuj układ").performScrollTo().performClick()
            answer(android.content.Intent.ACTION_OPEN_DOCUMENT)
            ui.waitUntil(5000) { home.layer?.screen == Screen.ConfirmImport }
            ui.runOnIdle { assertEquals(updated, home.state) }
        }
        importFile()
        ui.onNodeWithText("Anuluj").performClick()
        ui.runOnIdle { assertEquals(updated, home.state) }
        importFile()
        ui.onNodeWithText("Zastąp układ").performClick()
        ui.runOnIdle {
            assertEquals(before.portable(), home.state)
            assertEquals(home.state, LayoutStore(home.filesDir).load())
        }
    }

    @Test
    fun widgetSwipesAndResizeDoNotInvokeTheirTapActions() {
        preview()
        val before = home.state
        val initial = shadowOf(home).peekNextStartedActivityForResult()
        fun fastSwipe(name: String, toLeft: Boolean) {
            val p =
                ui.onNodeWithContentDescription("Widżet $name")
                    .fetchSemanticsNode()
                    .boundsInRoot
                    .center
            ui.onRoot().performTouchInput {
                swipe(p, p.copy(x = if (toLeft) width * .035f else width * .965f), 145)
            }
            ui.waitForIdle()
            ui.runOnIdle {
                assertTrue(home.stack.isEmpty())
                assertEquals(initial, shadowOf(home).peekNextStartedActivityForResult())
            }
        }
        fastSwipe(Card.Clock.title, false)
        ui.onNodeWithText("Dzisiaj").assertIsDisplayed()
        fastSwipe(Card.Battery.title, true)
        ui.onNodeWithText("Szukaj").assertIsDisplayed()
        fastSwipe(Card.Calendar.title, true)
        ui.onRoot().performTouchInput { swipeRight() }
        ui.onNodeWithContentDescription("Widżet Kalendarz").performTouchInput { longClick() }
        ui.onNodeWithText("Zmień rozmiar").performScrollTo().performClick()
        ui.onNodeWithText("4 × 4").performScrollTo().performClick()
        ui.runOnIdle {
            val calendar = home.state.tiles.single { it.card == Card.Calendar && it.page != TODAY }
            assertEquals(4, calendar.w)
            assertEquals(4, calendar.h)
            assertEquals(before.tiles.size, home.state.tiles.size)
        }
        val edited = home.state
        ui.activityRule.scenario.recreate()
        ui.waitUntil(7500) { !home.loading }
        ui.runOnIdle { assertEquals(edited, home.state) }
    }
}
