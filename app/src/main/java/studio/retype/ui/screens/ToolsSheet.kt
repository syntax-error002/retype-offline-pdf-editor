package studio.retype.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import studio.retype.pdf.FindMatch
import studio.retype.pdf.SmartKind
import studio.retype.pdf.TextRun
import studio.retype.ui.EditorState
import studio.retype.ui.EditorViewModel
import studio.retype.ui.components.bouncyClick
import studio.retype.ui.components.shimmer

@Composable
fun ToolsSheet(state: EditorState, vm: EditorViewModel, initialTab: Int, onJump: (TextRun) -> Unit, onDone: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    Column(Modifier.navigationBarsPadding()) {
        Text("Smart tools", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(8.dp))
        SecondaryTabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
            Tab(tab == 0, { tab = 0 }, text = { Text("Find & replace") }, icon = { Icon(Icons.Rounded.FindReplace, null) })
            Tab(tab == 1, { tab = 1 }, text = { Text("Smart fields") }, icon = { Icon(Icons.Rounded.Payments, null) })
        }
        AnimatedContent(
            tab,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(260)) { it / 5 * dir } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(200)) { -it / 5 * dir } + fadeOut(tween(120)))
            },
            label = "tools",
        ) { t ->
            if (t == 0) FindReplace(state, vm, onJump, onDone) else SmartFields(state, vm, onJump)
        }
    }
}

private val fieldColorsTools @Composable get() = TextFieldDefaults.colors(
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
)

@Composable
private fun FindReplace(state: EditorState, vm: EditorViewModel, onJump: (TextRun) -> Unit, onDone: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var replacement by rememberSaveable { mutableStateOf("") }
    var matchCase by rememberSaveable { mutableStateOf(false) }
    var bar by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(query, matchCase, state.version) { delay(200); vm.find(query, matchCase) }
    val results = if (query.isEmpty()) emptyList() else state.findResults

    Column(Modifier.padding(horizontal = 24.dp).padding(top = 16.dp, bottom = 24.dp)) {
        TextField(
            query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Find in document") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true, shape = RoundedCornerShape(6.dp), colors = fieldColorsTools,
        )
        Spacer(Modifier.height(8.dp))
        TextField(
            replacement, { replacement = it }, Modifier.fillMaxWidth(), placeholder = { Text("Replace with") },
            leadingIcon = { Icon(Icons.Rounded.FindReplace, null) }, singleLine = true, shape = RoundedCornerShape(6.dp), colors = fieldColorsTools,
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(matchCase, { matchCase = !matchCase }, label = { Text("Match case") })
            Spacer(Modifier.weight(1f))
            AnimatedContent(results.size, transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) }, label = "count") { n ->
                Text(
                    when { query.isEmpty() -> "Type to search"; n == 0 -> "No matches"; n == 1 -> "1 match"; else -> "$n matches" },
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.heightIn(max = 260.dp)) {
            items(results.take(200), key = { "${it.run.pageIndex}-${it.run.id}-${it.start}" }) { m -> MatchRow(m) { onJump(m.run) } }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Black bar when redacting", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(bar, { bar = it })
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { vm.redactMatches(query, matchCase, bar); onDone() },
                enabled = results.isNotEmpty() && !state.busy,
                modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(6.dp),
            ) { Text("Redact all", color = if (results.isNotEmpty()) MaterialTheme.colorScheme.error else Color.Unspecified) }
            Button(
                onClick = { vm.replaceAll(query, replacement, matchCase); onDone() },
                enabled = results.isNotEmpty() && !state.busy,
                modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(6.dp),
            ) { Text("Replace all") }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Replacements keep each line's original font. Redaction removes the actual characters from the file, not just covers them.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MatchRow(m: FindMatch, onClick: () -> Unit) {
    val t = m.run.text
    val from = (m.start - 24).coerceAtLeast(0)
    val to = (m.end + 32).coerceAtMost(t.length)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).bouncyClick(haptic = false, onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text("p.${m.run.pageIndex + 1}", Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall)
        }
        Spacer(Modifier.width(10.dp))
        Text(
            buildAnnotatedString {
                if (from > 0) append("…")
                append(t.substring(from, m.start))
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, background = MaterialTheme.colorScheme.primary.copy(alpha = .18f))) { append(t.substring(m.start, m.end)) }
                append(t.substring(m.end, to))
                if (to < t.length) append("…")
            },
            style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun iconFor(k: SmartKind): ImageVector = when (k) {
    SmartKind.Amount -> Icons.Rounded.Payments
    SmartKind.Date -> Icons.Rounded.CalendarMonth
    SmartKind.Email -> Icons.Rounded.AlternateEmail
    SmartKind.Phone -> Icons.Rounded.Phone
    SmartKind.Link -> Icons.Rounded.Link
}

@Composable
private fun SmartFields(state: EditorState, vm: EditorViewModel, onJump: (TextRun) -> Unit) {
    LaunchedEffect(state.version) { vm.loadSmart() }
    val fields = state.smart
    Column(Modifier.padding(horizontal = 24.dp).padding(top = 16.dp, bottom = 24.dp)) {
        Text(
            "Every amount, date, email, phone number and link in this document. Tap one to edit it.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        when {
            fields == null -> repeat(3) {
                Box(Modifier.fillMaxWidth().height(44.dp).padding(vertical = 4.dp).clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh).shimmer(MaterialTheme.colorScheme.primary.copy(alpha = .2f)))
            }
            fields.isEmpty() -> Text("Nothing detected on these pages.", style = MaterialTheme.typography.bodyLarge)
            else -> LazyColumn(Modifier.heightIn(max = 460.dp)) {
                SmartKind.entries.forEach { kind ->
                    val group = fields.filter { it.kind == kind }
                    if (group.isEmpty()) return@forEach
                    item(key = kind.name) {
                        Row(Modifier.padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                                Icon(iconFor(kind), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                            Spacer(Modifier.width(10.dp))
                            Text("${kind.label} · ${group.size}", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                    item(key = kind.name + "-chips") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            group.forEach { f ->
                                Surface(
                                    shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.bouncyClick { onJump(f.run) },
                                ) {
                                    Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(f.value, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false))
                                        Spacer(Modifier.width(6.dp))
                                        Text("p.${f.run.pageIndex + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
