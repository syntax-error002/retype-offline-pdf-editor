package studio.retype.ui.screens

import androidx.compose.material.icons.rounded.ContentCopy
import studio.retype.pdf.blockText
import studio.retype.pdf.linesOf
import studio.retype.ui.Selection
import studio.retype.ui.theme.Motion
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.WindowInsets
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import studio.retype.pdf.FontReport
import studio.retype.pdf.FontStyleChoice
import studio.retype.pdf.ImageBox
import studio.retype.pdf.ImageFit
import studio.retype.pdf.TextRun
import studio.retype.pdf.TextOverrides
import studio.retype.ui.EditorState
import studio.retype.ui.EditorViewModel
import studio.retype.ui.components.AnimatedCheck
import studio.retype.ui.components.bouncyClick
import studio.retype.ui.components.formatSize
import studio.retype.ui.components.shimmer
import studio.retype.ui.theme.RetypeTheme
import kotlin.math.abs
import kotlin.math.roundToInt

// ───────────────────────── shared chrome ─────────────────────────

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 3.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp),
    ) { Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp)) { content() } }
}

/** A booklet fill-in line: ruled underline, no filled box. */
private val fieldColors @Composable get() = TextFieldDefaults.colors(
    focusedIndicatorColor = MaterialTheme.colorScheme.primary,
    unfocusedIndicatorColor = MaterialTheme.colorScheme.outline,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
)

// ───────────────────────── text ─────────────────────────

