package com.example.ui.profile

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Replay
import com.example.ar.TacticalSfx
import com.example.data.model.GameSettings
import com.example.data.model.GraphicsQuality
import com.example.data.model.MatchHistoryEntry
import com.example.data.model.MovementMode
import com.example.data.model.UserProfile
import com.example.data.model.WeaponCategory
import com.example.data.model.WeaponsCatalog
import com.example.ui.components.StatBarRow
import com.example.ui.components.StatusPill
import com.example.ui.components.TacticalAvatarBadge
import com.example.ui.components.TacticalEmptyState
import com.example.ui.components.TacticalPrimaryButton
import com.example.ui.components.TacticalTopBar
import com.example.ui.components.Weapon3DPreview
import com.example.ui.components.WeaponPreviewGraphic
import com.example.ui.components.parseSafeColor
import java.util.Locale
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

@Composable
fun WeaponsArsenalScreen(
    primaryWeaponId: String,
    secondaryWeaponId: String,
    onEquip: (primaryId: String, secondaryId: String) -> Unit,
    onBack: () -> Unit
) {
    var primary by remember(primaryWeaponId) { mutableStateOf(WeaponsCatalog.byId(primaryWeaponId).id) }
    var secondary by remember(secondaryWeaponId) { mutableStateOf(WeaponsCatalog.byId(secondaryWeaponId).id) }
    var selectedCategory by remember { mutableStateOf<WeaponCategory?>(null) }
    var focused by remember { mutableStateOf(WeaponsCatalog.byId(primaryWeaponId)) }

    val displayedWeapons = remember(selectedCategory) {
        if (selectedCategory == null) WeaponsCatalog.allWeapons
        else WeaponsCatalog.byCategory(selectedCategory!!)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .safeDrawingPadding()
    ) {
        TacticalTopBar(
            title = "الأسلحة المعتمدة في المباراة (سلاحان فقط)",
            subtitle = "المباراة النشطة تعتمد الرشاش الآلي (30/120) والمسدس العادي (12/48) فقط • اسحب 360° للمعاينة",
            onBack = onBack,
            trailing = {
                TacticalPrimaryButton(
                    text = "حفظ التجهيز",
                    icon = Icons.Default.Save,
                    onClick = { onEquip(primary, secondary) },
                    modifier = Modifier.testTag("weapons_save_button")
                )
            }
        )

        // Category Filter Row
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                val active = selectedCategory == null
                Surface(
                    color = if (active) DarkEmerald else GunmetalCard,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.5.dp, if (active) TacticalGold else SteelBorder),
                    modifier = Modifier
                        .height(48.dp)
                        .clickable { selectedCategory = null }
                        .testTag("weapon_cat_all")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                        Text("الكل (13)", style = MaterialTheme.typography.labelLarge, color = if (active) TacticalGold else PureWhite)
                    }
                }
            }
            items(WeaponCategory.entries, key = { it.wireValue }) { cat ->
                val active = selectedCategory == cat
                Surface(
                    color = if (active) DarkEmerald else GunmetalCard,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.5.dp, if (active) TacticalGold else SteelBorder),
                    modifier = Modifier
                        .height(48.dp)
                        .clickable { selectedCategory = cat }
                        .testTag("weapon_cat_${cat.wireValue}")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(cat.labelAr, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = if (active) TacticalGold else PureWhite)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LazyColumn(
                modifier = Modifier.weight(0.46f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(displayedWeapons, key = { it.id }) { weapon ->
                    val isPrimary = primary == weapon.id
                    val isSecondary = secondary == weapon.id
                    val selected = focused.id == weapon.id
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { focused = weapon }
                            .testTag("weapon_card_${weapon.id}"),
                        color = if (selected) GunmetalCard else CharcoalSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) TacticalGold else SteelBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            WeaponPreviewGraphic(weapon, Modifier.width(86.dp).height(48.dp))
                            Column(Modifier.weight(1f)) {
                                Text(weapon.nameAr, style = MaterialTheme.typography.titleMedium, color = PureWhite, maxLines = 1)
                                Text(weapon.category.shortAr + " • " + weapon.nameEn, fontFamily = ChakraPetchFontFamily, fontSize = 10.sp, color = MutedSilver, maxLines = 1)
                            }
                            if (weapon.id == WeaponsCatalog.MATCH_PRIMARY_ID) StatusPill("رسمي 1", HealthGreen, dotVisible = false)
                            if (weapon.id == WeaponsCatalog.MATCH_SECONDARY_ID) StatusPill("رسمي 2", HealthGreen, dotVisible = false)
                            if (isPrimary) StatusPill("أساسي", TacticalGold, dotVisible = false)
                            if (isSecondary) StatusPill("ثانوي", IceBlueGloo, dotVisible = false)
                        }
                    }
                }
            }

            // Focused Weapon Interactive 3D Preview & Specs
            Surface(
                modifier = Modifier.weight(0.54f).fillMaxHeight(),
                color = CharcoalSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, TacticalGold.copy(alpha = 0.7f))
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.fillMaxWidth().height(132.dp)) {
                        Weapon3DPreview(
                            weapon = focused,
                            interactive = true,
                            autoRotate = true,
                            modifier = Modifier.fillMaxSize().testTag("weapon_3d_preview")
                        )
                        StatusPill(
                            text = "اسحب للتدوير 360°",
                            color = HealthGreen,
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(focused.nameAr, style = MaterialTheme.typography.headlineMedium, color = TacticalGold)
                            Text("${focused.typeAr} • ${focused.nameEn}", style = MaterialTheme.typography.labelSmall, color = HealthGreen)
                        }
                        StatusPill("${focused.rangeMeters} م", focused.accentColor, dotVisible = false)
                    }
                    Text(focused.descriptionAr, style = MaterialTheme.typography.bodyMedium, color = MutedSilver)

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(focused.fireMode.labelAr, TacticalGold, dotVisible = false)
                        StatusPill("الرأس ×${String.format(Locale.ROOT, "%.1f", focused.headshotMultiplier)}", DangerRed, dotVisible = false)
                        if (focused.isSniper) {
                            StatusPill("منظار x${focused.scopeZoom.toInt()}", IceBlueGloo, dotVisible = false)
                        }
                    }
                    StatBarRow("الضرر", "${focused.damage}", focused.damage / 130f, DangerRed)
                    val rpm = (60_000L / focused.fireRateMs.coerceAtLeast(1L)).toInt()
                    StatBarRow("السرعة", "$rpm", rpm / 700f, TacticalGold)
                    StatBarRow("المدى", "${focused.rangeMeters}م", focused.rangeMeters / 90f, IceBlueGloo)
                    StatBarRow("الدقة", "${focused.accuracy}%", focused.accuracy / 100f, HealthGreen)
                    val reloadSec = String.format(Locale.ROOT, "%.1fث", focused.reloadTimeMs / 1000f)
                    StatBarRow("التلقيم", reloadSec, (1f - (focused.reloadTimeMs / 3800f)).coerceIn(0.1f, 1f), MutedSilver)
                    StatBarRow("المخزن", "${focused.magSize}/${focused.reserveMax}", focused.magSize / 100f, HealthGreen)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TacticalPrimaryButton(
                            text = "صوت الإطلاق",
                            icon = Icons.Default.GraphicEq,
                            containerColor = GunmetalCard,
                            borderColor = HealthGreen,
                            onClick = { TacticalSfx.playWeaponFire(focused.sfxProfile, true) },
                            modifier = Modifier.weight(1f).testTag("weapon_sfx_fire_btn")
                        )
                        TacticalPrimaryButton(
                            text = "صوت التلقيم",
                            icon = Icons.Default.GraphicEq,
                            containerColor = GunmetalCard,
                            borderColor = IceBlueGloo,
                            onClick = { TacticalSfx.playWeaponReload(focused.sfxProfile, true) },
                            modifier = Modifier.weight(1f).testTag("weapon_sfx_reload_btn")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TacticalPrimaryButton(
                            text = if (primary == focused.id) "مجهّز كأساسي" else "تعيين كأساسي",
                            onClick = { primary = focused.id },
                            modifier = Modifier.weight(1f).testTag("weapon_equip_primary")
                        )
                        TacticalPrimaryButton(
                            text = if (secondary == focused.id) "مجهّز كثانوي" else "تعيين كثانوي",
                            containerColor = GunmetalCard,
                            borderColor = IceBlueGloo,
                            onClick = { secondary = focused.id },
                            modifier = Modifier.weight(1f).testTag("weapon_equip_secondary")
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileCustomizationScreen(
    profile: UserProfile,
    isBusy: Boolean,
    onSave: (avatarId: String, frameId: String, nameColorHex: String, mode: MovementMode) -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    var avatar by remember(profile.avatarId) { mutableStateOf(profile.avatarId) }
    var frame by remember(profile.frameId) { mutableStateOf(profile.frameId) }
    var colorHex by remember(profile.nameColorHex) { mutableStateOf(profile.nameColorHex) }
    var movementMode by remember(profile.movementMode) { mutableStateOf(MovementMode.fromWire(profile.movementMode)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .safeDrawingPadding()
    ) {
        TacticalTopBar(
            title = "الملف الشخصي والتخصيص",
            subtitle = "معاينة فورية قبل الحفظ على الخادم",
            onBack = onBack,
            trailing = {
                TacticalPrimaryButton(
                    text = "تسجيل الخروج",
                    icon = Icons.AutoMirrored.Filled.Logout,
                    containerColor = DangerRed.copy(alpha = 0.25f),
                    borderColor = DangerRed,
                    onClick = onSignOut,
                    modifier = Modifier.testTag("sign_out_button")
                )
            }
        )
        Row(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                modifier = Modifier.weight(0.40f).fillMaxHeight(),
                color = GunmetalCard,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, TacticalGold)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    TacticalAvatarBadge(avatar, frame, size = 90.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(profile.username, style = MaterialTheme.typography.headlineMedium, color = parseSafeColor(colorHex))
                    Text("المستوى ${profile.level} • XP ${profile.xp}", fontFamily = ChakraPetchFontFamily, color = TacticalGold)
                    Spacer(Modifier.height(6.dp))
                    Text("الانتصارات: ${profile.wins} • أفضل نتيجة: ${profile.bestScore}", style = MaterialTheme.typography.bodyMedium, color = MutedSilver)
                    Spacer(Modifier.height(16.dp))
                    TacticalPrimaryButton(
                        text = if (isBusy) "جاري الحفظ..." else "حفظ التخصيصات",
                        icon = Icons.Default.Save,
                        enabled = !isBusy,
                        onClick = { onSave(avatar, frame, colorHex, movementMode) },
                        modifier = Modifier.fillMaxWidth().testTag("profile_save_button")
                    )
                }
            }

            Surface(
                modifier = Modifier.weight(0.60f).fillMaxHeight(),
                color = CharcoalSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, SteelBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("الصورة الشخصية", style = MaterialTheme.typography.labelLarge, color = TacticalGold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        WeaponsCatalog.avatars.forEach { av ->
                            TacticalAvatarBadge(
                                avatarId = av.id,
                                frameId = if (avatar == av.id) frame else "steel_matte",
                                size = 50.dp,
                                modifier = Modifier.clickable { avatar = av.id }
                            )
                        }
                    }

                    Text("الإطار", style = MaterialTheme.typography.labelLarge, color = TacticalGold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WeaponsCatalog.frames.forEach { fr ->
                            Surface(
                                color = if (frame == fr.id) fr.color.copy(alpha = 0.25f) else GunmetalCard,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.5.dp, if (frame == fr.id) fr.color else SteelBorder),
                                modifier = Modifier.clickable { frame = fr.id }
                            ) {
                                Text(fr.labelAr.removePrefix("إطار "), style = MaterialTheme.typography.labelSmall, color = PureWhite, modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp))
                            }
                        }
                    }

                    Text("لون الاسم", style = MaterialTheme.typography.labelLarge, color = TacticalGold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        WeaponsCatalog.nameColors.forEach { (hex, label) ->
                            val c = parseSafeColor(hex)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(if (colorHex == hex) 3.dp else 1.dp, PureWhite, CircleShape)
                                    .clickable { colorHex = hex }
                            )
                        }
                    }

                    Text("نمط الحركة المفضل", style = MaterialTheme.typography.labelLarge, color = TacticalGold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MovementMode.entries.forEach { m ->
                            Surface(
                                color = if (movementMode == m) DarkEmerald else GunmetalCard,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.5.dp, if (movementMode == m) TacticalGold else SteelBorder),
                                modifier = Modifier.weight(1f).clickable { movementMode = m }
                            ) {
                                Text(m.labelAr, style = MaterialTheme.typography.labelLarge, color = PureWhite, modifier = Modifier.padding(12.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StatsScreen(
    profile: UserProfile,
    history: List<MatchHistoryEntry>,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .safeDrawingPadding()
    ) {
        TacticalTopBar(title = "الإحصائيات وسجل المباريات", subtitle = "بيانات محفوظة على الخادم Cloud Firestore", onBack = onBack)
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
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatKpiBox("المباريات", "${profile.totalMatches}", PureWhite, Modifier.weight(1f))
                        StatKpiBox("الفوز", "${profile.wins}", HealthGreen, Modifier.weight(1f))
                        StatKpiBox("الخسارة", "${profile.losses}", DangerRed, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatKpiBox("الجولات", "${profile.roundsPlayed}", IceBlueGloo, Modifier.weight(1f))
                        StatKpiBox("أفضل نتيجة", "${profile.bestScore}", TacticalGold, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatKpiBox("نقاط الأداء", "${profile.performancePoints}", TacticalGold, Modifier.weight(1f))
                        StatKpiBox("المستوى", "LVL ${profile.level}", HealthGreen, Modifier.weight(1f))
                    }
                }
            }

            Surface(
                modifier = Modifier.weight(0.55f).fillMaxHeight(),
                color = CharcoalSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, SteelBorder)
            ) {
                if (history.isEmpty()) {
                    TacticalEmptyState(
                        icon = Icons.Default.BarChart,
                        title = "لا توجد مباريات سابقة",
                        subtitle = "أكمل أول مباراة AR لتظهر نتائجك وإحصائياتك هنا"
                    )
                } else {
                    LazyColumn(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(history, key = { it.docId }) { m ->
                            Surface(
                                color = GunmetalCard,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (m.won) HealthGreen.copy(alpha = 0.6f) else DangerRed.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("${if (m.won) "انتصار" else "خسارة"} • ${m.formation} (${m.roomCode})", style = MaterialTheme.typography.titleMedium, color = if (m.won) HealthGreen else DangerRed)
                                        Text("إقصاءات: ${m.eliminations} • ضرر: ${m.damageDealt}", style = MaterialTheme.typography.labelSmall, color = MutedSilver)
                                    }
                                    Text("${m.score} pts", fontFamily = ChakraPetchFontFamily, fontWeight = FontWeight.Bold, color = TacticalGold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatKpiBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = GunmetalCard,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, SteelBorder)
    ) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontFamily = ChakraPetchFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MutedSilver)
        }
    }
}

@Composable
fun SettingsScreen(
    settings: GameSettings,
    onUpdate: ((GameSettings) -> GameSettings) -> Unit,
    onReplayTutorial: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    val hasCamera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val hasLoc = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .safeDrawingPadding()
    ) {
        TacticalTopBar(title = "الإعدادات والخصوصية", subtitle = "تخصيص التصويب والصوت والرسومات والصلاحيات", onBack = onBack)
        Row(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Controls, Aim, Audio
            Surface(
                modifier = Modifier.weight(0.52f).fillMaxHeight(),
                color = CharcoalSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, SteelBorder)
            ) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SliderSetting("حساسية التصويب", settings.aimSensitivity, 0.4f..2.0f, "${String.format(Locale.ROOT, "%.1f", settings.aimSensitivity)}x") {
                        onUpdate { s -> s.copy(aimSensitivity = it) }
                    }
                    SliderSetting("حجم نقطة التصويب", settings.reticleSize, 0.6f..1.8f, "${String.format(Locale.ROOT, "%.1f", settings.reticleSize)}x") {
                        onUpdate { s -> s.copy(reticleSize = it) }
                    }
                    SliderSetting("مستوى صوت اللعبة", settings.sfxVolume, 0f..1f, "${(settings.sfxVolume * 100).toInt()}%") {
                        onUpdate { s -> s.copy(sfxVolume = it) }
                    }
                    SliderSetting("صوت المحادثة", settings.voiceVolume, 0f..1f, "${(settings.voiceVolume * 100).toInt()}%") {
                        onUpdate { s -> s.copy(voiceVolume = it) }
                    }
                    SliderSetting("حجم أزرار التحكم", settings.buttonScale, 0.8f..1.35f, "${(settings.buttonScale * 100).toInt()}%") {
                        onUpdate { s -> s.copy(buttonScale = it) }
                    }
                    ToggleSetting("الانحناء التلقائي بالمستشعرات", settings.sensorCrouchEnabled) {
                        onUpdate { s -> s.copy(sensorCrouchEnabled = it) }
                    }
                    if (settings.sensorCrouchEnabled) {
                        SliderSetting(
                            "حساسية استشعار الانحناء",
                            settings.crouchSensitivity,
                            0.6f..1.8f,
                            "${String.format(Locale.ROOT, "%.1f", settings.crouchSensitivity)}x"
                        ) {
                            onUpdate { s -> s.copy(crouchSensitivity = it) }
                        }
                    }
                    ToggleSetting("بديل الانحناء (عند غياب المستشعر)", settings.fallbackCrouchToggleEnabled) {
                        onUpdate { s -> s.copy(fallbackCrouchToggleEnabled = it) }
                    }
                    ToggleSetting("عرض نصائح اللعب بالواجهة", settings.showHudTips) {
                        onUpdate { s -> s.copy(showHudTips = it) }
                    }
                    ToggleSetting("الاهتزاز والمؤثرات الحسية", settings.vibrationEnabled) {
                        onUpdate { s -> s.copy(vibrationEnabled = it) }
                    }
                    ToggleSetting("تقليل الاهتزاز ومؤثرات تلقي الضرر", settings.reduceDamageEffects) {
                        onUpdate { s -> s.copy(reduceDamageEffects = it) }
                    }
                    TacticalPrimaryButton(
                        text = "إعادة عرض الدليل التفاعلي (10 خطوات)",
                        icon = Icons.Default.Replay,
                        containerColor = GunmetalCard,
                        borderColor = TacticalGold,
                        onClick = onReplayTutorial,
                        modifier = Modifier.fillMaxWidth().testTag("settings_replay_tutorial_btn")
                    )
                }
            }

            // Graphics, Movement, Permissions, Privacy
            Surface(
                modifier = Modifier.weight(0.48f).fillMaxHeight(),
                color = CharcoalSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, SteelBorder)
            ) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("جودة الرسومات", style = MaterialTheme.typography.labelLarge, color = TacticalGold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GraphicsQuality.entries.forEach { q ->
                            Surface(
                                color = if (settings.graphicsQuality == q) DarkEmerald else GunmetalCard,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (settings.graphicsQuality == q) TacticalGold else SteelBorder),
                                modifier = Modifier.weight(1f).clickable { onUpdate { it.copy(graphicsQuality = q) } }
                            ) {
                                Box(Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
                                    Text(q.labelAr, style = MaterialTheme.typography.labelSmall, color = PureWhite)
                                }
                            }
                        }
                    }

                    Text("جودة المؤثرات", style = MaterialTheme.typography.labelLarge, color = TacticalGold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GraphicsQuality.entries.forEach { q ->
                            Surface(
                                color = if (settings.effectsQuality == q) DarkEmerald else GunmetalCard,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (settings.effectsQuality == q) TacticalGold else SteelBorder),
                                modifier = Modifier.weight(1f).clickable { onUpdate { it.copy(effectsQuality = q) } }
                            ) {
                                Box(Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
                                    Text(q.labelAr, style = MaterialTheme.typography.labelSmall, color = PureWhite)
                                }
                            }
                        }
                    }

                    Text("نمط الحركة", style = MaterialTheme.typography.labelLarge, color = TacticalGold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MovementMode.entries.forEach { m ->
                            Surface(
                                color = if (settings.movementMode == m) DarkEmerald else GunmetalCard,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (settings.movementMode == m) TacticalGold else SteelBorder),
                                modifier = Modifier.weight(1f).clickable { onUpdate { it.copy(movementMode = m) } }
                            ) {
                                Box(Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
                                    Text(m.labelAr, style = MaterialTheme.typography.labelSmall, color = PureWhite)
                                }
                            }
                        }
                    }

                    Text("الصلاحيات والخصوصية", style = MaterialTheme.typography.labelLarge, color = TacticalGold)
                    PermissionRow("الكاميرا الخلفية", hasCamera, Icons.Default.CameraAlt) {
                        permLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                    }
                    PermissionRow("الموقع (أثناء المباراة فقط)", hasLoc, Icons.Default.GpsFixed) {
                        permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    }
                    PermissionRow("الميكروفون (المحادثة الصوتية)", hasMic, Icons.Default.Mic) {
                        permLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(GunmetalCard, RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = HealthGreen, modifier = Modifier.size(18.dp))
                        Text(
                            "معالجة اكتشاف الجسم محلية بالكامل داخل الهاتف — لا تُحفظ أو تُرفع أي صور أو فيديو، ولا يتم تتبع الموقع في الخلفية.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSilver
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SliderSetting(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = PureWhite)
            Text(valueLabel, fontFamily = ChakraPetchFontFamily, fontSize = 12.sp, color = TacticalGold)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = TacticalGold, activeTrackColor = HealthGreen)
        )
    }
}

@Composable
private fun ToggleSetting(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = PureWhite)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = TacticalGold, checkedTrackColor = DarkEmerald)
        )
    }
}

@Composable
private fun PermissionRow(
    label: String,
    granted: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onRequest: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(GunmetalCard, RoundedCornerShape(8.dp))
            .clickable(enabled = !granted, onClick = onRequest)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = if (granted) HealthGreen else TacticalGold, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = PureWhite)
        }
        StatusPill(if (granted) "مفعّل" else "طلب إذن", if (granted) HealthGreen else TacticalGold, dotVisible = false)
    }
}
