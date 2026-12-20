package com.aj.apps.shared

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import com.aj.apps.AppModule

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsSheet(selected: AppModule, appearance: Appearance, onSelect: (AppModule) -> Unit,
              onAppearance: (Appearance) -> Unit, onDismiss: () -> Unit,
              accountEmail: String? = null, onSignOut: () -> Unit = {}, accountModule: String = "Journal") {
    val context = androidx.compose.ui.platform.LocalContext.current
    var haptics by remember { mutableStateOf(AppHaptics.enabled(context)) }
    ModalBottomSheet(modifier = Modifier.appActionHaptics(androidx.compose.ui.platform.LocalView.current), onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            Text("Your apps", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(16.dp))
            AppModule.entries.forEach { app ->
                TextButton(onClick = { onSelect(app) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Icon(moduleIcon(app), null)
                    Column(Modifier.weight(1f).padding(horizontal = 16.dp), horizontalAlignment = Alignment.Start) {
                        Text(app.title)
                        if (!app.available) Text("Unavailable", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (selected == app) Icon(Icons.Outlined.Check, "Selected")
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            Text("Appearance", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Appearance.entries.forEachIndexed { index, mode ->
                    SegmentedButton(selected = appearance == mode, onClick = { onAppearance(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index, Appearance.entries.size)) { Text(mode.name) }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Haptics", style = MaterialTheme.typography.titleMedium)
                    Text("Touch feedback across all apps", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(haptics, onCheckedChange = { haptics = it; AppHaptics.setEnabled(context, it) },
                    modifier = Modifier.semantics { contentDescription = "Haptics" })
            }
            if (accountEmail != null) {
                HorizontalDivider(Modifier.padding(vertical = 16.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(accountEmail, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = onSignOut) { Icon(Icons.AutoMirrored.Outlined.Logout, "Sign out of $accountModule") }
                }
            }
        }
    }
}

@Composable
fun LoadingState(label: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun EmptyState(title: String, message: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        action()
    }
}

private fun moduleIcon(module: AppModule): ImageVector = when (module) {
    AppModule.Journal -> Icons.AutoMirrored.Outlined.MenuBook
    AppModule.Notes -> Icons.Outlined.Description
    AppModule.Health -> Icons.Outlined.FavoriteBorder
    AppModule.Library -> Icons.Outlined.LocalLibrary
}

