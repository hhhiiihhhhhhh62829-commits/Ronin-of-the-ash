package com.example.game.multiplayer

import com.example.game.armory.ArmorColorPreset
import com.example.game.armory.ShinobiAbility
import com.example.game.armory.WeaponType
import com.example.game.math.Math3D
import com.example.game.physics.CombatAnimState
import kotlin.math.exp

enum class MultiplayerMode(val displayName: String, val subtitle: String) {
    NONE("Solo Campaign", ""),
    HONOR_DUEL_1V1("1v1 Honor Duel", "Best of 3 rounds • Custom weapons, armor & Shinobi Arts"),
    COOP_BOSS_RAID("2-Player Co-Op Boss Raid", "Team up vs scaled Story Bosses • Shared revival mechanics")
}

enum class MultiplayerConnectionState {
    IDLE,
    CREATING_ROOM,
    WAITING_FOR_FRIEND,
    JOINING_ROOM,
    CONNECTED,
    DISCONNECTED,
    ERROR
}

data class PlayerLoadoutPacket(
    val playerName: String,
    val weapon: WeaponType,
    val armorColor: ArmorColorPreset,
    val ability1: ShinobiAbility,
    val ability2: ShinobiAbility,
    val mode: MultiplayerMode,
    val coopChapter: Int
) {
    fun toWireString(): String {
        val safeName = playerName.replace("|", " ").replace("\n", " ").take(20)
        return "E|LOADOUT|$safeName|${weapon.ordinal}|${armorColor.ordinal}|${ability1.ordinal}|${ability2.ordinal}|${mode.ordinal}|$coopChapter"
    }

    companion object {
        fun fromWireParts(parts: List<String>): PlayerLoadoutPacket {
            val w = WeaponType.entries.getOrElse(parts.getOrNull(3)?.toIntOrNull() ?: 0) { WeaponType.MORTAL_KATANA }
            val c = ArmorColorPreset.entries.getOrElse(parts.getOrNull(4)?.toIntOrNull() ?: 0) { ArmorColorPreset.OBSIDIAN_ASH }
            val a1 = ShinobiAbility.entries.getOrElse(parts.getOrNull(5)?.toIntOrNull() ?: 1) { ShinobiAbility.CRIMSON_BLOSSOM_SLASH }
            val a2 = ShinobiAbility.entries.getOrElse(parts.getOrNull(6)?.toIntOrNull() ?: 0) { ShinobiAbility.ASH_STEP }
            val m = MultiplayerMode.entries.getOrElse(parts.getOrNull(7)?.toIntOrNull() ?: 1) { MultiplayerMode.HONOR_DUEL_1V1 }
            return PlayerLoadoutPacket(
                playerName = parts.getOrNull(2)?.takeIf { it.isNotBlank() }?.take(20) ?: "Friend Ronin",
                weapon = w,
                armorColor = c,
                ability1 = a1,
                ability2 = a2,
                mode = m,
                coopChapter = (parts.getOrNull(8)?.toIntOrNull() ?: 1).coerceIn(1, 4)
            )
        }
    }
}

data class PlayerNetSnapshot(
    val seq: Int = 0,
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = -5.2f,
    val vx: Float = 0f,
    val vz: Float = 0f,
    val yaw: Float = 0f,
    val animOrdinal: Int = 0,
    val animProgress: Float = 0f,
    val hp: Float = 100f,
    val posture: Float = 0f,
    val spirit: Float = 2f,
    val weaponOrdinal: Int = 0,
    val armorOrdinal: Int = 0,
    val isDowned: Boolean = false,
    val reviveProgress: Float = 0f,
    val ironLotusActive: Boolean = false,
    val roundsWon: Int = 0
)

data class BossNetSnapshot(
    val seq: Int = 0,
    val chapter: Int = 1,
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = -5.0f,
    val vx: Float = 0f,
    val vz: Float = 0f,
    val yaw: Float = 0f,
    val animOrdinal: Int = 0,
    val animProgress: Float = 0f,
    val hp: Float = 180f,
    val maxHp: Float = 180f,
    val posture: Float = 0f,
    val maxPosture: Float = 120f,
    val phase: Int = 1,
    val perilous: Boolean = false,
    val postureBroken: Boolean = false
)

sealed class NetCombatEvent {
    data class Loadout(val packet: PlayerLoadoutPacket) : NetCombatEvent()
    data class StrikeHit(
        val hpDamage: Float,
        val postureDamage: Float,
        val isGuardBreak: Boolean,
        val isHeavy: Boolean,
        val isDeathblow: Boolean,
        val attackerX: Float,
        val attackerZ: Float
    ) : NetCombatEvent()

