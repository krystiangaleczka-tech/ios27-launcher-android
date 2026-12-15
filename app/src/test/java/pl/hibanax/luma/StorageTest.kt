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
}
