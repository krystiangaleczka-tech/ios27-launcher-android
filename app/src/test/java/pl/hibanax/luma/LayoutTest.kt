package pl.hibanax.luma

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class LayoutTest {
    private val apps = (1..48).map { "0/test.App$it" }
    private val start = Layout().reconcile(apps, apps.takeLast(4)).verified()

    @Test
    fun startHasTwoWidgetsFourRowsAndSeparateDock() {
        assertEquals(4, start.tiles.count { it.page == DOCK })
        assertEquals(2, start.tiles.count { it.page == "one" && it.cards.isNotEmpty() })
        assertEquals(16, start.tiles.count { it.page == "one" && it.isApp })
        // Every app has a place: 4 in the dock, 16 + 24 + 4 on three pages.
        assertEquals(3, start.pages.size)
        assertEquals(apps.toSet(), start.tiles.flatMap { it.apps }.toSet())
        assertSame(start, start.insert(Tile(apps = listOf("extra")), DOCK))
        assertEquals(4, start.insert(Tile.card(Card.Calendar, 4, 6)).verified().pages.size)
    }

    @Test
    fun fillPutsOnlyAppsWithoutAPlaceOntoTheNewPageAndBeyond() {
        val gone = start.tiles.filter { it.isApp && it.page != DOCK }.take(30)
        val trimmed = gone.fold(start) { s, t -> s.remove(t) }
        val fresh = trimmed.addPage()
        val page = fresh.pages.last()
        val keys = gone.map { it.apps.single() }
        val s = fresh.fill(keys + apps.first(), page).verified()
        assertEquals(apps.toSet(), s.tiles.flatMap { it.apps }.toSet())
        assertEquals(keys.take(24), s.tiles.filter { it.page == page }.sortedBy { it.slot }.map { it.apps.single() })
        assertEquals(fresh.pages.size + 1, s.pages.size)
        assertEquals(keys.drop(24), s.tiles.filter { it.page == s.pages.last() }.sortedBy { it.slot }.map { it.apps.single() })
    }

    @Test
    fun arrangeLaysEveryAppOutAgainAndKeepsDockFoldersAndWidgets() {
        val icons = start.tiles.filter { it.isApp && it.page == "one" }
        val folder = start.drop(icons[1].id, icons[0].page, icons[0].slot).verified()
        val dock = folder.tiles.filter { it.page == DOCK }
        val widgets = folder.tiles.filter { it.cards.isNotEmpty() }
        val box = folder.tiles.single { it.folder != null }
        val more = apps + (1..30).map { "0/extra.App$it" }
        val order = more.reversed()
        val s = folder.arrange(order).verified()
        assertEquals(dock, s.tiles.filter { it.page == DOCK })
        assertEquals(widgets, s.tiles.filter { it.cards.isNotEmpty() })
        assertEquals(box, s.tiles.single { it.folder != null })
        assertEquals(more.toSet(), s.tiles.flatMap { it.apps }.toSet())
        // Page one first, in the order given, filling the cells the widgets and folder leave.
        val first = s.tiles.filter { it.page == s.pages.first() && it.isApp }.sortedBy { it.slot }
        val expected = order.filterNot { k -> dock.any { k in it.apps } || k in box.apps }
        assertEquals(expected.take(first.size), first.map { it.apps.single() })
        assertEquals(s.pages.first(), s.current)
        // As many pages as needed, none empty.
        assertTrue(s.pages.all { p -> s.tiles.any { it.page == p } })
    }

    @Test
    fun noSilentReinstallationOfRemovedIcons() {
        val x = start.tiles.first { it.isApp }
        val s = start.remove(x).copy(autoAdd = true).reconcile(apps + "new", emptyList())
        assertFalse(s.tiles.any { it.apps == x.apps })
        assertTrue(s.tiles.any { "new" in it.apps })
        assertEquals(s, s.reconcile(listOf("new"), emptyList()))
    }

    @Test
    fun tenItemFolderAndRemovalOfLast() {
        val icons = start.tiles.filter { it.isApp && it.page == "one" }
        val first = icons.first()
        var s = start
        for (t in icons.drop(1).take(9)) s = s.drop(t.id, first.page, first.slot).verified()
        val f = s.tiles.first { it.id == first.id }
        assertEquals(10, f.apps.size)
        s = s.replace(f.copy(folder = "Łódź"))
        for (key in f.apps) s = s.extract(s.tiles.first { it.id == first.id }, key).verified()
        assertFalse(s.tiles.any { it.folder != null })
        assertEquals(start.tiles.flatMap { it.apps }.sorted(), s.tiles.flatMap { it.apps }.sorted())
    }

    @Test
    fun mixedOperationsPreserveContentsAndReload() {
        var s = start
        val random = Random(27)
        repeat(250) { n ->
            val t = s.tiles.filter { it.page != TODAY }.random(random)
            s =
                when (n % 6) {
                    0 -> s.copy(pages = s.pages.reversed())
                    1 ->
                        s.update(
                            s.profile.copy(
                                look =
                                    Look(large = n % 3 == 1, hue = n.toFloat(), style = Style.Tint)
                            )
                        )
                    2 ->
                        s.tiles.find { it.folder != null }?.let { s.extract(it, it.apps.first()) }
                            ?: s
                    3 -> s.select(s.pages.random(random))
                    else -> s.drop(t.id, s.pages.random(random), random.nextInt(-2, 26))
                }.verified()
            assertEquals(
                start.tiles.flatMap { it.apps }.sorted(),
                s.tiles.flatMap { it.apps }.sorted(),
            )
            assertEquals(start.tiles.flatMap { it.cards }.size, s.tiles.flatMap { it.cards }.size)
            assertEquals(s, decodeLayout(json.encodeToString(s).encodeToByteArray()))
        }
    }

    @Test
    fun corruptOrOverlappingStateIsRejected() {
        val corrupt =
            listOf(
                start.copy(pages = emptyList()),
                start.copy(tiles = start.tiles + start.tiles.first()),
                start.copy(tiles = start.tiles + Tile(apps = listOf("other"))),
                start.copy(active = "missing"),
                start.update(start.profile.copy(hidden = start.pages.toSet())),
                start.update(start.profile.copy(pairing = Pairing(home = Paper("../unsafe")))),
            )
        corrupt.forEach { assertThrows(IllegalArgumentException::class.java) { it.verified() } }
        assertThrows(IllegalArgumentException::class.java) { decodeLayout("{".encodeToByteArray()) }
    }

    @Test
    fun portableBackupForgetsBoundIdsAndUsage() {
        val s =
            start
                .addPage()
                .insert(Tile.card(Card.Host).copy(provider = "p/X", widgetId = 78))
                .copy(timer = 100L, recent = apps.take(2))
        val copy = decodeLayout(json.encodeToString(s).encodeToByteArray(), external = true)
        assertTrue(copy.tiles.any { it.host && it.widgetId == null && it.provider == "p/X" })
        assertTrue(copy.recent.isEmpty())
        assertEquals(0L, copy.timer)
    }

    @Test
    fun polishAndFocus() {
        assertEquals("lodz", "ŁÓDŹ".indexKey())
        assertEquals("zazolc gesla jazn", "Zażółć gęślą jaźń".indexKey())
        val p = Profile("work", "Praca", hidden = setOf("one"))
        val s = start.copy(profiles = start.profiles + p, active = p.id, until = 100)
        assertEquals(start.pages[1], s.current)
        assertEquals("one", s.expire(100).current)
    }

    @Test
    fun importIsExplicitAndChecksSchema() {
        for (invalid in listOf("{}", "{\"version\":1}", json.encodeToString(Layout()))) {
            assertThrows(IllegalArgumentException::class.java) {
                decodeLayout(invalid.encodeToByteArray(), external = true)
            }
        }
        val state =
            start.copy(controls = start.controls.reversed(), timer = 313, recent = apps.take(4))
        val copy =
            decodeLayout(json.encodeToString(state.portable()).encodeToByteArray(), external = true)
        assertEquals(state.portable(), copy)
    }

    @Test
    fun stackIndexAndTemporaryComponentsSurviveReload() {
        val cards = start.tiles.filter { it.page == "one" && it.cards.isNotEmpty() }
        val combined = start.drop(cards[0].id, "one", cards[1].slot)
        val stack = combined.tiles.single { it.cards.size == 2 }
        val edited = combined.replace(stack.copy(index = 1))
        val restored = decodeLayout(json.encodeToString(edited).encodeToByteArray())
        assertEquals(cards.first().card, restored.tiles.first { it.id == stack.id }.card)
        assertEquals(restored.tiles, restored.reconcile(apps.drop(12), emptyList()).tiles)
    }

    @Test
    fun stackReorderAndDetachKeepTheSelectedInstance() {
        for (page in listOf("one", TODAY)) {
            val a = Tile.card(Card.Clock, page = page)
            val b = Tile.card(Card.Calendar, page = page, slot = 2)
            val c = Tile.card(Card.Battery, page = page, slot = 8)
            val start = Layout(tiles = listOf(a, b, c))
            val joined = start.drop(b.id, page, a.slot).drop(c.id, page, a.slot).verified()
            val stack = joined.tiles.single()
            assertEquals(listOf(Card.Clock, Card.Calendar, Card.Battery), stack.cards)
            val changed = stack.moveCard(0, 2).moveCard(1, 0)
            assertEquals(listOf(Card.Battery, Card.Calendar, Card.Clock), changed.cards)
            assertEquals(Card.Clock, changed.card)
            val split = joined.replace(changed).separate(a.id, 1).verified()
            val restored = decodeLayout(json.encodeToString(split).encodeToByteArray())
            assertEquals(split, restored)
            assertTrue(restored.tiles.all { it.page == page })
            assertEquals(Card.Clock, restored.tiles.first { it.id == a.id }.card)
            assertEquals(Card.Calendar, restored.tiles.first { it.id != a.id }.card)
        }
    }

    @Test
    fun stackKeepsPhotoWithItsOwnCard() {
        val pic = Tile.card(Card.Photo).copy(photo = "b".repeat(64))
        val clock = Tile.card(Card.Clock, slot = 2)
        val stack = Layout(tiles = listOf(pic, clock)).drop(pic.id, "one", clock.slot).verified()
        assertEquals(pic.photo, stack.tiles.single().photo)
        assertFalse(stack.tiles.single().accepts(Tile.card(Card.Photo)))
        val split = stack.separate(clock.id, 1).verified()
        assertEquals(pic.photo, split.tiles.single { it.card == Card.Photo }.photo)
        assertNull(split.tiles.single { it.card == Card.Clock }.photo)
    }

    @Test
    fun timerPreservesPauseAndDoesNotReviveAfterExpiry() {
        val active = start.startTimer(1000L, 120000L)
        assertEquals(120000L, active.remaining(1000L))
        val paused = active.pauseOrResume(31000L)
        val restored = decodeLayout(json.encodeToString(paused).encodeToByteArray()).expire(600000L)
        assertEquals(90000L, restored.remaining(600000L))
        val running = restored.extendTimer(600000L).pauseOrResume(600000L)
        assertEquals(150000L, running.remaining(600000L))
        assertEquals(180000L, running.timerDuration)
        assertEquals(start, running.expire(750000L))
        assertEquals(start, running.extendTimer(760000L).expire(760000L))
        assertEquals(start, start.startTimer(1000L, MAX_TIMER + 1))
        assertEquals(start, restored.portable())
        assertThrows(IllegalArgumentException::class.java) {
            running.copy(pausedMillis = 30).verified()
        }
        val former =
            json
                .encodeToString(active)
                .replace("\"pausedMillis\":0,", "")
                .replace("\"timerDuration\":120000,", "")
        val upgraded = decodeLayout(former.encodeToByteArray())
        assertEquals(120000L, upgraded.remaining(1000L))
        assertEquals(0L, upgraded.timerDuration)
    }

    @Test
    fun completeBackupIncludesFoldersStacksProfilesAndOnlyProviderNames() {
        val folder = Tile(slot = 0, apps = apps.take(3), folder = "Dom")
        val stack =
            Tile.card(Card.Clock, slot = 1)
                .copy(cards = listOf(Card.Calendar, Card.Clock), index = 1)
        val host =
            Tile.card(Card.Host, page = TODAY)
                .copy(provider = "test.widget/Forecast", widgetId = 142)
        val layout =
            Layout(
                    initialized = true,
                    tiles = listOf(folder, stack, host),
                    pages = listOf("one", "extra"),
                    profiles =
                        listOf(
                            Profile(),
                            Profile(
                                "work",
                                "Praca",
                                last = "extra",
                                look =
                                    Look(
                                        still = true,
                                        iconChoices = mapOf(apps.first() to Emblem.Mail),
                                    ),
                                hidden = setOf("one"),
                            ),
                        ),
                    active = "work",
                    known = apps.toSet(),
                    recent = apps.take(4),
                    alertStyle = 2,
                )
                .startTimer(500, 40000)
                .pauseOrResume(1000)
        val copy = decodeLayout(json.encodeToString(layout).encodeToByteArray(), external = true)
        assertEquals(layout.portable(), copy)
        assertEquals(folder, copy.tiles[0])
        assertEquals(stack, copy.tiles[1])
        assertEquals(host.copy(widgetId = null), copy.tiles[2])
        assertEquals("extra", copy.current)
        assertEquals(Emblem.Mail, copy.profile.look.iconChoices[apps.first()])
        assertEquals(0L, copy.remaining(1000L))
        assertTrue(copy.recent.isEmpty())
    }

    @Test
    fun desktopRhythmFollowsR01() {
        // Fractions of the visible screen measured on R01 (plan, p. 5).
        val h = 915f
        val m = homeMetrics(412.dp, h.dp, 0.dp, 0.dp, large = false)
        fun frac(v: Dp) = v.value / h
        // R01 starts at 9.3%; the grid is lifted by LIFT and keeps the R01 row pitch.
        assertEquals(.093f, frac(m.gridTop + LIFT), .004f)
        assertEquals(112f / 966f, frac(m.row), .004f)
        assertEquals(.801f, frac(m.searchTop), .006f)
        assertEquals(.036f, frac(m.searchHeight), .003f)
        assertEquals(.858f, frac(m.dockTop), .006f)
        assertEquals(.128f, frac(m.dockHeight), .004f)
        assertEquals(.164f, m.icon.value / 412f, .003f)
        // System bars move the frame, the icons keep their width.
        val bars = homeMetrics(412.dp, h.dp, 48.dp, 24.dp, large = false)
        assertTrue(bars.gridTop >= 58.dp && bars.dockTop + bars.dockHeight <= (h - 24).dp)
        assertEquals(m.icon.value, bars.icon.value, .5f)
        assertTrue(bars.searchTop + bars.searchHeight <= bars.dockTop)
        assertTrue(m.gridBottom < m.searchTop)
    }

    @Test
    fun landscapeUsesWideGrid() {
        val m = homeMetrics(891.dp, 411.dp, 24.dp, 16.dp, large = false)
        assertTrue(m.landscape)
        assertTrue(m.gridWidth > 800.dp && m.width <= 460.dp)
        assertTrue(m.icon >= 48.dp && m.icon + 16.dp <= m.row)
        assertTrue(m.gridBottom <= m.searchTop && m.searchTop + m.searchHeight <= m.dockTop)
        assertTrue(m.dockTop + m.dockHeight <= 411.dp)
    }
}