    data class DeflectedYou(val postureDamage: Float, val defenderX: Float, val defenderZ: Float) : NetCombatEvent()
    data class LightningBolt(val ox: Float, val oy: Float, val oz: Float, val dx: Float, val dz: Float) : NetCombatEvent()
    data class CoopBossDamage(
        val hpDamage: Float,
        val postureDamage: Float,
        val isDeflect: Boolean,
        val isDeathblow: Boolean,
        val hitOriginX: Float,
        val hitOriginZ: Float
    ) : NetCombatEvent()

    data class RevivePulse(val newProgress: Float, val revived: Boolean) : NetCombatEvent()
    data class DuelRoundResult(val hostRounds: Int, val guestRounds: Int, val nextRound: Int, val matchWinnerSlot: Int) : NetCombatEvent()
    data object RematchRequest : NetCombatEvent()
}

/**
 * Compact wire codec for 30Hz DataChannel state frames + reliable combat events.
 * State frames use pipe-delimited fixed order to keep packets tiny (~110 bytes) with minimal GC.
 */
object NetSyncCodec {

    fun encodeStateFrame(player: PlayerNetSnapshot, boss: BossNetSnapshot?): String {
        val sb = StringBuilder(160)
        sb.append("S|")
            .append(player.seq).append('|')
            .append(fmt(player.x)).append('|')
            .append(fmt(player.y)).append('|')
            .append(fmt(player.z)).append('|')
            .append(fmt(player.vx)).append('|')
            .append(fmt(player.vz)).append('|')
            .append(fmt(player.yaw)).append('|')
            .append(player.animOrdinal).append('|')
            .append(fmt(player.animProgress)).append('|')
            .append(fmt(player.hp)).append('|')
            .append(fmt(player.posture)).append('|')
            .append(fmt(player.spirit)).append('|')
            .append(player.weaponOrdinal).append('|')
            .append(player.armorOrdinal).append('|')
            .append(if (player.isDowned) 1 else 0).append('|')
            .append(fmt(player.reviveProgress)).append('|')
            .append(if (player.ironLotusActive) 1 else 0).append('|')
            .append(player.roundsWon)

        if (boss != null) {
            sb.append("|B|")
                .append(boss.chapter).append('|')
                .append(fmt(boss.x)).append('|')
                .append(fmt(boss.y)).append('|')
                .append(fmt(boss.z)).append('|')
                .append(fmt(boss.vx)).append('|')
                .append(fmt(boss.vz)).append('|')
                .append(fmt(boss.yaw)).append('|')
                .append(boss.animOrdinal).append('|')
                .append(fmt(boss.animProgress)).append('|')
                .append(fmt(boss.hp)).append('|')
                .append(fmt(boss.maxHp)).append('|')
                .append(fmt(boss.posture)).append('|')
                .append(fmt(boss.maxPosture)).append('|')
                .append(boss.phase).append('|')
                .append(if (boss.perilous) 1 else 0).append('|')
                .append(if (boss.postureBroken) 1 else 0)
        }
        return sb.toString()
    }

    fun decodeStateFrame(raw: String): Pair<PlayerNetSnapshot, BossNetSnapshot?>? {
        if (!raw.startsWith("S|")) return null
        val parts = raw.split('|')
        if (parts.size < 19) return null
        val p = PlayerNetSnapshot(
            seq = parts[1].toIntOrNull() ?: 0,
            x = parts[2].toFloatOrNull() ?: 0f,
            y = parts[3].toFloatOrNull() ?: 0f,
            z = parts[4].toFloatOrNull() ?: 0f,
            vx = parts[5].toFloatOrNull() ?: 0f,
            vz = parts[6].toFloatOrNull() ?: 0f,
            yaw = parts[7].toFloatOrNull() ?: 0f,
            animOrdinal = parts[8].toIntOrNull() ?: 0,
            animProgress = parts[9].toFloatOrNull() ?: 0f,
            hp = parts[10].toFloatOrNull() ?: 100f,
            posture = parts[11].toFloatOrNull() ?: 0f,
            spirit = parts[12].toFloatOrNull() ?: 2f,
            weaponOrdinal = parts[13].toIntOrNull() ?: 0,
            armorOrdinal = parts[14].toIntOrNull() ?: 0,
            isDowned = parts[15] == "1",
            reviveProgress = parts[16].toFloatOrNull() ?: 0f,
            ironLotusActive = parts[17] == "1",
            roundsWon = parts[18].toIntOrNull() ?: 0
        )
        var boss: BossNetSnapshot? = null
        if (parts.size >= 36 && parts[19] == "B") {
            boss = BossNetSnapshot(
                seq = p.seq,
                chapter = parts[20].toIntOrNull() ?: 1,
                x = parts[21].toFloatOrNull() ?: 0f,
                y = parts[22].toFloatOrNull() ?: 0f,
                z = parts[23].toFloatOrNull() ?: 0f,
                vx = parts[24].toFloatOrNull() ?: 0f,
                vz = parts[25].toFloatOrNull() ?: 0f,
                yaw = parts[26].toFloatOrNull() ?: 0f,
                animOrdinal = parts[27].toIntOrNull() ?: 0,
                animProgress = parts[28].toFloatOrNull() ?: 0f,
                hp = parts[29].toFloatOrNull() ?: 180f,
                maxHp = parts[30].toFloatOrNull() ?: 180f,
                posture = parts[31].toFloatOrNull() ?: 0f,
                maxPosture = parts[32].toFloatOrNull() ?: 120f,
                phase = parts[33].toIntOrNull() ?: 1,
                perilous = parts[34] == "1",
                postureBroken = parts[35] == "1"
            )
        }
        return p to boss
    }

