package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CenterFocusWeak
import androidx.compose.material.icons.rounded.DoubleArrow
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Upgrade
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.armory.ShinobiAbility
import com.example.ui.theme.AshObsidian
import com.example.ui.theme.AshParchment
import com.example.ui.theme.CrimsonLacquer
import com.example.ui.theme.EmberAmber
import com.example.ui.theme.MistSilver
import com.example.ui.theme.PostureGold
import com.example.ui.theme.ShinobiTeal
import kotlin.math.ceil
import kotlin.math.hypot

@Composable
fun VirtualThumbstick(
    onMove: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 136.dp
) {
    val density = LocalDensity.current
    val maxRadiusPx = with(density) { (size / 2 - 22.dp).toPx() }
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    var isActive by remember { mutableStateOf(false) }

    val magnitude = hypot(knobOffset.x, knobOffset.y) / maxRadiusPx.coerceAtLeast(1f)
    val isSprint = magnitude > 0.78f

    Box(
        modifier = modifier
            .size(size)
            .testTag("virtual_thumbstick")
            .semantics { contentDescription = "Movement thumbstick" }
            .pointerInput(maxRadiusPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    isActive = true
                    val center = Offset(this.size.width / 2f, this.size.height / 2f)

                    fun updateFromPos(pos: Offset) {
                        val delta = pos - center
                        val dist = hypot(delta.x, delta.y)
                        val clamped = if (dist > maxRadiusPx) {
                            delta * (maxRadiusPx / dist)
                        } else {
                            delta
                        }
                        knobOffset = clamped
                        onMove(
                            (clamped.x / maxRadiusPx).coerceIn(-1f, 1f),
                            (clamped.y / maxRadiusPx).coerceIn(-1f, 1f)
                        )
                    }

                    updateFromPos(down.position)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            break
                        }
                        change.consume()
                        updateFromPos(change.position)
                    }
                    isActive = false
                    knobOffset = Offset.Zero
                    onMove(0f, 0f)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f - 4f
            // Translucent obsidian base
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x660B0D12), Color(0xAA0B0D12))
                ),
                radius = r
            )
            // Outer rim (glows amber when sprinting)
            drawCircle(
                color = when {
                    isSprint -> EmberAmber.copy(alpha = 0.85f)
                    isActive -> MistSilver.copy(alpha = 0.65f)
                    else -> MistSilver.copy(alpha = 0.28f)
                },
                radius = r,
                style = Stroke(width = if (isSprint) 3.5f else 2.2f)
            )
            // Inner sprint threshold ring
            drawCircle(
                color = MistSilver.copy(alpha = 0.14f),
                radius = r * 0.74f,
                style = Stroke(width = 1.2f)
            )
            // Cardinal notch marks
            val notchDist = r * 0.88f
            val marks = listOf(
                Offset(center.x, center.y - notchDist),
                Offset(center.x, center.y + notchDist),
                Offset(center.x - notchDist, center.y),
                Offset(center.x + notchDist, center.y)
            )
            for (m in marks) {
                drawCircle(color = AshParchment.copy(alpha = 0.35f), radius = 3f, center = m)
            }

            // Movable thumbstick puck
            val puckCenter = center + knobOffset
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (isSprint) EmberAmber else AshParchment.copy(alpha = 0.9f),
                        Color(0xFF2B3140)
                    ),
                    center = puckCenter,
                    radius = 26.dp.toPx()
                ),
                radius = 24.dp.toPx(),
                center = puckCenter
            )
            drawCircle(
                color = if (isSprint) PostureGold else MistSilver.copy(alpha = 0.65f),
                radius = 24.dp.toPx(),
                center = puckCenter,
                style = Stroke(width = 2f)
            )
        }
    }
}

