package com.example.game.graphics

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.game.armory.WeaponType
import com.example.game.assets.CharacterAssetRole
import com.example.game.assets.GitHubAssetManager
import com.example.game.assets.GraphicsQuality
import com.example.game.assets.ParsedGlbModel
import com.example.game.combat.EnemyArchetype
import com.example.game.combat.GameEngine
import com.example.game.combat.GamePhase
import com.example.game.combat.ShockwaveKind
import com.example.game.math.Math3D
import com.example.game.math.Vec3
import com.example.game.multiplayer.MultiplayerMode
import com.example.game.physics.CharacterPose
import com.example.game.physics.ClothSimulation
import com.example.game.physics.CombatAnimState
import java.util.IdentityHashMap
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

class ShrineRenderer(
    private val engine: GameEngine,
    private val assetManager: GitHubAssetManager? = null
) : GLSurfaceView.Renderer {

    private var pbrProgram = 0
    private var shadowProgram = 0
    private var glbProgram = 0
    private var grassProgram = 0
    private var beamProgram = 0
    private var particleProgram = 0
    private var trailProgram = 0

    private var envProbeTex = 0
    private var reflFbo = 0
    private var reflColorTex = 0
    private var reflDepthRb = 0
    private val reflW = 512
    private val reflH = 256

    // Directional Moonlight Shadow Map FBO
    private var shadowFbo = 0
    private var shadowDepthTex = 0
    private var shadowColorTex = 0
    private var currentShadowSize = 0
    private var shadowFboValid = false

    // Static shrine & chapter stage meshes
    private var arenaFloor: GpuMesh? = null
    private var toriiGate: GpuMesh? = null
    private var stoneLantern: GpuMesh? = null
    private var pineTree: GpuMesh? = null
    private var sakuraTree: GpuMesh? = null
    private var bambooCluster: GpuMesh? = null
    private var mountainRing: GpuMesh? = null
    private var moonSphere: GpuMesh? = null
    private var moonBeam: GpuMesh? = null
    private var burningPagoda: GpuMesh? = null
    private var eclipseThrone: GpuMesh? = null
    private var fireWaveArc: GpuMesh? = null
    private var lightningRing: GpuMesh? = null
    private var ironLotusRing: GpuMesh? = null
    private var lightningBoltMesh: GpuMesh? = null
    private var grassField: InstancedGrassField? = null

    // Procedural Character & Enemy meshes
    private var roninTorso: GpuMesh? = null
    private var roninHead: GpuMesh? = null
    private var roninArmorLimb: GpuMesh? = null
    private var roninKatana: GpuMesh? = null
    private var roninTwinBlade: GpuMesh? = null
    private var roninOdachi: GpuMesh? = null

    private var enemyTorso: GpuMesh? = null
    private var enemyHeadNormal: GpuMesh? = null
    private var enemyHeadHorned: GpuMesh? = null
    private var enemyHeadTengu: GpuMesh? = null
    private var enemyArmorLimb: GpuMesh? = null
    private var enemyKatana: GpuMesh? = null
    private var enemyShield: GpuMesh? = null
    private var enemyNaginata: GpuMesh? = null
    private var enemyOdachi: GpuMesh? = null
    private var enemyDualBlade: GpuMesh? = null

    // Chapter 1 Shadow Ninja & Corrupted Warlord rigs
    private var ninjaTorso: GpuMesh? = null
    private var ninjaHead: GpuMesh? = null
    private var warlordTorso: GpuMesh? = null
    private var warlordHead: GpuMesh? = null

    // GitHub GLB GPU model cache synced cleanly on the GL thread
    private val glbGpuCache = IdentityHashMap<ParsedGlbModel, GlbGpuModel>()
    private var lastSyncedAssetVersion = -1
    private var glbKatana: GlbGpuModel? = null
    private var glbSakura: GlbGpuModel? = null
    private var glbPlayer: GlbGpuModel? = null
    private var glbNinja: GlbGpuModel? = null
    private var glbBoss: GlbGpuModel? = null

    private val clothSim = ClothSimulation()
    private val remoteClothSim = ClothSimulation()
    private val particlePool = ParticlePool(960)
    private val playerTrail = BladeTrailRibbon(22)
    private val enemyTrail = BladeTrailRibbon(22)
    private val remoteTrail = BladeTrailRibbon(22)

    private val projMat = FloatArray(16)
    private val viewMat = FloatArray(16)
    private val viewProjMat = FloatArray(16)
    private val lightProjMat = FloatArray(16)
    private val lightViewMat = FloatArray(16)
    private val lightViewProjMat = FloatArray(16)
    private val modelMat = FloatArray(16)
    private val glbWorkMat = FloatArray(16)
    private val normalMat = FloatArray(9)
    private val identityMat = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }

    private val toriiPositions = arrayOf(
        floatArrayOf(0f, 0f, -12.5f, 0f),
        floatArrayOf(0f, 0f, 13.5f, 0f)
    )
    private val lanternCoords = arrayOf(
        Vec3(-6.2f, 0f, -6.2f),
        Vec3(6.2f, 0f, -6.2f),
        Vec3(-6.2f, 0f, 6.2f),
        Vec3(6.2f, 0f, 6.2f)
    )
    private val treeSpecs = arrayOf(
        floatArrayOf(-14.5f, -13.0f, 1.15f, 0.3f, 0f),
        floatArrayOf(14.0f, -12.5f, 1.25f, 1.8f, 0f),
        floatArrayOf(-16.2f, 3.5f, 1.05f, 3.1f, 0f),
        floatArrayOf(16.0f, 4.2f, 1.18f, 4.4f, 0f),
        floatArrayOf(-11.5f, 14.5f, 1.10f, 2.2f, 0f),
        floatArrayOf(11.8f, 14.2f, 1.22f, 5.1f, 0f),
        floatArrayOf(-9.8f, -11.2f, 1.0f, 0.9f, 1f),
        floatArrayOf(9.5f, -11.0f, 1.08f, 2.7f, 1f),
        floatArrayOf(-13.8f, -4.5f, 1.05f, 4.0f, 1f),
        floatArrayOf(13.8f, -4.8f, 0.98f, 1.2f, 1f),
        floatArrayOf(-13.2f, 9.5f, 1.12f, 3.5f, 1f),
        floatArrayOf(13.5f, 9.2f, 1.02f, 0.4f, 1f)
    )

    private var viewW = 1280
    private var viewH = 720
    private var lastNano = 0L
    private var fpsAccumTime = 0f
    private var fpsFrames = 0
    private var firstFrameDrawn = false
    private var deferredInitStep = 0
    private var clothGlReady = false

    // PBR shader uniform locations
    private var uModel = -1
    private var uViewProj = -1
    private var uLightViewProj = -1
    private var uNormalMat = -1
    private var uTime = -1
    private var uWindPhase = -1
    private var uFlipY = -1
    private var uCameraPos = -1
    private var uIsReflectionPass = -1
    private var uKatanaEmissive = -1
    private var uChapterMode = -1
    private var uSkyFlash = -1
    private var uShadowsEnabled = -1
    private var uAfterimageAlpha = -1
    private var uArmorTint = -1
    private var uScarfTint = -1
    private var uCharPosLoc = -1
    private var uLanternPosLoc = -1
    private var uLanternColLoc = -1
    private var uClashPosLoc = -1
    private var uClashColLoc = -1
    private var uEnvProbeLoc = -1
    private var uPlanarReflLoc = -1
    private var uShadowMapLoc = -1

    // Shadow shader uniforms
    private var uShadowModel = -1
    private var uShadowLVP = -1

    // GLB shader uniforms
    private var uGlbModel = -1
    private var uGlbViewProj = -1
    private var uGlbLightViewProj = -1
    private var uGlbNormalMat = -1
    private var uGlbTime = -1
    private var uGlbWindSway = -1
    private var uGlbCameraPos = -1
    private var uGlbHasBaseTex = -1
    private var uGlbKatanaEmissive = -1
    private var uGlbShadowsEnabled = -1
    private var uGlbLanternPos = -1
    private var uGlbLanternCol = -1
    private var uGlbBaseTex = -1
    private var uGlbEnvProbe = -1
    private var uGlbShadowMap = -1

    // Grass shader uniforms
    private var uGrassVP = -1
    private var uGrassTime = -1
    private var uGrassCharPos = -1
    private var uGrassCamPos = -1

    // Beam, Trail & Particle shader uniforms
    private var uBeamModel = -1
    private var uBeamVP = -1
    private var uBeamCam = -1
    private var uBeamTime = -1
    private var uTrailVP = -1
    private var uParticleVP = -1
    private var uParticleScreenScale = -1

    private val lanternPosFlat = FloatArray(16)
    private val lanternColFlat = FloatArray(12)
    private val charPosFlat = FloatArray(9)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        // Keep onSurfaceCreated() sub-millisecond so Frame 1 draws immediately and
        // never triggers SurfaceSyncGroup 1000ms timeouts on slower/virtual GPUs.
        pbrProgram = 0
        shadowProgram = 0
        glbProgram = 0
        grassProgram = 0
        beamProgram = 0
        particleProgram = 0
        trailProgram = 0

        envProbeTex = 0
        reflFbo = 0
        reflColorTex = 0
        reflDepthRb = 0
        shadowFbo = 0
        shadowDepthTex = 0
        shadowColorTex = 0
        currentShadowSize = 0
        shadowFboValid = false

        arenaFloor = null
        toriiGate = null
        stoneLantern = null
        pineTree = null
        sakuraTree = null
        bambooCluster = null
        mountainRing = null
        moonSphere = null
        moonBeam = null
        burningPagoda = null
        eclipseThrone = null
        fireWaveArc = null
        lightningRing = null
        ironLotusRing = null
        lightningBoltMesh = null
        grassField = null

        roninTorso = null
        roninHead = null
        roninArmorLimb = null
        roninKatana = null
        roninTwinBlade = null
        roninOdachi = null
        enemyTorso = null
        enemyHeadNormal = null
        enemyHeadHorned = null
        enemyHeadTengu = null
        enemyArmorLimb = null
        enemyKatana = null
        enemyShield = null
        enemyNaginata = null
        enemyOdachi = null
        enemyDualBlade = null
        ninjaTorso = null
        ninjaHead = null
        warlordTorso = null
        warlordHead = null

        glbGpuCache.clear()
        glbKatana = null
        glbSakura = null
        glbPlayer = null
        glbNinja = null
        glbBoss = null

        uBeamModel = -1
        uBeamVP = -1
        uBeamCam = -1
        uBeamTime = -1
        uTrailVP = -1
        uParticleVP = -1
        uParticleScreenScale = -1

        clothGlReady = false
        firstFrameDrawn = false
        deferredInitStep = 0
        lastSyncedAssetVersion = -1
        lastNano = System.nanoTime()
    }

    private fun stepDeferredGpuInit() {
        when (deferredInitStep) {
            0 -> {
                envProbeTex = EnvProbeBuilder.createMoonlitCubemap(32)
                initReflectionFbo()
                deferredInitStep = 1
            }
            1 -> {
                pbrProgram = ShaderCompiler.compileProgram(ShrineShaders.PBR_VERTEX, ShrineShaders.PBR_FRAGMENT)
                if (pbrProgram != 0) cachePbrUniforms()
                deferredInitStep = 2
            }
            2 -> {
                arenaFloor = ShrineMeshes.createArenaFloor(20f)
                toriiGate = ShrineMeshes.createToriiGate()
                stoneLantern = ShrineMeshes.createStoneLantern()
                pineTree = ShrineMeshes.createPineTree()
                mountainRing = ShrineMeshes.createMountainRing()
                moonSphere = ShrineMeshes.createMoonSphere()
                deferredInitStep = 3
            }
            3 -> {
                roninTorso = ShrineMeshes.createTorsoMesh(isEnemy = false, isBoss = false)
                roninHead = ShrineMeshes.createRoninHeadAndKasa()
                roninArmorLimb = ShrineMeshes.createLimbMesh(MaterialId.RONIN_ARMOR)
                roninKatana = ShrineMeshes.createKatanaMesh(1.18f, isEnemy = false)

                enemyTorso = ShrineMeshes.createTorsoMesh(isEnemy = true, isBoss = true)
                enemyHeadNormal = ShrineMeshes.createEnemyHead(hasHorns = false, isTengu = false)
                enemyArmorLimb = ShrineMeshes.createLimbMesh(MaterialId.ENEMY_ARMOR)
                enemyKatana = ShrineMeshes.createKatanaMesh(1.24f, isEnemy = true)

                clothSim.initGl(Vec3(0f, 1.48f, 5.2f), engine.playerYaw)
                remoteClothSim.initGl(Vec3(0f, 1.48f, -5.2f), 0f)
                clothGlReady = true
                deferredInitStep = 4
            }
            4 -> {
                beamProgram = ShaderCompiler.compileProgram(ShrineShaders.BEAM_VERTEX, ShrineShaders.BEAM_FRAGMENT)
                if (beamProgram != 0) {
                    uBeamModel = GLES30.glGetUniformLocation(beamProgram, "uModel")
                    uBeamVP = GLES30.glGetUniformLocation(beamProgram, "uViewProj")
                    uBeamCam = GLES30.glGetUniformLocation(beamProgram, "uCameraPos")
                    uBeamTime = GLES30.glGetUniformLocation(beamProgram, "uTime")
                }
                particleProgram = ShaderCompiler.compileProgram(ShrineShaders.PARTICLE_VERTEX, ShrineShaders.PARTICLE_FRAGMENT)
                if (particleProgram != 0) {
                    uParticleVP = GLES30.glGetUniformLocation(particleProgram, "uViewProj")
                    uParticleScreenScale = GLES30.glGetUniformLocation(particleProgram, "uScreenScale")
                }
                trailProgram = ShaderCompiler.compileProgram(ShrineShaders.TRAIL_VERTEX, ShrineShaders.TRAIL_FRAGMENT)
                if (trailProgram != 0) {
                    uTrailVP = GLES30.glGetUniformLocation(trailProgram, "uViewProj")
                }
                moonBeam = ShrineMeshes.createMoonBeamCone()
                sakuraTree = ShrineMeshes.createSakuraTree()
                bambooCluster = ShrineMeshes.createBambooCluster()
                particlePool.initGl()
                playerTrail.initGl()
                enemyTrail.initGl()
                remoteTrail.initGl()
                deferredInitStep = 5
            }
            5 -> {
                shadowProgram = ShaderCompiler.compileProgram(ShrineShaders.SHADOW_VERTEX, ShrineShaders.SHADOW_FRAGMENT)
                if (shadowProgram != 0) {
                    uShadowModel = GLES30.glGetUniformLocation(shadowProgram, "uModel")
                    uShadowLVP = GLES30.glGetUniformLocation(shadowProgram, "uLightViewProj")
                    val initialShadowSize = assetManager?.uiState?.value?.graphicsQuality?.shadowMapSize
                        ?: GraphicsQuality.HIGH.shadowMapSize
                    if (initialShadowSize > 0) {
                        initOrResizeShadowFbo(initialShadowSize)
                    }
                }
                deferredInitStep = 6
            }
            6 -> {
                grassProgram = ShaderCompiler.compileProgram(ShrineShaders.GRASS_VERTEX, ShrineShaders.GRASS_FRAGMENT)
                if (grassProgram != 0) {
                    uGrassVP = GLES30.glGetUniformLocation(grassProgram, "uViewProj")
                    uGrassTime = GLES30.glGetUniformLocation(grassProgram, "uTime")
                    uGrassCharPos = GLES30.glGetUniformLocation(grassProgram, "uCharacterPositions")
                    uGrassCamPos = GLES30.glGetUniformLocation(grassProgram, "uCameraPos")
                    grassField = InstancedGrassField(2200).apply { initGl() }
                }
                deferredInitStep = 7
            }
            7 -> {
                glbProgram = ShaderCompiler.compileProgram(ShrineShaders.GLB_VERTEX, ShrineShaders.GLB_FRAGMENT)
                if (glbProgram != 0) cacheGlbUniforms()
                roninTwinBlade = ShrineMeshes.createKatanaMesh(0.96f, isEnemy = false)
                roninOdachi = ShrineMeshes.createKatanaMesh(1.92f, isEnemy = false)
                ninjaTorso = ShrineMeshes.createShadowNinjaTorso()
                ninjaHead = ShrineMeshes.createShadowNinjaHead()
                warlordTorso = ShrineMeshes.createWarlordTorso()
                warlordHead = ShrineMeshes.createWarlordHead()
                burningPagoda = ShrineMeshes.createBurningPagodaMesh()
                eclipseThrone = ShrineMeshes.createEclipseThroneMesh()
                fireWaveArc = ShrineMeshes.createFireWaveArcMesh()
                lightningRing = ShrineMeshes.createLightningRingMesh()
                ironLotusRing = ShrineMeshes.createIronLotusRingMesh()
                lightningBoltMesh = ShrineMeshes.createLightningBoltMesh()
                enemyHeadHorned = ShrineMeshes.createEnemyHead(hasHorns = true, isTengu = false)
                enemyHeadTengu = ShrineMeshes.createEnemyHead(hasHorns = true, isTengu = true)
                enemyShield = ShrineMeshes.createShieldMesh()
                enemyNaginata = ShrineMeshes.createNaginataMesh()
                enemyOdachi = ShrineMeshes.createOdachiMesh()
                enemyDualBlade = ShrineMeshes.createKatanaMesh(1.15f, isEnemy = true)
                deferredInitStep = 8
            }
        }
    }

    private fun cachePbrUniforms() {
        uModel = GLES30.glGetUniformLocation(pbrProgram, "uModel")
        uViewProj = GLES30.glGetUniformLocation(pbrProgram, "uViewProj")
        uLightViewProj = GLES30.glGetUniformLocation(pbrProgram, "uLightViewProj")
        uNormalMat = GLES30.glGetUniformLocation(pbrProgram, "uNormalMat")
        uTime = GLES30.glGetUniformLocation(pbrProgram, "uTime")
        uWindPhase = GLES30.glGetUniformLocation(pbrProgram, "uWindPhase")
        uFlipY = GLES30.glGetUniformLocation(pbrProgram, "uFlipY")
        uCameraPos = GLES30.glGetUniformLocation(pbrProgram, "uCameraPos")
        uIsReflectionPass = GLES30.glGetUniformLocation(pbrProgram, "uIsReflectionPass")
        uKatanaEmissive = GLES30.glGetUniformLocation(pbrProgram, "uKatanaEmissive")
        uChapterMode = GLES30.glGetUniformLocation(pbrProgram, "uChapterMode")
        uSkyFlash = GLES30.glGetUniformLocation(pbrProgram, "uSkyFlash")
        uShadowsEnabled = GLES30.glGetUniformLocation(pbrProgram, "uShadowsEnabled")
        uAfterimageAlpha = GLES30.glGetUniformLocation(pbrProgram, "uAfterimageAlpha")
        uArmorTint = GLES30.glGetUniformLocation(pbrProgram, "uArmorTint")
        uScarfTint = GLES30.glGetUniformLocation(pbrProgram, "uScarfTint")
        uCharPosLoc = GLES30.glGetUniformLocation(pbrProgram, "uCharacterPositions")
        uLanternPosLoc = GLES30.glGetUniformLocation(pbrProgram, "uLanternPos")
        uLanternColLoc = GLES30.glGetUniformLocation(pbrProgram, "uLanternColor")
        uClashPosLoc = GLES30.glGetUniformLocation(pbrProgram, "uClashPos")
        uClashColLoc = GLES30.glGetUniformLocation(pbrProgram, "uClashColor")
        uEnvProbeLoc = GLES30.glGetUniformLocation(pbrProgram, "uEnvProbe")
        uPlanarReflLoc = GLES30.glGetUniformLocation(pbrProgram, "uPlanarReflection")
        uShadowMapLoc = GLES30.glGetUniformLocation(pbrProgram, "uShadowMap")
    }

    private fun cacheGlbUniforms() {
        uGlbModel = GLES30.glGetUniformLocation(glbProgram, "uModel")
        uGlbViewProj = GLES30.glGetUniformLocation(glbProgram, "uViewProj")
        uGlbLightViewProj = GLES30.glGetUniformLocation(glbProgram, "uLightViewProj")
        uGlbNormalMat = GLES30.glGetUniformLocation(glbProgram, "uNormalMat")
        uGlbTime = GLES30.glGetUniformLocation(glbProgram, "uTime")
        uGlbWindSway = GLES30.glGetUniformLocation(glbProgram, "uWindSway")
        uGlbCameraPos = GLES30.glGetUniformLocation(glbProgram, "uCameraPos")
        uGlbHasBaseTex = GLES30.glGetUniformLocation(glbProgram, "uHasBaseTex")
        uGlbKatanaEmissive = GLES30.glGetUniformLocation(glbProgram, "uKatanaEmissive")
        uGlbShadowsEnabled = GLES30.glGetUniformLocation(glbProgram, "uShadowsEnabled")
        uGlbLanternPos = GLES30.glGetUniformLocation(glbProgram, "uLanternPos")
        uGlbLanternCol = GLES30.glGetUniformLocation(glbProgram, "uLanternColor")
        uGlbBaseTex = GLES30.glGetUniformLocation(glbProgram, "uBaseTex")
        uGlbEnvProbe = GLES30.glGetUniformLocation(glbProgram, "uEnvProbe")
        uGlbShadowMap = GLES30.glGetUniformLocation(glbProgram, "uShadowMap")
    }

    private fun initReflectionFbo() {
        val fbos = IntArray(1)
        val texs = IntArray(1)
        val rbs = IntArray(1)
        GLES30.glGenFramebuffers(1, fbos, 0)
        GLES30.glGenTextures(1, texs, 0)
        GLES30.glGenRenderbuffers(1, rbs, 0)

        reflFbo = fbos[0]
        reflColorTex = texs[0]
        reflDepthRb = rbs[0]

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, reflColorTex)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, reflW, reflH, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, reflDepthRb)
        GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT16, reflW, reflH)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, reflFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, reflColorTex, 0)
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, reflDepthRb)
        GLES30.glClearColor(0.032f, 0.045f, 0.078f, 1.0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun initOrResizeShadowFbo(size: Int) {
        if (size <= 0) return
        if (size == currentShadowSize && shadowFbo != 0) return

        if (shadowFbo != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(shadowFbo), 0)
            GLES30.glDeleteTextures(2, intArrayOf(shadowDepthTex, shadowColorTex), 0)
            shadowFbo = 0
            shadowDepthTex = 0
            shadowColorTex = 0
        }

        val fbos = IntArray(1)
        val texs = IntArray(2)
        GLES30.glGenFramebuffers(1, fbos, 0)
        GLES30.glGenTextures(2, texs, 0)
        shadowFbo = fbos[0]
        shadowDepthTex = texs[0]
        shadowColorTex = texs[1]
        currentShadowSize = size

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowDepthTex)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_DEPTH_COMPONENT16,
            size,
            size,
            0,
            GLES30.GL_DEPTH_COMPONENT,
            GLES30.GL_UNSIGNED_SHORT,
            null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowColorTex)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA,
            size,
            size,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, shadowColorTex, 0)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, shadowDepthTex, 0)
        shadowFboValid = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun syncGitHubGlbModelsIfNeeded() {
        val mgr = assetManager ?: return
        val ver = mgr.assetVersion
        if (ver == lastSyncedAssetVersion) return
        lastSyncedAssetVersion = ver

        glbKatana = resolveOrUploadGlb(mgr.getKatanaModel())
        glbSakura = resolveOrUploadGlb(mgr.getSakuraModel())
        glbPlayer = resolveOrUploadGlb(mgr.getCharacterModel(CharacterAssetRole.PLAYER))
        glbNinja = resolveOrUploadGlb(mgr.getCharacterModel(CharacterAssetRole.NINJA))
        glbBoss = resolveOrUploadGlb(mgr.getCharacterModel(CharacterAssetRole.BOSS))
    }

    private fun resolveOrUploadGlb(parsed: ParsedGlbModel?): GlbGpuModel? {
        parsed ?: return null
        if (parsed.subMeshes.isEmpty()) return null
        val existing = glbGpuCache[parsed]
        if (existing != null) return existing
        val uploaded = GlbGpuModel(parsed)
        glbGpuCache[parsed] = uploaded
        return uploaded
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewW = width.coerceAtLeast(1)
        viewH = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewW, viewH)
        val aspect = viewW.toFloat() / viewH.toFloat()
        Matrix.perspectiveM(projMat, 0, 52f, aspect, 0.25f, 140f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        if (!firstFrameDrawn) {
            lastNano = now
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, viewW, viewH)
            GLES30.glClearColor(0.025f, 0.036f, 0.064f, 1.0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            firstFrameDrawn = true
            return
        }

        val dt = ((now - lastNano) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
        lastNano = now

        fpsAccumTime += dt
        fpsFrames++
        if (fpsAccumTime >= 0.5f) {
            engine.currentFps = (fpsFrames / fpsAccumTime).toInt().coerceIn(1, 120)
            fpsAccumTime = 0f
            fpsFrames = 0
        }

        val quality = assetManager?.uiState?.value?.graphicsQuality ?: GraphicsQuality.HIGH
        if (deferredInitStep < 8) {
            stepDeferredGpuInit()
        }
        if (deferredInitStep >= 8) {
            syncGitHubGlbModelsIfNeeded()
        }
        if (deferredInitStep >= 6 && quality.shadowMapSize > 0 && quality.shadowMapSize != currentShadowSize) {
            initOrResizeShadowFbo(quality.shadowMapSize)
        }

        val fxReady = deferredInitStep >= 5
        particlePool.petalBudget = quality.petalCount
        particlePool.setChapterAtmosphere(engine.currentChapter)
        if (fxReady) {
            engine.step(dt, particlePool, playerTrail, enemyTrail, remoteTrail)
        } else {
            engine.step(dt, null, null, null, null)
        }

        if (engine.phase != GamePhase.PAUSED) {
            val stepDt = when {
                engine.perfectDodgeTimer > 0f -> dt * 0.40f
                engine.playerAnim == CombatAnimState.EXECUTING_DEATHBLOW &&
                    engine.multiplayerMode == MultiplayerMode.NONE -> dt * 0.30f
                else -> dt
            }
            if (clothGlReady) {
                clothSim.step(
                    stepDt,
                    engine.simTime,
                    engine.playerPose.collarCenter,
                    engine.playerYaw,
                    engine.playerVel,
                    engine.playerPose.torsoCenter,
                    engine.playerPose.pelvisCenter
                )
                if (engine.multiplayerMode != MultiplayerMode.NONE) {
                    remoteClothSim.step(
                        stepDt,
                        engine.simTime,
                        engine.remotePose.collarCenter,
                        engine.remoteYaw,
                        engine.remoteVel,
                        engine.remotePose.torsoCenter,
                        engine.remotePose.pelvisCenter
                    )
                }
            }
            if (fxReady) {
                particlePool.update(stepDt, engine.simTime)
                playerTrail.update(stepDt)
                enemyTrail.update(stepDt)
                remoteTrail.update(stepDt)
            }
        }

        Matrix.setLookAtM(
            viewMat, 0,
            engine.cameraEye.x, engine.cameraEye.y, engine.cameraEye.z,
            engine.cameraTarget.x, engine.cameraTarget.y, engine.cameraTarget.z,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(viewProjMat, 0, projMat, 0, viewMat, 0)

        updateScreenLockProjection()
        updateLightingUniformArrays()

        // Update directional moonlight orthographic matrix centered near duel arena center
        val focusX = engine.playerPos.x * 0.5f
        val focusZ = engine.playerPos.z * 0.5f
        Matrix.setLookAtM(
            lightViewMat, 0,
            focusX - 12.6f, 21.6f, focusZ - 16.5f,
            focusX, 0.4f, focusZ,
            0f, 1f, 0f
        )
        Matrix.orthoM(lightProjMat, 0, -16f, 16f, -16f, 16f, 2f, 52f)
        Matrix.multiplyMM(lightViewProjMat, 0, lightProjMat, 0, lightViewMat, 0)

        val pbrReady = deferredInitStep >= 4 && pbrProgram != 0 && envProbeTex != 0 && reflColorTex != 0
        val shadowsActive = pbrReady && deferredInitStep >= 6 && shadowProgram != 0 && quality.shadowMapSize > 0 && shadowFboValid

        // Pass 0: Directional Moonlight Shadow Map
        if (shadowsActive) {
            renderShadowPass()
        }

        // Pass 1: Planar Wet-Stone Reflection FBO
        if (pbrReady && reflFbo != 0) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, reflFbo)
            GLES30.glViewport(0, 0, reflW, reflH)
            GLES30.glClearColor(0.032f, 0.045f, 0.078f, 1.0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            GLES30.glFrontFace(GLES30.GL_CW)
            renderPbrScene(isReflectionPass = true, shadowsActive = false)
            GLES30.glFrontFace(GLES30.GL_CCW)
        }

        // Pass 2: Main Screen Backbuffer
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, viewW, viewH)
        when (engine.currentChapter) {
            3 -> GLES30.glClearColor(0.06f, 0.025f, 0.018f, 1.0f)
            4 -> GLES30.glClearColor(0.04f, 0.018f, 0.035f, 1.0f)
            else -> GLES30.glClearColor(0.025f, 0.036f, 0.064f, 1.0f)
        }
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        if (pbrReady) {
            renderPbrScene(isReflectionPass = false, shadowsActive = shadowsActive)
            if (deferredInitStep >= 8) {
                renderGlbPropsAndCharacters(shadowsActive = shadowsActive)
            }
            if (deferredInitStep >= 7) {
                renderInstancedGrass(quality.grassCount)
            }
            renderVolumetricMoonBeams()
            renderBladeTrails()
            renderPooledParticles()
        }
    }

    private fun renderShadowPass() {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glViewport(0, 0, currentShadowSize, currentShadowSize)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        GLES30.glUseProgram(shadowProgram)
        GLES30.glUniformMatrix4fv(uShadowLVP, 1, false, lightViewProjMat, 0)

        for (tp in toriiPositions) {
            Matrix.setIdentityM(modelMat, 0)
            Matrix.translateM(modelMat, 0, tp[0], tp[1], tp[2])
            drawShadowMesh(toriiGate, modelMat)
        }
        for (l in lanternCoords) {
            Matrix.setIdentityM(modelMat, 0)
            Matrix.translateM(modelMat, 0, l.x, l.y, l.z)
            drawShadowMesh(stoneLantern, modelMat)
        }

        // Player shadow
        drawShadowCharacter(engine.playerPose, roninTorso, roninHead, roninArmorLimb, roninKatana)

        // Enemy / Ninjas shadows
        if (engine.isForestWaveMode()) {
            for (n in engine.stageNinjas) {
                if (!n.alive) continue
                drawShadowCharacter(n.pose, ninjaTorso, ninjaHead, enemyArmorLimb, enemyKatana)
            }
        } else if (engine.multiplayerMode != MultiplayerMode.HONOR_DUEL_1V1) {
            val isWarlord = engine.isForestCampaign
            drawShadowCharacter(
                engine.enemyPose,
                if (isWarlord) warlordTorso else enemyTorso,
                if (isWarlord) warlordHead else enemyHeadHorned,
                enemyArmorLimb,
                enemyOdachi
            )
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun drawShadowMesh(mesh: GpuMesh?, m: FloatArray) {
        mesh ?: return
        GLES30.glUniformMatrix4fv(uShadowModel, 1, false, m, 0)
        mesh.draw()
    }

    private fun drawShadowCharacter(
        pose: CharacterPose,
        torso: GpuMesh?,
        head: GpuMesh?,
        limb: GpuMesh?,
        weapon: GpuMesh?
    ) {
        drawShadowMesh(torso, pose.torsoMat)
        drawShadowMesh(head, pose.headMat)
        drawShadowMesh(limb, pose.leftUpperArmMat)
        drawShadowMesh(limb, pose.leftForearmMat)
        drawShadowMesh(limb, pose.rightUpperArmMat)
        drawShadowMesh(limb, pose.rightForearmMat)
        drawShadowMesh(limb, pose.leftThighMat)
        drawShadowMesh(limb, pose.leftShinMat)
        drawShadowMesh(limb, pose.rightThighMat)
        drawShadowMesh(limb, pose.rightShinMat)
        drawShadowMesh(weapon, pose.katanaMat)
    }

    private fun updateLightingUniformArrays() {
        val t = engine.simTime
        for (i in 0 until 4) {
            val l = lanternCoords[i]
            lanternPosFlat[i * 4] = l.x
            lanternPosFlat[i * 4 + 1] = 1.85f
            lanternPosFlat[i * 4 + 2] = l.z
            lanternPosFlat[i * 4 + 3] = 1f

            val flicker = 0.86f + 0.16f * sin(t * 11.3f + i * 2.1f) + 0.08f * cos(t * 19.7f + i)
            if (engine.currentChapter == 4) {
                lanternColFlat[i * 3] = 0.95f * flicker
                lanternColFlat[i * 3 + 1] = 0.24f * flicker
                lanternColFlat[i * 3 + 2] = 0.42f * flicker
            } else {
                lanternColFlat[i * 3] = 1.0f * flicker
                lanternColFlat[i * 3 + 1] = 0.44f * flicker
                lanternColFlat[i * 3 + 2] = 0.10f * flicker
            }
        }
        charPosFlat[0] = engine.playerPos.x; charPosFlat[1] = engine.playerPos.y; charPosFlat[2] = engine.playerPos.z
        if (engine.multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1) {
            charPosFlat[3] = engine.remotePos.x; charPosFlat[4] = engine.remotePos.y; charPosFlat[5] = engine.remotePos.z
            charPosFlat[6] = 0f; charPosFlat[7] = -100f; charPosFlat[8] = 0f
        } else if (engine.multiplayerMode == MultiplayerMode.COOP_BOSS_RAID) {
            charPosFlat[3] = engine.enemyPos.x; charPosFlat[4] = engine.enemyPos.y; charPosFlat[5] = engine.enemyPos.z
            charPosFlat[6] = engine.remotePos.x; charPosFlat[7] = engine.remotePos.y; charPosFlat[8] = engine.remotePos.z
        } else if (engine.isForestWaveMode()) {
            val living = engine.stageNinjas.filter { it.alive }
            val n0 = living.getOrNull(0)
            val n1 = living.getOrNull(1)
            if (n0 != null) {
                charPosFlat[3] = n0.pos.x; charPosFlat[4] = n0.pos.y; charPosFlat[5] = n0.pos.z
            } else {
                charPosFlat[3] = 0f; charPosFlat[4] = -100f; charPosFlat[5] = 0f
            }
            if (n1 != null) {
                charPosFlat[6] = n1.pos.x; charPosFlat[7] = n1.pos.y; charPosFlat[8] = n1.pos.z
            } else {
                charPosFlat[6] = 0f; charPosFlat[7] = -100f; charPosFlat[8] = 0f
            }
        } else {
            charPosFlat[3] = engine.enemyPos.x; charPosFlat[4] = engine.enemyPos.y; charPosFlat[5] = engine.enemyPos.z
            charPosFlat[6] = 0f; charPosFlat[7] = -100f; charPosFlat[8] = 0f
        }
    }

    private fun renderPbrScene(isReflectionPass: Boolean, shadowsActive: Boolean) {
        GLES30.glUseProgram(pbrProgram)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_CUBE_MAP, envProbeTex)
        GLES30.glUniform1i(uEnvProbeLoc, 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, reflColorTex)
        GLES30.glUniform1i(uPlanarReflLoc, 1)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, if (shadowsActive) shadowDepthTex else reflColorTex)
        GLES30.glUniform1i(uShadowMapLoc, 2)

        GLES30.glUniformMatrix4fv(uViewProj, 1, false, viewProjMat, 0)
        GLES30.glUniformMatrix4fv(uLightViewProj, 1, false, lightViewProjMat, 0)
        GLES30.glUniform1f(uTime, engine.simTime)
        GLES30.glUniform1f(uFlipY, if (isReflectionPass) 1f else 0f)
        GLES30.glUniform1f(uIsReflectionPass, if (isReflectionPass) 1f else 0f)
        GLES30.glUniform1f(uChapterMode, engine.currentChapter.toFloat())
        GLES30.glUniform1f(uSkyFlash, engine.skyFlash)
        GLES30.glUniform1f(uShadowsEnabled, if (shadowsActive) 1f else 0f)
        GLES30.glUniform1f(uAfterimageAlpha, 0f)
        GLES30.glUniform3f(uCameraPos, engine.cameraEye.x, engine.cameraEye.y, engine.cameraEye.z)
        val pArmor = engine.equippedArmorColor
        GLES30.glUniform3f(uArmorTint, pArmor.r, pArmor.g, pArmor.b)
        GLES30.glUniform3f(uScarfTint, pArmor.scarfR, pArmor.scarfG, pArmor.scarfB)
        GLES30.glUniform3fv(uCharPosLoc, 3, charPosFlat, 0)
        GLES30.glUniform4fv(uLanternPosLoc, 4, lanternPosFlat, 0)
        GLES30.glUniform3fv(uLanternColLoc, 4, lanternColFlat, 0)
        GLES30.glUniform3f(uClashPosLoc, engine.clashLightPos.x, engine.clashLightPos.y, engine.clashLightPos.z)
        GLES30.glUniform3f(uClashColLoc, engine.clashLightColor.x, engine.clashLightColor.y, engine.clashLightColor.z)
        GLES30.glUniform1f(uKatanaEmissive, 0f)
        GLES30.glUniform1f(uWindPhase, 0f)

        if (!isReflectionPass) {
            drawWithModel(arenaFloor, identityMat)
        }

        drawWithModel(mountainRing, identityMat)
        Matrix.setIdentityM(modelMat, 0)
        Matrix.translateM(modelMat, 0, -24f, 38f, -34f)
        drawWithModel(moonSphere, modelMat)

        when (engine.currentChapter) {
            3 -> {
                Matrix.setIdentityM(modelMat, 0)
                Matrix.translateM(modelMat, 0, 0f, 0f, -18.5f)
                drawWithModel(burningPagoda, modelMat)
            }
            4 -> {
                Matrix.setIdentityM(modelMat, 0)
                Matrix.translateM(modelMat, 0, 0f, 0f, -15.5f)
                drawWithModel(eclipseThrone, modelMat)
            }
            else -> {
                for (tp in toriiPositions) {
                    Matrix.setIdentityM(modelMat, 0)
                    Matrix.translateM(modelMat, 0, tp[0], tp[1], tp[2])
                    drawWithModel(toriiGate, modelMat)
                }
            }
        }

        for (l in lanternCoords) {
            Matrix.setIdentityM(modelMat, 0)
            Matrix.translateM(modelMat, 0, l.x, l.y, l.z)
            drawWithModel(stoneLantern, modelMat)
        }

        // Procedural trees (skip sakura slots if GitHub sakura.glb is active so they don't overlap)
        for (ts in treeSpecs) {
            val isSakuraSlot = engine.currentChapter == 1 && ts[4] < 0.5f
            if (isSakuraSlot && glbSakura != null && !isReflectionPass) continue
            Matrix.setIdentityM(modelMat, 0)
            Matrix.translateM(modelMat, 0, ts[0], 0f, ts[1])
            Matrix.scaleM(modelMat, 0, ts[2], ts[2], ts[2])
            GLES30.glUniform1f(uWindPhase, ts[3])
            val mesh = when {
                engine.currentChapter == 2 || ts[4] >= 0.5f -> bambooCluster ?: pineTree
                isSakuraSlot -> sakuraTree ?: pineTree
                else -> pineTree
            }
            drawWithModel(mesh, modelMat)
        }
        GLES30.glUniform1f(uWindPhase, 0f)

        // Active Fire-Wave Arcs, Dark Lightning, & Iron Lotus Shockwaves
        for (sw in engine.shockwaves) {
            if (!sw.active) continue
            Matrix.setIdentityM(modelMat, 0)
            Matrix.translateM(modelMat, 0, sw.origin.x, 0f, sw.origin.z)
            Matrix.scaleM(modelMat, 0, sw.radius, 1f, sw.radius)
            val mesh = when (sw.kind) {
                ShockwaveKind.FIRE_WAVE -> fireWaveArc
                ShockwaveKind.DARK_LIGHTNING -> lightningRing
                ShockwaveKind.IRON_LOTUS -> ironLotusRing
            }
            drawWithModel(mesh, modelMat)
        }

        // Active Lightning Reversal Projectiles
        for (lb in engine.lightningBolts) {
            if (!lb.active) continue
            val yawDeg = (Math3D.yawFromVector(lb.dirX, lb.dirZ) * 180f / PI).toFloat()
            Matrix.setIdentityM(modelMat, 0)
            Matrix.translateM(modelMat, 0, lb.pos.x, lb.pos.y, lb.pos.z)
            Matrix.rotateM(modelMat, 0, yawDeg, 0f, 1f, 0f)
            drawWithModel(lightningBoltMesh, modelMat)
        }

        // Player 1 Ronin
        val pMainWeapon = when (engine.equippedWeapon) {
            WeaponType.MORTAL_KATANA -> roninKatana
            WeaponType.TWIN_CRIMSON_BLADES -> roninTwinBlade
            WeaponType.ECLIPSE_ODACHI -> roninOdachi
        }
        val useGlbKatanaForPlayer = !isReflectionPass && glbKatana != null
        val pOffhand = if (engine.equippedWeapon.isDualWield) roninTwinBlade else null
        val playerBladeGlow = when {
            engine.playerAnim == CombatAnimState.SHINOBI_ART ||
                engine.playerAnim == CombatAnimState.CRIMSON_BLOSSOM_LEAP ||
                engine.playerAnim == CombatAnimState.LIGHTNING_REVERSAL_CAST ||
                engine.playerAnim == CombatAnimState.EXECUTING_DEATHBLOW -> 1.15f
            engine.ironLotusTimer > 0f -> 1.35f
            engine.equippedWeapon == WeaponType.ECLIPSE_ODACHI -> 0.55f
            else -> 0f
        }

        if (glbPlayer == null || isReflectionPass) {
            drawCharacter(
                pose = engine.playerPose,
                torso = roninTorso,
                head = roninHead,
                limb = roninArmorLimb,
                mainWeapon = if (useGlbKatanaForPlayer) null else pMainWeapon,
                offhandWeapon = pOffhand,
                bladeGlow = playerBladeGlow
            )
            if (clothGlReady && clothSim.gpuMesh != null) {
                GLES30.glDisable(GLES30.GL_CULL_FACE)
                drawWithModel(clothSim.gpuMesh, identityMat)
                GLES30.glEnable(GLES30.GL_CULL_FACE)
            }
        }

        // Ghostly Cyan-Mist Afterimages during Perfect Step-Dodge slow-motion
        if (!isReflectionPass) {
            var anyAfterimage = false
            for (img in engine.dodgeAfterimages) {
                if (!img.active) continue
                if (!anyAfterimage) {
                    anyAfterimage = true
                    GLES30.glEnable(GLES30.GL_BLEND)
                    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                    GLES30.glDepthMask(false)
                }
                val alpha = (img.life / max(img.maxLife, 0.01f)).coerceIn(0f, 1f) * 0.52f
                GLES30.glUniform1f(uAfterimageAlpha, alpha)
                drawCharacter(
                    pose = img.pose,
                    torso = roninTorso,
                    head = roninHead,
                    limb = roninArmorLimb,
                    mainWeapon = pMainWeapon,
                    offhandWeapon = null,
                    bladeGlow = 0f
                )
            }
            if (anyAfterimage) {
                GLES30.glUniform1f(uAfterimageAlpha, 0f)
                GLES30.glDepthMask(true)
                GLES30.glDisable(GLES30.GL_BLEND)
            }
        }

        // Player 2 (Remote Friend in Multiplayer)
        if (engine.multiplayerMode != MultiplayerMode.NONE) {
            val rArmor = engine.remoteArmorColor
            GLES30.glUniform3f(uArmorTint, rArmor.r, rArmor.g, rArmor.b)
            GLES30.glUniform3f(uScarfTint, rArmor.scarfR, rArmor.scarfG, rArmor.scarfB)

            val rMainWeapon = when (engine.remoteWeapon) {
                WeaponType.MORTAL_KATANA -> roninKatana
                WeaponType.TWIN_CRIMSON_BLADES -> roninTwinBlade
                WeaponType.ECLIPSE_ODACHI -> roninOdachi
            }
            val rOffhand = if (engine.remoteWeapon.isDualWield) roninTwinBlade else null
            val rGlow = if (engine.remoteInterpolator.ironLotusActive) 1.3f else 0.15f
            drawCharacter(
                pose = engine.remotePose,
                torso = roninTorso,
                head = roninHead,
                limb = roninArmorLimb,
                mainWeapon = if (useGlbKatanaForPlayer) null else rMainWeapon,
                offhandWeapon = rOffhand,
                bladeGlow = rGlow
            )
            if (clothGlReady && remoteClothSim.gpuMesh != null) {
                GLES30.glDisable(GLES30.GL_CULL_FACE)
                drawWithModel(remoteClothSim.gpuMesh, identityMat)
                GLES30.glEnable(GLES30.GL_CULL_FACE)
            }
        }

        // Chapter 1 Stages 1–9 Shadow Ninjas OR Stage 10 Corrupted Warlord / Legacy Story Boss
        if (engine.isForestWaveMode()) {
            if (glbNinja == null || isReflectionPass) {
                for (n in engine.stageNinjas) {
                    if (!n.alive && n.deathFadeTimer <= 0f) continue
                    val nGlow = if (n.anim == CombatAnimState.LIGHT_SLASH_1 || n.anim == CombatAnimState.LIGHT_SLASH_2) 0.55f else 0f
                    drawCharacter(
                        pose = n.pose,
                        torso = ninjaTorso,
                        head = ninjaHead,
                        limb = enemyArmorLimb,
                        mainWeapon = if (useGlbKatanaForPlayer) null else enemyKatana,
                        offhandWeapon = null,
                        bladeGlow = nGlow
                    )
                }
            }
        } else if (engine.multiplayerMode != MultiplayerMode.HONOR_DUEL_1V1) {
            val isWarlord = engine.isForestCampaign
            if (!isWarlord || glbBoss == null || isReflectionPass) {
                val enemyTorsoMesh = if (isWarlord) warlordTorso else enemyTorso
                val enemyHeadMesh = when {
                    isWarlord -> warlordHead
                    engine.enemyArchetype == EnemyArchetype.GENERAL_KUROSAWA -> enemyHeadNormal
                    engine.enemyArchetype == EnemyArchetype.KAZE_THE_TENGU -> enemyHeadTengu
                    else -> enemyHeadHorned
                }
                val mainWeapon = when {
                    isWarlord -> enemyOdachi
                    engine.enemyArchetype == EnemyArchetype.LADY_KAEDE -> enemyNaginata
                    engine.enemyArchetype == EnemyArchetype.LORD_AKUMA -> enemyOdachi
                    else -> enemyKatana
                }
                val offhand = when {
                    isWarlord -> null
                    engine.enemyArchetype.hasShield -> enemyShield
                    engine.enemyArchetype.hasDualBlades -> enemyDualBlade
                    else -> null
                }
                val enemyGlow = when {
                    engine.enemyPerilous -> 1.45f
                    (isWarlord || engine.enemyArchetype == EnemyArchetype.LORD_AKUMA) && engine.enemyPhase == 2 -> 0.85f
                    else -> 0f
                }
                drawCharacter(
                    pose = engine.enemyPose,
                    torso = enemyTorsoMesh,
                    head = enemyHeadMesh,
                    limb = enemyArmorLimb,
                    mainWeapon = mainWeapon,
                    offhandWeapon = offhand,
                    bladeGlow = enemyGlow
                )
            }
        }
    }

    /**
     * Renders discovered external `.glb` models from GitHub using `glbProgram`:
     * - `"Katana by Pichuliru - 15A7InejC7.glb"` attached to right-hand weapon socket
     * - `"sakura.glb"` swaying perimeter cherry-blossom trees
     * - Optional custom `"3D Asset Slots"` (`player.glb`, `ninja.glb`, `boss.glb`)
     */
    private fun renderGlbPropsAndCharacters(shadowsActive: Boolean) {
        if (glbProgram == 0) return
        val hasAnyGlb = glbKatana != null || glbSakura != null || glbPlayer != null || glbNinja != null || glbBoss != null
        if (!hasAnyGlb) return

        GLES30.glUseProgram(glbProgram)
        GLES30.glUniformMatrix4fv(uGlbViewProj, 1, false, viewProjMat, 0)
        GLES30.glUniformMatrix4fv(uGlbLightViewProj, 1, false, lightViewProjMat, 0)
        GLES30.glUniform1f(uGlbTime, engine.simTime)
        GLES30.glUniform3f(uGlbCameraPos, engine.cameraEye.x, engine.cameraEye.y, engine.cameraEye.z)
        GLES30.glUniform1f(uGlbShadowsEnabled, if (shadowsActive) 1f else 0f)
        GLES30.glUniform4fv(uGlbLanternPos, 4, lanternPosFlat, 0)
        GLES30.glUniform3fv(uGlbLanternCol, 4, lanternColFlat, 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_CUBE_MAP, envProbeTex)
        GLES30.glUniform1i(uGlbEnvProbe, 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, if (shadowsActive) shadowDepthTex else reflColorTex)
        GLES30.glUniform1i(uGlbShadowMap, 2)
        GLES30.glUniform1i(uGlbBaseTex, 3)

        // 1. Sakura trees from sakura.glb
        val sakura = glbSakura
        if (sakura != null && engine.currentChapter != 2) {
            GLES30.glUniform1f(uGlbWindSway, 1f)
            GLES30.glUniform1f(uGlbKatanaEmissive, 0f)
            for (ts in treeSpecs) {
                if (engine.currentChapter == 1 && ts[4] >= 0.5f) continue
                val targetHeight = 5.8f * ts[2]
                val s = sakura.autoHeightScale * targetHeight
                Matrix.setIdentityM(modelMat, 0)
                Matrix.translateM(modelMat, 0, ts[0], 0f, ts[1])
                Matrix.rotateM(modelMat, 0, ts[3] * 57.3f, 0f, 1f, 0f)
                Matrix.scaleM(modelMat, 0, s, s, s)
                Matrix.translateM(modelMat, 0, -sakura.centerOffsetX, -sakura.baseOffsetY, -sakura.centerOffsetZ)
                drawGlbModel(sakura, modelMat)
            }
        }

        // 2. Custom Character Slot GLBs (only if user selected or repo provides them)
        GLES30.glUniform1f(uGlbWindSway, 0f)
        GLES30.glUniform1f(uGlbKatanaEmissive, 0f)

        glbPlayer?.let { pModel ->
            drawGlbCharacterAt(pModel, engine.playerPos, engine.playerYaw, targetHeight = 1.84f)
        }

        if (engine.isForestWaveMode()) {
            glbNinja?.let { nModel ->
                for (n in engine.stageNinjas) {
                    if (!n.alive && n.deathFadeTimer <= 0f) continue
                    drawGlbCharacterAt(nModel, n.pos, n.yaw, targetHeight = 1.76f)
                }
            }
        } else if (engine.isForestCampaign && engine.multiplayerMode == MultiplayerMode.NONE) {
            glbBoss?.let { bModel ->
                drawGlbCharacterAt(bModel, engine.enemyPos, engine.enemyYaw, targetHeight = 2.65f)
            }
        }

        // 3. Katana by Pichuliru - 15A7InejC7.glb attached cleanly to weapon grip socket
        val katana = glbKatana
        if (katana != null) {
            val playerGlow = when {
                engine.playerAnim == CombatAnimState.SHINOBI_ART ||
                    engine.playerAnim == CombatAnimState.CRIMSON_BLOSSOM_LEAP ||
                    engine.playerAnim == CombatAnimState.LIGHTNING_REVERSAL_CAST ||
                    engine.playerAnim == CombatAnimState.EXECUTING_DEATHBLOW -> 1.15f
                engine.ironLotusTimer > 0f -> 1.35f
                else -> 0f
            }
            drawGlbKatanaInSocket(katana, engine.playerPose.katanaMat, engine.equippedWeapon.bladeLength, playerGlow)

            if (engine.multiplayerMode != MultiplayerMode.NONE) {
                drawGlbKatanaInSocket(katana, engine.remotePose.katanaMat, engine.remoteWeapon.bladeLength, 0.2f)
            }

            if (engine.isForestWaveMode()) {
                for (n in engine.stageNinjas) {
                    if (!n.alive) continue
                    val nGlow = if (n.anim == CombatAnimState.LIGHT_SLASH_1 || n.anim == CombatAnimState.LIGHT_SLASH_2) 0.55f else 0f
                    drawGlbKatanaInSocket(katana, n.pose.katanaMat, 1.18f, nGlow)
                }
            }
        }
    }

    private fun drawGlbCharacterAt(model: GlbGpuModel, pos: Vec3, yawRad: Float, targetHeight: Float) {
        val s = model.autoHeightScale * targetHeight
        Matrix.setIdentityM(modelMat, 0)
        Matrix.translateM(modelMat, 0, pos.x, pos.y, pos.z)
        Matrix.rotateM(modelMat, 0, (yawRad * 180f / PI).toFloat(), 0f, 1f, 0f)
        Matrix.scaleM(modelMat, 0, s, s, s)
        Matrix.translateM(modelMat, 0, -model.centerOffsetX, -model.baseOffsetY, -model.centerOffsetZ)
        drawGlbModel(model, modelMat)
    }

    private fun drawGlbKatanaInSocket(
        katana: GlbGpuModel,
        socketMat: FloatArray,
        desiredLength: Float,
        emissiveGlow: Float
    ) {
        val p = katana.parsed
        val dx = p.boundsMax.x - p.boundsMin.x
        val dy = p.boundsMax.y - p.boundsMin.y
        val dz = p.boundsMax.z - p.boundsMin.z
        val s = katana.autoHeightScale * desiredLength

        Matrix.setIdentityM(glbWorkMat, 0)
        // Auto-align longest bounding axis along +Y weapon blade axis
        when {
            dx >= dy && dx >= dz -> Matrix.rotateM(glbWorkMat, 0, 90f, 0f, 0f, 1f)
            dz >= dy && dz > dx -> Matrix.rotateM(glbWorkMat, 0, -90f, 1f, 0f, 0f)
        }
        Matrix.scaleM(glbWorkMat, 0, s, s, s)
        Matrix.translateM(glbWorkMat, 0, -katana.centerOffsetX, -katana.baseOffsetY - 0.14f / katana.autoHeightScale, -katana.centerOffsetZ)
        Matrix.multiplyMM(modelMat, 0, socketMat, 0, glbWorkMat, 0)

        GLES30.glUniform1f(uGlbKatanaEmissive, emissiveGlow)
        drawGlbModel(katana, modelMat)
        GLES30.glUniform1f(uGlbKatanaEmissive, 0f)
    }

    private fun drawGlbModel(model: GlbGpuModel, m: FloatArray) {
        GLES30.glUniformMatrix4fv(uGlbModel, 1, false, m, 0)
        normalMat[0] = m[0]; normalMat[1] = m[1]; normalMat[2] = m[2]
        normalMat[3] = m[4]; normalMat[4] = m[5]; normalMat[5] = m[6]
        normalMat[6] = m[8]; normalMat[7] = m[9]; normalMat[8] = m[10]
        GLES30.glUniformMatrix3fv(uGlbNormalMat, 1, false, normalMat, 0)
        model.draw(uGlbHasBaseTex)
    }

    private fun renderInstancedGrass(instanceCount: Int) {
        val field = grassField ?: return
        if (grassProgram == 0 || instanceCount <= 0) return

        GLES30.glUseProgram(grassProgram)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glUniformMatrix4fv(uGrassVP, 1, false, viewProjMat, 0)
        GLES30.glUniform1f(uGrassTime, engine.simTime)
        GLES30.glUniform3fv(uGrassCharPos, 3, charPosFlat, 0)
        GLES30.glUniform3f(uGrassCamPos, engine.cameraEye.x, engine.cameraEye.y, engine.cameraEye.z)
        field.draw(instanceCount)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun drawCharacter(
        pose: CharacterPose,
        torso: GpuMesh?,
        head: GpuMesh?,
        limb: GpuMesh?,
        mainWeapon: GpuMesh?,
        offhandWeapon: GpuMesh?,
        bladeGlow: Float
    ) {
        GLES30.glUniform1f(uKatanaEmissive, 0f)
        drawWithModel(torso, pose.torsoMat)
        drawWithModel(head, pose.headMat)
        drawWithModel(limb, pose.leftUpperArmMat)
        drawWithModel(limb, pose.leftForearmMat)
        drawWithModel(limb, pose.rightUpperArmMat)
        drawWithModel(limb, pose.rightForearmMat)
        drawWithModel(limb, pose.leftThighMat)
        drawWithModel(limb, pose.leftShinMat)
        drawWithModel(limb, pose.rightThighMat)
        drawWithModel(limb, pose.rightShinMat)

        GLES30.glUniform1f(uKatanaEmissive, bladeGlow)
        drawWithModel(mainWeapon, pose.katanaMat)
        if (offhandWeapon != null) {
            drawWithModel(offhandWeapon, pose.leftWeaponMat)
        }
        GLES30.glUniform1f(uKatanaEmissive, 0f)
    }

    private fun drawWithModel(mesh: GpuMesh?, m: FloatArray) {
        mesh ?: return
        GLES30.glUniformMatrix4fv(uModel, 1, false, m, 0)
        normalMat[0] = m[0]; normalMat[1] = m[1]; normalMat[2] = m[2]
        normalMat[3] = m[4]; normalMat[4] = m[5]; normalMat[5] = m[6]
        normalMat[6] = m[8]; normalMat[7] = m[9]; normalMat[8] = m[10]
        GLES30.glUniformMatrix3fv(uNormalMat, 1, false, normalMat, 0)
        mesh.draw()
    }

    private fun renderVolumetricMoonBeams() {
        if (beamProgram == 0 || moonBeam == null) return
        GLES30.glUseProgram(beamProgram)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        GLES30.glUniformMatrix4fv(uBeamVP, 1, false, viewProjMat, 0)
        GLES30.glUniform3f(uBeamCam, engine.cameraEye.x, engine.cameraEye.y, engine.cameraEye.z)
        GLES30.glUniform1f(uBeamTime, engine.simTime)

        val beamPositions = arrayOf(
            floatArrayOf(0f, 0f, 0f),
            floatArrayOf(-5.5f, 0f, -6.0f),
            floatArrayOf(5.8f, 0f, -5.2f)
        )
        for (bp in beamPositions) {
            Matrix.setIdentityM(modelMat, 0)
            Matrix.translateM(modelMat, 0, bp[0], bp[1], bp[2])
            Matrix.rotateM(modelMat, 0, -24f, 0f, 0f, 1f)
            Matrix.rotateM(modelMat, 0, 18f, 1f, 0f, 0f)
            GLES30.glUniformMatrix4fv(uBeamModel, 1, false, modelMat, 0)
            moonBeam?.draw()
        }

        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun renderBladeTrails() {
        if (trailProgram == 0 || deferredInitStep < 5) return
        GLES30.glUseProgram(trailProgram)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        GLES30.glUniformMatrix4fv(uTrailVP, 1, false, viewProjMat, 0)
        playerTrail.draw()
        if (engine.multiplayerMode != MultiplayerMode.NONE) remoteTrail.draw()
        if (engine.multiplayerMode != MultiplayerMode.HONOR_DUEL_1V1) enemyTrail.draw()

        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun renderPooledParticles() {
        if (particleProgram == 0 || deferredInitStep < 5) return
        GLES30.glUseProgram(particleProgram)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glDepthMask(false)

        GLES30.glUniformMatrix4fv(uParticleVP, 1, false, viewProjMat, 0)
        GLES30.glUniform1f(uParticleScreenScale, viewH / 720f * 4.5f)
        particlePool.draw()

        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun updateScreenLockProjection() {
        val chest = when {
            engine.multiplayerMode == MultiplayerMode.HONOR_DUEL_1V1 -> engine.remotePose.chestWorldPos
            engine.isForestWaveMode() -> {
                engine.stageNinjas.getOrNull(engine.lockedNinjaIndex)?.takeIf { it.alive }?.pose?.chestWorldPos
                    ?: engine.enemyPose.chestWorldPos
            }
            else -> engine.enemyPose.chestWorldPos
        }
        val worldPt = floatArrayOf(chest.x, chest.y + 0.12f, chest.z, 1f)
        val clipPt = FloatArray(4)
        Matrix.multiplyMV(clipPt, 0, viewProjMat, 0, worldPt, 0)
        if (clipPt[3] > 0.2f) {
            val ndcX = clipPt[0] / clipPt[3]
            val ndcY = clipPt[1] / clipPt[3]
            engine.lockScreenX = (ndcX * 0.5f + 0.5f).coerceIn(0.08f, 0.92f)
            engine.lockScreenY = (1f - (ndcY * 0.5f + 0.5f)).coerceIn(0.12f, 0.85f)
            engine.lockOnVisible = ndcX in -1.1f..1.1f && ndcY in -1.1f..1.1f
        } else {
            engine.lockOnVisible = false
        }
    }

    fun release() {
        grassField?.release()
        for (model in glbGpuCache.values) {
            model.release()
        }
        glbGpuCache.clear()
        clothSim.release()
        remoteClothSim.release()
        particlePool.release()
        playerTrail.release()
        enemyTrail.release()
        remoteTrail.release()
    }
}
