package studio.retype

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import studio.retype.data.RecentDoc
import studio.retype.ui.AppViewModel
import studio.retype.ui.screens.LibraryScreen
import studio.retype.ui.theme.RetypeTheme
import studio.retype.ui.theme.ThemeMode
import java.io.File

/** Renders animation frames on the PC (33 ms apart) so motion can be reviewed as a clip. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h852dp-xxhdpi")
class DesignFrames {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun frames(name: String, count: Int, seed: Boolean) {
        val app = ApplicationProvider.getApplicationContext<RetypeApplication>()
        if (seed) {
            val now = System.currentTimeMillis()
            val docs = listOf(
                RecentDoc("a", null, "Physics Lab Report 3 – Simple Pendulum.pdf", 6, 812_000, now - 25 * 60_000, 4, false),
                RecentDoc("b", null, "MH2301 Assignment 2.pdf", 12, 2_400_000, now - 3 * 3_600_000, 0, false),
                RecentDoc("c", null, "Internship Offer Letter.pdf", 2, 190_000, now - 26 * 3_600_000, 1, false),
                RecentDoc("d", null, "Scan 12 Dec 2026, 18.40.pdf", 3, 1_100_000, now - 3 * 86_400_000, 0, false),
                RecentDoc("e", null, "Fee Receipt Semester 5.pdf", 1, 96_000, now - 9 * 86_400_000, 2, false),
            )
            val f = app.library.javaClass.getDeclaredField("_recents").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            (f.get(app.library) as MutableStateFlow<List<RecentDoc>>).value = docs
        }
        val dir = File(System.getProperty("user.dir"), "build/design-frames/$name").apply { deleteRecursively(); mkdirs() }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            RetypeTheme(ThemeMode.Light) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { LibraryScreen(AppViewModel(app)) }
            }
        }
        val view = rule.activity.window.decorView
        repeat(count) { i ->
            rule.mainClock.advanceTimeBy(33)
            val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            rule.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
            File(dir, "%03d.png".format(i)).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun libraryEntrance() = frames("library-entrance", 40, seed = true)
    @Test fun emptyFloat() = frames("empty-float", 134, seed = false)
}