@Composable
fun CombatActionCluster(
    spiritOrbs: Float,
    ability1: ShinobiAbility,
    ability2: ShinobiAbility,
    ability1Cooldown: Float,
    ability2Cooldown: Float,
    canDeathblow: Boolean,
    isDeflecting: Boolean,
    lockedOn: Boolean,
    onLightSlash: () -> Unit,
    onHeavyThrust: () -> Unit,
    onDeflectChanged: (Boolean) -> Unit,
    onStepDodge: () -> Unit,
    onShinobiAbilitySlot: (Int) -> Unit,
    onJumpFlip: () -> Unit,
    onToggleLockOn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ab1Ready = spiritOrbs >= ability1.spiritCost && ability1Cooldown <= 0.05f
    val ab2Ready = spiritOrbs >= ability2.spiritCost && ability2Cooldown <= 0.05f

    Box(
        modifier = modifier.size(width = 296.dp, height = 236.dp),
        contentAlignment = Alignment.BottomEnd
    ) {
        // 1. Light Slash / Deathblow (Primary bottom-right thumb anchor)
        TactileCombatButton(
            label = if (canDeathblow) stringResource(R.string.banner_deathblow) else stringResource(R.string.action_light_slash),
            icon = Icons.Rounded.Bolt,
            size = 76.dp,
            accentColor = if (canDeathblow) CrimsonLacquer else AshParchment,
            fillBrush = Brush.radialGradient(
                colors = if (canDeathblow) {
                    listOf(Color(0xDD9E1C22), Color(0xEE2B0B0E))
                } else {
                    listOf(Color(0xCC252B38), Color(0xEE0D1017))
                }
            ),
            testTag = "btn_light_slash",
            onPress = onLightSlash,
            modifier = Modifier.offset(x = (-6).dp, y = (-4).dp)
        )

        // 2. Deflect / Parry (Large ergonomic button immediately left of Light Slash; supports press + hold guard)
        TactileHoldButton(
            label = stringResource(R.string.action_deflect),
            icon = Icons.Rounded.Shield,
            size = 68.dp,
            accentColor = if (isDeflecting) PostureGold else MistSilver,
            isActive = isDeflecting,
            testTag = "btn_deflect",
            onHoldChanged = onDeflectChanged,
            modifier = Modifier.offset(x = (-92).dp, y = (-12).dp)
        )

        // 3. Step-Dodge (Lower-left of Deflect)
        TactileCombatButton(
            label = stringResource(R.string.action_step_dodge),
            icon = Icons.AutoMirrored.Rounded.DirectionsRun,
            size = 56.dp,
            accentColor = MistSilver,
            fillBrush = Brush.radialGradient(listOf(Color(0xCC1E2430), Color(0xEE0B0D12))),
            testTag = "btn_step_dodge",
            onPress = onStepDodge,
            modifier = Modifier.offset(x = (-174).dp, y = (-6).dp)
        )

        // 4. Heavy Thrust (Arched upper-left of Deflect)
        TactileCombatButton(
            label = stringResource(R.string.action_heavy_thrust),
            icon = Icons.Rounded.DoubleArrow,
            size = 58.dp,
            accentColor = PostureGold,
            fillBrush = Brush.radialGradient(listOf(Color(0xCC28231B), Color(0xEE0D1017))),
            testTag = "btn_heavy_thrust",
            onPress = onHeavyThrust,
            modifier = Modifier.offset(x = (-156).dp, y = (-80).dp)
        )

        // 5a. Equipped Shinobi Art Slot 1 (Above Light Slash)
        val ab1Label = if (ability1Cooldown > 0.05f) "${ceil(ability1Cooldown).toInt()}s" else shortAbilityLabel(ability1)
        val ab1Accent = Color(ability1.accentHex)
        TactileCombatButton(
            label = ab1Label,
            icon = Icons.Rounded.LocalFireDepartment,
            size = 60.dp,
            accentColor = if (ab1Ready) ab1Accent else MistSilver.copy(alpha = 0.35f),
            fillBrush = Brush.radialGradient(
                colors = if (ab1Ready) {
                    listOf(ab1Accent.copy(alpha = 0.35f), Color(0xEE120E14))
                } else {
                    listOf(Color(0x99161922), Color(0xCC0B0D12))
                }
            ),
            enabled = ab1Ready,
            testTag = "btn_shinobi_art",
            onPress = { onShinobiAbilitySlot(1) },
            modifier = Modifier.offset(x = (-10).dp, y = (-92).dp)
        )

        // 5b. Equipped Shinobi Art Slot 2 (Upper-left of Slot 1)
        val ab2Label = if (ability2Cooldown > 0.05f) "${ceil(ability2Cooldown).toInt()}s" else shortAbilityLabel(ability2)
        val ab2Accent = Color(ability2.accentHex)
        TactileCombatButton(
            label = ab2Label,
            icon = Icons.Rounded.Bolt,
            size = 56.dp,
            accentColor = if (ab2Ready) ab2Accent else MistSilver.copy(alpha = 0.35f),
            fillBrush = Brush.radialGradient(
                colors = if (ab2Ready) {
                    listOf(ab2Accent.copy(alpha = 0.35f), Color(0xEE120E14))
                } else {
                    listOf(Color(0x99161922), Color(0xCC0B0D12))
                }
            ),
            enabled = ab2Ready,
            testTag = "btn_shinobi_art_2",
            onPress = { onShinobiAbilitySlot(2) },
            modifier = Modifier.offset(x = (-80).dp, y = (-158).dp)
        )

        // 6. Jump-Flip (Compact acrobatic arc button above center)
        TactileCombatButton(
            label = stringResource(R.string.action_jump),
            icon = Icons.Rounded.Upgrade,
            size = 50.dp,
            accentColor = ShinobiTeal,
            fillBrush = Brush.radialGradient(listOf(Color(0xCC18262B), Color(0xEE0B0D12))),
            testTag = "btn_jump_flip",
            onPress = onJumpFlip,
            modifier = Modifier.offset(x = (-92).dp, y = (-96).dp)
        )

        // 7. Combat Lock-On Toggle (Upper-right corner of cluster)
        TactileCombatButton(
            label = stringResource(R.string.action_lock_on),
            icon = if (lockedOn) Icons.Rounded.CenterFocusStrong else Icons.Rounded.CenterFocusWeak,
            size = 48.dp,
            accentColor = if (lockedOn) PostureGold else MistSilver.copy(alpha = 0.6f),
            fillBrush = Brush.radialGradient(listOf(Color(0xCC1B202B), Color(0xEE0B0D12))),
            testTag = "btn_lock_on",
            onPress = onToggleLockOn,
            modifier = Modifier.offset(x = (-10).dp, y = (-166).dp)
        )
    }
}

