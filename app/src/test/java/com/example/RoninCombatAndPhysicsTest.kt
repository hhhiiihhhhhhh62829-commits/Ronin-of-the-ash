package com.example

import com.example.game.combat.EnemyArchetype
import com.example.game.combat.GameEngine
import com.example.game.combat.GamePhase
import com.example.game.math.Math3D
import com.example.game.math.Vec3
import com.example.game.physics.CharacterPose
import com.example.game.physics.CombatAnimState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoninCombatAndPhysicsTest {

    @Test
    fun `two bone IK reaches target within tolerance and maintains bone lengths`() {
        val root = Vec3(0f, 1.0f, 0f)
        val target = Vec3(0.15f, 0.2f, 0.25f)
        val len1 = 0.46f
        val len2 = 0.46f
        val pole = Vec3(0f, 0f, 1f)
        val mid = Vec3()
        val end = Vec3()

        Math3D.solveTwoBoneIK(root, target, len1, len2, pole, mid, end)

        assertEquals(len1, root.distanceTo(mid), 0.01f)
        assertEquals(len2, mid.distanceTo(end), 0.01f)
        assertTrue(end.distanceTo(target) < 0.05f)
    }

    @Test
    fun `character pose solves valid katana tip and collar positions across combat states`() {
        val pose = CharacterPose()
        val states = listOf(
            CombatAnimState.IDLE,
            CombatAnimState.SPRINT,
            CombatAnimState.DEFLECT_GUARD,
            CombatAnimState.LIGHT_SLASH_1,
            CombatAnimState.SHINOBI_ART,
            CombatAnimState.OVERHEAD_CLEAVE,
            CombatAnimState.FIRE_WAVE_SWEEP,
            CombatAnimState.DARK_LIGHTNING_SLAM,
            CombatAnimState.JUMP_FLIP
        )
        for (st in states) {
            val y = if (st == CombatAnimState.JUMP_FLIP) 1.1f else 0f
            pose.solve(
                worldPos = Vec3(0f, y, 0f),
                yaw = 0f,
                vel = Vec3(2f, 0f, 3f),
                animState = st,
                stateProgress = 0.5f,
                time = 1.2f,
                walkPhase = 2.0f
            )
            assertTrue("Collar height should be above ground for $st", pose.collarCenter.y > 0.4f)
            assertTrue("Katana tip must remain finite for $st", !pose.katanaTip.length().isNaN() && pose.katanaTip.length() > 0.1f)
        }
    }

    @Test
    fun `story mode dialogue transitions to combat and supports skip`() {
        val engine = GameEngine(haptics = null, audio = null)
        assertEquals(GamePhase.TITLE, engine.phase)

        engine.startStoryMode()
        assertEquals(GamePhase.STORY_DIALOGUE, engine.phase)
        assertEquals(1, engine.currentChapter)
        assertEquals(EnemyArchetype.GENERAL_KUROSAWA, engine.enemyArchetype)

        engine.advanceDialogue()
        assertEquals(GamePhase.STORY_DIALOGUE, engine.phase)

        engine.skipDialogue()
        assertEquals(GamePhase.PLAYING, engine.phase)
    }

    @Test
    fun `shinobi art spends spirit and deathblow triggers slow-mo dash execution`() {
        val engine = GameEngine(haptics = null, audio = null)
        engine.startStoryMode()
        engine.skipDialogue()

        engine.playerPos.set(0f, 0f, -2.5f)
        engine.enemyPos.set(0f, 0f, -4.2f)
        val initialEnemyHp = engine.enemyHp
        val initialOrbs = engine.spiritOrbs

        engine.onShinobiArt()
        for (i in 0 until 25) {
            engine.step(0.016f, particles = null, playerTrail = null, enemyTrail = null)
        }
        assertTrue("Shinobi Art should spend 1 spirit orb", engine.spiritOrbs < initialOrbs)
        assertTrue("Shinobi Art should damage enemy HP or posture",
            engine.enemyHp < initialEnemyHp || engine.enemyPosture > 0f)

        // Break enemy posture and verify Deathblow cinematic slow-mo dash
        engine.enemyPostureBrokenTimer = 2.0f
        engine.playerPos.set(0f, 0f, -2.8f)
        engine.enemyPos.set(0f, 0f, -4.4f)
        engine.onLightSlash()
        engine.step(0.016f, particles = null, playerTrail = null, enemyTrail = null)
        assertEquals(CombatAnimState.EXECUTING_DEATHBLOW, engine.playerAnim)
    }
}
