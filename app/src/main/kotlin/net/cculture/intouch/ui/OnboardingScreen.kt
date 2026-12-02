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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import net.cculture.intouch.InTouchController
import net.cculture.intouch.Route
import net.cculture.intouch.core.Handle
import net.cculture.intouch.core.Passphrase
import net.cculture.intouch.ui.theme.KeetBlue
import net.cculture.intouch.ui.theme.KeetButtonBrush
import net.cculture.intouch.ui.theme.KeetCanvas
import net.cculture.intouch.ui.theme.KeetCanvasDeep
import net.cculture.intouch.ui.theme.KeetHeroBrush
import net.cculture.intouch.ui.theme.KeetMint
import net.cculture.intouch.ui.theme.KeetViolet

@Composable
fun OnboardingScreen(controller: InTouchController) {
    var phrase by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    val phraseOk = Passphrase.isAcceptable(phrase)
    val handleOk = Handle.isValid(controller.handleDraft) && !Handle.isReserved(controller.handleDraft)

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
                Pill("v0.3 alpha")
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
                Text("Become reachable", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "A display name for the person, a handle people can type, and a phrase that " +
                        "unlocks this phone. None of it is registered on a server.",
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
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = controller.handleDraft,
                    onValueChange = { controller.handleDraft = it.trimStart('@').take(24) },
                    label = { Text("Handle") },
                    placeholder = { Text("e.g. sam") },
                    singleLine = true,
                    leadingIcon = { Text("@", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (controller.handleDraft.isNotEmpty() && !handleOk) {
                        "Handles are 3–24 characters: a–z, 0–9, dot or single dash, not reserved."
                    } else {
                        "3–24 characters: a–z, 0–9, dot or single dash. The handle is signed by your key."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (controller.handleDraft.isNotEmpty() && !handleOk) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = phrase,
                    onValueChange = { phrase = it },
                    label = { Text("Unlock phrase") },
                    placeholder = { Text("three or more words") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = repeat,
                    onValueChange = { repeat = it },
                    label = { Text("Repeat unlock phrase") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = repeat.isNotEmpty() && repeat != phrase,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (repeat.isNotEmpty() && repeat != phrase) {
                        "The two phrases do not match yet."
                    } else {
                        "A few ordinary words. This stays on the phone; it is never sent anywhere."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (repeat.isNotEmpty() && repeat != phrase) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Spacer(Modifier.height(14.dp))
                GradientButton(
                    text = if (controller.busy) "Creating…" else "Get InTouch",
                    onClick = {
                        controller.createIdentity(phrase)
                        phrase = ""
                        repeat = ""
                    },
                    enabled = !controller.busy &&
                        controller.nameDraft.isNotBlank() &&
                        handleOk &&
                        phraseOk &&
                        phrase == repeat,
                )
            }

            Spacer(Modifier.height(22.dp))
            Text("What this version does", style = MaterialTheme.typography.titleMedium)
            FeatureLine("Worldwide", "iroh finds the other phone and connects directly, punching through NAT where it can.")
            FeatureLine("Encrypted relay fallback", "If no direct path exists, a relay forwards packets it cannot read.")
            FeatureLine("End-to-end encrypted", "A fresh P–256 key exchange per session, AES–256–GCM for every message.")
            FeatureLine("Pinned identities", "A code or safety number ties a public key to a person, not a phone number.")
            FeatureLine("Signed handle", "A mined, owner-signed claim binds @yourname to one key. The public name nodes are not operated yet.")
            FeatureLine("Lock and recovery", "A local phrase gates the app; twelve written words restore the same key on a new phone.")
            FeatureLine("Local storage", "Messages sit in an encrypted local database. There is nothing to sync.")

            Spacer(Modifier.height(18.dp))
            Text(
                "InTouch v0.3 is alpha software. A foreground listener keeps the connection open so " +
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
