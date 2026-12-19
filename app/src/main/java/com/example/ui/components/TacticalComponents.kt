package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.WeaponSpec
import com.example.data.model.WeaponsCatalog
import com.example.ui.theme.ChakraPetchFontFamily
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkEmerald
import com.example.ui.theme.GunmetalCard
import com.example.ui.theme.HealthGreen
import com.example.ui.theme.IceBlueGloo
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TacticalGold

fun parseSafeColor(hex: String, fallback: Color = PureWhite): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}

@Composable
fun TacticalTopBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(ObsidianBlack.copy(alpha = 0.95f), CharcoalSurface.copy(alpha = 0.85f))
                )
            )
            .border(width = 1.dp, color = SteelBorder.copy(alpha = 0.5f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "رجوع",
                tint = TacticalGold,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = TacticalGold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSilver,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        trailing()
    }
}

@Composable
fun TacticalAvatarBadge(
    avatarId: String,
    frameId: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val preset = WeaponsCatalog.avatars.firstOrNull { it.id == avatarId } ?: WeaponsCatalog.avatars.first()
    val frame = WeaponsCatalog.frames.firstOrNull { it.id == frameId } ?: WeaponsCatalog.frames.first()
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianBlack)
            .border(BorderStroke(2.dp, frame.color), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (preset.useGeneratedImage) {
            Image(
                painter = painterResource(id = R.drawable.img_avatar_tactical),
                contentDescription = preset.labelAr,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val icon = when (avatarId) {
                "hawk_gold" -> Icons.Default.MilitaryTech
                "viper_green" -> Icons.Default.Security
                "shield_steel" -> Icons.Default.Shield
                else -> Icons.Default.Visibility
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(listOf(preset.accentColor.copy(alpha = 0.28f), ObsidianBlack))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = preset.labelAr,
                    tint = preset.accentColor,
                    modifier = Modifier.size(size * 0.56f)
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    dotVisible: Boolean = true
) {
    Row(
        modifier = modifier
            .background(color.copy(alpha = 0.16f), RoundedCornerShape(50))
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (dotVisible) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(color, CircleShape)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = PureWhite,
            maxLines = 1
        )
    }
}

@Composable
fun TacticalPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = DarkEmerald,
    contentColor: Color = PureWhite,
    borderColor: Color = TacticalGold,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = GunmetalCard,
            disabledContentColor = MutedSilver
        ),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (enabled) borderColor.copy(alpha = 0.75f) else SteelBorder),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        modifier = modifier.height(48.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StatBarRow(
    label: String,
    valueText: String,
    progress: Float,
    barColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MutedSilver,
            modifier = Modifier.width(68.dp),
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(ObsidianBlack)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .height(6.dp)
                    .background(barColor, RoundedCornerShape(3.dp))
            )
        }
        Text(
            text = valueText,
            fontFamily = ChakraPetchFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = PureWhite,
            modifier = Modifier.width(34.dp)
        )
    }
}

