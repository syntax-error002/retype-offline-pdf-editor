package studio.retype

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import studio.retype.data.RecentDoc
import studio.retype.pdf.FontReport
import studio.retype.pdf.FormatIssue
import studio.retype.pdf.NRect
import studio.retype.pdf.TextRun
import studio.retype.ui.AppViewModel
import studio.retype.ui.EditMode
import studio.retype.ui.screens.EditDock
import studio.retype.ui.screens.LibraryScreen
import studio.retype.ui.screens.TextEditPanel
import studio.retype.ui.screens.TopBar
import studio.retype.ui.theme.RetypeTheme
import studio.retype.ui.theme.ThemeMode
import java.io.File

/** Renders key screens to PNG on the PC for design review. Run: gradlew :app:testDebugUnitTest --tests studio.retype.DesignShots */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h852dp-xxhdpi")
class DesignShots {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val out = File(System.getProperty("user.dir"), "build/design-shots").apply { mkdirs() }

    private fun shoot(name: String, dark: Boolean = false, act: (() -> Unit)? = null, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            RetypeTheme(if (dark) ThemeMode.Dark else ThemeMode.Light) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
            }
        }
        rule.mainClock.advanceTimeBy(2000)
        act?.let { it(); rule.mainClock.advanceTimeBy(2000) }
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun seedLibrary(app: RetypeApplication) {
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

    @Test fun libraryFilled() {
        val app = ApplicationProvider.getApplicationContext<RetypeApplication>()
        seedLibrary(app)
        shoot("library-light") { LibraryScreen(AppViewModel(app)) }
    }

    @Test fun libraryFilledDark() {
        val app = ApplicationProvider.getApplicationContext<RetypeApplication>()
        seedLibrary(app)
        shoot("library-dark", dark = true) { LibraryScreen(AppViewModel(app)) }
    }

    @Test fun libraryEmpty() {
        val app = ApplicationProvider.getApplicationContext<RetypeApplication>()
        shoot("library-empty") { LibraryScreen(AppViewModel(app)) }
    }

    private val run = TextRun(3, 0, "Time period of oscillation T = 1.42 s", NRect(.1f, .3f, .7f, .32f),
        "Times New Roman", "ABCDEF+TimesNewRomanPSMT", 12f, 0x111111, true, null, false, false, true, false)

    @Composable private fun EditorChrome(panel: @Composable () -> Unit) {
        Column(Modifier.fillMaxSize()) {
            TopBar("Physics Lab Report 3 – Simple Pendulum", 4, true, false, {}, {}, {}, {})
            // stand-in for the page canvas
            Box(Modifier.weight(1f).fillMaxWidth().background(RetypeTheme.colors.canvas), contentAlignment = Alignment.Center) {
                Box(Modifier.width(300.dp).height(420.dp).background(Color.White))
            }
            panel()
        }
    }

    private val block = studio.retype.ui.Selection.Block(0, listOf(
        TextRun(10, 0, "The pendulum was released from a small angle and", NRect(.1f, .40f, .9f, .42f), "Times New Roman", "Times-Roman", 11f, 0x111111, true, null, false, false, true, false),
        TextRun(11, 0, "timed over twenty swings with a stopwatch to cut", NRect(.1f, .425f, .9f, .445f), "Times New Roman", "Times-Roman", 11f, 0x111111, true, null, false, false, true, false),
        TextRun(12, 0, "the reaction error in every reading we took.", NRect(.1f, .45f, .7f, .47f), "Times New Roman", "Times-Roman", 11f, 0x111111, true, null, false, false, true, false),
    ), listOf(.08f, .39f, .92f, .39f, .92f, .48f, .08f, .48f))

    @Test fun editorBlockPanel() = shoot("editor-block-panel", act = {
        rule.onNode(androidx.compose.ui.test.hasSetTextAction())
            .performTextReplacement("We timed twenty swings with a stopwatch and averaged three trials, which cuts the human reaction error a great deal.")
    }) {
        EditorChrome {
            studio.retype.ui.screens.BlockEditPanel(block,
                FontReport(true, "Times New Roman", 100, "", 1f, listOf(studio.retype.pdf.FormatIssue(studio.retype.pdf.FormatIssue.Kind.Wraps,
                    "Wraps onto 1 more line · 4 lines below move down 14 pt", blocking = false))),
                false, false, {}, { _, _ -> }, {}, {})
        }
    }

    @Test fun editorDock() = shoot("editor-dock") {
        EditorChrome { EditDock(EditMode.Text, 4, {}, {}) }
    }

    @Test fun editorPanelMatch() = shoot("editor-panel-match") {
        EditorChrome {
            TextEditPanel(run, FontReport(true, "Times New Roman", 100, "", 1f), false, true, {}, { _, _, _ -> }, { _, _, _, _ -> },
                onDelete = {}, onClose = {})
        }
    }

    @Test fun editorPanelBreaks() = shoot("editor-panel-breaks", act = {
        rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextReplacement("Time period of oscillation T = 1.4206 s")
    }) {
        EditorChrome {
            TextEditPanel(run.copy(text = "Time period of oscillation T = 1.42 s"),
                FontReport(false, "Noto Serif", 82, "", 1.06f, listOf(
                    FormatIssue(FormatIssue.Kind.FontChanged, "Font changes: Times New Roman → Noto Serif"),
                    FormatIssue(FormatIssue.Kind.BreaksJustify, "Justified line now overshoots the right edge"),
                )), false, true, {}, { _, _, _ -> }, { _, _, _, _ -> }, onDelete = {}, onClose = {})
        }
    }
}
