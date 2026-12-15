package studio.retype.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * Motion tokens. Everything spatial is a spring (interruptible, physical);
 * only pure opacity/color fades use short tweens. No linear easing anywhere.
 */
object Motion {
    /** Settled, no overshoot: sheets, FAB morphs, selections. */
    fun <T> spatial(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 700f)

    /** Quick and settled: toolbar indicator, chips. */
    fun <T> snappy(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 900f)

    /** Gentle: large surfaces like page transitions. */
    fun <T> gentle(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 420f)

    /** Opacity / color. */
    fun <T> fade(duration: Int = 180): FiniteAnimationSpec<T> = tween(duration, easing = Emphasized)

    val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    val intOffsetSpatial = spring(dampingRatio = 1f, stiffness = 600f, visibilityThreshold = IntOffset(1, 1))
    val intSizeSpatial = spring(dampingRatio = 1f, stiffness = 600f, visibilityThreshold = IntSize(1, 1))
    val rectSpatial = spring(dampingRatio = 0.8f, stiffness = 320f, visibilityThreshold = Rect(.5f, .5f, .5f, .5f))
    val offsetSpatial = spring(dampingRatio = 0.8f, stiffness = 360f, visibilityThreshold = Offset(.5f, .5f))
}
