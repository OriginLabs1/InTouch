package net.cculture.intouch.ui

import android.content.Intent
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import net.cculture.intouch.InTouchController
import net.cculture.intouch.Route

@Composable
fun MyCodeScreen(controller: InTouchController) {
    val pairing = controller.myPairing()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val identity = controller.identity

    Page(
        title = "My code",
        eyebrow = "Out-of-band pairing",
        onBack = { controller.back() },
    ) {
        if (pairing == null || identity == null) {
            Card {
                Text("No reachable address yet.", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "InTouch needs a private network address to put in the code. Join a Wi-Fi network, " +
                        "then come back. Hotspots work too.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { controller.go(Route.Settings) }) { Text("Check network status") }
            }
            return@Page
        }

        QrCode(pairing.uri())
        Spacer(Modifier.height(14.dp))
        Text(identity.name, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(2.dp))
        Text(
            "Listening at ${pairing.host}:${pairing.port}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Have them scan this with InTouch. The code carries your public key, so the first contact " +
                "is verified by the scan itself. It contains no private key and expires when this app closes.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        SelectionContainer {
            Mono(pairing.uri())
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    clipboard.setText(AnnotatedString(pairing.uri()))
                    controller.notice = "Code copied."
                },
                modifier = Modifier.weight(1f).height(46.dp),
            ) { Text("Copy code") }
            Spacer(Modifier.padding(4.dp))
            OutlinedButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, pairing.uri())
                    }
                    context.startActivity(Intent.createChooser(intent, "Share your InTouch code"))
                },
                modifier = Modifier.weight(1f).height(46.dp),
            ) { Text("Share") }
        }
        Spacer(Modifier.height(14.dp))
        Card {
            Text("Your fingerprint", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Mono(net.cculture.intouch.core.SafetyNumber.fingerprintGroups(identity.fingerprint))
            Spacer(Modifier.height(8.dp))
            Text(
                "Read this aloud if you want to check the code over a channel you already trust.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(20.dp))
    }
}