@Composable
fun TextEditPanel(
    run: TextRun,
    report: FontReport?,
    busy: Boolean,
    strict: Boolean,
    onStrict: (Boolean) -> Unit,
    onPreview: (String, Boolean, TextOverrides) -> Unit,
    onApply: (text: String, fit: Boolean, ov: TextOverrides, force: Boolean) -> Unit,
    paragraph: List<TextRun> = emptyList(),
    onPreviewParagraph: (String) -> Unit = {},
    onApplyParagraph: (text: String, force: Boolean) -> Unit = { _, _ -> },
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    // Line: retype one line in place. Paragraph: rewrite it all and let Retype re-wrap and re-justify.
    var paraMode by remember(run.id, run.pageIndex) { mutableStateOf(false) }
    val paraText = remember(paragraph) {
        paragraph.fold("") { acc, l -> if (acc.isEmpty()) l.text else if (acc.endsWith("-")) acc + l.text else "$acc ${l.text}" }
    }
    var paraValue by remember(paraText) { mutableStateOf(TextFieldValue(paraText, TextRange(paraText.length))) }
    var value by remember(run.id, run.pageIndex) { mutableStateOf(TextFieldValue(run.text, TextRange(run.text.length))) }
    // Off by default: a line that grows wraps onto the next line at the same width instead of squeezing.
    var fit by remember(run.id, run.pageIndex, strict) { mutableStateOf(false) }
    var color by remember(run.id, run.pageIndex) { mutableStateOf<Int?>(null) }
    var scale by remember(run.id, run.pageIndex) { mutableStateOf(1f) }
    val ov = TextOverrides(color = color, sizeScale = scale)
    val focus = remember { FocusRequester() }
    LaunchedEffect(run.id, run.pageIndex) { if (run.editable) { delay(220); runCatching { focus.requestFocus() } } }
    LaunchedEffect(value.text, fit, color, scale, paraMode) {
        delay(260); if (!paraMode && run.editable && value.text.isNotBlank()) onPreview(value.text, fit, ov)
    }
    LaunchedEffect(paraValue.text, paraMode) { delay(320); if (paraMode && paraValue.text.isNotBlank()) onPreviewParagraph(paraValue.text) }
    val changed = if (paraMode) paraValue.text != paraText else value.text != run.text || !ov.isIdentity
    // While typing, the keyboard takes half the screen: keep only what's needed so the line stays visible.
    val typing = WindowInsets.isImeVisible

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(Color(0xFF000000.toInt() or run.color))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("${run.fontName} · ${"%.1f".format(run.fontSizePt)} pt", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (run.rawFontName != run.fontName) Text(run.rawFontName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (run.editable) FilterChip(
                strict, { onStrict(!strict) }, label = { Text("Strict") },
                leadingIcon = if (strict) { { Icon(Icons.Rounded.Check, null, Modifier.size(16.dp)) } } else null,
            )
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close") }
        }

        if (!run.editable) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Text(run.lockedReason ?: "This text can't be edited.", style = MaterialTheme.typography.bodyMedium)
            }
            return@Panel
        }

        Spacer(Modifier.height(10.dp))
        if (paragraph.size >= 2) {
            Spacer(Modifier.height(10.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(!paraMode, { paraMode = false }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Line") }
                SegmentedButton(paraMode, { paraMode = true }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Paragraph · ${paragraph.size} lines") }
            }
        }
        Spacer(Modifier.height(10.dp))
        FormatCheck(report, changed, strict)
        Spacer(Modifier.height(10.dp))
        if (paraMode) TextField(
            value = paraValue,
            onValueChange = { paraValue = it },
            modifier = Modifier.fillMaxWidth().heightIn(max = 150.dp),
            shape = RoundedCornerShape(6.dp),
            colors = fieldColors,
            textStyle = MaterialTheme.typography.bodyMedium,
            supportingText = { Text("Retype re-wraps this to the original lines and justification.") },
        ) else TextField(
            value = value,
            onValueChange = { value = it },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            shape = RoundedCornerShape(6.dp),
            colors = fieldColors,
            textStyle = MaterialTheme.typography.bodyLarge,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (changed && !(strict && report?.breaksFormat == true)) onApply(value.text, fit, ov, false) }),
            singleLine = true,
        )
        AnimatedVisibility(!typing && !paraMode, enter = expandVertically(Motion.spatial()) + fadeIn(), exit = shrinkVertically(Motion.spatial()) + fadeOut()) {
        Column {
        Spacer(Modifier.height(10.dp))
        StyleRow(run.color, color, scale, onColor = { color = it }, onScale = { scale = it })
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Keep original width", style = MaterialTheme.typography.bodyMedium)
                val ratio = report?.widthRatio ?: 1f
                val pct = ((ratio - 1f) * 100).roundToInt()
                AnimatedContent(pct, transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) }, label = "w") { p ->
                    Text(
                        when {
                            !changed -> if (fit) "Condenses longer text to fit the line" else "Off: longer text wraps onto the next line"
                            abs(p) <= 1 -> "Fits exactly"
                            p > 0 -> "$p% wider than before"
                            else -> "${-p}% narrower than before"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (changed && p > 8) RetypeTheme.colors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Switch(fit, { fit = it })
        }
        }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onDelete, enabled = !busy) {
                Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(6.dp))
                Text("Remove", color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.weight(1f))
            val blocked = strict && changed && report?.breaksFormat == true
            if (blocked) OutlinedButton(
                onClick = { if (paraMode) onApplyParagraph(paraValue.text, true) else onApply(value.text, fit, ov, true) }, enabled = !busy, shape = RoundedCornerShape(6.dp),
                modifier = Modifier.height(52.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text("Apply anyway") }
            else BusyButton("Apply", busy, enabled = changed && (if (paraMode) paraValue.text else value.text).isNotBlank()) {
                if (paraMode) onApplyParagraph(paraValue.text, false) else onApply(value.text, fit, ov, false)
            }
        }
        if (!typing) Text("Tip: drag the highlighted line on the page to move it.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    }
}

// ───────────────────────── area (box / lasso) ─────────────────────────

/** Replace every line inside a dragged box or lasso with one piece of text, wrapped to the same width. */
@Composable
fun BlockEditPanel(
    block: Selection.Block,
    report: FontReport?,
    busy: Boolean,
    strict: Boolean,
    onPreview: (String) -> Unit,
    onApply: (text: String, force: Boolean) -> Unit,
    onCopy: (String) -> Unit,
    onClose: () -> Unit,
) {
    val original = remember(block) { blockText(block.runs) }
    var value by remember(block) { mutableStateOf(TextFieldValue(original, TextRange(original.length))) }
    val changed = value.text != original
    LaunchedEffect(value.text) { delay(320); if (changed && value.text.isNotBlank()) onPreview(value.text) }
    val lines = remember(block) { linesOf(block.runs).size }
    val first = block.runs.minBy { it.bounds.top }
    val typing = WindowInsets.isImeVisible

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("$lines line${if (lines == 1) "" else "s"} selected", style = MaterialTheme.typography.titleSmall)
                Text("${first.fontName} · ${"%.1f".format(first.fontSizePt)} pt", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { onCopy(original) }) { Icon(Icons.Rounded.ContentCopy, "Copy text") }
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close") }
        }
        Spacer(Modifier.height(10.dp))
        FormatCheck(if (changed && value.text.isNotBlank()) report else null, changed && value.text.isNotBlank(), strict)
        Spacer(Modifier.height(10.dp))
        TextField(
            value = value,
            onValueChange = { value = it },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp, max = if (typing) 120.dp else 180.dp),
            shape = RoundedCornerShape(6.dp),
            colors = fieldColors,
            textStyle = MaterialTheme.typography.bodyMedium,
            supportingText = { Text("Replaces everything in the area, in the same font and width. Enter starts a new line.") },
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onApply("", true) }, enabled = !busy) {
                Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(6.dp))
                Text("Clear area", color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.weight(1f))
            val blocked = strict && changed && report?.breaksFormat == true
            if (blocked) OutlinedButton(
                onClick = { onApply(value.text, true) }, enabled = !busy, shape = RoundedCornerShape(6.dp),
                modifier = Modifier.height(52.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text("Apply anyway") }
            else BusyButton("Replace", busy, enabled = changed && value.text.isNotBlank()) { onApply(value.text, false) }
        }
    }
}

