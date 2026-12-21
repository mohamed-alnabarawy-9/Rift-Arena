package com.example.ui.match

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.provider.Settings
import androidx.compose.material.icons.filled.CameraAlt
import com.example.ar.ArCoreHelper
import com.example.ar.ArCoreStatus
import com.example.ar.GpsHardwareStatus
import com.example.ar.GpsReading
import com.example.data.model.ArenaEntryMode
import com.example.data.model.GameMode
import com.example.data.model.GameRoom
import com.example.data.model.MovementMode
import com.example.data.model.RoomChatMessage
import com.example.data.model.RoomPlayer
import com.example.data.model.TeamFormation
import com.example.data.model.TeamSide
import com.example.data.repository.GameRulesMath
import com.example.ui.auth.findActivity
import java.util.Locale
import com.example.ui.components.StatusPill
import com.example.ui.components.TacticalAvatarBadge
import com.example.ui.components.TacticalEmptyState
import com.example.ui.components.TacticalPrimaryButton
import com.example.ui.components.TacticalTopBar
import com.example.ui.theme.AlphaTeamGreen
import com.example.ui.theme.BravoTeamRed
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModeSelectScreen(
    selectedMode: GameMode,
    selectedFormation: TeamFormation,
    roundMinutes: Int,
    totalRounds: Int,
    movementMode: MovementMode,
    onConfigChange: (GameMode?, TeamFormation?, Int?, Int?) -> Unit,
    onMovementModeChange: (MovementMode) -> Unit,
    onCreatePrivateRoom: () -> Unit,
    onJoinRoomByCode: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .safeDrawingPadding()
    ) {
        TacticalTopBar(title = "اختيار نمط المباراة الخاصة", subtitle = "الأصدقاء والغرف الخاصة فقط • الحد الأقصى 12 لاعبًا داخل نفس الساحة الآمنة", onBack = onBack)
        Row(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Mode Cards + Duration + Rounds
            Column(
                modifier = Modifier.weight(0.55f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GameMode.entries.forEach { mode ->
                        val active = selectedMode == mode
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onConfigChange(mode, null, null, null) }
                                .testTag("mode_card_${mode.wireValue}"),
                            color = if (active) DarkEmerald else GunmetalCard,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(if (active) 2.dp else 1.dp, if (active) TacticalGold else SteelBorder)
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(mode.labelAr, style = MaterialTheme.typography.titleMedium, color = if (active) TacticalGold else PureWhite)
                                Text(mode.wireValue.replace('_', ' '), fontFamily = ChakraPetchFontFamily, fontSize = 11.sp, color = MutedSilver)
                                Spacer(Modifier.height(4.dp))
                                Text(mode.descriptionAr, style = MaterialTheme.typography.labelSmall, color = PureWhite.copy(alpha = 0.85f), maxLines = 2)
                            }
                        }
                    }
                }

                Text("التشكيلة", style = MaterialTheme.typography.labelLarge, color = TacticalGold)
                val options = if (selectedMode == GameMode.TEAM_BATTLE) TeamFormation.teamFormations else TeamFormation.battleRoyaleFormations
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { fmt ->
                        val active = selectedFormation == fmt
                        Surface(
                            modifier = Modifier
                                .clickable { onConfigChange(null, fmt, null, null) }
                                .testTag("formation_${fmt.code}"),
                            color = if (active) TacticalGold else GunmetalCard,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (active) TacticalGold else SteelBorder)
                        ) {
                            Text(
                                text = fmt.labelAr,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) ObsidianBlack else PureWhite,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("مدة الجولة", style = MaterialTheme.typography.labelLarge, color = TacticalGold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(3, 4).forEach { min ->
                                SelectChip("$min دقائق", roundMinutes == min, Modifier.weight(1f)) {
                                    onConfigChange(null, null, min, null)
                                }
                            }
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("عدد الجولات", style = MaterialTheme.typography.labelLarge, color = TacticalGold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(4, 5).forEach { r ->
                                SelectChip("$r جولات", totalRounds == r, Modifier.weight(1f)) {
                                    onConfigChange(null, null, null, r)
                                }
                            }
                        }
                    }
                }
            }

            // Movement Mode & Proceed Panel
            Surface(
                modifier = Modifier.weight(0.45f).fillMaxHeight(),
                color = CharcoalSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TacticalGold.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("اختر نمط الحركة", style = MaterialTheme.typography.titleMedium, color = TacticalGold)
                        MovementMode.entries.forEach { m ->
                            val active = movementMode == m
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable { onMovementModeChange(m) },
                                color = if (active) DarkEmerald else GunmetalCard,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.5.dp, if (active) TacticalGold else SteelBorder)
                            ) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(m.labelAr, style = MaterialTheme.typography.labelLarge, color = PureWhite)
                                    Text(m.descAr, style = MaterialTheme.typography.labelSmall, color = MutedSilver)
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TacticalPrimaryButton(
                            text = "إنشاء غرفة خاصة (${selectedFormation.labelAr})",
                            icon = Icons.Default.AddCircle,
                            onClick = onCreatePrivateRoom,
                            modifier = Modifier.fillMaxWidth().testTag("mode_create_room_btn")
                        )
                        TacticalPrimaryButton(
                            text = "الانضمام لغرفة صديق برمز",
                            icon = Icons.Default.Key,
                            containerColor = GunmetalCard,
                            borderColor = IceBlueGloo,
                            onClick = onJoinRoomByCode,
                            modifier = Modifier.fillMaxWidth().testTag("mode_join_room_btn")
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CreateRoomScreen(
    mode: GameMode,
    formation: TeamFormation,
    roundMinutes: Int,
    totalRounds: Int,
    entryMode: ArenaEntryMode,
    gpsFix: GpsReading?,
    gpsHwStatus: GpsHardwareStatus,
    hasLocationPermission: Boolean,
    isBusy: Boolean,
    onEntryModeChange: (ArenaEntryMode) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onCreate: (name: String, radiusMeters: Double, entryMode: ArenaEntryMode) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var roomName by remember { mutableStateOf("") }
    var radiusMeters by remember { mutableFloatStateOf(45f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .safeDrawingPadding()
    ) {
        TacticalTopBar(title = "إنشاء غرفة خاصة", subtitle = "${mode.labelAr} • ${formation.labelAr} • $roundMinutes دقائق • $totalRounds جولات", onBack = onBack)
        Row(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                modifier = Modifier.weight(0.55f).fillMaxHeight(),
                color = CharcoalSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, SteelBorder)
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = roomName,
                        onValueChange = { roomName = it.take(40) },
                        label = { Text("اسم الغرفة") },
                        placeholder = { Text("مثال: ساحة النخبة") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TacticalGold,
                            unfocusedBorderColor = SteelBorder,
                            focusedTextColor = PureWhite,
                            unfocusedTextColor = PureWhite
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("create_room_name_input")
                    )

                    Text("طريقة دخول المباراة", style = MaterialTheme.typography.labelLarge, color = TacticalGold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ArenaEntryMode.entries.forEach { em ->
                            val active = entryMode == em
                            Surface(
                                color = if (active) DarkEmerald else GunmetalCard,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(if (active) 2.dp else 1.dp, if (active) TacticalGold else SteelBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onEntryModeChange(em) }
                                    .testTag("entry_mode_${em.wireValue}")
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(em.labelAr, style = MaterialTheme.typography.labelLarge, color = if (active) TacticalGold else PureWhite)
                                    Text(em.descAr, style = MaterialTheme.typography.labelSmall, color = MutedSilver, maxLines = 3)
                                }
                            }
                        }
                    }

                    if (entryMode == ArenaEntryMode.GPS_AR) {
                        Text("نصف قطر الساحة الآمنة: ${radiusMeters.toInt()} متر", style = MaterialTheme.typography.labelLarge, color = TacticalGold)
                        Slider(
                            value = radiusMeters,
                            onValueChange = { radiusMeters = it },
                            valueRange = 15f..150f,
                            colors = SliderDefaults.colors(thumbColor = TacticalGold, activeTrackColor = HealthGreen)
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(IceBlueGloo.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                                .border(1.dp, IceBlueGloo.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, tint = IceBlueGloo, modifier = Modifier.size(18.dp))
                            Text(
                                text = "بعد إنشاء الغرفة سيفتح مسح الكاميرا مباشرة لضبط حدود الساحة ومواقع اللاعبين بدون GPS.",
                                style = MaterialTheme.typography.labelSmall,
                                color = PureWhite
                            )
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.weight(0.45f).fillMaxHeight(),
                color = GunmetalCard,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TacticalGold.copy(alpha = 0.65f))
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (entryMode == ArenaEntryMode.GPS_AR) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.GpsFixed, contentDescription = null, tint = if (gpsFix?.hasFix == true) HealthGreen else TacticalGold)
                                Text("التحقق من موقع الساحة (GPS)", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                            }
                            if (gpsFix?.hasFix == true) {
                                Text(
                                    "تم التقاط موقع الساحة بنجاح\nخط العرض: ${String.format(Locale.ROOT, "%.5f", gpsFix.lat)} • خط الطول: ${String.format(Locale.ROOT, "%.5f", gpsFix.lng)}\nالدقة: ±${gpsFix.accuracyMeters.toInt()} م (${gpsFix.provider})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = HealthGreen
                                )
                            } else if (!hasLocationPermission) {
                                Text(gpsHwStatus.diagnosticMessageAr, style = MaterialTheme.typography.bodyMedium, color = MutedSilver)
                                TacticalPrimaryButton("منح إذن الموقع", onClick = onRequestLocationPermission, icon = Icons.Default.GpsFixed)
                            } else if (!gpsHwStatus.locationServicesEnabled) {
                                Text(gpsHwStatus.diagnosticMessageAr, style = MaterialTheme.typography.bodyMedium, color = DangerRed)
                                TacticalPrimaryButton(
                                    text = "فتح إعدادات الموقع (GPS)",
                                    icon = Icons.Default.GpsFixed,
                                    containerColor = CharcoalSurface,
                                    borderColor = DangerRed,
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                        }
                                    }
                                )
                            } else {
                                Text(gpsFix?.errorAr ?: "جاري التقاط إشارة GPS... يمكنك إنشاء الغرفة ومعايرتها من الداخل أو اختيار وضع مسح الكاميرا.", style = MaterialTheme.typography.bodyMedium, color = TacticalGold)
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, tint = HealthGreen)
                                Text("وضع مسح الكاميرا نشط", style = MaterialTheme.typography.titleMedium, color = HealthGreen)
                            }
                            Text(
                                "لا يتطلب GPS للانضمام أو بدء المباراة. الخصوصية محفوظة: لا يتم تسجيل صور ولا تعرّف على الوجوه.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = PureWhite
                            )
                        }
                    }

                    TacticalPrimaryButton(
                        text = when {
                            isBusy -> "جاري الإنشاء..."
                            entryMode == ArenaEntryMode.SHARED_AR -> "إنشاء الغرفة ومعايرة AR"
                            entryMode == ArenaEntryMode.CAMERA_SCAN -> "إنشاء الغرفة وفتح المسح"
                            else -> "إنشاء الغرفة وتوليد الرمز"
                        },
                        icon = Icons.Default.AddCircle,
                        enabled = !isBusy,
                        onClick = { onCreate(roomName, radiusMeters.toDouble(), entryMode) },
                        modifier = Modifier.fillMaxWidth().testTag("confirm_create_room_button")
                    )
                }
            }
        }
    }
}

