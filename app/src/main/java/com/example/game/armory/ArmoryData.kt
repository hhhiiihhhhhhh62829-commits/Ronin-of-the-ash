package com.example.game.armory

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.armoryDataStore by preferencesDataStore(name = "ronin_armory_prefs")

enum class WeaponType(
    val displayName: String,
    val subtitle: String,
    val costGold: Int,
    val bladeLength: Float,
    val reach: Float,
    val attackSpeedMult: Float,
    val hpDamageMult: Float,
    val postureDamageMult: Float,
    val dodgeSpeedMult: Float,
    val guardBreakBonus: Boolean,
    val maxComboHits: Int,
    val isDualWield: Boolean,
    val accentHex: Long
) {
    MORTAL_KATANA(
        displayName = "Mortal Katana",
        subtitle = "Balanced 4-hit combos • Crisp silver-white slash arcs",
        costGold = 0,
        bladeLength = 1.18f,
        reach = 2.75f,
        attackSpeedMult = 1.0f,
        hpDamageMult = 1.0f,
        postureDamageMult = 1.0f,
        dodgeSpeedMult = 1.0f,
        guardBreakBonus = false,
        maxComboHits = 4,
        isDualWield = false,
        accentHex = 0xFFE6EDF7
    ),
    TWIN_CRIMSON_BLADES(
        displayName = "Twin Crimson Blades",
        subtitle = "Ultra-fast dual flurries • Crimson ember trails • Agile dodge",
        costGold = 450,
        bladeLength = 0.96f,
        reach = 2.25f,
        attackSpeedMult = 1.38f,
        hpDamageMult = 0.86f,
        postureDamageMult = 0.95f,
        dodgeSpeedMult = 1.32f,
        guardBreakBonus = false,
        maxComboHits = 4,
        isDualWield = true,
        accentHex = 0xFFD93829
    ),
    ECLIPSE_ODACHI(
        displayName = "Eclipse Odachi",
        subtitle = "Colossal greatsword • Dark-violet shadow sweeps • Shreds Posture",
        costGold = 600,
        bladeLength = 1.92f,
        reach = 3.55f,
        attackSpeedMult = 0.72f,
        hpDamageMult = 1.48f,
        postureDamageMult = 1.85f,
        dodgeSpeedMult = 0.92f,
        guardBreakBonus = true,
        maxComboHits = 3,
        isDualWield = false,
        accentHex = 0xFF9C4DFF
    )
}

enum class ShinobiAbility(
    val displayName: String,
    val subtitle: String,
    val costGold: Int,
    val spiritCost: Float,
    val cooldownSec: Float,
    val accentHex: Long
) {
    ASH_STEP(
        displayName = "Ash Step",
        subtitle = "Shadow-dash teleport behind your foe in dissolving ash",
        costGold = 0,
        spiritCost = 1.0f,
        cooldownSec = 6.0f,
        accentHex = 0xFF94A3B8
    ),
    CRIMSON_BLOSSOM_SLASH(
        displayName = "Crimson Blossom",
        subtitle = "Leaping multi-hit spinning air slash that closes distance rapidly",
        costGold = 0,
        spiritCost = 1.0f,
        cooldownSec = 7.5f,
        accentHex = 0xFFD93829
    ),
    LIGHTNING_REVERSAL(
        displayName = "Lightning Reversal",
        subtitle = "Channel storm energy and hurl a crackling cyan-gold bolt",
        costGold = 250,
        spiritCost = 1.0f,
        cooldownSec = 8.5f,
        accentHex = 0xFF38BDF8
    ),
    IRON_LOTUS_PARRY(
        displayName = "Iron Lotus Parry",
        subtitle = "Auto-deflect all attacks for 2s & unleash a golden shockwave",
        costGold = 320,
        spiritCost = 1.0f,
        cooldownSec = 10.0f,
        accentHex = 0xFFF59E0B
    )
}

