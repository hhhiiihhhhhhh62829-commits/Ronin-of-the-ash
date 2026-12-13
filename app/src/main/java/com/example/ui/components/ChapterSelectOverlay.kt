package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.armory.ArmoryState
import com.example.game.combat.ForestStageSpec
import com.example.game.combat.ForestStages
import com.example.ui.theme.AshObsidian
import com.example.ui.theme.AshParchment
import com.example.ui.theme.CrimsonLacquer
import com.example.ui.theme.EmberAmber
import com.example.ui.theme.HudGlass
import com.example.ui.theme.MistSilver
import com.example.ui.theme.PostureGold
import com.example.ui.theme.ShinobiTeal

@Composable
fun ChapterSelectOverlay(
    armory: ArmoryState,
    maxUnlockedStage: Int,
    onSelectStage: (Int) -> Unit,
    onStartLegacyStory: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val unlocked = maxOf(armory.maxUnlockedStage, maxUnlockedStage).coerceIn(1, 10)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xEE080A10), Color(0xF60B0D16), Color(0xEE07080C))
                )
            )
            .padding(horizontal = 24.dp, vertical = 14.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Navigation & Progress Header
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
                            .testTag("btn_close_chapter_map")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Title",
                            tint = AshParchment
                        )
                    }
                    Column {
                        Text(
                            text = "CHAPTER MAP • SHADOW FOREST PATH",
                            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 19.sp),
                            color = AshParchment
                        )
                        Text(
                            text = "CHAPTER I PROGRESS: STAGE $unlocked / 10 UNLOCKED",
                            style = MaterialTheme.typography.labelSmall,
                            color = PostureGold
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = onStartLegacyStory,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("btn_legacy_boss_rush")
                    ) {
                        Text(
                            text = "4-BOSS STORY DUELS",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmberAmber
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(HudGlass)
                            .border(1.dp, PostureGold.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "${armory.gold} GOLD",
                            style = MaterialTheme.typography.labelMedium,
                            color = PostureGold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Left Pane: Chapter Cards (Chapter 1 active, Chapters 2-4 locked with chains & Coming Soon)
                Column(
                    modifier = Modifier
                        .width(248.dp)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChapterSidebarCard(
                        number = "I",
                        title = "THE ASH-FALLEN FOREST",
                        subtitle = "10 Stages • Shadow Ninjas & Warlord",
                        unlocked = true,
                        selected = true,
                        modifier = Modifier.weight(1f)
                    )
                    ChapterSidebarCard(
                        number = "II",
                        title = "STORM BAMBOO GROVE",
                        subtitle = "Kaze the Tengu",
                        unlocked = false,
                        selected = false,
                        modifier = Modifier.weight(1f)
                    )
                    ChapterSidebarCard(
                        number = "III",
                        title = "THE BURNING PAGODA",
                        subtitle = "Lady Kaede of the Cinder",
                        unlocked = false,
                        selected = false,
                        modifier = Modifier.weight(1f)
                    )
                    ChapterSidebarCard(
                        number = "IV",
                        title = "ECLIPSE SHOGUN THRONE",
                        subtitle = "Lord Akuma",
                        unlocked = false,
                        selected = false,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Right Pane: Chapter 1 Stages 1-10 Grid
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(HudGlass)
                        .border(1.dp, PostureGold.copy(alpha = 0.32f), RoundedCornerShape(12.dp))
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "CHAPTER I — THE ASH-FALLEN FOREST",
                                style = MaterialTheme.typography.titleMedium,
                                color = PostureGold
                            )
                            Text(
                                text = "Stages 1–9: Multi-Ninja Sakura Ambush Waves • Stage 10: Corrupted Samurai Warlord",
                                style = MaterialTheme.typography.labelSmall,
                                color = MistSilver
                            )
                        }

                        Button(
                            onClick = { onSelectStage(unlocked) },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonLacquer, contentColor = AshParchment),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("btn_play_latest_stage")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PLAY STAGE $unlocked", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(5),
                        contentPadding = PaddingValues(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(ForestStages.chapter1Stages) { spec ->
                            StageNodeCard(
                                spec = spec,
                                isUnlocked = spec.stage <= unlocked,
                                isCompleted = spec.stage < unlocked,
                                onClick = { if (spec.stage <= unlocked) onSelectStage(spec.stage) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChapterSidebarCard(
    number: String,
    title: String,
    subtitle: String,
    unlocked: Boolean,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    val borderCol = when {
        selected -> PostureGold
        unlocked -> MistSilver.copy(alpha = 0.4f)
        else -> Color(0xFF333947)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0xFF1A1216) else Color(0xCC0D1017))
            .border(1.3.dp, borderCol, RoundedCornerShape(10.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .alpha(if (unlocked) 1f else 0.55f),
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CHAPTER $number",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) PostureGold else MistSilver
                )
                if (!unlocked) {
                    Text(
                        text = "COMING SOON",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                        color = CrimsonLacquer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xDD1A080A))
                            .border(0.8.dp, CrimsonLacquer.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 12.sp),
                color = AshParchment,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 10.5.sp),
                color = MistSilver,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Crossed iron chains + padlock silhouette for Chapters 2, 3, 4
        if (!unlocked) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                drawLine(
                    color = Color(0xAA4D5566),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height),
                    strokeWidth = 5f,
                    cap = StrokeCap.Round,
                    pathEffect = dash
                )
                drawLine(
                    color = Color(0xAA4D5566),
                    start = Offset(size.width, 0f),
                    end = Offset(0f, size.height),
                    strokeWidth = 5f,
                    cap = StrokeCap.Round,
                    pathEffect = dash
                )
            }
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = "Chapter Locked",
                tint = PostureGold.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp)
                    .size(18.dp)
            )
        }
    }
}

