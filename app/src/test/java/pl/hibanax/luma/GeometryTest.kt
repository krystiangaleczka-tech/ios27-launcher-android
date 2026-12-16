package pl.hibanax.luma

import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Test

class GeometryTest {
    @Test
    fun centredAndInsetCamerasLeaveBothSidesOfThePillClear() {
        for (hole in
            listOf(
                DpRect(194.dp, 0.dp, 218.dp, 32.dp),
                DpRect(192.dp, 8.dp, 212.dp, 28.dp),
                DpRect(201.dp, 6.dp, 225.dp, 30.dp),
            )) {
            val frame = measureIsland(412.dp, 915.dp, 38.dp, hole)
            assertEquals((hole.right + hole.left) / 2, frame.x)
            assertTrue(frame.top >= 0.dp && frame.top <= hole.top)
            assertTrue(frame.top + frame.height >= hole.bottom)
            assertTrue(frame.gap > hole.right - hole.left)
            assertTrue(frame.width(true, false) > frame.width(false, false))
            assertTrue(frame.split)
            val split = frame.width(true, true)
            assertTrue(frame.x - split / 2 >= 64.dp)
            assertTrue(frame.x + split / 2 + 51.dp <= 348.dp)
        }
    }

    @Test
    fun wideNotchAndSideCamerasUseTheSafeRow() {
        for (hole in
            listOf(
                DpRect(0.dp, 0.dp, 26.dp, 32.dp),
                DpRect(84.dp, 0.dp, 236.dp, 36.dp),
                DpRect(280.dp, 5.dp, 308.dp, 33.dp),
            )) {
            val frame = measureIsland(320.dp, 720.dp, 40.dp, hole)
            assertEquals(160.dp, frame.x)
            assertTrue(frame.top >= 40.dp)
            assertTrue(frame.top + frame.height < 88.dp)
            assertFalse(frame.split)
        }
    }

    @Test
    fun systemBarsAndButtonsLeaveFirstRowAndDockReachable() {
        for ((w, h) in listOf(320 to 640, 360 to 780, 412 to 915, 480 to 960)) {
            for (top in listOf(0, 24, 48, 62)) for (bottom in listOf(0, 24, 48)) {
                for (large in listOf(false, true)) {
                    val m = homeMetrics(w.dp, h.dp, top.dp, bottom.dp, large)
                    assertTrue(m.gridTop >= top.dp + 48.dp)
                    assertTrue(m.icon <= m.row)
                    assertTrue(m.gridBottom <= m.searchTop)
                    assertTrue(m.searchTop + m.searchHeight <= m.dockTop)
                    assertTrue(m.dockTop + m.dockHeight <= h.dp - bottom.dp)
                }
            }
        }
        val idle = measureIsland(412.dp, 915.dp, 0.dp, null)
        assertEquals(.317f, idle.width(false, false).value / 412f, .001f)
        assertEquals(.564f, idle.width(true, false).value / 412f, .001f)
        assertEquals(.014f, idle.top.value / 915f, .001f)
    }

    @Test
    fun pageDotsAlwaysIncludeTheCurrentPage() {
        for (count in 1..256) for (i in 1..count) {
            val dots = indicatorRange(i, count)
            assertTrue(i in dots)
            assertTrue(dots.first >= 1 && dots.last <= count)
            assertEquals(minOf(count, 12), dots.count())
        }
    }

    @Test
    fun existingLayoutsKeepTheirWallpaperAndUseHiddenPanelsByDefault() {
        val old =
            Layout(initialized = true)
                .update(Profile(pairing = Pairing(home = Paper("dusk"), lock = Paper("sand"))))
        val legacy =
            json.encodeToString(old).replace(",\"captions\":\"Auto\",\"panelButtons\":false", "")
        assertFalse("panelButtons" in legacy)
        val restored = decodeLayout(legacy.encodeToByteArray(), external = true)
        assertEquals(old.profile, restored.profile)
        assertEquals("pearl", Layout().profile.pairing.home.source)
    }
}
