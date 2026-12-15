package studio.retype.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import studio.retype.ui.components.bouncyClick
import studio.retype.ui.theme.Ink
import studio.retype.ui.theme.InkSoft
import studio.retype.ui.theme.Motion
import studio.retype.ui.theme.RetypeTheme
import kotlin.math.absoluteValue
import kotlin.random.Random

private data class Slide(val title: String, val body: String)

private val slides = listOf(
    Slide("Retype anything.", "Tap any line in a PDF and change it. Same font, same size, same spot — nobody can tell."),
    Slide("Swap images,\nkeep the layout.", "Replace a logo or photo and it lands in exactly the same frame, cropped the way you want."),
    Slide("Private by design.", "Everything happens on your phone. No uploads, no accounts, no watermark."),
)

@Composable
fun OnboardingScreen(onDone: (trySample: Boolean) -> Unit) {
    val pager = rememberPagerState { slides.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == slides.lastIndex

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding(),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Retype", style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal))
            Spacer(Modifier.weight(1f))
            AnimatedVisibility(!last, enter = fadeIn(), exit = fadeOut()) {
                TextButton(onClick = { onDone(false) }) { Text("Skip") }
            }
        }

        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            val offset = ((pager.currentPage - page) + pager.currentPageOffsetFraction)
            Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), verticalArrangement = Arrangement.Center) {
                Box(
                    Modifier.fillMaxWidth().weight(1f).graphicsLayer {
                        translationX = offset * size.width * .35f        // parallax: art lags the text
                        alpha = 1f - offset.absoluteValue * .6f
                        val s = 1f - offset.absoluteValue * .08f
                        scaleX = s; scaleY = s
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    when (page) {
                        0 -> RetypeDemo()
                        1 -> SwapDemo()
                        else -> PrivacyDemo()
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text(slides[page].title, style = MaterialTheme.typography.displaySmall, modifier = Modifier.graphicsLayer { translationX = offset * size.width * .12f })
                Spacer(Modifier.height(12.dp))
                Text(
                    slides[page].body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer { translationX = offset * size.width * .06f },
                )
                Spacer(Modifier.height(24.dp))
            }
        }

        Row(Modifier.fillMaxWidth().padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
            PagerDots(pager)
            Spacer(Modifier.weight(1f))
            AnimatedVisibility(last, enter = fadeIn(tween(200, 150)) + scaleIn(spring(.7f, 400f), .8f), exit = fadeOut(tween(120))) {
                TextButton(onClick = { onDone(true) }, modifier = Modifier.padding(end = 8.dp)) { Text("Try a sample") }
            }
            val width by animateDpAsState(if (last) 156.dp else 64.dp, Motion.spatial(), label = "cta")
            Button(
                onClick = { if (last) onDone(false) else scope.launch { pager.animateScrollToPage(pager.currentPage + 1, animationSpec = spring(.86f, 260f)) } },
                modifier = Modifier.height(56.dp).width(width),
                shape = RoundedCornerShape(6.dp),
                contentPadding = ButtonDefaults.ContentPadding.let { androidx.compose.foundation.layout.PaddingValues(0.dp) },
            ) {
                AnimatedContent(last, transitionSpec = { fadeIn(tween(160, 80)) togetherWith fadeOut(tween(80)) }, label = "ctaLabel") { isLast ->
                    if (isLast) Text("Get started", maxLines = 1)
                    else Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Next")
                }
            }
        }
    }
}

@Composable
private fun PagerDots(pager: PagerState) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(pager.pageCount) { i ->
            val dist = ((pager.currentPage - i) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
            val w = 8.dp + 20.dp * (1f - dist)
            Box(
                Modifier.height(8.dp).width(w).clip(CircleShape)
                    .background(lerp(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.outline, dist)),
            )
        }
    }
}

// ───────────────────────── illustrations ─────────────────────────

@Composable
private fun PaperCard(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxWidth(.82f).aspectRatio(.78f)
            .shadow(24.dp, RoundedCornerShape(6.dp), ambientColor = RetypeTheme.colors.paperShadow, spotColor = RetypeTheme.colors.paperShadow)
            .clip(RoundedCornerShape(6.dp)).background(Color.White).padding(22.dp),
    ) { content() }
}

@Composable
private fun GreyLines(count: Int, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height((count * 14).dp)) {
        repeat(count) { i ->
            val w = size.width * (if (i % 3 == 2) .62f else .94f)
            drawRoundRect(Color(0xFFE8E5DF), Offset(0f, i * 14.dp.toPx()), Size(w, 6.dp.toPx()), CornerRadius(3.dp.toPx()))
        }
    }
}

