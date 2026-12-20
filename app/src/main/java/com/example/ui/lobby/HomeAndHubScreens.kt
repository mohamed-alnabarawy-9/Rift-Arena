package com.example.ui.lobby

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.FriendEntry
import com.example.data.model.GlobalPlayerStats
import com.example.data.model.Invite
import com.example.data.model.PlayerCard
import com.example.data.model.PlayerPresenceStatus
import com.example.data.model.UserProfile
import com.example.data.model.WeaponsCatalog
import com.example.ui.components.StatusPill
import com.example.ui.components.TacticalAvatarBadge
import com.example.ui.components.TacticalEmptyState
import com.example.ui.components.TacticalPrimaryButton
import com.example.ui.components.TacticalTopBar
import com.example.ui.components.Weapon3DPreview
import com.example.ui.components.parseSafeColor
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
import com.example.viewmodel.AppScreen

@Composable
fun HomeLobbyScreen(
    profile: UserProfile,
    pendingInvitesCount: Int,
    globalStats: GlobalPlayerStats = GlobalPlayerStats(),
    arSupportLabel: String,
    arCompatible: Boolean,
    onNavigate: (AppScreen) -> Unit
) {
    val primaryWeapon = remember(profile.primaryWeaponId) { WeaponsCatalog.byId(profile.primaryWeaponId) }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        Image(
            painter = painterResource(id = R.drawable.img_hero_arena),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(ObsidianBlack.copy(alpha = 0.85f), ObsidianBlack.copy(alpha = 0.45f), ObsidianBlack.copy(alpha = 0.92f))
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Tactical Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CharcoalSurface.copy(alpha = 0.88f), RoundedCornerShape(12.dp))
                    .border(1.dp, SteelBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Player Identity Card
                Row(
                    modifier = Modifier
                        .clickable { onNavigate(AppScreen.PROFILE) }
                        .testTag("home_profile_chip"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TacticalAvatarBadge(avatarId = profile.avatarId, frameId = profile.frameId, size = 44.dp)
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = profile.username,
                                style = MaterialTheme.typography.titleMedium,
                                color = parseSafeColor(profile.nameColorHex, PureWhite),
                                maxLines = 1
                            )
                            Text(
                                text = "LVL ${profile.level}",
                                fontFamily = ChakraPetchFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = TacticalGold,
                                modifier = Modifier
                                    .background(TacticalGold.copy(alpha = 0.14f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(7.dp).background(HealthGreen, CircleShape))
                            Text("متصل • جاهز للقتال", style = MaterialTheme.typography.labelSmall, color = MutedSilver)
                        }
                    }
                }

                // Brand Center
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(id = R.string.app_name),
                            fontFamily = ChakraPetchFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp,
                            color = TacticalGold
                        )
                        Text(
                            text = stringResource(id = R.string.app_name_ar),
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSilver
                        )
                    }
                    StatusPill(
                        text = if (arCompatible) "AR جاهز" else "وضع المستشعرات",
                        color = if (arCompatible) HealthGreen else TacticalGold
                    )
                }

                // Right Utility Icons (Notifications, Stats, Settings)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onNavigate(AppScreen.INVITES) },
                        modifier = Modifier.testTag("home_invites_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (pendingInvitesCount > 0) {
                                    Badge(containerColor = DangerRed) {
                                        Text("$pendingInvitesCount", fontSize = 10.sp)
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Default.Notifications, contentDescription = "الدعوات والإشعارات", tint = TacticalGold)
                        }
                    }
                    IconButton(
                        onClick = { onNavigate(AppScreen.STATS) },
                        modifier = Modifier.testTag("home_stats_button")
                    ) {
                        Icon(Icons.Default.BarChart, contentDescription = "الإحصائيات", tint = PureWhite)
                    }
                    IconButton(
                        onClick = { onNavigate(AppScreen.SETTINGS) },
                        modifier = Modifier.testTag("home_settings_button")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "الإعدادات", tint = PureWhite)
                    }
                }
            }

            // Middle Hero Action Grid
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Primary Actions Column (Left in RTL = Right side visually)
                Column(
                    modifier = Modifier.weight(0.56f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Big PLAY Banner Card
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clickable { onNavigate(AppScreen.MODE_SELECT) }
                            .testTag("home_play_button"),
                        color = Color.Transparent,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(2.dp, TacticalGold)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(DarkEmerald.copy(alpha = 0.92f), CharcoalSurface.copy(alpha = 0.85f))
                                    )
                                )
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("ابدأ المعركة الآن", style = MaterialTheme.typography.headlineMedium, color = TacticalGold)
                                    Text(
                                        "مباريات الفرق (1×1 حتى 6×6) • باتل رويال • ساحة AR حقيقية",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = PureWhite
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(arSupportLabel, style = MaterialTheme.typography.labelSmall, color = MutedSilver)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .background(TacticalGold, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "العب", tint = ObsidianBlack, modifier = Modifier.size(34.dp))
                                }
                            }
                        }
                    }

                    // Secondary Match Actions Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HomeActionTile(
                            title = "إنشاء غرفة خاصة",
                            subtitle = "أصدقاء فقط",
                            icon = Icons.Default.AddCircle,
                            accent = TacticalGold,
                            onClick = { onNavigate(AppScreen.CREATE_ROOM) },
                            modifier = Modifier.weight(1f).testTag("home_create_room_button")
                        )
                        HomeActionTile(
                            title = "انضمام برمز",
                            subtitle = "غرفة صديق",
                            icon = Icons.Default.Key,
                            accent = IceBlueGloo,
                            onClick = { onNavigate(AppScreen.JOIN_ROOM) },
                            modifier = Modifier.weight(1f).testTag("home_join_room_button")
                        )
                        HomeActionTile(
                            title = "الأصدقاء المتصلون",
                            subtitle = "دعوات مباشرة",
                            icon = Icons.Default.Group,
                            accent = HealthGreen,
                            onClick = { onNavigate(AppScreen.FRIENDS) },
                            modifier = Modifier.weight(1f).testTag("home_friends_quick_button")
                        )
                    }
                }

                // Right Tactical Arsenal & Social Column
                Column(
                    modifier = Modifier.weight(0.44f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Equipped Primary Weapon Snapshot
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clickable { onNavigate(AppScreen.WEAPONS) }
                            .testTag("home_weapons_button"),
                        color = GunmetalCard.copy(alpha = 0.90f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, TacticalGold.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("السلاح الأساسي", style = MaterialTheme.typography.labelSmall, color = TacticalGold)
                                Text(primaryWeapon.nameAr, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                Text(primaryWeapon.nameEn, fontFamily = ChakraPetchFontFamily, fontSize = 11.sp, color = MutedSilver)
                                Spacer(Modifier.height(4.dp))
                                Text("تخصيص الترسانة • 13 سلاحًا (4 فئات)", style = MaterialTheme.typography.labelSmall, color = HealthGreen)
                            }
                            Weapon3DPreview(
                                weapon = primaryWeapon,
                                interactive = false,
                                autoRotate = true,
                                modifier = Modifier.width(126.dp).height(70.dp)
                            )
                        }
                    }

                    // Bottom Mini Grid: Friends / Profile / Stats / Updates 2027
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactNavCard("الأصدقاء", Icons.Default.Group, onClick = { onNavigate(AppScreen.FRIENDS) }, modifier = Modifier.weight(1f).testTag("home_friends_button"))
                        CompactNavCard("الملف", Icons.Default.Person, onClick = { onNavigate(AppScreen.PROFILE) }, modifier = Modifier.weight(1f))
                        CompactNavCard("الدعوات", Icons.Default.Mail, badgeCount = pendingInvitesCount, onClick = { onNavigate(AppScreen.INVITES) }, modifier = Modifier.weight(1f))
                        CompactNavCard("تحديث 2027", Icons.Default.Update, accent = TacticalGold, onClick = { onNavigate(AppScreen.UPDATES) }, modifier = Modifier.weight(1f).testTag("home_updates_button"))
                    }
                }
            }

            // Footer Stats Strip (includes global registered players count & user rank)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianBlack.copy(alpha = 0.78f), RoundedCornerShape(8.dp))
                    .border(1.dp, TacticalGold.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "المباريات: ${profile.totalMatches}  •  الانتصارات: ${profile.wins}  •  النقاط: ${profile.performancePoints}",
                    fontFamily = ChakraPetchFontFamily,
                    fontSize = 11.sp,
                    color = MutedSilver
                )
                val globalLabel = if (globalStats.totalRegisteredPlayers > 0L) {
                    "${stringResource(id = R.string.registered_players_label)}: ${globalStats.totalRegisteredPlayers}" +
                        if (globalStats.userRank > 0L) "  •  ترتيبك: #${globalStats.userRank}" else ""
                } else {
                    "منظور FPS • انحناء بالاستشعار • RTL"
                }
                Text(
                    text = globalLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = TacticalGold,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun HomeActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(78.dp)
            .clickable(onClick = onClick),
        color = GunmetalCard.copy(alpha = 0.92f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(4.dp))
            Text(title, style = MaterialTheme.typography.labelLarge, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MutedSilver, maxLines = 1)
        }
    }
}

