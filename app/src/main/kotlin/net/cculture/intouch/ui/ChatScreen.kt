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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.cculture.intouch.InTouchController
import net.cculture.intouch.Route
import net.cculture.intouch.data.DeliveryState
import net.cculture.intouch.data.MessageRecord

@Composable
fun ChatScreen(controller: InTouchController, peerId: String) {
    val peer = controller.activePeer
    var menuOpen by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }

    val subtitle = when {
        peer == null -> "Unknown contact"
        controller.online.contains(peerId) && peer.verified -> "direct link · verified"
        controller.online.contains(peerId) -> "direct link · not yet verified"
        peer.verified -> "offline · verified"
        else -> "offline · not yet verified"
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
                    tint = if (peer?.verified == true) MaterialTheme.colorScheme.secondary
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
            modifier = Modifier.weight(1f).padding(top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
            modifier = Modifier.widthIn(max = 300.dp),
        ) {
            Surface(
                color = if (outgoing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 16.dp,
                    bottomStart = if (outgoing) 16.dp else 4.dp,
                    bottomEnd = if (outgoing) 4.dp else 16.dp,
                ),
            ) {
                Text(
                    message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
            Spacer(Modifier.height(2.dp))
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            placeholder = { Text("Write something") },
            maxLines = 5,
            shape = RoundedCornerShape(18.dp),
        )
        Spacer(Modifier.size(8.dp))
        Surface(
            color = if (value.isBlank()) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(18.dp),
            onClick = onSend,
            enabled = value.isNotBlank(),
        ) {
            Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send",
                    tint = if (value.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