    fun encodeEvent(event: NetCombatEvent): String = when (event) {
        is NetCombatEvent.Loadout -> event.packet.toWireString()
        is NetCombatEvent.StrikeHit -> "E|HIT|${fmt(event.hpDamage)}|${fmt(event.postureDamage)}|${b(event.isGuardBreak)}|${b(event.isHeavy)}|${b(event.isDeathblow)}|${fmt(event.attackerX)}|${fmt(event.attackerZ)}"
        is NetCombatEvent.DeflectedYou -> "E|DEF|${fmt(event.postureDamage)}|${fmt(event.defenderX)}|${fmt(event.defenderZ)}"
        is NetCombatEvent.LightningBolt -> "E|LGT|${fmt(event.ox)}|${fmt(event.oy)}|${fmt(event.oz)}|${fmt(event.dx)}|${fmt(event.dz)}"
        is NetCombatEvent.CoopBossDamage -> "E|CBD|${fmt(event.hpDamage)}|${fmt(event.postureDamage)}|${b(event.isDeflect)}|${b(event.isDeathblow)}|${fmt(event.hitOriginX)}|${fmt(event.hitOriginZ)}"
        is NetCombatEvent.RevivePulse -> "E|REV|${fmt(event.newProgress)}|${b(event.revived)}"
        is NetCombatEvent.DuelRoundResult -> "E|RND|${event.hostRounds}|${event.guestRounds}|${event.nextRound}|${event.matchWinnerSlot}"
        is NetCombatEvent.RematchRequest -> "E|RMT"
    }

    fun decodeEvent(raw: String): NetCombatEvent? {
        if (!raw.startsWith("E|")) return null
        val parts = raw.split('|')
        return when (parts.getOrNull(1)) {
            "LOADOUT" -> if (parts.size >= 9) NetCombatEvent.Loadout(PlayerLoadoutPacket.fromWireParts(parts)) else null
            "HIT" -> if (parts.size >= 9) NetCombatEvent.StrikeHit(
                hpDamage = parts[2].toFloatOrNull() ?: 16f,
                postureDamage = parts[3].toFloatOrNull() ?: 20f,
                isGuardBreak = parts[4] == "1",
                isHeavy = parts[5] == "1",
                isDeathblow = parts[6] == "1",
                attackerX = parts[7].toFloatOrNull() ?: 0f,
                attackerZ = parts[8].toFloatOrNull() ?: 0f
            ) else null
            "DEF" -> if (parts.size >= 5) NetCombatEvent.DeflectedYou(
                postureDamage = parts[2].toFloatOrNull() ?: 36f,
                defenderX = parts[3].toFloatOrNull() ?: 0f,
                defenderZ = parts[4].toFloatOrNull() ?: 0f
            ) else null
            "LGT" -> if (parts.size >= 7) NetCombatEvent.LightningBolt(
                ox = parts[2].toFloatOrNull() ?: 0f,
                oy = parts[3].toFloatOrNull() ?: 1.2f,
                oz = parts[4].toFloatOrNull() ?: 0f,
                dx = parts[5].toFloatOrNull() ?: 0f,
                dz = parts[6].toFloatOrNull() ?: 1f
            ) else null
            "CBD" -> if (parts.size >= 8) NetCombatEvent.CoopBossDamage(
                hpDamage = parts[2].toFloatOrNull() ?: 16f,
                postureDamage = parts[3].toFloatOrNull() ?: 20f,
                isDeflect = parts[4] == "1",
                isDeathblow = parts[5] == "1",
                hitOriginX = parts[6].toFloatOrNull() ?: 0f,
                hitOriginZ = parts[7].toFloatOrNull() ?: 0f
            ) else null
            "REV" -> if (parts.size >= 4) NetCombatEvent.RevivePulse(
                newProgress = parts[2].toFloatOrNull() ?: 0f,
                revived = parts[3] == "1"
            ) else null
            "RND" -> if (parts.size >= 6) NetCombatEvent.DuelRoundResult(
                hostRounds = parts[2].toIntOrNull() ?: 0,
                guestRounds = parts[3].toIntOrNull() ?: 0,
                nextRound = parts[4].toIntOrNull() ?: 1,
                matchWinnerSlot = parts[5].toIntOrNull() ?: 0
            ) else null
            "RMT" -> NetCombatEvent.RematchRequest
            else -> null
        }
    }