@Composable
fun WeaponPreviewGraphic(
    weapon: WeaponSpec,
    modifier: Modifier = Modifier
) {
    if (weapon.drawableRes != null) {
        Image(
            painter = painterResource(id = weapon.drawableRes),
            contentDescription = weapon.nameAr,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .clip(RoundedCornerShape(8.dp))
                .background(CharcoalSurface)
        )
    } else {
        Canvas(
            modifier = modifier
                .clip(RoundedCornerShape(8.dp))
                .background(
                    Brush.linearGradient(listOf(Color(0xFF151B20), Color(0xFF0C1013)))
                )
        ) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.5f
            // Subtle tactical blueprint grid
            for (i in 1..6) {
                drawLine(
                    color = weapon.accentColor.copy(alpha = 0.08f),
                    start = Offset(w * i / 7f, 0f),
                    end = Offset(w * i / 7f, h),
                    strokeWidth = 1f
                )
            }
            // Energy core glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(weapon.accentColor.copy(alpha = 0.25f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = h * 0.65f
                ),
                radius = h * 0.65f,
                center = Offset(cx, cy)
            )
            // Stylized fictional blaster silhouette
            val bodyColor = Color(0xFF28323A)
            val trimColor = TacticalGold
            when (weapon.id) {
                "rapid_blaster" -> {
                    drawRoundRect(bodyColor, Offset(w * 0.14f, cy - h * 0.13f), Size(w * 0.62f, h * 0.22f), CornerRadius(10f, 10f))
                    drawRoundRect(trimColor, Offset(w * 0.22f, cy - h * 0.17f), Size(w * 0.42f, h * 0.05f), CornerRadius(4f, 4f))
                    drawRoundRect(weapon.accentColor, Offset(w * 0.48f, cy - h * 0.06f), Size(w * 0.2f, h * 0.08f), CornerRadius(4f, 4f))
                    drawRoundRect(bodyColor, Offset(w * 0.76f, cy - h * 0.08f), Size(w * 0.12f, h * 0.1f), CornerRadius(4f, 4f))
                    drawRoundRect(trimColor, Offset(w * 0.36f, cy + h * 0.09f), Size(w * 0.12f, h * 0.24f), CornerRadius(6f, 6f))
                }
                "precision_blaster" -> {
                    drawRoundRect(bodyColor, Offset(w * 0.08f, cy - h * 0.09f), Size(w * 0.80f, h * 0.15f), CornerRadius(8f, 8f))
                    drawRoundRect(trimColor, Offset(w * 0.28f, cy - h * 0.26f), Size(w * 0.28f, h * 0.11f), CornerRadius(10f, 10f))
                    drawRoundRect(weapon.accentColor, Offset(w * 0.56f, cy - h * 0.04f), Size(w * 0.24f, h * 0.05f), CornerRadius(3f, 3f))
                    drawLine(trimColor, Offset(w * 0.62f, cy + h * 0.06f), Offset(w * 0.70f, cy + h * 0.28f), strokeWidth = 5f, cap = StrokeCap.Round)
                    drawRoundRect(bodyColor, Offset(w * 0.22f, cy + h * 0.06f), Size(w * 0.1f, h * 0.22f), CornerRadius(5f, 5f))
                }
                else -> { // scatter_blaster
                    drawRoundRect(bodyColor, Offset(w * 0.14f, cy - h * 0.15f), Size(w * 0.68f, h * 0.26f), CornerRadius(12f, 12f))
                    drawRoundRect(weapon.accentColor, Offset(w * 0.45f, cy - h * 0.08f), Size(w * 0.30f, h * 0.11f), CornerRadius(5f, 5f))
                    drawRoundRect(trimColor, Offset(w * 0.78f, cy - h * 0.18f), Size(w * 0.09f, h * 0.32f), CornerRadius(6f, 6f))
                    drawRoundRect(bodyColor, Offset(w * 0.22f, cy + h * 0.11f), Size(w * 0.14f, h * 0.22f), CornerRadius(6f, 6f))
                }
            }
            // Crisp metallic outline
            drawRoundRect(
                color = weapon.accentColor.copy(alpha = 0.4f),
                topLeft = Offset(2f, 2f),
                size = Size(w - 4f, h - 4f),
                cornerRadius = CornerRadius(12f, 12f),
                style = Stroke(width = 2f)
            )
        }
    }
}

@Composable
fun TacticalEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TacticalGold.copy(alpha = 0.6f),
            modifier = Modifier.size(40.dp)
        )
        Spacer(Modifier.height(8.dp))
        Text(text = title, style = MaterialTheme.typography.titleMedium, color = PureWhite)
        Spacer(Modifier.height(4.dp))
        Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = MutedSilver)
    }
}

@Composable
fun TacticalHealthBar(
    hp: Int,
    maxHp: Int,
    modifier: Modifier = Modifier
) {
    val ratio = (hp.toFloat() / maxHp.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val barColor = when {
        ratio > 0.55f -> HealthGreen
        ratio > 0.28f -> TacticalGold
        else -> DangerRed
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "الطاقة",
                style = MaterialTheme.typography.labelSmall,
                color = PureWhite
            )
            Text(
                text = "$hp / $maxHp HP",
                fontFamily = ChakraPetchFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = barColor
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(ObsidianBlack.copy(alpha = 0.85f))
                .border(1.dp, barColor.copy(alpha = 0.65f), RoundedCornerShape(5.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(ratio)
                    .height(10.dp)
                    .background(
                        Brush.horizontalGradient(listOf(barColor.copy(alpha = 0.75f), barColor)),
                        RoundedCornerShape(5.dp)
                    )
            )
        }
    }
}
