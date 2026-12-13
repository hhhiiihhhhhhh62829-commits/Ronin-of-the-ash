package com.example.game.combat

import com.example.game.armory.ArmoryState
import com.example.game.armory.ArmorColorPreset
import com.example.game.armory.ShinobiAbility
import com.example.game.armory.WeaponType
import com.example.game.assets.GitHubAssetManager
import com.example.game.audio.CombatAudioEngine
import com.example.game.audio.ShrineMusicEngine
import com.example.game.graphics.BladeTrailRibbon
import com.example.game.graphics.ParticlePool
import com.example.game.graphics.TrailStyle
import com.example.game.input.HapticFeedbackManager
import com.example.game.math.Math3D
import com.example.game.math.Vec3
import com.example.game.multiplayer.BossNetSnapshot
import com.example.game.multiplayer.MultiplayerMode
import com.example.game.multiplayer.NetCombatEvent
import com.example.game.multiplayer.PlayerLoadoutPacket
import com.example.game.multiplayer.PlayerNetSnapshot
import com.example.game.multiplayer.RemoteInterpolator
import com.example.game.multiplayer.WebRtcPeerManager
import com.example.game.physics.CharacterPose
import com.example.game.physics.CombatAnimState
import com.example.game.physics.DodgeAfterimage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

