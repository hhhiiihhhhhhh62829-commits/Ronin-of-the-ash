package com.example.game.combat

import com.example.game.armory.ArmoryState
import com.example.game.armory.ArmorColorPreset
import com.example.game.armory.ShinobiAbility
import com.example.game.armory.WeaponType
import com.example.game.assets.CharacterAssetRole
import com.example.game.assets.GraphicsQuality
import com.example.game.math.Vec3
import com.example.game.multiplayer.MultiplayerMode
import com.example.game.physics.CharacterPose
import com.example.game.physics.CombatAnimState

enum class GamePhase {
    TITLE,
    CHAPTER_SELECT,
    MANGA_CUTSCENE,
    STORY_DIALOGUE,
    PLAYING,
    PAUSED,
    VICTORY,
    DEFEATED
}

enum class CombatBanner {
    NONE,
    DEFLECTED,
    PERFECT_DODGE,
    DEATHBLOW_READY,
    IMMORTAL_SEVERED,
    PERILOUS,
    PHASE_TWO_AWAKENED,
    IRON_LOTUS_ACTIVE,
    ALLY_DOWNED,
    ALLY_REVIVED,
    ROUND_WON,
    ROUND_LOST
}

enum class ShockwaveKind {
    FIRE_WAVE,
    DARK_LIGHTNING,
    IRON_LOTUS
}

data class ActiveShockwave(
    val origin: Vec3 = Vec3(),
    var radius: Float = 0.8f,
    val maxRadius: Float = 13.0f,
    val speed: Float = 7.8f,
    val kind: ShockwaveKind = ShockwaveKind.FIRE_WAVE,
    var active: Boolean = false,
    var hitPlayer: Boolean = false,
    var fromLocalPlayer: Boolean = false
)

data class ActiveLightningBolt(
    val pos: Vec3 = Vec3(),
    val dirX: Float = 0f,
    val dirZ: Float = 1f,
    val speed: Float = 17.5f,
    var life: Float = 1.6f,
    var active: Boolean = false,
    var fromLocalPlayer: Boolean = true
)

/**
 * Runtime enemy slot supporting multi-ninja forest waves (Stages 1–9) inside Chapter 1.
 */
data class StageNinjaUnit(
    val id: Int,
    var alive: Boolean = false,
    val pos: Vec3 = Vec3(),
    val vel: Vec3 = Vec3(),
    var yaw: Float = 0f,
    var hp: Float = 70f,
    var maxHp: Float = 70f,
    var posture: Float = 0f,
    var maxPosture: Float = 60f,
    var anim: CombatAnimState = CombatAnimState.IDLE,
    var stateTimer: Float = 0f,
    var stateDuration: Float = 0.5f,
    var walkPhase: Float = 0f,
    var aiCooldown: Float = 1.0f,
    var comboRemaining: Int = 0,
    var hasHitCurrentSwing: Boolean = false,
    var postureBrokenTimer: Float = 0f,
    var deathFadeTimer: Float = 0f,
    val pose: CharacterPose = CharacterPose()
)

data class GameHudState(
    val phase: GamePhase = GamePhase.TITLE,
    val multiplayerMode: MultiplayerMode = MultiplayerMode.NONE,
    val currentChapter: Int = 1,
    val chapterTitle: String = EnemyArchetype.GENERAL_KUROSAWA.chapterTitle,
    val illustrationRes: Int = EnemyArchetype.GENERAL_KUROSAWA.illustrationRes,
    val dialogueLines: List<DialogueLine> = EnemyArchetype.GENERAL_KUROSAWA.dialogue,
    val dialogueIndex: Int = 0,
    val isForestCampaign: Boolean = true,
    val currentStage: Int = 1,
    val maxUnlockedStage: Int = 1,
    val stageTitle: String = ForestStages.forStage(1).title,
    val currentWave: Int = 1,
    val totalStageWaves: Int = 2,
    val enemiesRemainingInWave: Int = 1,
    val isBossStage: Boolean = false,
    val mangaPanels: List<MangaCutscenePanel> = emptyList(),
    val mangaPanelIndex: Int = 0,
    val mangaMilestone: MangaCutsceneMilestone = MangaCutsceneMilestone.BEFORE_STAGE_1,
    val perfectDodgeSlowMoActive: Boolean = false,
    val playerHp: Float = 100f,
    val playerMaxHp: Float = 100f,
    val playerPosture: Float = 0f,
    val playerMaxPosture: Float = 100f,
    val playerDowned: Boolean = false,
    val playerReviveProgress: Float = 0f,
    val spiritOrbs: Float = 2.0f,
    val maxSpiritOrbs: Int = 3,
    val equippedWeapon: WeaponType = WeaponType.MORTAL_KATANA,
    val ability1: ShinobiAbility = ShinobiAbility.CRIMSON_BLOSSOM_SLASH,
    val ability2: ShinobiAbility = ShinobiAbility.ASH_STEP,
    val ability1Cooldown: Float = 0f,
    val ability2Cooldown: Float = 0f,
    val ironLotusActive: Boolean = false,
    val armorColor: ArmorColorPreset = ArmorColorPreset.OBSIDIAN_ASH,
    val enemyName: String = EnemyArchetype.GENERAL_KUROSAWA.displayName,
    val enemyTitle: String = EnemyArchetype.GENERAL_KUROSAWA.title,
    val enemyHp: Float = EnemyArchetype.GENERAL_KUROSAWA.maxHp,
    val enemyMaxHp: Float = EnemyArchetype.GENERAL_KUROSAWA.maxHp,
    val enemyPosture: Float = 0f,
    val enemyMaxPosture: Float = EnemyArchetype.GENERAL_KUROSAWA.maxPosture,
    val enemyPhase: Int = 1,
    val enemyTotalPhases: Int = 1,
    val duelWave: Int = 1,
    val totalWaves: Int = 4,
    val parryCount: Int = 0,
    val lockedOn: Boolean = true,
    val isDeflecting: Boolean = false,
    val canDeathblow: Boolean = false,
    val enemyPerilous: Boolean = false,
    val slowMoActive: Boolean = false,
    val activeBanner: CombatBanner = CombatBanner.NONE,
    val lockScreenX: Float = 0.5f,
    val lockScreenY: Float = 0.42f,
    val lockOnVisible: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val audioEnabled: Boolean = true,
    val fps: Int = 60,
    // Online Multiplayer HUD fields
    val remotePlayerName: String = "Friend Ronin",
    val remoteHp: Float = 100f,
    val remoteMaxHp: Float = 100f,
    val remotePosture: Float = 0f,
    val remoteDowned: Boolean = false,
    val remoteReviveProgress: Float = 0f,
    val canReviveAlly: Boolean = false,
    val playerRoundsWon: Int = 0,
    val remoteRoundsWon: Int = 0,
    val currentRound: Int = 1,
    val lastGoldReward: Int = 0
)