/** Pen colours a student actually writes with: black, blue-black, red, green, pencil grey. */
private val restyleColors = listOf(0x111111, 0x1C2F7A, 0xC8262E, 0x1B7A4B, 0x6B6F76)

@Composable
private fun StyleRow(original: Int, color: Int?, scale: Float, onColor: (Int?) -> Unit, onScale: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                val sel = color == null
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(Color(0xFF000000.toInt() or original))
                        .border(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                        .bouncyClick { onColor(null) },
                    contentAlignment = Alignment.Center,
                ) { if (sel) Icon(Icons.Rounded.Check, "Original colour", Modifier.size(14.dp), tint = Color.White) }
            }
            items(restyleColors.filter { it != original }) { c ->
                val sel = color == c
                val s by animateFloatAsState(if (sel) 1.15f else 1f, spring(.5f, 500f), label = "rc")
                Box(
                    Modifier.size(28.dp).graphicsLayer { scaleX = s; scaleY = s }.clip(CircleShape).background(Color(0xFF000000.toInt() or c))
                        .border(if (sel) 3.dp else 0.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        .bouncyClick { onColor(c) },
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onScale(((scale - .1f) * 10).roundToInt() / 10f) }, enabled = scale > .55f, modifier = Modifier.size(36.dp)) {
                    Text("A", style = MaterialTheme.typography.labelMedium)
                }
                AnimatedContent((scale * 100).roundToInt(), transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(80)) }, label = "sc") {
                    Text("$it%", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(44.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
                IconButton(onClick = { onScale(((scale + .1f) * 10).roundToInt() / 10f) }, enabled = scale < 3f, modifier = Modifier.size(36.dp)) {
                    Text("A", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/** The examiner's verdict, shown before anything is written: a tick when the edit matches, margin notes when it doesn't. */
@Composable
private fun FormatCheck(report: FontReport?, changed: Boolean, strict: Boolean) {
    val issues = if (changed) report?.issues.orEmpty() else emptyList()
    if (issues.isEmpty()) {
        MatchBadge(report, changed)
        return
    }
    val blocking = issues.any { it.blocking }
    val ink = if (blocking) RetypeTheme.colors.margin else RetypeTheme.colors.warning
    // Margin notes: a 1 dp margin rule in the note's colour, the notes written beside it.
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        Box(Modifier.width(1.dp).fillMaxHeight().background(ink))
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (blocking) (if (strict) "Would break the format" else "Changes the format") else "Check before applying",
                style = MaterialTheme.typography.titleSmall, color = ink,
            )
            issues.forEach { i ->
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        if (i.blocking) Icons.Rounded.Close else Icons.Rounded.ErrorOutline, null,
                        Modifier.padding(top = 1.dp).size(14.dp), tint = if (i.blocking) RetypeTheme.colors.margin else RetypeTheme.colors.warning,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        i.message, style = MaterialTheme.typography.bodySmall,
                        color = if (i.blocking) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (issues.any { it.kind == studio.retype.pdf.FormatIssue.Kind.FontChanged || it.kind == studio.retype.pdf.FormatIssue.Kind.MissingGlyphs })
                Text("The embedded font only has the letters the author used. Rewording with letters already on the page keeps it.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun MatchBadge(report: FontReport?, changed: Boolean) {
    val good = report == null || !changed || report.usesOriginalFont
    val ink = if (good) RetypeTheme.colors.success else RetypeTheme.colors.warning
    Row(verticalAlignment = Alignment.CenterVertically) {
        // The examiner's tick: drawn, never an emoji.
        androidx.compose.foundation.Canvas(Modifier.size(20.dp)) {
            val w = size.width; val h = size.height
            val path = androidx.compose.ui.graphics.Path().apply {
                if (good) { moveTo(w * .12f, h * .55f); lineTo(w * .4f, h * .82f); lineTo(w * .9f, h * .18f) }
                else { moveTo(w * .5f, h * .15f); lineTo(w * .5f, h * .6f); moveTo(w * .5f, h * .78f); lineTo(w * .5f, h * .86f) }
            }
            drawPath(path, ink, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.4.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
        Spacer(Modifier.width(10.dp))
        AnimatedContent(good to (report?.fontLabel ?: ""), transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(90)) }, label = "verdict") { (ok, label) ->
            Column {
                Text(if (ok) "Matches the original" else "Closest font: $label", style = MaterialTheme.typography.titleSmall, color = ink)
                Text(
                    if (ok) "Same embedded font, size and spacing" else "${report?.matchPercent ?: 0}% similar · the original font lacks some letters",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (changed && report != null && report.missingChars.isNotEmpty())
        Text("Can't draw: ${report.missingChars}", style = MaterialTheme.typography.bodySmall, color = RetypeTheme.colors.margin,
            modifier = Modifier.padding(start = 30.dp, top = 4.dp))
}

// ───────────────────────── images ─────────────────────────

@Composable
fun ImageActionBar(image: ImageBox, busy: Boolean, onReplace: () -> Unit, onRemove: () -> Unit, onSave: () -> Unit, onClose: () -> Unit) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Image", style = MaterialTheme.typography.titleSmall)
                Text("${image.pixelWidth} × ${image.pixelHeight} px", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close") }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionTile(Icons.Rounded.SwapHoriz, "Replace", Modifier.weight(1f), primary = true, enabled = !busy, onClick = onReplace)
            ActionTile(Icons.Rounded.Download, "Save", Modifier.weight(1f), enabled = !busy, onClick = onSave)
            ActionTile(Icons.Rounded.DeleteOutline, "Remove", Modifier.weight(1f), danger = true, enabled = !busy, onClick = onRemove)
        }
    }
}

@Composable
private fun ActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier = Modifier,
    primary: Boolean = false, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit,
) {
    val bg = when {
        primary -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = when {
        primary -> MaterialTheme.colorScheme.onPrimary
        danger -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        modifier.clip(RoundedCornerShape(6.dp)).background(bg).bouncyClick(enabled) { onClick() }
            .graphicsLayer { alpha = if (enabled) 1f else .5f }.padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = fg)
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg)
    }
}

@Composable
fun ReplaceImageSheet(uri: Uri, image: ImageBox, state: EditorState, onApply: (ImageFit) -> Unit) {
    val context = LocalContext.current
    var fit by remember { mutableStateOf(ImageFit.Fill) }
    val bmp by produceState<Bitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
                    val f = 900f / maxOf(info.size.width, info.size.height)
                    if (f < 1f) d.setTargetSize((info.size.width * f).toInt(), (info.size.height * f).toInt())
                } else @Suppress("DEPRECATION") MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }.getOrNull()
        }
    }
    val pageAspect = state.aspects.getOrElse(image.pageIndex) { .7071f }
    val frameAspect = ((image.bounds.width * pageAspect) / image.bounds.height).coerceIn(.2f, 5f)

    Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
        Text("Place new image", style = MaterialTheme.typography.headlineSmall)
        Text("It will sit in exactly the same frame as the original.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(18.dp))
        Box(
            Modifier.fillMaxWidth().heightIn(max = 280.dp).aspectRatio(frameAspect, matchHeightConstraintsFirst = frameAspect < 1f)
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFFEDEAE3))
                .border(BorderStroke(2.dp, MaterialTheme.colorScheme.primary), RoundedCornerShape(6.dp)),
        ) {
            val b = bmp
            if (b == null) Box(Modifier.fillMaxSize().shimmer(MaterialTheme.colorScheme.primary.copy(alpha = .2f)))
            else AnimatedContent(fit, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "fit") { f ->
                Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = if (f == ImageFit.Fill) ContentScale.Crop else ContentScale.Fit)
            }
        }
        Spacer(Modifier.height(18.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(fit == ImageFit.Fill, { fit = ImageFit.Fill }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Fill frame") }
            SegmentedButton(fit == ImageFit.Fit, { fit = ImageFit.Fit }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Show whole image") }
        }
        Spacer(Modifier.height(20.dp))
        androidx.compose.material3.Button(
            onClick = { onApply(fit) }, enabled = bmp != null,
            modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(6.dp),
        ) { Icon(Icons.Rounded.Check, null); Spacer(Modifier.width(8.dp)); Text("Replace image") }
    }
}

// ───────────────────────── add text ─────────────────────────

private val swatches = listOf(0x1A1A1C, 0x5E5C57, 0x2E4BFF, 0xE5484D, 0x1FA971, 0xFFFFFF)

@Composable
fun AddTextPanel(draft: AddDraft, busy: Boolean, onChange: (AddDraft) -> Unit, onApply: () -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(220); runCatching { focus.requestFocus() } }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("New text", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close") }
        }
        TextField(
            value = draft.text,
            onValueChange = { onChange(draft.copy(text = it)) },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            placeholder = { Text("Type here — it appears on the page as you go") },
            shape = RoundedCornerShape(6.dp),
            colors = fieldColors,
            maxLines = 4,
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FontStyleChoice.entries.forEach { f ->
                FilterChip(selected = draft.style.family == f, onClick = { onChange(draft.copy(style = draft.style.copy(family = f))) }, label = { Text(f.label) })
            }
            Spacer(Modifier.weight(1f))
            IconToggleButton(draft.style.bold, { onChange(draft.copy(style = draft.style.copy(bold = it))) }) {
                Icon(Icons.Rounded.FormatBold, "Bold", tint = if (draft.style.bold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${draft.style.sizePt.roundToInt()} pt", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(48.dp))
            Slider(draft.style.sizePt, { onChange(draft.copy(style = draft.style.copy(sizePt = it))) }, valueRange = 6f..48f, modifier = Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(swatches) { c ->
                    val selected = draft.style.color == c
                    val s by animateFloatAsState(if (selected) 1.15f else 1f, spring(.5f, 500f), label = "sw")
                    Box(
                        Modifier.size(30.dp).graphicsLayer { scaleX = s; scaleY = s }.clip(CircleShape)
                            .background(Color(0xFF000000.toInt() or c))
                            .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                            .bouncyClick { onChange(draft.copy(style = draft.style.copy(color = c))) },
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            BusyButton("Place", busy, enabled = draft.text.isNotBlank(), onClick = onApply)
        }
    }
}

// ───────────────────────── pages ─────────────────────────

@Composable
fun PagesSheet(state: EditorState, vm: EditorViewModel, onJump: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
        Text("Pages", style = MaterialTheme.typography.headlineSmall)
        Text("${state.pageCount} page${if (state.pageCount == 1) "" else "s"} · tap to jump", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        LazyVerticalGrid(GridCells.Adaptive(132.dp), Modifier.heightIn(max = 560.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            itemsIndexed(state.aspects, key = { i, _ -> "${state.version}-$i" }) { i, aspect ->
                val bmp by produceState<Bitmap?>(null, state.version, i) { value = vm.render(i, 300, state.version) }
                Column(Modifier.animateItem(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(aspect).shadow(6.dp, RoundedCornerShape(4.dp)).clip(RoundedCornerShape(4.dp))
                            .background(Color.White).bouncyClick { onJump(i) }
                            .then(if (i == state.currentPage) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)) else Modifier),
                    ) {
                        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
                            ?: Box(Modifier.fillMaxSize().shimmer(MaterialTheme.colorScheme.primary.copy(alpha = .12f)))
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SmallIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Move earlier", i > 0 && !state.busy) { vm.movePage(i, i - 1) }
                        Text("${i + 1}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 4.dp))
                        SmallIcon(Icons.AutoMirrored.Rounded.ArrowForward, "Move later", i < state.pageCount - 1 && !state.busy) { vm.movePage(i, i + 1) }
                    }
                    Row {
                        SmallIcon(Icons.Rounded.RotateRight, "Rotate", !state.busy) { vm.rotatePage(i) }
                        SmallIcon(Icons.Rounded.DeleteOutline, "Delete page", state.pageCount > 1 && !state.busy, danger = true) { vm.deletePage(i) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, enabled: Boolean, danger: Boolean = false, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(36.dp)) {
        Icon(icon, desc, Modifier.size(20.dp), tint = when {
            !enabled -> MaterialTheme.colorScheme.outline
            danger -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        })
    }
}

// ───────────────────────── export ─────────────────────────

@Composable
fun ExportSheet(state: EditorState, vm: EditorViewModel, onDone: () -> Unit) {
    var saved by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.events.collect { if (it is studio.retype.ui.EditorEvent.Saved) saved = true } }
    val baseName = state.name.removeSuffix(".pdf")
    val creator = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri -> uri?.let(vm::exportTo) }

    Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 28.dp).navigationBarsPadding()) {
        AnimatedContent(saved, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }, label = "saved") { done ->
            if (done) {
                Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedCheck(RetypeTheme.colors.success, size = 84.dp)
                    Spacer(Modifier.height(14.dp))
                    Text("Saved", style = MaterialTheme.typography.headlineMedium)
                    Text("Your PDF is ready, layout untouched.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(20.dp))
                    FilledTonalButton(onClick = onDone, shape = RoundedCornerShape(6.dp)) { Text("Done") }
                }
            } else Column {
                Text("Save & share", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${state.edits} change${if (state.edits == 1) "" else "s"} · ${formatSize(vm.originalSize())} → ${formatSize(vm.fileSize())}",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionTile(Icons.Rounded.SaveAlt, "Save copy", Modifier.weight(1f), primary = true) { creator.launch("$baseName (edited).pdf") }
                    ActionTile(Icons.Rounded.Share, "Share", Modifier.weight(1f)) { vm.share() }
                }
                if (state.canWriteBack && state.edits > 0) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = { vm.overwriteOriginal() }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(6.dp)) {
                        Text("Replace the original file")
                    }
                }
                if (state.history.isNotEmpty()) {
                    Spacer(Modifier.height(22.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.History, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Text("History", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.revertAll(); onDone() }) {
                            Icon(Icons.Rounded.Restore, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Revert all")
                        }
                    }
                    Column(Modifier.heightIn(max = 220.dp).padding(start = 4.dp)) {
                        state.history.takeLast(6).reversed().forEachIndexed { i, h ->
                            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(if (i == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline))
                                Spacer(Modifier.width(12.dp))
                                Text(h, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
