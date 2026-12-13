package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.armory.ArmoryState
import com.example.game.armory.ArmorColorPreset
import com.example.game.armory.ShinobiAbility
import com.example.game.armory.WeaponType
import com.example.ui.theme.AshObsidian
import com.example.ui.theme.AshParchment
import com.example.ui.theme.CrimsonLacquer
import com.example.ui.theme.EmberAmber
import com.example.ui.theme.HudGlass
import com.example.ui.theme.MistSilver
import com.example.ui.theme.PostureGold

@Composable
fun DojoArmoryOverlay(
    armory: ArmoryState,
    onSelectWeapon: (WeaponType) -> Unit,
    onSelectAbility: (ShinobiAbility, Int) -> Unit,
    onSelectArmorColor: (ArmorColorPreset) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    var activeTab by remember { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xEE080A10), Color(0xF50B0E16))
                )
            )
            .padding(horizontal = 24.dp, vertical = 14.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: Back, Title, Tab Switcher, Gold Balance
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(HudGlass)
                            .border(1.dp, MistSilver.copy(alpha = 0.25f), CircleShape)
                            .testTag("btn_armory_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to shrine menu",
                            tint = AshParchment
                        )
                    }
                    Column {
                        Text(
                            text = "DOJO ARMORY & SHINOBI ARTS",
                            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 19.sp),
                            color = AshParchment
                        )
                        Text(
                            text = "Earn Gold from Story Chapters & Online Duels to forge blades & arts",
                            style = MaterialTheme.typography.labelSmall,
                            color = MistSilver
                        )
                    }
                }

                // Gold Wallet Pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xCC241C0F))
                        .border(1.2.dp, PostureGold.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = PostureGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${armory.gold} GOLD",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                        color = PostureGold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Category Tabs
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ArmoryTabButton("WEAPONS (3)", selected = activeTab == 0, testTag = "tab_weapons") { activeTab = 0 }
                ArmoryTabButton("SHINOBI ARTS (2 SLOTS)", selected = activeTab == 1, testTag = "tab_abilities") { activeTab = 1 }
                ArmoryTabButton("ARMOR LACQUER", selected = activeTab == 2, testTag = "tab_armor") { activeTab = 2 }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Content body
            when (activeTab) {
                0 -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(WeaponType.entries) { weapon ->
                            val unlocked = weapon in armory.unlockedWeapons
                            val equipped = weapon == armory.equippedWeapon
                            val canAfford = armory.gold >= weapon.costGold
                            val accent = Color(weapon.accentHex)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (equipped) Color(0xDD1A151B) else HudGlass)
                                    .border(
                                        width = if (equipped) 1.5.dp else 1.dp,
                                        color = if (equipped) accent else MistSilver.copy(alpha = 0.25f),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 14.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = weapon.displayName.uppercase(),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = accent
                                        )
                                        Text(
                                            text = "${weapon.maxComboHits}-HIT COMBO • ${
                                                if (weapon.isDualWield) "DUAL WIELD"
                                                else if (weapon.guardBreakBonus) "GUARD BREAK"
                                                else "BALANCED"
                                            }",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MistSilver.copy(alpha = 0.8f)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = weapon.subtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = AshParchment.copy(alpha = 0.88f)
                                    )
                                }

                                Button(
                                    onClick = { onSelectWeapon(weapon) },
                                    enabled = equipped || unlocked || canAfford,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = when {
                                            equipped -> Color(0xFF2E3748)
                                            unlocked -> CrimsonLacquer
                                            canAfford -> EmberAmber
                                            else -> Color(0xFF1F232C)
                                        },
                                        contentColor = AshParchment
                                    ),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("btn_weapon_${weapon.name.lowercase()}")
                                ) {
                                    if (equipped) {
                                        Icon(Icons.Rounded.Check, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("EQUIPPED", style = MaterialTheme.typography.labelMedium)
                                    } else if (unlocked) {
                                        Text("EQUIP", style = MaterialTheme.typography.labelMedium)
                                    } else {
                                        Icon(Icons.Rounded.Lock, null, Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("${weapon.costGold} GOLD", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Equipped summary row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xAA161A24))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ACTIVE SLOTS (2 PER FIGHT):",
                                style = MaterialTheme.typography.labelSmall,
                                color = PostureGold
                            )
                            Text(
                                text = "SLOT 1: ${armory.equippedAbility1.displayName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(armory.equippedAbility1.accentHex)
                            )
                            Text(
                                text = "SLOT 2: ${armory.equippedAbility2.displayName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(armory.equippedAbility2.accentHex)
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(ShinobiAbility.entries) { ability ->
                                val unlocked = ability in armory.unlockedAbilities
                                val inSlot1 = armory.equippedAbility1 == ability
                                val inSlot2 = armory.equippedAbility2 == ability
                                val canAfford = armory.gold >= ability.costGold
                                val accent = Color(ability.accentHex)

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (inSlot1 || inSlot2) Color(0xDD1A151B) else HudGlass)
                                        .border(
                                            width = if (inSlot1 || inSlot2) 1.5.dp else 1.dp,
                                            color = if (inSlot1 || inSlot2) accent else MistSilver.copy(alpha = 0.25f),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = ability.displayName.uppercase(),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = accent
                                            )
                                            Text(
                                                text = "CD ${ability.cooldownSec.toInt()}s • 1 SPIRIT",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MistSilver.copy(alpha = 0.78f)
                                            )
                                        }
                                        Text(
                                            text = ability.subtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = AshParchment.copy(alpha = 0.88f)
                                        )
                                    }

                                    if (unlocked) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = { onSelectAbility(ability, 1) },
                                                shape = RoundedCornerShape(6.dp),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("btn_ab1_${ability.name.lowercase()}")
                                            ) {
                                                Text(
                                                    text = if (inSlot1) "SLOT 1 ✓" else "SET SLOT 1",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (inSlot1) PostureGold else AshParchment
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = { onSelectAbility(ability, 2) },
                                                shape = RoundedCornerShape(6.dp),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("btn_ab2_${ability.name.lowercase()}")
                                            ) {
                                                Text(
                                                    text = if (inSlot2) "SLOT 2 ✓" else "SET SLOT 2",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (inSlot2) PostureGold else AshParchment
                                                )
                                            }
                                        }
                                    } else {
                                        Button(
                                            onClick = { onSelectAbility(ability, 2) },
                                            enabled = canAfford,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (canAfford) EmberAmber else Color(0xFF1F232C),
                                                contentColor = AshParchment
                                            ),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("btn_unlock_${ability.name.lowercase()}")
                                        ) {
                                            Icon(Icons.Rounded.Lock, null, Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("UNLOCK ${ability.costGold}G", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(ArmorColorPreset.entries) { colorPreset ->
                            val unlocked = colorPreset in armory.unlockedArmorColors
                            val equipped = colorPreset == armory.equippedArmorColor
                            val canAfford = armory.gold >= colorPreset.costGold

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (equipped) Color(0xDD1A151B) else HudGlass)
                                    .border(
                                        width = if (equipped) 1.5.dp else 1.dp,
                                        color = if (equipped) PostureGold else MistSilver.copy(alpha = 0.25f),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(colorPreset.toComposeColor())
                                            .border(1.5.dp, AshParchment.copy(alpha = 0.7f), CircleShape)
                                    )
                                    Column {
                                        Text(
                                            text = colorPreset.displayName.uppercase(),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = AshParchment
                                        )
                                        Text(
                                            text = "Custom armor lacquer & dynamic cloak dye for Story & 1v1 Duels",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MistSilver
                                        )
                                    }
                                }

                                Button(
                                    onClick = { onSelectArmorColor(colorPreset) },
                                    enabled = equipped || unlocked || canAfford,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = when {
                                            equipped -> Color(0xFF2E3748)
                                            unlocked -> CrimsonLacquer
                                            canAfford -> EmberAmber
                                            else -> Color(0xFF1F232C)
                                        },
                                        contentColor = AshParchment
                                    ),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("btn_armor_${colorPreset.name.lowercase()}")
                                ) {
                                    Text(
                                        text = when {
                                            equipped -> "EQUIPPED"
                                            unlocked -> "EQUIP"
                                            else -> "${colorPreset.costGold} GOLD"
                                        },
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArmoryTabButton(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) CrimsonLacquer else HudGlass)
            .border(
                width = 1.dp,
                color = if (selected) AshParchment else MistSilver.copy(alpha = 0.25f),
                shape = RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = AshParchment
        )
    }
}
