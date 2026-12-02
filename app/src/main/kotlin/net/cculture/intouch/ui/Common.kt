package net.cculture.intouch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import net.cculture.intouch.Route
import net.cculture.intouch.ui.theme.KeetButtonBrush
import net.cculture.intouch.ui.theme.KeetCanvas
import net.cculture.intouch.ui.theme.KeetCanvasDeep
import net.cculture.intouch.ui.theme.KeetMint
import net.cculture.intouch.ui.theme.KeetSurfaceRaised
import net.cculture.intouch.ui.theme.KeetTextFaint
import net.cculture.intouch.ui.theme.KeetViolet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(
    title: String,
    eyebrow: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottom: (@Composable () -> Unit)? = null,
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0C0A16), KeetCanvas, KeetCanvasDeep),
                ),
            ),
    ) {
        // Keet's canvas is not flat: one soft coloured light leaks in at the top.
        Box(
            Modifier
                .fillMaxWidth()
                .height(340.dp)
                .align(Alignment.TopEnd)
                .background(
                    Brush.radialGradient(
                        colors = listOf(KeetViolet.copy(alpha = 0.22f), Color.Transparent),
                        radius = 900f,
                    ),
                ),
        )
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = { bottom?.invoke() },
            topBar = {
                Column(
                    Modifier
                        .statusBarsPadding()
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onBack != null) {
                            Surface(
                                onClick = onBack,
                                shape = CircleShape,
                                color = KeetSurfaceRaised,
                                modifier = Modifier.padding(end = 12.dp).size(42.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                title,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                            )
                            if (eyebrow != null) {
                                Text(
                                    eyebrow,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            content = actions,
                        )
                    }
                }
            },
        ) { padding ->
            val base = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 20.dp)
            if (scroll) {
                Column(base.verticalScroll(rememberScrollState())) { content() }
            } else {
                Column(base) { content() }
            }
        }
    }
}

/** Bottom navigation for the three root destinations: Chats, Invite, Settings. */
@Composable
fun RootTabs(current: Route, onSelect: (Route) -> Unit) {
    Surface(color = Color(0xFF0B0B11)) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, MaterialTheme.colorScheme.outline, Color.Transparent),
                        ),
                    ),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RootTab(
                    label = "Chats",
                    selected = current is Route.Chats,
                    icon = ChatGlyph,
                    onClick = { onSelect(Route.Chats) },
                    modifier = Modifier.weight(1f),
                )
                RootTab(
                    label = "Invite",
                    selected = current is Route.MyCode,
                    icon = Icons.Filled.Share,
                    onClick = { onSelect(Route.MyCode) },
                    modifier = Modifier.weight(1f),
                )
                RootTab(
                    label = "Settings",
                    selected = current is Route.Settings,
                    icon = Icons.Filled.Settings,
                    onClick = { onSelect(Route.Settings) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private val ChatGlyph: ImageVector by lazy {
    // A speech bubble drawn by hand: material-icons-core has no chat glyph, and
    // pulling in the whole extended icon set for one shape is not worth 2 MB.
    ImageVector.Builder(
        name = "Chat",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(7.5f, 3f)
            lineTo(16.5f, 3f)
            quadTo(22f, 3f, 22f, 8.5f)
            lineTo(22f, 11.5f)
            quadTo(22f, 17f, 16.5f, 17f)
            lineTo(13f, 17f)
            lineTo(8f, 22f)
            lineTo(8f, 17f)
            lineTo(7.5f, 17f)
            quadTo(2f, 17f, 2f, 11.5f)
            lineTo(2f, 8.5f)
            quadTo(2f, 3f, 7.5f, 3f)
            close()
        }
    }.build()
}

@Composable
private fun RootTab(
    label: String,
    selected: Boolean,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .height(30.dp)
                .width(46.dp)
                .clip(RoundedCornerShape(100.dp))
                .background(if (selected) KeetButtonBrush else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (selected) Color.White else KeetTextFaint,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.onBackground else KeetTextFaint,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
fun NoticeBanner(text: String, onDismiss: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
        color = KeetSurfaceRaised,
        shape = RoundedCornerShape(100.dp),
        onClick = onDismiss,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
        )
    }
}

@Composable
fun PageHeading(title: String, body: String) {
    Column {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun Pill(text: String, ok: Boolean = true) {
    Row(
        Modifier
            .clip(RoundedCornerShape(100.dp))
            .background(
                if (ok) KeetMint.copy(alpha = 0.14f)
                else MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = if (ok) KeetMint else MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
fun Gap(height: Int = 12) {
    Spacer(Modifier.height(height.dp))
}

@Composable
fun SideBySide(left: @Composable RowScope.() -> Unit, right: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, content = left)
        Spacer(Modifier.width(8.dp))
        Row(horizontalArrangement = Arrangement.End, content = right)
    }
}
