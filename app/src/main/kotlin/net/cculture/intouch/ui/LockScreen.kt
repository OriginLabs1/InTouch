package net.cculture.intouch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import net.cculture.intouch.ui.theme.KeetBlue
import net.cculture.intouch.ui.theme.KeetCanvas
import net.cculture.intouch.ui.theme.KeetCanvasDeep
import net.cculture.intouch.ui.theme.KeetHeroBrush
import net.cculture.intouch.ui.theme.KeetMint
import net.cculture.intouch.ui.theme.KeetViolet

/**
 * The door on a cold start.
 *
 * There is no account and no server check here: the phrase unlocks data that is
 * already on this phone. A wrong phrase cannot be reset remotely, so the screen
 * offers the recovery kit as the only way back if it is forgotten.
 */
@Composable
fun LockScreen(controller: InTouchController) {
    var phrase by remember { mutableStateOf("") }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0C0A16), KeetCanvas, KeetCanvasDeep))),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(420.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(KeetViolet.copy(alpha = 0.46f), KeetBlue.copy(alpha = 0.2f), Color.Transparent),
                        radius = 1000f,
                    ),
                ),
        )
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 18.dp),
        ) {
            Spacer(Modifier.height(40.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BrandSeal(46.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    "InTouch",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.weight(1f))
                Pill("Locked")
            }

            Spacer(Modifier.height(44.dp))
            Text(
                "Welcome\nback.",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "Enter the phrase you chose on this device. Nothing is sent anywhere to check it.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(30.dp))
            Card {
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
                Spacer(Modifier.height(14.dp))
                GradientButton(
                    text = if (controller.busy) "Unlocking…" else "Unlock",
                    onClick = {
                        controller.unlock(phrase)
                        phrase = ""
                    },
                    enabled = !controller.busy && phrase.isNotBlank(),
                )
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = { controller.go(Route.Recovery) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("I have a recovery code", color = KeetMint)
                }
            }

            Spacer(Modifier.height(22.dp))
            Text(
                "The phrase stays on this phone. If you forget it, the 12-word kit you wrote down is " +
                    "the only way to become the same person again, on this phone or another one; the " +
                    "restored phone starts with an empty history. There is no reset link, because " +
                    "there is no server that holds your key.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(22.dp))
            Text(
                "Tip: the phrase is a few ordinary words, not a password with symbols.",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}
