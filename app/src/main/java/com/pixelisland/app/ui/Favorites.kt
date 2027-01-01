package com.pixelisland.app.ui

import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.system.AppLookup
import java.text.Collator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class InstalledApp(val packageName: String, val label: String)

/** Wiersz z wybranymi aplikacjami; otwiera listę do zaznaczania. */
@Composable
fun FavoritesGroup() {
    val context = LocalContext.current
    val apps = remember { AppLookup(context.applicationContext) }
    val favorites by IslandRepository.favorites.collectAsState()
    var choosing by rememberSaveable { mutableStateOf(false) }

    SettingsGroup(
        listOf {
            ActionRow(
                "W szybkim panelu",
                if (favorites.isEmpty()) {
                    "Wybierz do ${IslandRepository.MAX_FAVORITES} aplikacji"
                } else {
                    favorites.joinToString { apps.label(it) }
                },
                { choosing = true },
            )
        },
    )
    if (choosing) FavoritesDialog(apps, favorites, onDismiss = { choosing = false })
}

@Composable
private fun FavoritesDialog(apps: AppLookup, favorites: List<String>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val installed by produceState(emptyList<InstalledApp>()) {
        value = withContext(Dispatchers.Default) { launcherApps(context) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ulubione aplikacje") },
        text = {
            LazyColumn {
                items(installed, key = { it.packageName }) { app ->
                    val checked = app.packageName in favorites
                    AppChoice(
                        app,
                        apps,
                        checked,
                        enabled = checked || favorites.size < IslandRepository.MAX_FAVORITES,
                    ) { on ->
                        IslandRepository.setFavorites(if (on) favorites + app.packageName else favorites - app.packageName)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Gotowe") } },
    )
}

@Composable
private fun AppChoice(app: InstalledApp, apps: AppLookup, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val icon = remember(app.packageName) { apps.icon(app.packageName)?.asImageBitmap() }
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
            .heightIn(min = 56.dp)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(36.dp).clip(CircleShape))
        Spacer(Modifier.width(14.dp))
        Text(
            app.label,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Checkbox(checked, onCheckedChange = null, enabled = enabled)
    }
}

private fun launcherApps(context: Context): List<InstalledApp> {
    val manager = context.packageManager
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val order = Collator.getInstance()
    return manager.queryIntentActivities(launcher, 0)
        .map { info: ResolveInfo -> InstalledApp(info.activityInfo.packageName, info.loadLabel(manager).toString()) }
        .filter { it.packageName != context.packageName }
        .distinctBy { it.packageName }
        .sortedWith { a, b -> order.compare(a.label, b.label) }
}
