package com.example.ui.match

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MatchEvent
import com.example.data.model.WeaponSpec
import com.example.data.model.WeaponsCatalog
import com.example.game.ComboSnapshot
import com.example.game.CrosshairEvaluation
import com.example.game.HitZone
import com.example.game.ProjectedTarget
import com.example.game.TutorialTip
import com.example.ui.components.Weapon3DPreview
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DangerRed
import com.example.ui.theme.GunmetalElevated
import com.example.ui.theme.HealthGreen
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TacticalGold
import com.example.ui.theme.TacticalGoldBright
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val AlphaBlue = Color(0xFF1589FF)
private val BravoRed = Color(0xFFEA2B2B)
private val RadarCyan = Color(0xFF28E0FF)

/**
 * Top-left circular gold-bordered minimap matching the reference FPS layout.
 * Displays `N` north badge, subtle tactical grid, cyan center player arrow,
 * green teammate dots, and red enemy dots.
 */
@Composable
fun TacticalMinimap(
    projectedTargets: List<ProjectedTarget>,
    cameraAzimuthDeg: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(98.dp)
            .clip(CircleShape)
            .background(Color(0xD911161C))
            .border(2.dp, TacticalGold, CircleShape)
            .semantics { contentDescription = "الخريطة المصغرة" }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension * 0.5f
            val center = Offset(size.width * 0.5f, size.height * 0.5f)

            // Tactical radar street/zone grid lines
            val gridColor = Color(0xFF4B5563).copy(alpha = 0.45f)
            for (i in 1..3) {
                val p = size.width * i / 4f
                drawLine(gridColor, Offset(p, 0f), Offset(p, size.height), 1f)
                drawLine(gridColor, Offset(0f, p), Offset(size.width, p), 1f)
            }
            // Radar concentric rings
            drawCircle(gridColor.copy(alpha = 0.55f), radius = r * 0.65f, center = center, style = Stroke(1.2f))
            drawCircle(gridColor.copy(alpha = 0.35f), radius = r * 0.34f, center = center, style = Stroke(1f))

            // Forward camera FOV wedge
            val fovPath = Path().apply {
                moveTo(center.x, center.y)
                lineTo(center.x - r * 0.48f, center.y - r * 0.78f)
                lineTo(center.x + r * 0.48f, center.y - r * 0.78f)
                close()
            }
            drawPath(fovPath, color = RadarCyan.copy(alpha = 0.14f))

            // Other players (relative to player's facing direction)
            projectedTargets.forEach { pt ->
                if (!pt.player.alive) return@forEach
                val normDist = (pt.distanceMeters.toFloat() / 32f).coerceIn(0.18f, 0.85f)
                val rad = Math.toRadians((pt.relAngleDeg - 90f).toDouble())
                val dx = (cos(rad) * r * normDist).toFloat()
                val dy = (sin(rad) * r * normDist).toFloat()
                val dotColor = if (pt.isFriendly) HealthGreen else BravoRed
                drawCircle(color = dotColor.copy(alpha = 0.35f), radius = 9f, center = Offset(center.x + dx, center.y + dy))
                drawCircle(color = dotColor, radius = 5f, center = Offset(center.x + dx, center.y + dy))
            }

            // Center cyan player arrow
            val arrow = Path().apply {
                moveTo(center.x, center.y - 10f)
                lineTo(center.x + 7.5f, center.y + 8f)
                lineTo(center.x, center.y + 3.5f)
                lineTo(center.x - 7.5f, center.y + 8f)
                close()
            }
            drawPath(arrow, color = RadarCyan)
            drawPath(arrow, color = Color.Black.copy(alpha = 0.6f), style = Stroke(1.2f))
        }

        // North marker rotated relative to heading
        Text(
            text = "N",
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 2.dp)
                .background(Color(0x99000000), RoundedCornerShape(4.dp))
                .padding(horizontal = 3.dp)
        )
    }
}

