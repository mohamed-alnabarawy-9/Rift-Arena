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
import com.example.data.model.GlobalPlayerStats
import com.example.data.model.MatchEvent
import com.example.data.model.RoomPlayer
import com.example.data.model.WeaponSpec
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
 * Blue Alpha score | dark timer + round text | Red Bravo score
 * plus compact registered players/rank badge underneath.
 */
@Composable
fun TopScoreboardBanner(
    alphaScore: Long,
    bravoScore: Long,
    remainingSeconds: Long,
    currentRound: Long,
    totalRounds: Long,
    globalStats: GlobalPlayerStats,
    modifier: Modifier = Modifier
) {
    val mm = (remainingSeconds / 60).coerceAtLeast(0)
    val ss = (remainingSeconds % 60).coerceAtLeast(0)
    val timerText = String.format(Locale.ROOT, "%02d:%02d", mm, ss)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
                .border(1.5.dp, TacticalGold.copy(alpha = 0.8f), RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
        ) {
            Box(
                modifier = Modifier
                    .background(Brush.horizontalGradient(listOf(AlphaBlue.copy(alpha = 0.72f), AlphaBlue)))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = alphaScore.toString(),
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black
                )
            }
            Column(
                modifier = Modifier
                    .background(Color(0xE80A0E12))
                    .padding(horizontal = 14.dp, vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = timerText,
                    color = Color.White,
                    fontSize = 16.sp,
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
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = bravoScore.toString(),
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }

        if (globalStats.totalRegisteredPlayers > 0L) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xB80A0E12))
                    .border(1.dp, TacticalGold.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.People,
                    contentDescription = null,
                    tint = TacticalGold,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = "اللاعبين: ${globalStats.totalRegisteredPlayers}" +
                        if (globalStats.userRank > 0L) " • #${globalStats.userRank}" else "",
                    color = PureWhite,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/**
 * Top-right dark metallic gold-bordered weapon & ammo card with mini 3D preview,
 * bold `mag / reserve` counter, and circular yellow Reload button right beside it.
 */
@Composable
fun TopRightWeaponAmmoCard(
    weapon: WeaponSpec,
    magAmmo: Long,
    reserveAmmo: Long,
    reloading: Boolean,
    activeSlot: Long,
    onSwitchSlot: () -> Unit,
    onReload: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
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
                .clickable(onClick = onSwitchSlot)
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
                    .width(90.dp)
                    .height(34.dp)
            )
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (activeSlot == 1L) "1" else "2",
                    color = TacticalGold,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier
                        .background(Color(0x33D4A23A), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp)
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
}

/**
 * Target acquisition bracket overlay matching the reference FPS screenshot.
 * Shows red bracket + downward arrow + name + HP bar ONLY when crosshair actually
 * overlaps the opponent's hitbox (green/blue for teammate).
 * Non-targeted players outside crosshair get subtle directional edge arrows without brackets.
 */
@Composable
fun TargetBracketOverlay(
    evaluation: CrosshairEvaluation,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    Box(modifier = modifier.fillMaxSize()) {
        // Off-screen subtle directional indicators (no target bracket!)
        evaluation.projectedAll.forEach { pt ->
            if (!pt.player.alive || pt.inFront) return@forEach
            val isRight = pt.relAngleDeg > 0f
            val dotColor = if (pt.isFriendly) HealthGreen else BravoRed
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

        // Strict target bracket ONLY when crosshair actually overlaps a live player
        val target = evaluation.targeted ?: return@Box
        val accent = if (target.isFriendly) AlphaBlue else BravoRed
        val rect = target.bodyRect
        val isHead = evaluation.hitZone == HitZone.HEAD

        Canvas(modifier = Modifier.fillMaxSize()) {
            // Corner brackets around targeted hitbox
            val len = 18f
            val strokeW = if (isHead) 5f else 3.5f
            val c = if (isHead) Color(0xFFFFD54F) else accent
            // Top-left
            drawLine(c, Offset(rect.left, rect.top), Offset(rect.left + len, rect.top), strokeW, StrokeCap.Round)
            drawLine(c, Offset(rect.left, rect.top), Offset(rect.left, rect.top + len), strokeW, StrokeCap.Round)
            // Top-right
            drawLine(c, Offset(rect.right, rect.top), Offset(rect.right - len, rect.top), strokeW, StrokeCap.Round)
            drawLine(c, Offset(rect.right, rect.top), Offset(rect.right, rect.top + len), strokeW, StrokeCap.Round)
            // Bottom-left
            drawLine(c, Offset(rect.left, rect.bottom), Offset(rect.left + len, rect.bottom), strokeW, StrokeCap.Round)
            drawLine(c, Offset(rect.left, rect.bottom), Offset(rect.left, rect.bottom - len), strokeW, StrokeCap.Round)
            // Bottom-right
            drawLine(c, Offset(rect.right, rect.bottom), Offset(rect.right - len, rect.bottom), strokeW, StrokeCap.Round)
            drawLine(c, Offset(rect.right, rect.bottom), Offset(rect.right, rect.bottom - len), strokeW, StrokeCap.Round)

            // Crisp red downward triangle arrow directly above target head
            val arrowTipY = rect.top - 10f
            val arrowPath = Path().apply {
                moveTo(rect.centerX, arrowTipY)
                lineTo(rect.centerX - 18f, arrowTipY - 26f)
                lineTo(rect.centerX + 18f, arrowTipY - 26f)
                close()
            }
            drawPath(arrowPath, color = accent)
            drawPath(arrowPath, color = Color.Black.copy(alpha = 0.6f), style = Stroke(1.8f))

            // Crisp radial hit-box emphasis ticks when aiming at target
            val midY = rect.centerY
            val spread = (rect.width * 0.65f).coerceAtLeast(32f)
            for (i in 0..7) {
                val a = i * (Math.PI / 4.0)
                val inner = spread * 0.85f
                val outer = spread * 1.05f
                drawLine(
                    color = Color.White.copy(alpha = 0.72f),
                    start = Offset(rect.centerX + (cos(a) * inner).toFloat(), midY + (sin(a) * inner).toFloat()),
                    end = Offset(rect.centerX + (cos(a) * outer).toFloat(), midY + (sin(a) * outer).toFloat()),
                    strokeWidth = 2f,
                    cap = StrokeCap.Round
                )
            }
        }

        // Player name + HP bar positioned directly above the downward arrow
        val hpRatio = (target.player.hp.toFloat() / target.player.maxHp.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        val xDp = with(density) { (rect.centerX - 58.dp.toPx()).roundToInt() }
        val yDp = with(density) { (rect.top - 64.dp.toPx()).coerceAtLeast(44f).roundToInt() }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .offset { IntOffset(xDp, yDp) }
                .width(116.dp)
        ) {
            Text(
                text = target.player.username + if (isHead) " • رأس" else "",
                color = if (target.isFriendly) AlphaBlue else Color(0xFFFF4D4D),
                fontSize = 13.sp,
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
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xDD0A0E12))
                    .border(1.dp, Color.Black, RoundedCornerShape(4.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(hpRatio)
                        .height(8.dp)
                        .background(accent)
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
 * Center hit marker X + floating damage number + HEADSHOT indicator.
 */
@Composable
fun HitMarkerOverlay(
    damage: Int,
    isHeadshot: Boolean,
    eliminated: Boolean,
    modifier: Modifier = Modifier
) {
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
            modifier = Modifier.offset(y = (-44).dp)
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
                text = if (eliminated) "إقصاء! -$damage" else "-$damage",
                color = if (eliminated || isHeadshot) DangerRed else Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier
                    .background(Color(0x88000000), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 1.dp)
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
