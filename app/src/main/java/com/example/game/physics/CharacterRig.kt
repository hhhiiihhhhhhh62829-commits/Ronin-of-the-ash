package com.example.game.physics

import com.example.game.assets.GlbAnimationClip
import com.example.game.assets.GlbLoader
import com.example.game.math.Math3D
import com.example.game.math.Vec3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

enum class CombatAnimState {
    IDLE,
    RUN,
    SPRINT,
    LOCK_STRAFE,
    JUMP_FLIP,
    LIGHT_SLASH_1,
    LIGHT_SLASH_2,
    LIGHT_SLASH_3,
    LIGHT_SLASH_4,
    HEAVY_THRUST,
    DEFLECT_GUARD,
    STEP_DODGE,
    SHINOBI_ART,
    CRIMSON_BLOSSOM_LEAP,
    LIGHTNING_REVERSAL_CAST,
    IRON_LOTUS_STANCE,
    PERILOUS_WINDUP,
    PERILOUS_STRIKE,
    OVERHEAD_CLEAVE,
    SHIELD_BASH,
    AERIAL_DIVE,
    FIRE_WAVE_SWEEP,
    DARK_LIGHTNING_SLAM,
    STAGGERED,
    EXECUTING_DEATHBLOW,
    DOWNED,
    DEAD
}

/**
 * Named joint/bone node table for procedural characters and `.glb` animation clip retargeting.
 */
object RigBoneNames {
    const val PELVIS = "pelvis"
    const val SPINE = "spine"
    const val CHEST = "chest"
    const val HEAD = "head"
    const val LEFT_SHOULDER = "leftshoulder"
    const val LEFT_ELBOW = "leftelbow"
    const val LEFT_HAND = "lefthand"
    const val RIGHT_SHOULDER = "rightshoulder"
    const val RIGHT_ELBOW = "rightelbow"
    const val RIGHT_HAND = "righthand"
    const val LEFT_HIP = "lefthip"
    const val LEFT_KNEE = "leftknee"
    const val LEFT_FOOT = "leftfoot"
    const val RIGHT_HIP = "righthip"
    const val RIGHT_KNEE = "rightknee"
    const val RIGHT_FOOT = "rightfoot"
    const val WEAPON_GRIP = "weapongrip"
}

/**
 * Ghostly silhouette snapshot emitted during Perfect Step-Dodge time-dilation.
 */
data class DodgeAfterimage(
    var active: Boolean = false,
    var life: Float = 0f,
    var maxLife: Float = 0.55f,
    val pos: Vec3 = Vec3(),
    var yaw: Float = 0f,
    var anim: CombatAnimState = CombatAnimState.STEP_DODGE,
    var animProgress: Float = 0.4f,
    val pose: CharacterPose = CharacterPose()
)

/**
 * Full articulated skeletal pose with named bone nodes, 2-bone analytical Inverse Kinematics for legs/arms,
 * dynamic sword choreography, and optional `.glb` bone animation track blending.
 */
class CharacterPose {
    val torsoMat = FloatArray(16)
    val headMat = FloatArray(16)
    val leftUpperArmMat = FloatArray(16)
    val leftForearmMat = FloatArray(16)
    val rightUpperArmMat = FloatArray(16)
    val rightForearmMat = FloatArray(16)
    val leftThighMat = FloatArray(16)
    val leftShinMat = FloatArray(16)
    val rightThighMat = FloatArray(16)
    val rightShinMat = FloatArray(16)
    val katanaMat = FloatArray(16)
    val leftWeaponMat = FloatArray(16)

