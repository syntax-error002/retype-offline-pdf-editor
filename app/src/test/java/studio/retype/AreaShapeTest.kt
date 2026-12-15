package studio.retype

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test
import studio.retype.pdf.NRect
import studio.retype.pdf.TextRun
import studio.retype.pdf.blockText
import studio.retype.ui.screens.areaShape
import studio.retype.ui.screens.runsInside

class AreaShapeTest {
    private fun run(id: Int, t: String, l: Float, top: Float, r: Float, editable: Boolean = true) =
        TextRun(id, 0, t, NRect(l, top, r, top + .02f), "Arial", "Arial", 11f, 0, editable, null, false, false, false, false)

    private val runs = listOf(run(1, "one", .1f, .10f, .5f), run(2, "two", .1f, .13f, .5f), run(3, "three", .1f, .16f, .5f), run(4, "far", .6f, .5f, .9f))

    @Test fun straightDragMakesBoxBetweenItsEnds() {
        val pts = (0..20).map { Offset(50f + it * 20f, 90f + it * 3.5f) }     // a diagonal swipe, 1000x1000 px page
        val shape = areaShape(pts, 1000f, 1000f)
        assertEquals(4, shape.size)
        assertEquals(listOf(1, 2), runsInside(runs, shape).map { it.id })
    }

    @Test fun loopIsALasso() {
        val pts = (0 until 40).map { a -> val t = a / 40.0 * 2 * Math.PI
            Offset((300 + 260 * Math.cos(t)).toFloat(), (140 + 60 * Math.sin(t)).toFloat()) }
        val shape = areaShape(pts, 1000f, 1000f)
        assertEquals(40, shape.size)
        assertEquals(listOf(1, 2, 3), runsInside(runs, shape).map { it.id })
    }

    @Test fun lockedLinesAreSkipped() {
        val box = listOf(Offset(0f, 0f), Offset(1f, 0f), Offset(1f, 1f), Offset(0f, 1f))
        assertEquals(listOf(1, 2, 4), runsInside(runs.mapIndexed { i, r -> if (i == 2) r.copy(editable = false) else r }, box).map { it.id })
    }

    @Test fun paragraphJoinsListKeepsRows() {
        val prose = listOf(run(1, "The pendulum was released from a small", .1f, .1f, .5f),
            run(2, "angle and timed over twenty full swings", .1f, .13f, .5f), run(3, "with a stopwatch.", .1f, .16f, .3f))
        assertEquals("The pendulum was released from a small angle and timed over twenty full swings with a stopwatch.", blockText(prose))
        val list = listOf(run(1, "Name: Asha", .1f, .1f, .3f), run(2, "Roll: 21", .1f, .13f, .25f))
        assertEquals("Name: Asha\nRoll: 21", blockText(list))
    }
}
