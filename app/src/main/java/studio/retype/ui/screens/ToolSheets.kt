package studio.retype.ui.screens

import androidx.compose.material.icons.rounded.TextSnippet
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.HighlightAlt
import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Approval
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.BrandingWatermark
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PostAdd
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Toc
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import studio.retype.pdf.CompressLevel
import studio.retype.pdf.DocInfo
import studio.retype.pdf.FieldKind
import studio.retype.pdf.FormField
import studio.retype.pdf.NumberPosition
import studio.retype.pdf.OutlineItem
import studio.retype.ui.MarkupColors
import studio.retype.ui.MarkupTool
import studio.retype.ui.components.IconBubble
import studio.retype.ui.components.bouncyClick
import studio.retype.ui.components.formatSize
import studio.retype.ui.theme.RetypeTheme
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.DateFormat

// ───────────────────────── All tools hub ─────────────────────────

enum class ToolGroup(val title: String) {
    Edit("Edit"), Comment("Comment & mark up"), Sign("Fill & sign"), Pages("Organize pages"),
    Protect("Protect & optimize"), View("View & share"),
}

enum class ToolId(val title: String, val sub: String, val group: ToolGroup, val keys: String) {
    EditText("Edit text", "Retype any line in its own font", ToolGroup.Edit, "modify change font typo"),
    EditImages("Edit images", "Replace, remove or save pictures", ToolGroup.Edit, "photo picture logo swap"),
    SelectArea("Replace an area", "Box or lasso several lines, type once", ToolGroup.Edit, "lasso rectangle region block select multiple lines paragraph replace copy"),
    AddText("Add text", "Type anywhere on the page", ToolGroup.Edit, "insert write type"),
    FindReplace("Find & replace", "Change a word everywhere", ToolGroup.Edit, "search ctrl+f"),
    Ocr("Recognize text (OCR)", "Make scanned pages searchable", ToolGroup.Edit, "scan ocr read recognise recognize photo image text searchable copy"),
    SmartFields("Smart fields", "Dates, amounts, emails, links", ToolGroup.Edit, "detect auto"),

    Highlight("Highlight", "Tap a line or drag an area", ToolGroup.Comment, "marker yellow annotate"),
    Underline("Underline", "Tap a line to underline it", ToolGroup.Comment, "annotate"),
    Strike("Strikethrough", "Cross out a line", ToolGroup.Comment, "strike delete annotate"),
    Pen("Pen", "Draw, circle, annotate by hand", ToolGroup.Comment, "ink draw freehand sketch"),
    Marker("Marker", "Broad translucent strokes", ToolGroup.Comment, "ink highlighter freehand"),

    FillForm("Fill form", "Type into form fields, tick boxes", ToolGroup.Sign, "acroform fields checkbox prepare"),
    Sign("Sign", "Draw your signature and place it", ToolGroup.Sign, "signature esign autograph"),
    Stamp("Stamp", "Approved, Paid, Draft and more", ToolGroup.Sign, "approved paid confidential"),

    Organize("Organize pages", "Reorder, rotate, delete", ToolGroup.Pages, "move rotate delete thumbnails"),
    InsertBlank("Insert blank page", "After the page you're on", ToolGroup.Pages, "add empty new"),
    Duplicate("Duplicate page", "Copy the page you're on", ToolGroup.Pages, "copy clone"),
    AppendPdf("Combine files", "Add another PDF's pages at the end", ToolGroup.Pages, "merge append join"),
    Extract("Extract pages", "Save chosen pages as a new PDF", ToolGroup.Pages, "split separate"),
    PageNumbers("Page numbers", "Number every page", ToolGroup.Pages, "bates numbering footer"),
    Watermark("Watermark", "Draft, Confidential or your text", ToolGroup.Pages, "background overlay"),

