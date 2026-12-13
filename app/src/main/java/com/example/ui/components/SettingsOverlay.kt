package com.example.ui.components

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.assets.CharacterAssetRole
import com.example.game.assets.GitHubAssetsUiState
import com.example.game.assets.GraphicsQuality
import com.example.ui.theme.AshParchment
import com.example.ui.theme.CrimsonLacquer
import com.example.ui.theme.EmberAmber
import com.example.ui.theme.HudGlass
import com.example.ui.theme.MistSilver
import com.example.ui.theme.PostureGold
import com.example.ui.theme.ShinobiTeal

@Composable
fun SettingsOverlay(
    assetState: GitHubAssetsUiState,
    audioEnabled: Boolean,
    hapticsEnabled: Boolean,
    onSelectQuality: (GraphicsQuality) -> Unit,
    onSelectAssetSlot: (CharacterAssetRole, String) -> Unit,
    onRefreshAssets: () -> Unit,
    onToggleAudio: () -> Unit,
    onToggleHaptics: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xF0080A10), Color(0xF80B0D16))
                )
            )
            .padding(horizontal = 24.dp, vertical = 14.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(HudGlass)
                            .border(1.dp, MistSilver.copy(alpha = 0.25f), CircleShape)
                            .testTag("btn_close_settings")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close Settings", tint = AshParchment)
                    }
                    Column {
                        Text(
                            text = "SETTINGS & 3D ASSET SLOTS",
                            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 19.sp),
                            color = AshParchment
                        )
                        Text(
                            text = "RTX Shadows, Grass Density & Live GitHub .glb Model Overrides",
                            style = MaterialTheme.typography.labelSmall,
                            color = PostureGold
                        )
                    }
                }

                Button(
                    onClick = onRefreshAssets,
                    enabled = !assetState.isRefreshing,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF172C33), contentColor = ShinobiTeal),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("btn_refresh_assets")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (assetState.isRefreshing) "SYNCING..." else "SYNC GITHUB .GLB", style = MaterialTheme.typography.labelSmall)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Left Pane: Graphics Quality Toggle & Audio/Haptics
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(HudGlass)
                        .border(1.dp, MistSilver.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "GRAPHICS QUALITY",
                        style = MaterialTheme.typography.titleMedium,
                        color = PostureGold
                    )

                    GraphicsQuality.entries.forEach { q ->
                        val selected = assetState.graphicsQuality == q
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) Color(0xFF1E161B) else Color(0xFF0E1118))
                                .border(1.4.dp, if (selected) PostureGold else Color(0xFF282E3B), RoundedCornerShape(8.dp))
                                .clickable { onSelectQuality(q) }
                                .testTag("btn_quality_${q.name.lowercase()}")
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = q.displayName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp),
                                    color = if (selected) PostureGold else AshParchment
                                )
                                Text(
                                    text = q.description,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                                    color = MistSilver
                                )
                            }
                            if (selected) {
                                Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = ShinobiTeal)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "AUDIO & HAPTICS",
                        style = MaterialTheme.typography.titleMedium,
                        color = PostureGold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Taiko Music & Katana SFX", style = MaterialTheme.typography.bodyMedium, color = AshParchment)
                        Switch(checked = audioEnabled, onCheckedChange = { onToggleAudio() })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Native Haptic Vibration", style = MaterialTheme.typography.bodyMedium, color = AshParchment)
                        Switch(checked = hapticsEnabled, onCheckedChange = { onToggleHaptics() })
                    }
                }

                // Right Pane: GitHub Asset Discovery Status + 3D Asset Slots
                Column(
                    modifier = Modifier
                        .weight(1.25f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(HudGlass)
                        .border(1.dp, EmberAmber.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "GITHUB REPO • RONIN-GAME-ASSETS",
                        style = MaterialTheme.typography.titleMedium,
                        color = EmberAmber
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF0B0E14))
                            .border(1.dp, MistSilver.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = assetState.statusText,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                color = if (assetState.offlineFallback) EmberAmber else ShinobiTeal
                            )
                            Text(
                                text = "Discovered: ${assetState.discoveredGlbs.size} .glb • Katana: ${if (assetState.katanaLoaded) "Loaded" else "Procedural"} • Sakura: ${if (assetState.sakuraLoaded) "Loaded" else "Procedural"} • Anim Clips: ${assetState.loadedAnimationsCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MistSilver
                            )
                        }
                    }

                    Text(
                        text = "3D ASSET SLOTS (CHARACTER RIG OVERRIDES)",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.5.sp),
                        color = PostureGold
                    )

                    CharacterSlotRow(
                        role = CharacterAssetRole.PLAYER,
                        currentSelection = assetState.playerSlotSelection,
                        discoveredNames = assetState.discoveredGlbs.map { it.name },
                        onSelect = { onSelectAssetSlot(CharacterAssetRole.PLAYER, it) }
                    )

                    CharacterSlotRow(
                        role = CharacterAssetRole.NINJA,
                        currentSelection = assetState.ninjaSlotSelection,
                        discoveredNames = assetState.discoveredGlbs.map { it.name },
                        onSelect = { onSelectAssetSlot(CharacterAssetRole.NINJA, it) }
                    )

                    CharacterSlotRow(
                        role = CharacterAssetRole.BOSS,
                        currentSelection = assetState.bossSlotSelection,
                        discoveredNames = assetState.discoveredGlbs.map { it.name },
                        onSelect = { onSelectAssetSlot(CharacterAssetRole.BOSS, it) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CharacterSlotRow(
    role: CharacterAssetRole,
    currentSelection: String,
    discoveredNames: List<String>,
    onSelect: (String) -> Unit
) {
    val options = buildList {
        add("AUTO")
        add("PROCEDURAL")
        discoveredNames.forEach { if (it !in this) add(it) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0E1118))
            .border(1.dp, MistSilver.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${role.label} (${role.autoFileName})",
                style = MaterialTheme.typography.labelMedium,
                color = AshParchment
            )
            Text(
                text = currentSelection,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = CrimsonLacquer
            )
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(options) { opt ->
                val active = opt.equals(currentSelection, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) CrimsonLacquer else Color(0xFF1A1F2B))
                        .border(1.dp, if (active) PostureGold else MistSilver.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                        .clickable { onSelect(opt) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = opt,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) AshParchment else MistSilver
                    )
                }
            }
        }
    }
}
