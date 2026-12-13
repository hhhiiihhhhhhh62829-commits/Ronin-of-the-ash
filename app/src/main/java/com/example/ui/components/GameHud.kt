package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.armory.ArmoryState
import com.example.game.armory.ArmorColorPreset
import com.example.game.armory.ShinobiAbility
import com.example.game.armory.WeaponType
import com.example.game.assets.CharacterAssetRole
import com.example.game.assets.GitHubAssetsUiState
import com.example.game.assets.GraphicsQuality
import com.example.game.combat.CombatBanner
import com.example.game.combat.GameHudState
import com.example.game.combat.GamePhase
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
import com.example.ui.theme.VitalityCrimson
import kotlin.math.roundToInt

private enum class MenuSubOverlay {
    NONE,
    ARMORY,
    MULTIPLAYER,
    SETTINGS
}

@Composable
fun GameHudOverlay(
    state: GameHudState,
    armory: ArmoryState,
    assetState: GitHubAssetsUiState,
    mpState: MultiplayerSessionUiState,
    pendingInviteCode: String,
    onMove: (Float, Float) -> Unit,
    onLightSlash: () -> Unit,
    onHeavyThrust: () -> Unit,
    onDeflectChanged: (Boolean) -> Unit,
    onStepDodge: () -> Unit,
    onShinobiAbilitySlot: (Int) -> Unit,
    onJumpFlip: () -> Unit,
    onToggleLockOn: () -> Unit,
    onStartStory: () -> Unit,
    onOpenChapterMap: () -> Unit,
    onSelectForestStage: (Int) -> Unit,
    onAdvanceMangaPanel: () -> Unit,
    onSkipMangaCutscene: () -> Unit,
    onSelectGraphicsQuality: (GraphicsQuality) -> Unit,
    onSelectAssetSlot: (CharacterAssetRole, String) -> Unit,
    onRefreshAssets: () -> Unit,
    onAdvanceDialogue: () -> Unit,
    onSkipDialogue: () -> Unit,
    onRestartChapter: () -> Unit,
    onTogglePause: () -> Unit,
    onToggleAudio: () -> Unit,
    onToggleHaptics: () -> Unit,
    onSelectWeapon: (WeaponType) -> Unit,
    onSelectAbility: (ShinobiAbility, Int) -> Unit,
    onSelectArmorColor: (ArmorColorPreset) -> Unit,
    onHostRoom: (MultiplayerMode, Int) -> Unit,
    onJoinRoom: (String) -> Unit,
    onDisconnectMultiplayer: () -> Unit,
    onRematch: () -> Unit,
    onReturnToTitle: () -> Unit,
    onClearInviteCode: () -> Unit
) {
    var activeSubOverlay by remember { mutableStateOf(MenuSubOverlay.NONE) }

    LaunchedEffect(pendingInviteCode) {
        if (pendingInviteCode.length == 4 && state.phase == GamePhase.TITLE) {
            activeSubOverlay = MenuSubOverlay.MULTIPLAYER
        }
    }

    LaunchedEffect(state.phase) {
        if (state.phase != GamePhase.TITLE) {
            activeSubOverlay = MenuSubOverlay.NONE
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Subtle cinematic letterbox & crimson slow-mo vignette during Deathblow OR cyan Perfect Dodge slow-mo
        if (state.slowMoActive) {
            val vignetteEdge = if (state.perfectDodgeSlowMoActive) Color(0x70104E66) else Color(0x8842080C)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.Transparent, vignetteEdge)
                        )
                    )
            )
        }

        // Golden Iron Lotus stance perimeter aura
        if (state.ironLotusActive && state.phase == GamePhase.PLAYING) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(2.5.dp, PostureGold.copy(alpha = 0.65f))
            )
        }

        // Screen-space projected lock-on diamond / Deathblow crimson execution circle
        if (state.lockOnVisible) {
            LockOnReticle(
                normX = state.lockScreenX,
                normY = state.lockScreenY,
                canDeathblow = state.canDeathblow,
                perilous = state.enemyPerilous
            )
        }

        // Dramatic Unblockable Kanji Warning (危) overlay
        AnimatedVisibility(
            visible = state.enemyPerilous && state.phase == GamePhase.PLAYING,
            enter = fadeIn() + scaleIn(initialScale = 1.4f),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "危",
                    fontSize = 68.sp,
                    fontWeight = FontWeight.Bold,
                    color = CrimsonLacquer
                )
                Text(
                    text = "PERILOUS — DODGE OR LEAP",
                    style = MaterialTheme.typography.labelMedium,
                    color = AshParchment,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xCC180608))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }

        // Co-Op Downed / Ally Revive Overlay Banner
        if (state.phase == GamePhase.PLAYING && state.multiplayerMode == MultiplayerMode.COOP_BOSS_RAID) {
            if (state.playerDowned) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xDD1A090B))
                        .border(1.5.dp, CrimsonLacquer, RoundedCornerShape(10.dp))
                        .padding(horizontal = 24.dp, vertical = 14.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "WOUNDED — AWAITING ALLY REVIVAL",
                            style = MaterialTheme.typography.titleMedium,
                            color = CrimsonLacquer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Have ${state.remotePlayerName} stand beside you to revive (${(state.playerReviveProgress * 100).roundToInt()}%)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AshParchment
                        )
                    }
                }
            } else if (state.canReviveAlly) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xDD0B1C1E))
                        .border(1.5.dp, ShinobiTeal, RoundedCornerShape(10.dp))
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "REVIVING ${state.remotePlayerName.uppercase()} — HOLD POSITION (${(state.remoteReviveProgress * 100).roundToInt()}%)",
                        style = MaterialTheme.typography.labelMedium,
                        color = ShinobiTeal
                    )
                }
            }
        }

        when (state.phase) {
            GamePhase.TITLE -> {
                when (activeSubOverlay) {
                    MenuSubOverlay.NONE -> {
                        TitleScreenOverlay(
                            armory = armory,
                            assetState = assetState,
                            onOpenChapterMap = onOpenChapterMap,
                            onOpenArmory = { activeSubOverlay = MenuSubOverlay.ARMORY },
                            onOpenMultiplayer = { activeSubOverlay = MenuSubOverlay.MULTIPLAYER },
                            onOpenSettings = { activeSubOverlay = MenuSubOverlay.SETTINGS }
                        )
                    }
                    MenuSubOverlay.ARMORY -> {
                        DojoArmoryOverlay(
                            armory = armory,
                            onSelectWeapon = onSelectWeapon,
                            onSelectAbility = onSelectAbility,
                            onSelectArmorColor = onSelectArmorColor,
                            onClose = { activeSubOverlay = MenuSubOverlay.NONE }
                        )
                    }
                    MenuSubOverlay.MULTIPLAYER -> {
                        MultiplayerMenuOverlay(
                            mpState = mpState,
                            initialJoinCode = pendingInviteCode,
                            onHostRoom = onHostRoom,
                            onJoinRoom = onJoinRoom,
                            onDisconnect = onDisconnectMultiplayer,
                            onClose = {
                                onClearInviteCode()
                                activeSubOverlay = MenuSubOverlay.NONE
                            }
                        )
                    }
                    MenuSubOverlay.SETTINGS -> {
                        SettingsOverlay(
                            assetState = assetState,
                            audioEnabled = state.audioEnabled,
                            hapticsEnabled = state.hapticsEnabled,
                            onSelectQuality = onSelectGraphicsQuality,
                            onSelectAssetSlot = onSelectAssetSlot,
                            onRefreshAssets = onRefreshAssets,
                            onToggleAudio = onToggleAudio,
                            onToggleHaptics = onToggleHaptics,
                            onClose = { activeSubOverlay = MenuSubOverlay.NONE }
                        )
                    }
                }
            }
            GamePhase.CHAPTER_SELECT -> {
                ChapterSelectOverlay(
                    armory = armory,
                    maxUnlockedStage = state.maxUnlockedStage,
                    onSelectStage = onSelectForestStage,
                    onStartLegacyStory = onStartStory,
                    onClose = onReturnToTitle
                )
            }
            GamePhase.MANGA_CUTSCENE -> {
                ShadesMangaOverlay(
                    state = state,
                    onNextPanel = onAdvanceMangaPanel,
                    onSkip = onSkipMangaCutscene
                )
            }
            GamePhase.STORY_DIALOGUE -> {
                StoryDialogueOverlay(
                    state = state,
                    onNext = onAdvanceDialogue,
                    onSkip = onSkipDialogue
                )
            }
            GamePhase.PLAYING, GamePhase.PAUSED -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PlayerVitalsCard(state = state)
                        if (state.multiplayerMode == MultiplayerMode.COOP_BOSS_RAID) {
                            CoopAllyVitalsCard(state = state)
                        }
                    }

                    EnemyDuelStatus(state = state)

                    UtilityActionsRow(
                        audioEnabled = state.audioEnabled,
                        hapticsEnabled = state.hapticsEnabled,
                        fps = state.fps,
                        isMultiplayer = state.multiplayerMode != MultiplayerMode.NONE,
                        onToggleAudio = onToggleAudio,
                        onToggleHaptics = onToggleHaptics,
                        onTogglePause = if (state.multiplayerMode != MultiplayerMode.NONE) onReturnToTitle else onTogglePause
                    )
                }

                CombatCalloutBanner(
                    banner = state.activeBanner,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 96.dp)
                )

                if (state.phase == GamePhase.PLAYING && !state.playerDowned) {
                    VirtualThumbstick(
                        onMove = onMove,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 18.dp, bottom = 14.dp)
                    )

                    CombatActionCluster(
                        spiritOrbs = state.spiritOrbs,
                        ability1 = state.ability1,
                        ability2 = state.ability2,
                        ability1Cooldown = state.ability1Cooldown,
                        ability2Cooldown = state.ability2Cooldown,
                        canDeathblow = state.canDeathblow,
                        isDeflecting = state.isDeflecting,
                        lockedOn = state.lockedOn,
                        onLightSlash = onLightSlash,
                        onHeavyThrust = onHeavyThrust,
                        onDeflectChanged = onDeflectChanged,
                        onStepDodge = onStepDodge,
                        onShinobiAbilitySlot = onShinobiAbilitySlot,
                        onJumpFlip = onJumpFlip,
                        onToggleLockOn = onToggleLockOn,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 14.dp, bottom = 10.dp)
                    )
                }

                if (state.phase == GamePhase.PAUSED) {
                    ModalOutcomeOverlay(
                        title = "DUEL PAUSED",
                        subtitle = "${state.chapterTitle}\n${state.enemyName} • ${stringResource(R.string.deflect_count_label, state.parryCount)}",
                        primaryLabel = stringResource(R.string.action_resume),
                        onPrimary = onTogglePause,
                        secondaryLabel = "MAIN MENU",
                        onSecondary = onReturnToTitle
                    )
                }
            }
            GamePhase.VICTORY -> {
                val rewardSuffix = if (state.lastGoldReward > 0) "\n+${state.lastGoldReward} GOLD EARNED" else ""
                if (state.multiplayerMode != MultiplayerMode.NONE) {
                    val title = if (state.multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) {
                        "HONOR DUEL VICTORY (${state.playerRoundsWon} - ${state.remoteRoundsWon})"
                    } else {
                        "CO-OP RAID CLEARED"
                    }
                    val sub = if (state.multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) {
                        "You defeated ${state.remotePlayerName} in Best-of-3 combat.$rewardSuffix"
                    } else {
                        "You & ${state.remotePlayerName} vanquished ${state.enemyName}.$rewardSuffix"
                    }
                    ModalOutcomeOverlay(
                        title = title,
                        subtitle = sub,
                        primaryLabel = "REMATCH",
                        onPrimary = onRematch,
                        secondaryLabel = "MAIN MENU",
                        onSecondary = onReturnToTitle,
                        accent = PostureGold
                    )
                } else if (state.isForestCampaign) {
                    val isFinal = state.currentStage >= 10
                    ModalOutcomeOverlay(
                        title = if (isFinal) "CHAPTER I CONQUERED" else "STAGE ${state.currentStage} CLEARED",
                        subtitle = if (isFinal) {
                            "The Corrupted Warlord has fallen and moonlight clears the forest.\n${stringResource(R.string.deflect_count_label, state.parryCount)}$rewardSuffix"
                        } else {
                            "${state.stageTitle} cleared.\n${stringResource(R.string.deflect_count_label, state.parryCount)}$rewardSuffix"
                        },
                        primaryLabel = if (isFinal) "CHAPTER MAP" else "NEXT STAGE (${state.currentStage + 1})",
                        onPrimary = {
                            if (isFinal) onOpenChapterMap() else onSelectForestStage(state.currentStage + 1)
                        },
                        secondaryLabel = "MAIN MENU",
                        onSecondary = onReturnToTitle,
                        accent = PostureGold
                    )
                } else {
                    ModalOutcomeOverlay(
                        title = stringResource(R.string.banner_victory),
                        subtitle = "Lord Akuma is vanquished and the Ash Curse lifted.\n${stringResource(R.string.deflect_count_label, state.parryCount)}$rewardSuffix",
                        primaryLabel = stringResource(R.string.action_restart),
                        onPrimary = onStartStory,
                        secondaryLabel = "MAIN MENU",
                        onSecondary = onReturnToTitle,
                        accent = PostureGold
                    )
                }
            }
            GamePhase.DEFEATED -> {
                val rewardSuffix = if (state.lastGoldReward > 0) "\n+${state.lastGoldReward} GOLD EARNED" else ""
                if (state.multiplayerMode != MultiplayerMode.NONE) {
                    val title = if (state.multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) {
                        "DEFEATED IN HONOR DUEL (${state.playerRoundsWon} - ${state.remoteRoundsWon})"
                    } else {
                        "RAID PARTY FALLEN"
                    }
                    val sub = if (state.multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) {
                        "${state.remotePlayerName} claimed the Best-of-3 match.$rewardSuffix"
                    } else {
                        "Both warriors fell against ${state.enemyName}.$rewardSuffix"
                    }
                    ModalOutcomeOverlay(
                        title = title,
                        subtitle = sub,
                        primaryLabel = "REMATCH",
                        onPrimary = onRematch,
                        secondaryLabel = "MAIN MENU",
                        onSecondary = onReturnToTitle,
                        accent = CrimsonLacquer
                    )
                } else {
                    ModalOutcomeOverlay(
                        title = stringResource(R.string.banner_fallen),
                        subtitle = "Slain by ${state.enemyName} in Chapter ${state.currentChapter}\n${stringResource(R.string.deflect_count_label, state.parryCount)}",
                        primaryLabel = "RETRY CHAPTER",
                        onPrimary = onRestartChapter,
                        secondaryLabel = "MAIN MENU",
                        onSecondary = onReturnToTitle,
                        accent = CrimsonLacquer
                    )
                }
            }
        }
    }
}

