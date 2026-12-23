package com.glasscast.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasscast.app.data.GPodderSync
import kotlinx.coroutines.launch

@Composable
fun SyncSheet(sync: GPodderSync, onDismiss: () -> Unit) {
    val status by sync.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    SheetPanel(onDismiss = onDismiss, title = "gPodder", subtitle = tr("Sync"), typing = true) { c, _ ->
        if (status.connected) {
            Text(
                text = status.username,
                style = MaterialTheme.typography.titleMedium,
                color = c.ink,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            PanelNote(status.server.removePrefix("https://").removePrefix("http://"), c)
            Spacer(Modifier.height(6.dp))
            Text(
                text = when {
                    status.syncing -> tr("Syncing…")
                    status.error != null -> status.error!!
                    status.lastSync > 0 -> tr("Synced {0}", agoText(status.lastSync))
                    else -> tr("Not synced yet")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (status.error != null && !status.syncing) MaterialTheme.colorScheme.error else c.muted,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(Modifier.height(16.dp))
            PanelButtons {
                PanelButton(tr("Sync now"), c, Modifier.weight(1f), fill = c.accent, busy = status.syncing) { scope.launch { sync.sync() } }
                PanelButton(tr("Sign out"), c, Modifier.weight(1f)) { sync.disconnect() }
            }
        } else {
            var kind by remember { mutableStateOf(GPodderSync.Kind.GPODDER) }
            var server by remember { mutableStateOf("") }
            var user by remember { mutableStateOf("") }
            var password by remember { mutableStateOf("") }
            var busy by remember { mutableStateOf(false) }
            var error by remember { mutableStateOf<String?>(null) }
            fun connect() {
                if (busy) return
                busy = true
                error = null
                scope.launch {
                    error = sync.connect(kind, server, user, password)
                    busy = false
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(label = "gPodder", active = kind == GPodderSync.Kind.GPODDER, onClick = { kind = GPodderSync.Kind.GPODDER })
                Pill(label = "Nextcloud", active = kind == GPodderSync.Kind.NEXTCLOUD, onClick = { kind = GPodderSync.Kind.NEXTCLOUD })
            }
            Spacer(Modifier.height(12.dp))
            PanelField(
                value = server,
                onChange = { server = it },
                hint = tr("Server") + "  ·  " + if (kind == GPodderSync.Kind.GPODDER) "gpodder.net" else "cloud.example.com",
                c = c,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next)
            )
            Spacer(Modifier.height(8.dp))
            PanelField(value = user, onChange = { user = it }, hint = tr("Username"), c = c, keyboard = KeyboardOptions(imeAction = ImeAction.Next))
            Spacer(Modifier.height(8.dp))
            PanelField(
                value = password,
                onChange = { password = it },
                hint = if (kind == GPodderSync.Kind.NEXTCLOUD) tr("App password") else tr("Password"),
                c = c,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                actions = androidx.compose.foundation.text.KeyboardActions(onDone = { connect() }),
                secret = true
            )
            PanelError(error)
            Spacer(Modifier.height(10.dp))
            PanelButton(tr("Connect"), c, fill = c.accent, busy = busy) { connect() }
        }
        Spacer(Modifier.height(4.dp))
    }
}

internal fun agoText(time: Long): String {
    val mins = ((System.currentTimeMillis() - time) / 60_000L).coerceAtLeast(0L)
    return when {
        mins < 1 -> tr("just now")
        mins < 60 -> tr("{0} min ago", mins)
        mins < 60 * 24 -> tr("{0} h ago", mins / 60)
        else -> tr("{0} d ago", mins / (60 * 24))
    }
}
