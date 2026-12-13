package com.example

import com.example.game.assets.GitHubAssetManager
import com.example.game.assets.GlbLoader
import com.example.game.combat.CombatBanner
import com.example.game.combat.ForestStages
import com.example.game.combat.GameEngine
import com.example.game.combat.GamePhase
import com.example.game.combat.MangaCutsceneMilestone
import com.example.game.combat.MangaCutscenes
import com.example.game.physics.CombatAnimState
import com.example.game.physics.RigBoneNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ForestStageAndGlbTest {

    @Test
    fun `GitHub CDN URI encoding escapes spaces and special characters`() {
        val encoded = GitHubAssetManager.encodeUriPath("Katana by Pichuliru - 15A7InejC7.glb")
        assertEquals("Katana%20by%20Pichuliru%20-%2015A7InejC7.glb", encoded)

        val nested = GitHubAssetManager.encodeUriPath("/weapons/Katana #1.glb")
        assertEquals("weapons/Katana%20%231.glb", nested)
    }

    @Test
    fun `GlbLoader parses binary glTF mesh, bone names, and animation clip`() {
        val glbBytes = buildMinimalTestGlb()
        val parsed = GlbLoader.parse("test-sword-slash.glb", glbBytes)
        assertNotNull(parsed)
        parsed!!
        assertEquals(1, parsed.subMeshes.size)
        assertEquals(3, parsed.subMeshes[0].indices.size)
        assertTrue(parsed.boneNames.contains(RigBoneNames.RIGHT_SHOULDER))
        assertEquals(1, parsed.animations.size)
        assertTrue(parsed.animations[0].duration >= 0.49f)
        assertTrue(parsed.animations[0].tracks.containsKey(RigBoneNames.RIGHT_SHOULDER))
    }

    @Test
    fun `Chapter 1 Forest Map has 10 escalating stages and 4 manga cutscene milestones`() {
        assertEquals(10, ForestStages.chapter1Stages.size)
        assertFalse(ForestStages.forStage(1).isBossStage)
        assertFalse(ForestStages.forStage(9).isBossStage)
        assertTrue(ForestStages.forStage(10).isBossStage)
        assertTrue(ForestStages.forStage(9).waveSizes.sum() > ForestStages.forStage(1).waveSizes.sum())

        assertTrue(MangaCutscenes.forMilestone(MangaCutsceneMilestone.BEFORE_STAGE_1).isNotEmpty())
        assertTrue(MangaCutscenes.forMilestone(MangaCutsceneMilestone.BEFORE_STAGE_5).isNotEmpty())
        assertTrue(MangaCutscenes.forMilestone(MangaCutsceneMilestone.BEFORE_STAGE_10).isNotEmpty())
        assertTrue(MangaCutscenes.forMilestone(MangaCutsceneMilestone.AFTER_STAGE_10).isNotEmpty())
    }

    @Test
    fun `Stage 1 triggers pre-battle Manga Cutscene and progresses to Stage 2 unlock on clear`() {
        var latestUnlocked = 1
        val engine = GameEngine(
            haptics = null,
            audio = null,
            onStageUnlocked = { latestUnlocked = maxOf(latestUnlocked, it) }
        )
        engine.openChapterMap()
        assertEquals(GamePhase.CHAPTER_SELECT, engine.phase)

        engine.startForestStage(1)
        assertEquals(GamePhase.MANGA_CUTSCENE, engine.phase)

        engine.skipMangaCutscene()
        assertEquals(GamePhase.PLAYING, engine.phase)
        assertTrue(engine.isForestWaveMode())

        // Defeat all ninjas across waves in Stage 1
        var guardTicks = 0
        while (engine.phase == GamePhase.PLAYING && guardTicks < 400) {
            guardTicks++
            val living = engine.stageNinjas.firstOrNull { it.alive }
            if (living != null) {
                living.hp = 1f
                engine.playerPos.set(living.pos.x, 0f, living.pos.z + 1.2f)
                engine.onLightSlash()
            }
            for (i in 0 until 8) {
                engine.step(0.05f, null, null, null, null)
            }
        }
        assertEquals(GamePhase.VICTORY, engine.phase)
        assertTrue(latestUnlocked >= 2)
        assertTrue(engine.maxUnlockedStage >= 2)
    }

    @Test
    fun `Perfect Step-Dodge triggers slow-motion, afterimages, and spirit gain`() {
        val engine = GameEngine(haptics = null, audio = null)
        engine.startForestStage(2, skipPreCutscene = true)
        assertEquals(GamePhase.PLAYING, engine.phase)

        val ninja = engine.stageNinjas.first { it.alive }
        engine.playerPos.set(ninja.pos.x, 0f, ninja.pos.z + 1.5f)
        // Put enemy ninja mid-windup about to land strike
        ninja.anim = CombatAnimState.LIGHT_SLASH_1
        ninja.stateDuration = 0.50f
        ninja.stateTimer = 0.22f
        ninja.hasHitCurrentSwing = false

        val initialOrbs = engine.spiritOrbs
        engine.onStepDodge()
        engine.step(0.016f, null, null, null, null)

        assertTrue(engine.perfectDodgeTimer > 0f)
        assertTrue(engine.dodgeAfterimages.any { it.active })
        assertTrue(engine.spiritOrbs > initialOrbs)
        assertEquals(CombatBanner.PERFECT_DODGE, engine.hudState.value.activeBanner)
        assertTrue(engine.playerPose.jointPositions.containsKey(RigBoneNames.WEAPON_GRIP))
    }

    private fun buildMinimalTestGlb(): ByteArray {
        // Binary buffer:
        // 0..35: 3 positions (vec3 float = 36 bytes)
        // 36..41: 3 indices (ushort = 6 bytes) + 2 bytes padding = 8 bytes (ends at 44)
        // 44..51: 2 keyframe times [0.0, 0.5] (8 bytes, ends at 52)
        // 52..83: 2 rotations quat [0,0,0,1], [0,0.707,0,0.707] (32 bytes, total = 84 bytes)
        val binBuf = ByteBuffer.allocate(84).order(ByteOrder.LITTLE_ENDIAN)
        // Triangle vertices
        binBuf.putFloat(0f); binBuf.putFloat(0f); binBuf.putFloat(0f)
        binBuf.putFloat(1f); binBuf.putFloat(0f); binBuf.putFloat(0f)
        binBuf.putFloat(0f); binBuf.putFloat(1f); binBuf.putFloat(0f)
        // Triangle indices
        binBuf.putShort(0); binBuf.putShort(1); binBuf.putShort(2); binBuf.putShort(0)
        // Keyframe times
        binBuf.putFloat(0f); binBuf.putFloat(0.5f)
        // Keyframe quaternions
        binBuf.putFloat(0f); binBuf.putFloat(0f); binBuf.putFloat(0f); binBuf.putFloat(1f)
        binBuf.putFloat(0f); binBuf.putFloat(0.7071f); binBuf.putFloat(0f); binBuf.putFloat(0.7071f)
        val binBytes = binBuf.array()

        val jsonStr = """
            {
              "asset":{"version":"2.0"},
              "nodes":[{"name":"RightArm","mesh":0}],
              "meshes":[{"primitives":[{"attributes":{"POSITION":0},"indices":1}]}],
              "animations":[{
                "name":"slash",
                "samplers":[{"input":2,"output":3}],
                "channels":[{"sampler":0,"target":{"node":0,"path":"rotation"}}]
              }],
              "accessors":[
                {"bufferView":0,"componentType":5126,"count":3,"type":"VEC3"},
                {"bufferView":1,"componentType":5123,"count":3,"type":"SCALAR"},
                {"bufferView":2,"componentType":5126,"count":2,"type":"SCALAR"},
                {"bufferView":3,"componentType":5126,"count":2,"type":"VEC4"}
              ],
              "bufferViews":[
                {"buffer":0,"byteOffset":0,"byteLength":36},
                {"buffer":0,"byteOffset":36,"byteLength":6},
                {"buffer":0,"byteOffset":44,"byteLength":8},
                {"buffer":0,"byteOffset":52,"byteLength":32}
              ],
              "buffers":[{"byteLength":84}]
            }
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val jsonPad = (4 - (jsonStr.size % 4)) % 4
        val paddedJsonLen = jsonStr.size + jsonPad
        val totalLen = 12 + 8 + paddedJsonLen + 8 + binBytes.size

        val out = ByteArrayOutputStream(totalLen)
        val hdr = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
        hdr.putInt(0x46546C67)
        hdr.putInt(2)
        hdr.putInt(totalLen)
        out.write(hdr.array())

        val jHdr = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        jHdr.putInt(paddedJsonLen)
        jHdr.putInt(0x4E4F534A)
        out.write(jHdr.array())
        out.write(jsonStr)
        repeat(jsonPad) { out.write(' '.code) }

        val bHdr = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        bHdr.putInt(binBytes.size)
        bHdr.putInt(0x004E4942)
        out.write(bHdr.array())
        out.write(binBytes)
        return out.toByteArray()
    }
}