@Composable
private fun CompactNavCard(
    label: String,
    icon: ImageVector,
    accent: Color = PureWhite,
    badgeCount: Int = 0,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(64.dp)
            .clickable(onClick = onClick),
        color = CharcoalSurface.copy(alpha = 0.92f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, SteelBorder)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            BadgedBox(
                badge = {
                    if (badgeCount > 0) {
                        Badge(containerColor = DangerRed) { Text("$badgeCount", fontSize = 9.sp) }
                    }
                }
            ) {
                Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(3.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun FriendsScreen(
    myProfile: UserProfile,
    friends: List<FriendEntry>,
    incomingInvites: List<Invite> = emptyList(),
    sentInvites: List<Invite> = emptyList(),
    friendStatuses: Map<String, String> = emptyMap(),
    searchResult: PlayerCard?,
    searchFeedback: String?,
    onSearch: (String) -> Unit,
    onAddFriend: (String) -> Unit,
    onRespondInvite: (Invite, Boolean) -> Unit = { _, _ -> },
    onRemoveFriend: (String) -> Unit,
    onInviteFriendToRoom: ((String) -> Unit)?,
    onBack: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf(0) } // 0=Friends, 1=Incoming, 2=Sent
    val incomingFriendRequests = remember(incomingInvites) {
        incomingInvites.filter { it.type == "FRIEND_REQUEST" }
    }
    val sentFriendRequests = remember(sentInvites) {
        sentInvites.filter { it.type == "FRIEND_REQUEST" }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .safeDrawingPadding()
    ) {
        TacticalTopBar(
            title = "الأصدقاء والطلبات",
            subtitle = "حالة مباشرة للأصدقاء • تحديث فوري من Firestore",
            onBack = onBack
        )
        Row(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Search Column
            Surface(
                modifier = Modifier.weight(0.40f).fillMaxHeight(),
                color = CharcoalSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SteelBorder)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("إضافة صديق بالاسم الفريد", style = MaterialTheme.typography.titleMedium, color = TacticalGold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it.take(30) },
                            placeholder = { Text("اكتب اسم اللاعب...") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = TacticalGold,
                                unfocusedBorderColor = SteelBorder,
                                focusedTextColor = PureWhite,
                                unfocusedTextColor = PureWhite
                            ),
                            modifier = Modifier.weight(1f).testTag("friend_search_input")
                        )
                        IconButton(
                            onClick = { onSearch(query) },
                            modifier = Modifier
                                .size(48.dp)
                                .background(DarkEmerald, RoundedCornerShape(8.dp))
                                .border(1.dp, TacticalGold, RoundedCornerShape(8.dp))
                                .testTag("friend_search_button")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "بحث", tint = PureWhite)
                        }
                    }

                    if (!searchFeedback.isNullOrBlank()) {
                        Text(searchFeedback, style = MaterialTheme.typography.bodyMedium, color = MutedSilver)
                    }

                    if (searchResult != null) {
                        Surface(
                            color = GunmetalCard,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, TacticalGold)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TacticalAvatarBadge(searchResult.avatarId, searchResult.frameId, size = 44.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(searchResult.username, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                    Text("المستوى ${searchResult.level} • انتصارات ${searchResult.wins}", style = MaterialTheme.typography.labelSmall, color = MutedSilver)
                                }
                                TacticalPrimaryButton(
                                    text = "إضافة",
                                    icon = Icons.Default.PersonAdd,
                                    onClick = { onAddFriend(searchResult.userId) },
                                    modifier = Modifier.testTag("friend_add_button")
                                )
                            }
                        }
                    }
                }
            }

            // Tabbed Friends / Incoming / Sent Panel
            Surface(
                modifier = Modifier.weight(0.60f).fillMaxHeight(),
                color = CharcoalSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SteelBorder)
            ) {
                Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FriendTabButton(
                            label = "الأصدقاء (${friends.size})",
                            active = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            modifier = Modifier.weight(1f).testTag("friends_tab_list")
                        )
                        FriendTabButton(
                            label = "الواردة (${incomingFriendRequests.size})",
                            active = selectedTab == 1,
                            badgeHighlight = incomingFriendRequests.isNotEmpty(),
                            onClick = { selectedTab = 1 },
                            modifier = Modifier.weight(1f).testTag("friends_tab_incoming")
                        )
                        FriendTabButton(
                            label = "المرسلة (${sentFriendRequests.size})",
                            active = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            modifier = Modifier.weight(1f).testTag("friends_tab_sent")
                        )
                    }

                    when (selectedTab) {
                        0 -> {
                            if (friends.isEmpty()) {
                                TacticalEmptyState(
                                    icon = Icons.Default.Group,
                                    title = "لا يوجد أصدقاء بعد",
                                    subtitle = "ابحث عن أصدقائك باسمهم الفريد وأضفهم للعب سويًا في نفس الساحة"
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(friends, key = { it.friendUid }) { friend ->
                                        val presence = PlayerPresenceStatus.fromWire(friendStatuses[friend.friendUid] ?: friend.status)
                                        val statusColor = when (presence) {
                                            PlayerPresenceStatus.ONLINE -> HealthGreen
                                            PlayerPresenceStatus.IN_ROOM -> TacticalGold
                                            PlayerPresenceStatus.IN_MATCH -> IceBlueGloo
                                            PlayerPresenceStatus.OFFLINE -> MutedSilver
                                        }
                                        val canQuickInvite = onInviteFriendToRoom != null &&
                                            (presence == PlayerPresenceStatus.ONLINE || presence == PlayerPresenceStatus.IN_ROOM)
                                        Surface(
                                            color = GunmetalCard,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                TacticalAvatarBadge(friend.friendAvatarId, "emerald_ops", size = 40.dp)
                                                Column(Modifier.weight(1f)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Box(
                                                            Modifier
                                                                .size(8.dp)
                                                                .background(statusColor, CircleShape)
                                                        )
                                                        Text(friend.friendUsername, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                                    }
                                                    Text(
                                                        text = "المستوى ${friend.friendLevel} • ${presence.labelAr}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = statusColor
                                                    )
                                                }
                                                if (onInviteFriendToRoom != null) {
                                                    TacticalPrimaryButton(
                                                        text = "دعوة",
                                                        enabled = canQuickInvite || presence == PlayerPresenceStatus.OFFLINE,
                                                        onClick = { onInviteFriendToRoom(friend.friendUid) },
                                                        modifier = Modifier.testTag("friend_invite_${friend.friendUid}")
                                                    )
                                                }
                                                IconButton(onClick = { onRemoveFriend(friend.friendUid) }) {
                                                    Icon(Icons.Default.Delete, contentDescription = "حذف صديق", tint = DangerRed)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        1 -> {
                            if (incomingFriendRequests.isEmpty()) {
                                TacticalEmptyState(
                                    icon = Icons.Default.Mail,
                                    title = "لا توجد طلبات واردة",
                                    subtitle = "ستظهر هنا طلبات الصداقة فور إرسالها إليك"
                                )
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(incomingFriendRequests, key = { it.docId }) { inv ->
                                        Surface(
                                            color = GunmetalCard,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, TacticalGold.copy(alpha = 0.65f))
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                TacticalAvatarBadge(inv.fromAvatarId, "gold_hex", size = 40.dp)
                                                Column(Modifier.weight(1f)) {
                                                    Text(inv.fromUsername, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                                    Text("يرغب في إضافتك كصديق", style = MaterialTheme.typography.labelSmall, color = MutedSilver)
                                                }
                                                TacticalPrimaryButton(text = "قبول", icon = Icons.Default.Check, onClick = { onRespondInvite(inv, true) })
                                                IconButton(
                                                    onClick = { onRespondInvite(inv, false) },
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .background(DangerRed.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                                                ) {
                                                    Icon(Icons.Default.Close, contentDescription = "رفض", tint = DangerRed)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            if (sentFriendRequests.isEmpty()) {
                                TacticalEmptyState(
                                    icon = Icons.Default.PersonAdd,
                                    title = "لا توجد طلبات مرسلة",
                                    subtitle = "ابحث عن أصدقائك وأرسل لهم طلب صداقة لمتابعة حالته هنا"
                                )
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(sentFriendRequests, key = { it.docId }) { inv ->
                                        val label = when (inv.status) {
                                            "ACCEPTED" -> "تم القبول"
                                            "REJECTED" -> "مرفوض"
                                            else -> "بانتظار الرد"
                                        }
                                        val color = when (inv.status) {
                                            "ACCEPTED" -> HealthGreen
                                            "REJECTED" -> DangerRed
                                            else -> TacticalGold
                                        }
                                        Surface(
                                            color = GunmetalCard,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, color.copy(alpha = 0.5f))
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column {
                                                    Text("طلب صداقة #${inv.toUid.take(8)}", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                                    Text("تتم مزامنة القبول تلقائيًا في قائمة الأصدقاء", style = MaterialTheme.typography.labelSmall, color = MutedSilver)
                                                }
                                                StatusPill(label, color)
                                            }
                                        }
                                    }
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
private fun FriendTabButton(
    label: String,
    active: Boolean,
    badgeHighlight: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.height(48.dp).clickable(onClick = onClick),
        color = if (active) DarkEmerald else GunmetalCard,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            width = if (active || badgeHighlight) 1.5.dp else 1.dp,
            color = when {
                active -> TacticalGold
                badgeHighlight -> DangerRed
                else -> SteelBorder
            }
        )
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                color = if (active) TacticalGold else PureWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun InvitesInboxScreen(
    invites: List<Invite>,
    onRespond: (Invite, Boolean) -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .safeDrawingPadding()
    ) {
        TacticalTopBar(title = "صندوق الدعوات والإشعارات", subtitle = "طلبات الصداقة ودعوات الغرف النشطة", onBack = onBack)
        if (invites.isEmpty()) {
            TacticalEmptyState(
                icon = Icons.Default.Notifications,
                title = "الصندوق فارغ",
                subtitle = "ستظهر هنا طلبات الصداقة ودعوات المباريات من أصدقائك فور وصولها"
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(invites, key = { it.docId }) { invite ->
                    val isRoom = invite.type == "ROOM_INVITE"
                    Surface(
                        color = GunmetalCard,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (isRoom) TacticalGold else SteelBorder)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TacticalAvatarBadge(invite.fromAvatarId, if (isRoom) "gold_hex" else "emerald_ops", size = 44.dp)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = if (isRoom) "دعوة غرفة: ${invite.roomName} (${invite.roomCode})" else "طلب صداقة من ${invite.fromUsername}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = PureWhite
                                )
                                Text(
                                    text = if (isRoom) "من اللاعب ${invite.fromUsername}" else "اضغط قبول لإضافته إلى قائمتك",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MutedSilver
                                )
                            }
                            TacticalPrimaryButton(
                                text = "قبول",
                                icon = Icons.Default.Check,
                                onClick = { onRespond(invite, true) }
                            )
                            IconButton(
                                onClick = { onRespond(invite, false) },
                                modifier = Modifier
                                    .background(DangerRed.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                                    .border(1.dp, DangerRed, RoundedCornerShape(8.dp))
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "رفض", tint = DangerRed)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FutureUpdatesScreen(onBack: () -> Unit) {
    val lockedModes = listOf(
        Triple("وضع القناص الليلي AR", "مواجهات دقة متقدمة بتأثيرات حرارية افتراضية", Icons.Default.Shield),
        Triple("البطولات الإقليمية للساحات", "تصفيات رسمية للفرق في الساحات المعتمدة", Icons.Default.SportsEsports),
        Triple("طور الدفاع التعاوني", "موجات أهداف افتراضية متزامنة ضد فريق كامل", Icons.Default.Update)
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .safeDrawingPadding()
    ) {
        TacticalTopBar(title = "التحديثات المستقبلية", subtitle = "أنماط قادمة في خارطة طريق RIFT ARENA", onBack = onBack)
        Row(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            lockedModes.forEach { (title, desc, icon) ->
                Surface(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    color = CharcoalSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SteelBorder)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .background(GunmetalCard, CircleShape)
                                .border(1.5.dp, TacticalGold.copy(alpha = 0.6f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = "مغلق", tint = TacticalGold, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(title, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                        Spacer(Modifier.height(6.dp))
                        Text(desc, style = MaterialTheme.typography.bodyMedium, color = MutedSilver)
                        Spacer(Modifier.height(16.dp))
                        StatusPill(
                            text = stringResource(id = R.string.locked_future_update),
                            color = TacticalGold,
                            dotVisible = false
                        )
                    }
                }
            }
        }
    }
}
