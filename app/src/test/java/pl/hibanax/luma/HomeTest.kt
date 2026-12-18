package pl.hibanax.luma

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
                launcherRecord(home, activity, user),
            )
        }
        val launcher = home.catalog.launcher
        val userManager = home.getSystemService(android.os.UserManager::class.java)
        shadowOf(userManager).setUserUnlocked(true)
        assertEquals(fixtures.size, launcher.getActivityList(null, user).size)
        home.refresh(true)
    }

    /** Luma settings open from the gear in the controls; the desktop has no island. */
    private fun openSettings() {
        if (ui.onAllNodesWithContentDescription("Ustawienia Luma").fetchSemanticsNodes().isEmpty())
            ui.onNodeWithContentDescription("Narzędzia").performClick()
        ui.onNodeWithContentDescription("Ustawienia Luma").performClick()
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
            ui.onAllNodesWithTag("paper-pearl", true).fetchSemanticsNodes().isNotEmpty()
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
        openSettings()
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
        openSettings()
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

    @Test
    fun newPageOffersTheAppsThatAreOnNoPage() {
        preview()
        val gone = ui.runOnIdle {
            val icons = home.state.tiles.filter { it.isApp && it.page != DOCK }.take(3)
            home.save(icons.fold(home.state) { s, t -> s.remove(t) })
            home.open(Screen.Pages)
            icons.map { it.apps.single() }
        }
        val pages = ui.runOnIdle { home.state.pages.size }
        ui.onNodeWithText("Dodaj stronę").performScrollTo().performClick()
        ui.onNodeWithText("Przenieść pozostałe aplikacje?").assertIsDisplayed()
        ui.onNodeWithText("3 aplikacji", substring = true).assertIsDisplayed()
        ui.onNodeWithText("Przenieś aplikacje").performClick()
        ui.onNodeWithText("Przenieść pozostałe aplikacje?").assertDoesNotExist()
        ui.onNodeWithContentDescription("Zapisz").performClick()
        ui.runOnIdle {
            val s = home.state
            assertEquals(pages + 1, s.pages.size)
            assertEquals(gone.toSet(), s.tiles.filter { it.page == s.pages.last() }.flatMap { it.apps }.toSet())
        }
        // With every app on a page, a new page asks nothing.
        ui.runOnIdle { home.open(Screen.Pages) }
        ui.onNodeWithText("Dodaj stronę").performScrollTo().performClick()
        ui.onNodeWithText("Przenieść pozostałe aplikacje?").assertDoesNotExist()
    }

    @Test
    fun iconsThatMadeRoomStayWhileTheFingerMovesAndATapBesideIconsEndsEditing() {
        preview()
        val before = home.state
        val row = before.tiles.filter { it.page == before.current && it.isApp }.sortedBy { it.slot }
        val (a, b) =
            row.zipWithNext().first { (x, y) -> y.slot == x.slot + 1 && x.slot / 4 == y.slot / 4 }
        ui.runOnIdle { home.editing = true }
        ui.waitForIdle()
        fun now(t: Tile) =
            ui.onNodeWithContentDescription(home.entries.getValue(t.apps.single()).name)
                .fetchSemanticsNode()
                .boundsInRoot
                .center
        val ca = now(a)
        val cb = now(b)
        val cell = cb.x - ca.x
        // Held near the right side of b: b moves back into a's place.
        val side = cb.copy(x = cb.x + cell * .4f)
        ui.onRoot().performTouchInput {
            down(ca)
            for (step in 1..12) moveTo(ca + (side - ca) * (step / 12f), 16L)
        }
        ui.mainClock.advanceTimeBy(500)
        ui.waitForIdle()
        assertEquals(ca.x, now(b).x, 2f)
        // Over the middle of the place b left (now a's), b stays where it went.
        ui.onRoot().performTouchInput { for (step in 1..6) moveTo(side + (cb - side) * (step / 6f), 16L) }
        ui.mainClock.advanceTimeBy(500)
        ui.waitForIdle()
        assertEquals(ca.x, now(b).x, 2f)
        ui.onRoot().performTouchInput { up() }
        ui.waitForIdle()
        ui.runOnIdle {
            val s = home.state
            assertEquals(b.slot, s.tiles.single { it.id == a.id }.slot)
            assertEquals(a.slot, s.tiles.single { it.id == b.id }.slot)
            assertTrue(s.tiles.none { it.folder != null })
            assertTrue(home.editing)
        }
        // A tap on the wallpaper between the icons (below the remove badges, beside the
        // labels) ends editing, without opening anything.
        ui.onRoot().performTouchInput { click(ca.copy(x = (ca.x + cb.x) / 2, y = ca.y + cell * .35f)) }
        ui.waitForIdle()
        ui.runOnIdle {
            assertFalse(home.editing)
            assertNull(home.layer)
        }
        ui.onNodeWithContentDescription("Gotowe").assertDoesNotExist()
    }

    @Test
    fun holdAndMoveCarriesIconsIntoAndOutOfFolders() {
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
        // Hold, move a little to lift, then carry to wherever [target] is once the grid has
        // made room for the edit buttons.
        fun carry(a: androidx.compose.ui.geometry.Offset, target: () -> androidx.compose.ui.geometry.Offset) {
            ui.onRoot().performTouchInput {
                down(a)
                advanceEventTime(800)
                for (step in 1..4) moveTo(a.copy(x = a.x + 12f * step), 16L)
            }
            ui.waitForIdle()
            ui.mainClock.advanceTimeBy(600)
            val b = target()
            ui.onRoot().performTouchInput {
                val c = a.copy(x = a.x + 48f)
                for (step in 1..20) moveTo(c + (b - c) * (step / 20f), 16L)
                advanceEventTime(120)
                up()
            }
        }
        fun now(key: String) =
            ui.onNodeWithContentDescription(home.entries.getValue(key).name)
                .fetchSemanticsNode()
                .boundsInRoot
                .center
        // No edit mode first: hold, then move onto the neighbour to make a folder.
        carry(from) { now(icons[1].apps.single()) }
        ui.waitForIdle()
        ui.runOnIdle {
            assertTrue(home.editing)
            assertNull(home.layer)
            val folder = home.state.tiles.single { it.folder != null }
            assertEquals(icons[1].apps + icons[0].apps, folder.apps)
            assertEquals(
                before.tiles.flatMap { it.apps }.sorted(),
                home.state.tiles.flatMap { it.apps }.sorted(),
            )
        }
        ui.onNodeWithContentDescription("Gotowe").performClick()
        ui.onRoot().performTouchInput { click(to) }
        ui.onNodeWithText("Folder").assertIsDisplayed()
        // Held in the folder and moved: out onto the desktop cell left free above.
        val name = home.entries.getValue(icons[0].apps.single()).name
        val inside = ui.onNodeWithContentDescription(name).fetchSemanticsNode().boundsInRoot.center
        carry(inside) { now(icons[0].apps.single()) }
        ui.waitForIdle()
        ui.runOnIdle {
            assertNull(home.layer)
            val out = home.state.tiles.single { it.apps == icons[0].apps }
            assertEquals(icons[0].slot, out.slot)
            assertEquals(icons[0].page, out.page)
            // The folder kept one app, so it turned back into that app's icon in its place.
            assertTrue(home.state.tiles.none { it.folder != null })
            val left = home.state.tiles.single { it.apps == icons[1].apps }
            assertTrue(left.isApp)
            assertEquals(icons[1].slot, left.slot)
        }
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
                // Neighbouring pages are composed off screen ahead of a swipe; count this one.
                ui.onAllNodes(matcher, true)
                    .fetchSemanticsNodes()
                    .filter { it.boundsInRoot.width > 0f && it.boundsInRoot.right <= width }
                    .associateBy {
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
        fun down(x: Float, y: Float, expect: Screen, dy: Float = .23f) {
            ui.onRoot().performTouchInput {
                swipe(
                    androidx.compose.ui.geometry.Offset(width * x, height * y),
                    androidx.compose.ui.geometry.Offset(width * x, height * (y + dy)),
                    320,
                )
            }
            ui.waitForIdle()
            ui.runOnIdle {
                assertEquals(listOf(expect), home.stack.map { it.screen })
                home.back()
            }
        }
        // Down: the left 30% opens notifications, the rest the controls, anywhere on the page.
        down(.22f, .054f, Screen.Alerts)
        down(.83f, .054f, Screen.Tools)
        down(.2f, .40f, Screen.Alerts)
        down(.51f, .40f, Screen.Tools)
        // Up: search.
        down(.51f, .62f, Screen.Search, -.23f)
    }

    @Test
    fun panelsSlideAwayWithSwipeUp() {
        preview()
        for (corner in listOf("Powiadomienia", "Narzędzia")) {
            ui.onNodeWithContentDescription(corner).performClick()
            ui.runOnIdle { assertEquals(1, home.stack.size) }
            ui.onRoot().performTouchInput {
                swipe(
                    androidx.compose.ui.geometry.Offset(centerX, height * .86f),
                    androidx.compose.ui.geometry.Offset(centerX, height * .4f),
                    220,
                )
            }
            ui.waitForIdle()
            ui.runOnIdle { assertTrue(corner, home.stack.isEmpty()) }
        }
        ui.onNodeWithContentDescription("Zamknij").assertDoesNotExist()
    }

    @Test
    fun touchingAClosingPanelDoesNotLeaveItStuck() {
        preview()
        ui.mainClock.autoAdvance = false
        ui.onNodeWithContentDescription("Powiadomienia").performClick()
        ui.mainClock.advanceTimeBy(1500)
        fun pull(from: Float, to: Float) =
            ui.onRoot().performTouchInput {
                swipe(
                    androidx.compose.ui.geometry.Offset(centerX, height * from),
                    androidx.compose.ui.geometry.Offset(centerX, height * to),
                    160,
                )
            }
        pull(.86f, .4f)
        ui.mainClock.advanceTimeBy(48)
        // A short drag on the panel while it is still sliding away.
        pull(.2f, .17f)
        ui.mainClock.advanceTimeBy(3000)
        ui.mainClock.autoAdvance = true
        ui.runOnIdle { assertTrue(home.stack.isEmpty()) }
        ui.onNodeWithContentDescription("Zamknij").assertDoesNotExist()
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
        // The menu bubble closes with Back or a tap beside it.
        ui.runOnUiThread { home.onBackPressedDispatcher.onBackPressed() }
        ui.runOnIdle { assertEquals(before, home.state) }
        openPicker()
        ui.onNodeWithTag("choose-Recorder").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Zapisz").performClick()
        ui.runOnIdle {
            assertEquals(Emblem.Recorder, home.look.emblem(phone.key, phone.pkg))
            assertEquals(before.tiles, home.state.tiles)
            assertEquals(home.state, LayoutStore(home.filesDir).load())
        }
        val width = ui.onRoot().fetchSemanticsNode().boundsInRoot.width
        assertEquals(
            1,
            ui.onAllNodesWithTag("emblem-Recorder", true).fetchSemanticsNodes().count {
                it.boundsInRoot.width > 0f && it.boundsInRoot.right <= width
            },
        )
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
        openSettings()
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
            openSettings()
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
        ui.mainClock.advanceTimeBy(2600)
        ui.onNodeWithText("Szukaj").assertIsDisplayed()
    }

    @Test
    fun tintEyedropperAndLargeFullColorRemainIndependent() {
        preview()
        val before = home.state
        fun openStyle() {
            openSettings()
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
        openSettings()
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
        ui.waitUntil(7500) { !home.importing }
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
        ui.mainClock.advanceTimeBy(2600)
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

    @Test
    fun timerCanPauseExtendRecreateAndFinishFromControls() {
        preview()
        ui.onNodeWithContentDescription("Narzędzia").performClick()
        ui.onNodeWithContentDescription("Minutnik").performClick()
        ui.onNodeWithContentDescription("Sekundy").performTextReplacement("20")
        capture("timer-start")
        ui.onNodeWithText("Uruchom odliczanie").performClick()
        // The desktop has no island: the running timer opens from the controls.
        ui.runOnUiThread {
            home.desktop()
            home.open(Screen.Timer)
        }
        ui.onNodeWithText("Pauza").performClick()
        val left = ui.runOnIdle {
            assertEquals(320000L, home.state.timerDuration)
            assertEquals(0L, home.state.timer)
            home.state.pausedMillis
        }
        assertTrue(left in 300000L..320000L)
        ui.onNodeWithText("+1 min").performClick()
        ui.runOnIdle {
            assertEquals(left + 60000, home.state.pausedMillis)
            assertEquals(0L, home.state.portable().pausedMillis)
        }
        capture("timer-paused")
        ui.activityRule.scenario.recreate()
        ui.waitUntil(7500) { !home.loading }
        ui.runOnUiThread { home.open(Screen.Timer) }
        ui.onNodeWithText("Wznów").performClick()
        ui.runOnIdle { assertTrue(home.state.timer > home.time) }
        ui.onNodeWithText("Zatrzymaj minutnik").performClick()
        ui.onNodeWithContentDescription("Narzędzia").assertIsDisplayed()
        assertEquals(0L, home.state.timerDuration)
    }

    @Test
    fun restoreWidgetFromPlaceholderWithoutChangingLocation() {
        preview()
        val info = providerFixture()
        val widget =
            Tile.card(Card.Host, page = "extra", slot = 9)
                .copy(provider = info.provider.flattenToString())
        ui.runOnIdle {
            shadowOf(home.widgets).addInstalledProvider(info)
            shadowOf(home.widgets).setAllowedToBindAppWidgets(false)
            shadowOf(home.host).setAppWidgetIdToAllocate(131)
            home.save(
                home.state.addPage("extra").insert(widget, "extra").replace(widget),
                fromBackup = true,
            )
        }
        ui.waitUntil(7500) { !home.importing }
        ui.onNodeWithText("Połącz widżet").performClick()
        ui.onNodeWithText("Połącz ponownie").assertIsDisplayed()
        capture("reconnect")
        ui.onNodeWithText("Połącz ponownie").performClick()
        ui.runOnIdle {
            val request = shadowOf(home).nextStartedActivityForResult
            assertEquals(
                android.appwidget.AppWidgetManager.ACTION_APPWIDGET_BIND,
                request.intent.action,
            )
            shadowOf(home)
                .receiveResult(
                    request.intent,
                    android.app.Activity.RESULT_CANCELED,
                    android.content.Intent(),
                )
            assertEquals(widget, home.state.tiles.single { it.host })
        }
    }

    @Test
    @Suppress("DEPRECATION")
    fun homeRoleDenialGrantReturnAndLossKeepSettingsAvailable() {
        val role = android.app.role.RoleManager.ROLE_HOME
        val roles = shadowOf(home.getSystemService(android.app.role.RoleManager::class.java))
        ui.runOnIdle { roles.addAvailableRole(role) }
        ui.onNodeWithText("Ustaw jako ekran główny").performClick()
        ui.runOnIdle {
            val request = shadowOf(home).nextStartedActivityForResult
            assertNotNull(request)
            assertEquals("android.app.role.action.REQUEST_ROLE", request.intent.action)
            shadowOf(home)
                .receiveResult(
                    request.intent,
                    android.app.Activity.RESULT_CANCELED,
                    android.content.Intent(),
                )
            assertFalse(home.isHome)
        }
        openSettings()
        ui.onNodeWithText("Tryb podglądu").assertIsDisplayed()
        ui.onNodeWithText("Ustaw Luma jako ekran główny").performClick()
        ui.runOnIdle {
            val request = shadowOf(home).nextStartedActivityForResult
            roles.addHeldRole(role)
            shadowOf(home)
                .receiveResult(
                    request.intent,
                    android.app.Activity.RESULT_OK,
                    android.content.Intent(),
                )
            assertTrue(home.isHome)
        }
        ui.onNodeWithText("Wróć do One UI").performClick()
        ui.runOnIdle {
            assertEquals(
                android.provider.Settings.ACTION_HOME_SETTINGS,
                shadowOf(home).nextStartedActivity.action,
            )
            home.prefs.edit().putBoolean("overlay", true).apply()
            roles.removeHeldRole(role)
            home.refreshRole()
            assertFalse(home.isHome)
            assertFalse(home.prefs.getBoolean("overlay", true))
        }
        ui.onNodeWithText("Tryb podglądu").assertIsDisplayed()
        ui.onNodeWithText("Ustaw Luma jako ekran główny").assertIsDisplayed()
    }

    @Test
    fun notificationStylesUseSameLiveGroupsUnderPrivacyChanges() {
        preview()
        val pkg = Emblem.Messages.packages.first()
        val service = ui.runOnIdle {
            shadowOf(home.getSystemService(android.app.NotificationManager::class.java))
                .setNotificationListenerAccessGranted(
                    android.content.ComponentName(home, AlertService::class.java),
                    true,
                )
            home.prefs.edit().putStringSet("sources", setOf(pkg)).apply()
            home.device.refresh()
            org.robolectric.Robolectric.buildService(AlertService::class.java)
                .create()
                .get()
                .apply { onListenerConnected() }
        }
        try {
            ui.onNodeWithContentDescription("Powiadomienia").performClick()
            for (mode in listOf("Lista", "Liczba", "Stosy")) {
                ui.onNodeWithText(mode).performClick()
                ui.onNodeWithText("Brak bieżących powiadomień").assertIsDisplayed()
            }
            fun add(n: Int, group: String, title: String) {
                ui.runOnIdle {
                    val alert =
                        notice(
                            home,
                            n,
                            pkg,
                            group,
                            time = home.time - (3 - n) * 60000L,
                            title = title,
                        )
                    shadowOf(service).addActiveNotification(alert)
                    service.onNotificationPosted(alert)
                }
                ui.waitForIdle()
            }
            add(1, "a", "Projekt • termin")
            ui.onNodeWithText("Liczba").performClick()
            ui.onNodeWithText("1").assertIsDisplayed()
            ui.onNodeWithText("Lista").performClick()
            ui.onNodeWithText("Projekt • termin").assertDoesNotExist()
            ui.onNodeWithText("Stosy").performClick()
            ui.onNodeWithText("Wiadomości").assertIsDisplayed()
            add(2, "a", "Projekt • spotkanie")
            add(3, "b", "Trening")
            ui.onNodeWithText("Rozwiń • 2").performClick()
            ui.onNodeWithText("Zwiń • 2").assertIsDisplayed()
            ui.onNodeWithText("Trening").assertDoesNotExist()
            ui.onNodeWithText("Liczba").performClick()
            ui.onNodeWithText("3").assertIsDisplayed()
            ui.onNodeWithText("Lista").performClick()
            ui.onAllNodesWithContentDescription("Opcje powiadomienia").assertCountEquals(3)
            ui.onNodeWithContentDescription("Aplikacje i prywatność").performClick()
            ui.onNodeWithText("Pokaż treść alertów").performClick()
            ui.onNodeWithContentDescription("Zamknij").performClick()
            ui.onNodeWithText("Trening").assertIsDisplayed()
            ui.onNodeWithText("Stosy").performClick()
            ui.onNodeWithText("Rozwiń • 2").performClick()
            capture("alerts")
            ui.onNodeWithText("Projekt • spotkanie").performTouchInput { swipeLeft() }
            ui.onNodeWithText("Ukryj w Luma").performClick()
            ui.onNodeWithText("Zwiń • 2").assertDoesNotExist()
            ui.onNodeWithText("Projekt • spotkanie").assertDoesNotExist()
            ui.onNodeWithText("Projekt • termin").assertIsDisplayed()
            ui.runOnIdle {
                assertEquals(3, service.activeNotifications.size)
                assertFalse(File(home.filesDir, "layout.json").readText().contains("Trening"))
                shadowOf(home.getSystemService(android.app.NotificationManager::class.java))
                    .setNotificationListenerAccessGranted(
                        android.content.ComponentName(home, AlertService::class.java),
                        false,
                    )
                home.device.refresh()
                Live.refresh(home)
            }
            ui.onNodeWithText("Trening").assertDoesNotExist()
            ui.onNodeWithText("Pomiń").performClick()
            ui.onNodeWithText("Szukaj").assertIsDisplayed()
        } finally {
            ui.runOnIdle { service.onDestroy() }
        }
    }

    @Test
    @Config(shadows = [RecordingLauncher::class])
    fun workProfileRoutesToExactUserAndStopsOnLock() {
        preview()
        val user = UserHandle.getUserHandleForUid(1000001)
        val mgr = shadowOf(home.getSystemService(android.os.UserManager::class.java))
        val system = shadowOf(home.catalog.launcher) as RecordingLauncher
        val personal = home.entries.values.first { it.title == "Poczta" }
        val pkg = personal.pkg
        val component = personal.info.componentName
        val record =
            ActivityInfo().apply {
                packageName = pkg
                name = component.className
                applicationInfo =
                    ApplicationInfo().also {
                        it.packageName = pkg
                        it.uid = 1000001
                    }
                nonLocalizedLabel = "Poczta"
                icon = android.R.drawable.ic_dialog_email
            }
        ui.runOnIdle {
            mgr.addProfile(0, 10, "Praca", 32)
            mgr.setUserState(
                user,
                org.robolectric.shadows.ShadowUserManager.UserState.STATE_RUNNING_UNLOCKED,
            )
            mgr.setSerialNumberForUser(user, 17L)
            shadowOf(home.packageManager)
                .addDrawableResolution(pkg, record.icon, SampleIcons.make(3, home.resources))
            system.addActivity(user, launcherRecord(home, record, user))
            assertTrue(home.catalog.launcher.profiles.contains(user))
            assertTrue("unlocked", home.catalog.usable(user))
            home.refresh(true)
        }
        ui.waitUntil(7500) { !home.loading }
        val work = home.entries.values.single { !it.personal }
        assertEquals("17/${component.flattenToString()}", work.key)
        assertFalse(work.key in home.state.known)
        ui.onNodeWithText("Szukaj").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("poczta")
        ui.onNodeWithText("Poczta").assertIsDisplayed()
        ui.onNodeWithText("Poczta • Praca").assertIsDisplayed()
        capture("work")
        ui.onNodeWithText("Osobiste").performClick()
        ui.onNodeWithText("Poczta • Praca").assertDoesNotExist()
        ui.onNodeWithText("Praca").performClick()
        ui.onNodeWithText("Poczta").assertDoesNotExist()
        ui.onNodeWithText("Poczta • Praca").performClick()
        ui.runOnIdle {
            assertEquals(listOf(component to user), system.starts)
            assertFalse(work.key in home.state.recent)
            home.launchApp(personal.key)
            assertEquals(component to Process.myUserHandle(), system.starts.last())
            mgr.setUserState(
                user,
                org.robolectric.shadows.ShadowUserManager.UserState.STATE_RUNNING_LOCKED,
            )
            home.launchApp(work.key)
            assertEquals(2, system.starts.size)
            assertFalse(home.entries.containsKey(work.key))
        }
        ui.waitUntil(7500) { !home.loading }
        ui.onNodeWithText("Szukaj").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("poczta")
        ui.onNodeWithText("Poczta").assertIsDisplayed()
        ui.onNodeWithText("Praca").assertDoesNotExist()
        ui.onNodeWithText("Poczta • Praca").assertDoesNotExist()
    }

    @Test
    @Config(shadows = [RecordingLauncher::class])
    fun installUpdateDisableAndUninstallKeepOneDesktopSlot() {
        preview()
        val user = Process.myUserHandle()
        val system = shadowOf(home.catalog.launcher) as RecordingLauncher
        val pkg = "test.katalog"
        val record =
            ActivityInfo().apply {
                packageName = pkg
                name = "$pkg.Test"
                applicationInfo = ApplicationInfo().also { it.packageName = pkg }
                nonLocalizedLabel = "Plan"
                icon = android.R.drawable.ic_menu_gallery
            }
        val info = launcherRecord(home, record, user)
        fun reload(update: () -> Unit) {
            ui.runOnIdle {
                update()
                home.refresh(true)
            }
            ui.waitUntil(7500) { !home.loading }
        }
        reload {
            home.save(home.state.copy(autoAdd = true))
            shadowOf(home.packageManager)
                .addDrawableResolution(pkg, record.icon, SampleIcons.make(1, home.resources))
            system.addActivity(user, info)
        }
        val app = home.entries.values.single { it.pkg == pkg }
        val slot = home.state.tiles.single { app.key in it.apps }
        reload {
            record.nonLocalizedLabel = "Nowy plan"
            shadowOf(home.packageManager)
                .addDrawableResolution(pkg, record.icon, SampleIcons.make(6, home.resources))
        }
        val updated = home.entries.getValue(app.key)
        assertEquals("Nowy plan", updated.title)
        assertFalse(updated.icon.sameAs(app.icon))
        reload { record.applicationInfo.enabled = false }
        assertFalse(app.key in home.entries)
        reload {
            record.applicationInfo.enabled = true
            record.applicationInfo.flags = ApplicationInfo.FLAG_SUSPENDED
        }
        assertFalse(app.key in home.entries)
        reload { record.applicationInfo.flags = 0 }
        assertTrue(app.key in home.entries)
        reload { system.hidden += info.componentName to user }
        assertFalse(app.key in home.entries)
        assertTrue(slot in home.state.tiles)
        reload { system.hidden.clear() }
        assertEquals(slot, home.state.tiles.single { app.key in it.apps })
    }

    @Test
    @Config(shadows = [OneFailedWallpaper::class])
    fun systemWallpapersRetryOnlyTheUnsuccessfulTarget() {
        preview()
        val manager =
            shadowOf(home.getSystemService(android.app.WallpaperManager::class.java))
                as OneFailedWallpaper
        val main = android.app.WallpaperManager.FLAG_SYSTEM
        val lock = android.app.WallpaperManager.FLAG_LOCK
        ui.runOnIdle {
            manager.setIsWallpaperSupported(true)
            manager.setIsSetWallpaperAllowed(true)
            // Different pictures for both targets, so each write can be told apart.
            val profile = home.state.profile
            home.save(
                home.state.update(
                    profile.copy(pairing = profile.pairing.copy(lock = Paper("tide")))
                )
            )
            home.open(Screen.Wallpapers)
        }
        assertTrue(manager.targets.isEmpty())
        ui.onNodeWithText("Ustaw obie tapety").performScrollTo().performClick()
        ui.waitUntil(12000) { !home.wallpaperBusy && home.wallpaperResults.size == 2 }
        ui.onNodeWithText("Pulpit — zapisano").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Blokada — błąd zapisu").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Ponów nieudany zapis").performScrollTo()
        capture("wallpaper-retry")
        val first = requireNotNull(manager.getBitmap(main))
        assertNotNull(first)
        assertNull(manager.getBitmap(lock))
        ui.onNodeWithText("Ponów nieudany zapis").performClick()
        ui.waitUntil(12000) {
            !home.wallpaperBusy && home.wallpaperResults[lock] == WallpaperResult.Saved
        }
        ui.onNodeWithText("Blokada — zapisano").performScrollTo().assertIsDisplayed()
        assertEquals(listOf(main, lock, lock), manager.targets)
        assertSame(first, manager.getBitmap(main))
        assertFalse(first.sameAs(requireNotNull(manager.getBitmap(lock))))
        ui.onNodeWithText("Ponów nieudany zapis").assertDoesNotExist()
        ui.runOnIdle {
            manager.setIsSetWallpaperAllowed(false)
            assertEquals(WallpaperResult.NotAllowed, home.writeWallpaper(Paper(), main, 24, 48))
            manager.setIsSetWallpaperAllowed(true)
            assertEquals(
                WallpaperResult.Missing,
                home.writeWallpaper(Paper("a".repeat(64)), lock, 24, 48),
            )
            assertEquals(listOf(main, lock, lock), manager.targets)
        }
    }

    @Test
    fun levelsAdjustOnlyTheWindowAndCurrentMusicRange() {
        preview()
        val manager = home.getSystemService(android.media.AudioManager::class.java)
        val audio = shadowOf(manager)
        val stream = android.media.AudioManager.STREAM_MUSIC
        ui.runOnIdle {
            audio.setStreamMinVolume(2)
            audio.setStreamMaxVolume(12)
            audio.setStreamVolume(7)
            home.device.readAudio(true)
            home.open(Screen.ToolDetails, Tool.Sound.name)
        }
        ui.onNodeWithText("50%").assertIsDisplayed()
        fun adjust(label: String, value: Float) {
            ui.onNodeWithContentDescription(label, true).performSemanticsAction(
                androidx.compose.ui.semantics.SemanticsActions.SetProgress
            ) {
                it(value)
            }
        }
        adjust("Poziom głośności", 0f)
        assertEquals(2, manager.getStreamVolume(stream))
        adjust("Poziom głośności", .8f)
        assertEquals(10, manager.getStreamVolume(stream))
        val wired =
            org.robolectric.shadows.AudioDeviceInfoBuilder.newBuilder()
                .setType(android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
                .build()
        ui.runOnIdle { audio.addOutputDevice(wired, true) }
        ui.onNodeWithText("Podłączono słuchawki").assertIsDisplayed()
        ui.runOnIdle {
            audio.removeOutputDevice(wired, true)
            home.back()
            home.open(Screen.ToolDetails, Tool.Bright.name)
        }
        val system =
            android.provider.Settings.System.getString(
                home.contentResolver,
                android.provider.Settings.System.SCREEN_BRIGHTNESS,
            )
        adjust("Poziom jasności", .64f)
        ui.onNodeWithText("64%").assertIsDisplayed()
        capture("brightness")
        assertEquals(.64f, home.window.attributes.screenBrightness, .01f)
        ui.onNodeWithContentDescription("Używaj jasności telefonu").performClick()
        ui.runOnIdle {
            assertEquals(-1f, home.window.attributes.screenBrightness, .01f)
            assertEquals(
                system,
                android.provider.Settings.System.getString(
                    home.contentResolver,
                    android.provider.Settings.System.SCREEN_BRIGHTNESS,
                ),
            )
            assertEquals("Multimedia", home.device.output)
        }
    }

    @Test
    fun networkShortcutsOpenAndroidAndKeepToolsAvailable() {
        preview()
        ui.onNodeWithContentDescription("Narzędzia").performClick()
        val options =
            listOf(
                "Wi-Fi" to android.provider.Settings.Panel.ACTION_WIFI,
                "Bluetooth" to android.provider.Settings.ACTION_BLUETOOTH_SETTINGS,
                "Dane mobilne" to android.provider.Settings.ACTION_DATA_ROAMING_SETTINGS,
                "Tryb samolotowy" to android.provider.Settings.ACTION_AIRPLANE_MODE_SETTINGS,
            )
        for ((label, action) in options) {
            ui.onNodeWithContentDescription(label, useUnmergedTree = true).performTouchInput {
                click(center)
            }
            ui.runOnIdle {
                assertEquals(action, shadowOf(home).nextStartedActivity.action)
                assertEquals(Screen.Tools, home.layer?.screen)
                home.device.refresh()
            }
        }
        ui.onNodeWithContentDescription("Zamknij").performClick()
        ui.onNodeWithText("Szukaj").assertIsDisplayed()
    }
}
