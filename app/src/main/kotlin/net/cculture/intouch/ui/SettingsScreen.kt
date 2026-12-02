package net.cculture.intouch.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
    var showHandle by remember { mutableStateOf(false) }
    var handleInput by remember(controller.myHandle) { mutableStateOf(controller.myHandle.orEmpty()) }
    var showPhrase by remember { mutableStateOf(false) }
    var currentPhrase by remember { mutableStateOf("") }
    var newPhrase by remember { mutableStateOf("") }
    var repeatPhrase by remember { mutableStateOf("") }
    val changingPhrase = controller.lockConfigured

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
            Text("Your handle", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                controller.myHandle?.let { "@$it" } ?: "No handle yet",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "A handle is a signed claim on a public word: your key owns it, a lease expires, " +
                    "and changing it revokes the old claim. This build keeps the log on the device and " +
                    "checks every record offline; the public name nodes described in the docs are not " +
                    "running yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            OutlinePill(
                text = if (controller.myHandle == null) "Choose a handle" else "Change handle",
                height = 46.dp,
                onClick = {
                    handleInput = controller.myHandle.orEmpty()
                    showHandle = true
                },
            )
        }

        Spacer(Modifier.height(12.dp))

        Card {
            Text("Lock and recovery", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            RowLabel("Unlock phrase", if (controller.lockConfigured) "set" else "not set")
            RowLabel("Recovery kit", if (controller.hasRecovery) "on this device" else "missing")
            RowLabel("State", if (controller.locked) "locked" else "unlocked")
            Spacer(Modifier.height(8.dp))
            Text(
                "The unlock phrase is a salted PBKDF2 verifier, never the identity key. The recovery " +
                    "kit seals the key under twelve words. Neither is sent anywhere. Locking closes the " +
                    "endpoint and forgets the identity until you unlock.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            if (!controller.lockConfigured) {
                GradientButton(
                    text = "Set an unlock phrase",
                    onClick = {
                        currentPhrase = ""
                        newPhrase = ""
                        repeatPhrase = ""
                        showPhrase = true
                    },
                )
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        OutlinePill(
                            text = "Lock now",
                            height = 46.dp,
                            onClick = { controller.lock() },
                        )
                    }
                    Spacer(Modifier.padding(3.dp))
                    Box(Modifier.weight(1f)) {
                        OutlinePill(
                            text = "Change phrase",
                            height = 46.dp,
                            onClick = {
                                currentPhrase = ""
                                newPhrase = ""
                                repeatPhrase = ""
                                showPhrase = true
                            },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinePill(
                    text = "Show recovery kit",
                    height = 46.dp,
                    onClick = { controller.go(Route.Backup) },
                )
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

    if (showHandle) {
        AlertDialog(
            onDismissRequest = { showHandle = false },
            title = { Text(if (controller.myHandle == null) "Choose a handle" else "Change your handle") },
            text = {
                Column {
                    OutlinedTextField(
                        value = handleInput,
                        onValueChange = { handleInput = it.trimStart('@').take(24) },
                        label = { Text("Handle") },
                        placeholder = { Text("e.g. sam") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "3–24 characters: a–z, 0–9, dot or single dash. Changing it revokes the old " +
                            "claim with a higher sequence and re-seals your recovery kit.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (controller.claimHandle(handleInput)) showHandle = false
                    },
                    enabled = handleInput.isNotBlank(),
                ) { Text(if (controller.myHandle == null) "Claim" else "Change") }
            },
            dismissButton = {
                TextButton(onClick = { showHandle = false }) { Text("Cancel") }
            },
        )
    }

    if (showPhrase) {
        AlertDialog(
            onDismissRequest = { showPhrase = false },
            title = { Text(if (changingPhrase) "Change unlock phrase" else "Set an unlock phrase") },
            text = {
                Column {
                    if (changingPhrase) {
                        OutlinedTextField(
                            value = currentPhrase,
                            onValueChange = { currentPhrase = it },
                            label = { Text("Current phrase") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    OutlinedTextField(
                        value = newPhrase,
                        onValueChange = { newPhrase = it },
                        label = { Text("New phrase") },
                        placeholder = { Text("three or more words") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = repeatPhrase,
                        onValueChange = { repeatPhrase = it },
                        label = { Text("Repeat new phrase") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = repeatPhrase.isNotEmpty() && repeatPhrase != newPhrase,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (changingPhrase) {
                            "Your twelve-word recovery kit does not change. It still uses the words " +
                                "you wrote down, and it restores the same identity on another phone."
                        } else {
                            "A twelve-word recovery kit is created after this. It restores the same " +
                                "identity on another phone, without contacts or messages."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (changingPhrase) {
                            controller.changePassphrase(currentPhrase, newPhrase)
                        } else {
                            controller.enableSecurity(newPhrase)
                        }
                        showPhrase = false
                    },
                    enabled = newPhrase.isNotBlank() &&
                        newPhrase == repeatPhrase &&
                        (!changingPhrase || currentPhrase.isNotBlank()),
                ) { Text(if (changingPhrase) "Change" else "Set") }
            },
            dismissButton = {
                TextButton(onClick = { showPhrase = false }) { Text("Cancel") }
            },
        )
    }

    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text("Delete everything?") },
            text = {
                Text(
                    "InTouch keeps no copy on a server. If you wrote down a recovery kit, that paper " +
                        "is the only other copy. Without it, this is permanent, and contacts will see " +
                        "a new key from you and need to verify again.",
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