    private fun b(v: Boolean): String = if (v) "1" else "0"

    private fun fmt(v: Float): String = ((v * 100f).toInt() / 100f).toString()
}

/**
 * 60fps client-side snapshot interpolator consuming 30Hz WebRTC DataChannel state updates.
 * Smoothly interpolates position, yaw, velocity, and animation progress with bounded dead-reckoning.
 */
class RemoteInterpolator {
    var x = 0f
    var y = 0f
    var z = -5.0f
    var vx = 0f
    var vz = 0f
    var yaw = 0f
    var anim = CombatAnimState.IDLE
    var animProgress = 0f
    var hp = 100f
    var posture = 0f
    var spirit = 2f
    var weapon = WeaponType.MORTAL_KATANA
    var armor = ArmorColorPreset.OBSIDIAN_ASH
    var isDowned = false
    var reviveProgress = 0f
    var ironLotusActive = false
    var roundsWon = 0

    private var targetSnap = PlayerNetSnapshot()
    private var lastSeq = -1
    private var timeSincePacket = 0f
    private var initialized = false

    fun reset(startZ: Float, startYaw: Float) {
        x = 0f; y = 0f; z = startZ; vx = 0f; vz = 0f; yaw = startYaw
        anim = CombatAnimState.IDLE; animProgress = 0f
        hp = 100f; posture = 0f; spirit = 2f
        isDowned = false; reviveProgress = 0f; ironLotusActive = false
        lastSeq = -1
        timeSincePacket = 0f
        initialized = false
    }

    fun pushSnapshot(snap: PlayerNetSnapshot) {
        if (snap.seq <= lastSeq && lastSeq - snap.seq < 500) return
        lastSeq = snap.seq
        targetSnap = snap
        timeSincePacket = 0f
        if (!initialized) {
            initialized = true
            x = snap.x; y = snap.y; z = snap.z; yaw = snap.yaw
        }
        anim = CombatAnimState.entries.getOrElse(snap.animOrdinal) { CombatAnimState.IDLE }
        hp = snap.hp
        posture = snap.posture
        spirit = snap.spirit
        weapon = WeaponType.entries.getOrElse(snap.weaponOrdinal) { WeaponType.MORTAL_KATANA }
        armor = ArmorColorPreset.entries.getOrElse(snap.armorOrdinal) { ArmorColorPreset.OBSIDIAN_ASH }
        isDowned = snap.isDowned
        reviveProgress = snap.reviveProgress
        ironLotusActive = snap.ironLotusActive
        roundsWon = snap.roundsWon
    }

    fun stepInterpolation(dt: Float) {
        if (!initialized) return
        timeSincePacket += dt
        val extrap = timeSincePacket.coerceAtMost(0.065f)
        val predX = targetSnap.x + targetSnap.vx * extrap
        val predZ = targetSnap.z + targetSnap.vz * extrap

        val alpha = 1f - exp(-dt * 20f)
        x = Math3D.lerp(x, predX, alpha)
        y = Math3D.lerp(y, targetSnap.y, alpha)
        z = Math3D.lerp(z, predZ, alpha)
        vx = Math3D.lerp(vx, targetSnap.vx, alpha)
        vz = Math3D.lerp(vz, targetSnap.vz, alpha)
        yaw = Math3D.lerpAngle(yaw, targetSnap.yaw, alpha)
        animProgress = Math3D.lerp(animProgress, targetSnap.animProgress, (1f - exp(-dt * 24f)))
    }
}