    // Named joint world positions for rig inspection, GLB binding & VFX sockets
    val jointPositions: MutableMap<String, Vec3> = LinkedHashMap<String, Vec3>().apply {
        put(RigBoneNames.PELVIS, Vec3())
        put(RigBoneNames.SPINE, Vec3())
        put(RigBoneNames.CHEST, Vec3())
        put(RigBoneNames.HEAD, Vec3())
        put(RigBoneNames.LEFT_SHOULDER, Vec3())
        put(RigBoneNames.LEFT_ELBOW, Vec3())
        put(RigBoneNames.LEFT_HAND, Vec3())
        put(RigBoneNames.RIGHT_SHOULDER, Vec3())
        put(RigBoneNames.RIGHT_ELBOW, Vec3())
        put(RigBoneNames.RIGHT_HAND, Vec3())
        put(RigBoneNames.LEFT_HIP, Vec3())
        put(RigBoneNames.LEFT_KNEE, Vec3())
        put(RigBoneNames.LEFT_FOOT, Vec3())
        put(RigBoneNames.RIGHT_HIP, Vec3())
        put(RigBoneNames.RIGHT_KNEE, Vec3())
        put(RigBoneNames.RIGHT_FOOT, Vec3())
        put(RigBoneNames.WEAPON_GRIP, Vec3())
    }

    val collarCenter = Vec3()
    val torsoCenter = Vec3()
    val pelvisCenter = Vec3()
    val katanaBase = Vec3()
    val katanaTip = Vec3()
    val leftKatanaBase = Vec3()
    val leftKatanaTip = Vec3()
    val chestWorldPos = Vec3()

    private val fwd = Vec3()
    private val right = Vec3()
    private val lHip = Vec3()
    private val rHip = Vec3()
    private val lFootTarget = Vec3()
    private val rFootTarget = Vec3()
    private val lKnee = Vec3()
    private val rKnee = Vec3()
    private val lAnkle = Vec3()
    private val rAnkle = Vec3()
    private val kneePole = Vec3()

    private val lShoulder = Vec3()
    private val rShoulder = Vec3()
    private val lElbow = Vec3()
    private val rElbow = Vec3()
    private val lWrist = Vec3()
    private val rWrist = Vec3()