@Composable
private fun StoryDialogueOverlay(
    state: GameHudState,
    onNext: () -> Unit,
    onSkip: () -> Unit
) {
    val line = state.dialogueLines.getOrNull(state.dialogueIndex) ?: return
    val isLastLine = state.dialogueIndex + 1 >= state.dialogueLines.size

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AshObsidian)
    ) {
        Image(
            painter = painterResource(id = state.illustrationRes),
            contentDescription = state.chapterTitle,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xAA07090E),
                            Color(0x2207090E),
                            Color(0xEE07090E)
                        )
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = state.chapterTitle,
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 19.sp),
                    color = AshParchment
                )
                Text(
                    text = "${state.enemyName} — ${state.enemyTitle}",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmberAmber
                )
            }

            OutlinedButton(
                onClick = onSkip,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("btn_dialogue_skip")
            ) {
                Text("SKIP", style = MaterialTheme.typography.labelMedium, color = MistSilver)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 28.dp, vertical = 16.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xDC0B0D14))
                .border(1.2.dp, EmberAmber.copy(alpha = 0.48f), RoundedCornerShape(10.dp))
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = line.speaker,
                        style = MaterialTheme.typography.titleMedium,
                        color = PostureGold
                    )
                    Text(
                        text = "• ${line.role}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MistSilver
                    )
                }
                Text(
                    text = "${state.dialogueIndex + 1} / ${state.dialogueLines.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MistSilver.copy(alpha = 0.7f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = line.line,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp, lineHeight = 20.sp),
                    color = AshParchment,
                    modifier = Modifier.weight(1f).padding(end = 18.dp)
                )

                Button(
                    onClick = onNext,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isLastLine) CrimsonLacquer else Color(0xFF282E3B),
                        contentColor = AshParchment
                    ),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .testTag("btn_dialogue_next")
                ) {
                    Text(
                        text = if (isLastLine) "BEGIN DUEL" else "NEXT",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun LockOnReticle(
    normX: Float,
    normY: Float,
    canDeathblow: Boolean,
    perilous: Boolean
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val px = (constraints.maxWidth * normX).roundToInt()
        val py = (constraints.maxHeight * normY).roundToInt()
        Box(
            modifier = Modifier
                .offset { IntOffset(px - 28, py - 28) }
                .size(56.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                if (canDeathblow) {
                    drawCircle(color = CrimsonLacquer.copy(alpha = 0.90f), radius = 21.dp.toPx(), center = c)
                    drawCircle(color = AshParchment, radius = 21.dp.toPx(), center = c, style = Stroke(width = 3f))
                } else {
                    val col = if (perilous) CrimsonLacquer else AshParchment.copy(alpha = 0.85f)
                    drawCircle(color = col, radius = 5.dp.toPx(), center = c)
                    drawCircle(color = col.copy(alpha = 0.55f), radius = 12.dp.toPx(), center = c, style = Stroke(width = 1.6f))
                }
            }
            if (canDeathblow) {
                Text(
                    text = "斬",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = AshParchment
                )
            }
        }
    }
}

@Composable
private fun PlayerVitalsCard(state: GameHudState) {
    Column(
        modifier = Modifier
            .width(214.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(HudGlass)
            .border(1.dp, MistSilver.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = state.equippedWeapon.displayName.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = Color(state.equippedWeapon.accentHex),
                maxLines = 1
            )
            Text(
                text = stringResource(R.string.deflect_count_label, state.parryCount),
                style = MaterialTheme.typography.labelSmall,
                color = PostureGold
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        SegmentedBar(
            progress = state.playerHp / state.playerMaxHp.coerceAtLeast(1f),
            fillColor = VitalityCrimson,
            height = 7.dp
        )
        Spacer(modifier = Modifier.height(5.dp))
        GlowingOrangePostureBar(
            progress = state.playerPosture / state.playerMaxPosture.coerceAtLeast(1f),
            height = 5.dp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.status_shinobi_spirit),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = MistSilver
            )
            for (i in 0 until state.maxSpiritOrbs) {
                val filled = state.spiritOrbs >= (i + 1)
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (filled) ShinobiTeal else Color(0x44364254))
                        .border(1.dp, if (filled) AshParchment else MistSilver.copy(alpha = 0.35f), CircleShape)
                )
            }
            if (state.ironLotusActive) {
                Text(
                    text = "LOTUS",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                    color = PostureGold
                )
            }
        }
    }
}

