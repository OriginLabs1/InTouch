package net.cculture.intouch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import net.cculture.intouch.InTouchController
import net.cculture.intouch.Route
import net.cculture.intouch.ui.theme.KeetBlue
import net.cculture.intouch.ui.theme.KeetButtonBrush
import net.cculture.intouch.ui.theme.KeetCanvas
import net.cculture.intouch.ui.theme.KeetCanvasDeep
import net.cculture.intouch.ui.theme.KeetHeroBrush
import net.cculture.intouch.ui.theme.KeetMint
import net.cculture.intouch.ui.theme.KeetViolet

@Composable
fun OnboardingScreen(controller: InTouchController) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0C0A16), KeetCanvas, KeetCanvasDeep))),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(460.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(KeetViolet.copy(alpha = 0.42f), KeetBlue.copy(alpha = 0.18f), Color.Transparent),
                        radius = 1000f,
                    ),
                ),
        )
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 18.dp),
        ) {
            Spacer(Modifier.height(26.dp))

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(46.dp)
                        .background(KeetHeroBrush, RoundedCornerShape(15.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "IT",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    "InTouch",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.weight(1f))
                Pill("v0.2 alpha")
            }

            Spacer(Modifier.height(34.dp))
            Text(
                "A private line\nbetween two phones.",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "Messages travel from one device to the other, anywhere. No account, no phone number, " +
                    "and no server that can read them. When a direct path is blocked, an encrypted relay " +
                    "forwards packets it cannot open. If the other phone is unreachable, the message waits " +
                    "here on yours.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(28.dp))
            Card {
                Text("Name this device", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "This is what the other person sees. It is not a username and it is not sent anywhere.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = controller.nameDraft,
                    onValueChange = { controller.nameDraft = it.take(32) },
                    label = { Text("Your name") },
                    placeholder = { Text("e.g. Sam") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                GradientButton(
                    text = "Get InTouch",
                    onClick = { controller.createIdentity() },
                    enabled = !controller.busy && controller.nameDraft.isNotBlank(),
                )
            }

            Spacer(Modifier.height(22.dp))
            Text("What this version does", style = MaterialTheme.typography.titleMedium)
            FeatureLine("Worldwide", "iroh finds the other phone and connects directly, punching through NAT where it can.")
            FeatureLine("Encrypted relay fallback", "If no direct path exists, a relay forwards packets it cannot read.")
            FeatureLine("End-to-end encrypted", "A fresh P–256 key exchange per session, AES–256–GCM for every message.")
            FeatureLine("Pinned identities", "A code or safety number ties a public key to a person, not a phone number.")
            FeatureLine("Local storage", "Messages sit in an encrypted local database. There is nothing to sync.")

            Spacer(Modifier.height(18.dp))
            Text(
                "InTouch v0.2 is alpha software. A foreground listener keeps the connection open so " +
                    "messages can arrive in the background, but there is no mailbox: if the process is " +
                    "gone, the sender retries later. It has not been independently audited. Please read " +
                    "the threat model before trusting it with anything that matters.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = { controller.go(Route.About) }) {
                Text("Read how it works", color = KeetMint)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** A small gradient seal used above the onboarding copy. */
@Composable
fun BrandSeal(size: androidx.compose.ui.unit.Dp = 64.dp) {
    Box(
        Modifier
            .size(size)
            .background(KeetButtonBrush, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "IT",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
        )
    }
}
