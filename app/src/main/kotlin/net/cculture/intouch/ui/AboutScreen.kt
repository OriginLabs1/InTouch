package net.cculture.intouch.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
            "InTouch is a small, direct messaging app for two people who would rather not go through " +
                "anyone else's computer.",
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "It is a native Android application. There is no web version, no account, no push service, " +
                "no relay and no mailbox. A message leaves one phone over a direct TCP connection and " +
                "arrives on the other. If that is not possible, it waits on the sending phone.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(18.dp))
        Text("The rules it is built on", style = MaterialTheme.typography.titleMedium)
        FeatureLine("No relay, ever", "There is no server component to run, block or subpoena. The only peers are the two phones.")
        FeatureLine("No accounts", "Identity is a key pair generated on this device. Uninstalling is the account deletion.")
        FeatureLine("No telemetry", "The app makes no network request except the direct connection you ask for.")
        FeatureLine("Verifiable", "Every release is signed and published with checksums. The source is AGPL-3.0.")

        Spacer(Modifier.height(18.dp))
        Text("The honest limits of v0.1", style = MaterialTheme.typography.titleMedium)
        FeatureLine("Foreground only", "Both apps must be open and on a reachable network. There is no background delivery yet.")
        FeatureLine("Alpha protocol", "The handshake is a documented, simple ECDH construction — not a Double Ratchet, and not audited.")
        FeatureLine("No multi-device", "One identity per install. No sync, no backups, no recovery. That is a trade, not an oversight.")
        FeatureLine("Small network surface", "Same Wi-Fi or a known address. No NAT traversal, no TURN, nothing clever that becomes a service.")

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
        OutlinedButton(
            onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.WEBSITE_URL))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            },
        ) { Text("intouch.cculture.net") }

        Spacer(Modifier.height(20.dp))
    }
}
