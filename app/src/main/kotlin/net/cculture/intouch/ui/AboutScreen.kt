package net.cculture.intouch.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import net.cculture.intouch.BuildConfig
import net.cculture.intouch.InTouchController

@Composable
fun AboutScreen(controller: InTouchController) {
    val context = LocalContext.current

    Page(
        title = "About",
        eyebrow = "InTouch v${BuildConfig.VERSION_NAME}",
        onBack = { controller.back() },
    ) {
        Text(
            "InTouch is a small, end-to-end encrypted messenger for two people who would rather not " +
                "go through anyone else's computer.",
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "It is a native Android application. There is no web version, no account and no push " +
                "service. Two phones find each other through iroh, a public peer-to-peer transport: " +
                "they connect directly when the network allows it, and fall back to an encrypted relay " +
                "when NAT or a firewall says no. Message text is sealed on the device before any of " +
                "that happens.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(18.dp))
        Text("The rules it is built on", style = MaterialTheme.typography.titleMedium)
        FeatureLine(
            "No readable server",
            "Relays and discovery see node ids, timing and packet sizes. They never see message text, " +
                "names or keys, which InTouch seals end to end. They are public infrastructure, not " +
                "project-owned storage.",
        )
        FeatureLine("No accounts", "Identity is a key pair generated on this device. Uninstalling is the account deletion.")
        FeatureLine("No telemetry", "No analytics, no crash reporting, no advertising SDK, no update pings.")
        FeatureLine("Verifiable", "Every release is signed and published with checksums. The source is AGPL-3.0.")

        Spacer(Modifier.height(18.dp))
        Text("The honest limits of v0.3", style = MaterialTheme.typography.titleMedium)
        FeatureLine(
            "Listening, not storing",
            "A foreground service keeps the endpoint open while the app is backgrounded, so messages " +
                "can arrive with the screen off. If the process is gone, nothing holds your messages: " +
                "the sender retries later.",
        )
        FeatureLine("Alpha protocol", "The handshake is a documented, simple ECDH construction — not a Double Ratchet, and not audited.")
        FeatureLine("Metadata is visible", "A relay can tell that two node ids are talking, roughly when and how much. It cannot read the contents.")
        FeatureLine(
            "Paper recovery",
            "Twelve written words restore the same key on another phone. There is no server-side reset, " +
                "and contacts or message history are not in the kit.",
        )
        FeatureLine(
            "Handles are local",
            "A signed @name is bound to your key, but public name nodes are not operated yet, so it is " +
                "unique only among the records this device has seen.",
        )
        FeatureLine(
            "No live multi-device",
            "A recovery kit moves one identity to another phone. It does not sync two live phones, and " +
                "the restored phone starts with an empty history.",
        )

        Spacer(Modifier.height(20.dp))
        Card {
            Text("Credits", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "Developed by Sir Collins Tech-Agency and released by OriginLabs.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Licensed under the GNU Affero General Public License v3.0. The protocol, threat model and " +
                    "privacy notes are published alongside the source.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(14.dp))
        OutlinePill(
            text = "intouch.cculture.net",
            height = 46.dp,
            onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.WEBSITE_URL))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            },
        )

        Spacer(Modifier.height(20.dp))
    }
}