@Composable
private fun CoopAllyVitalsCard(state: GameHudState) {
    Column(
        modifier = Modifier
            .width(214.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(HudGlass)
            .border(
                width = 1.dp,
                color = if (state.remoteDowned) CrimsonLacquer else ShinobiTeal.copy(alpha = 0.5f),
                shape = RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ALLY • ${state.remotePlayerName.uppercase()}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = if (state.remoteDowned) CrimsonLacquer else ShinobiTeal,
                maxLines = 1
            )
            if (state.remoteDowned) {
                Text(
                    text = "DOWNED",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                    color = CrimsonLacquer
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        SegmentedBar(
            progress = if (state.remoteDowned) state.remoteReviveProgress else state.remoteHp / state.remoteMaxHp.coerceAtLeast(1f),
            fillColor = if (state.remoteDowned) PostureGold else ShinobiTeal,
            height = 5.dp
        )
    }
}

@Composable
private fun EnemyDuelStatus(state: GameHudState) {
    Column(
        modifier = Modifier
            .width(314.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(HudGlass)
            .border(1.dp, CrimsonLacquer.copy(alpha = 0.42f), RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = state.enemyName,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 12.5.sp),
                    color = AshParchment
                )
                for (p in 1..state.enemyTotalPhases) {
                    val activeNode = p >= state.enemyPhase
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (activeNode) CrimsonLacquer else Color(0x44282E38))
                            .border(1.dp, AshParchment.copy(alpha = 0.65f), CircleShape)
                    )
                }
            }
            val rightLabel = when {
                state.multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1 -> "RD ${state.currentRound}/3 • ${state.playerRoundsWon}-${state.remoteRoundsWon}"
                state.multiplayerMode == MultiplayerMode.COOP_BOSS_RAID -> "CO-OP RAID"
                state.isForestCampaign && state.isBossStage -> "STAGE 10/10 • BOSS"
                state.isForestCampaign -> "ST ${state.currentStage}/10 • W${state.currentWave}/${state.totalStageWaves}"
                else -> "CH ${state.currentChapter}/4"
            }
            Text(
                text = rightLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (state.multiplayerMode == MultiplayerMode.COOP_BOSS_RAID) ShinobiTeal else EmberAmber
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        SegmentedBar(
            progress = state.enemyHp / state.enemyMaxHp.coerceAtLeast(1f),
            fillColor = CrimsonLacquer,
            height = 7.dp
        )
        Spacer(modifier = Modifier.height(5.dp))
        GlowingOrangePostureBar(
            progress = state.enemyPosture / state.enemyMaxPosture.coerceAtLeast(1f),
            height = 7.dp,
            centeredExpand = true
        )
    }
}

@Composable
private fun GlowingOrangePostureBar(
    progress: Float,
    height: androidx.compose.ui.unit.Dp,
    centeredExpand: Boolean = false
) {
    val frac = progress.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xAA17130D))
            .border(
                width = if (frac > 0.65f) 1.2.dp else 0.7.dp,
                color = EmberAmber.copy(alpha = 0.35f + frac * 0.6f),
                shape = RoundedCornerShape(4.dp)
            ),
        contentAlignment = if (centeredExpand) Alignment.Center else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(frac)
                .fillMaxHeight()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color(0xFFFF6A00), EmberAmber, PostureGold, Color(0xFFFF9800))
                    )
                )
        )
    }
}

