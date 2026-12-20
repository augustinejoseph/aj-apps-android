package com.aj.apps.shared

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Search
import androidx.compose.ui.semantics.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.outlined.Close
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

@Composable
fun AppHeader(title: String, onApps: () -> Unit, syncEnabled: Boolean, syncing: Boolean, onSync: () -> Unit,
    onSearch: (() -> Unit)? = null, searchExpanded: Boolean = false, searchQuery: String = "",
    onQueryChange: (String) -> Unit = {}, onCloseSearch: () -> Unit = {}, onBack: (() -> Unit)? = null) {
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    val close = { focus.clearFocus(); onCloseSearch() }
    BackHandler(enabled = searchExpanded, onBack = close)
    AnimatedContent(targetState = searchExpanded, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(56.dp),
        transitionSpec = { (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 5 }) togetherWith fadeOut(tween(120)) }, label = "Header search") { expanded ->
        if (expanded) {
            OutlinedTextField(searchQuery, onQueryChange, singleLine = true,
                placeholder = { Text("Search") }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = { IconButton(onClick = close) { Icon(Icons.Outlined.Close, "Close search") } },
                modifier = Modifier.fillMaxWidth().focusRequester(requester))
            LaunchedEffect(Unit) { requester.requestFocus() }
        } else Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (onSearch != null) IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, "Search") }
            IconButton(onClick = onSync, enabled = syncEnabled, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
                if (syncing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.Outlined.Sync, "Sync")
            }
            TextButton(onClick = onApps, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Outlined.Apps, null)
                Spacer(Modifier.width(6.dp)); Text("Apps")
            }
        }
    }
}

data class AppDestination(val label: String, val icon: ImageVector)

@Composable
fun FloatingNavigation(destinations: List<AppDestination>, selected: String, onSelect: (String) -> Unit) {
    Surface(shape = RoundedCornerShape(28.dp), tonalElevation = 3.dp, shadowElevation = 4.dp) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            destinations.forEach { destination ->
                val active = selected == destination.label
                FilledIconToggleButton(checked = active, onCheckedChange = { onSelect(destination.label) },
                    modifier = Modifier.size(48.dp).semantics { this.selected = active },
                    colors = IconButtonDefaults.filledIconToggleButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer)) {
                    Icon(destination.icon, destination.label)
                }
            }
        }
    }
}