    Redact("Redact", "Black out text and images for good", ToolGroup.Protect, "censor hide remove sensitive"),
    Protect("Protect with password", "Save an AES-256 locked copy", ToolGroup.Protect, "encrypt lock secure"),
    Compress("Compress", "Shrink photos to cut file size", ToolGroup.Protect, "reduce optimize smaller size"),

    Compare("Compare with original", "Swipe between before and after", ToolGroup.View, "diff before after changes"),
    Contents("Contents & go to page", "Bookmarks and quick jump", ToolGroup.View, "outline toc navigate bookmarks"),
    Properties("Properties", "Title, author, keywords", ToolGroup.View, "metadata info details"),
    Print("Print", "Send to a printer or save", ToolGroup.View, "printer"),
    ShareImages("Pages as images", "Share pages as JPEGs", ToolGroup.View, "export jpg png convert picture"),
    ReadAloud("Read aloud", "Listen to the page you're on", ToolGroup.View, "tts speak listen voice audio speech"),
    ExportText("Export as text", "Every word as a .txt file", ToolGroup.View, "convert txt word extract copy text notes"),
    SaveShare("Save or share", "Copy, share or replace original", ToolGroup.View, "export download send"),
    ;

    val icon: ImageVector get() = when (this) {
        EditText -> Icons.Rounded.TextFields
        EditImages -> Icons.Rounded.Image
        AddText -> Icons.Rounded.PostAdd
        FindReplace -> Icons.Rounded.FindReplace
        SelectArea -> Icons.Rounded.HighlightAlt
        ReadAloud -> Icons.Rounded.RecordVoiceOver
        ExportText -> Icons.Rounded.TextSnippet
        SmartFields -> Icons.Rounded.AutoAwesome
        Ocr -> Icons.Rounded.DocumentScanner
        Highlight -> Icons.Rounded.BorderColor
        Underline -> Icons.Rounded.FormatUnderlined
        Strike -> Icons.Rounded.FormatStrikethrough
        Pen -> Icons.Rounded.Gesture
        Marker -> Icons.Rounded.Brush
        FillForm -> Icons.Rounded.FactCheck
        Sign -> Icons.Rounded.Draw
        Stamp -> Icons.Rounded.Approval
        Organize -> Icons.Rounded.AutoStories
        Compare -> Icons.Rounded.Compare
        InsertBlank -> Icons.Rounded.NoteAdd
        Duplicate -> Icons.Rounded.FileCopy
        AppendPdf -> Icons.Rounded.PostAdd
        Extract -> Icons.Rounded.IosShare
        PageNumbers -> Icons.Rounded.FormatListNumbered
        Watermark -> Icons.Rounded.BrandingWatermark
        Redact -> Icons.Rounded.Gavel
        Protect -> Icons.Rounded.Lock
        Compress -> Icons.Rounded.Compress
        Contents -> Icons.Rounded.Toc
        Properties -> Icons.Rounded.Info
        Print -> Icons.Rounded.Print
        ShareImages -> Icons.Rounded.PhotoLibrary
        SaveShare -> Icons.Rounded.IosShare
    }

    fun matches(q: String): Boolean {
        if (q.isBlank()) return true
        val hay = "$title $sub $keys ${group.title}".lowercase()
        return q.lowercase().split(' ').filter { it.isNotBlank() }.all { hay.contains(it) }
    }
}

private val groupTints = mapOf(
    ToolGroup.Edit to Color(0xFF2E4BFF), ToolGroup.Comment to Color(0xFFC98A00), ToolGroup.Sign to Color(0xFF1F9D55),
    ToolGroup.Pages to Color(0xFF7C4DFF), ToolGroup.Protect to Color(0xFFE5484D), ToolGroup.View to Color(0xFF0B8BA8),
)

