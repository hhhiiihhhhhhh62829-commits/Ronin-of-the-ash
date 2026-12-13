package com.example

import android.content.Intent
import android.opengl.GLSurfaceView
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.RoninViewModel
import com.example.ui.components.GameHudOverlay
import com.example.ui.theme.RoninTheme

class MainActivity : ComponentActivity() {

    private val viewModel: RoninViewModel by viewModels()
    private var glSurfaceView: GLSurfaceView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.decorView.post { hideSystemBars() }
        viewModel.handleDeepLink(intent?.data)

        setContent {
            RoninTheme {
                val hudState by viewModel.hudState.collectAsStateWithLifecycle()
                val armoryState by viewModel.armoryState.collectAsStateWithLifecycle()
                val assetState by viewModel.assetState.collectAsStateWithLifecycle()
                val multiplayerState by viewModel.multiplayerState.collectAsStateWithLifecycle()
                val pendingInviteCode by viewModel.pendingInviteCode.collectAsStateWithLifecycle()

                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            GLSurfaceView(ctx).apply {
                                setEGLContextClientVersion(3)
                                setEGLConfigChooser(8, 8, 8, 8, 24, 0)
                                preserveEGLContextOnPause = true
                                setRenderer(viewModel.createRenderer())
                                renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                                glSurfaceView = this
                            }
                        }
                    )

                    GameHudOverlay(
                        state = hudState,
                        armory = armoryState,
                        assetState = assetState,
                        mpState = multiplayerState,
                        pendingInviteCode = pendingInviteCode,
                        onMove = viewModel::setMoveInput,
                        onLightSlash = viewModel::onLightSlash,
                        onHeavyThrust = viewModel::onHeavyThrust,
                        onDeflectChanged = viewModel::onDeflectPressed,
                        onStepDodge = viewModel::onStepDodge,
                        onShinobiAbilitySlot = viewModel::onShinobiAbilitySlot,
                        onJumpFlip = viewModel::onJumpFlip,
                        onToggleLockOn = viewModel::onToggleLockOn,
                        onStartStory = viewModel::startStoryMode,
                        onOpenChapterMap = viewModel::openChapterMap,
                        onSelectForestStage = viewModel::startForestStage,
                        onAdvanceMangaPanel = viewModel::advanceMangaPanel,
                        onSkipMangaCutscene = viewModel::skipMangaCutscene,
                        onSelectGraphicsQuality = viewModel::selectGraphicsQuality,
                        onSelectAssetSlot = viewModel::selectAssetSlot,
                        onRefreshAssets = viewModel::refreshGitHubAssets,
                        onAdvanceDialogue = viewModel::advanceDialogue,
                        onSkipDialogue = viewModel::skipDialogue,
                        onRestartChapter = viewModel::restartCurrentChapter,
                        onTogglePause = viewModel::togglePause,
                        onToggleAudio = viewModel::toggleAudio,
                        onToggleHaptics = viewModel::toggleHaptics,
                        onSelectWeapon = viewModel::selectWeapon,
                        onSelectAbility = viewModel::selectAbility,
                        onSelectArmorColor = viewModel::selectArmorColor,
                        onHostRoom = viewModel::hostMultiplayerRoom,
                        onJoinRoom = viewModel::joinMultiplayerRoom,
                        onDisconnectMultiplayer = viewModel::disconnectMultiplayer,
                        onRematch = viewModel::requestMultiplayerRematch,
                        onReturnToTitle = viewModel::returnToTitle,
                        onClearInviteCode = viewModel::clearPendingInviteCode
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleDeepLink(intent.data)
    }

    override fun onResume() {
        super.onResume()
        glSurfaceView?.onResume()
        viewModel.onAppResume()
        hideSystemBars()
    }

    override fun onPause() {
        super.onPause()
        glSurfaceView?.onPause()
        viewModel.onAppPause()
    }

    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
