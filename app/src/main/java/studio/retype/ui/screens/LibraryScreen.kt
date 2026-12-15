package studio.retype.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import studio.retype.data.RecentDoc
import studio.retype.ui.AppViewModel
import studio.retype.ui.LocalSharedScopes
import studio.retype.ui.components.Haptic
import studio.retype.ui.components.IconBubble
import studio.retype.ui.components.formatSize
import studio.retype.ui.components.pressScale
import studio.retype.ui.components.relativeTime
import studio.retype.ui.components.rememberHaptics
import studio.retype.ui.components.shimmer
import studio.retype.ui.theme.Motion
import studio.retype.ui.theme.RetypeTheme
import studio.retype.ui.theme.ThemeMode

@Composable
fun LibraryScreen(vm: AppViewModel) {
    val recents by vm.recents.collectAsStateWithLifecycle()
    val importing by vm.importing.collectAsStateWithLifecycle()
    val theme by vm.theme.collectAsStateWithLifecycle()
    val haptics by vm.haptics.collectAsStateWithLifecycle()
    val strict by vm.strict.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val grid = rememberLazyGridState()
    var listTop by remember { mutableStateOf(true) }
    val expandedFab = listTop
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<RecentDoc?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val haptic = rememberHaptics()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::openUri) }
    var showScanner by rememberSaveable { mutableStateOf(false) }
    val scanning by vm.scanning.collectAsState()
    if (showScanner) ScanScreen(busy = scanning, onDismiss = { if (!scanning) showScanner = false }) { pages, ocr ->
        vm.scanToPdf(pages, ocr) { showScanner = false }
    }
    val combinePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> if (uris.isNotEmpty()) vm.combine(uris) }
    val imagesPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris -> if (uris.isNotEmpty()) vm.imagesToPdf(uris) }
    var fabMenu by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val filtered = remember(recents, query) {
        if (query.isBlank()) recents else recents.filter { it.name.contains(query, ignoreCase = true) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { haptic(Haptic.Tick); picker.launch(arrayOf("application/pdf")) },
                expanded = expandedFab,
                icon = { Icon(Icons.Rounded.FolderOpen, null) },
                text = { Text("Open PDF") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(6.dp),
            )
        },
    ) { pad ->
        Box(Modifier.fillMaxSize()) {
            val list = androidx.compose.foundation.lazy.rememberLazyListState()
            LaunchedEffect(list) {
                androidx.compose.runtime.snapshotFlow { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset < 40 }
                    .collect { listTop = it }
            }
            androidx.compose.foundation.lazy.LazyColumn(
                state = list,
                contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 120.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "masthead") {
                    Masthead(
                        count = recents.size,
                        onSettings = { showSettings = true },
                        onScan = { haptic(Haptic.Tick); showScanner = true },
                        onCombine = { haptic(Haptic.Tick); combinePicker.launch(arrayOf("application/pdf")) },
                        onImages = {
                            haptic(Haptic.Tick)
                            imagesPicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    )
                }
                if (recents.isEmpty()) {
                    item(key = "empty") {
                        EmptyLibrary(Modifier, onOpen = { picker.launch(arrayOf("application/pdf")) }, onSample = vm::openSample)
                    }
                } else {
                    if (recents.size > 4) item(key = "search") { SearchField(query) { query = it } }
                    item(key = "contents") { ContentsHead(filtered.size, query.isNotBlank()) }
                    items(filtered, key = { it.id }) { d ->
                        // Rows rise into place one after another, like sheets being dealt onto the desk.
                        Staggered(filtered.indexOf(d), Modifier.animateItem()) {
                            DocRow(d, vm, Modifier, onOpen = { vm.openRecent(d.id) }, onLong = { haptic(Haptic.Long); menuFor = d })
                        }
                    }
                    if (filtered.isEmpty()) item(key = "nomatch") {
                        Text("No document named “$query”.", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = MarginGutter + 16.dp, top = 20.dp))
                    }
                    if (recents.size == 1 && query.isBlank()) item(key = "sample") { SampleNudge(onSample = vm::openSample) }
                }
            }

            AnimatedVisibility(importing, enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = .32f)), contentAlignment = Alignment.Center) {
                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                        Column(Modifier.padding(24.dp).width(240.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(60.dp, 84.dp).border(1.dp, RetypeTheme.colors.rule).background(androidx.compose.ui.graphics.Color.White)
                                .shimmer(MaterialTheme.colorScheme.primary.copy(alpha = .35f)))
                            Spacer(Modifier.height(16.dp))
                            Text("Reading fonts and layout", style = MaterialTheme.typography.titleSmall)
                            Text("On this phone only", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        ModalBottomSheet(onDismissRequest = { showSettings = false }) {
            SettingsSheet(theme, haptics, strict, vm::setTheme, vm::setHaptics, vm::setStrict)
        }
    }
    menuFor?.let { d ->
        ModalBottomSheet(onDismissRequest = { menuFor = null }) {
            Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
                Text(d.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                ListItem(
                    headlineContent = { Text("Open") },
                    leadingContent = { Icon(Icons.Rounded.Edit, null) },
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).combinedClickable { menuFor = null; vm.openRecent(d.id) },
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                )
                ListItem(
                    headlineContent = { Text("Remove from library") },
                    supportingContent = { Text("Deletes Retype's working copy and its edit history. Your original file isn't touched.") },
                    leadingContent = { Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).combinedClickable { menuFor = null; vm.remove(d.id) },
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                )
            }
        }
    }
}

