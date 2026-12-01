package net.cculture.intouch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import net.cculture.intouch.InTouchController
import net.cculture.intouch.Route
import net.cculture.intouch.core.SafetyNumber

@Composable
fun VerifyScreen(controller: InTouchController, peerId: String) {
    val peer = controller.chats.firstOrNull { it.peer.id == peerId }?.peer
    val me = controller.identity
    val number = controller.safetyNumber(peerId)
    val clipboard = LocalClipboardManager.current

    Page(
        title = "Verify",
        eyebrow = peer?.name ?: "Contact",
        onBack = { controller.back() },
    ) {
        if (peer == null || me == null || number == null) {
            Text("This contact is no longer stored on this device.")
            return@Page
        }

        PageHeading(
            "Read this together.",
            "Compare these twelve groups with the same screen on their phone. If every group matches, " +
                "no one is sitting in the middle. If even one differs, stop and re-pair in person.",
        )

        Box(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(20.dp))
                .padding(20.dp),
        ) {
            Text(
                number.split(" ")
                    .chunked(4)
                    .joinToString("\n") { it.joinToString("  ") },
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(16.dp))
        Text(
            "A safety number is a fingerprint of both public keys, sorted so both phones compute the same thing.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(16.dp))
        Card {
            Text("Theirs", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Mono(SafetyNumber.fingerprintGroups(peer.fingerprint))
            Spacer(Modifier.height(12.dp))
            Text("Yours", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Mono(SafetyNumber.fingerprintGroups(me.fingerprint))
        }

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { controller.markVerified(peerId) },
            enabled = !peer.verified,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Text(if (peer.verified) "Verified on this device" else "They match — mark as verified")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                clipboard.setText(AnnotatedString(number))
                controller.notice = "Safety number copied."
            },
            modifier = Modifier.fillMaxWidth().height(46.dp),
            shape = RoundedCornerShape(14.dp),
        ) { Text("Copy safety number") }

        Spacer(Modifier.height(20.dp))
        Text(
            "Removing the contact deletes its message history and key on this device. A new code from them " +
                "will need a new comparison, which is the point.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { controller.forgetPeer(peerId) },
            modifier = Modifier.fillMaxWidth().height(46.dp),
            shape = RoundedCornerShape(14.dp),
        ) { Text("Remove contact") }
        Spacer(Modifier.height(20.dp))
    }
}
