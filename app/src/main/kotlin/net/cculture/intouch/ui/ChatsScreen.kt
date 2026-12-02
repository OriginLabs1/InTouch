package net.cculture.intouch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.cculture.intouch.InTouchController
import net.cculture.intouch.Route
import net.cculture.intouch.data.ChatSummary
import net.cculture.intouch.ui.theme.KeetButtonBrush
import net.cculture.intouch.ui.theme.KeetMint
import net.cculture.intouch.ui.theme.KeetTextFaint
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun ChatsScreen(controller: InTouchController) {
    Page(
        title = "Chats",
        eyebrow = "Your private lines",
        scroll = false,
        actions = {
            GradientCircle(onClick = { controller.go(Route.Nearby) }, size = 42.dp) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = "Add a contact",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        bottom = { RootTabs(controller.route) { controller.openRootTab(it) } },
    ) {
        NetworkLine(controller)

        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GradientButton(
                text = "Show my code",
                onClick = { controller.go(Route.MyCode) },
                modifier = Modifier.weight(1f),
                height = 46.dp,
            )
            OutlinePill(
                text = "Scan a code",
                onClick = { controller.go(Route.Nearby) },
                modifier = Modifier.weight(1f),
                height = 46.dp,
            )
        }

        if (controller.chats.isEmpty()) {
            EmptyChats(controller)
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).padding(top = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(controller.chats, key = { it.peer.id }) { chat ->
                    ChatRow(chat) { controller.go(Route.Chat(chat.peer.id)) }
                }
                item { Spacer(Modifier.height(10.dp)) }
            }
        }
    }
}

@Composable
private fun NetworkLine(controller: InTouchController) {
    val status = controller.status
    val label = when {
        !status.listening -> "Not listening. Open the app to receive."
        controller.myTicket != null -> "Listening worldwide · direct when possible, encrypted relay as fallback"
        status.address == null -> "Listening, but this device has no private network address."
        else -> "Listening at ${status.address}:${status.port}"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(100.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (status.listening) KeetMint else MaterialTheme.colorScheme.error),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    status.note?.let {
        Spacer(Modifier.height(4.dp))
        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun ChatRow(chat: ChatSummary, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(chat.peer.name, seed = chat.peer.id, size = 50.dp)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    chat.peer.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (chat.online) {
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(7.dp).clip(CircleShape).background(KeetMint))
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                chat.lastMessage ?: "No messages yet. Say something when they are reachable.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                timeLabel(chat.lastAt),
                style = MaterialTheme.typography.labelSmall,
                color = KeetTextFaint,
            )
            Spacer(Modifier.height(6.dp))
            when {
                chat.unread > 0 -> Box(
                    Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(KeetButtonBrush),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (chat.unread > 9) "9+" else chat.unread.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                }

                chat.pending > 0 -> Box(
                    Modifier.size(7.dp).clip(CircleShape).background(KeetMint),
                )

                else -> Spacer(Modifier.height(22.dp))
            }
        }
    }
}

@Composable
private fun EmptyChats(controller: InTouchController) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 28.dp)
            .clip(RoundedCornerShape(30.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 22.dp, vertical = 26.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Avatar("+", seed = "inTouch", size = 72.dp)
            Spacer(Modifier.height(16.dp))
            Text(
                "Start a private line",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Show your code to the person in front of you, or scan theirs. " +
                    "The key is pinned before a single message is sent.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            GradientButton(
                text = "Show my code",
                onClick = { controller.go(Route.MyCode) },
                height = 50.dp,
            )
            Spacer(Modifier.height(6.dp))
            OutlinePill(
                text = "Find someone nearby",
                onClick = { controller.go(Route.Nearby) },
                height = 48.dp,
            )
        }
    }
}

/** A quiet secondary action that still reads as a pill, not a boxed button. */
@Composable
fun OutlinePill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 50.dp,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(100.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

fun timeLabel(at: Long): String {
    if (at <= 0L) return ""
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = at }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    val pattern = if (sameDay) "HH:mm" else "d MMM"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(at))
}