@Composable
fun JoinRoomScreen(
    myRooms: List<GameRoom>,
    gpsFix: GpsReading?,
    gpsHwStatus: GpsHardwareStatus,
    hasLocationPermission: Boolean,
    isBusy: Boolean,
    onRequestLocationPermission: () -> Unit,
    onJoin: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var code by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .safeDrawingPadding()
    ) {
        TacticalTopBar(title = "الانضمام إلى غرفة", subtitle = "أدخل رمز الغرفة المكون من 6 أحرف — يدعم GPS+AR ووضع مسح الكاميرا", onBack = onBack)
        Row(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                modifier = Modifier.weight(0.45f).fillMaxHeight(),
                color = CharcoalSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TacticalGold.copy(alpha = 0.6f))
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.Key, contentDescription = null, tint = IceBlueGloo, modifier = Modifier.size(34.dp))
                    Text("رمز الدخول الفريد", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.uppercase(Locale.ROOT).take(12) },
                        placeholder = { Text("مثال: AR7788") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TacticalGold,
                            unfocusedBorderColor = SteelBorder,
                            focusedTextColor = TacticalGold,
                            unfocusedTextColor = PureWhite
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("join_room_code_input")
                    )
                    if (gpsFix?.hasFix == true) {
                        Text(
                            text = "GPS جاهز للتحقق (±${gpsFix.accuracyMeters.toInt()}م)",
                            style = MaterialTheme.typography.labelSmall,
                            color = HealthGreen
                        )
                    } else if (!hasLocationPermission) {
                        TacticalPrimaryButton(
                            text = "تفعيل إذن الموقع (لغرف GPS)",
                            icon = Icons.Default.GpsFixed,
                            containerColor = GunmetalCard,
                            borderColor = TacticalGold,
                            onClick = onRequestLocationPermission,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (!gpsHwStatus.locationServicesEnabled) {
                        TacticalPrimaryButton(
                            text = "تشغيل GPS من إعدادات الهاتف",
                            icon = Icons.Default.GpsFixed,
                            containerColor = GunmetalCard,
                            borderColor = DangerRed,
                            onClick = {
                                runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = gpsFix?.errorAr ?: "جاري التقاط موقعك (يمكنك الدخول فورًا لغرف مسح الكاميرا)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TacticalGold
                        )
                    }
                    TacticalPrimaryButton(
                        text = if (isBusy) "جاري الدخول..." else "انضمام الآن",
                        enabled = !isBusy && code.length >= 4,
                        onClick = { onJoin(code) },
                        modifier = Modifier.fillMaxWidth().testTag("join_room_submit_button")
                    )
                }
            }

            Surface(
                modifier = Modifier.weight(0.55f).fillMaxHeight(),
                color = CharcoalSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, SteelBorder)
            ) {
                if (myRooms.isEmpty()) {
                    TacticalEmptyState(
                        icon = Icons.Default.Groups,
                        title = "لا توجد غرف نشطة لك",
                        subtitle = "أدخل رمز غرفة صديقك أو أنشئ غرفة جديدة"
                    )
                } else {
                    LazyColumn(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(myRooms, key = { it.roomCode }) { room ->
                            RoomRowCard(room = room, onClick = { onJoin(room.roomCode) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RoomLobbyScreen(
    room: GameRoom,
    players: List<RoomPlayer>,
    myUid: String,
    arStatus: ArCoreStatus,
    gpsFix: GpsReading?,
    chatMessages: List<RoomChatMessage> = emptyList(),
    onSendChatMessage: (String) -> Unit = {},
    onToggleMicMuted: (Boolean) -> Unit = {},
    onToggleReady: (Boolean) -> Unit,
    onAssignTeam: (String, TeamSide) -> Unit,
    onCalibrateArena: (Double, Double, Double, String) -> Unit,
    onOpenSharedArCalibration: () -> Unit = {},
    onOpenCameraScan: () -> Unit = {},
    onSwitchEntryMode: (ArenaEntryMode) -> Unit = {},
    onMissingGpsWarning: () -> Unit,
    onOpenFriendsInvite: () -> Unit,
    onStartMatch: () -> Unit,
    onLeave: () -> Unit
) {
    val context = LocalContext.current
    var showChat by remember { mutableStateOf(false) }
    val isHost = room.hostUid == myUid
    val myPlayer = players.firstOrNull { it.playerUid == myUid }
    val entryMode = ArenaEntryMode.fromWire(room.entryMode)
    val alphaPlayers = players.filter { it.team == TeamSide.ALPHA.wireValue || it.team == TeamSide.SOLO.wireValue }
    val bravoPlayers = players.filter { it.team == TeamSide.BRAVO.wireValue }
    val formation = TeamFormation.fromCode(room.formation)
    val startBlockReason = GameRulesMath.validateMatchStart(
        arenaCalibrated = room.arenaCalibrated,
        playerCount = players.size,
        allPlayersReady = players.all { it.ready },
        allPlayersInSafeArena = players.all { it.inSafeArena },
        entryMode = room.entryMode
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .safeDrawingPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TacticalTopBar(
                title = room.name,
                subtitle = "الرمز: ${room.roomCode} • ${formation.labelAr} • ${room.roundDurationMinutes}د • ${room.totalRounds} جولات",
                onBack = onLeave,
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { showChat = !showChat },
                            modifier = Modifier
                                .background(if (showChat) DarkEmerald else GunmetalCard, RoundedCornerShape(10.dp))
                                .border(1.dp, if (showChat) TacticalGold else SteelBorder, RoundedCornerShape(10.dp))
                                .testTag("lobby_open_chat_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (chatMessages.isNotEmpty() && !showChat) {
                                        Badge(containerColor = TacticalGold, contentColor = ObsidianBlack) {
                                            Text("${chatMessages.size.coerceAtMost(99)}", fontSize = 9.sp)
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ChatBubbleOutline,
                                    contentDescription = "شات الغرفة",
                                    tint = TacticalGold,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        StatusPill(
                            text = if (room.arenaCalibrated) "الساحة معايرة" else "بانتظار معايرة QR",
                            color = if (room.arenaCalibrated) HealthGreen else TacticalGold
                        )
                    }
                }
            )

        Row(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Team Alpha (Green) / Solo
            TeamColumn(
                title = if (room.mode == GameMode.BATTLE_ROYALE.wireValue && formation == TeamFormation.BR_SOLO) "المشاركون" else "الفريق الأزرق",
                accent = AlphaTeamGreen,
                players = alphaPlayers,
                isHost = isHost,
                showSwap = room.mode == GameMode.TEAM_BATTLE.wireValue,
                onSwapTeam = { uid -> onAssignTeam(uid, TeamSide.BRAVO) },
                modifier = Modifier.weight(0.36f).fillMaxHeight()
            )

            // Team Bravo (Red)
            if (room.mode == GameMode.TEAM_BATTLE.wireValue) {
                TeamColumn(
                    title = "الفريق الأحمر",
                    accent = BravoTeamRed,
                    players = bravoPlayers,
                    isHost = isHost,
                    showSwap = true,
                    onSwapTeam = { uid -> onAssignTeam(uid, TeamSide.ALPHA) },
                    modifier = Modifier.weight(0.36f).fillMaxHeight()
                )
            }

            // Room Controls & Arena Calibration
            Surface(
                modifier = Modifier.weight(0.28f).fillMaxHeight(),
                color = CharcoalSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, TacticalGold.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                imageVector = if (entryMode == ArenaEntryMode.CAMERA_SCAN) Icons.Default.CameraAlt else Icons.Default.QrCode2,
                                contentDescription = null,
                                tint = TacticalGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Text("${entryMode.labelAr} • ${room.arenaAnchorCode}", fontFamily = ChakraPetchFontFamily, fontSize = 10.sp, color = TacticalGold, maxLines = 1)
                        }
                        Text(arStatus.messageAr, style = MaterialTheme.typography.labelSmall, color = if (arStatus.installed) HealthGreen else TacticalGold)

                        if (arStatus.supported && arStatus.needsUpdate) {
                            TacticalPrimaryButton(
                                text = "تثبيت/تحديث خدمات AR",
                                containerColor = GunmetalCard,
                                borderColor = TacticalGold,
                                onClick = {
                                    context.findActivity()?.let { ArCoreHelper.requestInstallOrUpdate(it) }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        // Strict Start Requirements Checklist
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(GunmetalCard, RoundedCornerShape(8.dp))
                                .border(1.dp, if (startBlockReason == null) HealthGreen else SteelBorder, RoundedCornerShape(8.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            RequirementRow("لاعبان على الأقل (${players.size}/${room.maxPlayers})", players.size >= 2)
                            RequirementRow(
                                when (entryMode) {
                                    ArenaEntryMode.SHARED_AR -> "معايرة نقطة الأصل (Cloud Anchor / AprilTag)"
                                    ArenaEntryMode.CAMERA_SCAN -> "إتمام مسح الساحة بالكاميرا"
                                    ArenaEntryMode.GPS_AR -> "معايرة GPS + QR للساحة"
                                },
                                room.arenaCalibrated
                            )
                            RequirementRow("جاهزية جميع اللاعبين", players.isNotEmpty() && players.all { it.ready })
                            if (entryMode == ArenaEntryMode.GPS_AR) {
                                RequirementRow("الجميع داخل الساحة الآمنة", players.isNotEmpty() && players.all { it.inSafeArena })
                            }
                        }

                        when (entryMode) {
                            ArenaEntryMode.SHARED_AR -> {
                                TacticalPrimaryButton(
                                    text = if (room.sharedOriginReady) "إعادة معايرة AR المشتركة" else "معايرة AR (Cloud Anchor / AprilTag)",
                                    icon = Icons.Default.QrCode2,
                                    containerColor = GunmetalCard,
                                    borderColor = if (room.sharedOriginReady) HealthGreen else TacticalGold,
                                    onClick = onOpenSharedArCalibration,
                                    modifier = Modifier.fillMaxWidth().testTag("lobby_shared_ar_calibrate_button")
                                )
                            }
                            ArenaEntryMode.CAMERA_SCAN -> {
                                TacticalPrimaryButton(
                                    text = "مسح الساحة بالكاميرا",
                                    icon = Icons.Default.CameraAlt,
                                    containerColor = GunmetalCard,
                                    borderColor = IceBlueGloo,
                                    onClick = onOpenCameraScan,
                                    modifier = Modifier.fillMaxWidth().testTag("lobby_camera_scan_button")
                                )
                            }
                            ArenaEntryMode.GPS_AR -> {
                                TacticalPrimaryButton(
                                    text = "معايرة الساحة (GPS+QR)",
                                    icon = Icons.Default.GpsFixed,
                                    containerColor = GunmetalCard,
                                    borderColor = IceBlueGloo,
                                    onClick = {
                                        val lat = if (gpsFix?.hasFix == true) gpsFix.lat else room.arenaLat
                                        val lng = if (gpsFix?.hasFix == true) gpsFix.lng else room.arenaLng
                                        if (lat == 0.0 && lng == 0.0) {
                                            onMissingGpsWarning()
                                        } else {
                                            onCalibrateArena(lat, lng, room.arenaRadiusMeters, "QR-${room.roomCode}")
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("lobby_calibrate_button")
                                )
                            }
                        }
                        if (isHost) {
                            val altMode = when (entryMode) {
                                ArenaEntryMode.SHARED_AR -> ArenaEntryMode.CAMERA_SCAN
                                ArenaEntryMode.CAMERA_SCAN -> ArenaEntryMode.GPS_AR
                                ArenaEntryMode.GPS_AR -> ArenaEntryMode.SHARED_AR
                            }
                            TacticalPrimaryButton(
                                text = "التبديل إلى ${altMode.labelAr}",
                                containerColor = CharcoalSurface,
                                borderColor = SteelBorder,
                                onClick = { onSwitchEntryMode(altMode) },
                                modifier = Modifier.fillMaxWidth().testTag("lobby_switch_entry_mode_button")
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TacticalPrimaryButton(
                                text = "دعوة صديق",
                                icon = Icons.Default.PersonAdd,
                                containerColor = GunmetalCard,
                                borderColor = TacticalGold,
                                onClick = onOpenFriendsInvite,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "انضم إلى غرفتي الخاصة في RIFT ARENA (ساحة القتال الواقعية)\nاسم الغرفة: ${room.name}\nرمز الغرفة: ${room.roomCode}"
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "مشاركة رمز الغرفة"))
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(GunmetalCard, RoundedCornerShape(10.dp))
                                    .border(1.dp, IceBlueGloo, RoundedCornerShape(10.dp))
                                    .testTag("lobby_share_code_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "مشاركة رمز الغرفة", tint = IceBlueGloo)
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (startBlockReason != null && isHost) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(DangerRed.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                                    .border(1.dp, DangerRed.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                    .padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = DangerRed, modifier = Modifier.size(14.dp))
                                Text(startBlockReason, style = MaterialTheme.typography.labelSmall, color = PureWhite, maxLines = 2)
                            }
                        }
                        TacticalPrimaryButton(
                            text = if (myPlayer?.ready == true) "إلغاء الجاهزية" else "أنا جاهز",
                            icon = Icons.Default.CheckCircle,
                            containerColor = if (myPlayer?.ready == true) GunmetalCard else DarkEmerald,
                            onClick = { onToggleReady(!(myPlayer?.ready ?: false)) },
                            modifier = Modifier.fillMaxWidth().testTag("lobby_ready_button")
                        )
                        if (isHost) {
                            TacticalPrimaryButton(
                                text = "بدء مباراة AR",
                                icon = Icons.Default.PlayArrow,
                                containerColor = if (startBlockReason == null) TacticalGold else GunmetalCard,
                                contentColor = if (startBlockReason == null) ObsidianBlack else MutedSilver,
                                borderColor = if (startBlockReason == null) TacticalGold else SteelBorder,
                                onClick = onStartMatch,
                                modifier = Modifier.fillMaxWidth().testTag("lobby_start_match_button")
                            )
                        }
                    }
                }
            }
        }
        }

        if (showChat) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBlack.copy(alpha = 0.55f))
                    .clickable { showChat = false }
                    .padding(12.dp)
            ) {
                RoomChatPanel(
                    messages = chatMessages,
                    myUid = myUid,
                    isMicMuted = myPlayer?.voiceMuted ?: true,
                    onToggleMicMuted = onToggleMicMuted,
                    onSendMessage = onSendChatMessage,
                    onClose = { showChat = false },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(360.dp)
                        .fillMaxHeight()
                        .clickable(enabled = false) {}
                )
            }
        }
    }
}

@Composable
private fun TeamColumn(
    title: String,
    accent: Color,
    players: List<RoomPlayer>,
    isHost: Boolean,
    showSwap: Boolean,
    onSwapTeam: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = CharcoalSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.7f))
    ) {
        Column(Modifier.fillMaxSize().padding(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accent.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                Text("${players.size}", fontFamily = ChakraPetchFontFamily, fontWeight = FontWeight.Bold, color = accent)
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(players, key = { it.playerUid }) { p ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(GunmetalCard, RoundedCornerShape(8.dp))
                            .border(1.dp, if (p.ready) HealthGreen.copy(alpha = 0.6f) else SteelBorder, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TacticalAvatarBadge(p.avatarId, "steel_matte", size = 34.dp)
                        Column(Modifier.weight(1f)) {
                            Text(p.username, style = MaterialTheme.typography.labelLarge, color = PureWhite)
                            Text(if (p.ready) "جاهز • متصل" else "بانتظار الجاهزية", style = MaterialTheme.typography.labelSmall, color = if (p.ready) HealthGreen else MutedSilver)
                        }
                        if (isHost && showSwap) {
                            IconButton(onClick = { onSwapTeam(p.playerUid) }) {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = "نقل للفريق الآخر",
                                    tint = TacticalGold,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoomRowCard(room: GameRoom, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        color = GunmetalCard,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, SteelBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(room.name, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                Text("${TeamFormation.fromCode(room.formation).labelAr} • ${room.roomCode} • ${room.roundDurationMinutes}د", style = MaterialTheme.typography.labelSmall, color = MutedSilver)
            }
            StatusPill("${room.memberUids.size}/${room.maxPlayers}", HealthGreen)
        }
    }
}

@Composable
private fun RequirementRow(label: String, satisfied: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(
            imageVector = if (satisfied) Icons.Default.CheckCircle else Icons.Default.Warning,
            contentDescription = null,
            tint = if (satisfied) HealthGreen else TacticalGold,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (satisfied) PureWhite else MutedSilver,
            maxLines = 1
        )
    }
}

@Composable
private fun SelectChip(
    text: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.height(48.dp).clickable(onClick = onClick),
        color = if (active) DarkEmerald else GunmetalCard,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.5.dp, if (active) TacticalGold else SteelBorder)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(text, style = MaterialTheme.typography.labelLarge, color = PureWhite, maxLines = 1)
        }
    }
}