@Composable
private fun UtilityActionsRow(
    audioEnabled: Boolean,
    hapticsEnabled: Boolean,
    fps: Int,
    isMultiplayer: Boolean,
    onToggleAudio: () -> Unit,
    onToggleHaptics: () -> Unit,
    onTogglePause: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "${fps} FPS",
            style = MaterialTheme.typography.labelSmall,
            color = MistSilver.copy(alpha = 0.7f),
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(HudGlass)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )

        IconButton(
            onClick = onToggleAudio,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(48.dp)
                .clip(CircleShape)
                .background(HudGlass)
                .border(1.dp, MistSilver.copy(alpha = 0.25f), CircleShape)
                .testTag("btn_audio_toggle")
        ) {
            Icon(
                imageVector = if (audioEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                contentDescription = stringResource(R.string.cd_audio_toggle),
                tint = if (audioEnabled) AshParchment else MistSilver.copy(alpha = 0.45f),
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(
            onClick = onToggleHaptics,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(48.dp)
                .clip(CircleShape)
                .background(HudGlass)
                .border(1.dp, MistSilver.copy(alpha = 0.25f), CircleShape)
                .testTag("btn_haptics_toggle")
        ) {
            Icon(
                imageVector = Icons.Rounded.Vibration,
                contentDescription = stringResource(R.string.cd_haptics_toggle),
                tint = if (hapticsEnabled) PostureGold else MistSilver.copy(alpha = 0.45f),
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(
            onClick = onTogglePause,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(48.dp)
                .clip(CircleShape)
                .background(HudGlass)
                .border(1.dp, MistSilver.copy(alpha = 0.25f), CircleShape)
                .testTag("btn_pause")
        ) {
            Icon(
                imageVector = Icons.Rounded.Pause,
                contentDescription = if (isMultiplayer) "Leave match" else stringResource(R.string.cd_pause),
                tint = AshParchment,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun SegmentedBar(progress: Float, fillColor: Color, height: androidx.compose.ui.unit.Dp) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0x991A1F2B))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(fillColor)
        )
    }
}

@Composable
private fun CombatCalloutBanner(banner: CombatBanner, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = banner != CombatBanner.NONE,
        enter = fadeIn() + scaleIn(initialScale = 0.85f),
        exit = fadeOut() + scaleOut(),
        modifier = modifier
    ) {
        val (text, color) = when (banner) {
            CombatBanner.DEFLECTED -> stringResource(R.string.banner_deflected) to PostureGold
            CombatBanner.PERFECT_DODGE -> "SHADOW SLIP — PERFECT DODGE!" to ShinobiTeal
            CombatBanner.DEATHBLOW_READY -> "DEATHBLOW READY • TAP SLASH!" to CrimsonLacquer
            CombatBanner.IMMORTAL_SEVERED -> stringResource(R.string.banner_shinobi_executed) to CrimsonLacquer
            CombatBanner.PERILOUS -> "危  PERILOUS STRIKE" to CrimsonLacquer
            CombatBanner.PHASE_TWO_AWAKENED -> "PHASE II — ECLIPSE AWAKENED" to Color(0xFFB366FF)
            CombatBanner.IRON_LOTUS_ACTIVE -> "IRON LOTUS STANCE — AUTO DEFLECT" to PostureGold
            CombatBanner.ALLY_DOWNED -> "WARRIOR WOUNDED — MOVE CLOSE TO REVIVE" to CrimsonLacquer
            CombatBanner.ALLY_REVIVED -> "SHINOBI REVIVED — FIGHT ON" to ShinobiTeal
            CombatBanner.ROUND_WON -> "ROUND VICTORY" to PostureGold
            CombatBanner.ROUND_LOST -> "ROUND LOST" to CrimsonLacquer
            CombatBanner.NONE -> "" to Color.Transparent
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xCC0B0D12))
                .border(1.5.dp, color.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                .padding(horizontal = 20.dp, vertical = 6.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = color
            )
        }
    }
}

