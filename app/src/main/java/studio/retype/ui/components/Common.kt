package studio.retype.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val LocalHapticsEnabled = staticCompositionLocalOf { true }

enum class Haptic { Tick, Confirm, Reject, Long }

@Composable
fun rememberHaptics(): (Haptic) -> Unit {
    val hf = LocalHapticFeedback.current
    val enabled = LocalHapticsEnabled.current
    return remember(hf, enabled) {
        { h ->
            if (enabled) hf.performHapticFeedback(
                when (h) {
                    Haptic.Tick -> HapticFeedbackType.SegmentTick
                    Haptic.Confirm -> HapticFeedbackType.Confirm
                    Haptic.Reject -> HapticFeedbackType.Reject
                    Haptic.Long -> HapticFeedbackType.LongPress
                }
            )
        }
    }
}

/** Press feedback is the ripple alone: paper doesn't squash. Kept so call sites stay unchanged. */
@Suppress("UNUSED_PARAMETER")
fun Modifier.pressScale(source: MutableInteractionSource, pressed: Float = .94f): Modifier = this

/** Clickable with ripple and haptic tick. */
fun Modifier.bouncyClick(enabled: Boolean = true, haptic: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val h = rememberHaptics()
    this
        .pressScale(src)
        .clickable(src, indication = androidx.compose.foundation.LocalIndication.current, enabled = enabled, role = Role.Button) {
            if (haptic) h(Haptic.Tick); onClick()
        }
}

/** Loading shimmer used for skeletons and "working on it" overlays. */
fun Modifier.shimmer(color: Color, active: Boolean = true): Modifier = composed {
    if (!active) return@composed this
    val t = rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(-1f, 2f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart), label = "x")
    drawWithCache {
        val w = size.width
        val brush = Brush.linearGradient(
            listOf(color.copy(alpha = 0f), color.copy(alpha = .55f), color.copy(alpha = 0f)),
            start = Offset(w * x - w * .5f, 0f), end = Offset(w * x + w * .5f, size.height),
        )
        onDrawWithContent { drawContent(); drawRect(brush) }
    }
}

/** A check mark that draws itself — the "saved" moment. */
@Composable
fun AnimatedCheck(color: Color, modifier: Modifier = Modifier, size: Dp = 64.dp) {
    val progress = remember { Animatable(0f) }
    val ring = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        ring.animateTo(1f, tween(140, easing = studio.retype.ui.theme.Motion.EmphasizedDecelerate))
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(120)
        progress.animateTo(1f, tween(420, easing = studio.retype.ui.theme.Motion.EmphasizedDecelerate))
    }
    Canvas(modifier.size(size).graphicsLayer { scaleX = ring.value; scaleY = ring.value }) {
        drawCircle(color.copy(alpha = .14f))
        val p = Path().apply {
            moveTo(this@Canvas.size.width * .3f, this@Canvas.size.height * .52f)
            lineTo(this@Canvas.size.width * .45f, this@Canvas.size.height * .66f)
            lineTo(this@Canvas.size.width * .72f, this@Canvas.size.height * .38f)
        }
        val pm = PathMeasure().apply { setPath(p, false) }
        val seg = Path()
        pm.getSegment(0f, pm.length * progress.value, seg, true)
        drawPath(seg, color, style = Stroke(width = this.size.width * .075f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun IconBubble(icon: ImageVector, tint: Color, bg: Color, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    // A plain drawn icon on the paper, no coloured tile behind it.
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * .6f))
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, leading: (@Composable () -> Unit)? = null,
         container: Color = MaterialTheme.colorScheme.surfaceContainerHighest, content: Color = MaterialTheme.colorScheme.onSurface) {
    Surface(modifier, shape = RoundedCornerShape(4.dp), color = container, contentColor = content) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) { leading(); androidx.compose.foundation.layout.Spacer(Modifier.size(6.dp)) }
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

fun formatSize(bytes: Long): String = when {
    bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1_000_000f)
    bytes >= 1_000 -> "${bytes / 1_000} KB"
    else -> "$bytes B"
}

fun relativeTime(ms: Long): String {
    val d = (System.currentTimeMillis() - ms) / 1000
    return when {
        d < 60 -> "Just now"
        d < 3600 -> "${d / 60} min ago"
        d < 86400 -> "${d / 3600} h ago"
        d < 172800 -> "Yesterday"
        else -> "${d / 86400} days ago"
    }
}
