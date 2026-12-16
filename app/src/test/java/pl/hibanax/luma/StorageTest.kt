package pl.hibanax.luma

import java.io.File
import org.junit.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class StorageTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun partialWriteAndCorruptFile() {
        val dir = folder.root
        val store = LayoutStore(dir)
        val a = Layout().addPage()
        val b = a.addPage()
        store.save(a) { error("save") }
        store.save(b) { error("save") }
        Assert.assertEquals(b, LayoutStore(dir).load())
        File(dir, "layout.json.new").writeText("{")
        Assert.assertEquals(b, LayoutStore(dir).load())
        File(dir, "layout.json").writeText("broken")
        val recovering = LayoutStore(dir)
        Assert.assertEquals(a, recovering.load())
        Assert.assertTrue(recovering.recovered)
    }

    @Test
    fun unreadableFilesStayUntouchedUntilAConfirmedRestore() {
        val dir = folder.root
        val files = listOf("layout.json", "previous.json").map { File(dir, it) }
        files.forEach { it.writeText("broken") }
        val store = LayoutStore(dir)
        Assert.assertEquals(Layout(), store.load())
        Assert.assertTrue(store.unreadable)
        store.save(Layout(initialized = true)) { error("save") }
        Assert.assertEquals(Layout(), LayoutStore(dir).load())
        Assert.assertTrue(files.all { it.readText() == "broken" })
        val restored = Layout(initialized = true).addPage("restored")
        store.save(restored, replaceCorrupt = true) { error("save") }
        Assert.assertEquals(restored, LayoutStore(dir).load())
        Assert.assertFalse(store.unreadable)
    }

    @Test
    fun localRestoreRetainsOnlyTheSameLiveWidgetAndNeverRestoresOldHistory() {
        val card = Tile.card(Card.Host).copy(provider = "p/X", widgetId = 11)
        val active = Layout(initialized = true, tiles = listOf(card), recent = listOf("new"))
        val previous = active.copy(recent = listOf("private")).startTimer(123, 70000)
        val result = active.recoverFrom(previous, 234) { true }
        Assert.assertEquals(active, result)
        Assert.assertNull(active.recoverFrom(previous, 234) { false }.tiles.single().widgetId)
        for (replacement in
            listOf(
                card.copy(widgetId = 12),
                card.copy(provider = "p/Y"),
                card.copy(id = "other"),
            )) {
            val changed = active.copy(tiles = listOf(replacement))
            Assert.assertNull(changed.recoverFrom(previous, 234) { true }.tiles.single().widgetId)
        }
    }
}
