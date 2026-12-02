package net.cculture.intouch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import net.cculture.intouch.InTouchController
import net.cculture.intouch.Route
import net.cculture.intouch.data.DeliveryState
import net.cculture.intouch.data.MessageRecord
import net.cculture.intouch.ui.theme.KeetButtonBrush
import net.cculture.intouch.ui.theme.KeetMint
import net.cculture.intouch.ui.theme.KeetTextFaint
import net.cculture.intouch.ui.theme.KeetViolet

@Composable
fun ChatScreen(controller: InTouchController, peerId: String) {
    val peer = controller.activePeer
    var menuOpen by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }

    val subtitle = when {
        peer == null -> "Unknown contact"
        controller.online.contains(peerId) && peer.verified -> "Online · verified"
        controller.online.contains(peerId) -> "Online · verify the safety number"
        peer.verified -> "Offline · messages wait here · verified"
        else -> "Offline · messages wait here"
    }

    Page(
        title = peer?.name ?: "Chat",
        eyebrow = subtitle,
        onBack = { controller.back() },
        scroll = false,
        actions = {
            IconButton(onClick = { controller.go(Route.Verify(peerId)) }) {
                Icon(
                    Icons.Default.Lock,
                    contentDescription = "Verify",
                    tint = if (peer?.verified == true) KeetMint
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Verify safety number") },
                        onClick = { menuOpen = false; controller.go(Route.Verify(peerId)) },
                    )
                    if (!controller.online.contains(peerId)) {
                        DropdownMenuItem(
                            text = { Text("Try the last direct address") },
                            onClick = { menuOpen = false; peer?.let(controller::connectTo) },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Forget contact and messages") },
                        onClick = { menuOpen = false; controller.forgetPeer(peerId) },
                    )
                }
            }
        },
        bottom = {
            Composer(
                value = draft,
                onValueChange = { draft = it.take(8000) },
                onSend = {
                    if (draft.isNotBlank()) {
                        controller.send(draft)
                        draft = ""
                    }
                },
            )
        },
    ) {
        val listState = rememberLazyListState()
        LaunchedEffect(controller.messages.size) {
            if (controller.messages.isNotEmpty()) {
                listState.animateScrollToItem(controller.messages.lastIndex)
            }
        }
        if (controller.messages.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(top = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(64.dp)
                        .background(KeetButtonBrush, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text("A quiet channel.", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Messages are sealed on this device and opened on theirs. " +
                        "Nothing is stored in between.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(controller.messages, key = { it.id }) { message ->
                MessageBubble(message)
            }
            item { Spacer(Modifier.height(6.dp)) }
        }
    }
}

@Composable
private fun MessageBubble(message: MessageRecord) {
    val outgoing = message.outgoing
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (outgoing) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(max = 310.dp),
        ) {
            val shape = RoundedCornerShape(
                topStart = 22.dp,
                topEnd = 22.dp,
                bottomStart = if (outgoing) 22.dp else 6.dp,
                bottomEnd = if (outgoing) 6.dp else 22.dp,
            )
            if (outgoing) {
                Box(
                    Modifier
                        .background(KeetButtonBrush, shape)
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                ) {
                    Text(
                        message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                    )
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = shape,
                ) {
                    Text(
                        message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                buildString {
                    append(timeLabel(message.at))
                    if (outgoing) {
                        append(" · ")
                        append(
                            when (message.state) {
                                DeliveryState.PENDING -> "waiting"
                                DeliveryState.SENT -> "sent"
                                DeliveryState.DELIVERED -> "delivered"
                            },
                        )
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = KeetTextFaint,
            )
        }
    }
}

@Composable
private fun Composer(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .background(Color(0xFF0B0B11))
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            placeholder = { Text("Message", color = KeetTextFaint) },
            maxLines = 5,
            shape = RoundedCornerShape(26.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = KeetViolet.copy(alpha = 0.65f),
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                cursorColor = KeetViolet,
            ),
        )
        Spacer(Modifier.size(8.dp))
        GradientCircle(
            onClick = onSend,
            enabled = value.isNotBlank(),
            size = 52.dp,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.Send,
                contentDescription = "Send",
                tint = if (value.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
