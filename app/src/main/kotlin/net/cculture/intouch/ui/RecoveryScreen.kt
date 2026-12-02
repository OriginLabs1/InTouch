package net.cculture.intouch.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import net.cculture.intouch.InTouchController

/**
 * Restore on a new phone from the written kit.
 *
 * The code is a self-contained, encrypted identity bundle; the twelve words are
 * the key. Nothing here contacts a server, and a wrong pair fails locally.
 */
@Composable
fun RecoveryScreen(controller: InTouchController) {
    var code by remember { mutableStateOf("") }
    var phrase by remember { mutableStateOf("") }

    Page(
        title = "Recover",
        eyebrow = "From your written kit",
        onBack = { controller.back() },
    ) {
        PageHeading(
            title = "Become the same person again",
            body = "Paste the code and type the twelve words. InTouch recreates the identity key on " +
                "this phone, re-publishes your handle under a newer claim, and starts fresh with no " +
                "contacts or message history.",
        )

        Card {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text("Recovery code") },
                placeholder = { Text("intouch-recover:1:…") },
                minLines = 3,
                maxLines = 6,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = phrase,
                onValueChange = { phrase = it },
                label = { Text("Choose a new unlock phrase") },
                placeholder = { Text("three or more words") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "This is the phrase you will use on this phone. It does not have to match the old one.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            GradientButton(
                text = if (controller.busy) "Restoring…" else "Restore identity",
                onClick = { controller.restoreIdentity(code, phrase) },
                enabled = !controller.busy && code.isNotBlank() && phrase.isNotBlank(),
            )
        }

        Spacer(Modifier.height(12.dp))

        Card {
            Text("Before you continue", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "Restoring replaces the identity on this phone and clears its current contacts and " +
                    "messages. Your old phone keeps its own copy until you delete it there. Contacts " +
                    "will see the same key they pinned before, so safety numbers do not change.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(20.dp))
    }
}
