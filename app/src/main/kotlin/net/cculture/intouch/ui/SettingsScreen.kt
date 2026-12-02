package net.cculture.intouch.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import net.cculture.intouch.BuildConfig
import net.cculture.intouch.InTouchController
import net.cculture.intouch.Route

@Composable
fun SettingsScreen(controller: InTouchController) {
    val context = LocalContext.current
    val identity = controller.identity
    var name by remember(identity?.name) { mutableStateOf(identity?.name.orEmpty()) }
    var confirmWipe by remember { mutableStateOf(false) }

    Page(
        title = "Settings",
        eyebrow = "This device",
        onBack = { controller.back() },
        bottom = { RootTabs(controller.route) { controller.openRootTab(it) } },
    ) {
        Card {
            Text("Display name", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(32) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                GradientButton(
                    text = "Save name",
                    onClick = { controller.rename(name) },
                    enabled = name.isNotBlank() && name != identity?.name,
                    modifier = Modifier.weight(1f),
                    height = 48.dp,
                )
                Spacer(Modifier.padding(3.dp))
                Box(Modifier.weight(1f)) {
                    OutlinePill(
                        text = "My code",
                        height = 48.dp,
                        onClick = { controller.go(Route.MyCode) },
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Card {
            Text("Encrypted transport", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            RowLabel("Listening", if (controller.status.listening) "yes" else "no")
            RowLabel(
                "Worldwide endpoint",
                if (controller.myTicket != null) "ready" else "starting…",
            )
            RowLabel("Address", controller.status.address ?: "no private address")
            RowLabel("Port", if (controller.status.port == 0) "—" else controller.status.port.toString())
            RowLabel("Nearby discovery", if (controller.status.discovering) "on" else "off")
            RowLabel("Open sessions", controller.online.size.toString())
            Spacer(Modifier.height(8.dp))
            Text(
                "Peers connect directly when the network allows it. When NAT or a firewall blocks " +
                    "a direct path, an encrypted relay forwards opaque packets — it never sees message " +
                    "text, which is sealed by InTouch on the device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            controller.status.note?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
        }

        Spacer(Modifier.height(12.dp))

        Card {
            Text("Where to read more", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            LinkRow("How InTouch works") { open(context, BuildConfig.WEBSITE_URL + "/docs.html#how") }
            LinkRow("Privacy, plainly") { open(context, BuildConfig.WEBSITE_URL + "/docs.html#privacy") }
            LinkRow("Threat model") { open(context, BuildConfig.WEBSITE_URL + "/docs.html#threat") }
            LinkRow("Source code (AGPL-3.0)") { open(context, BuildConfig.SOURCE_URL) }
            LinkRow("Release notes") { open(context, BuildConfig.SOURCE_URL + "/releases") }
            LinkRow("About InTouch") { controller.go(Route.About) }
        }

        Spacer(Modifier.height(12.dp))

        Card {
            Text("Your data", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "Your identity, contacts and messages live in this app's private storage. " +
                    "Message text and names are sealed with a key held by the Android Keystore.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            OutlinePill(
                text = "Delete my identity and all messages",
                height = 46.dp,
                onClick = { confirmWipe = true },
            )
        }

        Spacer(Modifier.height(14.dp))
        Text(
            "InTouch ${BuildConfig.VERSION_NAME} · built from source · no analytics, no crash reporting, no readable server.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
    }

    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text("Delete everything?") },
            text = {
                Text(
                    "Your identity is generated on this device and is not backed up anywhere. " +
                        "Once it is gone, contacts will see a new key from you and will need to verify again.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirmWipe = false
                    controller.clearEverything()
                }) { Text("Delete permanently") }
            },
            dismissButton = {
                TextButton(onClick = { confirmWipe = false }) { Text("Keep it") }
            },
        )
    }
}

@Composable
private fun LinkRow(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text("›", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
    }
}

private fun open(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