/** Items rise and fade in, one after another, on first appearance. */
@Composable
private fun Staggered(index: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay((index.coerceAtMost(8) * 45L))
        a.animateTo(1f, spring(.8f, 260f))
    }
    Box(modifier.graphicsLayer {
        alpha = a.value.coerceIn(0f, 1f)
        translationY = (1f - a.value) * 48.dp.toPx()
    }) { content() }
}

/** Width of the margin column; the red margin rule sits on its right edge, like an answer booklet. */
private val MarginGutter = 76.dp

/** Draws the booklet's red margin rule down the left gutter. */
@Composable
private fun Modifier.marginRule(): Modifier {
    val c = RetypeTheme.colors.margin
    return drawBehind {
        val x = MarginGutter.toPx()
        drawLine(c, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height), 1.dp.toPx())
    }
}

/** Draws a ruled line along the bottom edge, starting at the margin. */
@Composable
private fun Modifier.ruled(): Modifier {
    val c = RetypeTheme.colors.rule
    return drawBehind {
        val y = size.height - .5.dp.toPx()
        drawLine(c, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1.dp.toPx())
    }
}

@Composable
private fun Masthead(count: Int, onSettings: () -> Unit, onScan: () -> Unit, onCombine: () -> Unit, onImages: () -> Unit) {
    Column(Modifier.fillMaxWidth().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Retype", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            IconButton(onClick = onSettings) { Icon(Icons.Rounded.Tune, "Settings") }
        }
        Text(
            "Edit a PDF in its own font. Nothing leaves this phone.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp),
        )
        Spacer(Modifier.height(20.dp))
        // Printed field boxes: the three other ways a document gets into the booklet.
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldBox("Scan", Icons.Rounded.DocumentScanner, Modifier.weight(1f), onScan)
            FieldBox("Combine", Icons.Rounded.MergeType, Modifier.weight(1f), onCombine)
            FieldBox("Images", Icons.Rounded.PhotoLibrary, Modifier.weight(1f), onImages)
        }
        Spacer(Modifier.height(24.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outline))
    }
}