@Composable
private fun RetypeDemo() {
    var step by remember { mutableIntStateOf(0) }
    val values = listOf("1,200.00", "1,450.00", "2,980.00")
    LaunchedEffect(Unit) { while (true) { delay(2200); step = (step + 1) % values.size } }
    val caret = rememberInfiniteTransition(label = "caret").animateFloat(1f, 0f, infiniteRepeatable(keyframes { durationMillis = 1000; 1f at 0; 1f at 499; 0f at 500 }), label = "c")

    PaperCard {
        Column {
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(4.dp)).background(Ink))
            Spacer(Modifier.height(16.dp))
            Text("Invoice", color = Color(0xFF1A1A1C), fontFamily = FontFamily.Serif, fontSize = 24.sp)
            Spacer(Modifier.height(14.dp))
            GreyLines(4)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Ink.copy(alpha = .07f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Total due", color = Color(0xFF5E5C57), fontSize = 13.sp)
                    Spacer(Modifier.weight(1f))
                    Text("$", color = Color(0xFF1A1A1C), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    values[step].forEachIndexed { i, ch ->
                        AnimatedContent(
                            ch,
                            transitionSpec = {
                                (slideInVertically(spring(.7f, 380f)) { -it } + fadeIn(tween(120, i * 25))) togetherWith
                                    (slideOutVertically(spring(.8f, 380f)) { it } + fadeOut(tween(100)))
                            },
                            label = "digit$i",
                        ) { c -> Text(c.toString(), color = Color(0xFF1A1A1C), fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
                    }
                    Box(Modifier.padding(start = 2.dp).width(2.dp).height(18.dp).graphicsLayer { alpha = caret.value }.background(Ink))
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.clip(CircleShape).background(Color(0xFFF1EEE8)).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF1FA971)))
                Spacer(Modifier.width(6.dp))
                Text("Helvetica Bold · 100% match", color = Color(0xFF3B3A37), fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun SwapDemo() {
    val t = rememberInfiniteTransition(label = "swap")
    val p by t.animateFloat(0f, 2f, infiniteRepeatable(tween(4400, easing = LinearEasing)), label = "p")
    // 0..1: hold A then dissolve to B; 1..2: hold B then dissolve back.
    val phase = p % 1f
    val dissolve = ((phase - .55f) / .3f).coerceIn(0f, 1f)
    val toB = p < 1f
    val cols = 14; val rows = 10
    val thresholds = remember { FloatArray(cols * rows) { Random(it * 31).nextFloat() } }
    val a1 = Color(0xFF2E4BFF); val a2 = Color(0xFF7B5CFF)
    val b1 = Color(0xFFFFB35C); val b2 = Color(0xFFE5484D)

    PaperCard {
        Column {
            Text("Spring menu", color = Color(0xFF1A1A1C), fontFamily = FontFamily.Serif, fontSize = 22.sp)
            Spacer(Modifier.height(12.dp))
            Canvas(Modifier.fillMaxWidth().aspectRatio(1.4f).clip(RoundedCornerShape(4.dp))) {
                val cw = size.width / cols; val ch = size.height / rows
                for (y in 0 until rows) for (x in 0 until cols) {
                    val fx = x / (cols - 1f); val fy = y / (rows - 1f)
                    val k = (fx + fy) / 2f
                    val showNew = dissolve > thresholds[y * cols + x]
                    val useB = if (toB) showNew else !showNew
                    val c = if (useB) lerp(b1, b2, k) else lerp(a1, a2, k)
                    drawRect(c, Offset(x * cw, y * ch), Size(cw + 1f, ch + 1f))
                }
                // a simple "subject" so it reads as a photo
                drawCircle(Color.White.copy(alpha = .85f), size.minDimension * .18f, Offset(size.width * .68f, size.height * .4f))
                drawRect(Color.White.copy(alpha = .25f), Offset(0f, size.height * .72f), Size(size.width, size.height * .28f))
            }
            Spacer(Modifier.height(14.dp))
            GreyLines(4)
        }
    }
}

@Composable
private fun PrivacyDemo() {
    val t = rememberInfiniteTransition(label = "cmp")
    val split by t.animateFloat(.2f, .8f, infiniteRepeatable(tween(1800, easing = Motion.Emphasized), RepeatMode.Reverse), label = "split")
    PaperCard {
        Box(Modifier.fillMaxSize()) {
            Column {
                Text("Offer letter", color = Color(0xFF1A1A1C), fontFamily = FontFamily.Serif, fontSize = 22.sp)
                Spacer(Modifier.height(12.dp))
                GreyLines(3)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(34.dp)) {
                    Text("Start date: 6 January", Modifier.align(Alignment.CenterStart), color = Color(0xFF1A1A1C), fontSize = 15.sp)
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            clip = true
                            shape = androidx.compose.ui.graphics.RectangleShape
                        },
                    ) {
                        Canvas(Modifier.fillMaxSize()) {
                            drawRect(Color.White, size = Size(size.width * split, size.height))
                        }
                        Box(Modifier.fillMaxSize().graphicsLayer {
                            clip = true
                            shape = object : androidx.compose.ui.graphics.Shape {
                                override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density) =
                                    androidx.compose.ui.graphics.Outline.Rectangle(androidx.compose.ui.geometry.Rect(0f, 0f, size.width * split, size.height))
                            }
                        }) {
                            Text("Start date: 13 January", Modifier.align(Alignment.CenterStart), color = Color(0xFF1A1A1C), fontSize = 15.sp)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                GreyLines(5)
            }
            // compare handle
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width * split
                drawLine(Ink, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
                drawCircle(Ink, 12.dp.toPx(), Offset(x, size.height * .5f))
                drawCircle(InkSoft, 4.dp.toPx(), Offset(x, size.height * .5f))
            }
            Row(
                Modifier.align(Alignment.BottomCenter).clip(CircleShape).background(Color(0xFF1A1A1C)).padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Lock, null, tint = Color.White, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text("0 bytes uploaded", color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        }
    }
}
