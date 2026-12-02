package net.cculture.intouch.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import net.cculture.intouch.ui.theme.KeetAzure
import net.cculture.intouch.ui.theme.KeetBlue
import net.cculture.intouch.ui.theme.KeetButtonBrush
import net.cculture.intouch.ui.theme.KeetMint
import net.cculture.intouch.ui.theme.KeetPink
import net.cculture.intouch.ui.theme.KeetPurple
import net.cculture.intouch.ui.theme.KeetRose
import net.cculture.intouch.ui.theme.KeetSurfaceMuted
import net.cculture.intouch.ui.theme.KeetViolet

/** Renders a QR code from ZXing's encoder. No network, no external service. */
fun qrBitmap(text: String, sizePx: Int, dark: Int, light: Int): Bitmap {
    val matrix = QRCodeWriter().encode(
        text,
        BarcodeFormat.QR_CODE,
        sizePx,
        sizePx,
        mapOf(
            // Four modules of quiet zone is the spec, and it matters on a phone screen.
            EncodeHintType.MARGIN to 4,
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        ),
    )
    val pixels = IntArray(matrix.width * matrix.height)
    for (y in 0 until matrix.height) {
        for (x in 0 until matrix.width) {
            pixels[y * matrix.width + x] = if (matrix.get(x, y)) dark else light
        }
    }
    return Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
}

@Composable
fun QrCode(text: String, modifier: Modifier = Modifier) {
    // A QR code is a bright, high-contrast object. Keeping it dark-on-white
    // regardless of the app theme is what makes it readable by ordinary cameras.
    val dark = Color(0xFF0A1A24).toArgb()
    val light = Color(0xFFFFFFFF).toArgb()
    val bitmap = remember(text) { qrBitmap(text, 1024, dark, light) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(Color.White)
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "QR code containing your InTouch invite link",
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            contentScale = ContentScale.Fit,
        )
    }
}

@Composable
fun Eyebrow(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(
            letterSpacing = 1.6.sp,
            fontWeight = FontWeight.Bold,
        ),
        color = KeetMint,
    )
}

@Composable
fun Mono(text: String, modifier: Modifier = Modifier, center: Boolean = false) {
    Text(
        text = text,
        modifier = modifier,
        fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
    )
}

@Composable
fun Card(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp)),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 0.dp,
    ) {
        Column(Modifier.padding(18.dp)) { content() }
    }
}

/** The pill CTA Keet uses everywhere: gradient fill, white semibold label. */
@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 54.dp,
) {
    val shape = RoundedCornerShape(100.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(
                if (enabled) KeetButtonBrush
                else Brush.linearGradient(listOf(KeetSurfaceMuted, KeetSurfaceMuted)),
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A round gradient action, used for add, send and similar one-tap controls. */
@Composable
fun GradientCircle(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 52.dp,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                if (enabled) KeetButtonBrush
                else Brush.linearGradient(listOf(KeetSurfaceMuted, KeetSurfaceMuted)),
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

private val avatarBrushes = listOf(
    listOf(KeetViolet, KeetBlue),
    listOf(KeetAzure, KeetMint),
    listOf(KeetPurple, KeetPink),
    listOf(KeetBlue, KeetAzure),
    listOf(KeetMint, KeetAzure),
    listOf(KeetRose, KeetPurple),
)

/** Deterministic gradient avatar: the same person keeps the same colours. */
@Composable
fun Avatar(name: String, seed: String = name, size: Dp = 48.dp) {
    val colors = avatarBrushes[(seed.hashCode() and 0x7fffffff) % avatarBrushes.size]
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().take(1).uppercase().ifBlank { "?" },
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.38f).sp,
            ),
            color = Color.White,
        )
    }
}

@Composable
fun Divider(space: Int = 12) {
    Spacer(Modifier.height(space.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    Spacer(Modifier.height(space.dp))
}

@Composable
fun RowLabel(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

@Composable
fun FeatureLine(title: String, body: String) {
    Column(Modifier.padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(width = 16.dp, height = 4.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(KeetButtonBrush),
            )
            Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
        }
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 26.dp, top = 3.dp),
        )
    }
}
