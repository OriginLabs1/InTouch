package net.cculture.intouch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import net.cculture.intouch.InTouchController
import net.cculture.intouch.ui.theme.KeetMint
import net.cculture.intouch.ui.theme.KeetSurfaceRaised

/**
 * One-time display of the recovery kit.
 *
 * The phrase is the identity: anyone holding it and the blob can become this
 * person on another phone. It is shown behind the local lock and never in a
 * notification. The user has to acknowledge it before the app continues.
 */
@Composable
fun BackupScreen(controller: InTouchController) {
    val pending = controller.pendingKit
    val kit = remember(pending) { pending ?: controller.recoveryKit() }
    val clipboard = LocalClipboardManager.current
    val fresh = pending != null

    Page(
        title = if (fresh) "Save your kit" else "Your recovery kit",
        eyebrow = if (fresh) "The only copy you will get" else "Keep it offline",
        onBack = if (fresh) null else ({ controller.back() }),
    ) {
        if (kit == null) {
            Card {
                Text("No recovery kit on this device.", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Restore from a written kit, or delete this identity and create a new one.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(14.dp))
            return@Page
        }

        PageHeading(
            title = "Twelve words, one person",
            body = "Write these words on paper and keep them away from the phone. Together with the " +
                "code below they restore your identity and handle on another phone. Contacts and " +
                "message history are not in the kit. Anyone who has both can speak as you.",
        )

        Card {
            Text("Your words", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            val words = kit.phrase.split(' ')
            words.withIndex().chunked(3).forEach { group ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    group.forEach { (index, word) ->
                        Row(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(KeetSurfaceRaised)
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                        ) {
                            Text(
                                "${index + 1}.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.padding(3.dp))
                            Text(
                                word,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "These twelve words open the kit on another phone. Your unlock phrase is separate: " +
                    "changing it later does not change the words on paper.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(12.dp))

        Card {
            Text("The code", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "A single line that carries the encrypted identity. It is useless without the twelve words.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                kit.code(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 4,
            )
            Spacer(Modifier.height(10.dp))
            OutlinePill(
                text = "Copy the code",
                height = 46.dp,
                onClick = {
                    clipboard.setText(AnnotatedString(kit.code()))
                    controller.notice = "Recovery code copied. Clipboard contents may be readable by other apps."
                },
            )
        }

        Spacer(Modifier.height(12.dp))

        Card {
            Text("What this does not do", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "It does not bring back contacts or messages, and it does not let InTouch recover " +
                    "anything for you. The phrase decrypts the identity locally; there is no copy on a server.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(18.dp))
        if (fresh) {
            GradientButton(
                text = "I have written it down",
                onClick = { controller.finishBackup() },
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "You can open this kit again from Settings, but paper is the copy that survives a lost phone.",
                style = MaterialTheme.typography.labelSmall,
                color = KeetMint,
            )
        } else {
            Text(
                "You can open this screen again from Settings → Lock and recovery.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(20.dp))
    }
}
