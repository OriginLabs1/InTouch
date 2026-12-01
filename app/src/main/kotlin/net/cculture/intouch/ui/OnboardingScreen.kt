package net.cculture.intouch.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import net.cculture.intouch.InTouchController
import net.cculture.intouch.Route

@Composable
fun OnboardingScreen(controller: InTouchController) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 18.dp),
    ) {
        Spacer(Modifier.height(28.dp))
        Eyebrow("InTouch · v0.1")
        Spacer(Modifier.height(10.dp))
        Text(
            "A private line\nbetween two phones.",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            "Messages travel straight from one device to the other. No account, no server, " +
                "no mailbox. If the other phone is not reachable, the message waits here on yours.",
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
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = { controller.createIdentity() },
                enabled = !controller.busy && controller.nameDraft.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text("Create my identity")
            }
        }

        Spacer(Modifier.height(18.dp))
        Text("What this version does", style = MaterialTheme.typography.titleMedium)
        FeatureLine("Direct only", "One TCP connection between two devices on the same network, or a known address.")
        FeatureLine("End-to-end encrypted", "A fresh P–256 key exchange per session, AES–256–GCM for every message.")
        FeatureLine("Pinned identities", "A code or safety number ties a public key to a person, not a phone number.")
        FeatureLine("Local storage", "Messages sit in an encrypted local database. There is nothing to sync.")

        Spacer(Modifier.height(18.dp))
        Text(
            "InTouch v0.1 is alpha software. Both people need the app open to exchange messages. " +
                "It has not been independently audited. Please read the threat model before trusting it " +
            "with anything that matters.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = { controller.go(Route.About) }) {
            Text("Read how it works", color = MaterialTheme.colorScheme.primary)
        }
    }
}
