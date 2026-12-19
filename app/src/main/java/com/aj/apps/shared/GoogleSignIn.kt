package com.aj.apps.shared

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun GoogleSignIn(loading: Boolean, onSignIn: () -> Unit, onHelp: () -> Unit, title: String = "Your journal, with you.", description: String = "Sign in to access your entries, photos and recordings.") {
    Column(Modifier.fillMaxWidth().padding(vertical = 64.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
