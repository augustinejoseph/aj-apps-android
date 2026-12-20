package com.aj.apps.library

import com.aj.apps.shared.appActionHaptics
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Toc
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// Chrome overlays the same viewport in both modes; only controls react to system bar insets.
@Composable
internal fun LibraryReaderLayout(overlay: Boolean = true, showChrome: Boolean,
                                 toolbar: @Composable () -> Unit, navigation: @Composable () -> Unit,
                                 content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top))) {
        Column(Modifier.fillMaxSize().then(if (overlay) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical)))) {
            if (!overlay && showChrome) toolbar()
            content()
            if (!overlay && showChrome) navigation()
        }
        if (overlay && showChrome) {
            Surface(Modifier.align(Alignment.TopCenter).fillMaxWidth(), shadowElevation = 3.dp) {
                Column(Modifier.statusBarsPadding()) { toolbar() }
            }
            Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), shadowElevation = 3.dp) {
                Column(Modifier.navigationBarsPadding()) { navigation() }
            }
        }
    }
}

@Composable
fun LibraryReaderToolbar(title: String, tab: String, search: String, onSearch: (String) -> Unit,
                         onBack: () -> Unit, onTab: (String) -> Unit, onSettings: () -> Unit, onContents: () -> Unit,
                         onRefresh: () -> Unit, refreshing: Boolean, busy: Boolean, onDownload: () -> Unit,
                         onBookmark: (() -> Unit)?, onNote: (() -> Unit)?, onFinish: (() -> Unit)?, onReset: () -> Unit, savedOffline: Boolean = false, sections: List<String> = listOf("Read", "Cards", "Notes", "Highlights", "Processing", "Details")) {
    var searchOpen by rememberSaveable { mutableStateOf(search.isNotBlank()) }
    var destinations by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    LaunchedEffect(searchOpen) { if (searchOpen) requester.requestFocus() }
    val closeSearch = { searchOpen = false; onSearch("") }
    BackHandler(enabled = searchOpen, onBack = closeSearch)
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = if (searchOpen) closeSearch else onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, if (searchOpen) "Close book search" else "Back to books") }
            if (searchOpen) {
                OutlinedTextField(search, onSearch, singleLine = true, placeholder = { Text("Search in book") },
                    trailingIcon = { IconButton(onClick = closeSearch) { Icon(Icons.Outlined.Close, "Clear book search") } },
                    modifier = Modifier.weight(1f).padding(end = 8.dp).focusRequester(requester))
            } else {
                Box(Modifier.weight(1f)) {
                    TextButton(onClick = { destinations = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Serif), color = MaterialTheme.colorScheme.onSurface)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(tab, style = MaterialTheme.typography.labelSmall)
                                Icon(Icons.Outlined.ArrowDropDown, "Book sections", Modifier.size(16.dp))
                            }
                        }
                    }
                    DropdownMenu(expanded = destinations, modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { destinations = false }) {
                        sections.forEach { name ->
                            DropdownMenuItem(text = { Text(name) }, onClick = { destinations = false; onTab(name) },
                                trailingIcon = { if (tab == name) Icon(Icons.Outlined.Check, "Selected") })
                        }
                    }
                }
                IconButton(onClick = { searchOpen = true }) { Icon(Icons.Outlined.Search, "Search in book") }
                IconButton(onClick = onSettings) { Icon(Icons.Outlined.TextFields, "Reading settings") }
                Box {
                    IconButton(onClick = { more = true }) { Icon(Icons.Outlined.MoreVert, "Book actions") }
                    DropdownMenu(expanded = more, modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = { more = false }) {
                        if (tab == "Read") {
                            DropdownMenuItem(text = { Text("Contents") }, leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Toc, null) }, enabled = onBookmark != null,
                                onClick = { more = false; onContents() })
                            DropdownMenuItem(text = { Text("Bookmark section") }, leadingIcon = { Icon(Icons.Outlined.BookmarkBorder, null) }, enabled = !busy && onBookmark != null,
                                onClick = { more = false; onBookmark?.invoke() })
                            DropdownMenuItem(text = { Text("Add note") }, leadingIcon = { Icon(Icons.Outlined.EditNote, null) }, enabled = !busy && onNote != null,
                                onClick = { more = false; onNote?.invoke() })
                            HorizontalDivider()
                        }
                        if (!savedOffline) DropdownMenuItem(text = { Text("Save offline") }, leadingIcon = { Icon(Icons.Outlined.Download, null) }, enabled = !busy,
                            onClick = { more = false; onDownload() })
                        DropdownMenuItem(text = { Text("Refresh") }, leadingIcon = { Icon(Icons.Outlined.Refresh, null) }, enabled = !busy && !refreshing,
                            onClick = { more = false; onRefresh() })
                        if (tab == "Read" && onFinish != null) {
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text("Mark finished") }, enabled = !busy, onClick = { more = false; onFinish() })
                            DropdownMenuItem(text = { Text("Reset progress") }, enabled = !busy, onClick = { more = false; onReset() })
                        }
                    }
                }
            }
        }
        HorizontalDivider()
    }
}

@Composable
fun LibraryReadingNavigation(page: Int, count: Int, busy: Boolean, onPrevious: () -> Unit, onNext: () -> Unit, onContents: () -> Unit, onFullscreen: () -> Unit = {}, canPrevious: Boolean = page > 0, canNext: Boolean = page < count - 1, pageLabel: String? = null) {
    Surface(tonalElevation = 2.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(enabled = canPrevious && !busy, onClick = onPrevious) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Previous section") }
            TextButton(onClick = onContents) {
                Icon(Icons.AutoMirrored.Outlined.Toc, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(pageLabel ?: "${page + 1} / $count", style = MaterialTheme.typography.labelLarge)
            }
            Row {
                IconButton(enabled = canNext && !busy, onClick = onNext) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, "Next section") }
                IconButton(onClick = onFullscreen) { Icon(Icons.Outlined.Fullscreen, "Read fullscreen") }
            }
        }
    }
}