@Composable
private fun StageNodeCard(
    spec: ForestStageSpec,
    isUnlocked: Boolean,
    isCompleted: Boolean,
    onClick: () -> Unit
) {
    val hasManga = spec.stage == 1 || spec.stage == 5 || spec.stage == 10
    val borderColor = when {
        !isUnlocked -> Color(0xFF2B303D)
        spec.isBossStage -> CrimsonLacquer
        isCompleted -> ShinobiTeal.copy(alpha = 0.65f)
        else -> PostureGold
    }
    val bgColor = when {
        !isUnlocked -> Color(0x990A0D13)
        spec.isBossStage -> Color(0xDD240B10)
        else -> Color(0xDD121620)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(106.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(1.4.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(enabled = isUnlocked, onClick = onClick)
            .testTag("stage_card_${spec.stage}")
            .padding(8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (spec.isBossStage) "BOSS" else "STAGE ${spec.stage}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = when {
                        !isUnlocked -> MistSilver.copy(alpha = 0.45f)
                        spec.isBossStage -> CrimsonLacquer
                        else -> PostureGold
                    }
                )
                when {
                    !isUnlocked -> Icon(Icons.Rounded.Lock, null, tint = MistSilver.copy(alpha = 0.45f), modifier = Modifier.size(14.dp))
                    spec.isBossStage -> Icon(Icons.Rounded.Whatshot, null, tint = CrimsonLacquer, modifier = Modifier.size(15.dp))
                    isCompleted -> Icon(Icons.Rounded.CheckCircle, null, tint = ShinobiTeal, modifier = Modifier.size(14.dp))
                    hasManga -> Icon(Icons.Rounded.AutoStories, null, tint = EmberAmber, modifier = Modifier.size(14.dp))
                }
            }

            Text(
                text = spec.title,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 11.5.sp, lineHeight = 14.sp),
                color = if (isUnlocked) AshParchment else MistSilver.copy(alpha = 0.45f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val waveText = if (spec.isBossStage) "2 PHASES" else "${spec.waveSizes.sum()} NINJA"
                Text(
                    text = waveText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = if (isUnlocked) MistSilver else MistSilver.copy(alpha = 0.4f)
                )
                Text(
                    text = "+${spec.goldReward}G",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                    color = if (isUnlocked) PostureGold else MistSilver.copy(alpha = 0.35f)
                )
            }
        }
    }
}