enum class ArmorColorPreset(
    val displayName: String,
    val costGold: Int,
    val r: Float,
    val g: Float,
    val b: Float,
    val scarfR: Float,
    val scarfG: Float,
    val scarfB: Float
) {
    OBSIDIAN_ASH(
        displayName = "Obsidian Ash",
        costGold = 0,
        r = 0.08f, g = 0.088f, b = 0.11f,
        scarfR = 0.56f, scarfG = 0.055f, scarfB = 0.065f
    ),
    CRIMSON_BLOODMOON(
        displayName = "Bloodmoon Lacquer",
        costGold = 180,
        r = 0.34f, g = 0.055f, b = 0.06f,
        scarfR = 0.72f, scarfG = 0.10f, scarfB = 0.08f
    ),
    SHINOBI_JADE(
        displayName = "Shinobi Jade",
        costGold = 220,
        r = 0.065f, g = 0.22f, b = 0.19f,
        scarfR = 0.14f, scarfG = 0.45f, scarfB = 0.38f
    ),
    IMPERIAL_GOLD(
        displayName = "Imperial Gold",
        costGold = 300,
        r = 0.42f, g = 0.31f, b = 0.11f,
        scarfR = 0.68f, scarfG = 0.12f, scarfB = 0.08f
    ),
    ECLIPSE_VIOLET(
        displayName = "Eclipse Violet",
        costGold = 340,
        r = 0.18f, g = 0.09f, b = 0.30f,
        scarfR = 0.46f, scarfG = 0.14f, scarfB = 0.72f
    ),
    FROST_SILVER(
        displayName = "Moonlit Silver",
        costGold = 260,
        r = 0.28f, g = 0.33f, b = 0.42f,
        scarfR = 0.22f, scarfG = 0.44f, scarfB = 0.68f
    );

    fun toComposeColor(): Color = Color(
        red = (r * 2.2f).coerceIn(0f, 1f),
        green = (g * 2.2f).coerceIn(0f, 1f),
        blue = (b * 2.2f).coerceIn(0f, 1f),
        alpha = 1f
    )
}

data class ArmoryState(
    val gold: Int = 250,
    val equippedWeapon: WeaponType = WeaponType.MORTAL_KATANA,
    val unlockedWeapons: Set<WeaponType> = setOf(WeaponType.MORTAL_KATANA),
    val equippedAbility1: ShinobiAbility = ShinobiAbility.CRIMSON_BLOSSOM_SLASH,
    val equippedAbility2: ShinobiAbility = ShinobiAbility.ASH_STEP,
    val unlockedAbilities: Set<ShinobiAbility> = setOf(
        ShinobiAbility.ASH_STEP,
        ShinobiAbility.CRIMSON_BLOSSOM_SLASH
    ),
    val equippedArmorColor: ArmorColorPreset = ArmorColorPreset.OBSIDIAN_ASH,
    val unlockedArmorColors: Set<ArmorColorPreset> = setOf(ArmorColorPreset.OBSIDIAN_ASH),
    val playerName: String = "Ash Ronin",
    val maxUnlockedStage: Int = 1
)

class ArmoryRepository(private val context: Context) {

    private object Keys {
        val GOLD = intPreferencesKey("armory_gold")
        val EQUIPPED_WEAPON = stringPreferencesKey("equipped_weapon")
        val UNLOCKED_WEAPONS = stringSetPreferencesKey("unlocked_weapons")
        val EQUIPPED_ABILITY_1 = stringPreferencesKey("equipped_ability_1")
        val EQUIPPED_ABILITY_2 = stringPreferencesKey("equipped_ability_2")
        val UNLOCKED_ABILITIES = stringSetPreferencesKey("unlocked_abilities")
        val EQUIPPED_ARMOR = stringPreferencesKey("equipped_armor")
        val UNLOCKED_ARMORS = stringSetPreferencesKey("unlocked_armors")
        val PLAYER_NAME = stringPreferencesKey("player_name")
        val MAX_UNLOCKED_STAGE = intPreferencesKey("max_unlocked_stage")
    }

    val stateFlow: Flow<ArmoryState> = context.armoryDataStore.data.map { prefs ->
        val weapon = prefs[Keys.EQUIPPED_WEAPON]?.let { n ->
            WeaponType.entries.firstOrNull { it.name == n }
        } ?: WeaponType.MORTAL_KATANA

        val unlockedWeapons = prefs[Keys.UNLOCKED_WEAPONS]?.mapNotNull { n ->
            WeaponType.entries.firstOrNull { it.name == n }
        }?.toSet()?.plus(WeaponType.MORTAL_KATANA) ?: setOf(WeaponType.MORTAL_KATANA)

        val ab1 = prefs[Keys.EQUIPPED_ABILITY_1]?.let { n ->
            ShinobiAbility.entries.firstOrNull { it.name == n }
        } ?: ShinobiAbility.CRIMSON_BLOSSOM_SLASH

        val ab2 = prefs[Keys.EQUIPPED_ABILITY_2]?.let { n ->
            ShinobiAbility.entries.firstOrNull { it.name == n }
        } ?: ShinobiAbility.ASH_STEP

        val unlockedAbilities = prefs[Keys.UNLOCKED_ABILITIES]?.mapNotNull { n ->
            ShinobiAbility.entries.firstOrNull { it.name == n }
        }?.toSet()?.plus(setOf(ShinobiAbility.ASH_STEP, ShinobiAbility.CRIMSON_BLOSSOM_SLASH))
            ?: setOf(ShinobiAbility.ASH_STEP, ShinobiAbility.CRIMSON_BLOSSOM_SLASH)

        val armor = prefs[Keys.EQUIPPED_ARMOR]?.let { n ->
            ArmorColorPreset.entries.firstOrNull { it.name == n }
        } ?: ArmorColorPreset.OBSIDIAN_ASH

        val unlockedArmors = prefs[Keys.UNLOCKED_ARMORS]?.mapNotNull { n ->
            ArmorColorPreset.entries.firstOrNull { it.name == n }
        }?.toSet()?.plus(ArmorColorPreset.OBSIDIAN_ASH) ?: setOf(ArmorColorPreset.OBSIDIAN_ASH)

        ArmoryState(
            gold = prefs[Keys.GOLD] ?: 250,
            equippedWeapon = weapon,
            unlockedWeapons = unlockedWeapons,
            equippedAbility1 = ab1,
            equippedAbility2 = ab2,
            unlockedAbilities = unlockedAbilities,
            equippedArmorColor = armor,
            unlockedArmorColors = unlockedArmors,
            playerName = prefs[Keys.PLAYER_NAME]?.takeIf { it.isNotBlank() } ?: "Ash Ronin",
            maxUnlockedStage = (prefs[Keys.MAX_UNLOCKED_STAGE] ?: 1).coerceIn(1, 10)
        )
    }