@Composable
fun ToolsHubSheet(hasForm: Boolean, onPick: (ToolId) -> Unit) {
    var q by remember { mutableStateOf("") }
    val results = remember(q) { ToolId.entries.filter { it.matches(q) } }
    Column(Modifier.fillMaxWidth().fillMaxHeight(.9f).padding(horizontal = 18.dp)) {
        Text("All tools", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            q, { q = it }, Modifier.fillMaxWidth(),
            placeholder = { Text("Find tools and commands") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Rounded.Close, "Clear") } },
            singleLine = true, shape = RoundedCornerShape(6.dp),
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (q.isBlank() && hasForm) item(key = "form-banner") {
                Surface(
                    shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(6.dp)).bouncyClick { onPick(ToolId.FillForm) },
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(Icons.Rounded.FactCheck, MaterialTheme.colorScheme.onPrimary, MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("This PDF has a form", style = MaterialTheme.typography.titleSmall)
                            Text("Fill it in right here", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (q.isBlank()) {
                ToolGroup.entries.forEach { g ->
                    item(key = "h-${g.name}") {
                        Text(g.title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
                    }
                    item(key = "g-${g.name}") {
                        FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = 4, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ToolId.entries.filter { it.group == g }.forEach { t -> ToolTile(t, Modifier.weight(1f)) { onPick(t) } }
                            val pad = (4 - ToolId.entries.count { it.group == g } % 4) % 4
                            repeat(pad) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            } else {
                items(results, key = { it.name }) { t ->
                    Row(
                        Modifier.animateItem().fillMaxWidth().clip(RoundedCornerShape(6.dp)).bouncyClick { onPick(t) }.padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val tint = groupTints.getValue(t.group)
                        IconBubble(t.icon, tint, tint.copy(alpha = .12f), size = 42.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.title, style = MaterialTheme.typography.titleSmall)
                            Text(t.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(t.group.title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (results.isEmpty()) item(key = "none") {
                    Text("No tool matches “$q”.", Modifier.fillMaxWidth().padding(32.dp), textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ToolTile(t: ToolId, modifier: Modifier, onClick: () -> Unit) {
    val tint = groupTints.getValue(t.group)
    Column(
        modifier.clip(RoundedCornerShape(6.dp)).bouncyClick(onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(52.dp).background(tint.copy(alpha = .12f), RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
            Icon(t.icon, null, tint = tint, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(t.title, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2,
            overflow = TextOverflow.Ellipsis, lineHeight = 14.sp)
    }
}

// ───────────────────────── Markup ─────────────────────────

@Composable
fun MarkupChooser(tool: MarkupTool, color: Int, onTool: (MarkupTool) -> Unit, onColor: (Int) -> Unit) {
    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = .94f), contentColor = MaterialTheme.colorScheme.inverseOnSurface) {
        Row(Modifier.padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
            MarkupTool.entries.forEach { t ->
                val selected = t == tool
                val bg by animateColorAsState(if (selected) MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = .18f) else Color.Transparent, label = "mt")
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(bg).bouncyClick { onTool(t) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        when (t) {
                            MarkupTool.Highlight -> Icons.Rounded.BorderColor
                            MarkupTool.Underline -> Icons.Rounded.FormatUnderlined
                            MarkupTool.Strike -> Icons.Rounded.FormatStrikethrough
                            MarkupTool.Pen -> Icons.Rounded.Gesture
                            MarkupTool.Marker -> Icons.Rounded.Brush
                        },
                        t.label, Modifier.size(20.dp),
                    )
                }
            }
            Box(Modifier.padding(horizontal = 6.dp).size(1.dp, 24.dp).background(MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = .25f)))
            MarkupColors.forEach { c ->
                val selected = c == color
                val scale by animateFloatAsState(if (selected) 1.15f else 1f, spring(.5f, 600f), label = "dot")
                Box(
                    Modifier.size(34.dp).clip(CircleShape).bouncyClick { onColor(c) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(22.dp).graphicsLayer { scaleX = scale; scaleY = scale }
                            .background(Color(0xFF000000.toInt() or c), CircleShape)
                            .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.inverseOnSurface, CircleShape) else Modifier),
                    )
                }
            }
        }
    }
}

@Composable
fun InkPanel(strokes: Int, busy: Boolean, onUndo: () -> Unit, onClear: () -> Unit, onDone: () -> Unit) {
    PanelShell {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("$strokes stroke${if (strokes == 1) "" else "s"}", style = MaterialTheme.typography.titleMedium)
                Text("Two fingers to scroll", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onUndo, enabled = !busy) { Icon(Icons.AutoMirrored.Rounded.Undo, "Undo stroke") }
            TextButton(onClick = onClear, enabled = !busy) { Text("Clear") }
            Spacer(Modifier.width(4.dp))
            BusyButton("Done", busy, onClick = onDone)
        }
    }
}

// ───────────────────────── Fill form ─────────────────────────

@Composable
fun FormSheet(fields: List<FormField>?, busy: Boolean, onApply: (Map<String, String>, Boolean) -> Unit) {
    val values = remember(fields) { mutableStateMapOf<String, String>().apply { fields?.forEach { put(it.name, it.value) } } }
    var flatten by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().fillMaxHeight(.9f).padding(horizontal = 20.dp)) {
        Text("Fill form", style = MaterialTheme.typography.headlineSmall)
        Text(
            when {
                fields == null -> "Reading fields…"
                fields.isEmpty() -> "No fillable fields in this PDF."
                else -> "${fields.size} field${if (fields.size == 1) "" else "s"}"
            },
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
            items(fields.orEmpty(), key = { it.name }) { f ->
                val v = values[f.name] ?: ""
                val pageTag = if (f.pageIndex >= 0) " · p${f.pageIndex + 1}" else ""
                when (f.kind) {
                    FieldKind.Text, FieldKind.Other -> OutlinedTextField(
                        v, { values[f.name] = it }, Modifier.fillMaxWidth(),
                        label = { Text(f.label + pageTag, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = !f.multiline, minLines = if (f.multiline) 3 else 1, enabled = !f.readOnly,
                        shape = RoundedCornerShape(6.dp),
                    )
                    FieldKind.Check -> Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(f.label + pageTag, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Switch(v != "Off" && v.isNotEmpty(), { values[f.name] = if (it) "Yes" else "Off" }, enabled = !f.readOnly)
                    }
                    FieldKind.Radio, FieldKind.Choice -> Column {
                        Text(f.label + pageTag, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            f.options.forEach { o ->
                                FilterChip(selected = v == o, onClick = { if (!f.readOnly) values[f.name] = o }, label = { Text(o) })
                            }
                        }
                    }
                    FieldKind.Signature -> Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Draw, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text("${f.label}$pageTag — sign it with Add › Signature", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        if (!fields.isNullOrEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Lock answers", style = MaterialTheme.typography.titleSmall)
                    Text("Flatten fields into the page", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(flatten, { flatten = it })
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().padding(bottom = 20.dp), contentAlignment = Alignment.Center) {
                BusyButton("Apply", busy) {
                    val changed = values.filter { (k, value) -> fields.firstOrNull { it.name == k }?.value != value }
                    onApply(changed, flatten)
                }
            }
        }
    }
}

// ───────────────────────── Contents & go to page ─────────────────────────

@Composable
fun ContentsSheet(outline: List<OutlineItem>?, pageCount: Int, current: Int, onGo: (Int) -> Unit) {
    var target by remember { mutableFloatStateOf(current.toFloat()) }
    Column(Modifier.fillMaxWidth().fillMaxHeight(.85f).padding(horizontal = 20.dp)) {
        Text("Go to page", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${target.toInt() + 1}", style = MaterialTheme.typography.displaySmall, modifier = Modifier.width(84.dp))
            Text("of $pageCount", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = { onGo(target.toInt()) }, shape = RoundedCornerShape(6.dp)) { Text("Go") }
        }
        if (pageCount > 1) Slider(target, { target = it }, valueRange = 0f..(pageCount - 1).toFloat(),
            steps = (pageCount - 2).coerceIn(0, 200))
        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        Text("Contents", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        when {
            outline == null -> Text("Reading bookmarks…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            outline.isEmpty() -> Text("This PDF has no bookmarks.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(outline) { o ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                            .bouncyClick(enabled = o.pageIndex >= 0) { onGo(o.pageIndex) }
                            .padding(start = (o.depth * 16).dp + 4.dp, end = 4.dp, top = 11.dp, bottom = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(o.title, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                            style = if (o.depth == 0) MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium) else MaterialTheme.typography.bodyMedium)
                        if (o.pageIndex >= 0) Text("${o.pageIndex + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ───────────────────────── Watermark ─────────────────────────

private val watermarkColors = listOf(0x8A8A8A, 0xE5484D, 0x2E4BFF, 0x1F9D55)

@Composable
fun WatermarkSheet(busy: Boolean, onApply: (String, Int, Float, Boolean, Float) -> Unit) {
    var text by remember { mutableStateOf("CONFIDENTIAL") }
    var color by remember { mutableIntStateOf(watermarkColors[0]) }
    var opacity by remember { mutableFloatStateOf(.18f) }
    var diagonal by remember { mutableStateOf(true) }
    var scale by remember { mutableFloatStateOf(1f) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        Text("Watermark", style = MaterialTheme.typography.headlineSmall)
        Text("Stamped on every page, above the content.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            // live preview
            Box(
                Modifier.width(112.dp).aspectRatio(.7071f).shadow(6.dp, RoundedCornerShape(3.dp)).background(Color.White, RoundedCornerShape(3.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(9) { i -> Box(Modifier.fillMaxWidth(if (i % 3 == 2) .6f else 1f).height(3.dp).background(Color(0xFFDDDDDD))) }
                }
                Text(
                    text.ifBlank { " " }, maxLines = 1, fontWeight = FontWeight.Bold,
                    color = Color(0xFF000000.toInt() or color).copy(alpha = (opacity * 1.6f).coerceAtMost(1f)),
                    fontSize = (13 * scale * (12f / text.length.coerceIn(4, 30))).coerceIn(5f, 30f).sp,
                    modifier = Modifier.rotate(if (diagonal) -54.7f else 0f),
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                OutlinedTextField(text, { text = it.take(60) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Text") }, shape = RoundedCornerShape(6.dp))
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("DRAFT", "COPY", "PAID", "SAMPLE").forEach { p ->
                        FilterChip(text == p, { text = p }, label = { Text(p, style = MaterialTheme.typography.labelSmall) })
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            watermarkColors.forEach { c ->
                Box(
                    Modifier.padding(end = 10.dp).size(30.dp).clip(CircleShape).background(Color(0xFF000000.toInt() or c))
                        .then(if (c == color) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                        .bouncyClick { color = c },
                )
            }
            Spacer(Modifier.weight(1f))
            Text("Diagonal", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(8.dp))
            Switch(diagonal, { diagonal = it })
        }
        LabeledSlider("Opacity", "${(opacity * 100).toInt()}%", opacity, .06f..0.6f) { opacity = it }
        LabeledSlider("Size", "${(scale * 100).toInt()}%", scale, .4f..1.3f) { scale = it }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BusyButton("Apply", busy, enabled = text.isNotBlank()) { onApply(text.trim(), color, opacity, diagonal, scale) }
        }
    }
}

@Composable
private fun LabeledSlider(label: String, value: String, v: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(72.dp))
        Slider(v, onChange, Modifier.weight(1f), valueRange = range)
        Text(value, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(48.dp), textAlign = TextAlign.End)
    }
}

// ───────────────────────── Page numbers ─────────────────────────

private val numberFormats = listOf("{n}", "Page {n}", "{n} / {total}", "Page {n} of {total}", "– {n} –")

@Composable
fun PageNumbersSheet(pageCount: Int, busy: Boolean, onApply: (String, NumberPosition, Float, Int, Boolean) -> Unit) {
    var format by remember { mutableStateOf(numberFormats[2]) }
    var pos by remember { mutableStateOf(NumberPosition.BottomCenter) }
    var size by remember { mutableFloatStateOf(10f) }
    var start by remember { mutableIntStateOf(1) }
    var skipFirst by remember { mutableStateOf(false) }
    val total = pageCount - if (skipFirst) 1 else 0
    val sample = format.replace("{n}", "$start").replace("{total}", "${total + start - 1}")
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        Text("Page numbers", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(14.dp))
        Row {
            Box(Modifier.width(100.dp).aspectRatio(.7071f).shadow(6.dp, RoundedCornerShape(3.dp)).background(Color.White, RoundedCornerShape(3.dp))) {
                Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(8) { i -> Box(Modifier.fillMaxWidth(if (i % 3 == 2) .6f else 1f).height(3.dp).background(Color(0xFFDDDDDD))) }
                }
                Text(
                    sample, fontSize = (size * .55f).sp, color = Color(0xFF3A3A3A), maxLines = 1,
                    modifier = Modifier.align(
                        when (pos) {
                            NumberPosition.BottomCenter -> Alignment.BottomCenter
                            NumberPosition.BottomRight -> Alignment.BottomEnd
                            NumberPosition.BottomLeft -> Alignment.BottomStart
                            NumberPosition.TopRight -> Alignment.TopEnd
                        },
                    ).padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.width(16.dp))
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                numberFormats.forEach { f ->
                    FilterChip(format == f, { format = f }, label = { Text(f.replace("{n}", "1").replace("{total}", "$pageCount"), style = MaterialTheme.typography.labelSmall) })
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NumberPosition.entries.forEach { p -> FilterChip(pos == p, { pos = p }, label = { Text(p.label) }) }
        }
        LabeledSlider("Size", "${size.toInt()} pt", size, 7f..16f) { size = it }
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Start at", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(72.dp))
            TextButton(onClick = { if (start > 0) start-- }) { Text("−", style = MaterialTheme.typography.titleLarge) }
            Text("$start", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(36.dp), textAlign = TextAlign.Center)
            TextButton(onClick = { start++ }) { Text("+", style = MaterialTheme.typography.titleLarge) }
            Spacer(Modifier.weight(1f))
            Text("Skip cover", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(8.dp))
            Switch(skipFirst, { skipFirst = it }, enabled = pageCount > 1)
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BusyButton("Apply", busy) { onApply(format, pos, size, start, skipFirst) }
        }
    }
}

// ───────────────────────── Compress ─────────────────────────

@Composable
fun CompressSheet(size: Long, busy: Boolean, onApply: (CompressLevel) -> Unit) {
    var level by remember { mutableStateOf(CompressLevel.Balanced) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        Text("Compress", style = MaterialTheme.typography.headlineSmall)
        Text("Now ${formatSize(size)}. Photos are re-encoded; text and vectors stay sharp.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        CompressLevel.entries.forEach { l ->
            val selected = l == level
            val border by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, label = "cb")
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(6.dp))
                    .border(if (selected) 2.dp else 1.dp, border, RoundedCornerShape(6.dp))
                    .bouncyClick { level = l }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(l.label, style = MaterialTheme.typography.titleSmall)
                    Text(
                        when (l) {
                            CompressLevel.Light -> "Print quality · up to ${l.maxPx}px"
                            CompressLevel.Balanced -> "Great on screen · up to ${l.maxPx}px"
                            CompressLevel.Strong -> "Smallest file · email-friendly"
                        },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AnimatedVisibility(selected, enter = fadeIn(), exit = fadeOut()) {
                    Box(Modifier.size(22.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { BusyButton("Compress", busy) { onApply(level) } }
    }
}

// ───────────────────────── Properties ─────────────────────────

@Composable
fun PropertiesSheet(info: DocInfo?, busy: Boolean, onSave: (String, String, String, String) -> Unit) {
    if (info == null) {
        Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) { Text("Reading…") }
        return
    }
    var title by remember(info) { mutableStateOf(info.title) }
    var author by remember(info) { mutableStateOf(info.author) }
    var subject by remember(info) { mutableStateOf(info.subject) }
    var keywords by remember(info) { mutableStateOf(info.keywords) }
    val df = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Properties", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Title") }, singleLine = true, shape = RoundedCornerShape(6.dp))
        OutlinedTextField(author, { author = it }, Modifier.fillMaxWidth(), label = { Text("Author") }, singleLine = true, shape = RoundedCornerShape(6.dp))
        OutlinedTextField(subject, { subject = it }, Modifier.fillMaxWidth(), label = { Text("Subject") }, singleLine = true, shape = RoundedCornerShape(6.dp))
        OutlinedTextField(keywords, { keywords = it }, Modifier.fillMaxWidth(), label = { Text("Keywords") }, singleLine = true, shape = RoundedCornerShape(6.dp))
        Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Fact("Pages", "${info.pages}")
                Fact("Size", formatSize(info.fileSize))
                Fact("PDF version", "%.1f".format(info.pdfVersion))
                Fact("Form", if (info.hasForm) "Yes" else "No")
                info.created?.let { Fact("Created", df.format(java.util.Date(it))) }
                info.modified?.let { Fact("Modified", df.format(java.util.Date(it))) }
                if (info.creator.isNotBlank()) Fact("Made with", info.creator)
                if (info.producer.isNotBlank()) Fact("Producer", info.producer)
            }
        }
        val changed = title != info.title || author != info.author || subject != info.subject || keywords != info.keywords
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BusyButton("Save", busy, enabled = changed) { onSave(title, author, subject, keywords) }
        }
    }
}

@Composable
private fun Fact(k: String, v: String) {
    Row {
        Text(k, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(96.dp))
        Text(v, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

// ───────────────────────── Protect ─────────────────────────

@Composable
fun ProtectSheet(onSave: (String, Boolean, Boolean) -> Unit) {
    var pw by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var print by remember { mutableStateOf(true) }
    var copy by remember { mutableStateOf(false) }
    val mismatch = again.isNotEmpty() && again != pw
    val ok = pw.length >= 4 && pw == again
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(Icons.Rounded.Lock, MaterialTheme.colorScheme.onPrimary, MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Protect with password", style = MaterialTheme.typography.titleLarge)
                Text("Saves a locked copy · AES-256", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val vt = if (show) VisualTransformation.None else PasswordVisualTransformation()
        OutlinedTextField(
            pw, { pw = it }, Modifier.fillMaxWidth(), label = { Text("Password") }, singleLine = true, visualTransformation = vt,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), shape = RoundedCornerShape(6.dp),
            trailingIcon = { IconButton(onClick = { show = !show }) { Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Show password") } },
            supportingText = { if (pw.isNotEmpty() && pw.length < 4) Text("At least 4 characters") },
        )
        OutlinedTextField(
            again, { again = it }, Modifier.fillMaxWidth(), label = { Text("Repeat password") }, singleLine = true, visualTransformation = vt,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), shape = RoundedCornerShape(6.dp),
            isError = mismatch, supportingText = { if (mismatch) Text("Passwords don't match") },
        )
        SwitchRow("Allow printing", print) { print = it }
        SwitchRow("Allow copying text", copy) { copy = it }
        Text("Your working copy in Retype stays unlocked. Keep the password safe — it can't be recovered.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Button(onClick = { onSave(pw, print, copy) }, enabled = ok, shape = RoundedCornerShape(6.dp), modifier = Modifier.height(52.dp)) {
                Text("Save locked copy")
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked, onChange)
    }
}

// ───────────────────────── Page range picker ─────────────────────────

/** Parses "1-3, 5, 8-" into zero-based page indices. */
fun parseRanges(text: String, pageCount: Int): List<Int> {
    val out = LinkedHashSet<Int>()
    for (part in text.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }) {
        val m = Regex("^(\\d*)\\s*[-–]\\s*(\\d*)$").find(part)
        if (m != null) {
            val a = m.groupValues[1].toIntOrNull() ?: 1
            val b = m.groupValues[2].toIntOrNull() ?: pageCount
            for (p in minOf(a, b)..maxOf(a, b)) if (p in 1..pageCount) out.add(p - 1)
        } else part.toIntOrNull()?.let { if (it in 1..pageCount) out.add(it - 1) }
    }
    return out.toList()
}

@Composable
fun PageRangeSheet(title: String, action: String, pageCount: Int, current: Int, onConfirm: (List<Int>) -> Unit) {
    var choice by remember { mutableIntStateOf(0) }
    var custom by remember { mutableStateOf("1-${pageCount.coerceAtMost(3)}") }
    val pages = when (choice) {
        0 -> listOf(current)
        1 -> (0 until pageCount).toList()
        else -> parseRanges(custom, pageCount)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(choice == 0, { choice = 0 }, label = { Text("This page (${current + 1})") })
            FilterChip(choice == 1, { choice = 1 }, label = { Text("All $pageCount") })
            FilterChip(choice == 2, { choice = 2 }, label = { Text("Choose…") })
        }
        AnimatedVisibility(choice == 2, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            OutlinedTextField(custom, { custom = it }, Modifier.fillMaxWidth(), label = { Text("Pages, e.g. 1-3, 5") }, singleLine = true,
                shape = RoundedCornerShape(6.dp), supportingText = { Text("${pages.size} page${if (pages.size == 1) "" else "s"}") })
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Button(onClick = { onConfirm(pages) }, enabled = pages.isNotEmpty(), shape = RoundedCornerShape(6.dp), modifier = Modifier.height(52.dp)) {
                Text(action)
            }
        }
    }
}

// ───────────────────────── Locked PDF ─────────────────────────

@Composable
fun LockedState(error: String?, busy: Boolean, onUnlock: (String) -> Unit, onBack: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconBubble(Icons.Rounded.Lock, MaterialTheme.colorScheme.onPrimary, MaterialTheme.colorScheme.primary, size = 72.dp)
        Spacer(Modifier.height(20.dp))
        Text("This PDF is locked", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(6.dp))
        Text("Enter its password once — Retype keeps an unlocked working copy on this device.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            pw, { pw = it }, Modifier.fillMaxWidth(), label = { Text("Password") }, singleLine = true,
            visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), shape = RoundedCornerShape(6.dp),
            trailingIcon = { IconButton(onClick = { show = !show }) { Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Show password") } },
            isError = error != null, supportingText = { error?.let { Text(it) } },
        )
        Spacer(Modifier.height(12.dp))
        BusyButton("Unlock", busy, enabled = pw.isNotEmpty()) { onUnlock(pw) }
        TextButton(onClick = onBack) { Text("Back to library") }
    }
}

// ───────────────────────── Printing ─────────────────────────

fun printPdf(context: Context, file: File, name: String) {
    val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
    val adapter = object : PrintDocumentAdapter() {
        override fun onLayout(old: PrintAttributes?, new: PrintAttributes?, cancel: CancellationSignal?, cb: LayoutResultCallback, extras: Bundle?) {
            if (cancel?.isCanceled == true) { cb.onLayoutCancelled(); return }
            cb.onLayoutFinished(PrintDocumentInfo.Builder(name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), true)
        }

        override fun onWrite(pages: Array<out PageRange>?, dest: ParcelFileDescriptor, cancel: CancellationSignal?, cb: WriteResultCallback) {
            try {
                FileInputStream(file).use { input -> FileOutputStream(dest.fileDescriptor).use { input.copyTo(it) } }
                cb.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                cb.onWriteFailed(e.message)
            }
        }
    }
    pm.print(name, adapter, PrintAttributes.Builder().build())
}