class GameEngine(
    private val haptics: HapticFeedbackManager?,
    private val audio: CombatAudioEngine?,
    private val music: ShrineMusicEngine? = null,
    private val onAwardGold: ((Int) -> Unit)? = null,
    private val assetManager: GitHubAssetManager? = null,
    private val onStageUnlocked: ((Int) -> Unit)? = null
) {
    private val _hudState = MutableStateFlow(GameHudState())
    val hudState: StateFlow<GameHudState> = _hudState.asStateFlow()

    @Volatile var phase: GamePhase = GamePhase.TITLE
    @Volatile var multiplayerMode: MultiplayerMode = MultiplayerMode.NONE
    @Volatile var isMultiplayerHost: Boolean = true
    private var peerManager: WebRtcPeerManager? = null

    @Volatile private var inputMoveX = 0f
    @Volatile private var inputMoveY = 0f
    @Volatile private var guardHeld = false

    @Volatile private var queuedLightSlash = false
    @Volatile private var queuedHeavyThrust = false
    @Volatile private var queuedDeflectTap = false
    @Volatile private var queuedStepDodge = false
    @Volatile private var queuedAbilitySlot = 0 // 0=none, 1=slot1, 2=slot2
    @Volatile private var queuedJumpFlip = false
    @Volatile private var queuedToggleLock = false

    // Story, Chapter 1 10-Stage Forest & Armory state
    @Volatile var currentChapter = 1
    @Volatile var isForestCampaign = false
    @Volatile var currentStage = 1
    @Volatile var maxUnlockedStage = 1
    var currentWave = 1
    var totalStageWaves = 2
    private var dialogueIndex = 0
    private var mangaPanels: List<MangaCutscenePanel> = emptyList()
    private var mangaPanelIndex = 0
    private var mangaMilestone = MangaCutsceneMilestone.BEFORE_STAGE_1
    var equippedWeapon: WeaponType = WeaponType.MORTAL_KATANA
    var ability1: ShinobiAbility = ShinobiAbility.CRIMSON_BLOSSOM_SLASH
    var ability2: ShinobiAbility = ShinobiAbility.ASH_STEP
    var equippedArmorColor: ArmorColorPreset = ArmorColorPreset.OBSIDIAN_ASH
    var ability1Cooldown = 0f
    var ability2Cooldown = 0f
    var lastGoldReward = 0

    // Player 1 state
    val playerPos = Vec3(0f, 0f, 4.8f)
    val playerVel = Vec3()
    var playerYaw = PI.toFloat()
    var playerHp = 100f
    val playerMaxHp = 100f
    var playerPosture = 0f
    val playerMaxPosture = 100f
    var spiritOrbs = 2.0f
    var playerAnim = CombatAnimState.IDLE
    var playerStateTimer = 0f
    var playerStateDuration = 0.4f
    var playerWalkPhase = 0f
    var comboStep = 0
    var comboWindowTimer = 0f
    var deflectWindowTimer = 0f
    var ironLotusTimer = 0f
    var invulnTimer = 0f
    var playerHasHitCurrentSwing = false
    var crimsonSecondHitDone = false
    var lightningSpawnedThisCast = false
    var lockedOn = true
    var parryCount = 0
    var playerVerticalVel = 0f
    var playerDowned = false
    var playerReviveProgress = 0f
    private val deathblowStartPos = Vec3()
    private val deathblowEndPos = Vec3()

    // Remote Player 2 state (1v1 Honor Duel opponent OR 2-Player Co-Op ally)
    val remoteInterpolator = RemoteInterpolator()
    val remotePos = Vec3(0f, 0f, -5.2f)
    val remoteVel = Vec3()
    var remoteYaw = 0f
    var remotePlayerName = "Friend Ronin"
    var remoteWeapon = WeaponType.MORTAL_KATANA
    var remoteArmorColor = ArmorColorPreset.CRIMSON_BLOODMOON
    var remotePostureBrokenTimer = 0f
    var playerRoundsWon = 0
    var remoteRoundsWon = 0
    var currentRound = 1
    private var roundTransitionTimer = 0f
    private var netSeq = 0
    private var netSendAccum = 0f

    // Enemy / Co-Op Boss state
    var enemyArchetype = EnemyArchetype.GENERAL_KUROSAWA
    val enemyPos = Vec3(0f, 0f, -4.6f)
    val enemyVel = Vec3()
    var enemyYaw = 0f
    var enemyHp = enemyArchetype.maxHp
    var enemyMaxHpEffective = enemyArchetype.maxHp
    var enemyPosture = 0f
    var enemyMaxPostureEffective = enemyArchetype.maxPosture
    var enemyPhase = 1
    var enemyAnim = CombatAnimState.IDLE
    var enemyStateTimer = 0f
    var enemyStateDuration = 0.5f
    var enemyWalkPhase = 0f
    var enemyAiCooldown = 1.1f
    var enemyComboRemaining = 0
    var enemyHasHitCurrentSwing = false
    var enemyPerilous = false
    var enemyPostureBrokenTimer = 0f
    private var bossVerticalVel = 0f
    private var didSmokeTeleport = false
    private var didSlamBurst = false

    // Active arena shockwaves, Lightning Reversal bolts, Stage 1–9 Shadow Ninjas & Dodge Afterimages
    val shockwaves = Array(4) { ActiveShockwave() }
    val lightningBolts = Array(4) { ActiveLightningBolt() }
    val stageNinjas = Array(4) { StageNinjaUnit(id = it) }
    var lockedNinjaIndex = 0
    val dodgeAfterimages = Array(6) { DodgeAfterimage() }
    var perfectDodgeTimer = 0f
    private var afterimageSpawnAccum = 0f

    // Camera & directional shake + slow-mo
    val cameraEye = Vec3(0f, 3.2f, 10.0f)
    val cameraTarget = Vec3(0f, 1.3f, 0f)
    var cameraYaw = PI.toFloat()
    var cameraShake = 0f
    private val shakeDir = Vec3(1f, 0.3f, 0f)
    var skyFlash = 0f

    // Dynamic spark point light on clash/deflect
    val clashLightPos = Vec3()
    val clashLightColor = Vec3()
    var clashLightTimer = 0f

    // Poses
    val playerPose = CharacterPose()
    val enemyPose = CharacterPose()
    val remotePose = CharacterPose()

    var simTime = 0f
    private var hitstopTimer = 0f
    private var bannerTimer = 0f
    private var activeBanner = CombatBanner.NONE
    private var nextChapterDelay = 0f

    @Volatile var lockScreenX = 0.5f
    @Volatile var lockScreenY = 0.42f
    @Volatile var lockOnVisible = false
    @Volatile var currentFps = 60

    private val arenaRadius = 17.5f
    private var hudEmitAccum = 0f

    init {
        resetChapter(chapter = 1, targetPhase = GamePhase.TITLE)
    }

    fun applyArmoryLoadout(state: ArmoryState) {
        equippedWeapon = state.equippedWeapon
        ability1 = state.equippedAbility1
        ability2 = state.equippedAbility2
        equippedArmorColor = state.equippedArmorColor
        maxUnlockedStage = max(maxUnlockedStage, state.maxUnlockedStage)
        emitHudSnapshot()
    }

    fun setMoveInput(x: Float, y: Float) {
        inputMoveX = x.coerceIn(-1f, 1f)
        inputMoveY = y.coerceIn(-1f, 1f)
    }

    fun onLightSlash() { queuedLightSlash = true }
    fun onHeavyThrust() { queuedHeavyThrust = true }
    fun onDeflectPressed(held: Boolean) {
        if (held && !guardHeld) queuedDeflectTap = true
        guardHeld = held
    }
    fun onStepDodge() { queuedStepDodge = true }
    fun onShinobiArt() { queuedAbilitySlot = 1 }
    fun onShinobiAbilitySlot(slot: Int) { queuedAbilitySlot = slot.coerceIn(1, 2) }
    fun onJumpFlip() { queuedJumpFlip = true }
    fun onToggleLockOn() { queuedToggleLock = true }

    fun setHapticsEnabled(enabled: Boolean) {
        haptics?.enabled = enabled
        emitHudSnapshot()
    }

    fun setAudioEnabled(enabled: Boolean) {
        audio?.enabled = enabled
        music?.enabled = enabled
        emitHudSnapshot()
    }

    fun returnToTitle() {
        peerManager = null
        multiplayerMode = MultiplayerMode.NONE
        isForestCampaign = false
        resetChapter(chapter = 1, targetPhase = GamePhase.TITLE)
        music?.intenseCombat = false
        emitHudSnapshot()
    }

    fun openChapterMap() {
        peerManager = null
        multiplayerMode = MultiplayerMode.NONE
        phase = GamePhase.CHAPTER_SELECT
        music?.intenseCombat = false
        haptics?.tickLight()
        emitHudSnapshot()
    }

    fun startForestStage(stage: Int, skipPreCutscene: Boolean = false) {
        peerManager = null
        multiplayerMode = MultiplayerMode.NONE
        isForestCampaign = true
        lastGoldReward = 0
        currentStage = stage.coerceIn(1, 10)
        val spec = ForestStages.forStage(currentStage)

        val preMilestone = when (currentStage) {
            1 -> MangaCutsceneMilestone.BEFORE_STAGE_1
            5 -> MangaCutsceneMilestone.BEFORE_STAGE_5
            10 -> MangaCutsceneMilestone.BEFORE_STAGE_10
            else -> null
        }

        if (!skipPreCutscene && preMilestone != null) {
            setupForestStageCombatState(spec, GamePhase.MANGA_CUTSCENE)
            mangaMilestone = preMilestone
            mangaPanels = MangaCutscenes.forMilestone(preMilestone)
            mangaPanelIndex = 0
            music?.intenseCombat = false
            audio?.play(CombatAudioEngine.SoundKind.PERILOUS_GONG)
        } else {
            setupForestStageCombatState(spec, GamePhase.PLAYING)
            music?.intenseCombat = true
            music?.setPaused(false)
            audio?.play(CombatAudioEngine.SoundKind.PERILOUS_GONG)
        }
        haptics?.tickLight()
        emitHudSnapshot()
    }

    fun advanceMangaPanel() {
        if (phase != GamePhase.MANGA_CUTSCENE) return
        if (mangaPanelIndex + 1 < mangaPanels.size) {
            mangaPanelIndex++
            haptics?.tickLight()
        } else {
            finishMangaCutscene()
        }
        emitHudSnapshot()
    }

    fun skipMangaCutscene() {
        if (phase != GamePhase.MANGA_CUTSCENE) return
        finishMangaCutscene()
        emitHudSnapshot()
    }

    private fun finishMangaCutscene() {
        if (mangaMilestone == MangaCutsceneMilestone.AFTER_STAGE_10) {
            phase = GamePhase.VICTORY
            music?.intenseCombat = false
            activeBanner = CombatBanner.NONE
        } else {
            phase = GamePhase.PLAYING
            music?.intenseCombat = true
            music?.setPaused(false)
            audio?.play(CombatAudioEngine.SoundKind.PERILOUS_GONG)
            haptics?.heavyImpact()
        }
    }

    fun startStoryMode() {
        peerManager = null
        multiplayerMode = MultiplayerMode.NONE
        isForestCampaign = false
        lastGoldReward = 0
        resetChapter(chapter = 1, targetPhase = GamePhase.STORY_DIALOGUE)
        music?.intenseCombat = false
        audio?.play(CombatAudioEngine.SoundKind.PERILOUS_GONG)
        haptics?.tickLight()
        emitHudSnapshot()
    }

    fun startMultiplayerMatch(
        mode: MultiplayerMode,
        isHost: Boolean,
        coopChapter: Int,
        remoteLoadout: PlayerLoadoutPacket?,
        manager: WebRtcPeerManager
    ) {
        peerManager = manager
        multiplayerMode = mode
        isMultiplayerHost = isHost
        lastGoldReward = 0
        playerRoundsWon = 0
        remoteRoundsWon = 0
        currentRound = 1
        roundTransitionTimer = 0f

        remotePlayerName = remoteLoadout?.playerName ?: "Friend Ronin"
        remoteWeapon = remoteLoadout?.weapon ?: WeaponType.MORTAL_KATANA
        remoteArmorColor = remoteLoadout?.armorColor ?: ArmorColorPreset.CRIMSON_BLOODMOON

        val chapter = if (mode == MultiplayerMode.COOP_BOSS_RAID) coopChapter.coerceIn(1, 4) else 1
        resetChapter(chapter = chapter, targetPhase = GamePhase.PLAYING)

        if (mode == MultiplayerMode.HONOR_DUEL_1V1) {
            if (isHost) {
                playerPos.set(0f, 0f, 5.4f)
                playerYaw = PI.toFloat()
                remoteInterpolator.reset(-5.4f, 0f)
            } else {
                playerPos.set(0f, 0f, -5.4f)
                playerYaw = 0f
                remoteInterpolator.reset(5.4f, PI.toFloat())
            }
            remotePos.set(remoteInterpolator.x, 0f, remoteInterpolator.z)
            remoteYaw = remoteInterpolator.yaw
        } else {
            // Co-Op Boss Raid: two players start side by side facing the scaled Boss
            enemyArchetype = EnemyArchetype.forChapter(chapter)
            enemyMaxHpEffective = enemyArchetype.maxHp * 1.85f
            enemyMaxPostureEffective = enemyArchetype.maxPosture * 1.55f
            enemyHp = enemyMaxHpEffective
            enemyPosture = 0f
            if (isHost) {
                playerPos.set(-1.9f, 0f, 5.4f)
                remoteInterpolator.reset(5.4f, PI.toFloat())
                remoteInterpolator.x = 1.9f
            } else {
                playerPos.set(1.9f, 0f, 5.4f)
                remoteInterpolator.reset(5.4f, PI.toFloat())
                remoteInterpolator.x = -1.9f
            }
            playerYaw = PI.toFloat()
            remotePos.set(remoteInterpolator.x, 0f, remoteInterpolator.z)
            remoteYaw = PI.toFloat()
        }

        music?.intenseCombat = true
        music?.setPaused(false)
        audio?.play(CombatAudioEngine.SoundKind.PERILOUS_GONG)
        haptics?.heavyImpact()
        emitHudSnapshot()
    }

    fun handleIncomingNetworkEvent(event: NetCombatEvent) {
        if (multiplayerMode == MultiplayerMode.NONE) return
        when (event) {
            is NetCombatEvent.Loadout -> {
                remotePlayerName = event.packet.playerName
                remoteWeapon = event.packet.weapon
                remoteArmorColor = event.packet.armorColor
            }
            is NetCombatEvent.StrikeHit -> {
                if (multiplayerMode != MultiplayerMode.HONOR_DUEL_1V1 || phase != GamePhase.PLAYING) return
                handleIncomingPvpHit(event)
            }
            is NetCombatEvent.DeflectedYou -> {
                if (multiplayerMode != MultiplayerMode.HONOR_DUEL_1V1) return
                playerPosture = min(playerMaxPosture, playerPosture + event.postureDamage)
                playerAnim = CombatAnimState.STAGGERED
                playerStateTimer = 0f
                playerStateDuration = 0.48f
                audio?.play(CombatAudioEngine.SoundKind.DEFLECT_CLANG)
                haptics?.deflectClang()
            }
            is NetCombatEvent.LightningBolt -> {
                spawnLightningBolt(
                    origin = Vec3(event.ox, event.oy, event.oz),
                    dirX = event.dx,
                    dirZ = event.dz,
                    fromLocalPlayer = false
                )
                audio?.play(CombatAudioEngine.SoundKind.LIGHTNING_SLAM)
            }
            is NetCombatEvent.CoopBossDamage -> {
                if (multiplayerMode != MultiplayerMode.COOP_BOSS_RAID || !isMultiplayerHost) return
                applyCoopBossDamageFromRemote(event)
            }
            is NetCombatEvent.RevivePulse -> {
                if (multiplayerMode != MultiplayerMode.COOP_BOSS_RAID) return
                if (playerDowned) {
                    playerReviveProgress = event.newProgress
                    if (event.revived) {
                        playerDowned = false
                        playerHp = playerMaxHp * 0.55f
                        playerPosture = 0f
                        playerReviveProgress = 0f
                        playerAnim = CombatAnimState.IDLE
                        activeBanner = CombatBanner.ALLY_REVIVED
                        bannerTimer = 1.6f
                        audio?.play(CombatAudioEngine.SoundKind.DEFLECT_CLANG)
                        haptics?.heavyImpact()
                    }
                }
            }
            is NetCombatEvent.DuelRoundResult -> {
                if (multiplayerMode != MultiplayerMode.HONOR_DUEL_1V1 || isMultiplayerHost) return
                playerRoundsWon = event.guestRounds
                remoteRoundsWon = event.hostRounds
                currentRound = event.nextRound
                if (event.matchWinnerSlot == 2) {
                    finishHonorDuelMatch(localWon = true)
                } else if (event.matchWinnerSlot == 1) {
                    finishHonorDuelMatch(localWon = false)
                } else {
                    roundTransitionTimer = 1.8f
                    activeBanner = if (playerHp > 0.1f) CombatBanner.ROUND_WON else CombatBanner.ROUND_LOST
                    bannerTimer = 1.8f
                }
            }
            is NetCombatEvent.RematchRequest -> {
                peerManager?.let { pm ->
                    startMultiplayerMatch(
                        mode = multiplayerMode,
                        isHost = isMultiplayerHost,
                        coopChapter = currentChapter,
                        remoteLoadout = pm.sessionState.value.remoteLoadout,
                        manager = pm
                    )
                }
            }
        }
    }

    fun requestMultiplayerRematch() {
        val pm = peerManager ?: return
        pm.sendEvent(NetCombatEvent.RematchRequest)
        startMultiplayerMatch(
            mode = multiplayerMode,
            isHost = isMultiplayerHost,
            coopChapter = currentChapter,
            remoteLoadout = pm.sessionState.value.remoteLoadout,
            manager = pm
        )
    }

    fun advanceDialogue() {
        if (phase != GamePhase.STORY_DIALOGUE) return
        if (dialogueIndex + 1 < enemyArchetype.dialogue.size) {
            dialogueIndex++
            haptics?.tickLight()
        } else {
            beginChapterCombat()
        }
        emitHudSnapshot()
    }

    fun skipDialogue() {
        if (phase != GamePhase.STORY_DIALOGUE) return
        beginChapterCombat()
    }

    private fun beginChapterCombat() {
        phase = GamePhase.PLAYING
        music?.intenseCombat = true
        audio?.play(CombatAudioEngine.SoundKind.PERILOUS_GONG)
        haptics?.heavyImpact()
        emitHudSnapshot()
    }

    fun togglePause() {
        if (multiplayerMode != MultiplayerMode.NONE) return
        phase = when (phase) {
            GamePhase.PLAYING -> {
                music?.setPaused(true)
                GamePhase.PAUSED
            }
            GamePhase.PAUSED -> {
                music?.setPaused(false)
                GamePhase.PLAYING
            }
            else -> phase
        }
        emitHudSnapshot()
    }

    fun restartCurrentChapter() {
        if (isForestCampaign) {
            startForestStage(currentStage, skipPreCutscene = true)
            return
        }
        resetChapter(chapter = currentChapter, targetPhase = GamePhase.PLAYING)
        music?.intenseCombat = true
        music?.setPaused(false)
        emitHudSnapshot()
    }

    private fun setupForestStageCombatState(spec: ForestStageSpec, targetPhase: GamePhase) {
        currentChapter = 1
        currentWave = 1
        totalStageWaves = spec.waveSizes.size.coerceAtLeast(1)
        enemyArchetype = if (spec.isBossStage) EnemyArchetype.LORD_AKUMA else EnemyArchetype.GENERAL_KUROSAWA
        enemyMaxHpEffective = spec.enemyHp
        enemyMaxPostureEffective = spec.enemyPosture

        playerPos.set(0f, 0f, 5.4f)
        playerVel.set(0f, 0f, 0f)
        playerYaw = PI.toFloat()
        playerHp = playerMaxHp
        playerPosture = 0f
        spiritOrbs = 2.0f
        ability1Cooldown = 0f
        ability2Cooldown = 0f
        ironLotusTimer = 0f
        playerDowned = false
        playerReviveProgress = 0f
        playerAnim = CombatAnimState.IDLE
        playerStateTimer = 0f
        comboStep = 0
        deflectWindowTimer = 0f
        invulnTimer = 0f
        playerVerticalVel = 0f
        lockedOn = true
        parryCount = 0
        guardHeld = false
        perfectDodgeTimer = 0f
        for (a in dodgeAfterimages) a.active = false
        clearQueuedInputs()

        for (sw in shockwaves) sw.active = false
        for (lb in lightningBolts) lb.active = false
        for (n in stageNinjas) n.alive = false

        if (spec.isBossStage) {
            enemyPos.set(0f, 0f, -5.0f)
            enemyVel.set(0f, 0f, 0f)
            enemyYaw = 0f
            enemyHp = spec.enemyHp
            enemyPosture = 0f
            enemyPhase = 1
            enemyAnim = CombatAnimState.IDLE
            enemyStateTimer = 0f
            enemyStateDuration = 0.5f
            enemyAiCooldown = 0.9f
            enemyComboRemaining = 0
            enemyHasHitCurrentSwing = false
            enemyPerilous = false
            enemyPostureBrokenTimer = 0f
        } else {
            spawnNinjaWave(spec, waveIdx = 0)
        }

        cameraYaw = PI.toFloat()
        cameraEye.set(0f, 2.8f, 9.8f)
        cameraTarget.set(0f, 1.3f, 0.5f)
        activeBanner = CombatBanner.NONE
        bannerTimer = 0f
        nextChapterDelay = 0f
        phase = targetPhase
    }

    private fun spawnNinjaWave(spec: ForestStageSpec, waveIdx: Int) {
        val count = spec.waveSizes.getOrElse(waveIdx) { 2 }.coerceIn(1, stageNinjas.size)
        for (n in stageNinjas) n.alive = false
        for (i in 0 until count) {
            val spread = (i - (count - 1) * 0.5f) * 2.5f
            val n = stageNinjas[i]
            n.alive = true
            n.pos.set(spread, 0f, -4.6f - (i % 2) * 1.3f)
            n.vel.set(0f, 0f, 0f)
            n.yaw = 0f
            n.maxHp = spec.enemyHp
            n.hp = spec.enemyHp
            n.maxPosture = spec.enemyPosture
            n.posture = 0f
            n.anim = CombatAnimState.IDLE
            n.stateTimer = 0f
            n.stateDuration = 0.45f
            n.walkPhase = i * 1.1f
            n.aiCooldown = (0.75f + i * 0.48f) / spec.aggressionMult
            n.comboRemaining = 0
            n.hasHitCurrentSwing = false
            n.postureBrokenTimer = 0f
            n.deathFadeTimer = 0f
        }
        lockedNinjaIndex = 0
        syncMirrorEnemyFromLockedNinja()
    }

    fun isForestWaveMode(): Boolean =
        isForestCampaign &&
            multiplayerMode == MultiplayerMode.NONE &&
            !ForestStages.forStage(currentStage).isBossStage

    private fun resetChapter(chapter: Int, targetPhase: GamePhase) {
        currentChapter = chapter.coerceIn(1, 4)
        dialogueIndex = 0
        enemyArchetype = EnemyArchetype.forChapter(currentChapter)
        enemyMaxHpEffective = enemyArchetype.maxHp
        enemyMaxPostureEffective = enemyArchetype.maxPosture

        playerPos.set(0f, 0f, 5.2f)
        playerVel.set(0f, 0f, 0f)
        playerYaw = PI.toFloat()
        playerHp = playerMaxHp
        playerPosture = 0f
        spiritOrbs = 2.0f
        ability1Cooldown = 0f
        ability2Cooldown = 0f
        ironLotusTimer = 0f
        playerDowned = false
        playerReviveProgress = 0f
        playerAnim = CombatAnimState.IDLE
        playerStateTimer = 0f
        comboStep = 0
        deflectWindowTimer = 0f
        invulnTimer = 0f
        playerVerticalVel = 0f
        lockedOn = true
        if (currentChapter == 1 && multiplayerMode == MultiplayerMode.NONE) parryCount = 0
        guardHeld = false
        perfectDodgeTimer = 0f
        for (a in dodgeAfterimages) a.active = false
        for (n in stageNinjas) n.alive = false
        clearQueuedInputs()

        enemyPos.set(0f, 0f, -4.8f)
        enemyVel.set(0f, 0f, 0f)
        enemyYaw = 0f
        enemyHp = enemyMaxHpEffective
        enemyPosture = 0f
        enemyPhase = 1
        enemyAnim = CombatAnimState.IDLE
        enemyStateTimer = 0f
        enemyStateDuration = 0.5f
        enemyAiCooldown = 1.0f
        enemyComboRemaining = 0
        enemyHasHitCurrentSwing = false
        enemyPerilous = false
        enemyPostureBrokenTimer = 0f
        remotePostureBrokenTimer = 0f
        bossVerticalVel = 0f
        didSmokeTeleport = false
        didSlamBurst = false

        for (sw in shockwaves) sw.active = false
        for (lb in lightningBolts) lb.active = false

        cameraYaw = PI.toFloat()
        cameraEye.set(0f, 2.8f, 9.8f)
        cameraTarget.set(0f, 1.3f, 0.5f)
        activeBanner = CombatBanner.NONE
        bannerTimer = 0f
        nextChapterDelay = 0f
        phase = targetPhase
        emitHudSnapshot()
    }

    private fun clearQueuedInputs() {
        queuedLightSlash = false
        queuedHeavyThrust = false
        queuedDeflectTap = false
        queuedStepDodge = false
        queuedAbilitySlot = 0
        queuedJumpFlip = false
        queuedToggleLock = false
    }

    fun step(
        rawDt: Float,
        particles: ParticlePool?,
        playerTrail: BladeTrailRibbon?,
        enemyTrail: BladeTrailRibbon?,
        remoteTrail: BladeTrailRibbon? = null
    ) {
        val realDt = rawDt.coerceIn(0.001f, 0.033f)
        if (perfectDodgeTimer > 0f) {
            perfectDodgeTimer = max(0f, perfectDodgeTimer - realDt)
        }
        for (a in dodgeAfterimages) {
            if (a.active) {
                a.life -= realDt
                if (a.life <= 0f) a.active = false
            }
        }

        val timeScale = when {
            playerAnim == CombatAnimState.EXECUTING_DEATHBLOW && multiplayerMode == MultiplayerMode.NONE -> 0.30f
            playerAnim == CombatAnimState.EXECUTING_DEATHBLOW -> 0.45f
            perfectDodgeTimer > 0f && multiplayerMode == MultiplayerMode.NONE -> 0.40f
            else -> 1.0f
        }
        val dt = realDt * timeScale
        simTime += dt

        if (phase == GamePhase.PAUSED) return

        if (skyFlash > 0f) {
            skyFlash = max(0f, skyFlash - realDt * 3.5f)
        } else if ((currentChapter == 2 || currentChapter == 4) && ((simTime * 100f).toInt() % 317 == 0)) {
            skyFlash = 0.85f
        }

        if (clashLightTimer > 0f) {
            clashLightTimer = max(0f, clashLightTimer - realDt)
            val fade = clashLightTimer / 0.22f
            clashLightColor.set(1.0f * fade * 3.0f, 0.78f * fade * 3.0f, 0.32f * fade * 3.0f)
        } else {
            clashLightColor.set(0f, 0f, 0f)
        }
        if (cameraShake > 0f) cameraShake = max(0f, cameraShake - realDt * 3.2f)
        if (bannerTimer > 0f) {
            bannerTimer -= realDt
            if (bannerTimer <= 0f) activeBanner = CombatBanner.NONE
        }

        if (phase == GamePhase.TITLE || phase == GamePhase.CHAPTER_SELECT ||
            phase == GamePhase.MANGA_CUTSCENE || phase == GamePhase.STORY_DIALOGUE
        ) {
            val orbit = simTime * 0.20f
            cameraEye.set(sin(orbit) * 6.5f, 2.3f + sin(simTime * 0.4f) * 0.22f, 4.8f + cos(orbit) * 4.5f)
            cameraTarget.set(playerPos.x, 1.35f, playerPos.z - 1.2f)
            playerPose.solve(
                playerPos, playerYaw, playerVel, CombatAnimState.IDLE, 0f, simTime, 0f,
                bladeLength = equippedWeapon.bladeLength,
                isDualWield = equippedWeapon.isDualWield,
                glbAnimClip = assetManager?.getAnimationForState(CombatAnimState.IDLE)
            )
            enemyPose.solve(
                enemyPos, enemyYaw, enemyVel, CombatAnimState.IDLE, 0f, simTime, 0f,
                enemyArchetype.bladeLength, enemyArchetype.scale,
                isDualWield = enemyArchetype.hasDualBlades
            )
            return
        }

        // Consume network snapshots if multiplayer active
        if (multiplayerMode != MultiplayerMode.NONE) {
            consumeNetworkSnapshots(realDt)
        }

        // 45ms hitstop impact freeze frames (skip freeze on multiplayer clock stability if needed; keep crisp local hitstop)
        if (hitstopTimer > 0f && multiplayerMode == MultiplayerMode.NONE) {
            hitstopTimer -= realDt
            updateCamera(realDt)
            return
        }

        if (roundTransitionTimer > 0f) {
            roundTransitionTimer -= realDt
            if (roundTransitionTimer <= 0f && multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1 && phase == GamePhase.PLAYING) {
                resetForNextDuelRound()
            }
        }

        if (phase == GamePhase.PLAYING) {
            processPlayerInputs(particles)
            updatePlayer(dt, particles)
            updateLightningBolts(dt, particles)
            updateShockwaves(dt, particles)

            if (perfectDodgeTimer > 0f && playerAnim == CombatAnimState.STEP_DODGE) {
                afterimageSpawnAccum += realDt
                if (afterimageSpawnAccum >= 0.08f) {
                    afterimageSpawnAccum = 0f
                    spawnDodgeAfterimage()
                }
            }

            when (multiplayerMode) {
                MultiplayerMode.NONE -> {
                    if (isForestWaveMode()) {
                        updateStageNinjas(dt, particles)
                    } else {
                        updateEnemy(dt, particles)
                        resolveBodySeparation(enemyPos, enemyArchetype.scale)
                    }
                }
                MultiplayerMode.HONOR_DUEL_1V1 -> {
                    updatePvpRoundResolution()
                    resolveBodySeparation(remotePos, 1.0f)
                }
                MultiplayerMode.COOP_BOSS_RAID -> {
                    if (isMultiplayerHost) {
                        updateEnemy(dt, particles)
                    }
                    updateCoopSharedRevival(realDt)
                    resolveBodySeparation(enemyPos, enemyArchetype.scale)
                }
            }

            if (multiplayerMode != MultiplayerMode.NONE) {
                netSendAccum += realDt
                if (netSendAccum >= 0.033f) { // 30Hz state updates
                    netSendAccum = 0f
                    sendLocalSnapshot()
                }
            }
        } else {
            playerVel.set(0f, 0f, 0f)
            enemyVel.set(0f, 0f, 0f)
        }

        playerPose.solve(
            playerPos,
            playerYaw,
            playerVel,
            playerAnim,
            (playerStateTimer / max(playerStateDuration, 0.01f)).coerceIn(0f, 1f),
            simTime,
            playerWalkPhase,
            bladeLength = equippedWeapon.bladeLength,
            isDualWield = equippedWeapon.isDualWield,
            glbAnimClip = assetManager?.getAnimationForState(playerAnim)
        )

        if (isForestWaveMode()) {
            for (n in stageNinjas) {
                if (!n.alive && n.deathFadeTimer <= 0f) continue
                n.pose.solve(
                    n.pos,
                    n.yaw,
                    n.vel,
                    n.anim,
                    (n.stateTimer / max(n.stateDuration, 0.01f)).coerceIn(0f, 1f),
                    simTime,
                    n.walkPhase,
                    bladeLength = 1.18f,
                    scale = 0.96f,
                    glbAnimClip = assetManager?.getAnimationForState(n.anim)
                )
            }
            syncMirrorEnemyFromLockedNinja()
        } else if (multiplayerMode != MultiplayerMode.HONOR_DUEL_1V1) {
            val bossScale = if (isForestCampaign && ForestStages.forStage(currentStage).isBossStage) 1.48f else enemyArchetype.scale
            enemyPose.solve(
                enemyPos,
                enemyYaw,
                enemyVel,
                enemyAnim,
                (enemyStateTimer / max(enemyStateDuration, 0.01f)).coerceIn(0f, 1f),
                simTime,
                enemyWalkPhase,
                enemyArchetype.bladeLength,
                bossScale,
                isDualWield = enemyArchetype.hasDualBlades,
                glbAnimClip = assetManager?.getAnimationForState(enemyAnim)
            )
        }

        if (multiplayerMode != MultiplayerMode.NONE) {
            remotePose.solve(
                remotePos,
                remoteYaw,
                remoteVel,
                remoteInterpolator.anim,
                remoteInterpolator.animProgress,
                simTime,
                simTime * 7.5f,
                bladeLength = remoteWeapon.bladeLength,
                isDualWield = remoteWeapon.isDualWield
            )
            remoteTrailStyle()?.let { style ->
                remoteTrail?.pushSample(remotePose.katanaBase, remotePose.katanaTip, style)
                if (remoteWeapon.isDualWield) {
                    remoteTrail?.pushSample(remotePose.leftKatanaBase, remotePose.leftKatanaTip, style)
                }
            }
        }

        // Dynamic Katana Slash Ribbons by Weapon & Attack Type
        playerTrailStyle()?.let { style ->
            playerTrail?.pushSample(playerPose.katanaBase, playerPose.katanaTip, style)
            if (equippedWeapon.isDualWield) {
                playerTrail?.pushSample(playerPose.leftKatanaBase, playerPose.leftKatanaTip, style)
            }
        }
        if (isForestWaveMode()) {
            val locked = stageNinjas.getOrNull(lockedNinjaIndex)
            if (locked != null && locked.alive) {
                val p = locked.stateTimer / max(locked.stateDuration, 0.01f)
                if (p in 0.14f..0.85f && (locked.anim == CombatAnimState.LIGHT_SLASH_1 || locked.anim == CombatAnimState.LIGHT_SLASH_2 || locked.anim == CombatAnimState.LIGHT_SLASH_3)) {
                    enemyTrail?.pushSample(locked.pose.katanaBase, locked.pose.katanaTip, TrailStyle.CRIMSON_EMBER)
                }
            }
        } else if (multiplayerMode != MultiplayerMode.HONOR_DUEL_1V1) {
            enemyTrailStyle()?.let { style ->
                enemyTrail?.pushSample(enemyPose.katanaBase, enemyPose.katanaTip, style)
                if (enemyArchetype.hasDualBlades) {
                    enemyTrail?.pushSample(enemyPose.leftKatanaBase, enemyPose.leftKatanaTip, style)
                }
            }
        }

        updateCamera(realDt)

        hudEmitAccum += realDt
        if (hudEmitAccum >= 0.032f) {
            hudEmitAccum = 0f
            emitHudSnapshot()
        }
    }

    private fun consumeNetworkSnapshots(dt: Float) {
        val pm = peerManager ?: return
        if (pm.hasFreshRemoteSnapshot) {
            pm.hasFreshRemoteSnapshot = false
            pm.latestRemotePlayer?.let { snap ->
                remoteInterpolator.pushSnapshot(snap)
                remoteWeapon = remoteInterpolator.weapon
                remoteArmorColor = remoteInterpolator.armor
                if (multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1 &&
                    remoteInterpolator.posture >= playerMaxPosture &&
                    remotePostureBrokenTimer <= 0f
                ) {
                    remotePostureBrokenTimer = 2.4f
                    activeBanner = CombatBanner.DEATHBLOW_READY
                    bannerTimer = 2.2f
                }
            }
            if (multiplayerMode == MultiplayerMode.COOP_BOSS_RAID && !isMultiplayerHost) {
                pm.latestRemoteBoss?.let { b ->
                    enemyArchetype = EnemyArchetype.forChapter(b.chapter)
                    enemyMaxHpEffective = b.maxHp
                    enemyMaxPostureEffective = b.maxPosture
                    enemyPos.x = Math3D.lerp(enemyPos.x, b.x, 0.45f)
                    enemyPos.y = Math3D.lerp(enemyPos.y, b.y, 0.45f)
                    enemyPos.z = Math3D.lerp(enemyPos.z, b.z, 0.45f)
                    enemyVel.set(b.vx, 0f, b.vz)
                    enemyYaw = Math3D.lerpAngle(enemyYaw, b.yaw, 0.45f)
                    enemyAnim = CombatAnimState.entries.getOrElse(b.animOrdinal) { CombatAnimState.IDLE }
                    enemyStateTimer = b.animProgress * max(enemyStateDuration, 0.4f)
                    enemyHp = b.hp
                    enemyPosture = b.posture
                    enemyPhase = b.phase
                    enemyPerilous = b.perilous
                    enemyPostureBrokenTimer = if (b.postureBroken) 1.5f else 0f
                    if (enemyHp <= 0.1f && enemyAnim == CombatAnimState.DEAD && phase == GamePhase.PLAYING) {
                        phase = GamePhase.VICTORY
                        music?.intenseCombat = false
                        awardVictoryGold(320)
                    }
                }
            }
        }
        remoteInterpolator.stepInterpolation(dt)
        remotePos.set(remoteInterpolator.x, remoteInterpolator.y, remoteInterpolator.z)
        remoteVel.set(remoteInterpolator.vx, 0f, remoteInterpolator.vz)
        remoteYaw = remoteInterpolator.yaw
        if (remotePostureBrokenTimer > 0f) {
            remotePostureBrokenTimer = max(0f, remotePostureBrokenTimer - dt)
        }
    }

    private fun sendLocalSnapshot() {
        val pm = peerManager ?: return
        netSeq++
        val playerSnap = PlayerNetSnapshot(
            seq = netSeq,
            x = playerPos.x,
            y = playerPos.y,
            z = playerPos.z,
            vx = playerVel.x,
            vz = playerVel.z,
            yaw = playerYaw,
            animOrdinal = playerAnim.ordinal,
            animProgress = (playerStateTimer / max(playerStateDuration, 0.01f)).coerceIn(0f, 1f),
            hp = playerHp,
            posture = playerPosture,
            spirit = spiritOrbs,
            weaponOrdinal = equippedWeapon.ordinal,
            armorOrdinal = equippedArmorColor.ordinal,
            isDowned = playerDowned,
            reviveProgress = playerReviveProgress,
            ironLotusActive = ironLotusTimer > 0f,
            roundsWon = playerRoundsWon
        )
        val bossSnap = if (multiplayerMode == MultiplayerMode.COOP_BOSS_RAID && isMultiplayerHost) {
            BossNetSnapshot(
                seq = netSeq,
                chapter = currentChapter,
                x = enemyPos.x,
                y = enemyPos.y,
                z = enemyPos.z,
                vx = enemyVel.x,
                vz = enemyVel.z,
                yaw = enemyYaw,
                animOrdinal = enemyAnim.ordinal,
                animProgress = (enemyStateTimer / max(enemyStateDuration, 0.01f)).coerceIn(0f, 1f),
                hp = enemyHp,
                maxHp = enemyMaxHpEffective,
                posture = enemyPosture,
                maxPosture = enemyMaxPostureEffective,
                phase = enemyPhase,
                perilous = enemyPerilous,
                postureBroken = enemyPostureBrokenTimer > 0f
            )
        } else null
        pm.sendStateFrame(playerSnap, bossSnap)
    }

    private fun getLockedTargetPos(): Vec3 =
        if (multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) remotePos else enemyPos

    private fun isLockedTargetAlive(): Boolean =
        if (multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) {
            remoteInterpolator.hp > 0.1f && remoteInterpolator.anim != CombatAnimState.DEAD
        } else {
            enemyAnim != CombatAnimState.DEAD
        }

    private fun processPlayerInputs(particles: ParticlePool?) {
        if (queuedToggleLock) {
            queuedToggleLock = false
            if (isForestWaveMode()) {
                val living = stageNinjas.indices.filter { stageNinjas[it].alive }
                if (living.size > 1 && lockedOn) {
                    val pos = living.indexOf(lockedNinjaIndex)
                    lockedNinjaIndex = living[(pos + 1) % living.size]
                    syncMirrorEnemyFromLockedNinja()
                } else {
                    lockedOn = !lockedOn
                }
            } else {
                lockedOn = !lockedOn
            }
            haptics?.tickLight()
        }

        if (playerDowned || playerAnim == CombatAnimState.DEAD ||
            playerAnim == CombatAnimState.STAGGERED ||
            playerAnim == CombatAnimState.EXECUTING_DEATHBLOW
        ) {
            clearQueuedInputs()
            return
        }

        val canCancelAttack = playerAnim == CombatAnimState.IDLE ||
            playerAnim == CombatAnimState.RUN ||
            playerAnim == CombatAnimState.SPRINT ||
            playerAnim == CombatAnimState.LOCK_STRAFE ||
            playerAnim == CombatAnimState.DEFLECT_GUARD

        if (queuedDeflectTap) {
            queuedDeflectTap = false
            playerAnim = CombatAnimState.DEFLECT_GUARD
            playerStateTimer = 0f
            playerStateDuration = 0.28f
            deflectWindowTimer = 0.24f
            faceTargetIfLocked(1.0f)
            haptics?.tickLight()
            return
        }

        if (queuedStepDodge && (canCancelAttack || playerStateTimer > playerStateDuration * 0.45f)) {
            queuedStepDodge = false
            triggerPlayerDodge()
            return
        }

        if (queuedJumpFlip && playerPos.y <= 0.05f && canCancelAttack) {
            queuedJumpFlip = false
            playerAnim = CombatAnimState.JUMP_FLIP
            playerStateTimer = 0f
            playerStateDuration = 0.64f
            playerVerticalVel = 7.2f
            invulnTimer = 0.24f
            haptics?.tickLight()
            return
        }

        if (queuedAbilitySlot != 0 && (canCancelAttack || playerStateTimer > playerStateDuration * 0.50f)) {
            val slot = queuedAbilitySlot
            val chosen = if (slot == 1) ability1 else ability2
            val cd = if (slot == 1) ability1Cooldown else ability2Cooldown
            if (spiritOrbs >= chosen.spiritCost && cd <= 0f) {
                queuedAbilitySlot = 0
                spiritOrbs = max(0f, spiritOrbs - chosen.spiritCost)
                if (slot == 1) ability1Cooldown = chosen.cooldownSec else ability2Cooldown = chosen.cooldownSec
                activateShinobiAbility(chosen, particles)
                return
            }
            queuedAbilitySlot = 0
        }

        val inAttack = playerAnim == CombatAnimState.LIGHT_SLASH_1 ||
            playerAnim == CombatAnimState.LIGHT_SLASH_2 ||
            playerAnim == CombatAnimState.LIGHT_SLASH_3 ||
            playerAnim == CombatAnimState.LIGHT_SLASH_4 ||
            playerAnim == CombatAnimState.HEAVY_THRUST

        if (queuedLightSlash) {
            val targetPos = getLockedTargetPos()
            val distToTarget = playerPos.horizontalDistanceTo(targetPos)
            val targetBroken = if (multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) {
                remotePostureBrokenTimer > 0f && remoteInterpolator.hp > 0.1f
            } else {
                enemyPostureBrokenTimer > 0f && enemyAnim != CombatAnimState.DEAD
            }
            if (targetBroken && distToTarget < 4.1f) {
                queuedLightSlash = false
                executeDeathblow()
                return
            }
            if (canCancelAttack || (inAttack && playerStateTimer > playerStateDuration * 0.56f)) {
                queuedLightSlash = false
                val maxHits = equippedWeapon.maxComboHits
                comboStep = if (comboWindowTimer > 0f || inAttack) (comboStep % maxHits) + 1 else 1
                playerAnim = when (comboStep) {
                    1 -> CombatAnimState.LIGHT_SLASH_1
                    2 -> CombatAnimState.LIGHT_SLASH_2
                    3 -> CombatAnimState.LIGHT_SLASH_3
                    else -> CombatAnimState.LIGHT_SLASH_4
                }
                playerStateTimer = 0f
                val baseDur = when (comboStep) {
                    4 -> 0.44f
                    3 -> 0.48f
                    else -> 0.36f
                }
                playerStateDuration = baseDur / equippedWeapon.attackSpeedMult
                playerHasHitCurrentSwing = false
                comboWindowTimer = 0.70f / equippedWeapon.attackSpeedMult
                faceTargetIfLocked(1.0f)
                val fwdX = sin(playerYaw); val fwdZ = cos(playerYaw)
                val lunge = if (equippedWeapon == WeaponType.TWIN_CRIMSON_BLADES) 5.6f else 4.4f
                playerVel.set(fwdX * lunge, 0f, fwdZ * lunge)
                audio?.play(CombatAudioEngine.SoundKind.SLASH_WHOOSH)
                haptics?.tickLight()
                return
            }
        }

        if (queuedHeavyThrust && canCancelAttack) {
            queuedHeavyThrust = false
            playerAnim = CombatAnimState.HEAVY_THRUST
            playerStateTimer = 0f
            playerStateDuration = 0.54f / equippedWeapon.attackSpeedMult
            playerHasHitCurrentSwing = false
            faceTargetIfLocked(1.0f)
            val fwdX = sin(playerYaw); val fwdZ = cos(playerYaw)
            playerVel.set(fwdX * 10.6f, 0f, fwdZ * 10.6f)
            audio?.play(CombatAudioEngine.SoundKind.SLASH_WHOOSH)
            haptics?.tickLight()
            return
        }

        queuedLightSlash = false
        queuedHeavyThrust = false
        queuedStepDodge = false
        queuedAbilitySlot = 0
        queuedJumpFlip = false
    }

    private fun activateShinobiAbility(ability: ShinobiAbility, particles: ParticlePool?) {
        faceTargetIfLocked(1.0f)
        val targetPos = getLockedTargetPos()
        val fwdX = sin(playerYaw); val fwdZ = cos(playerYaw)

        when (ability) {
            ShinobiAbility.ASH_STEP -> {
                // Instant short-range teleport behind opponent leaving dissolving ash cloud
                particles?.emitSmokeBombBurst(playerPos, 32)
                val dirX = targetPos.x - playerPos.x
                val dirZ = targetPos.z - playerPos.z
                val len = sqrt(dirX * dirX + dirZ * dirZ).coerceAtLeast(0.01f)
                val nx = dirX / len
                val nz = dirZ / len
                val destX = if (len < 7.5f) targetPos.x + nx * 1.95f else playerPos.x + nx * 5.8f
                val destZ = if (len < 7.5f) targetPos.z + nz * 1.95f else playerPos.z + nz * 5.8f
                playerPos.set(destX, 0f, destZ)
                clampToArena(playerPos)
                playerYaw = Math3D.yawFromVector(targetPos.x - playerPos.x, targetPos.z - playerPos.z)
                playerVel.set(0f, 0f, 0f)
                playerAnim = CombatAnimState.STEP_DODGE
                playerStateTimer = 0f
                playerStateDuration = 0.28f
                invulnTimer = 0.45f
                particles?.emitSmokeBombBurst(playerPos, 34)
                audio?.play(CombatAudioEngine.SoundKind.SLASH_WHOOSH)
                haptics?.stepDodge()
            }
            ShinobiAbility.CRIMSON_BLOSSOM_SLASH -> {
                // Leaping multi-hit spinning air slash that closes distance rapidly
                playerAnim = CombatAnimState.CRIMSON_BLOSSOM_LEAP
                playerStateTimer = 0f
                playerStateDuration = 0.68f
                playerVerticalVel = 5.4f
                playerHasHitCurrentSwing = false
                crimsonSecondHitDone = false
                invulnTimer = 0.34f
                playerVel.set(fwdX * 11.2f, 0f, fwdZ * 11.2f)
                particles?.emitCrimsonBurst(playerPos, 24)
                audio?.play(CombatAudioEngine.SoundKind.SLASH_WHOOSH)
                haptics?.heavyImpact()
            }
            ShinobiAbility.LIGHTNING_REVERSAL -> {
                // Absorbs storm energy and hurls a crackling cyan-gold lightning bolt across arena
                playerAnim = CombatAnimState.LIGHTNING_REVERSAL_CAST
                playerStateTimer = 0f
                playerStateDuration = 0.56f
                playerVerticalVel = 3.2f
                lightningSpawnedThisCast = false
                invulnTimer = 0.28f
                playerVel.set(fwdX * 2.0f, 0f, fwdZ * 2.0f)
                particles?.emitCyanGoldLightning(playerPos, 28)
                audio?.play(CombatAudioEngine.SoundKind.LIGHTNING_SLAM)
                haptics?.heavyImpact()
            }
            ShinobiAbility.IRON_LOTUS_PARRY -> {
                // 2-second auto-deflect counter stance + golden shockwave
                playerAnim = CombatAnimState.IRON_LOTUS_STANCE
                playerStateTimer = 0f
                playerStateDuration = 0.52f
                ironLotusTimer = 2.0f
                deflectWindowTimer = 2.0f
                activeBanner = CombatBanner.IRON_LOTUS_ACTIVE
                bannerTimer = 1.6f
                spawnShockwave(playerPos, ShockwaveKind.IRON_LOTUS, fromLocal = true)
                particles?.emitIronLotusShockwave(playerPos, 36)
                audio?.play(CombatAudioEngine.SoundKind.DEFLECT_CLANG)
                haptics?.deflectClang()
            }
        }
    }

    private fun triggerPlayerDodge() {
        playerAnim = CombatAnimState.STEP_DODGE
        playerStateTimer = 0f
        val mult = equippedWeapon.dodgeSpeedMult
        playerStateDuration = 0.34f / mult
        invulnTimer = 0.30f * (if (equippedWeapon == WeaponType.TWIN_CRIMSON_BLADES) 1.18f else 1.0f)

        val isPerfect = isAnyEnemyAttackIncoming()
        if (isPerfect) {
            perfectDodgeTimer = 0.60f
            invulnTimer = 0.48f
            spiritOrbs = min(3.0f, spiritOrbs + 0.50f)
            activeBanner = CombatBanner.PERFECT_DODGE
            bannerTimer = 1.05f
            afterimageSpawnAccum = 0f
            spawnDodgeAfterimage()
            clashLightPos.set(playerPos.x, 1.25f, playerPos.z)
            clashLightTimer = 0.22f
            clashLightColor.set(0.55f, 1.9f, 2.8f)
            haptics?.deflectClang()
            audio?.play(CombatAudioEngine.SoundKind.DEFLECT_CLANG)
            emitHudSnapshot()
        } else {
            haptics?.stepDodge()
            audio?.play(CombatAudioEngine.SoundKind.SLASH_WHOOSH)
        }

        val moveVec = getWorldMoveVector()
        if (moveVec.lengthSq() > 0.04f) {
            playerVel.set(moveVec.x * 12.0f * mult, 0f, moveVec.z * 12.0f * mult)
            if (!lockedOn) playerYaw = Math3D.yawFromVector(moveVec.x, moveVec.z)
        } else {
            val fwdX = sin(playerYaw); val fwdZ = cos(playerYaw)
            playerVel.set(-fwdX * 10.5f * mult, 0f, -fwdZ * 10.5f * mult)
        }
    }

    private fun isAnyEnemyAttackIncoming(): Boolean {
        if (isForestWaveMode()) {
            for (n in stageNinjas) {
                if (!n.alive) continue
                if (n.pos.horizontalDistanceTo(playerPos) > 3.7f) continue
                val p = n.stateTimer / max(n.stateDuration, 0.01f)
                val swinging = n.anim == CombatAnimState.LIGHT_SLASH_1 ||
                    n.anim == CombatAnimState.LIGHT_SLASH_2 ||
                    n.anim == CombatAnimState.LIGHT_SLASH_3
                if (swinging && p in 0.12f..0.82f) return true
            }
            return false
        }
        val targetPos = getLockedTargetPos()
        if (!isLockedTargetAlive() || targetPos.horizontalDistanceTo(playerPos) > 4.1f) return false
        if (multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) {
            val a = remoteInterpolator.anim
            return a == CombatAnimState.LIGHT_SLASH_1 || a == CombatAnimState.LIGHT_SLASH_2 ||
                a == CombatAnimState.LIGHT_SLASH_3 || a == CombatAnimState.HEAVY_THRUST
        }
        val p = enemyStateTimer / max(enemyStateDuration, 0.01f)
        val bossAttacking = enemyAnim == CombatAnimState.LIGHT_SLASH_1 ||
            enemyAnim == CombatAnimState.LIGHT_SLASH_2 ||
            enemyAnim == CombatAnimState.LIGHT_SLASH_3 ||
            enemyAnim == CombatAnimState.OVERHEAD_CLEAVE ||
            enemyAnim == CombatAnimState.SHIELD_BASH ||
            enemyAnim == CombatAnimState.AERIAL_DIVE ||
            enemyAnim == CombatAnimState.FIRE_WAVE_SWEEP ||
            enemyAnim == CombatAnimState.DARK_LIGHTNING_SLAM ||
            enemyAnim == CombatAnimState.PERILOUS_STRIKE
        return enemyPerilous || (bossAttacking && p in 0.15f..0.85f)
    }

    private fun spawnDodgeAfterimage() {
        val idx = dodgeAfterimages.indexOfFirst { !it.active }.takeIf { it >= 0 } ?: 0
        val slot = dodgeAfterimages[idx]
        slot.active = true
        slot.maxLife = 0.55f
        slot.life = 0.55f
        slot.pos.set(playerPos)
        slot.yaw = playerYaw
        slot.anim = playerAnim
        slot.animProgress = (playerStateTimer / max(playerStateDuration, 0.01f)).coerceIn(0f, 1f)
        slot.pose.solve(
            slot.pos,
            slot.yaw,
            playerVel,
            slot.anim,
            slot.animProgress,
            simTime,
            playerWalkPhase,
            bladeLength = equippedWeapon.bladeLength,
            isDualWield = equippedWeapon.isDualWield
        )
    }

    private fun executeDeathblow() {
        val targetPos = getLockedTargetPos()
        playerAnim = CombatAnimState.EXECUTING_DEATHBLOW
        playerStateTimer = 0f
        playerStateDuration = 0.38f
        invulnTimer = 1.6f
        faceTargetIfLocked(1.0f)

        val fwdX = sin(playerYaw); val fwdZ = cos(playerYaw)
        deathblowStartPos.set(targetPos.x - fwdX * 1.65f, 0f, targetPos.z - fwdZ * 1.65f)
        deathblowEndPos.set(targetPos.x + fwdX * 2.15f, 0f, targetPos.z + fwdZ * 2.15f)
        clampToArena(deathblowEndPos)
        playerPos.set(deathblowStartPos)
        playerVel.set(0f, 0f, 0f)

        activeBanner = CombatBanner.IMMORTAL_SEVERED
        bannerTimer = 1.5f
        triggerDirectionalShake(fwdX, fwdZ, 0.60f)
        audio?.play(CombatAudioEngine.SoundKind.DEATHBLOW)
        haptics?.heavyImpact()

        if (multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) {
            remotePostureBrokenTimer = 0f
            peerManager?.sendEvent(
                NetCombatEvent.StrikeHit(
                    hpDamage = 68f,
                    postureDamage = 0f,
                    isGuardBreak = true,
                    isHeavy = true,
                    isDeathblow = true,
                    attackerX = playerPos.x,
                    attackerZ = playerPos.z
                )
            )
            return
        }

        if (multiplayerMode == MultiplayerMode.COOP_BOSS_RAID && !isMultiplayerHost) {
            peerManager?.sendEvent(
                NetCombatEvent.CoopBossDamage(
                    hpDamage = enemyMaxHpEffective * 0.42f,
                    postureDamage = 0f,
                    isDeflect = false,
                    isDeathblow = true,
                    hitOriginX = enemyPos.x,
                    hitOriginZ = enemyPos.z
                )
            )
            return
        }

        if (isForestWaveMode()) {
            val n = stageNinjas.getOrNull(lockedNinjaIndex)
            if (n != null && n.alive) {
                n.postureBrokenTimer = 0f
                n.posture = 0f
                n.hp = 0f
                handleNinjaDefeated(n, null)
            }
            return
        }

        enemyPostureBrokenTimer = 0f
        enemyPosture = 0f
        enemyHp = max(0f, enemyHp - enemyMaxHpEffective * 0.72f)
        if (enemyHp <= 0.1f) {
            handleEnemyHealthDepleted()
        } else {
            enemyAnim = CombatAnimState.STAGGERED
            enemyStateTimer = 0f
            enemyStateDuration = 0.55f
        }
    }

    private fun handleEnemyHealthDepleted() {
        if (enemyArchetype.hasTwoPhases && enemyPhase == 1) {
            enemyPhase = 2
            enemyHp = enemyMaxHpEffective
            enemyPosture = 0f
            enemyPostureBrokenTimer = 0f
            enemyAnim = CombatAnimState.DARK_LIGHTNING_SLAM
            enemyStateTimer = 0f
            enemyStateDuration = 0.95f
            enemyHasHitCurrentSwing = false
            didSlamBurst = false
            activeBanner = CombatBanner.PHASE_TWO_AWAKENED
            bannerTimer = 2.0f
            skyFlash = 1.0f
            audio?.play(CombatAudioEngine.SoundKind.LIGHTNING_SLAM)
            haptics?.heavyImpact()
        } else {
            enemyAnim = CombatAnimState.DEAD
            enemyStateTimer = 0f
            enemyStateDuration = 1.2f
            nextChapterDelay = 2.2f
            activeBanner = CombatBanner.IMMORTAL_SEVERED
            bannerTimer = 1.6f
        }
    }

    private fun updatePlayer(dt: Float, particles: ParticlePool?) {
        if (ability1Cooldown > 0f) ability1Cooldown = max(0f, ability1Cooldown - dt)
        if (ability2Cooldown > 0f) ability2Cooldown = max(0f, ability2Cooldown - dt)
        if (ironLotusTimer > 0f) {
            ironLotusTimer = max(0f, ironLotusTimer - dt)
            deflectWindowTimer = max(deflectWindowTimer, ironLotusTimer)
        } else if (deflectWindowTimer > 0f) {
            deflectWindowTimer = max(0f, deflectWindowTimer - dt)
        }
        if (invulnTimer > 0f) invulnTimer = max(0f, invulnTimer - dt)
        if (comboWindowTimer > 0f) comboWindowTimer = max(0f, comboWindowTimer - dt)

        val postureRecover = if (playerAnim == CombatAnimState.IDLE || playerAnim == CombatAnimState.DEFLECT_GUARD) 16f else 6f
        playerPosture = max(0f, playerPosture - postureRecover * dt)
        playerStateTimer += dt

        if (playerPos.y > 0f || playerVerticalVel > 0f) {
            playerVerticalVel -= 18.5f * dt
            playerPos.y += playerVerticalVel * dt
            if (playerPos.y <= 0f) {
                playerPos.y = 0f
                playerVerticalVel = 0f
                if (playerAnim == CombatAnimState.JUMP_FLIP) {
                    playerAnim = CombatAnimState.IDLE
                    haptics?.tickLight()
                }
            }
        }

        if (playerDowned) {
            playerVel.set(0f, 0f, 0f)
            playerAnim = CombatAnimState.DOWNED
            return
        }

        val moveVec = getWorldMoveVector()
        val moveMag = moveVec.length()

        when (playerAnim) {
            CombatAnimState.IDLE, CombatAnimState.RUN, CombatAnimState.SPRINT, CombatAnimState.LOCK_STRAFE -> {
                if (moveMag > 0.08f) {
                    val isSprinting = moveMag > 0.78f && !guardHeld
                    val speed = if (isSprinting) 7.5f else 4.7f
                    playerVel.x = Math3D.lerp(playerVel.x, moveVec.x * speed, dt * 12f)
                    playerVel.z = Math3D.lerp(playerVel.z, moveVec.z * speed, dt * 12f)
                    playerWalkPhase += dt * (if (isSprinting) 13.5f else 9.5f)
                    if (lockedOn && !isSprinting) {
                        playerAnim = CombatAnimState.LOCK_STRAFE
                        faceTargetIfLocked(dt * 12f)
                    } else {
                        playerAnim = if (isSprinting) CombatAnimState.SPRINT else CombatAnimState.RUN
                        val targetYaw = Math3D.yawFromVector(moveVec.x, moveVec.z)
                        playerYaw = Math3D.lerpAngle(playerYaw, targetYaw, dt * 12f)
                    }
                } else {
                    playerVel.x = Math3D.lerp(playerVel.x, 0f, dt * 14f)
                    playerVel.z = Math3D.lerp(playerVel.z, 0f, dt * 14f)
                    playerAnim = if (guardHeld) CombatAnimState.DEFLECT_GUARD else CombatAnimState.IDLE
                    if (lockedOn) faceTargetIfLocked(dt * 10f)
                }
            }
            CombatAnimState.DEFLECT_GUARD -> {
                playerVel.x = Math3D.lerp(playerVel.x, moveVec.x * 2.2f, dt * 10f)
                playerVel.z = Math3D.lerp(playerVel.z, moveVec.z * 2.2f, dt * 10f)
                if (lockedOn) faceTargetIfLocked(dt * 12f)
                if (!guardHeld && playerStateTimer >= playerStateDuration) {
                    playerAnim = CombatAnimState.IDLE
                }
            }
            CombatAnimState.IRON_LOTUS_STANCE -> {
                playerVel.set(0f, 0f, 0f)
                if (lockedOn) faceTargetIfLocked(dt * 10f)
                if (playerStateTimer >= playerStateDuration) {
                    playerAnim = if (guardHeld) CombatAnimState.DEFLECT_GUARD else CombatAnimState.IDLE
                }
            }
            CombatAnimState.STEP_DODGE -> {
                playerVel.x *= (1f - dt * 3.5f)
                playerVel.z *= (1f - dt * 3.5f)
                if (playerStateTimer >= playerStateDuration) playerAnim = CombatAnimState.IDLE
            }
            CombatAnimState.JUMP_FLIP -> {
                playerVel.x = Math3D.lerp(playerVel.x, moveVec.x * 5.8f, dt * 4f)
                playerVel.z = Math3D.lerp(playerVel.z, moveVec.z * 5.8f, dt * 4f)
            }
            CombatAnimState.LIGHTNING_REVERSAL_CAST -> {
                playerVel.x *= (1f - dt * 7f)
                playerVel.z *= (1f - dt * 7f)
                val progress = playerStateTimer / max(playerStateDuration, 0.01f)
                if (!lightningSpawnedThisCast && progress >= 0.45f) {
                    lightningSpawnedThisCast = true
                    faceTargetIfLocked(1.0f)
                    val dx = sin(playerYaw); val dz = cos(playerYaw)
                    val spawnOrigin = Vec3(playerPos.x + dx * 0.9f, 1.25f, playerPos.z + dz * 0.9f)
                    spawnLightningBolt(spawnOrigin, dx, dz, fromLocalPlayer = true)
                    peerManager?.sendEvent(NetCombatEvent.LightningBolt(spawnOrigin.x, spawnOrigin.y, spawnOrigin.z, dx, dz))
                    particles?.emitCyanGoldLightning(spawnOrigin, 22)
                    triggerDirectionalShake(dx, dz, 0.28f)
                }
                if (playerStateTimer >= playerStateDuration) playerAnim = CombatAnimState.IDLE
            }
            CombatAnimState.LIGHT_SLASH_1, CombatAnimState.LIGHT_SLASH_2, CombatAnimState.LIGHT_SLASH_3,
            CombatAnimState.LIGHT_SLASH_4, CombatAnimState.HEAVY_THRUST, CombatAnimState.SHINOBI_ART,
            CombatAnimState.CRIMSON_BLOSSOM_LEAP -> {
                playerVel.x *= (1f - dt * 6.5f)
                playerVel.z *= (1f - dt * 6.5f)
                val progress = playerStateTimer / max(playerStateDuration, 0.01f)
                if (playerAnim == CombatAnimState.CRIMSON_BLOSSOM_LEAP) {
                    if (!playerHasHitCurrentSwing && progress >= 0.25f) {
                        checkPlayerStrikeHit(particles, forceHitCheck = true)
                    }
                    if (!crimsonSecondHitDone && progress >= 0.62f) {
                        crimsonSecondHitDone = true
                        playerHasHitCurrentSwing = false
                        checkPlayerStrikeHit(particles, forceHitCheck = true)
                    }
                } else if (!playerHasHitCurrentSwing && progress in 0.24f..0.72f) {
                    checkPlayerStrikeHit(particles)
                }
                if (playerStateTimer >= playerStateDuration) {
                    playerAnim = if (guardHeld) CombatAnimState.DEFLECT_GUARD else CombatAnimState.IDLE
                }
            }
            CombatAnimState.EXECUTING_DEATHBLOW -> {
                val p = Math3D.smoothStep(0.08f, 0.85f, playerStateTimer / max(playerStateDuration, 0.01f))
                Vec3.lerp(deathblowStartPos, deathblowEndPos, p, playerPos)
                if (!playerHasHitCurrentSwing && p >= 0.45f) {
                    playerHasHitCurrentSwing = true
                    val burstTarget = getLockedTargetPos()
                    particles?.emitClashSparks(burstTarget + Vec3(0f, 1.25f, 0f), 44, isDeflect = true)
                    particles?.emitCrimsonBurst(burstTarget, 28)
                    triggerClashFlash(burstTarget + Vec3(0f, 1.25f, 0f), isGoldenWhite = true)
                }
                if (playerStateTimer >= playerStateDuration) {
                    playerHasHitCurrentSwing = false
                    playerAnim = CombatAnimState.IDLE
                    faceTargetIfLocked(1.0f)
                }
            }
            CombatAnimState.STAGGERED -> {
                playerVel.x *= (1f - dt * 8f)
                playerVel.z *= (1f - dt * 8f)
                if (playerStateTimer >= playerStateDuration) playerAnim = CombatAnimState.IDLE
            }
            CombatAnimState.DOWNED, CombatAnimState.DEAD -> playerVel.set(0f, 0f, 0f)
            else -> {}
        }

        if (playerAnim != CombatAnimState.EXECUTING_DEATHBLOW) {
            playerPos.x += playerVel.x * dt
            playerPos.z += playerVel.z * dt
            clampToArena(playerPos)
        }
    }

    private fun checkPlayerStrikeHit(particles: ParticlePool?, forceHitCheck: Boolean = false) {
        val reach = when (playerAnim) {
            CombatAnimState.HEAVY_THRUST -> equippedWeapon.reach + 0.55f
            CombatAnimState.SHINOBI_ART, CombatAnimState.CRIMSON_BLOSSOM_LEAP -> equippedWeapon.reach + 0.65f
            else -> equippedWeapon.reach
        }
        val targetPos = getLockedTargetPos()
        if (!isLockedTargetAlive()) return

        val dist = playerPos.horizontalDistanceTo(targetPos)
        if (dist > reach) return

        val toTargetX = targetPos.x - playerPos.x
        val toTargetZ = targetPos.z - playerPos.z
        val dot = (toTargetX * sin(playerYaw) + toTargetZ * cos(playerYaw)) / max(dist, 0.01f)
        val omni = playerAnim == CombatAnimState.SHINOBI_ART ||
            playerAnim == CombatAnimState.CRIMSON_BLOSSOM_LEAP ||
            playerAnim == CombatAnimState.LIGHT_SLASH_3 ||
            playerAnim == CombatAnimState.LIGHT_SLASH_4 ||
            forceHitCheck
        if (dot < 0.22f && !omni) return

        playerHasHitCurrentSwing = true
        val hitOrigin = Vec3(
            (playerPos.x + targetPos.x) * 0.5f,
            1.28f,
            (playerPos.z + targetPos.z) * 0.5f
        )

        val baseHpDmg = when (playerAnim) {
            CombatAnimState.CRIMSON_BLOSSOM_LEAP -> 26f
            CombatAnimState.SHINOBI_ART -> 46f
            CombatAnimState.HEAVY_THRUST -> 30f
            CombatAnimState.LIGHT_SLASH_4 -> 26f
            CombatAnimState.LIGHT_SLASH_3 -> 22f
            else -> 16f
        } * equippedWeapon.hpDamageMult

        val basePosDmg = when (playerAnim) {
            CombatAnimState.CRIMSON_BLOSSOM_LEAP -> 26f
            CombatAnimState.SHINOBI_ART -> 46f
            CombatAnimState.HEAVY_THRUST -> 34f
            CombatAnimState.LIGHT_SLASH_4 -> 26f
            else -> 20f
        } * equippedWeapon.postureDamageMult

        if (multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) {
            spiritOrbs = min(3.0f, spiritOrbs + 0.28f)
            particles?.emitClashSparks(hitOrigin, 20, isDeflect = false)
            triggerClashFlash(hitOrigin, isGoldenWhite = true)
            triggerDirectionalShake(sin(playerYaw), cos(playerYaw), 0.22f)
            audio?.play(CombatAudioEngine.SoundKind.HEAVY_HIT)
            haptics?.tickLight()
            peerManager?.sendEvent(
                NetCombatEvent.StrikeHit(
                    hpDamage = baseHpDmg,
                    postureDamage = basePosDmg,
                    isGuardBreak = equippedWeapon.guardBreakBonus || playerAnim == CombatAnimState.CRIMSON_BLOSSOM_LEAP,
                    isHeavy = playerAnim == CombatAnimState.HEAVY_THRUST || equippedWeapon == WeaponType.ECLIPSE_ODACHI,
                    isDeathblow = false,
                    attackerX = playerPos.x,
                    attackerZ = playerPos.z
                )
            )
            return
        }

        if (multiplayerMode == MultiplayerMode.COOP_BOSS_RAID && !isMultiplayerHost) {
            // Guest notifies Host of damage & posture inflicted on the Co-Op Boss
            spiritOrbs = min(3.0f, spiritOrbs + 0.28f)
            particles?.emitClashSparks(hitOrigin, 20, isDeflect = false)
            triggerClashFlash(hitOrigin, isGoldenWhite = true)
            triggerDirectionalShake(sin(playerYaw), cos(playerYaw), 0.22f)
            audio?.play(CombatAudioEngine.SoundKind.HEAVY_HIT)
            haptics?.tickLight()
            peerManager?.sendEvent(
                NetCombatEvent.CoopBossDamage(
                    hpDamage = baseHpDmg,
                    postureDamage = basePosDmg,
                    isDeflect = false,
                    isDeathblow = false,
                    hitOriginX = hitOrigin.x,
                    hitOriginZ = hitOrigin.z
                )
            )
            return
        }

        if (isForestWaveMode()) {
            applyPlayerStrikeToNinjas(reach, baseHpDmg, basePosDmg, omni, particles)
            return
        }

        val enemyCanBlock = (enemyAnim == CombatAnimState.IDLE || enemyAnim == CombatAnimState.LOCK_STRAFE) &&
            enemyPostureBrokenTimer <= 0f &&
            playerAnim != CombatAnimState.SHINOBI_ART &&
            playerAnim != CombatAnimState.CRIMSON_BLOSSOM_LEAP &&
            !equippedWeapon.guardBreakBonus

        if (enemyCanBlock && (simTime * 10f).toInt() % 3 != 0) {
            val posDmg = (if (playerAnim == CombatAnimState.HEAVY_THRUST) 30f else 18f) * equippedWeapon.postureDamageMult
            enemyPosture = min(enemyMaxPostureEffective, enemyPosture + posDmg)
            enemyHp = max(0f, enemyHp - 5f)
            spiritOrbs = min(3.0f, spiritOrbs + 0.18f)
            particles?.emitClashSparks(hitOrigin, 24, isDeflect = false)
            if (playerAnim == CombatAnimState.HEAVY_THRUST || equippedWeapon == WeaponType.ECLIPSE_ODACHI) {
                particles?.emitGroundDustBurst(enemyPos, 18)
            }
            triggerClashFlash(hitOrigin, isGoldenWhite = false)
            triggerDirectionalShake(sin(playerYaw), cos(playerYaw), 0.24f)
            audio?.play(CombatAudioEngine.SoundKind.GUARD_BLOCK)
            haptics?.guardBlock()
            hitstopTimer = 0.045f
        } else {
            enemyHp = max(0f, enemyHp - baseHpDmg)
            enemyPosture = min(enemyMaxPostureEffective, enemyPosture + basePosDmg)
            spiritOrbs = min(3.0f, spiritOrbs + 0.30f)

            if (playerAnim == CombatAnimState.SHINOBI_ART || playerAnim == CombatAnimState.CRIMSON_BLOSSOM_LEAP ||
                playerAnim == CombatAnimState.HEAVY_THRUST || equippedWeapon == WeaponType.ECLIPSE_ODACHI
            ) {
                particles?.emitGroundDustBurst(enemyPos, 24)
            }
            if (equippedWeapon == WeaponType.ECLIPSE_ODACHI) {
                particles?.emitDarkLightningBurst(enemyPos, 18)
            }
            if (playerAnim == CombatAnimState.SHINOBI_ART || playerAnim == CombatAnimState.CRIMSON_BLOSSOM_LEAP ||
                equippedWeapon == WeaponType.TWIN_CRIMSON_BLADES
            ) {
                particles?.emitCrimsonBurst(enemyPos, 24)
            }
            particles?.emitClashSparks(hitOrigin, 18, isDeflect = false)
            triggerDirectionalShake(sin(playerYaw), cos(playerYaw), 0.26f)
            haptics?.tickLight()
            triggerClashFlash(hitOrigin, isGoldenWhite = true)
            audio?.play(CombatAudioEngine.SoundKind.HEAVY_HIT)
            hitstopTimer = 0.045f

            if (enemyAnim != CombatAnimState.PERILOUS_WINDUP && enemyAnim != CombatAnimState.DARK_LIGHTNING_SLAM) {
                enemyAnim = CombatAnimState.STAGGERED
                enemyStateTimer = 0f
                enemyStateDuration = if (equippedWeapon == WeaponType.ECLIPSE_ODACHI) 0.46f else 0.34f
            }
        }

        if (enemyHp <= 0.1f) {
            handleEnemyHealthDepleted()
            audio?.play(CombatAudioEngine.SoundKind.DEATHBLOW)
            haptics?.heavyImpact()
        } else if (enemyPosture >= enemyMaxPostureEffective && enemyPostureBrokenTimer <= 0f) {
            enemyPostureBrokenTimer = 2.6f
            enemyAnim = CombatAnimState.STAGGERED
            enemyStateTimer = 0f
            enemyStateDuration = 2.6f
            activeBanner = CombatBanner.DEATHBLOW_READY
            bannerTimer = 2.4f
            audio?.play(CombatAudioEngine.SoundKind.PERILOUS_GONG)
            haptics?.heavyImpact()
        }
    }

    private fun handleIncomingPvpHit(hit: NetCombatEvent.StrikeHit) {
        if (invulnTimer > 0f) return
        val clashOrigin = Vec3((playerPos.x + hit.attackerX) * 0.5f, 1.28f, (playerPos.z + hit.attackerZ) * 0.5f)
        if (!hit.isDeathblow && (deflectWindowTimer > 0f || ironLotusTimer > 0f)) {
            // Perfect Deflect in 1v1 Honor Duel!
            parryCount++
            spiritOrbs = min(3.0f, spiritOrbs + 0.40f)
            playerPosture = min(playerMaxPosture * 0.85f, playerPosture + 4f)
            triggerClashFlash(clashOrigin, isGoldenWhite = true)
            activeBanner = CombatBanner.DEFLECTED
            bannerTimer = 0.75f
            haptics?.deflectClang()
            audio?.play(CombatAudioEngine.SoundKind.DEFLECT_CLANG)
            peerManager?.sendEvent(NetCombatEvent.DeflectedYou(38f, playerPos.x, playerPos.z))
            return
        }
        if (!hit.isDeathblow && !hit.isGuardBreak && (playerAnim == CombatAnimState.DEFLECT_GUARD || guardHeld)) {
            playerPosture = min(playerMaxPosture, playerPosture + hit.postureDamage)
            triggerClashFlash(clashOrigin, isGoldenWhite = false)
            haptics?.guardBlock()
            audio?.play(CombatAudioEngine.SoundKind.GUARD_BLOCK)
            if (playerPosture >= playerMaxPosture) {
                playerPosture = playerMaxPosture * 0.6f
                playerAnim = CombatAnimState.STAGGERED
                playerStateTimer = 0f
                playerStateDuration = 0.75f
            }
            return
        }
        applyDirectDamageToPlayer(hit.hpDamage)
    }

    private fun applyCoopBossDamageFromRemote(ev: NetCombatEvent.CoopBossDamage) {
        if (enemyAnim == CombatAnimState.DEAD) return
        enemyHp = max(0f, enemyHp - ev.hpDamage)
        enemyPosture = min(enemyMaxPostureEffective, enemyPosture + ev.postureDamage)
        triggerClashFlash(Vec3(ev.hitOriginX, 1.28f, ev.hitOriginZ), isGoldenWhite = true)
        if (enemyHp <= 0.1f) {
            handleEnemyHealthDepleted()
            audio?.play(CombatAudioEngine.SoundKind.DEATHBLOW)
        } else if (enemyPosture >= enemyMaxPostureEffective && enemyPostureBrokenTimer <= 0f) {
            enemyPostureBrokenTimer = 2.6f
            enemyAnim = CombatAnimState.STAGGERED
            enemyStateTimer = 0f
            enemyStateDuration = 2.6f
            activeBanner = CombatBanner.DEATHBLOW_READY
            bannerTimer = 2.4f
            audio?.play(CombatAudioEngine.SoundKind.PERILOUS_GONG)
        }
    }

    private fun updatePvpRoundResolution() {
        if (!isMultiplayerHost || roundTransitionTimer > 0f || phase != GamePhase.PLAYING) return
        val hostDead = playerHp <= 0.1f
        val guestDead = remoteInterpolator.hp <= 0.1f
        if (!hostDead && !guestDead) return

        if (guestDead) playerRoundsWon++ else remoteRoundsWon++
        currentRound++

        val matchWinnerSlot = when {
            playerRoundsWon >= 2 -> 1
            remoteRoundsWon >= 2 -> 2
            else -> 0
        }
        peerManager?.sendEvent(
            NetCombatEvent.DuelRoundResult(
                hostRounds = playerRoundsWon,
                guestRounds = remoteRoundsWon,
                nextRound = currentRound,
                matchWinnerSlot = matchWinnerSlot
            )
        )
        if (matchWinnerSlot != 0) {
            finishHonorDuelMatch(localWon = matchWinnerSlot == 1)
        } else {
            roundTransitionTimer = 1.8f
            activeBanner = if (guestDead) CombatBanner.ROUND_WON else CombatBanner.ROUND_LOST
            bannerTimer = 1.8f
        }
    }

    private fun finishHonorDuelMatch(localWon: Boolean) {
        music?.intenseCombat = false
        val reward = if (localWon) 250 else 90
        awardVictoryGold(reward)
        phase = if (localWon) GamePhase.VICTORY else GamePhase.DEFEATED
        emitHudSnapshot()
    }

    private fun resetForNextDuelRound() {
        playerHp = playerMaxHp
        playerPosture = 0f
        spiritOrbs = 2.0f
        playerAnim = CombatAnimState.IDLE
        remotePostureBrokenTimer = 0f
        if (isMultiplayerHost) {
            playerPos.set(0f, 0f, 5.4f)
            playerYaw = PI.toFloat()
        } else {
            playerPos.set(0f, 0f, -5.4f)
            playerYaw = 0f
        }
        audio?.play(CombatAudioEngine.SoundKind.PERILOUS_GONG)
        emitHudSnapshot()
    }

    private fun updateCoopSharedRevival(dt: Float) {
        if (phase != GamePhase.PLAYING) return
        if (playerDowned && remoteInterpolator.isDowned) {
            // Both allies downed simultaneously -> Raid Defeat
            phase = GamePhase.DEFEATED
            music?.intenseCombat = false
            emitHudSnapshot()
            return
        }
        if (!playerDowned && remoteInterpolator.isDowned) {
            val distToAlly = playerPos.horizontalDistanceTo(remotePos)
            if (distToAlly <= 2.65f) {
                val nextProg = (remoteInterpolator.reviveProgress + dt / 2.2f).coerceIn(0f, 1f)
                remoteInterpolator.reviveProgress = nextProg
                val done = nextProg >= 1.0f
                peerManager?.sendEvent(NetCombatEvent.RevivePulse(nextProg, done))
                if (done) {
                    activeBanner = CombatBanner.ALLY_REVIVED
                    bannerTimer = 1.6f
                    audio?.play(CombatAudioEngine.SoundKind.DEFLECT_CLANG)
                    haptics?.heavyImpact()
                }
            }
        }
    }

    private fun awardVictoryGold(amount: Int) {
        lastGoldReward = amount
        onAwardGold?.invoke(amount)
    }

    private fun spawnLightningBolt(origin: Vec3, dirX: Float, dirZ: Float, fromLocalPlayer: Boolean) {
        val idx = lightningBolts.indexOfFirst { !it.active }.takeIf { it >= 0 } ?: 0
        lightningBolts[idx] = ActiveLightningBolt(
            pos = Vec3(origin.x, origin.y, origin.z),
            dirX = dirX,
            dirZ = dirZ,
            speed = 18.0f,
            life = 1.5f,
            active = true,
            fromLocalPlayer = fromLocalPlayer
        )
    }

    private fun updateLightningBolts(dt: Float, particles: ParticlePool?) {
        for (lb in lightningBolts) {
            if (!lb.active) continue
            lb.life -= dt
            lb.pos.x += lb.dirX * lb.speed * dt
            lb.pos.z += lb.dirZ * lb.speed * dt
            if (lb.life <= 0f || lb.pos.x * lb.pos.x + lb.pos.z * lb.pos.z > arenaRadius * arenaRadius) {
                lb.active = false
                continue
            }

            if (lb.fromLocalPlayer) {
                val target = getLockedTargetPos()
                if (isLockedTargetAlive() && lb.pos.horizontalDistanceTo(target) < 1.35f) {
                    lb.active = false
                    particles?.emitCyanGoldLightning(target, 34)
                    triggerClashFlash(target + Vec3(0f, 1.2f, 0f), isGoldenWhite = true)
                    audio?.play(CombatAudioEngine.SoundKind.LIGHTNING_SLAM)
                    haptics?.heavyImpact()
                    if (multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) {
                        peerManager?.sendEvent(
                            NetCombatEvent.StrikeHit(
                                hpDamage = 34f,
                                postureDamage = 40f,
                                isGuardBreak = true,
                                isHeavy = true,
                                isDeathblow = false,
                                attackerX = lb.pos.x,
                                attackerZ = lb.pos.z
                            )
                        )
                    } else if (multiplayerMode == MultiplayerMode.COOP_BOSS_RAID && !isMultiplayerHost) {
                        peerManager?.sendEvent(
                            NetCombatEvent.CoopBossDamage(
                                hpDamage = 44f,
                                postureDamage = 46f,
                                isDeflect = false,
                                isDeathblow = false,
                                hitOriginX = target.x,
                                hitOriginZ = target.z
                            )
                        )
                    } else if (isForestWaveMode()) {
                        val n = stageNinjas.getOrNull(lockedNinjaIndex)
                        if (n != null && n.alive) {
                            n.hp = max(0f, n.hp - 44f)
                            n.posture = min(n.maxPosture, n.posture + 46f)
                            n.anim = CombatAnimState.STAGGERED
                            n.stateTimer = 0f
                            n.stateDuration = 0.55f
                            if (n.hp <= 0.1f) handleNinjaDefeated(n, particles)
                            syncMirrorEnemyFromLockedNinja()
                        }
                    } else {
                        enemyHp = max(0f, enemyHp - 44f)
                        enemyPosture = min(enemyMaxPostureEffective, enemyPosture + 46f)
                        enemyAnim = CombatAnimState.STAGGERED
                        enemyStateTimer = 0f
                        enemyStateDuration = 0.55f
                        if (enemyHp <= 0.1f) handleEnemyHealthDepleted()
                    }
                }
            } else if (multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) {
                if (lb.pos.horizontalDistanceTo(playerPos) < 1.25f) {
                    lb.active = false
                    particles?.emitCyanGoldLightning(playerPos, 30)
                    handleIncomingPvpHit(
                        NetCombatEvent.StrikeHit(
                            hpDamage = 32f,
                            postureDamage = 38f,
                            isGuardBreak = true,
                            isHeavy = true,
                            isDeathblow = false,
                            attackerX = lb.pos.x,
                            attackerZ = lb.pos.z
                        )
                    )
                }
            }
        }
    }

    private fun updateEnemy(dt: Float, particles: ParticlePool?) {
        if (enemyAnim == CombatAnimState.DEAD) {
            if (nextChapterDelay > 0f) {
                nextChapterDelay -= dt
                if (nextChapterDelay <= 0f) {
                    if (multiplayerMode == MultiplayerMode.COOP_BOSS_RAID) {
                        awardVictoryGold(320)
                        phase = GamePhase.VICTORY
                        music?.intenseCombat = false
                        activeBanner = CombatBanner.NONE
                        emitHudSnapshot()
                    } else if (isForestCampaign) {
                        val spec = ForestStages.forStage(currentStage)
                        awardVictoryGold(spec.goldReward)
                        if (currentStage >= maxUnlockedStage && maxUnlockedStage < 10) {
                            maxUnlockedStage = currentStage + 1
                            onStageUnlocked?.invoke(maxUnlockedStage)
                        } else if (currentStage == 10) {
                            maxUnlockedStage = 10
                            onStageUnlocked?.invoke(10)
                        }
                        if (currentStage == 10) {
                            mangaMilestone = MangaCutsceneMilestone.AFTER_STAGE_10
                            mangaPanels = MangaCutscenes.forMilestone(MangaCutsceneMilestone.AFTER_STAGE_10)
                            mangaPanelIndex = 0
                            phase = GamePhase.MANGA_CUTSCENE
                            music?.intenseCombat = false
                            activeBanner = CombatBanner.NONE
                            emitHudSnapshot()
                        } else {
                            phase = GamePhase.VICTORY
                            music?.intenseCombat = false
                            activeBanner = CombatBanner.NONE
                            emitHudSnapshot()
                        }
                    } else {
                        val chapterGold = when (currentChapter) {
                            1 -> 150; 2 -> 200; 3 -> 250; else -> 400
                        }
                        awardVictoryGold(chapterGold)
                        if (currentChapter < 4) {
                            resetChapter(chapter = currentChapter + 1, targetPhase = GamePhase.STORY_DIALOGUE)
                            music?.intenseCombat = false
                            audio?.play(CombatAudioEngine.SoundKind.PERILOUS_GONG)
                        } else {
                            phase = GamePhase.VICTORY
                            music?.intenseCombat = false
                            activeBanner = CombatBanner.NONE
                            emitHudSnapshot()
                        }
                    }
                }
            }
            return
        }

        if (enemyPostureBrokenTimer > 0f) {
            enemyPostureBrokenTimer -= dt
            if (enemyPostureBrokenTimer <= 0f) {
                enemyPosture = enemyMaxPostureEffective * 0.50f
                enemyAnim = CombatAnimState.IDLE
            }
            return
        }

        if (enemyPos.y > 0f || bossVerticalVel > 0f) {
            bossVerticalVel -= 20f * dt
            enemyPos.y += bossVerticalVel * dt
            if (enemyPos.y <= 0f) {
                enemyPos.y = 0f
                bossVerticalVel = 0f
                if (enemyAnim == CombatAnimState.AERIAL_DIVE) {
                    particles?.emitGroundDustBurst(enemyPos, 28)
                    triggerDirectionalShake(0f, 1f, 0.30f)
                }
            }
        }

        val hpRatio = enemyHp / max(enemyMaxHpEffective, 1f)
        if (enemyAnim == CombatAnimState.IDLE || enemyAnim == CombatAnimState.LOCK_STRAFE) {
            enemyPosture = max(0f, enemyPosture - (4f + hpRatio * 5f) * dt)
        }

        // In Co-Op Raid, Boss targets the closest living player!
        val targetPlayerPos = if (multiplayerMode == MultiplayerMode.COOP_BOSS_RAID &&
            !remoteInterpolator.isDowned &&
            (playerDowned || enemyPos.horizontalDistanceTo(remotePos) < enemyPos.horizontalDistanceTo(playerPos))
        ) remotePos else playerPos

        val toPlayerX = targetPlayerPos.x - enemyPos.x
        val toPlayerZ = targetPlayerPos.z - enemyPos.z
        val dist = sqrt(toPlayerX * toPlayerX + toPlayerZ * toPlayerZ)
        val targetYaw = Math3D.yawFromVector(toPlayerX, toPlayerZ)

        enemyStateTimer += dt

        when (enemyAnim) {
            CombatAnimState.IDLE, CombatAnimState.LOCK_STRAFE, CombatAnimState.RUN -> {
                enemyYaw = Math3D.lerpAngle(enemyYaw, targetYaw, dt * 7f)
                enemyAiCooldown -= dt

                if (dist > 3.25f) {
                    val chaseSpeed = when (enemyArchetype) {
                        EnemyArchetype.GENERAL_KUROSAWA -> 3.5f
                        EnemyArchetype.KAZE_THE_TENGU -> 5.6f
                        EnemyArchetype.LADY_KAEDE -> 4.3f
                        EnemyArchetype.LORD_AKUMA -> if (enemyPhase == 2) 4.9f else 3.9f
                    }
                    enemyVel.x = sin(enemyYaw) * chaseSpeed
                    enemyVel.z = cos(enemyYaw) * chaseSpeed
                    enemyAnim = CombatAnimState.RUN
                    enemyWalkPhase += dt * 9f
                } else {
                    val strafeSign = if (((simTime * 0.5f).toInt() % 2) == 0) 1f else -1f
                    enemyVel.x = cos(enemyYaw) * strafeSign * 1.7f
                    enemyVel.z = -sin(enemyYaw) * strafeSign * 1.7f
                    enemyAnim = CombatAnimState.LOCK_STRAFE
                    enemyWalkPhase += dt * 5.5f
                }

                if (enemyAiCooldown <= 0f && dist < 5.6f) {
                    chooseBossAttack(dist)
                }
            }
            CombatAnimState.LIGHT_SLASH_1, CombatAnimState.LIGHT_SLASH_2, CombatAnimState.LIGHT_SLASH_3 -> {
                enemyVel.x *= (1f - dt * 7f)
                enemyVel.z *= (1f - dt * 7f)
                val p = enemyStateTimer / max(enemyStateDuration, 0.01f)
                if (p < 0.25f) enemyYaw = Math3D.lerpAngle(enemyYaw, targetYaw, dt * 9f)
                if (!enemyHasHitCurrentSwing && p in 0.42f..0.70f) {
                    resolveEnemyStrike(isPerilousStrike = false, isHeavySlam = false, particles = particles)
                }
                if (enemyStateTimer >= enemyStateDuration) {
                    if (enemyComboRemaining > 0 && dist < 3.6f) {
                        enemyComboRemaining--
                        enemyAnim = if (enemyAnim == CombatAnimState.LIGHT_SLASH_1) CombatAnimState.LIGHT_SLASH_2 else CombatAnimState.LIGHT_SLASH_3
                        enemyStateTimer = 0f
                        enemyStateDuration = if (enemyArchetype == EnemyArchetype.KAZE_THE_TENGU) 0.36f else 0.48f
                        enemyHasHitCurrentSwing = false
                        val fx = sin(enemyYaw); val fz = cos(enemyYaw)
                        enemyVel.set(fx * 5.0f, 0f, fz * 5.0f)
                        audio?.play(CombatAudioEngine.SoundKind.SLASH_WHOOSH)
                    } else {
                        finishEnemyAction()
                    }
                }
            }
            CombatAnimState.OVERHEAD_CLEAVE -> {
                enemyVel.x *= (1f - dt * 6f)
                enemyVel.z *= (1f - dt * 6f)
                val p = enemyStateTimer / max(enemyStateDuration, 0.01f)
                if (p < 0.35f) enemyYaw = Math3D.lerpAngle(enemyYaw, targetYaw, dt * 7f)
                if (!didSlamBurst && p >= 0.62f) {
                    didSlamBurst = true
                    particles?.emitGroundDustBurst(enemyPos + Vec3(sin(enemyYaw) * 1.4f, 0f, cos(enemyYaw) * 1.4f), 28)
                    triggerDirectionalShake(sin(enemyYaw), cos(enemyYaw), 0.32f)
                    audio?.play(CombatAudioEngine.SoundKind.HEAVY_HIT)
                }
                if (!enemyHasHitCurrentSwing && p in 0.56f..0.78f) {
                    resolveEnemyStrike(isPerilousStrike = false, isHeavySlam = true, particles = particles)
                }
                if (enemyStateTimer >= enemyStateDuration) finishEnemyAction()
            }
            CombatAnimState.SHIELD_BASH -> {
                val p = enemyStateTimer / max(enemyStateDuration, 0.01f)
                if (!didSlamBurst && p >= 0.45f) {
                    didSlamBurst = true
                    particles?.emitGroundDustBurst(enemyPos, 20)
                }
                if (!enemyHasHitCurrentSwing && p in 0.36f..0.68f) {
                    resolveEnemyStrike(isPerilousStrike = false, isHeavySlam = true, particles = particles)
                }
                if (enemyStateTimer >= enemyStateDuration) finishEnemyAction()
            }
            CombatAnimState.AERIAL_DIVE -> {
                val p = enemyStateTimer / max(enemyStateDuration, 0.01f)
                if (!didSmokeTeleport && p >= 0.15f && enemyArchetype == EnemyArchetype.KAZE_THE_TENGU) {
                    didSmokeTeleport = true
                    particles?.emitSmokeBombBurst(enemyPos, 26)
                    val behindX = targetPlayerPos.x - sin(targetYaw) * 2.6f
                    val behindZ = targetPlayerPos.z - cos(targetYaw) * 2.6f
                    enemyPos.set(behindX, 2.2f, behindZ)
                    clampToArena(enemyPos)
                    particles?.emitSmokeBombBurst(enemyPos, 26)
                    bossVerticalVel = -4.5f
                    enemyYaw = Math3D.yawFromVector(targetPlayerPos.x - enemyPos.x, targetPlayerPos.z - enemyPos.z)
                    enemyVel.set(sin(enemyYaw) * 7.5f, 0f, cos(enemyYaw) * 7.5f)
                }
                if (!enemyHasHitCurrentSwing && p in 0.52f..0.82f) {
                    resolveEnemyStrike(isPerilousStrike = false, isHeavySlam = true, particles = particles)
                }
                if (enemyStateTimer >= enemyStateDuration) finishEnemyAction()
            }
            CombatAnimState.FIRE_WAVE_SWEEP -> {
                enemyVel.set(0f, 0f, 0f)
                val p = enemyStateTimer / max(enemyStateDuration, 0.01f)
                if (!didSlamBurst && p >= 0.48f) {
                    didSlamBurst = true
                    spawnShockwave(enemyPos, ShockwaveKind.FIRE_WAVE, fromLocal = false)
                    particles?.emitCrimsonBurst(enemyPos, 30)
                    audio?.play(CombatAudioEngine.SoundKind.FIRE_WAVE)
                }
                if (!enemyHasHitCurrentSwing && p in 0.45f..0.72f) {
                    resolveEnemyStrike(isPerilousStrike = false, isHeavySlam = false, particles = particles)
                }
                if (enemyStateTimer >= enemyStateDuration) finishEnemyAction()
            }
            CombatAnimState.DARK_LIGHTNING_SLAM -> {
                enemyVel.set(0f, 0f, 0f)
                val p = enemyStateTimer / max(enemyStateDuration, 0.01f)
                if (!didSlamBurst && p >= 0.60f) {
                    didSlamBurst = true
                    skyFlash = 1.0f
                    spawnShockwave(enemyPos, ShockwaveKind.DARK_LIGHTNING, fromLocal = false)
                    particles?.emitDarkLightningBurst(enemyPos, 40)
                    particles?.emitGroundDustBurst(enemyPos, 30)
                    triggerDirectionalShake(0f, 1f, 0.46f)
                    audio?.play(CombatAudioEngine.SoundKind.LIGHTNING_SLAM)
                }
                if (!enemyHasHitCurrentSwing && p in 0.56f..0.78f) {
                    resolveEnemyStrike(isPerilousStrike = false, isHeavySlam = true, particles = particles)
                }
                if (enemyStateTimer >= enemyStateDuration) finishEnemyAction()
            }
            CombatAnimState.PERILOUS_WINDUP -> {
                enemyVel.set(0f, 0f, 0f)
                enemyYaw = Math3D.lerpAngle(enemyYaw, targetYaw, dt * 8f)
                if (enemyStateTimer >= enemyStateDuration) {
                    enemyAnim = CombatAnimState.PERILOUS_STRIKE
                    enemyStateTimer = 0f
                    enemyStateDuration = 0.46f
                    enemyHasHitCurrentSwing = false
                    val fx = sin(enemyYaw); val fz = cos(enemyYaw)
                    enemyVel.set(fx * 13.0f, 0f, fz * 13.0f)
                    audio?.play(CombatAudioEngine.SoundKind.SLASH_WHOOSH)
                }
            }
            CombatAnimState.PERILOUS_STRIKE -> {
                enemyVel.x *= (1f - dt * 5f)
                enemyVel.z *= (1f - dt * 5f)
                val p = enemyStateTimer / max(enemyStateDuration, 0.01f)
                if (!enemyHasHitCurrentSwing && p in 0.16f..0.64f) {
                    resolveEnemyStrike(isPerilousStrike = true, isHeavySlam = true, particles = particles)
                }
                if (enemyStateTimer >= enemyStateDuration) {
                    enemyPerilous = false
                    finishEnemyAction()
                }
            }
            CombatAnimState.STAGGERED -> {
                enemyVel.x *= (1f - dt * 8f)
                enemyVel.z *= (1f - dt * 8f)
                if (enemyStateTimer >= enemyStateDuration) {
                    enemyAnim = CombatAnimState.IDLE
                    enemyAiCooldown = 0.55f
                }
            }
            else -> {}
        }

        enemyPos.x += enemyVel.x * dt
        enemyPos.z += enemyVel.z * dt
        clampToArena(enemyPos)
    }

    private fun finishEnemyAction() {
        enemyPerilous = false
        enemyAnim = CombatAnimState.IDLE
        enemyAiCooldown = when (enemyArchetype) {
            EnemyArchetype.GENERAL_KUROSAWA -> 1.15f
            EnemyArchetype.KAZE_THE_TENGU -> 0.72f
            EnemyArchetype.LADY_KAEDE -> 0.90f
            EnemyArchetype.LORD_AKUMA -> if (enemyPhase == 2) 0.58f else 0.88f
        }
    }

    private fun chooseBossAttack(dist: Float) {
        val roll = ((simTime * 100f).toInt() + currentChapter * 23) % 10
        didSlamBurst = false
        didSmokeTeleport = false
        enemyPerilous = false

        when (enemyArchetype) {
            EnemyArchetype.GENERAL_KUROSAWA -> {
                if (roll < 4) {
                    enemyAnim = CombatAnimState.OVERHEAD_CLEAVE
                    enemyStateTimer = 0f
                    enemyStateDuration = 0.92f
                } else if (roll < 7) {
                    enemyAnim = CombatAnimState.SHIELD_BASH
                    enemyStateTimer = 0f
                    enemyStateDuration = 0.68f
                    val fx = sin(enemyYaw); val fz = cos(enemyYaw)
                    enemyVel.set(fx * 6.5f, 0f, fz * 6.5f)
                } else {
                    enemyComboRemaining = 1
                    enemyAnim = CombatAnimState.LIGHT_SLASH_1
                    enemyStateTimer = 0f
                    enemyStateDuration = 0.62f
                }
                enemyHasHitCurrentSwing = false
                audio?.play(CombatAudioEngine.SoundKind.SLASH_WHOOSH)
            }
            EnemyArchetype.KAZE_THE_TENGU -> {
                if (roll < 3 || dist > 3.6f) {
                    enemyAnim = CombatAnimState.AERIAL_DIVE
                    enemyStateTimer = 0f
                    enemyStateDuration = 0.85f
                    enemyHasHitCurrentSwing = false
                    audio?.play(CombatAudioEngine.SoundKind.SLASH_WHOOSH)
                } else {
                    enemyComboRemaining = 2
                    enemyAnim = CombatAnimState.LIGHT_SLASH_1
                    enemyStateTimer = 0f
                    enemyStateDuration = 0.38f
                    enemyHasHitCurrentSwing = false
                    val fx = sin(enemyYaw); val fz = cos(enemyYaw)
                    enemyVel.set(fx * 8.5f, 0f, fz * 8.5f)
                    audio?.play(CombatAudioEngine.SoundKind.SLASH_WHOOSH)
                }
            }
            EnemyArchetype.LADY_KAEDE -> {
                if (roll < 5 || dist > 3.6f) {
                    enemyAnim = CombatAnimState.FIRE_WAVE_SWEEP
                    enemyStateTimer = 0f
                    enemyStateDuration = 0.86f
                    enemyHasHitCurrentSwing = false
                    audio?.play(CombatAudioEngine.SoundKind.FIRE_WAVE)
                } else {
                    enemyComboRemaining = 2
                    enemyAnim = CombatAnimState.LIGHT_SLASH_1
                    enemyStateTimer = 0f
                    enemyStateDuration = 0.50f
                    enemyHasHitCurrentSwing = false
                    val fx = sin(enemyYaw); val fz = cos(enemyYaw)
                    enemyVel.set(fx * 4.8f, 0f, fz * 4.8f)
                    audio?.play(CombatAudioEngine.SoundKind.SLASH_WHOOSH)
                }
            }
            EnemyArchetype.LORD_AKUMA -> {
                if (roll >= 7) {
                    enemyPerilous = true
                    enemyAnim = CombatAnimState.PERILOUS_WINDUP
                    enemyStateTimer = 0f
                    enemyStateDuration = if (enemyPhase == 2) 0.58f else 0.72f
                    enemyHasHitCurrentSwing = false
                    activeBanner = CombatBanner.PERILOUS
                    bannerTimer = 0.95f
                    audio?.play(CombatAudioEngine.SoundKind.PERILOUS_GONG)
                } else if (roll < 3 || dist > 4.2f) {
                    enemyAnim = CombatAnimState.DARK_LIGHTNING_SLAM
                    enemyStateTimer = 0f
                    enemyStateDuration = 0.92f
                    enemyHasHitCurrentSwing = false
                    audio?.play(CombatAudioEngine.SoundKind.SLASH_WHOOSH)
                } else {
                    enemyComboRemaining = if (enemyPhase == 2) 2 else 1
                    enemyAnim = CombatAnimState.LIGHT_SLASH_1
                    enemyStateTimer = 0f
                    enemyStateDuration = if (enemyPhase == 2) 0.44f else 0.54f
                    enemyHasHitCurrentSwing = false
                    val fx = sin(enemyYaw); val fz = cos(enemyYaw)
                    enemyVel.set(fx * 5.2f, 0f, fz * 5.2f)
                    audio?.play(CombatAudioEngine.SoundKind.SLASH_WHOOSH)
                }
            }
        }
    }

    private fun spawnShockwave(origin: Vec3, kind: ShockwaveKind, fromLocal: Boolean) {
        val idx = shockwaves.indexOfFirst { !it.active }.takeIf { it >= 0 } ?: 0
        shockwaves[idx] = ActiveShockwave(
            origin = Vec3(origin.x, 0f, origin.z),
            radius = 1.1f,
            maxRadius = if (kind == ShockwaveKind.IRON_LOTUS) 6.5f else 13.5f,
            speed = when (kind) {
                ShockwaveKind.FIRE_WAVE -> 7.4f
                ShockwaveKind.DARK_LIGHTNING -> 9.0f
                ShockwaveKind.IRON_LOTUS -> 11.5f
            },
            kind = kind,
            active = true,
            hitPlayer = false,
            fromLocalPlayer = fromLocal
        )
    }

    private fun updateShockwaves(dt: Float, particles: ParticlePool?) {
        for (sw in shockwaves) {
            if (!sw.active) continue
            sw.radius += sw.speed * dt

            if (sw.fromLocalPlayer) {
                if (!sw.hitPlayer) {
                    val target = getLockedTargetPos()
                    if (isLockedTargetAlive() && abs(target.horizontalDistanceTo(sw.origin) - sw.radius) < 0.85f) {
                        sw.hitPlayer = true
                        particles?.emitIronLotusShockwave(target, 22)
                        if (multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) {
                            peerManager?.sendEvent(NetCombatEvent.StrikeHit(14f, 34f, false, true, false, sw.origin.x, sw.origin.z))
                        } else if (multiplayerMode == MultiplayerMode.COOP_BOSS_RAID && !isMultiplayerHost) {
                            peerManager?.sendEvent(NetCombatEvent.CoopBossDamage(16f, 36f, true, false, target.x, target.z))
                        } else {
                            enemyHp = max(0f, enemyHp - 16f)
                            enemyPosture = min(enemyMaxPostureEffective, enemyPosture + 38f)
                            if (enemyHp <= 0.1f) handleEnemyHealthDepleted()
                        }
                    }
                }
            } else if (!sw.hitPlayer && !playerDowned && playerAnim != CombatAnimState.DEAD) {
                val playerDist = playerPos.horizontalDistanceTo(sw.origin)
                if (abs(playerDist - sw.radius) < 0.72f) {
                    if (playerPos.y > 0.42f || invulnTimer > 0f || ironLotusTimer > 0f) {
                        sw.hitPlayer = true
                        if (ironLotusTimer > 0f) {
                            particles?.emitClashSparks(playerPos + Vec3(0f, 1.1f, 0f), 26, isDeflect = true)
                            audio?.play(CombatAudioEngine.SoundKind.DEFLECT_CLANG)
                        }
                    } else {
                        sw.hitPlayer = true
                        applyDirectDamageToPlayer(if (sw.kind == ShockwaveKind.FIRE_WAVE) 22f else 26f)
                    }
                }
            }
            if (sw.radius >= sw.maxRadius) sw.active = false
        }
    }

    private fun resolveEnemyStrike(
        isPerilousStrike: Boolean,
        isHeavySlam: Boolean,
        particles: ParticlePool?
    ) {
        if (playerDowned) return
        val reach = (if (isPerilousStrike) 3.45f else 2.65f) * enemyArchetype.scale
        val dist = enemyPos.horizontalDistanceTo(playerPos)
        if (dist > reach) return

        if (invulnTimer > 0f || (isPerilousStrike && playerPos.y > 0.48f)) {
            enemyHasHitCurrentSwing = true
            return
        }

        enemyHasHitCurrentSwing = true
        val clashOrigin = Vec3(
            (playerPos.x + enemyPos.x) * 0.5f,
            1.28f,
            (playerPos.z + enemyPos.z) * 0.5f
        )

        val autoDeflect = ironLotusTimer > 0f
        if ((!isPerilousStrike && deflectWindowTimer > 0f) || autoDeflect) {
            parryCount++
            enemyPosture = min(enemyMaxPostureEffective, enemyPosture + (if (isHeavySlam) 44f else 36f))
            playerPosture = min(playerMaxPosture * 0.85f, playerPosture + 5f)
            spiritOrbs = min(3.0f, spiritOrbs + 0.35f)
            particles?.emitClashSparks(clashOrigin, 46, isDeflect = true)
            triggerClashFlash(clashOrigin, isGoldenWhite = true)
            triggerDirectionalShake(-sin(enemyYaw), -cos(enemyYaw), 0.30f)
            hitstopTimer = 0.045f
            activeBanner = CombatBanner.DEFLECTED
            bannerTimer = 0.75f
            haptics?.deflectClang()
            audio?.play(CombatAudioEngine.SoundKind.DEFLECT_CLANG)

            enemyComboRemaining = 0
            enemyAnim = CombatAnimState.STAGGERED
            enemyStateTimer = 0f
            enemyStateDuration = 0.48f

            if (enemyPosture >= enemyMaxPostureEffective) {
                enemyPostureBrokenTimer = 2.7f
                enemyStateDuration = 2.7f
                activeBanner = CombatBanner.DEATHBLOW_READY
                bannerTimer = 2.5f
                audio?.play(CombatAudioEngine.SoundKind.PERILOUS_GONG)
                haptics?.heavyImpact()
            }
        } else if (!isPerilousStrike && (playerAnim == CombatAnimState.DEFLECT_GUARD || guardHeld)) {
            playerPosture = min(playerMaxPosture, playerPosture + (if (isHeavySlam) 32f else 22f))
            enemyPosture = min(enemyMaxPostureEffective, enemyPosture + 8f)
            particles?.emitClashSparks(clashOrigin, 18, isDeflect = false)
            triggerClashFlash(clashOrigin, isGoldenWhite = false)
            triggerDirectionalShake(sin(enemyYaw), cos(enemyYaw), 0.18f)
            hitstopTimer = 0.032f
            haptics?.guardBlock()
            audio?.play(CombatAudioEngine.SoundKind.GUARD_BLOCK)
            if (playerPosture >= playerMaxPosture) {
                playerPosture = playerMaxPosture * 0.65f
                playerAnim = CombatAnimState.STAGGERED
                playerStateTimer = 0f
                playerStateDuration = 0.65f
                haptics?.damageTaken()
            }
        } else {
            val dmg = when {
                isPerilousStrike -> 32f
                isHeavySlam -> 24f
                else -> 16f
            }
            applyDirectDamageToPlayer(dmg)
        }
    }

    private fun applyDirectDamageToPlayer(dmg: Float) {
        playerHp = max(0f, playerHp - dmg)
        playerPosture = min(playerMaxPosture, playerPosture + 18f)
        triggerDirectionalShake(sin(enemyYaw), cos(enemyYaw), 0.36f)
        hitstopTimer = 0.045f
        haptics?.damageTaken()
        audio?.play(CombatAudioEngine.SoundKind.HEAVY_HIT)
        if (playerHp <= 0.1f) {
            if (multiplayerMode == MultiplayerMode.COOP_BOSS_RAID) {
                playerDowned = true
                playerReviveProgress = 0f
                playerAnim = CombatAnimState.DOWNED
                activeBanner = CombatBanner.ALLY_DOWNED
                bannerTimer = 2.0f
                emitHudSnapshot()
            } else if (multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) {
                playerAnim = CombatAnimState.DEAD
                emitHudSnapshot()
            } else {
                playerAnim = CombatAnimState.DEAD
                phase = GamePhase.DEFEATED
                music?.intenseCombat = false
                emitHudSnapshot()
            }
        } else {
            playerAnim = CombatAnimState.STAGGERED
            playerStateTimer = 0f
            playerStateDuration = 0.30f
        }
    }

    private fun triggerClashFlash(origin: Vec3, isGoldenWhite: Boolean) {
        clashLightPos.set(origin)
        clashLightTimer = 0.22f
        if (isGoldenWhite) {
            clashLightColor.set(3.2f, 2.85f, 1.75f)
        } else {
            clashLightColor.set(2.2f, 1.15f, 0.35f)
        }
    }

    private fun triggerDirectionalShake(dx: Float, dz: Float, intensity: Float) {
        shakeDir.set(dx, 0.35f, dz).normalize()
        cameraShake = intensity
    }

    private fun resolveBodySeparation(otherPos: Vec3, otherScale: Float) {
        if (playerAnim == CombatAnimState.EXECUTING_DEATHBLOW) return
        if (multiplayerMode != MultiplayerMode.HONOR_DUEL_1V1 && enemyAnim == CombatAnimState.DEAD) return
        val dx = playerPos.x - otherPos.x
        val dz = playerPos.z - otherPos.z
        val distSq = dx * dx + dz * dz
        val minDist = 1.05f * otherScale
        if (distSq < minDist * minDist && distSq > 1e-5f) {
            val dist = sqrt(distSq)
            val push = (minDist - dist) * 0.5f / dist
            playerPos.x += dx * push
            playerPos.z += dz * push
            if (multiplayerMode != MultiplayerMode.HONOR_DUEL_1V1) {
                otherPos.x -= dx * push
                otherPos.z -= dz * push
            }
        }
    }

    private fun clampToArena(p: Vec3) {
        val rSq = p.x * p.x + p.z * p.z
        if (rSq > arenaRadius * arenaRadius) {
            val inv = arenaRadius / sqrt(rSq)
            p.x *= inv
            p.z *= inv
        }
    }

    private fun faceTargetIfLocked(blend: Float) {
        if (!lockedOn || !isLockedTargetAlive()) return
        val t = getLockedTargetPos()
        val targetYaw = Math3D.yawFromVector(t.x - playerPos.x, t.z - playerPos.z)
        playerYaw = Math3D.lerpAngle(playerYaw, targetYaw, blend)
    }

    private fun getWorldMoveVector(): Vec3 {
        if (inputMoveX * inputMoveX + inputMoveY * inputMoveY < 0.005f) return Vec3()
        val forwardX = sin(cameraYaw)
        val forwardZ = cos(cameraYaw)
        val rightX = -cos(cameraYaw)
        val rightZ = sin(cameraYaw)
        val fwdAmount = -inputMoveY
        val rightAmount = inputMoveX
        return Vec3(
            forwardX * fwdAmount + rightX * rightAmount,
            0f,
            forwardZ * fwdAmount + rightZ * rightAmount
        )
    }

    private fun updateCamera(dt: Float) {
        val isSlowMo = playerAnim == CombatAnimState.EXECUTING_DEATHBLOW
        val targetPos = getLockedTargetPos()
        val hasTarget = lockedOn && isLockedTargetAlive()
        val desiredYaw = if (hasTarget) {
            Math3D.yawFromVector(targetPos.x - playerPos.x, targetPos.z - playerPos.z)
        } else {
            playerYaw
        }
        cameraYaw = Math3D.lerpAngle(cameraYaw, desiredYaw, dt * 4.8f)

        val fwdX = sin(cameraYaw)
        val fwdZ = cos(cameraYaw)
        val rightX = -cos(cameraYaw)
        val rightZ = sin(cameraYaw)

        val distBack = if (isSlowMo) 3.1f else if (lockedOn) 5.0f else 4.6f
        val shoulderOffset = if (isSlowMo) 1.35f else if (lockedOn) 0.85f else 0.35f
        val desiredEyeX = playerPos.x - fwdX * distBack + rightX * shoulderOffset
        val desiredEyeY = (if (isSlowMo) 1.55f else 2.15f) + playerPos.y * 0.45f
        val desiredEyeZ = playerPos.z - fwdZ * distBack + rightZ * shoulderOffset

        cameraEye.x = Math3D.lerp(cameraEye.x, desiredEyeX, dt * 8.0f)
        cameraEye.y = Math3D.lerp(cameraEye.y, desiredEyeY, dt * 8.0f)
        cameraEye.z = Math3D.lerp(cameraEye.z, desiredEyeZ, dt * 8.0f)

        val desiredTargetX = if (hasTarget) Math3D.lerp(playerPos.x, targetPos.x, 0.56f) else playerPos.x + fwdX * 2.5f
        val desiredTargetZ = if (hasTarget) Math3D.lerp(playerPos.z, targetPos.z, 0.56f) else playerPos.z + fwdZ * 2.5f
        cameraTarget.x = Math3D.lerp(cameraTarget.x, desiredTargetX, dt * 9.5f)
        cameraTarget.y = Math3D.lerp(cameraTarget.y, 1.32f, dt * 9.5f)
        cameraTarget.z = Math3D.lerp(cameraTarget.z, desiredTargetZ, dt * 9.5f)

        if (cameraShake > 0.01f) {
            val osc = sin(simTime * 64f) * cameraShake * 0.28f
            cameraEye.x += shakeDir.x * osc
            cameraEye.y += shakeDir.y * osc
            cameraEye.z += shakeDir.z * osc
        }
    }

    private fun weaponDefaultSlashTrail(weapon: WeaponType): TrailStyle = when (weapon) {
        WeaponType.MORTAL_KATANA -> TrailStyle.SILVER_WHITE
        WeaponType.TWIN_CRIMSON_BLADES -> TrailStyle.CRIMSON_EMBER
        WeaponType.ECLIPSE_ODACHI -> TrailStyle.VIOLET_INK
    }

    private fun playerTrailStyle(): TrailStyle? {
        val p = playerStateTimer / max(playerStateDuration, 0.01f)
        if (p !in 0.08f..0.88f) return null
        return when (playerAnim) {
            CombatAnimState.LIGHT_SLASH_1, CombatAnimState.LIGHT_SLASH_2,
            CombatAnimState.LIGHT_SLASH_3, CombatAnimState.LIGHT_SLASH_4 ->
                weaponDefaultSlashTrail(equippedWeapon)
            CombatAnimState.HEAVY_THRUST ->
                if (equippedWeapon == WeaponType.ECLIPSE_ODACHI) TrailStyle.VIOLET_INK else TrailStyle.FIERY_AMBER
            CombatAnimState.CRIMSON_BLOSSOM_LEAP -> TrailStyle.CRIMSON_EMBER
            CombatAnimState.LIGHTNING_REVERSAL_CAST -> TrailStyle.CYAN_GOLD_LIGHTNING
            CombatAnimState.SHINOBI_ART -> TrailStyle.VIOLET_INK
            CombatAnimState.EXECUTING_DEATHBLOW -> TrailStyle.CRIMSON_PERILOUS
            else -> null
        }
    }

    private fun remoteTrailStyle(): TrailStyle? {
        val p = remoteInterpolator.animProgress
        if (p !in 0.08f..0.88f) return null
        return when (remoteInterpolator.anim) {
            CombatAnimState.LIGHT_SLASH_1, CombatAnimState.LIGHT_SLASH_2,
            CombatAnimState.LIGHT_SLASH_3, CombatAnimState.LIGHT_SLASH_4 ->
                weaponDefaultSlashTrail(remoteWeapon)
            CombatAnimState.HEAVY_THRUST -> TrailStyle.FIERY_AMBER
            CombatAnimState.CRIMSON_BLOSSOM_LEAP -> TrailStyle.CRIMSON_EMBER
            CombatAnimState.LIGHTNING_REVERSAL_CAST -> TrailStyle.CYAN_GOLD_LIGHTNING
            CombatAnimState.EXECUTING_DEATHBLOW -> TrailStyle.CRIMSON_PERILOUS
            else -> null
        }
    }

    private fun enemyTrailStyle(): TrailStyle? {
        val p = enemyStateTimer / max(enemyStateDuration, 0.01f)
        if (p !in 0.14f..0.85f) return null
        return when (enemyAnim) {
            CombatAnimState.PERILOUS_STRIKE -> TrailStyle.CRIMSON_PERILOUS
            CombatAnimState.FIRE_WAVE_SWEEP -> TrailStyle.FIERY_AMBER
            CombatAnimState.DARK_LIGHTNING_SLAM -> TrailStyle.VIOLET_INK
            CombatAnimState.LIGHT_SLASH_1, CombatAnimState.LIGHT_SLASH_2, CombatAnimState.LIGHT_SLASH_3,
            CombatAnimState.OVERHEAD_CLEAVE, CombatAnimState.AERIAL_DIVE -> TrailStyle.SILVER_WHITE
            else -> null
        }
    }

    private fun applyPlayerStrikeToNinjas(
        reach: Float,
        baseHpDmg: Float,
        basePosDmg: Float,
        omni: Boolean,
        particles: ParticlePool?
    ) {
        var hitAny = false
        for (n in stageNinjas) {
            if (!n.alive) continue
            val d = playerPos.horizontalDistanceTo(n.pos)
            if (d > reach) continue
            if (!omni && n.id != lockedNinjaIndex && d > reach * 0.78f) continue
            hitAny = true
            val hitOrigin = Vec3((playerPos.x + n.pos.x) * 0.5f, 1.25f, (playerPos.z + n.pos.z) * 0.5f)
            val canBlock = (n.anim == CombatAnimState.IDLE || n.anim == CombatAnimState.LOCK_STRAFE) &&
                n.postureBrokenTimer <= 0f &&
                !equippedWeapon.guardBreakBonus &&
                ((simTime * 10f).toInt() + n.id) % 4 == 0

            if (canBlock) {
                n.posture = min(n.maxPosture, n.posture + basePosDmg * 0.85f)
                n.hp = max(0f, n.hp - 5f)
                particles?.emitClashSparks(hitOrigin, 22, isDeflect = false)
                triggerClashFlash(hitOrigin, isGoldenWhite = false)
                audio?.play(CombatAudioEngine.SoundKind.GUARD_BLOCK)
                haptics?.guardBlock()
            } else {
                n.hp = max(0f, n.hp - baseHpDmg)
                n.posture = min(n.maxPosture, n.posture + basePosDmg)
                n.anim = CombatAnimState.STAGGERED
                n.stateTimer = 0f
                n.stateDuration = 0.34f
                particles?.emitClashSparks(hitOrigin, 18, isDeflect = false)
                triggerClashFlash(hitOrigin, isGoldenWhite = true)
                audio?.play(CombatAudioEngine.SoundKind.HEAVY_HIT)
                haptics?.tickLight()
            }

            if (n.hp <= 0.1f) {
                handleNinjaDefeated(n, particles)
            } else if (n.posture >= n.maxPosture && n.postureBrokenTimer <= 0f) {
                n.postureBrokenTimer = 2.5f
                n.anim = CombatAnimState.STAGGERED
                n.stateTimer = 0f
                n.stateDuration = 2.5f
                if (n.id == lockedNinjaIndex) {
                    activeBanner = CombatBanner.DEATHBLOW_READY
                    bannerTimer = 2.2f
                }
                audio?.play(CombatAudioEngine.SoundKind.PERILOUS_GONG)
                haptics?.heavyImpact()
            }
        }
        if (hitAny) {
            spiritOrbs = min(3.0f, spiritOrbs + 0.28f)
            triggerDirectionalShake(sin(playerYaw), cos(playerYaw), 0.24f)
            hitstopTimer = 0.045f
            syncMirrorEnemyFromLockedNinja()
        }
    }

    private fun handleNinjaDefeated(ninja: StageNinjaUnit, particles: ParticlePool?) {
        ninja.alive = false
        ninja.anim = CombatAnimState.DEAD
        ninja.deathFadeTimer = 1.4f
        particles?.emitSmokeBombBurst(ninja.pos, 26)
        audio?.play(CombatAudioEngine.SoundKind.DEATHBLOW)
        haptics?.heavyImpact()

        val nextLiving = stageNinjas.firstOrNull { it.alive }
        if (nextLiving != null) {
            lockedNinjaIndex = nextLiving.id
            syncMirrorEnemyFromLockedNinja()
            return
        }

        // All ninjas in current wave defeated
        val spec = ForestStages.forStage(currentStage)
        if (currentWave < totalStageWaves) {
            currentWave++
            spawnNinjaWave(spec, currentWave - 1)
            audio?.play(CombatAudioEngine.SoundKind.PERILOUS_GONG)
        } else {
            nextChapterDelay = 1.35f
            enemyAnim = CombatAnimState.DEAD
        }
    }

    private fun updateStageNinjas(dt: Float, particles: ParticlePool?) {
        for (n in stageNinjas) {
            if (!n.alive && n.deathFadeTimer > 0f) {
                n.deathFadeTimer = max(0f, n.deathFadeTimer - dt)
            }
        }
        val anyAlive = stageNinjas.any { it.alive }
        if (!anyAlive) {
            if (nextChapterDelay > 0f) {
                nextChapterDelay -= dt
                if (nextChapterDelay <= 0f) {
                    val spec = ForestStages.forStage(currentStage)
                    awardVictoryGold(spec.goldReward)
                    if (currentStage >= maxUnlockedStage && maxUnlockedStage < 10) {
                        maxUnlockedStage = currentStage + 1
                        onStageUnlocked?.invoke(maxUnlockedStage)
                    }
                    phase = GamePhase.VICTORY
                    music?.intenseCombat = false
                    activeBanner = CombatBanner.NONE
                    emitHudSnapshot()
                }
            }
            return
        }

        val spec = ForestStages.forStage(currentStage)
        val livingList = stageNinjas.filter { it.alive }
        if (stageNinjas.getOrNull(lockedNinjaIndex)?.alive != true) {
            lockedNinjaIndex = livingList.first().id
        }

        for (n in livingList) {
            if (n.postureBrokenTimer > 0f) {
                n.postureBrokenTimer -= dt
                if (n.postureBrokenTimer <= 0f) {
                    n.posture = n.maxPosture * 0.45f
                    n.anim = CombatAnimState.IDLE
                }
                continue
            }
            if (n.anim == CombatAnimState.IDLE || n.anim == CombatAnimState.LOCK_STRAFE) {
                n.posture = max(0f, n.posture - 5f * dt)
            }
            val dx = playerPos.x - n.pos.x
            val dz = playerPos.z - n.pos.z
            val dist = sqrt(dx * dx + dz * dz)
            val targetYaw = Math3D.yawFromVector(dx, dz)
            n.stateTimer += dt

            when (n.anim) {
                CombatAnimState.IDLE, CombatAnimState.LOCK_STRAFE, CombatAnimState.RUN -> {
                    n.yaw = Math3D.lerpAngle(n.yaw, targetYaw, dt * 8f)
                    n.aiCooldown -= dt
                    if (dist > 2.85f) {
                        val spd = 4.6f * spec.speedMult
                        n.vel.x = sin(n.yaw) * spd
                        n.vel.z = cos(n.yaw) * spd
                        n.anim = CombatAnimState.RUN
                        n.walkPhase += dt * 11f * spec.speedMult
                    } else {
                        val sign = if (n.id % 2 == 0) 1f else -1f
                        n.vel.x = cos(n.yaw) * sign * 2.1f
                        n.vel.z = -sin(n.yaw) * sign * 2.1f
                        n.anim = CombatAnimState.LOCK_STRAFE
                        n.walkPhase += dt * 7f
                    }
                    if (n.aiCooldown <= 0f && dist < 4.0f) {
                        n.anim = CombatAnimState.LIGHT_SLASH_1
                        n.stateTimer = 0f
                        n.stateDuration = 0.48f / spec.speedMult
                        n.comboRemaining = if (spec.stage >= 4 && (n.id + currentWave) % 2 == 0) 1 else 0
                        n.hasHitCurrentSwing = false
                        val fx = sin(n.yaw); val fz = cos(n.yaw)
                        n.vel.set(fx * 6.5f, 0f, fz * 6.5f)
                        audio?.play(CombatAudioEngine.SoundKind.SLASH_WHOOSH)
                    }
                }
                CombatAnimState.LIGHT_SLASH_1, CombatAnimState.LIGHT_SLASH_2, CombatAnimState.LIGHT_SLASH_3 -> {
                    n.vel.x *= (1f - dt * 7f)
                    n.vel.z *= (1f - dt * 7f)
                    val p = n.stateTimer / max(n.stateDuration, 0.01f)
                    if (p < 0.25f) n.yaw = Math3D.lerpAngle(n.yaw, targetYaw, dt * 9f)
                    if (!n.hasHitCurrentSwing && p in 0.42f..0.72f) {
                        resolveNinjaStrike(n, particles)
                    }
                    if (n.stateTimer >= n.stateDuration) {
                        if (n.comboRemaining > 0 && dist < 3.4f) {
                            n.comboRemaining--
                            n.anim = if (n.anim == CombatAnimState.LIGHT_SLASH_1) CombatAnimState.LIGHT_SLASH_2 else CombatAnimState.LIGHT_SLASH_3
                            n.stateTimer = 0f
                            n.stateDuration = 0.42f / spec.speedMult
                            n.hasHitCurrentSwing = false
                            val fx = sin(n.yaw); val fz = cos(n.yaw)
                            n.vel.set(fx * 5.5f, 0f, fz * 5.5f)
                            audio?.play(CombatAudioEngine.SoundKind.SLASH_WHOOSH)
                        } else {
                            n.anim = CombatAnimState.IDLE
                            n.aiCooldown = (1.15f / spec.aggressionMult) + n.id * 0.2f
                        }
                    }
                }
                CombatAnimState.STAGGERED -> {
                    n.vel.x *= (1f - dt * 8f)
                    n.vel.z *= (1f - dt * 8f)
                    if (n.stateTimer >= n.stateDuration) {
                        n.anim = CombatAnimState.IDLE
                        n.aiCooldown = 0.55f / spec.aggressionMult
                    }
                }
                else -> {}
            }
            n.pos.x += n.vel.x * dt
            n.pos.z += n.vel.z * dt
            clampToArena(n.pos)
            resolveBodySeparation(n.pos, 0.96f)
        }

        // Separate overlapping Shadow Ninjas from one another
        for (i in livingList.indices) {
            for (j in i + 1 until livingList.size) {
                val a = livingList[i].pos
                val b = livingList[j].pos
                val dx = a.x - b.x
                val dz = a.z - b.z
                val dSq = dx * dx + dz * dz
                if (dSq < 1.6f && dSq > 1e-4f) {
                    val d = sqrt(dSq)
                    val push = (1.26f - d) * 0.5f / d
                    a.x += dx * push; a.z += dz * push
                    b.x -= dx * push; b.z -= dz * push
                }
            }
        }
        syncMirrorEnemyFromLockedNinja()
    }

    private fun resolveNinjaStrike(n: StageNinjaUnit, particles: ParticlePool?) {
        if (playerDowned) return
        val dist = n.pos.horizontalDistanceTo(playerPos)
        if (dist > 2.55f) return
        if (invulnTimer > 0f) {
            n.hasHitCurrentSwing = true
            return
        }
        n.hasHitCurrentSwing = true
        val clashOrigin = Vec3((playerPos.x + n.pos.x) * 0.5f, 1.25f, (playerPos.z + n.pos.z) * 0.5f)
        if (deflectWindowTimer > 0f || ironLotusTimer > 0f) {
            parryCount++
            n.posture = min(n.maxPosture, n.posture + 34f)
            playerPosture = min(playerMaxPosture * 0.85f, playerPosture + 4f)
            spiritOrbs = min(3.0f, spiritOrbs + 0.35f)
            particles?.emitClashSparks(clashOrigin, 40, isDeflect = true)
            triggerClashFlash(clashOrigin, isGoldenWhite = true)
            triggerDirectionalShake(-sin(n.yaw), -cos(n.yaw), 0.28f)
            hitstopTimer = 0.045f
            activeBanner = CombatBanner.DEFLECTED
            bannerTimer = 0.75f
            haptics?.deflectClang()
            audio?.play(CombatAudioEngine.SoundKind.DEFLECT_CLANG)
            n.comboRemaining = 0
            n.anim = CombatAnimState.STAGGERED
            n.stateTimer = 0f
            n.stateDuration = 0.50f
            if (n.posture >= n.maxPosture) {
                n.postureBrokenTimer = 2.6f
                n.stateDuration = 2.6f
                if (n.id == lockedNinjaIndex) {
                    activeBanner = CombatBanner.DEATHBLOW_READY
                    bannerTimer = 2.2f
                }
                audio?.play(CombatAudioEngine.SoundKind.PERILOUS_GONG)
                haptics?.heavyImpact()
            }
        } else if (playerAnim == CombatAnimState.DEFLECT_GUARD || guardHeld) {
            playerPosture = min(playerMaxPosture, playerPosture + 16f)
            n.posture = min(n.maxPosture, n.posture + 8f)
            particles?.emitClashSparks(clashOrigin, 16, isDeflect = false)
            triggerClashFlash(clashOrigin, isGoldenWhite = false)
            hitstopTimer = 0.030f
            haptics?.guardBlock()
            audio?.play(CombatAudioEngine.SoundKind.GUARD_BLOCK)
        } else {
            applyDirectDamageToPlayer(12f + currentStage * 1.1f)
        }
    }

    private fun syncMirrorEnemyFromLockedNinja() {
        val n = stageNinjas.getOrNull(lockedNinjaIndex) ?: return
        enemyPos.set(n.pos)
        enemyVel.set(n.vel)
        enemyYaw = n.yaw
        enemyHp = n.hp
        enemyMaxHpEffective = n.maxHp
        enemyPosture = n.posture
        enemyMaxPostureEffective = n.maxPosture
        enemyAnim = if (n.alive) n.anim else CombatAnimState.DEAD
        enemyPostureBrokenTimer = n.postureBrokenTimer
        enemyPerilous = false
    }

    fun emitHudSnapshot() {
        val targetPos = getLockedTargetPos()
        val waveMode = isForestWaveMode()
        val lockedNinja = stageNinjas.getOrNull(lockedNinjaIndex)
        val canDeathblow = when {
            multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1 ->
                remotePostureBrokenTimer > 0f && playerPos.horizontalDistanceTo(targetPos) < 4.1f && remoteInterpolator.hp > 0.1f
            waveMode ->
                lockedNinja != null && lockedNinja.alive && lockedNinja.postureBrokenTimer > 0f && playerPos.horizontalDistanceTo(lockedNinja.pos) < 4.1f
            else ->
                enemyPostureBrokenTimer > 0f && playerPos.horizontalDistanceTo(enemyPos) < 4.1f && enemyAnim != CombatAnimState.DEAD
        }

        val forestSpec = ForestStages.forStage(currentStage)
        val enemyDisplayName = when {
            multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1 -> remotePlayerName
            isForestCampaign && forestSpec.isBossStage -> "CORRUPTED WARLORD"
            isForestCampaign -> "SHADOW NINJA"
            else -> enemyArchetype.displayName
        }
        val enemyDisplayTitle = when {
            multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1 -> "1v1 HONOR DUEL • ROUND $currentRound/3"
            isForestCampaign -> "${forestSpec.title} • WAVE $currentWave/$totalStageWaves"
            else -> enemyArchetype.title
        }
        val enemyHpVal = if (multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) remoteInterpolator.hp else enemyHp
        val enemyMaxHpVal = if (multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) playerMaxHp else enemyMaxHpEffective
        val enemyPosVal = if (multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) remoteInterpolator.posture else enemyPosture
        val enemyMaxPosVal = if (multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) playerMaxPosture else enemyMaxPostureEffective
        val canReviveAlly = multiplayerMode == MultiplayerMode.COOP_BOSS_RAID &&
            !playerDowned && remoteInterpolator.isDowned && playerPos.horizontalDistanceTo(remotePos) <= 2.65f

        _hudState.value = GameHudState(
            phase = phase,
            multiplayerMode = multiplayerMode,
            currentChapter = currentChapter,
            chapterTitle = if (isForestCampaign) "CHAPTER I — THE ASH-FALLEN FOREST" else enemyArchetype.chapterTitle,
            illustrationRes = enemyArchetype.illustrationRes,
            dialogueLines = enemyArchetype.dialogue,
            dialogueIndex = dialogueIndex,
            isForestCampaign = isForestCampaign,
            currentStage = currentStage,
            maxUnlockedStage = maxUnlockedStage,
            stageTitle = forestSpec.title,
            currentWave = currentWave,
            totalStageWaves = totalStageWaves,
            enemiesRemainingInWave = if (waveMode) stageNinjas.count { it.alive } else if (enemyAnim != CombatAnimState.DEAD) 1 else 0,
            isBossStage = isForestCampaign && forestSpec.isBossStage,
            mangaPanels = mangaPanels,
            mangaPanelIndex = mangaPanelIndex,
            mangaMilestone = mangaMilestone,
            perfectDodgeSlowMoActive = perfectDodgeTimer > 0f,
            playerHp = playerHp,
            playerMaxHp = playerMaxHp,
            playerPosture = playerPosture,
            playerMaxPosture = playerMaxPosture,
            playerDowned = playerDowned,
            playerReviveProgress = playerReviveProgress,
            spiritOrbs = spiritOrbs,
            equippedWeapon = equippedWeapon,
            ability1 = ability1,
            ability2 = ability2,
            ability1Cooldown = ability1Cooldown,
            ability2Cooldown = ability2Cooldown,
            ironLotusActive = ironLotusTimer > 0f,
            armorColor = equippedArmorColor,
            enemyName = enemyDisplayName,
            enemyTitle = enemyDisplayTitle,
            enemyHp = enemyHpVal,
            enemyMaxHp = enemyMaxHpVal,
            enemyPosture = enemyPosVal,
            enemyMaxPosture = enemyMaxPosVal,
            enemyPhase = enemyPhase,
            enemyTotalPhases = if (multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) 1 else if (enemyArchetype.hasTwoPhases) 2 else 1,
            duelWave = if (isForestCampaign) currentStage else currentChapter,
            totalWaves = if (isForestCampaign) 10 else 4,
            parryCount = parryCount,
            lockedOn = lockedOn,
            isDeflecting = playerAnim == CombatAnimState.DEFLECT_GUARD || ironLotusTimer > 0f,
            canDeathblow = canDeathblow,
            enemyPerilous = if (multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) false else enemyPerilous,
            slowMoActive = playerAnim == CombatAnimState.EXECUTING_DEATHBLOW || perfectDodgeTimer > 0f,
            activeBanner = activeBanner,
            lockScreenX = lockScreenX,
            lockScreenY = lockScreenY,
            lockOnVisible = lockOnVisible && lockedOn && isLockedTargetAlive() && phase == GamePhase.PLAYING,
            hapticsEnabled = haptics?.enabled ?: true,
            audioEnabled = audio?.enabled ?: true,
            fps = currentFps,
            remotePlayerName = remotePlayerName,
            remoteHp = remoteInterpolator.hp,
            remoteMaxHp = playerMaxHp,
            remotePosture = remoteInterpolator.posture,
            remoteDowned = remoteInterpolator.isDowned,
            remoteReviveProgress = remoteInterpolator.reviveProgress,
            canReviveAlly = canReviveAlly,
            playerRoundsWon = playerRoundsWon,
            remoteRoundsWon = remoteRoundsWon,
            currentRound = currentRound,
            lastGoldReward = lastGoldReward
        )
    }
}