    suspend fun awardGold(amount: Int) {
        if (amount <= 0) return
        context.armoryDataStore.edit { prefs ->
            val current = prefs[Keys.GOLD] ?: 250
            prefs[Keys.GOLD] = (current + amount).coerceAtLeast(0)
        }
    }

    suspend fun unlockForestStage(stage: Int) {
        val clamped = stage.coerceIn(1, 10)
        context.armoryDataStore.edit { prefs ->
            val current = prefs[Keys.MAX_UNLOCKED_STAGE] ?: 1
            if (clamped > current) {
                prefs[Keys.MAX_UNLOCKED_STAGE] = clamped
            }
        }
    }

    suspend fun unlockOrEquipWeapon(weapon: WeaponType): Boolean {
        var success = false
        context.armoryDataStore.edit { prefs ->
            val unlocked = (prefs[Keys.UNLOCKED_WEAPONS] ?: setOf(WeaponType.MORTAL_KATANA.name)).toMutableSet()
            val gold = prefs[Keys.GOLD] ?: 250
            if (weapon.name in unlocked) {
                prefs[Keys.EQUIPPED_WEAPON] = weapon.name
                success = true
            } else if (gold >= weapon.costGold) {
                prefs[Keys.GOLD] = gold - weapon.costGold
                unlocked.add(weapon.name)
                prefs[Keys.UNLOCKED_WEAPONS] = unlocked
                prefs[Keys.EQUIPPED_WEAPON] = weapon.name
                success = true
            }
        }
        return success
    }

    suspend fun unlockOrEquipAbility(ability: ShinobiAbility, slotIndex: Int): Boolean {
        var success = false
        context.armoryDataStore.edit { prefs ->
            val unlocked = (prefs[Keys.UNLOCKED_ABILITIES] ?: setOf(
                ShinobiAbility.ASH_STEP.name,
                ShinobiAbility.CRIMSON_BLOSSOM_SLASH.name
            )).toMutableSet()
            val gold = prefs[Keys.GOLD] ?: 250
            val ready = if (ability.name in unlocked) {
                true
            } else if (gold >= ability.costGold) {
                prefs[Keys.GOLD] = gold - ability.costGold
                unlocked.add(ability.name)
                prefs[Keys.UNLOCKED_ABILITIES] = unlocked
                true
            } else {
                false
            }
            if (ready) {
                val cur1 = prefs[Keys.EQUIPPED_ABILITY_1] ?: ShinobiAbility.CRIMSON_BLOSSOM_SLASH.name
                val cur2 = prefs[Keys.EQUIPPED_ABILITY_2] ?: ShinobiAbility.ASH_STEP.name
                if (slotIndex == 1) {
                    if (cur2 == ability.name) prefs[Keys.EQUIPPED_ABILITY_2] = cur1
                    prefs[Keys.EQUIPPED_ABILITY_1] = ability.name
                } else {
                    if (cur1 == ability.name) prefs[Keys.EQUIPPED_ABILITY_1] = cur2
                    prefs[Keys.EQUIPPED_ABILITY_2] = ability.name
                }
                success = true
            }
        }
        return success
    }

    suspend fun unlockOrEquipArmor(color: ArmorColorPreset): Boolean {
        var success = false
        context.armoryDataStore.edit { prefs ->
            val unlocked = (prefs[Keys.UNLOCKED_ARMORS] ?: setOf(ArmorColorPreset.OBSIDIAN_ASH.name)).toMutableSet()
            val gold = prefs[Keys.GOLD] ?: 250
            if (color.name in unlocked) {
                prefs[Keys.EQUIPPED_ARMOR] = color.name
                success = true
            } else if (gold >= color.costGold) {
                prefs[Keys.GOLD] = gold - color.costGold
                unlocked.add(color.name)
                prefs[Keys.UNLOCKED_ARMORS] = unlocked
                prefs[Keys.EQUIPPED_ARMOR] = color.name
                success = true
            }
        }
        return success
    }
}
