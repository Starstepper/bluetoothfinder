package com.example.bluetoothfinder

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Färger i Windows Vista Aero-stil. */
object Aero {
    val TextDark = Color(0xFF1B2A33)
    val TextMuted = Color(0xFF5A6B76)
    val Link = Color(0xFF0A62B8)
    val Divider = Color(0xFFE3E8EC)
}

/** Skrivbordsbakgrund: mörk blågrön med gröna/blå ljussken, som Vistas "Aurora". */
@Composable
fun AeroBackground(content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF062A36), Color(0xFF0F5D6B), Color(0xFF1C7A63), Color(0xFF0A4E78))
                )
            )
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(Color(0x8847E39B), Color.Transparent),
                        center = Offset(size.width * 0.15f, size.height * 0.85f),
                        radius = size.width * 0.9f
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(Color(0x7760C8FF), Color.Transparent),
                        center = Offset(size.width * 0.9f, size.height * 0.15f),
                        radius = size.width * 0.8f
                    )
                )
            },
        content = content
    )
}

/** Fönster med "glas"-ram, titelrad med röd stängknapp och vit innehållsyta. */
@Composable
fun AeroWindow(
    title: String,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
    toolbar: (@Composable () -> Unit)? = null,
    status: String? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier
            .shadow(14.dp, shape, clip = false)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xB3D6F1F7), Color(0x80A9DCEA), Color(0xB3CDEFF3))
                ),
                shape
            )
            .border(1.dp, Color(0xCC0A1E28), shape)
            .padding(1.dp)
            .border(1.dp, Color(0x99FFFFFF), RoundedCornerShape(9.dp))
    ) {
        Box(Modifier.fillMaxWidth().height(36.dp)) {
            Text(
                title,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 14.dp, end = 70.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = Color(0xFF0B1D26),
                    fontSize = 14.sp,
                    // Vistas vita "glöd" runt titeltexten
                    shadow = Shadow(Color.White, Offset.Zero, 14f)
                )
            )
            if (onClose != null) {
                CloseButton(onClose, Modifier.align(Alignment.TopEnd).padding(end = 10.dp))
            }
        }
        toolbar?.invoke()
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .background(Color(0xFFFCFDFE))
                .border(1.dp, Color(0xFF5E7686)),
            content = content
        )
        Box(
            Modifier.fillMaxWidth().height(28.dp).padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (status != null) {
                Text(status, fontSize = 12.sp, color = Color(0xFF16313F))
            }
        }
    }
}

@Composable
private fun CloseButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp)
    Box(
        modifier
            .width(46.dp)
            .height(20.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    0f to Color(0xFFE8A094),
                    0.5f to Color(0xFFD0573F),
                    0.5f to Color(0xFFB8280F),
                    1f to Color(0xFFD9593D)
                )
            )
            .border(1.dp, Color(0xFF5A1408), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text("X", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

/** Glansig Vista-knapp (ljus överdel, mörkare underdel). */
@Composable
fun AeroButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true
) {
    val shape = RoundedCornerShape(4.dp)
    val brush = if (primary) {
        Brush.verticalGradient(
            0f to Color(0xFFEAF6FD), 0.5f to Color(0xFFD9F0FC),
            0.5f to Color(0xFFBEE6FD), 1f to Color(0xFFA7D9F5)
        )
    } else {
        Brush.verticalGradient(
            0f to Color(0xFFF2F2F2), 0.5f to Color(0xFFEBEBEB),
            0.5f to Color(0xFFDDDDDD), 1f to Color(0xFFCFCFCF)
        )
    }
    Box(
        modifier
            .clip(shape)
            .background(brush)
            .border(1.dp, if (primary) Color(0xFF3C7FB1) else Color(0xFF707070), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Aero.TextDark, fontSize = 14.sp)
    }
}

/** Filterknapp i verktygsfältet: blå och glansig när vald, glasvit annars. */
@Composable
fun AeroChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val brush = if (selected) {
        Brush.verticalGradient(
            0f to Color(0xFFD8EEFB), 0.5f to Color(0xFFBCE3F8),
            0.5f to Color(0xFF8FD0F2), 1f to Color(0xFFA9DCF6)
        )
    } else {
        Brush.verticalGradient(listOf(Color(0xB3FFFFFF), Color(0x66FFFFFF)))
    }
    Box(
        Modifier
            .clip(shape)
            .background(brush)
            .border(1.dp, if (selected) Color(0xFF3C7FB1) else Color(0xAA4B6575), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(label, color = Aero.TextDark, fontSize = 13.sp)
    }
}

/** Grön förloppsindikator som i Utforskaren i Vista. */
@Composable
fun AeroProgress(fraction: Float, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier
            .height(18.dp)
            .clip(shape)
            .background(Color(0xFFE6E6E6))
            .border(1.dp, Color(0xFF8A8A8A), shape)
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(
                    Brush.verticalGradient(
                        0f to Color(0xFF9BE89C), 0.5f to Color(0xFF3CC74A),
                        0.5f to Color(0xFF1FA32D), 1f to Color(0xFF63D96B)
                    )
                )
        )
    }
}

