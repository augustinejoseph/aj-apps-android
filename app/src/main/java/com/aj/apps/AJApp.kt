package com.aj.apps

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aj.apps.shared.Appearance

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsSheet(selected: AppModule, appearance: Appearance, onSelect: (AppModule) -> Unit,
              onAppearance: (Appearance) -> Unit, onDismiss: () -> Unit,
              accountEmail: String? = null, onSignOut: () -> Unit = {}) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            Text("Your AJ apps", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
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
            if (accountEmail != null) {
                HorizontalDivider(Modifier.padding(vertical = 16.dp))
                Text(accountEmail, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onSignOut) { Text("Sign out of Journal") }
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

@Composable
fun GoogleSignIn(loading: Boolean, onSignIn: () -> Unit, onHelp: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 64.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Text("Your journal, with you.", style = MaterialTheme.typography.headlineMedium)
        Text("Sign in to access your entries, photos and recordings.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(enabled = !loading, onClick = onSignIn, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(12.dp))
            }
            Text(if (loading) "Signing in…" else "Sign in with Google")
        }
        Text("Continue securely with Google in your browser.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(enabled = !loading, onClick = onHelp) { Text("Having trouble signing in?") }
    }
}