@Composable
private fun FieldBox(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(4.dp)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick, role = androidx.compose.ui.semantics.Role.Button)
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(10.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ContentsHead(n: Int, searching: Boolean) {
    Row(
        Modifier.fillMaxWidth().marginRule().ruled().padding(start = MarginGutter + 16.dp, end = 20.dp, top = 22.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(if (searching) "Matches" else "Contents", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        Text("$n", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit) {
    // A fill-in line, not a pill.
    TextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp),
        placeholder = { Text("Find a document") },
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        singleLine = true,
        shape = RoundedCornerShape(0.dp),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = MaterialTheme.colorScheme.primary,
            unfocusedIndicatorColor = MaterialTheme.colorScheme.outline,
            unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
            focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
        ),
    )
}

@Composable
private fun rememberThumb(vm: AppViewModel, d: RecentDoc): Bitmap? =
    produceState<Bitmap?>(null, d.id, d.edits, d.openedAt) { value = vm.thumbnail(d.id) }.value

@Composable
private fun PageThumb(d: RecentDoc, vm: AppViewModel, modifier: Modifier = Modifier) {
    val bmp = rememberThumb(vm, d)
    val shared = LocalSharedScopes.current
    val sharedMod = if (shared != null) with(shared.shared) {
        Modifier.sharedElement(rememberSharedContentState("page-${d.id}-0"), shared.visibility,
            boundsTransform = { _, _ -> spring(.86f, 300f) })
    } else Modifier
    val rule = RetypeTheme.colors.rule
    Box(
        modifier
            .then(sharedMod)
            .aspectRatio(.7071f)
            .shadow(1.dp, RoundedCornerShape(2.dp), ambientColor = RetypeTheme.colors.paperShadow, spotColor = RetypeTheme.colors.paperShadow)
            .clip(RoundedCornerShape(2.dp))
            .background(androidx.compose.ui.graphics.Color.White)
            .border(1.dp, rule, RoundedCornerShape(2.dp)),
    ) {
        Crossfade(bmp, animationSpec = tween(180), label = "thumb") { b ->
            if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
            else Box(Modifier.fillMaxSize().drawBehind {
                // A blank sheet with faint type lines until the real page arrives.
                val pad = size.width * .16f; var y = size.height * .18f
                var i = 0
                while (y < size.height * .82f) {
                    val w = if (i % 4 == 3) .45f else .68f
                    drawLine(rule, androidx.compose.ui.geometry.Offset(pad, y), androidx.compose.ui.geometry.Offset(pad + size.width * w, y), 1.5.dp.toPx())
                    y += size.height * .09f; i++
                }
            })
        }
    }
}

@Composable
private fun DocRow(d: RecentDoc, vm: AppViewModel, modifier: Modifier, onOpen: () -> Unit, onLong: () -> Unit) {
    Row(
        modifier.fillMaxWidth().marginRule().ruled()
            .combinedClickable(onLongClick = onLong, onClick = onOpen)
            .padding(end = 16.dp, top = 12.dp, bottom = 12.dp)
            .heightIn(min = 72.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The sheet sits in the margin, where a booklet puts the question number.
        Box(Modifier.width(MarginGutter), contentAlignment = Alignment.Center) { PageThumb(d, vm, Modifier.width(42.dp)) }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(d.name.removeSuffix(".pdf"), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                "${d.pageCount} page${if (d.pageCount == 1) "" else "s"} · ${formatSize(d.sizeBytes)} · ${relativeTime(d.openedAt)}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            )
        }
        if (d.edits > 0) {
            Spacer(Modifier.width(12.dp))
            Text(
                "${d.edits} edit${if (d.edits == 1) "" else "s"}",
                style = MaterialTheme.typography.labelMedium, color = RetypeTheme.colors.margin,
            )
        }
    }
}

@Composable
private fun SampleNudge(onSample: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().marginRule().ruled().clickable(onClick = onSample).padding(start = MarginGutter + 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Practise on a sample invoice", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text("Change a price or a name and see the original font kept.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary)
    }
}

/** Two blank booklet sheets drifting gently on the desk, waiting for the first document. */
@Composable
private fun FloatingSheets(modifier: Modifier = Modifier) {
    val float = androidx.compose.animation.core.rememberInfiniteTransition(label = "float")
    val y by float.animateFloat(-6f, 6f, androidx.compose.animation.core.infiniteRepeatable(
        tween(2200, easing = Motion.Emphasized), androidx.compose.animation.core.RepeatMode.Reverse), label = "y")
    val tilt by float.animateFloat(-1.2f, 1.2f, androidx.compose.animation.core.infiniteRepeatable(
        tween(3100, easing = Motion.Emphasized), androidx.compose.animation.core.RepeatMode.Reverse), label = "tilt")
    Box(modifier.graphicsLayer { translationY = y.dp.toPx() }) {
        BookletSheet(Modifier.graphicsLayer { rotationZ = -8f + tilt; translationX = -26.dp.toPx() }, lines = false)
        BookletSheet(Modifier.graphicsLayer { rotationZ = 6f - tilt; translationX = 22.dp.toPx(); translationY = 6.dp.toPx() }, lines = true)
    }
}

@Composable
private fun BookletSheet(modifier: Modifier, lines: Boolean) {
    val rule = RetypeTheme.colors.rule
    val margin = RetypeTheme.colors.margin
    Box(
        modifier.size(110.dp, 150.dp)
            .shadow(8.dp, RoundedCornerShape(2.dp), ambientColor = RetypeTheme.colors.paperShadow, spotColor = RetypeTheme.colors.paperShadow)
            .clip(RoundedCornerShape(2.dp))
            .background(androidx.compose.ui.graphics.Color.White)
            .drawBehind {
                var yy = size.height * .2f
                while (yy < size.height * .94f) {
                    drawLine(rule, androidx.compose.ui.geometry.Offset(0f, yy), androidx.compose.ui.geometry.Offset(size.width, yy), 1.dp.toPx())
                    yy += size.height * .085f
                }
                val mx = size.width * .2f
                drawLine(margin, androidx.compose.ui.geometry.Offset(mx, 0f), androidx.compose.ui.geometry.Offset(mx, size.height), 1.dp.toPx())
            },
    ) {
        if (lines) Icon(Icons.Rounded.Description, null, tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.align(Alignment.Center).size(34.dp))
    }
}

@Composable
private fun EmptyLibrary(modifier: Modifier, onOpen: () -> Unit, onSample: () -> Unit) {
    // A fresh contents page: the heading, one ruled line of instruction, and the sample as the first entry.
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().marginRule().ruled().padding(start = MarginGutter + 16.dp, end = 20.dp, top = 22.dp, bottom = 14.dp)) {
            Text("No documents yet", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text("Open the PDF you need to correct with the button below. Retype works on a copy; your original file stays as it is.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SampleNudge(onSample)
        Box(Modifier.fillMaxWidth().height(260.dp).marginRule(), contentAlignment = Alignment.Center) {
            FloatingSheets(Modifier.padding(start = MarginGutter))
        }
    }
}

@Composable
private fun SettingsSheet(theme: ThemeMode, haptics: Boolean, strict: Boolean, onTheme: (ThemeMode) -> Unit, onHaptics: (Boolean) -> Unit, onStrict: (Boolean) -> Unit) {
    Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp).navigationBarsPadding()) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(20.dp))
        Text("Appearance", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            val opts = listOf(
                Triple(ThemeMode.System, "Auto", Icons.Rounded.PhoneAndroid),
                Triple(ThemeMode.Light, "Light", Icons.Rounded.LightMode),
                Triple(ThemeMode.Dark, "Dark", Icons.Rounded.DarkMode),
            )
            opts.forEachIndexed { i, (m, label, icon) ->
                SegmentedButton(
                    selected = theme == m,
                    onClick = { onTheme(m) },
                    shape = SegmentedButtonDefaults.itemShape(i, opts.size),
                    icon = { Icon(icon, null, Modifier.size(18.dp)) },
                ) { Text(label) }
            }
        }
        Spacer(Modifier.height(16.dp))
        ListItem(
            headlineContent = { Text("Strict format") },
            supportingContent = { Text("Warn before any edit changes the font, width or alignment — for documents where formatting must match exactly") },
            leadingContent = { Icon(Icons.Rounded.Rule, null) },
            trailingContent = { Switch(strict, onStrict) },
            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        )
        ListItem(
            headlineContent = { Text("Haptic feedback") },
            supportingContent = { Text("Subtle ticks when you select, snap and save") },
            leadingContent = { Icon(Icons.Rounded.Vibration, null) },
            trailingContent = { Switch(haptics, onHaptics) },
            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        )
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(RetypeTheme.colors.rule))
        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.Lock, null, tint = RetypeTheme.colors.success, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(14.dp))
            Column {
                Text("On this phone only", style = MaterialTheme.typography.titleSmall)
                Text("Retype has no internet permission. Documents, fonts and edits never leave this device.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun FabAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}
