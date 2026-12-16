package pl.hibanax.luma

import org.junit.Assert.*
import org.junit.Test

class IconSetTest {
    @Test
    fun exactPackagesOnly() {
        val packages = Emblem.entries.flatMap { it.packages.toList() }
        assertEquals(packages.size, packages.distinct().size)
        for (art in Emblem.entries) for (pkg in art.packages) assertEquals(art, Emblem.match(pkg))
        assertEquals(Emblem.Phone, Emblem.match("com.samsung.android.dialer"))
        assertEquals(Emblem.Camera, Emblem.match("com.sec.android.app.camera"))
        assertEquals(Emblem.Clock, Emblem.match("com.google.android.deskclock"))
        for (pkg in
            listOf("other.phone", "com.android.settings.mail", "photos", "com.spotify.music")) {
            assertNull(Emblem.match(pkg))
        }
    }

    @Test
    fun perComponentSelectionSurvivesBackupAndDoesNotPaintOtherStyles() {
        val pkg = "com.android.settings"
        val personal = "0/$pkg/.Settings"
        val work = "12/$pkg/.Settings"
        val other = "0/$pkg/.Other"
        val choice = Look().choose(personal, Emblem.Files).choose(work, null)
        val state = Layout().reconcile(listOf(personal, other), emptyList())
        val copy = state.update(state.profile.copy(look = choice)).portable()
        val restored =
            decodeLayout(json.encodeToString(copy).encodeToByteArray(), external = true)
                .profile
                .look
        assertEquals(Emblem.Files, restored.emblem(personal, pkg))
        assertNull(restored.emblem(work, pkg))
        assertEquals(Emblem.Settings, restored.emblem(other, pkg))
        assertEquals(Emblem.Settings, restored.choose(personal, null, true).emblem(personal, pkg))
        assertNull(restored.copy(lumaIcons = false).emblem(personal, pkg))
        for (mode in Style.entries - Style.Normal) assertNull(
            restored.copy(style = mode).emblem(personal, pkg)
        )
    }

    @Test
    fun previousLookDefaultsToFullColorAndKeepsSavedStyle() {
        val original = Layout().reconcile(listOf("test"), emptyList())
        for (style in Style.entries) {
            val state = original.update(original.profile.copy(look = Look(style = style)))
            val serialized =
                json
                    .encodeToString(state)
                    .replace("\"lumaIcons\":true,", "")
                    .replace("\"iconChoices\":{},", "")
            assertFalse("lumaIcons" in serialized)
            val read = decodeLayout(serialized.encodeToByteArray())
            assertEquals(state, read)
            assertEquals(style, read.profile.look.style)
        }
    }
}
