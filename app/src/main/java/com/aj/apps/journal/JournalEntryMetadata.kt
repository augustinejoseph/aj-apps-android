package com.aj.apps.journal

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun EntryMetadata(entry: JSONObject, status: String, includeKind: Boolean = true) {
    val date = runCatching {
        Instant.parse(entry.getString("createdAt")).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))
    }.getOrDefault("Date unavailable")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (includeKind) "${entry.optString("kind").replaceFirstChar { it.uppercase() }} · $date" else date,
            modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        EntryStatus(status, entry.optBoolean("_draft"))
    }
    val tags = entry.optJSONArray("tags")
    if (tags != null && tags.length() > 0) Text((0 until tags.length()).joinToString(" · ") { tags.optString(it) }, style = MaterialTheme.typography.labelMedium)
}

@Composable
internal fun EntryStatus(status: String, draft: Boolean = false) {
    val icon = when {
        draft -> Icons.Outlined.Save
        status.contains("Failed", true) || status.contains("Conflict", true) || status.startsWith("Sign in") -> Icons.Outlined.ErrorOutline
        status == "Available offline" -> Icons.Outlined.OfflinePin
        status == "Synchronized" -> Icons.Outlined.CloudDone
        status.contains("Uploading", true) || status.contains("Downloading", true) -> Icons.Outlined.Sync
        status.contains("Processing", true) -> Icons.Outlined.HourglassEmpty
        else -> Icons.Outlined.CloudUpload
    }
    Icon(icon, if (draft) "Draft saved locally" else status, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}
