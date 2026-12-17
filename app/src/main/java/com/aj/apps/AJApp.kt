package com.aj.apps

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aj.apps.shared.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AJApp(model: PreviewModel, appearance: Appearance, onAppearance: (Appearance) -> Unit) {
    val name by model.module.collectAsStateWithLifecycle()
    val module = Module.valueOf(name)
    val destination by model.destination(module).collectAsStateWithLifecycle()
    val draft by model.draft(module).collectAsStateWithLifecycle()
    var apps by rememberSaveable { mutableStateOf(false) }
    var editor by rememberSaveable { mutableStateOf(false) }
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    HomeScreen(module, destination, appearance, onAppearance, { apps = true }, { model.select(module, it) }, { editor = true }) {
        if (destination == 3) {
            item { SectionTitle("More") }
            items(module.more.size) { index ->
                TextButton(onClick = { detail = module.more[index] }, modifier = Modifier.fillMaxWidth()) { Text(module.more[index]) }
            }
        } else if (destination == 0) homeCards(module)
        else {
            item { SectionTitle(module.destinations[destination]) }
            item { AJCard("${module.destinations[destination]} preview", "This destination is reserved for the audited native workflow. No account is connected.") }
            if (module == Module.Journal && destination == 2) items(SyncState.entries.size) { i ->
                AJCard("Sample task ${i + 1}", "Illustrative queue state", SyncState.entries[i])
            }
        }
    }
    if (apps) ModalBottomSheet(onDismissRequest = { apps = false }) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            SectionTitle("Your AJ apps")
            Text("One space for your everyday.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Module.entries.forEach { app ->
                TextButton(onClick = { model.switch(app); apps = false }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Icon(moduleIcon(app), null); Spacer(Modifier.width(16.dp))
                    Text(app.title, modifier = Modifier.weight(1f))
                    if (module == app) Icon(Icons.Outlined.Check, "Selected")
                }
            }
        }
    }
    if (editor) ModalBottomSheet(onDismissRequest = { editor = false }) {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SectionTitle("${module.create} · sample")
            Text("Preview draft only. Retained while switching apps and appearance; no upload or recording.")
            OutlinedTextField(value = draft, onValueChange = { model.write(module, it) }, label = { Text("${module.title} preview draft") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
            Button(onClick = { editor = false }) { Text("Keep preview draft") }
        }
    }
    detail?.let { title -> AlertDialog(onDismissRequest = { detail = null }, title = { Text(title) }, text = { Text("${module.title} $title is part of a later functional milestone. This build contains sample content and no connected account.") }, confirmButton = { TextButton(onClick = { detail = null }) { Text("Close") } }) }
}