@Composable
private fun TitleScreenOverlay(
    armory: ArmoryState,
    assetState: GitHubAssetsUiState,
    onOpenChapterMap: () -> Unit,
    onOpenArmory: () -> Unit,
    onOpenMultiplayer: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    colors = listOf(Color(0xD8090B10), Color(0x66090B10), Color(0xB8090B10))
                )
            )
            .padding(horizontal = 34.dp, vertical = 22.dp)
    ) {
        // Top-right Gold, Graphics badge & Settings Gear Button
        Row(
            modifier = Modifier.align(Alignment.TopEnd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(HudGlass)
                    .border(1.dp, PostureGold.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = PostureGold, modifier = Modifier.size(16.dp))
                    Text("${armory.gold} GOLD", style = MaterialTheme.typography.labelMedium, color = PostureGold)
                }
                Text("•", color = MistSilver.copy(alpha = 0.4f))
                Text(
                    text = assetState.graphicsQuality.displayName.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = ShinobiTeal
                )
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(HudGlass)
                    .border(1.dp, PostureGold.copy(alpha = 0.45f), CircleShape)
                    .testTag("btn_open_settings")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings & 3D Asset Slots",
                    tint = AshParchment
                )
            }
        }

        Column(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "CHAPTER I: THE ASH-FALLEN FOREST • STAGES 1–10",
                style = MaterialTheme.typography.labelMedium,
                color = EmberAmber
            )
            Text(
                text = "RONIN OF THE ASH",
                style = MaterialTheme.typography.displayLarge,
                color = AshParchment
            )
            Text(
                text = "Battle Shadow Ninjas beneath moonlit sakura blossoms, trigger time-slowing Perfect Step-Dodges, and conquer the Corrupted Warlord.",
                style = MaterialTheme.typography.bodyMedium,
                color = MistSilver,
                modifier = Modifier.width(440.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onOpenChapterMap,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonLacquer,
                        contentColor = AshParchment
                    ),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(50.dp)
                        .testTag("btn_enter_shrine")
                ) {
                    Text(
                        text = "CHAPTER MAP",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                OutlinedButton(
                    onClick = onOpenArmory,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(50.dp)
                        .testTag("btn_open_armory")
                ) {
                    Icon(Icons.Rounded.Shield, null, tint = PostureGold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "DOJO ARMORY",
                        style = MaterialTheme.typography.labelMedium,
                        color = PostureGold
                    )
                }

                Button(
                    onClick = onOpenMultiplayer,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF172C33),
                        contentColor = ShinobiTeal
                    ),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(50.dp)
                        .testTag("btn_open_multiplayer")
                ) {
                    Icon(Icons.Rounded.Groups, null, tint = ShinobiTeal, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "PLAY WITH A FRIEND",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .clip(RoundedCornerShape(8.dp))
                .background(HudGlass)
                .border(1.dp, MistSilver.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("EQUIPPED ARTS & ASSETS", style = MaterialTheme.typography.labelSmall, color = PostureGold)
            Text("BLADE: ${armory.equippedWeapon.displayName}", style = MaterialTheme.typography.bodyMedium, color = Color(armory.equippedWeapon.accentHex))
            Text("ARTS: ${armory.equippedAbility1.displayName} • ${armory.equippedAbility2.displayName}", style = MaterialTheme.typography.bodyMedium, color = AshParchment)
            Text("STAGE UNLOCKED: ${armory.maxUnlockedStage}/10 • ${assetState.discoveredGlbs.size} .GLB", style = MaterialTheme.typography.labelSmall, color = MistSilver)
        }
    }
}

@Composable
private fun ModalOutcomeOverlay(
    title: String,
    subtitle: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    accent: Color = AshParchment
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB807090E))
            .clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(430.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(AshObsidian.copy(alpha = 0.94f))
                .border(1.5.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = accent,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MistSilver,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onPrimary,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLacquer, contentColor = AshParchment),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("btn_modal_primary")
                ) {
                    Text(primaryLabel, style = MaterialTheme.typography.labelMedium)
                }
                if (secondaryLabel != null && onSecondary != null) {
                    OutlinedButton(
                        onClick = onSecondary,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("btn_modal_secondary")
                    ) {
                        Text(secondaryLabel, style = MaterialTheme.typography.labelMedium, color = AshParchment)
                    }
                }
            }
        }
    }
}