private fun shortAbilityLabel(ability: ShinobiAbility): String = when (ability) {
    ShinobiAbility.ASH_STEP -> "ASH STEP"
    ShinobiAbility.CRIMSON_BLOSSOM_SLASH -> "BLOSSOM"
    ShinobiAbility.LIGHTNING_REVERSAL -> "BOLT"
    ShinobiAbility.IRON_LOTUS_PARRY -> "LOTUS"
}

@Composable
private fun TactileCombatButton(
    label: String,
    icon: ImageVector,
    size: Dp,
    accentColor: Color,
    fillBrush: Brush,
    testTag: String,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(stiffness = 650f, dampingRatio = 0.65f),
        label = "btnScale"
    )

    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .clip(CircleShape)
            .background(fillBrush)
            .border(
                width = if (pressed) 2.2.dp else 1.4.dp,
                color = accentColor.copy(alpha = if (enabled) 0.85f else 0.30f),
                shape = CircleShape
            )
            .testTag(testTag)
            .semantics { contentDescription = label }
            .pointerInput(enabled) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    if (enabled) {
                        pressed = true
                        onPress()
                    }
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id }
                        if (ch == null || !ch.pressed) break
                    }
                    pressed = false
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor.copy(alpha = if (enabled) 0.95f else 0.35f),
                modifier = Modifier.size(size * 0.36f)
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                color = AshParchment.copy(alpha = if (enabled) 0.90f else 0.35f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TactileHoldButton(
    label: String,
    icon: ImageVector,
    size: Dp,
    accentColor: Color,
    isActive: Boolean,
    testTag: String,
    onHoldChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed || isActive) 0.92f else 1f,
        animationSpec = spring(stiffness = 700f, dampingRatio = 0.65f),
        label = "deflectScale"
    )

    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = if (pressed || isActive) {
                        listOf(Color(0xDD4D3C1E), Color(0xEE1A140B))
                    } else {
                        listOf(Color(0xCC222834), AshObsidian.copy(alpha = 0.92f))
                    }
                )
            )
            .border(
                width = if (pressed || isActive) 2.2.dp else 1.5.dp,
                color = accentColor.copy(alpha = 0.9f),
                shape = CircleShape
            )
            .testTag(testTag)
            .semantics { contentDescription = label }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    onHoldChanged(true)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id }
                        if (ch == null || !ch.pressed) break
                    }
                    pressed = false
                    onHoldChanged(false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(size * 0.36f)
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                color = AshParchment.copy(alpha = 0.92f),
                maxLines = 1
            )
        }
    }
}