    fun solve(
        worldPos: Vec3,
        yaw: Float,
        vel: Vec3,
        animState: CombatAnimState,
        stateProgress: Float,
        time: Float,
        walkPhase: Float,
        bladeLength: Float = 1.18f,
        scale: Float = 1f,
        isDualWield: Boolean = false,
        glbAnimClip: GlbAnimationClip? = null
    ) {
        val sinY = sin(yaw)
        val cosY = cos(yaw)
        fwd.set(sinY, 0f, cosY)
        right.set(cosY, 0f, -sinY)

        val speed = kotlin.math.sqrt(vel.x * vel.x + vel.z * vel.z)
        val moveAmt = (speed / 6.5f).coerceIn(0f, 1f)

        var pelvisY = 0.88f * scale
        var torsoPitch = 0.08f
        var torsoYawOffset = 0f
        var torsoRoll = 0f

        when (animState) {
            CombatAnimState.IDLE -> {
                pelvisY += sin(time * 2.4f) * 0.018f
                torsoPitch = 0.10f + sin(time * 2.4f) * 0.02f
                torsoYawOffset = -0.25f
            }
            CombatAnimState.RUN, CombatAnimState.SPRINT -> {
                val bob = kotlin.math.abs(sin(walkPhase)) * 0.055f * moveAmt
                pelvisY = (0.85f + bob) * scale
                torsoPitch = if (animState == CombatAnimState.SPRINT) 0.34f else 0.18f * moveAmt
            }
            CombatAnimState.LOCK_STRAFE -> {
                pelvisY = (0.82f + kotlin.math.abs(sin(walkPhase)) * 0.035f) * scale
                torsoPitch = 0.18f
                torsoYawOffset = -0.32f
            }
            CombatAnimState.JUMP_FLIP -> {
                val flip = stateProgress * (2.0 * PI).toFloat()
                torsoPitch = flip
                pelvisY = 0.80f * scale
            }
            CombatAnimState.STEP_DODGE -> {
                pelvisY = 0.72f * scale
                torsoPitch = 0.38f
                torsoRoll = sin(stateProgress * PI.toFloat()) * 0.28f
            }
            CombatAnimState.DEFLECT_GUARD -> {
                pelvisY = 0.80f * scale
                torsoPitch = 0.16f
                torsoYawOffset = -0.22f
            }
            CombatAnimState.LIGHT_SLASH_1 -> {
                val swing = Math3D.smoothStep(0.12f, 0.72f, stateProgress)
                torsoYawOffset = Math3D.lerp(-0.65f, 0.85f, swing)
                torsoPitch = 0.24f
                pelvisY = 0.81f * scale
            }
            CombatAnimState.LIGHT_SLASH_2 -> {
                val swing = Math3D.smoothStep(0.10f, 0.75f, stateProgress)
                torsoYawOffset = Math3D.lerp(0.75f, -0.75f, swing)
                torsoPitch = 0.22f
                pelvisY = 0.82f * scale
            }
            CombatAnimState.LIGHT_SLASH_3 -> {
                val spin = Math3D.smoothStep(0.08f, 0.82f, stateProgress)
                torsoYawOffset = spin * (2.0 * PI).toFloat()
                torsoPitch = 0.28f
                pelvisY = 0.78f * scale
            }
            CombatAnimState.LIGHT_SLASH_4 -> {
                val snap = Math3D.smoothStep(0.06f, 0.84f, stateProgress)
                torsoYawOffset = Math3D.lerp(-1.1f, 1.35f, snap)
                torsoPitch = 0.32f
                pelvisY = 0.76f * scale
            }
            CombatAnimState.HEAVY_THRUST -> {
                val lunge = Math3D.smoothStep(0.25f, 0.65f, stateProgress)
                torsoYawOffset = Math3D.lerp(-0.5f, 0.45f, lunge)
                torsoPitch = Math3D.lerp(-0.08f, 0.48f, lunge)
                pelvisY = (0.86f - 0.16f * lunge) * scale
            }
            CombatAnimState.SHINOBI_ART, CombatAnimState.CRIMSON_BLOSSOM_LEAP -> {
                val spin = Math3D.smoothStep(0.05f, 0.88f, stateProgress)
                torsoYawOffset = spin * (4.0 * PI).toFloat()
                torsoPitch = 0.34f
                pelvisY = (0.86f + sin(stateProgress * PI.toFloat()) * 0.38f) * scale
            }
            CombatAnimState.LIGHTNING_REVERSAL_CAST -> {
                val release = Math3D.smoothStep(0.45f, 0.82f, stateProgress)
                torsoPitch = Math3D.lerp(-0.28f, 0.42f, release)
                torsoYawOffset = Math3D.lerp(-0.55f, 0.45f, release)
                pelvisY = (0.88f + sin(stateProgress * PI.toFloat()) * 0.22f) * scale
            }
            CombatAnimState.IRON_LOTUS_STANCE -> {
                torsoPitch = 0.08f
                torsoYawOffset = sin(time * 8f) * 0.12f
                pelvisY = 0.76f * scale
            }
            CombatAnimState.PERILOUS_WINDUP -> {
                torsoPitch = -0.14f
                torsoYawOffset = -0.72f
                pelvisY = 0.78f * scale
            }
            CombatAnimState.PERILOUS_STRIKE -> {
                val lunge = Math3D.smoothStep(0.0f, 0.55f, stateProgress)
                torsoPitch = 0.48f
                torsoYawOffset = Math3D.lerp(-0.72f, 0.65f, lunge)
                pelvisY = 0.72f * scale
            }
            CombatAnimState.OVERHEAD_CLEAVE, CombatAnimState.DARK_LIGHTNING_SLAM -> {
                val slam = Math3D.smoothStep(0.45f, 0.78f, stateProgress)
                torsoPitch = Math3D.lerp(-0.35f, 0.52f, slam)
                pelvisY = Math3D.lerp(0.92f, 0.68f, slam) * scale
            }
            CombatAnimState.SHIELD_BASH -> {
                val bash = Math3D.smoothStep(0.25f, 0.65f, stateProgress)
                torsoPitch = 0.34f
                torsoYawOffset = Math3D.lerp(0.55f, -0.65f, bash)
                pelvisY = 0.76f * scale
            }
            CombatAnimState.AERIAL_DIVE -> {
                torsoPitch = 0.65f
                pelvisY = 0.74f * scale
            }
            CombatAnimState.FIRE_WAVE_SWEEP -> {
                val swing = Math3D.smoothStep(0.18f, 0.78f, stateProgress)
                torsoYawOffset = Math3D.lerp(-1.15f, 1.25f, swing)
                torsoPitch = 0.28f
                pelvisY = 0.76f * scale
            }
            CombatAnimState.STAGGERED -> {
                torsoPitch = -0.32f * sin(stateProgress * PI.toFloat())
                torsoRoll = 0.18f * sin(stateProgress * 12f)
                pelvisY = 0.78f * scale
            }
            CombatAnimState.EXECUTING_DEATHBLOW -> {
                val dash = Math3D.smoothStep(0.10f, 0.65f, stateProgress)
                torsoPitch = 0.58f * dash
                torsoYawOffset = Math3D.lerp(-0.45f, 0.85f, dash)
                pelvisY = (0.86f - 0.22f * dash) * scale
            }
            CombatAnimState.DOWNED -> {
                torsoPitch = 0.62f
                pelvisY = 0.44f * scale
            }
            CombatAnimState.DEAD -> {
                torsoPitch = 1.48f
                pelvisY = 0.18f * scale
            }
        }

        // Bind & blend GitHub .glb animation clip rotations when matching bone names exist
        if (glbAnimClip != null) {
            val spineRot = GlbLoader.sampleTrackEuler(glbAnimClip, RigBoneNames.SPINE, stateProgress)
                ?: GlbLoader.sampleTrackEuler(glbAnimClip, RigBoneNames.CHEST, stateProgress)
            if (spineRot != null) {
                torsoPitch = Math3D.lerp(torsoPitch, spineRot.pitch.coerceIn(-0.9f, 0.9f), 0.45f)
                torsoYawOffset = Math3D.lerp(torsoYawOffset, spineRot.yaw.coerceIn(-1.4f, 1.4f), 0.45f)
                torsoRoll = Math3D.lerp(torsoRoll, spineRot.roll.coerceIn(-0.6f, 0.6f), 0.35f)
            }
        }

        val totalYaw = yaw + torsoYawOffset
        val bodySin = sin(totalYaw)
        val bodyCos = cos(totalYaw)
        val bodyFwdX = bodySin; val bodyFwdZ = bodyCos
        val bodyRightX = bodyCos; val bodyRightZ = -bodySin

        pelvisCenter.set(worldPos.x, worldPos.y + pelvisY, worldPos.z)
        Math3D.buildBasisMatrix(pelvisCenter, totalYaw, torsoPitch, torsoRoll, scale, torsoMat)

        val torsoUpX = bodySin * sin(torsoPitch)
        val torsoUpY = cos(torsoPitch)
        val torsoUpZ = bodyCos * sin(torsoPitch)

        torsoCenter.set(
            pelvisCenter.x + torsoUpX * 0.34f * scale,
            pelvisCenter.y + torsoUpY * 0.34f * scale,
            pelvisCenter.z + torsoUpZ * 0.34f * scale
        )
        chestWorldPos.set(torsoCenter)

        collarCenter.set(
            pelvisCenter.x + torsoUpX * 0.56f * scale,
            pelvisCenter.y + torsoUpY * 0.56f * scale,
            pelvisCenter.z + torsoUpZ * 0.56f * scale
        )

        Math3D.buildBasisMatrix(collarCenter, totalYaw, torsoPitch * 0.55f, torsoRoll * 0.4f, scale, headMat)

        // --- 2-Bone Analytical Leg Inverse Kinematics ---
        lHip.set(pelvisCenter.x - right.x * 0.12f * scale, pelvisCenter.y - 0.04f * scale, pelvisCenter.z - right.z * 0.12f * scale)
        rHip.set(pelvisCenter.x + right.x * 0.12f * scale, pelvisCenter.y - 0.04f * scale, pelvisCenter.z + right.z * 0.12f * scale)

        val groundY = 0.04f
        if (animState == CombatAnimState.JUMP_FLIP || animState == CombatAnimState.CRIMSON_BLOSSOM_LEAP || worldPos.y > 0.15f) {
            lFootTarget.set(lHip.x + fwd.x * 0.18f - right.x * 0.04f, pelvisCenter.y - 0.42f, lHip.z + fwd.z * 0.18f - right.z * 0.04f)
            rFootTarget.set(rHip.x + fwd.x * 0.10f + right.x * 0.04f, pelvisCenter.y - 0.46f, rHip.z + fwd.z * 0.10f + right.z * 0.04f)
        } else if (animState == CombatAnimState.DOWNED) {
            lFootTarget.set(worldPos.x - right.x * 0.16f - fwd.x * 0.35f, groundY, worldPos.z - right.z * 0.16f - fwd.z * 0.35f)
            rFootTarget.set(worldPos.x + right.x * 0.16f + fwd.x * 0.18f, groundY, worldPos.z + right.z * 0.16f + fwd.z * 0.18f)
        } else if (animState == CombatAnimState.DEAD) {
            lFootTarget.set(worldPos.x - right.x * 0.15f - fwd.x * 0.65f, groundY, worldPos.z - right.z * 0.15f - fwd.z * 0.65f)
            rFootTarget.set(worldPos.x + right.x * 0.15f - fwd.x * 0.60f, groundY, worldPos.z + right.z * 0.15f - fwd.z * 0.60f)
        } else {
            val strideLen = (0.44f * moveAmt + if (animState == CombatAnimState.HEAVY_THRUST) 0.42f else 0f) * scale
            val lSin = sin(walkPhase)
            val rSin = sin(walkPhase + PI.toFloat())
            val lLift = max(0f, cos(walkPhase)) * 0.22f * moveAmt * scale
            val rLift = max(0f, cos(walkPhase + PI.toFloat())) * 0.22f * moveAmt * scale

            val stanceFwd = if (moveAmt < 0.15f) 0.20f else 0f
            val stanceBack = if (moveAmt < 0.15f) -0.22f else 0f

            lFootTarget.set(
                worldPos.x - right.x * 0.15f * scale + fwd.x * (stanceFwd + lSin * strideLen),
                groundY + lLift,
                worldPos.z - right.z * 0.15f * scale + fwd.z * (stanceFwd + lSin * strideLen)
            )
            rFootTarget.set(
                worldPos.x + right.x * 0.15f * scale + fwd.x * (stanceBack + rSin * strideLen),
                groundY + rLift,
                worldPos.z + right.z * 0.15f * scale + fwd.z * (stanceBack + rSin * strideLen)
            )
        }

        kneePole.set(fwd.x, 0.15f, fwd.z).normalize()
        val thighLen = 0.46f * scale
        val shinLen = 0.46f * scale
        Math3D.solveTwoBoneIK(lHip, lFootTarget, thighLen, shinLen, kneePole, lKnee, lAnkle)
        Math3D.solveTwoBoneIK(rHip, rFootTarget, thighLen, shinLen, kneePole, rKnee, rAnkle)

        Math3D.buildLimbMatrix(lHip, lKnee, fwd, 0.088f * scale, leftThighMat)
        Math3D.buildLimbMatrix(lKnee, lAnkle, fwd, 0.068f * scale, leftShinMat)
        Math3D.buildLimbMatrix(rHip, rKnee, fwd, 0.088f * scale, rightThighMat)
        Math3D.buildLimbMatrix(rKnee, rAnkle, fwd, 0.068f * scale, rightShinMat)

        // --- Upper-body Arms & Katana Pose Solver ---
        lShoulder.set(
            collarCenter.x - bodyRightX * 0.23f * scale,
            collarCenter.y - 0.04f * scale,
            collarCenter.z - bodyRightZ * 0.23f * scale
        )
        rShoulder.set(
            collarCenter.x + bodyRightX * 0.23f * scale,
            collarCenter.y - 0.04f * scale,
            collarCenter.z + bodyRightZ * 0.23f * scale
        )

        var handFwd = 0.40f
        var handUp = -0.14f
        var handRight = 0.06f
        var bladePitch = 0.95f
        var bladeRoll = -0.25f

        when (animState) {
            CombatAnimState.IDLE, CombatAnimState.LOCK_STRAFE -> {
                handFwd = 0.36f
                handUp = -0.12f + sin(time * 2.4f) * 0.02f
                handRight = 0.08f
                bladePitch = 0.88f
                bladeRoll = -0.28f
            }
            CombatAnimState.RUN, CombatAnimState.SPRINT -> {
                handFwd = 0.18f
                handUp = -0.26f
                handRight = 0.28f
                bladePitch = 2.05f
                bladeRoll = -0.45f
            }
            CombatAnimState.DEFLECT_GUARD -> {
                handFwd = 0.42f
                handUp = 0.12f
                handRight = -0.02f
                bladePitch = 0.42f
                bladeRoll = 1.15f
            }
            CombatAnimState.LIGHT_SLASH_1 -> {
                val p = Math3D.smoothStep(0.05f, 0.78f, stateProgress)
                handFwd = 0.46f
                handUp = Math3D.lerp(0.24f, -0.34f, p)
                handRight = Math3D.lerp(0.38f, -0.36f, p)
                bladePitch = Math3D.lerp(0.35f, 1.95f, p)
                bladeRoll = Math3D.lerp(0.6f, -1.1f, p)
            }
            CombatAnimState.LIGHT_SLASH_2 -> {
                val p = Math3D.smoothStep(0.05f, 0.78f, stateProgress)
                handFwd = 0.48f
                handUp = Math3D.lerp(-0.30f, 0.26f, p)
                handRight = Math3D.lerp(-0.36f, 0.36f, p)
                bladePitch = Math3D.lerp(1.85f, 0.48f, p)
                bladeRoll = Math3D.lerp(-1.05f, 0.85f, p)
            }
            CombatAnimState.LIGHT_SLASH_3, CombatAnimState.SHINOBI_ART, CombatAnimState.CRIMSON_BLOSSOM_LEAP -> {
                handFwd = 0.50f
                handUp = 0.0f
                handRight = 0.12f
                bladePitch = 1.52f
                bladeRoll = 1.38f
            }
            CombatAnimState.LIGHT_SLASH_4 -> {
                val p = Math3D.smoothStep(0.05f, 0.78f, stateProgress)
                handFwd = 0.54f
                handUp = Math3D.lerp(0.32f, -0.32f, p)
                handRight = Math3D.lerp(-0.35f, 0.40f, p)
                bladePitch = Math3D.lerp(0.45f, 2.05f, p)
                bladeRoll = Math3D.lerp(-1.2f, 1.35f, p)
            }
            CombatAnimState.LIGHTNING_REVERSAL_CAST -> {
                val p = Math3D.smoothStep(0.42f, 0.82f, stateProgress)
                handFwd = Math3D.lerp(0.18f, 0.66f, p)
                handUp = Math3D.lerp(0.42f, 0.06f, p)
                handRight = Math3D.lerp(0.28f, 0.04f, p)
                bladePitch = Math3D.lerp(-0.35f, 1.54f, p)
                bladeRoll = 0.15f
            }
            CombatAnimState.IRON_LOTUS_STANCE -> {
                handFwd = 0.44f
                handUp = 0.14f
                handRight = 0.04f
                bladePitch = 0.36f
                bladeRoll = 1.18f + sin(time * 16f) * 0.18f
            }
            CombatAnimState.HEAVY_THRUST, CombatAnimState.PERILOUS_STRIKE, CombatAnimState.EXECUTING_DEATHBLOW -> {
                val p = Math3D.smoothStep(0.18f, 0.58f, stateProgress)
                handFwd = Math3D.lerp(0.14f, 0.68f, p)
                handUp = -0.06f
                handRight = 0.04f
                bladePitch = 1.56f
                bladeRoll = 0.0f
            }
            CombatAnimState.PERILOUS_WINDUP -> {
                handFwd = 0.08f
                handUp = 0.25f
                handRight = 0.42f
                bladePitch = 0.25f
                bladeRoll = 0.4f
            }
            CombatAnimState.OVERHEAD_CLEAVE, CombatAnimState.DARK_LIGHTNING_SLAM -> {
                val slam = Math3D.smoothStep(0.45f, 0.78f, stateProgress)
                handFwd = Math3D.lerp(0.12f, 0.56f, slam)
                handUp = Math3D.lerp(0.55f, -0.42f, slam)
                handRight = 0.05f
                bladePitch = Math3D.lerp(-0.35f, 2.25f, slam)
                bladeRoll = 0f
            }
            CombatAnimState.SHIELD_BASH -> {
                handFwd = 0.12f
                handUp = -0.18f
                handRight = 0.34f
                bladePitch = 1.6f
                bladeRoll = -0.4f
            }
            CombatAnimState.AERIAL_DIVE -> {
                handFwd = 0.48f
                handUp = -0.25f
                handRight = 0.24f
                bladePitch = 2.05f
                bladeRoll = -0.7f
            }
            CombatAnimState.FIRE_WAVE_SWEEP -> {
                val p = Math3D.smoothStep(0.15f, 0.78f, stateProgress)
                handFwd = 0.52f
                handUp = -0.16f
                handRight = Math3D.lerp(-0.42f, 0.44f, p)
                bladePitch = 1.54f
                bladeRoll = 1.38f
            }
            CombatAnimState.STEP_DODGE -> {
                handFwd = 0.24f
                handUp = -0.22f
                handRight = 0.24f
                bladePitch = 1.85f
                bladeRoll = -0.55f
            }
            CombatAnimState.JUMP_FLIP -> {
                handFwd = 0.26f
                handUp = -0.10f
                handRight = 0.26f
                bladePitch = 1.75f
                bladeRoll = -0.6f
            }
            CombatAnimState.STAGGERED, CombatAnimState.DOWNED -> {
                handFwd = 0.20f
                handUp = -0.32f
                handRight = 0.34f
                bladePitch = 2.15f
                bladeRoll = 0.5f
            }
            CombatAnimState.DEAD -> {
                handFwd = 0.32f
                handUp = -0.45f
                handRight = 0.32f
                bladePitch = 1.7f
                bladeRoll = 0.8f
            }
        }

        // Apply GLB RightHand/RightArm bone animation offsets when matching bone names exist
        if (glbAnimClip != null) {
            val rArmRot = GlbLoader.sampleTrackEuler(glbAnimClip, RigBoneNames.RIGHT_SHOULDER, stateProgress)
                ?: GlbLoader.sampleTrackEuler(glbAnimClip, RigBoneNames.RIGHT_ELBOW, stateProgress)
            if (rArmRot != null) {
                bladePitch = Math3D.lerp(bladePitch, 1.15f + rArmRot.pitch.coerceIn(-1.2f, 1.2f), 0.4f)
                bladeRoll = Math3D.lerp(bladeRoll, rArmRot.roll.coerceIn(-1.3f, 1.3f), 0.4f)
            }
        }

        rWrist.set(
            collarCenter.x + (bodyFwdX * handFwd + bodyRightX * handRight) * scale,
            collarCenter.y + handUp * scale,
            collarCenter.z + (bodyFwdZ * handFwd + bodyRightZ * handRight) * scale
        )
        val twoHanded = !isDualWield && animState != CombatAnimState.SPRINT &&
            animState != CombatAnimState.STAGGERED && animState != CombatAnimState.DOWNED
        if (twoHanded) {
            lWrist.set(
                rWrist.x - bodyRightX * 0.09f * scale - bodyFwdX * 0.08f * scale,
                rWrist.y - 0.08f * scale,
                rWrist.z - bodyRightZ * 0.09f * scale - bodyFwdZ * 0.08f * scale
            )
        } else if (isDualWield) {
            val offAttackOffset = when (animState) {
                CombatAnimState.LIGHT_SLASH_1, CombatAnimState.LIGHT_SLASH_2,
                CombatAnimState.LIGHT_SLASH_3, CombatAnimState.LIGHT_SLASH_4,
                CombatAnimState.CRIMSON_BLOSSOM_LEAP -> 0.46f
                else -> 0.24f
            }
            lWrist.set(
                collarCenter.x + (bodyFwdX * offAttackOffset - bodyRightX * (0.28f + handRight * 0.5f)) * scale,
                collarCenter.y + (handUp * 0.7f - 0.06f) * scale,
                collarCenter.z + (bodyFwdZ * offAttackOffset - bodyRightZ * (0.28f + handRight * 0.5f)) * scale
            )
        } else {
            lWrist.set(
                lShoulder.x - bodyRightX * 0.16f * scale - bodyFwdX * 0.14f * scale,
                lShoulder.y - 0.42f * scale,
                lShoulder.z - bodyRightZ * 0.16f * scale - bodyFwdZ * 0.14f * scale
            )
        }

        val armPole = Vec3(-bodyFwdX * 0.5f, -0.35f, -bodyFwdZ * 0.5f).normalize()
        val uArm = 0.31f * scale
        val fArm = 0.29f * scale
        Math3D.solveTwoBoneIK(rShoulder, rWrist, uArm, fArm, armPole, rElbow, rWrist)
        Math3D.solveTwoBoneIK(lShoulder, lWrist, uArm, fArm, armPole, lElbow, lWrist)

        Math3D.buildLimbMatrix(rShoulder, rElbow, fwd, 0.064f * scale, rightUpperArmMat)
        Math3D.buildLimbMatrix(rElbow, rWrist, fwd, 0.052f * scale, rightForearmMat)
        Math3D.buildLimbMatrix(lShoulder, lElbow, fwd, 0.064f * scale, leftUpperArmMat)
        Math3D.buildLimbMatrix(lElbow, lWrist, fwd, 0.052f * scale, leftForearmMat)

        Math3D.setIdentityM(katanaMat)
        Math3D.translateM(katanaMat, rWrist.x, rWrist.y, rWrist.z)
        Math3D.rotateAxisM(katanaMat, totalYaw, 0f, 1f, 0f)
        Math3D.rotateAxisM(katanaMat, bladeRoll, 0f, 0f, 1f)
        Math3D.rotateAxisM(katanaMat, bladePitch, 1f, 0f, 0f)
        if (scale != 1f) Math3D.scaleM(katanaMat, scale, scale, scale)

        val tipVec = floatArrayOf(0f, bladeLength, 0.06f, 1f)
        val outTip = FloatArray(4)
        Math3D.multiplyVec4(katanaMat, tipVec, outTip)
        katanaBase.set(rWrist)
        katanaTip.set(outTip[0], outTip[1], outTip[2])

        Math3D.setIdentityM(leftWeaponMat)
        Math3D.translateM(leftWeaponMat, lWrist.x, lWrist.y, lWrist.z)
        Math3D.rotateAxisM(leftWeaponMat, totalYaw, 0f, 1f, 0f)
        if (animState == CombatAnimState.SHIELD_BASH) {
            Math3D.translateM(leftWeaponMat, -0.05f, 0.08f, 0.22f)
        }
        Math3D.rotateAxisM(leftWeaponMat, -bladeRoll, 0f, 0f, 1f)
        Math3D.rotateAxisM(leftWeaponMat, bladePitch, 1f, 0f, 0f)
        if (scale != 1f) Math3D.scaleM(leftWeaponMat, scale, scale, scale)

        Math3D.multiplyVec4(leftWeaponMat, tipVec, outTip)
        leftKatanaBase.set(lWrist)
        leftKatanaTip.set(outTip[0], outTip[1], outTip[2])

        // Populate named joint node positions
        jointPositions[RigBoneNames.PELVIS]?.set(pelvisCenter)
        jointPositions[RigBoneNames.SPINE]?.set(torsoCenter)
        jointPositions[RigBoneNames.CHEST]?.set(collarCenter)
        jointPositions[RigBoneNames.HEAD]?.set(collarCenter.x, collarCenter.y + 0.18f * scale, collarCenter.z)
        jointPositions[RigBoneNames.LEFT_SHOULDER]?.set(lShoulder)
        jointPositions[RigBoneNames.LEFT_ELBOW]?.set(lElbow)
        jointPositions[RigBoneNames.LEFT_HAND]?.set(lWrist)
        jointPositions[RigBoneNames.RIGHT_SHOULDER]?.set(rShoulder)
        jointPositions[RigBoneNames.RIGHT_ELBOW]?.set(rElbow)
        jointPositions[RigBoneNames.RIGHT_HAND]?.set(rWrist)
        jointPositions[RigBoneNames.LEFT_HIP]?.set(lHip)
        jointPositions[RigBoneNames.LEFT_KNEE]?.set(lKnee)
        jointPositions[RigBoneNames.LEFT_FOOT]?.set(lAnkle)
        jointPositions[RigBoneNames.RIGHT_HIP]?.set(rHip)
        jointPositions[RigBoneNames.RIGHT_KNEE]?.set(rKnee)
        jointPositions[RigBoneNames.RIGHT_FOOT]?.set(rAnkle)
        jointPositions[RigBoneNames.WEAPON_GRIP]?.set(rWrist)
    }
}
