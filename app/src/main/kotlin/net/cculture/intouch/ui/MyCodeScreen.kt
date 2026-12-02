package net.cculture.intouch.ui

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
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
        title = "Your invite",
        eyebrow = "Out-of-band pairing",
        onBack = { controller.back() },
        bottom = { RootTabs(controller.route) { controller.openRootTab(it) } },
    ) {
        if (pairing == null || identity == null) {
            Card {
                Text("Preparing your invite", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "InTouch is opening a worldwide encrypted endpoint. This needs a network " +
                        "connection the first time; after that the same link keeps working.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinePill(
                    text = "Check network status",
                    height = 46.dp,
                    onClick = { controller.go(Route.Settings) },
                )
            }
            return@Page
        }

        Text(
            "One scan, or one link.",
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Scan this in person, or send the link through any app. Both pin your public key " +
                "to your name before a single message is sent.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(16.dp))

        Card {
            QrCode(pairing.shareUri())
            Spacer(Modifier.height(14.dp))
            Text(
                identity.name,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (pairing.hasLanRoute) {
                    "Reachable worldwide · ${pairing.host}:${pairing.port} on this Wi-Fi"
                } else {
                    "Reachable worldwide"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Point any camera at the code, or open it with InTouch.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.height(14.dp))

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GradientButton(
                text = "Copy link",
                onClick = {
                    clipboard.setText(AnnotatedString(pairing.shareUri()))
                    controller.notice = "Invite link copied."
                },
                modifier = Modifier.weight(1f),
                height = 50.dp,
            )
            Spacer(Modifier.padding(4.dp))
            Box(Modifier.weight(1f)) {
                OutlinePill(
                    text = "Share invite",
                    height = 50.dp,
                    onClick = {
                        val invite = buildString {
                            append(identity.name)
                            append(" invited you to a private line on InTouch.")
                            append("\n\n")
                            append(pairing.shareUri())
                            append("\n\n")
                            append("The link only works with the InTouch app. Verify the safety number in person.")
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "An InTouch invite from ${identity.name}")
                            putExtra(Intent.EXTRA_TEXT, invite)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share your invite"))
                    },
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Card {
            Text("About the link", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "It opens intouch.cculture.net/join — or straight into InTouch when Android has " +
                    "verified the domain. The part after the # carries your key and is never sent " +
                    "to the website. It has no private material and keeps working until you create " +
                    "a new identity.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            SelectionContainer {
                Mono("intouch.cculture.net/join#…")
            }
        }

        Spacer(Modifier.height(14.dp))

        Card {
            Text("Your fingerprint", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Mono(net.cculture.intouch.core.SafetyNumber.fingerprintGroups(identity.fingerprint))
            Spacer(Modifier.height(8.dp))
            Text(
                "Read this aloud if you want to check the link over a channel you already trust.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(20.dp))
    }
}