/**
 * Top-center scoreboard banner matching the reference screenshot:
 * Blue Alpha score | dark timer + round text | Red Bravo score.
 * Strictly NO registered-player count, rank, or fake names inside active match screen.
 */
@Composable
fun TopScoreboardBanner(
    alphaScore: Long,
    bravoScore: Long,
    remainingSeconds: Long,
    currentRound: Long,
    totalRounds: Long,
    modifier: Modifier = Modifier
) {
    val mm = (remainingSeconds / 60).coerceAtLeast(0)
    val ss = (remainingSeconds % 60).coerceAtLeast(0)
    val timerText = String.format(Locale.ROOT, "%02d:%02d", mm, ss)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
            .border(1.5.dp, TacticalGold.copy(alpha = 0.85f), RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
    ) {
        Box(
            modifier = Modifier
                .background(Brush.horizontalGradient(listOf(AlphaBlue.copy(alpha = 0.72f), AlphaBlue)))
                .padding(horizontal = 18.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = alphaScore.toString(),
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.Black
            )
        }
        Column(
            modifier = Modifier
                .background(Color(0xEA0A0E12))
                .padding(horizontal = 16.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = timerText,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "الجولة $currentRound/$totalRounds",
                color = TacticalGold,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Box(
            modifier = Modifier
                .background(Brush.horizontalGradient(listOf(BravoRed, BravoRed.copy(alpha = 0.72f))))
                .padding(horizontal = 18.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = bravoScore.toString(),
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}

/**
 * Top-right dark metallic gold-bordered weapon & ammo card showing strictly the 2 match weapons:
 * - Slot 1: رشاش آلي (30 / 120)
 * - Slot 2: مسدس عادي (12 / 48)
 * Includes circular yellow Reload button and crisp tap-to-switch pill strip.
 */
@Composable
fun TopRightWeaponAmmoCard(
    weapon: WeaponSpec,
    magAmmo: Long,
    reserveAmmo: Long,
    reloading: Boolean,
    activeSlot: Long,
    onSwitchSlot: (Long) -> Unit,
    onReload: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xE0101419))
                .border(1.8.dp, TacticalGold, RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            // Circular yellow reload button (48.dp touch target)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onReload)
                    .testTag("hud_reload_button")
                    .semantics { contentDescription = "إعادة التلقيم" },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (reloading) TacticalGold.copy(alpha = 0.35f) else Color(0x33D4A23A))
                        .border(2.dp, TacticalGold, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "إعادة التلقيم",
                        tint = Color(0xFFFFE54C),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .clickable { onSwitchSlot(if (activeSlot == 1L) 2L else 1L) }
                    .testTag("hud_weapon_switch_card")
                    .semantics { contentDescription = "تبديل السلاح الحالي ${weapon.nameAr}" },
                horizontalAlignment = Alignment.End
            ) {
                Weapon3DPreview(
                    weapon = weapon,
                    interactive = false,
                    autoRotate = false,
                    initialYawDeg = -18f,
                    initialPitchDeg = 8f,
                    modifier = Modifier
                        .width(96.dp)
                        .height(34.dp)
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = weapon.nameAr,
                        color = TacticalGold,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                    Text(
                        text = "$magAmmo",
                        color = if (magAmmo == 0L) DangerRed else Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "/ $reserveAmmo",
                        color = MutedSilver,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }
        }

        // Compact 2-weapon selector strip (strictly رشاش آلي & مسدس عادي)
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WeaponsCatalog.matchWeapons.forEachIndexed { idx, wpn ->
                val slotNum = (idx + 1).toLong()
                val selected = activeSlot == slotNum
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSwitchSlot(slotNum) }
                        .testTag("hud_weapon_slot_$slotNum")
                        .semantics { contentDescription = "اختيار ${wpn.nameAr}" },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = wpn.nameAr,
                        color = if (selected) Color.Black else PureWhite,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) TacticalGold else Color(0xCC101419))
                            .border(
                                1.dp,
                                if (selected) Color(0xFFFFE57F) else TacticalGold.copy(alpha = 0.45f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

/**
 * Reference-matched enemy target marker:
 * - NO big red frame/bracket!
 * - Shows a SMALL crisp GREEN downward GTA-style triangle arrow directly above the matched
 *   registered enemy's head, plus subtle thin green side ticks aligned at chest level.
 * - Never draws arrows over bystanders or teammates as enemies.
 */
@Composable
fun TargetBracketOverlay(
    evaluation: CrosshairEvaluation,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    Box(modifier = modifier.fillMaxSize()) {
        // Off-screen subtle directional indicators
        evaluation.projectedAll.forEach { pt ->
            if (!pt.player.alive || pt.inFront) return@forEach
            val isRight = pt.relAngleDeg > 0f
            val dotColor = if (pt.isFriendly) AlphaBlue else BravoRed
            Box(
                modifier = Modifier
                    .align(if (isRight) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 10.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(dotColor.copy(alpha = 0.25f))
                    .border(1.5.dp, dotColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isRight) Icons.AutoMirrored.Filled.ArrowForward else Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = if (pt.isFriendly) "اتجاه زميل" else "اتجاه خصم",
                    tint = dotColor,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        // Strict target marker ONLY when crosshair overlaps a registered live player
        val target = evaluation.targeted ?: return@Box
        val rect = target.bodyRect
        val isHead = evaluation.hitZone == HitZone.HEAD
        val markerGreen = Color(0xFF28F03A)
        val arrowColor = when {
            target.isFriendly -> AlphaBlue
            isHead -> Color(0xFFFFE54C)
            else -> markerGreen
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            // Small crisp GTA-style downward green triangle arrow directly above head
            val arrowTipY = (rect.top - 10f).coerceAtLeast(38f)
            val halfW = 14f
            val triH = 20f
            val arrowPath = Path().apply {
                moveTo(rect.centerX, arrowTipY)
                lineTo(rect.centerX - halfW, arrowTipY - triH)
                lineTo(rect.centerX + halfW, arrowTipY - triH)
                close()
            }
            drawPath(arrowPath, color = arrowColor)
            drawPath(arrowPath, color = Color.Black.copy(alpha = 0.7f), style = Stroke(1.6f))

            // Subtle thin green horizontal side ticks (matching reference images 2 & 3)
            if (!target.isFriendly) {
                val midY = rect.top + rect.height * 0.40f
                val tickGap = (rect.width * 0.56f).coerceIn(22f, 88f)
                val tickLen = 14f
                drawLine(markerGreen.copy(alpha = 0.9f), Offset(rect.centerX - tickGap - tickLen, midY), Offset(rect.centerX - tickGap, midY), 3.0f, StrokeCap.Round)
                drawLine(markerGreen.copy(alpha = 0.9f), Offset(rect.centerX + tickGap, midY), Offset(rect.centerX + tickGap + tickLen, midY), 3.0f, StrokeCap.Round)
                // Ultra-thin low-opacity vertical contour ticks
                drawLine(markerGreen.copy(alpha = 0.35f), Offset(rect.left, rect.top + 12f), Offset(rect.left, rect.bottom - 12f), 1.2f)
                drawLine(markerGreen.copy(alpha = 0.35f), Offset(rect.right, rect.top + 12f), Offset(rect.right, rect.bottom - 12f), 1.2f)
            }
        }

        // Compact player name + thin HP bar positioned cleanly above the small green arrow
        val hpRatio = (target.player.hp.toFloat() / target.player.maxHp.coerceAtLeast(1000L).toFloat()).coerceIn(0f, 1f)
        val xDp = with(density) { (rect.centerX - 58.dp.toPx()).roundToInt() }
        val yDp = with(density) { (rect.top - 58.dp.toPx()).coerceAtLeast(44f).roundToInt() }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .offset { IntOffset(xDp, yDp) }
                .width(116.dp)
        ) {
            Text(
                text = target.player.username + if (isHead) " • رأس" else "",
                color = if (target.isFriendly) AlphaBlue else markerGreen,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .background(Color(0x99000000), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            )
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xDD0A0E12))
                    .border(1.dp, Color.Black, RoundedCornerShape(3.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(hpRatio)
                        .height(6.dp)
                        .background(if (target.isFriendly) AlphaBlue else if (hpRatio > 0.35f) markerGreen else DangerRed)
                )
            }
        }
    }
}

/**
 * Full-screen circular optical sniper scope overlay with mil-dot crosshairs and zoom badge.
 */
@Composable
fun SniperScopeOverlay(
    zoomLabel: String,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.5f
            val radius = (minOf(w, h) * 0.43f)

            // Outer black vignette around optical tube
            val outerStroke = maxOf(w, h)
            drawCircle(
                color = Color(0xEC000000),
                radius = radius + outerStroke * 0.5f,
                center = Offset(cx, cy),
                style = Stroke(width = outerStroke)
            )
            drawCircle(
                color = TacticalGold.copy(alpha = 0.7f),
                radius = radius,
                center = Offset(cx, cy),
                style = Stroke(width = 4f)
            )
            // Hairlines
            val lineCol = Color(0xE011161C)
            drawLine(lineCol, Offset(cx - radius, cy), Offset(cx + radius, cy), 2f)
            drawLine(lineCol, Offset(cx, cy - radius), Offset(cx, cy + radius), 2f)
            // Mil-dot range ticks
            for (step in 1..4) {
                val off = step * (radius * 0.16f)
                drawLine(Color.Black, Offset(cx + off, cy - 8f), Offset(cx + off, cy + 8f), 2.2f)
                drawLine(Color.Black, Offset(cx - off, cy - 8f), Offset(cx - off, cy + 8f), 2.2f)
                drawLine(Color.Black, Offset(cx - 8f, cy + off), Offset(cx + 8f, cy + off), 2.2f)
                drawLine(Color.Black, Offset(cx - 8f, cy - off), Offset(cx + 8f, cy - off), 2.2f)
            }
            // Illuminated center dot
            drawCircle(color = BravoRed, radius = 4.5f, center = Offset(cx, cy))
        }
        Surface(
            color = Color(0xCC0A0E12),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 74.dp)
                .border(1.dp, TacticalGold, RoundedCornerShape(10.dp))
        ) {
            Text(
                text = "منظار بصري $zoomLabel",
                color = TacticalGold,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

/**
 * Center hit marker X + real floating damage number + hit zone label + HEADSHOT flash.
 */
@Composable
fun HitMarkerOverlay(
    damage: Int,
    hitZone: HitZone,
    eliminated: Boolean,
    modifier: Modifier = Modifier
) {
    val isHeadshot = hitZone == HitZone.HEAD
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(44.dp)) {
            val c = when {
                eliminated -> DangerRed
                isHeadshot -> Color(0xFFFFD54F)
                else -> Color.White
            }
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            drawLine(c, Offset(cx - 16f, cy - 16f), Offset(cx - 6f, cy - 6f), 4f, StrokeCap.Round)
            drawLine(c, Offset(cx + 16f, cy - 16f), Offset(cx + 6f, cy - 6f), 4f, StrokeCap.Round)
            drawLine(c, Offset(cx - 16f, cy + 16f), Offset(cx - 6f, cy + 6f), 4f, StrokeCap.Round)
            drawLine(c, Offset(cx + 16f, cy + 16f), Offset(cx + 6f, cy + 6f), 4f, StrokeCap.Round)
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.offset(y = (-48).dp)
        ) {
            if (isHeadshot) {
                Text(
                    text = "HEADSHOT!",
                    color = Color(0xFFFFD54F),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier
                        .background(Color(0xAA000000), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
            Text(
                text = if (eliminated) "إقصاء! -$damage" else "-$damage • ${hitZone.labelAr}",
                color = if (eliminated || isHeadshot) DangerRed else Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier
                    .background(Color(0x99000000), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
    }
}

/**
 * Animated Combo counter badge displaying consecutive hit streak (+10 -> +20 -> +30 -> +40).
 */
@Composable
fun ComboBadgeOverlay(
    combo: ComboSnapshot,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = combo.streak >= 1 && combo.lastPoints > 0,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        val accent = when {
            combo.streak >= 4 -> Color(0xFFFFD54F)
            combo.streak >= 2 -> Color(0xFF28F03A)
            else -> TacticalGold
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xD90A0E12))
                .border(1.5.dp, accent, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .testTag("hud_combo_badge")
        ) {
            Text(
                text = "COMBO x${combo.streak}",
                color = PureWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black
            )
            Text(
                text = "+${combo.lastPoints}",
                color = accent,
                fontSize = 15.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}

/**
 * Transparent red screen-edge incoming damage vignette matching reference image #3.
 * Scales smoothly with damage intensity and renders a directional hit arc toward shooter.
 */
@Composable
fun IncomingDamageOverlay(
    intensity: Float,
    directionAngleDeg: Float,
    reduceEffects: Boolean,
    modifier: Modifier = Modifier
) {
    if (intensity <= 0.01f) return
    val scaleAlpha = if (reduceEffects) intensity.coerceIn(0f, 1f) * 0.28f else intensity.coerceIn(0f, 1f) * 0.62f

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val edgeThicknessX = w * (0.14f + intensity * 0.12f)
        val edgeThicknessY = h * (0.14f + intensity * 0.12f)
        val redEdge = Color(0xFFDC1414).copy(alpha = scaleAlpha)

        // Left & Right translucent red edge gradients
        drawRect(
            brush = Brush.horizontalGradient(listOf(redEdge, Color.Transparent), startX = 0f, endX = edgeThicknessX),
            topLeft = Offset.Zero,
            size = Size(edgeThicknessX, h)
        )
        drawRect(
            brush = Brush.horizontalGradient(listOf(Color.Transparent, redEdge), startX = w - edgeThicknessX, endX = w),
            topLeft = Offset(w - edgeThicknessX, 0f),
            size = Size(edgeThicknessX, h)
        )
        // Top & Bottom translucent red edge gradients
        drawRect(
            brush = Brush.verticalGradient(listOf(redEdge, Color.Transparent), startY = 0f, endY = edgeThicknessY),
            topLeft = Offset.Zero,
            size = Size(w, edgeThicknessY)
        )
        drawRect(
            brush = Brush.verticalGradient(listOf(Color.Transparent, redEdge), startY = h - edgeThicknessY, endY = h),
            topLeft = Offset(0f, h - edgeThicknessY),
            size = Size(w, edgeThicknessY)
        )

        // Crisp directional damage arc around center crosshair pointing toward hit origin
        if (!reduceEffects) {
            val arcRadius = minOf(w, h) * 0.20f
            val arcSize = arcRadius * 2f
            drawArc(
                color = Color(0xFFFF3B30).copy(alpha = (intensity * 0.92f).coerceIn(0f, 0.95f)),
                startAngle = directionAngleDeg - 90f - 28f,
                sweepAngle = 56f,
                useCenter = false,
                topLeft = Offset(w * 0.5f - arcRadius, h * 0.5f - arcRadius),
                size = Size(arcSize, arcSize),
                style = Stroke(width = 7f, cap = StrokeCap.Round)
            )
        }
    }
}

/**
 * Compact left-side kill/hit feed showing recent match events cleanly.
 */
@Composable
fun LeftKillFeedAndAlerts(
    events: List<MatchEvent>,
    modifier: Modifier = Modifier
) {
    val visible = events
        .filter { it.type in setOf("HIT", "ELIM", "PAUSE_REQUEST", "EMERGENCY_STOP") }
        .take(3)
    if (visible.isEmpty()) return

    Column(
        modifier = modifier.widthIn(max = 200.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        visible.forEach { ev ->
            val msg = when (ev.type) {
                "ELIM" -> "${ev.actorName} أقصى ${ev.targetName.ifBlank { "خصم" }}" +
                    if (ev.hitZone == "HEAD") " (رأس)" else ""
                "HIT" -> "${ev.actorName} ← ${ev.value} ضرر" +
                    if (ev.hitZone == "HEAD") " • رأس" else ""
                "PAUSE_REQUEST" -> "إيقاف مؤقت: ${ev.actorName}"
                "EMERGENCY_STOP" -> "إيقاف طارئ: ${ev.actorName}"
                else -> ""
            }
            if (msg.isNotBlank()) {
                val color = when (ev.type) {
                    "ELIM", "EMERGENCY_STOP" -> DangerRed
                    "PAUSE_REQUEST" -> TacticalGoldBright
                    else -> TacticalGold
                }
                Text(
                    text = msg,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xB80A0E12))
                        .border(1.dp, color.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
    }
}

/**
 * Bottom-left gold lightbulb tip pill matching the reference FPS screenshot.
 * Tapping cycles tips; long action/tutorial button opens the 10-step guide.
 */
@Composable
fun BottomLeftTipPill(
    tip: TutorialTip,
    onNextTip: () -> Unit,
    onOpenTutorial: () -> Unit,
    onHideTips: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .widthIn(max = 260.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xE00C1015))
            .border(1.5.dp, TacticalGold, RoundedCornerShape(12.dp))
            .clickable(onClick = onNextTip)
            .testTag("hud_tip_pill")
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Lightbulb,
            contentDescription = "نصيحة",
            tint = Color(0xFFFFE54C),
            modifier = Modifier
                .size(22.dp)
                .clickable(onClick = onOpenTutorial)
        )
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                text = tip.titleAr,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "نصيحة ${tip.index}/10 • اضغط للتالي",
                color = TacticalGold,
                fontSize = 9.sp,
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(onClick = onHideTips)
                .semantics { contentDescription = "إخفاء النصائح" },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "إخفاء النصائح",
                tint = MutedSilver,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Full 10-step interactive Arabic tutorial shown on first match launch or when replayed from Settings.
 */
@Composable
fun InteractiveTutorialOverlay(
    visible: Boolean,
    stepIndex: Int,
    tips: List<TutorialTip>,
    onStepChange: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
        val current = tips.getOrNull(stepIndex.coerceIn(0, tips.lastIndex)) ?: return@AnimatedVisibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xB8000000))
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = CharcoalSurface,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .border(2.dp, TacticalGold, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Lightbulb, contentDescription = null, tint = Color(0xFFFFE54C))
                            Text(
                                text = "دليل اللعب التفاعلي (${current.index}/${tips.size})",
                                color = TacticalGold,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("tutorial_skip_button")
                        ) {
                            Text("تخطي", color = MutedSilver)
                        }
                    }

                    // Progress pips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        tips.forEachIndexed { idx, _ ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (idx <= stepIndex) TacticalGold else GunmetalElevated)
                            )
                        }
                    }

                    Text(
                        text = current.titleAr,
                        color = PureWhite,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = current.bodyAr,
                        color = MutedSilver,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Start
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { if (stepIndex > 0) onStepChange(stepIndex - 1) },
                            enabled = stepIndex > 0,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("السابق", color = if (stepIndex > 0) TacticalGold else MutedSilver)
                        }
                        Button(
                            onClick = {
                                if (stepIndex < tips.lastIndex) onStepChange(stepIndex + 1) else onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TacticalGold, contentColor = Color.Black),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("tutorial_next_button")
                        ) {
                            Text(
                                text = if (stepIndex < tips.lastIndex) "التالي" else "ابدأ اللعب",
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }
        }
    }
}
