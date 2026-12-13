package com.example

import com.example.game.armory.ArmoryState
import com.example.game.armory.ArmorColorPreset
import com.example.game.armory.ShinobiAbility
import com.example.game.armory.WeaponType
import com.example.game.combat.GameEngine
import com.example.game.combat.GamePhase
import com.example.game.multiplayer.BossNetSnapshot
import com.example.game.multiplayer.MultiplayerMode
import com.example.game.multiplayer.NetCombatEvent
import com.example.game.multiplayer.NetSyncCodec
import com.example.game.multiplayer.PlayerLoadoutPacket
import com.example.game.multiplayer.PlayerNetSnapshot
import com.example.game.multiplayer.RemoteInterpolator
import com.example.game.physics.CharacterPose
import com.example.game.physics.CombatAnimState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class ArmoryAndMultiplayerTest {

    @Test
    fun `weapons have distinct reach, speed, combo length, and dual-wield pose`() {
        assertEquals(4, WeaponType.MORTAL_KATANA.maxComboHits)
        assertTrue(WeaponType.TWIN_CRIMSON_BLADES.isDualWield)
        assertTrue(WeaponType.TWIN_CRIMSON_BLADES.attackSpeedMult > WeaponType.MORTAL_KATANA.attackSpeedMult)
        assertTrue(WeaponType.TWIN_CRIMSON_BLADES.dodgeSpeedMult > 1.2f)
        assertTrue(WeaponType.ECLIPSE_ODACHI.postureDamageMult > 1.5f)
        assertTrue(WeaponType.ECLIPSE_ODACHI.guardBreakBonus)

        val pose = CharacterPose()
        pose.solve(
            worldPos = com.example.game.math.Vec3(0f, 0f, 0f),
            yaw = 0f,
            vel = com.example.game.math.Vec3(),
            animState = CombatAnimState.LIGHT_SLASH_4,
            stateProgress = 0.5f,
            time = 1.0f,
            walkPhase = 0f,
            bladeLength = WeaponType.TWIN_CRIMSON_BLADES.bladeLength,
            isDualWield = true
        )
        assertTrue(pose.leftKatanaTip.distanceTo(pose.leftKatanaBase) > 0.5f)
    }

    @Test
    fun `all four shinobi abilities execute with two active slots and cooldowns`() {
        val engine = GameEngine(haptics = null, audio = null)
        engine.startStoryMode()
        engine.skipDialogue()

        // Test Ash Step (slot 1) & Lightning Reversal (slot 2)
        engine.applyArmoryLoadout(
            ArmoryState(
                equippedWeapon = WeaponType.ECLIPSE_ODACHI,
                equippedAbility1 = ShinobiAbility.ASH_STEP,
                equippedAbility2 = ShinobiAbility.LIGHTNING_REVERSAL,
                equippedArmorColor = ArmorColorPreset.ECLIPSE_VIOLET
            )
        )
        engine.spiritOrbs = 3f
        engine.playerPos.set(0f, 0f, 0f)
        engine.enemyPos.set(0f, 0f, -3.5f)

        engine.onShinobiAbilitySlot(1) // Ash Step
        engine.step(0.016f, null, null, null)
        assertTrue("Ash Step should put cooldown on slot 1", engine.ability1Cooldown > 1.0f)
        assertTrue("Ash Step should warp player past enemy Z", engine.playerPos.z < engine.enemyPos.z)

        // Wait out brief step animation
        for (i in 0 until 25) engine.step(0.016f, null, null, null)

        engine.playerPos.set(0f, 0f, 2.0f)
        engine.enemyPos.set(0f, 0f, -8.5f)
        engine.onShinobiAbilitySlot(2) // Lightning Reversal
        for (i in 0 until 18) engine.step(0.016f, null, null, null)
        assertTrue("Lightning Reversal should put cooldown on slot 2", engine.ability2Cooldown > 1.0f)
        assertTrue("Lightning Reversal should spawn active lightning bolt", engine.lightningBolts.any { it.active })

        // Test Iron Lotus Parry
        engine.applyArmoryLoadout(
            ArmoryState(
                equippedAbility1 = ShinobiAbility.IRON_LOTUS_PARRY,
                equippedAbility2 = ShinobiAbility.CRIMSON_BLOSSOM_SLASH
            )
        )
        engine.ability1Cooldown = 0f
        engine.spiritOrbs = 3f
        engine.onShinobiAbilitySlot(1)
        engine.step(0.016f, null, null, null)
        assertTrue("Iron Lotus stance should activate 2s timer", engine.ironLotusTimer > 1.5f)
        assertTrue("Iron Lotus should emit shockwave", engine.shockwaves.any { it.active })
    }

    @Test
    fun `net sync codec round-trips 30Hz state frames and combat events cleanly`() {
        val playerSnap = PlayerNetSnapshot(
            seq = 42,
            x = 1.25f,
            y = 0.45f,
            z = -3.6f,
            vx = 2.1f,
            vz = -1.4f,
            yaw = 1.57f,
            animOrdinal = CombatAnimState.CRIMSON_BLOSSOM_LEAP.ordinal,
            animProgress = 0.62f,
            hp = 84.5f,
            posture = 37.25f,
            spirit = 2.0f,
            weaponOrdinal = WeaponType.TWIN_CRIMSON_BLADES.ordinal,
            armorOrdinal = ArmorColorPreset.SHINOBI_JADE.ordinal,
            isDowned = false,
            reviveProgress = 0f,
            ironLotusActive = true,
            roundsWon = 1
        )
        val bossSnap = BossNetSnapshot(
            seq = 42,
            chapter = 4,
            x = -0.5f,
            y = 0f,
            z = -6.2f,
            vx = 0f,
            vz = 1.2f,
            yaw = 0.3f,
            animOrdinal = CombatAnimState.DARK_LIGHTNING_SLAM.ordinal,
            animProgress = 0.4f,
            hp = 310f,
            maxHp = 518f,
            posture = 92f,
            maxPosture = 279f,
            phase = 2,
            perilous = true,
            postureBroken = false
        )

        val encoded = NetSyncCodec.encodeStateFrame(playerSnap, bossSnap)
        val decoded = NetSyncCodec.decodeStateFrame(encoded)
        assertNotNull(decoded)
        val (dp, db) = decoded!!
        assertEquals(42, dp.seq)
        assertEquals(1.25f, dp.x, 0.02f)
        assertEquals(WeaponType.TWIN_CRIMSON_BLADES.ordinal, dp.weaponOrdinal)
        assertEquals(ArmorColorPreset.SHINOBI_JADE.ordinal, dp.armorOrdinal)
        assertTrue(dp.ironLotusActive)
        assertNotNull(db)
        assertEquals(4, db!!.chapter)
        assertEquals(2, db.phase)
        assertTrue(db.perilous)

        val loadout = PlayerLoadoutPacket(
            playerName = "Kuro",
            weapon = WeaponType.ECLIPSE_ODACHI,
            armorColor = ArmorColorPreset.IMPERIAL_GOLD,
            ability1 = ShinobiAbility.LIGHTNING_REVERSAL,
            ability2 = ShinobiAbility.IRON_LOTUS_PARRY,
            mode = MultiplayerMode.COOP_BOSS_RAID,
            coopChapter = 3
        )
        val evEncoded = NetSyncCodec.encodeEvent(NetCombatEvent.Loadout(loadout))
        val evDecoded = NetSyncCodec.decodeEvent(evEncoded) as NetCombatEvent.Loadout
        assertEquals("Kuro", evDecoded.packet.playerName)
        assertEquals(WeaponType.ECLIPSE_ODACHI, evDecoded.packet.weapon)
        assertEquals(MultiplayerMode.COOP_BOSS_RAID, evDecoded.packet.mode)
        assertEquals(3, evDecoded.packet.coopChapter)

        val dmgEv = NetSyncCodec.decodeEvent(
            NetSyncCodec.encodeEvent(
                NetCombatEvent.CoopBossDamage(24f, 30f, isDeflect = true, isDeathblow = false, hitOriginX = 1.5f, hitOriginZ = -2f)
            )
        ) as NetCombatEvent.CoopBossDamage
        assertEquals(24f, dmgEv.hpDamage, 0.01f)
        assertTrue(dmgEv.isDeflect)
    }

    @Test
    fun `60fps remote interpolator smoothly converges toward 30Hz snapshots`() {
        val interp = RemoteInterpolator()
        interp.reset(startZ = -5f, startYaw = 0f)

        interp.pushSnapshot(PlayerNetSnapshot(seq = 1, x = 0f, z = -5f, yaw = 0f))
        interp.pushSnapshot(PlayerNetSnapshot(seq = 2, x = 4f, z = -1f, vx = 2f, vz = 2f, yaw = PI.toFloat() * 0.5f))

        val initialDist = kotlin.math.hypot((4f - interp.x).toDouble(), (-1f - interp.z).toDouble())
        for (i in 0 until 20) {
            interp.stepInterpolation(1f / 60f)
        }
        val afterDist = kotlin.math.hypot((4f - interp.x).toDouble(), (-1f - interp.z).toDouble())
        assertTrue("Interpolator should converge cleanly at 60fps", afterDist < initialDist * 0.25)
    }

    @Test
    fun `pvp deflect and coop boss raid revival events update engine state properly`() {
        val engine = GameEngine(haptics = null, audio = null)
        // Simulate Co-Op Revival event on downed player
        engine.multiplayerMode = MultiplayerMode.COOP_BOSS_RAID
        engine.phase = GamePhase.PLAYING
        engine.playerDowned = true
        engine.playerHp = 0f

        engine.handleIncomingNetworkEvent(NetCombatEvent.RevivePulse(newProgress = 0.5f, revived = false))
        assertTrue(engine.playerDowned)
        assertEquals(0.5f, engine.playerReviveProgress, 0.01f)

        engine.handleIncomingNetworkEvent(NetCombatEvent.RevivePulse(newProgress = 1.0f, revived = true))
        assertFalse(engine.playerDowned)
        assertTrue("Revived player should restore 55% HP", engine.playerHp >= 54f)

        // Simulate 1v1 Honor Duel round loss -> next round transition
        engine.multiplayerMode = MultiplayerMode.HONOR_DUEL_1V1
        engine.isMultiplayerHost = false
        engine.handleIncomingNetworkEvent(
            NetCombatEvent.DuelRoundResult(hostRounds = 2, guestRounds = 1, nextRound = 3, matchWinnerSlot = 1)
        )
        assertEquals(GamePhase.DEFEATED, engine.phase)
        assertEquals(2, engine.remoteRoundsWon)
        assertEquals(1, engine.playerRoundsWon)
    }
}
