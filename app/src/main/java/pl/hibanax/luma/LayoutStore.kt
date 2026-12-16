package pl.hibanax.luma

import android.util.AtomicFile
import java.io.File
import java.util.concurrent.Executors
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

internal val json = Json { encodeDefaults = true }

internal fun decodeLayout(bytes: ByteArray, external: Boolean = false): Layout {
    require(bytes.size <= MAX_LAYOUT)
    val raw = bytes.decodeToString(throwOnInvalidSequence = true)
    val tree = json.parseToJsonElement(raw).jsonObject
    require(tree.keys.containsAll(listOf("version", "pages", "tiles", "profiles", "initialized")))
    val parsed = json.decodeFromJsonElement(Layout.serializer(), tree)
    if (external) require(parsed.initialized)
    return (if (external) parsed.portable() else parsed).verified()
}

internal const val MAX_LAYOUT = 2 * 1024 * 1024

class LayoutStore(dir: File) {
    private val current = AtomicFile(File(dir, "layout.json"))
    private val previous = AtomicFile(File(dir, "previous.json"))
    private var lastGood: ByteArray? = null
    var recovered = false
        private set

    @Volatile
    var unreadable = false
        private set

    fun load(): Layout =
        writer
            .submit<Layout> {
                for (f in listOf(current, previous)) {
                    if (!f.baseFile.exists() && !File(f.baseFile.path + ".bak").exists()) continue
                    runCatching {
                        val data = f.readFully()
                        val layout = decodeLayout(data)
                        lastGood = data
                        return@submit layout
                    }
                        .onFailure { recovered = true }
                }
                unreadable = recovered
                Layout()
            }
            .get()

    private fun persist(layout: Layout) {
        val bytes = json.encodeToString(layout.verified()).encodeToByteArray()
        require(bytes.size <= MAX_LAYOUT)
        lastGood?.let { previous.writeBytes(it) }
        current.writeBytes(bytes)
        lastGood = bytes
    }

    fun save(
        layout: Layout,
        replaceCorrupt: Boolean = false,
        onSaved: () -> Unit = {},
        onFailure: () -> Unit,
    ) {
        if (unreadable && !replaceCorrupt) return
        writer.execute {
            runCatching { persist(layout) }
                .onSuccess {
                    if (replaceCorrupt) unreadable = false
                    onSaved()
                }
                .onFailure { onFailure() }
        }
    }

    private fun AtomicFile.writeBytes(bytes: ByteArray) {
        val out = startWrite()
        try {
            out.write(bytes)
            finishWrite(out)
        } catch (e: Exception) {
            failWrite(out)
            throw e
        }
    }

    companion object {
        // Serialize across activity recreation too.
        private val writer = Executors.newSingleThreadExecutor()
    }
}