@Composable
fun HomeScreen(module: Module, destination: Int, appearance: Appearance, onAppearance: (Appearance) -> Unit, onApps: () -> Unit, onSelect: (Int) -> Unit, onCreate: () -> Unit, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column(Modifier.statusBarsPadding().background(MaterialTheme.colorScheme.background)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(moduleIcon(module), null, tint = MaterialTheme.colorScheme.primary)
                    Text("AJ ${module.title}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(start = 10.dp))
                    TextButton(onClick = onApps) { Icon(Icons.Outlined.Apps, null); Spacer(Modifier.width(6.dp)); Text("Apps") }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
        bottomBar = {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 8.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FloatingActionButton(onClick = onCreate, containerColor = MaterialTheme.colorScheme.primaryContainer) { Icon(Icons.Outlined.Add, module.create) }
                Surface(shape = RoundedCornerShape(28.dp), tonalElevation = 4.dp, shadowElevation = 3.dp, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    val cellWidth = maxOf(76.dp, maxWidth / 4)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
                        module.destinations.forEachIndexed { index, label ->
                            FilledTonalButton(onClick = { onSelect(index) }, modifier = Modifier.widthIn(min = cellWidth).semantics { selected = index == destination },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(containerColor = if (index == destination) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface, contentColor = if (index == destination) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(destinationIcon(label), null, modifier = Modifier.size(20.dp))
                                    Text(label, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Text("DESIGN PREVIEW · SAMPLE CONTENT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (BuildConfig.DEBUG) {
                    Text("Appearance · temporary debug control", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 12.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Appearance.entries.forEach { mode -> FilterChip(selected = appearance == mode, onClick = { onAppearance(mode) }, label = { Text(mode.name) }) }
                    }
                }
            }
            content()
            item { Text("Sample data stays on this device. Functional integration follows in later milestones.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.homeCards(module: Module) {
    when (module) {
        Module.Journal -> {
            item { SectionTitle("A little space\nfor your day.") }
            item { Text("THURSDAY, 17 DECEMBER", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            item { AJCard("The quiet on the way home", "A few thoughts from an evening walk. Small things felt worth remembering today.\n\nSample text entry · 6:30 pm", SyncState.Synchronized, editorial = true) }
            item { AJCard("A thought, still taking shape", "Sample voice entry · 02:14\nAudio capture begins in milestone 3.", SyncState.Local) }
            item { AJCard("Moments from the weekend", "Sample photo collection · 4 photos", SyncState.Waiting) }
        }
        Module.Notes -> {
            item { SectionTitle("Make room\nfor an idea.") }
            item { Text("YOUR NOTES", style = MaterialTheme.typography.labelMedium) }
            item { AJCard("Things worth coming back to", "An idea for a weekend project, a passage from a book, a question to explore.\n\nSample note · Personal", SyncState.Local) }
            item { AJCard("Monthly expenses", "Sample ledger · ₹12,480\nFinancial records are illustrative.") }
            item { AJCard("Reading list", "Three ideas to explore this month.\nSample note · Personal", SyncState.Synchronized) }
        }
        Module.Health -> {
            item { SectionTitle("Good morning.\nKeep showing up.") }
            item { NutritionCard() }
            item { AJCard("Today's training", "Upper body · sample plan\n4 exercises · about 45 minutes") }
            item { AJCard("A steady rhythm", "Sample weight · 72.4 kg\nProgress is a pattern, not a single day.") }
        }
        Module.Library -> {
            item { SectionTitle("Between the pages.") }
            item { Text("CONTINUE READING", style = MaterialTheme.typography.labelMedium) }
            item { AJCard("A field guide to attention", "Sample book · Chapter 4\nA slower way to notice the world.", editorial = true) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinearProgressIndicator(progress = { 0.42f }, modifier = Modifier.fillMaxWidth(), color = LocalStatusColors.current.chart)
                    Text("42% · sample reading progress", style = MaterialTheme.typography.labelMedium)
                }
            }
            item { AJCard("The shape of everyday things", "Sample book · To read", editorial = true) }
            item { AJCard("A passage to remember", "Sample bookmark · Chapter 2", SyncState.Synchronized) }
        }
    }
}

@Composable fun SectionTitle(text: String) { Text(text, style = MaterialTheme.typography.headlineMedium, fontFamily = FontFamily.Serif) }
enum class SyncState(val label: String) { Local("Saved locally"), Waiting("Waiting to upload"), Uploading("Uploading"), Processing("Processing"), Failed("Failed"), Synchronized("Synchronized") }
@Composable fun StatusLabel(state: SyncState) {
    val colors = LocalStatusColors.current
    val color = when (state) { SyncState.Local, SyncState.Synchronized -> colors.saved; SyncState.Waiting -> colors.waiting; SyncState.Uploading, SyncState.Processing -> colors.active; SyncState.Failed -> colors.failed }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(if (state == SyncState.Failed) Icons.Outlined.ErrorOutline else Icons.Outlined.Circle, null, tint = color, modifier = Modifier.size(14.dp))
        Text("Sample · ${state.label}", style = MaterialTheme.typography.labelSmall, color = color)
    }
}
@Composable fun AJCard(title: String, body: String, status: SyncState? = null, editorial: Boolean = false) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontFamily = if (editorial) FontFamily.Serif else FontFamily.Default)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            status?.let { StatusLabel(it) }
        }
    }
}
@Composable private fun NutritionCard() {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Nutrition today · sample", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(progress = { 0.68f }, modifier = Modifier.size(88.dp), color = LocalStatusColors.current.chart, strokeWidth = 8.dp)
                    Text("68%", style = MaterialTheme.typography.titleLarge)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Protein     96 / 130 g", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    Text("Carbs      180 / 250 g", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    Text("Fat          42 / 65 g", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
            }
            HorizontalDivider()
            Text("1,480 / 2,200 kcal", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium)
        }
    }
}
private fun moduleIcon(module: Module): ImageVector = when (module) { Module.Journal -> Icons.AutoMirrored.Outlined.MenuBook; Module.Notes -> Icons.Outlined.Description; Module.Health -> Icons.Outlined.FavoriteBorder; Module.Library -> Icons.Outlined.LocalLibrary }
private fun destinationIcon(label: String): ImageVector = when (label) {
    "More" -> Icons.Outlined.Menu
    "Photos" -> Icons.Outlined.PhotoLibrary
    "Queue" -> Icons.Outlined.Sync
    "Expenses", "Loans" -> Icons.Outlined.AccountBalanceWallet
    "Diet" -> Icons.Outlined.Restaurant
    "Train" -> Icons.Outlined.FitnessCenter
    "Home" -> Icons.Outlined.Home
    "Bookmarked" -> Icons.Outlined.BookmarkBorder
    else -> Icons.AutoMirrored.Outlined.MenuBook
}

@Composable private fun HomePreview(module: Module, appearance: Appearance) {
    AJTheme(appearance) { HomeScreen(module, 0, appearance, {}, {}, {}, {}) { homeCards(module) } }
}
@Preview(name = "Journal Light", showBackground = true, widthDp = 393, heightDp = 852) @Composable fun JournalLight() = HomePreview(Module.Journal, Appearance.Light)
@Preview(name = "Journal Dark", showBackground = true, widthDp = 393, heightDp = 852) @Composable fun JournalDark() = HomePreview(Module.Journal, Appearance.Dark)
@Preview(name = "Notes Light", showBackground = true, widthDp = 393, heightDp = 852) @Composable fun NotesLight() = HomePreview(Module.Notes, Appearance.Light)
@Preview(name = "Notes Dark", showBackground = true, widthDp = 393, heightDp = 852) @Composable fun NotesDark() = HomePreview(Module.Notes, Appearance.Dark)
@Preview(name = "Health Light", showBackground = true, widthDp = 393, heightDp = 852) @Composable fun HealthLight() = HomePreview(Module.Health, Appearance.Light)
@Preview(name = "Health Dark", showBackground = true, widthDp = 393, heightDp = 852) @Composable fun HealthDark() = HomePreview(Module.Health, Appearance.Dark)
@Preview(name = "Library Light", showBackground = true, widthDp = 393, heightDp = 852) @Composable fun LibraryLight() = HomePreview(Module.Library, Appearance.Light)
@Preview(name = "Library Dark", showBackground = true, widthDp = 393, heightDp = 852) @Composable fun LibraryDark() = HomePreview(Module.Library, Appearance.Dark)