private val otherPalette = listOf(
    Color(0xFF8B5CF6), Color(0xFFEC4899), Color(0xFFEF4444), Color(0xFF6366F1),
    Color(0xFF84CC16), Color(0xFF06B6D4), Color(0xFFF59E0B)
)

private fun initials(name: String): String {
    val words = name.split(' ', '-', '&').filter { it.isNotBlank() }
    val s = if (words.size >= 2) "${words[0][0]}${words[1][0]}" else name.take(2)
    return s.uppercase()
}

private fun orbStyle(type: DeviceType, manufacturer: String?): Pair<Color, String> = when (type) {
    DeviceType.AIRTAG_FINDMY -> Color(0xFFFF9F0A) to "FM"
    DeviceType.AIRPODS -> Color(0xFF8E9AAF) to "AP"
    DeviceType.APPLE -> Color(0xFF636E7B) to "A"
    DeviceType.SAMSUNG_ANDROID -> Color(0xFF3B82F6) to "S"
    DeviceType.GOOGLE -> Color(0xFF22C55E) to "G"
    DeviceType.TILE -> Color(0xFF14B8A6) to "T"
    DeviceType.MICROSOFT -> Color(0xFF0EA5E9) to "MS"
    DeviceType.OTHER ->
        if (manufacturer.isNullOrBlank()) Color(0xFF94A3B8) to "?"
        else otherPalette[(manufacturer.hashCode() and 0x7fffffff) % otherPalette.size] to initials(manufacturer)
}

/** Glasbricka med färgad glöd, glansig överdel och ljus kantlinje. */
@Composable
fun DeviceOrb(type: DeviceType, manufacturer: String? = null, size: Dp = 40.dp) {
    val (accent, symbol) = orbStyle(type, manufacturer)
    val shape = RoundedCornerShape(size * 0.32f)
    Box(
        Modifier
            .size(size)
            .shadow(8.dp, shape, ambientColor = accent, spotColor = accent)
            .clip(shape)
            .background(
                Brush.linearGradient(listOf(accent.copy(alpha = 0.95f), accent.copy(alpha = 0.55f)))
            )
            .drawBehind {
                // Glansen på övre halvan
                drawRect(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.45f), Color.Transparent),
                        startY = 0f,
                        endY = this.size.height * 0.55f
                    ),
                    size = Size(this.size.width, this.size.height * 0.55f)
                )
            }
            .border(
                1.5.dp,
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.9f), Color.White.copy(alpha = 0.15f))
                ),
                shape
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            symbol,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            fontSize = (size.value * 0.33f).sp,
            style = TextStyle(shadow = Shadow(Color(0x66000000), Offset(0f, 1f), 3f))
        )
    }
}