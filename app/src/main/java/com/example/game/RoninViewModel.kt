package com.example.game

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.game.armory.ArmoryRepository
import com.example.game.armory.ArmoryState
import com.example.game.armory.ArmorColorPreset
import com.example.game.armory.ShinobiAbility
import com.example.game.armory.WeaponType
import com.example.game.assets.CharacterAssetRole
import com.example.game.assets.GitHubAssetManager
import com.example.game.assets.GitHubAssetsUiState
import com.example.game.assets.GraphicsQuality
import com.example.game.audio.CombatAudioEngine
import com.example.game.audio.ShrineMusicEngine
import com.example.game.combat.GameEngine
import com.example.game.combat.GameHudState
import com.example.game.combat.GamePhase
import com.example.game.graphics.ShrineRenderer
import com.example.game.input.HapticFeedbackManager
import com.example.game.multiplayer.MultiplayerConnectionState
import com.example.game.multiplayer.MultiplayerMode
import com.example.game.multiplayer.MultiplayerSessionUiState
import com.example.game.multiplayer.PlayerLoadoutPacket
import com.example.game.multiplayer.WebRtcPeerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RoninViewModel(application: Application) : AndroidViewModel(application) {

    private val haptics = HapticFeedbackManager(application.applicationContext)
    private val audio = CombatAudioEngine()
    private val music = ShrineMusicEngine().apply { start() }
    private val armoryRepo = ArmoryRepository(application.applicationContext)
    val assetManager = GitHubAssetManager(application.applicationContext)
    val peerManager = WebRtcPeerManager(application.applicationContext)

    val assetState: StateFlow<GitHubAssetsUiState> = assetManager.uiState

    val armoryState: StateFlow<ArmoryState> = armoryRepo.stateFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = ArmoryState()
    )

    val multiplayerState: StateFlow<MultiplayerSessionUiState> = peerManager.sessionState

    private val _pendingInviteCode = MutableStateFlow("")
    val pendingInviteCode: StateFlow<String> = _pendingInviteCode.asStateFlow()

    val engine = GameEngine(
        haptics = haptics,
        audio = audio,
        music = music,
        onAwardGold = { gold ->
            viewModelScope.launch { armoryRepo.awardGold(gold) }
        },
        assetManager = assetManager,
        onStageUnlocked = { stage ->
            viewModelScope.launch { armoryRepo.unlockForestStage(stage) }
        }
    )

    val hudState: StateFlow<GameHudState> = engine.hudState

    init {
        viewModelScope.launch {
            armoryState.collect { st ->
                engine.applyArmoryLoadout(st)
            }
        }
        viewModelScope.launch {
            peerManager.incomingEvents.collect { ev ->
                engine.handleIncomingNetworkEvent(ev)
            }
        }
        viewModelScope.launch {
            peerManager.sessionState.collect { mp ->
                if (mp.connectionState == MultiplayerConnectionState.CONNECTED &&
                    mp.remoteLoadout != null &&
                    engine.phase == GamePhase.TITLE
                ) {
                    engine.startMultiplayerMatch(
                        mode = mp.mode,
                        isHost = mp.isHost,
                        coopChapter = mp.coopBossChapter,
                        remoteLoadout = mp.remoteLoadout,
                        manager = peerManager
                    )
                }
            }
        }
    }

    fun createRenderer(): ShrineRenderer = ShrineRenderer(engine, assetManager)

    fun setMoveInput(x: Float, y: Float) = engine.setMoveInput(x, y)
    fun onLightSlash() = engine.onLightSlash()
    fun onHeavyThrust() = engine.onHeavyThrust()
    fun onDeflectPressed(held: Boolean) = engine.onDeflectPressed(held)
    fun onStepDodge() = engine.onStepDodge()
    fun onShinobiArt() = engine.onShinobiAbilitySlot(1)
    fun onShinobiAbilitySlot(slot: Int) = engine.onShinobiAbilitySlot(slot)
    fun onJumpFlip() = engine.onJumpFlip()
    fun onToggleLockOn() = engine.onToggleLockOn()

    fun startStoryMode() {
        peerManager.disconnect()
        engine.startStoryMode()
    }

    fun openChapterMap() {
        peerManager.disconnect()
        engine.openChapterMap()
    }

    fun startForestStage(stage: Int) {
        peerManager.disconnect()
        engine.startForestStage(stage)
    }

    fun advanceMangaPanel() = engine.advanceMangaPanel()
    fun skipMangaCutscene() = engine.skipMangaCutscene()

    fun selectGraphicsQuality(quality: GraphicsQuality) = assetManager.setGraphicsQuality(quality)
    fun selectAssetSlot(role: CharacterAssetRole, selection: String) = assetManager.setCharacterSlot(role, selection)
    fun refreshGitHubAssets() = assetManager.refreshAssetsAsync()

    fun advanceDialogue() = engine.advanceDialogue()
    fun skipDialogue() = engine.skipDialogue()
    fun restartCurrentChapter() = engine.restartCurrentChapter()
    fun togglePause() = engine.togglePause()
    fun toggleHaptics() = engine.setHapticsEnabled(!hudState.value.hapticsEnabled)
    fun toggleAudio() = engine.setAudioEnabled(!hudState.value.audioEnabled)
    fun returnToTitle() {
        peerManager.disconnect()
        engine.returnToTitle()
    }

    // --- Dojo Armory Actions ---
    fun selectWeapon(weapon: WeaponType) {
        viewModelScope.launch {
            if (armoryRepo.unlockOrEquipWeapon(weapon)) {
                haptics.tickLight()
                audio.play(CombatAudioEngine.SoundKind.DEFLECT_CLANG)
            }
        }
    }

    fun selectAbility(ability: ShinobiAbility, slotIndex: Int) {
        viewModelScope.launch {
            if (armoryRepo.unlockOrEquipAbility(ability, slotIndex)) {
                haptics.tickLight()
            }
        }
    }

    fun selectArmorColor(color: ArmorColorPreset) {
        viewModelScope.launch {
            if (armoryRepo.unlockOrEquipArmor(color)) {
                haptics.tickLight()
            }
        }
    }

    // --- Online Multiplayer (WebRTC / PeerJS) Actions ---
    private fun currentLoadoutPacket(mode: MultiplayerMode, coopChapter: Int): PlayerLoadoutPacket {
        val st = armoryState.value
        return PlayerLoadoutPacket(
            playerName = st.playerName,
            weapon = st.equippedWeapon,
            armorColor = st.equippedArmorColor,
            ability1 = st.equippedAbility1,
            ability2 = st.equippedAbility2,
            mode = mode,
            coopChapter = coopChapter
        )
    }

    fun hostMultiplayerRoom(mode: MultiplayerMode, coopChapter: Int) {
        peerManager.hostRoom(
            mode = mode,
            coopChapter = coopChapter,
            localLoadout = currentLoadoutPacket(mode, coopChapter)
        )
    }

    fun joinMultiplayerRoom(code: String) {
        _pendingInviteCode.value = ""
        peerManager.joinRoom(
            roomCodeInput = code,
            localLoadout = currentLoadoutPacket(MultiplayerMode.HONOR_DUEL_1V1, 1)
        )
    }

    fun disconnectMultiplayer() {
        peerManager.disconnect()
    }

    fun requestMultiplayerRematch() {
        engine.requestMultiplayerRematch()
    }

    fun handleDeepLink(uri: Uri?) {
        if (uri == null) return
        if (uri.scheme == "roninoftheash" && uri.host == "join") {
            val code = uri.lastPathSegment?.uppercase()?.filter { it.isLetterOrDigit() }?.take(4).orEmpty()
            if (code.length == 4) {
                _pendingInviteCode.value = code
            }
        }
    }

    fun clearPendingInviteCode() {
        _pendingInviteCode.value = ""
    }

    fun onAppPause() {
        music.setPaused(true)
    }

    fun onAppResume() {
        if (engine.phase != GamePhase.PAUSED) {
            music.setPaused(false)
        }
    }

    override fun onCleared() {
        super.onCleared()
        peerManager.disconnect()
        music.release()
        audio.release()
    }
}
