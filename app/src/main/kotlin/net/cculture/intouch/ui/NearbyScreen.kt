package net.cculture.intouch.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import net.cculture.intouch.InTouchController
import net.cculture.intouch.Route

@Composable
fun NearbyScreen(controller: InTouchController) {
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        val contents = result.contents
        if (contents.isNullOrBlank()) {
            controller.notice = "No code was read."
        } else {
            controller.handleCode(contents)
        }
    }

    Page(
        title = "Nearby & scan",
        eyebrow = "Direct pairing",
        onBack = { controller.back() },
    ) {
        PageHeading(
            "Two ways in.",
            "Both pin the other person's public key to their name. A code adds a worldwide route; " +
                "discovery and a typed address are for the same Wi-Fi.",
        )

        Card {
            Text("Scan their code", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "The camera reads a code that contains their public key and a route to their " +
                    "device. It works in person or from another screen; when in doubt, compare " +
                    "the safety number afterwards.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            GradientButton(
                text = "Open the scanner",
                onClick = {
                    scanner.launch(
                        ScanOptions().apply {
                            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                            setPrompt("Point at their InTouch code")
                            setBeepEnabled(false)
                            setOrientationLocked(false)
                            setBarcodeImageEnabled(false)
                        },
                    )
                },
                height = 50.dp,
            )
            Spacer(Modifier.height(8.dp))
            OutlinePill(
                text = "Show my code instead",
                height = 48.dp,
                onClick = { controller.go(Route.MyCode) },
            )
        }

        Spacer(Modifier.height(12.dp))

        Card {
            Text("On this network", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                if (controller.status.discovering) "Looking for InTouch devices on this Wi-Fi."
                else "Nearby discovery is off. Use a code or an address.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            if (controller.nearby.isEmpty()) {
                Text(
                    "No one found yet. Discovery can be blocked by some routers and networks.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                controller.nearby.forEach { peer ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { controller.connectTo(peer) },
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(peer.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text(
                                "${peer.host}:${peer.port}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Card {
            Text("Use an address", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "For networks where discovery is blocked, type the address shown on their screen, " +
                    "in the form 192.168.1.20:48211. You will verify the key afterwards.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = controller.manualAddress,
                onValueChange = { controller.manualAddress = it.take(64) },
                label = { Text("Address") },
                placeholder = { Text("192.168.1.20:48211") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            GradientButton(
                text = "Connect directly",
                onClick = { controller.connectManual() },
                enabled = controller.manualAddress.isNotBlank(),
                height = 46.dp,
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            Text(
                "A code may also work over the encrypted relay fallback. The relay forwards " +
                    "ciphertext and cannot read it.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        Spacer(Modifier.height(20.dp))
    }
}
