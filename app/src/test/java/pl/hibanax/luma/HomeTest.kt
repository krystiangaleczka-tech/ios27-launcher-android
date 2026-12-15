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
        listOf(
                "Telefon",
                "Internet",
                "Wiadomości",
                "Muzyka",
                "Aparat",
                "Galeria",
                "Kalendarz",
                "Mapy",
                "Zegar",
                "Notatki",
                "Łódź",
                "Dysk",
                "Kontakty",
                "Sklep",
                "Pliki",
                "Radio",
                "Aplikacja",
                "Poczta",
                "Pogoda",
                "Zdrowie",
                "Wideo",
                "Album",
                "Książki",
            )
            .forEachIndexed { n, label ->
                val activity =
                    ActivityInfo().apply {
                        packageName =
                            "demo." +
                                listOf(
                                        "dialer",
                                        "browser",
                                        "messages",
                                        "music",
                                        "camera",
                                        "gallery",
                                        "calendar",
                                        "maps",
                                        "clock",
                                        "note",
                                    )
                                    .getOrElse(n) { "p$n" }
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
        assertEquals(23, launcher.getActivityList(null, user).size)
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
        ui.onNodeWithContentDescription("Łódź").assertExists()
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

    @Test
    fun iconMatrix() {
        preview()
        val before = home.state
        val tiles =
            before.tiles.filter { it.isApp && (it.page == before.current || it.page == DOCK) }
        assertEquals(20, tiles.size)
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
            assertEquals(before.tiles, home.state.tiles)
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
}
