package com.example.ui.match

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.RoomChatMessage
import com.example.ui.components.TacticalAvatarBadge
import com.example.ui.theme.ChakraPetchFontFamily
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkEmerald
import com.example.ui.theme.GunmetalCard
import com.example.ui.theme.HealthGreen
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TacticalGold
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun RoomChatPanel(
    messages: List<RoomChatMessage>,
    myUid: String,
    isMicMuted: Boolean,
    onToggleMicMuted: (Boolean) -> Unit,
    onSendMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    var micNotice by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            onToggleMicMuted(false)
            micNotice = context.getString(R.string.mic_local_only_notice)
        } else {
            onToggleMicMuted(true)
            micNotice = context.getString(R.string.mic_permission_needed)
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Surface(
        modifier = modifier,
        color = CharcoalSurface.copy(alpha = 0.96f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, TacticalGold.copy(alpha = 0.65f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            // Header: title + optional mic button + optional close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ChatBubbleOutline,
                        contentDescription = null,
                        tint = TacticalGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(id = R.string.room_chat_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TacticalGold
                    )
                    Text(
                        text = "(${messages.size})",
                        fontFamily = ChakraPetchFontFamily,
                        fontSize = 11.sp,
                        color = MutedSilver
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Optional Microphone Toggle — NEVER blocks chat or match start
                    IconButton(
                        onClick = {
                            if (!hasMicPermission) {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                val nextMuted = !isMicMuted
                                onToggleMicMuted(nextMuted)
                                micNotice = if (!nextMuted) {
                                    context.getString(R.string.mic_local_only_notice)
                                } else {
                                    null
                                }
                            }
                        },
                        modifier = Modifier
                            .background(
                                if (!isMicMuted && hasMicPermission) DarkEmerald else GunmetalCard,
                                CircleShape
                            )
                            .border(
                                1.dp,
                                if (!isMicMuted && hasMicPermission) HealthGreen else SteelBorder,
                                CircleShape
                            )
                            .testTag("room_chat_mic_button")
                    ) {
                        Icon(
                            imageVector = if (!isMicMuted && hasMicPermission) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = "ميكروفون اختياري",
                            tint = if (!isMicMuted && hasMicPermission) HealthGreen else MutedSilver,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (onClose != null) {
                        Spacer(Modifier.width(4.dp))
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("room_chat_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "إغلاق الشات",
                                tint = PureWhite,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            if (!micNotice.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = micNotice ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (!isMicMuted && hasMicPermission) TacticalGold else MutedSilver,
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(GunmetalCard, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            Spacer(Modifier.height(6.dp))

            // Messages List
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(ObsidianBlack.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                    .border(1.dp, SteelBorder, RoundedCornerShape(8.dp))
                    .padding(6.dp)
            ) {
                if (messages.isEmpty()) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChatBubbleOutline,
                            contentDescription = null,
                            tint = MutedSilver.copy(alpha = 0.6f),
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "لا توجد رسائل بعد — ابدأ المحادثة مع أعضاء الغرفة",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSilver
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(messages, key = { it.docId.ifBlank { "${it.senderUid}_${it.text.hashCode()}" } }) { msg ->
                            val isMe = msg.senderUid == myUid
                            val timeStr = msg.createdAt?.toDate()?.let { timeFormatter.format(it) } ?: ""
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (isMe) DarkEmerald.copy(alpha = 0.45f) else GunmetalCard,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .border(
                                        1.dp,
                                        if (isMe) TacticalGold.copy(alpha = 0.45f) else SteelBorder,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TacticalAvatarBadge(
                                    avatarId = msg.senderAvatarId,
                                    frameId = if (isMe) "gold_hex" else "steel_matte",
                                    size = 30.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isMe) "${msg.senderName} (أنت)" else msg.senderName,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isMe) TacticalGold else HealthGreen,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (timeStr.isNotEmpty()) {
                                            Text(
                                                text = timeStr,
                                                fontFamily = ChakraPetchFontFamily,
                                                fontSize = 10.sp,
                                                color = MutedSilver
                                            )
                                        }
                                    }
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = PureWhite
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Input Row with Clear & Send buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(300) },
                    placeholder = {
                        Text(
                            text = stringResource(id = R.string.room_chat_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSilver,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TacticalGold,
                        unfocusedBorderColor = SteelBorder,
                        focusedTextColor = PureWhite,
                        unfocusedTextColor = PureWhite
                    ),
                    trailingIcon = {
                        if (draft.isNotEmpty()) {
                            IconButton(
                                onClick = { draft = "" },
                                modifier = Modifier.testTag("room_chat_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "مسح النص",
                                    tint = DangerRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("room_chat_input")
                )

                IconButton(
                    onClick = {
                        val cleaned = draft.trim()
                        if (cleaned.isNotEmpty()) {
                            onSendMessage(cleaned)
                            draft = ""
                        }
                    },
                    enabled = draft.isNotBlank(),
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            if (draft.isNotBlank()) TacticalGold else GunmetalCard,
                            RoundedCornerShape(10.dp)
                        )
                        .border(
                            1.dp,
                            if (draft.isNotBlank()) TacticalGold else SteelBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .testTag("room_chat_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "إرسال الرسالة",
                        tint = if (draft.isNotBlank()) ObsidianBlack else MutedSilver,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
