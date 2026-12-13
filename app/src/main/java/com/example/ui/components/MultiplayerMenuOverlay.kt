package com.example.ui.components

import android.content.Intent
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SportsKabaddi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.combat.EnemyArchetype
import com.example.game.multiplayer.MultiplayerConnectionState
import com.example.game.multiplayer.MultiplayerMode
import com.example.game.multiplayer.MultiplayerSessionUiState
import com.example.ui.theme.AshObsidian
import com.example.ui.theme.AshParchment
import com.example.ui.theme.CrimsonLacquer
import com.example.ui.theme.EmberAmber
import com.example.ui.theme.HudGlass
import com.example.ui.theme.MistSilver
import com.example.ui.theme.PostureGold
import com.example.ui.theme.ShinobiTeal

@Composable
fun MultiplayerMenuOverlay(
    mpState: MultiplayerSessionUiState,
    initialJoinCode: String,
    onHostRoom: (MultiplayerMode, Int) -> Unit,
    onJoinRoom: (String) -> Unit,
    onDisconnect: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler {
        onDisconnect()
        onClose()
    }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var selectedMode by remember { mutableStateOf(MultiplayerMode.HONOR_DUEL_1V1) }
    var coopChapter by remember { mutableIntStateOf(1) }
    var joinCodeInput by remember { mutableStateOf(initialJoinCode) }
    var copiedNotice by remember { mutableStateOf(false) }

    LaunchedEffect(initialJoinCode) {
        if (initialJoinCode.length == 4) {
            joinCodeInput = initialJoinCode
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xEE080A10), Color(0xF60B0E16))
                )
            )
            .padding(horizontal = 24.dp, vertical = 14.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconButton(
                        onClick = {
                            onDisconnect()
                            onClose()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(HudGlass)
                            .border(1.dp, MistSilver.copy(alpha = 0.25f), CircleShape)
                            .testTag("btn_mp_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to title",
                            tint = AshParchment
                        )
                    }
                    Column {
                        Text(
                            text = "PLAY WITH A FRIEND — ONLINE WEBRTC",
                            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 19.sp),
                            color = AshParchment
                        )
                        Text(
                            text = "PeerJS + Google STUN P2P • 30Hz state sync & 60fps interpolation",
                            style = MaterialTheme.typography.labelSmall,
                            color = ShinobiTeal
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Two-Column Landscape Layout: Host Match (Left) vs Join Friend (Right)
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // LEFT PANEL: HOST A ROOM
                Column(
                    modifier = Modifier
                        .weight(1.25f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(HudGlass)
                        .border(1.dp, MistSilver.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "HOST AN ARENA",
                        style = MaterialTheme.typography.titleMedium,
                        color = PostureGold
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ModeSelectChip(
                            title = "1v1 HONOR DUEL",
                            subtitle = "Best of 3 • PvP",
                            icon = Icons.Rounded.SportsKabaddi,
                            selected = selectedMode == MultiplayerMode.HONOR_DUEL_1V1,
                            modifier = Modifier.weight(1f).testTag("btn_mode_duel"),
                            onClick = { selectedMode = MultiplayerMode.HONOR_DUEL_1V1 }
                        )
                        ModeSelectChip(
                            title = "CO-OP BOSS RAID",
                            subtitle = "2 Players vs Boss",
                            icon = Icons.Rounded.Groups,
                            selected = selectedMode == MultiplayerMode.COOP_BOSS_RAID,
                            modifier = Modifier.weight(1f).testTag("btn_mode_coop"),
                            onClick = { selectedMode = MultiplayerMode.COOP_BOSS_RAID }
                        )
                    }

                    if (selectedMode == MultiplayerMode.COOP_BOSS_RAID) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("BOSS:", style = MaterialTheme.typography.labelSmall, color = MistSilver)
                            for (ch in 1..4) {
                                val boss = EnemyArchetype.forChapter(ch)
                                val active = coopChapter == ch
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (active) CrimsonLacquer else Color(0xFF1A1F2B))
                                        .border(1.dp, if (active) PostureGold else MistSilver.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                        .clickable { coopChapter = ch }
                                        .padding(horizontal = 9.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "CH$ch ${boss.displayName.substringBefore(' ')}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AshParchment
                                    )
                                }
                            }
                        }
                    }

                    if (mpState.isHost && mpState.roomCode.isNotBlank()) {
                        // Live Room Code & 1-Tap Invite Banner
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xDD111520))
                                .border(1.2.dp, ShinobiTeal.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("ROOM CODE", style = MaterialTheme.typography.labelSmall, color = MistSilver)
                                    Text(
                                        text = mpState.roomCode,
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontSize = 26.sp,
                                            letterSpacing = 6.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = PostureGold
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(mpState.roomCode))
                                            copiedNotice = true
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_copy_code")
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp), tint = AshParchment)
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (copiedNotice) "COPIED" else "COPY", style = MaterialTheme.typography.labelSmall, color = AshParchment)
                                    }
                                    Button(
                                        onClick = {
                                            val shareText = "Join my Ronin of the Ash ${selectedMode.displayName}! Room Code: ${mpState.roomCode}\nInvite Link: ${mpState.shareLink}"
                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                action = Intent.ACTION_SEND
                                                putExtra(Intent.EXTRA_TEXT, shareText)
                                                type = "text/plain"
                                            }
                                            context.startActivity(Intent.createChooser(sendIntent, "Share Room Invite"))
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = ShinobiTeal, contentColor = AshObsidian),
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_share_invite")
                                    ) {
                                        Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("SHARE LINK", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                    }
                                }
                            }
                            Text(
                                text = mpState.statusMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = ShinobiTeal
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                        Button(
                            onClick = {
                                copiedNotice = false
                                onHostRoom(selectedMode, coopChapter)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonLacquer, contentColor = AshParchment),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .testTag("btn_create_room")
                        ) {
                            Text("CREATE 4-CHAR ROOM CODE", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                // RIGHT PANEL: JOIN BY ROOM CODE
                Column(
                    modifier = Modifier
                        .weight(0.95f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(HudGlass)
                        .border(1.dp, MistSilver.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "JOIN A FRIEND",
                        style = MaterialTheme.typography.titleMedium,
                        color = EmberAmber
                    )
                    Text(
                        text = "Enter your friend's 4-character Room Code or tap their invite link.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MistSilver
                    )

                    OutlinedTextField(
                        value = joinCodeInput,
                        onValueChange = { raw ->
                            joinCodeInput = raw.uppercase().filter { it.isLetterOrDigit() }.take(4)
                        },
                        label = { Text("4-CHAR CODE (e.g. K7M9)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PostureGold,
                            unfocusedBorderColor = MistSilver.copy(alpha = 0.4f),
                            focusedTextColor = AshParchment,
                            unfocusedTextColor = AshParchment,
                            focusedLabelColor = PostureGold,
                            unfocusedLabelColor = MistSilver
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_room_code")
                    )

                    if (!mpState.isHost && mpState.statusMessage.isNotBlank()) {
                        Text(
                            text = mpState.statusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (mpState.connectionState == MultiplayerConnectionState.ERROR) CrimsonLacquer else ShinobiTeal
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Button(
                        onClick = { onJoinRoom(joinCodeInput) },
                        enabled = joinCodeInput.length == 4 &&
                            mpState.connectionState != MultiplayerConnectionState.JOINING_ROOM,
                        colors = ButtonDefaults.buttonColors(containerColor = EmberAmber, contentColor = AshObsidian),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .testTag("btn_join_room")
                    ) {
                        Text(
                            text = if (mpState.connectionState == MultiplayerConnectionState.JOINING_ROOM) "CONNECTING..." else "JOIN ARENA",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeSelectChip(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) Color(0xCC2C1317) else Color(0xAA141822))
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) CrimsonLacquer else MistSilver.copy(alpha = 0.25f),
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, null, tint = if (selected) PostureGold else MistSilver, modifier = Modifier.size(20.dp))
        Column {
            Text(title, style = MaterialTheme.typography.labelMedium, color = AshParchment)
            Text(subtitle, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MistSilver)
        }
    }
}
