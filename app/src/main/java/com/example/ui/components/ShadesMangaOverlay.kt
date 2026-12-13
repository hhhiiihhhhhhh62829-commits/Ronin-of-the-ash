package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.combat.GameHudState
import com.example.game.combat.MangaCutsceneMilestone
import com.example.game.combat.MangaPanelArt
import com.example.ui.theme.AshParchment
import com.example.ui.theme.CrimsonLacquer
import com.example.ui.theme.MistSilver
import com.example.ui.theme.PostureGold
import kotlin.math.cos
import kotlin.math.sin

/**
 * 'Shades'-inspired black-and-white Japanese ink manga comic panel cutscene viewer
 * with bold ink frames, diagonal speedlines, crimson accents, and kanji SFX.
 */
@Composable
fun ShadesMangaOverlay(
    state: GameHudState,
    onNextPanel: () -> Unit,
    onSkip: () -> Unit
) {
    BackHandler { onSkip() }

    val panel = state.mangaPanels.getOrNull(state.mangaPanelIndex) ?: return
    val isLast = state.mangaPanelIndex + 1 >= state.mangaPanels.size

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07080B))
            .clickable(onClick = onNextPanel)
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top manga comic gutter header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "CHAPTER I • STAGE ${state.currentStage}",
                        style = MaterialTheme.typography.labelMedium,
                        color = CrimsonLacquer
                    )
                    Text(
                        text = "PANEL ${state.mangaPanelIndex + 1} / ${state.mangaPanels.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MistSilver
                    )
                }

                OutlinedButton(
                    onClick = onSkip,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("btn_manga_skip")
                ) {
                    Text("SKIP CUTSCENE", style = MaterialTheme.typography.labelSmall, color = MistSilver)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Main Split Manga Panel Layout
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Left: High-contrast Black-and-White Ink Manga Art Frame with Crimson Accents
                Box(
                    modifier = Modifier
                        .weight(1.35f)
                        .fillMaxHeight()
                        .background(Color(0xFFECE6D8))
                        .border(4.dp, Color(0xFF050608))
                        .padding(6.dp)
                        .border(2.dp, Color(0xFF14161D))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawMangaArt(panel.art)
                    }

                    // Kanji SFX Stamp
                    Text(
                        text = panel.kanjiSfx,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Black,
                        color = CrimsonLacquer,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .background(Color(0xEE090A0F))
                            .border(2.dp, CrimsonLacquer)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )

                    // Panel Title ribbon
                    Text(
                        text = panel.title,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                        color = AshParchment,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .background(Color(0xEE08090D))
                            .border(1.5.dp, AshParchment.copy(alpha = 0.7f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                // Right: Ink Speech Box & Action Controls
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(Color(0xFF11131B))
                        .border(4.dp, Color(0xFFECE6D8))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .background(CrimsonLacquer)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = panel.speaker,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                                color = AshParchment
                            )
                        }

                        Text(
                            text = panel.caption,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 16.sp,
                                lineHeight = 23.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = AshParchment
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Comic panel progress dots
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (i in state.mangaPanels.indices) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(4.dp)
                                        .background(if (i <= state.mangaPanelIndex) CrimsonLacquer else Color(0xFF2D3240))
                                )
                            }
                        }

                        val nextText = when {
                            !isLast -> "NEXT PANEL"
                            state.mangaMilestone == MangaCutsceneMilestone.AFTER_STAGE_10 -> "COMPLETE CHAPTER I"
                            else -> "DRAW BLADE"
                        }

                        Button(
                            onClick = onNextPanel,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isLast) CrimsonLacquer else PostureGold,
                                contentColor = if (isLast) AshParchment else Color(0xFF0A0B0F)
                            ),
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .testTag("btn_manga_next")
                        ) {
                            Text(
                                text = nextText,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawMangaArt(art: MangaPanelArt) {
    val w = size.width
    val h = size.height
    val ink = Color(0xFF0B0C10)
    val crimson = Color(0xFFC81E2B)
    val paper = Color(0xFFEBE4D3)

    // Paper & dark ink wash sky
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF151822), Color(0xFF454957), paper)
        )
    )

    // Manga halftone / diagonal speedlines
    for (i in 0..22) {
        val t = i / 22f
        drawLine(
            color = ink.copy(alpha = 0.16f),
            start = Offset(w * (t * 1.3f - 0.15f), 0f),
            end = Offset(w * (t * 0.9f), h),
            strokeWidth = if (i % 4 == 0) 3.5f else 1.5f
        )
    }

    when (art) {
        MangaPanelArt.RONIN_SILHOUETTE, MangaPanelArt.ECLIPSE_CLEARED -> {
            // Pale/Crimson moon backdrop
            drawCircle(
                color = if (art == MangaPanelArt.ECLIPSE_CLEARED) paper else crimson.copy(alpha = 0.85f),
                radius = h * 0.30f,
                center = Offset(w * 0.56f, h * 0.42f)
            )
            // Ronin silhouette + Kasa conical hat + fluttering scarf
            drawCircle(color = ink, radius = h * 0.12f, center = Offset(w * 0.44f, h * 0.52f))
            val hat = Path().apply {
                moveTo(w * 0.25f, h * 0.42f)
                lineTo(w * 0.44f, h * 0.29f)
                lineTo(w * 0.63f, h * 0.42f)
                close()
            }
            drawPath(hat, ink)
            val cloak = Path().apply {
                moveTo(w * 0.36f, h * 0.55f)
                lineTo(w * 0.52f, h * 0.55f)
                lineTo(w * 0.62f, h)
                lineTo(w * 0.28f, h)
                close()
            }
            drawPath(cloak, ink)
            // Crimson scarf
            val scarf = Path().apply {
                moveTo(w * 0.40f, h * 0.52f)
                lineTo(w * 0.14f, h * 0.64f)
                lineTo(w * 0.19f, h * 0.72f)
                lineTo(w * 0.45f, h * 0.58f)
                close()
            }
            drawPath(scarf, crimson)
        }

        MangaPanelArt.NINJA_EYES_MIST -> {
            drawRect(color = ink.copy(alpha = 0.88f))
            // Radial burst behind eyes
            for (a in 0..15) {
                val ang = (a / 16.0) * 6.283
                drawLine(
                    color = paper.copy(alpha = 0.24f),
                    start = Offset(w * 0.5f, h * 0.5f),
                    end = Offset((w * 0.5f + cos(ang) * w).toFloat(), (h * 0.5f + sin(ang) * h).toFloat()),
                    strokeWidth = 3f
                )
            }
            // Shadow cowl & glowing crimson eyes
            drawRect(color = ink, topLeft = Offset(w * 0.22f, h * 0.28f), size = Size(w * 0.56f, h * 0.44f))
            drawLine(crimson, Offset(w * 0.34f, h * 0.46f), Offset(w * 0.46f, h * 0.50f), strokeWidth = 10f, cap = StrokeCap.Round)
            drawLine(crimson, Offset(w * 0.66f, h * 0.46f), Offset(w * 0.54f, h * 0.50f), strokeWidth = 10f, cap = StrokeCap.Round)
        }

        MangaPanelArt.BLADE_DRAW_SLASH, MangaPanelArt.CLASH_SPARKS -> {
            drawRect(color = ink.copy(alpha = 0.92f))
            // Diagonal katana flash across the entire panel
            drawLine(paper, Offset(w * 0.06f, h * 0.84f), Offset(w * 0.94f, h * 0.16f), strokeWidth = 18f, cap = StrokeCap.Round)
            drawLine(crimson, Offset(w * 0.08f, h * 0.80f), Offset(w * 0.92f, h * 0.12f), strokeWidth = 7f, cap = StrokeCap.Round)
            // Spark rays
            val cx = w * 0.52f
            val cy = h * 0.48f
            for (k in 0..10) {
                val ang = k * 0.62
                drawLine(
                    color = if (k % 2 == 0) paper else crimson,
                    start = Offset(cx, cy),
                    end = Offset((cx + cos(ang) * h * 0.42f).toFloat(), (cy + sin(ang) * h * 0.42f).toFloat()),
                    strokeWidth = 4f
                )
            }
        }

        MangaPanelArt.SAKURA_AMBUSH -> {
            // Black sakura bough & crimson falling petals
            drawLine(ink, Offset(0f, h * 0.28f), Offset(w * 0.72f, h * 0.16f), strokeWidth = 18f)
            drawLine(ink, Offset(w * 0.35f, h * 0.22f), Offset(w * 0.65f, h * 0.42f), strokeWidth = 10f)
            for (p in 0..18) {
                val px = ((p * 73) % 100) / 100f * w
                val py = ((p * 41) % 100) / 100f * h
                drawOval(
                    color = if (p % 3 == 0) crimson else paper,
                    topLeft = Offset(px, py),
                    size = Size(14f, 8f)
                )
            }
            // Three ninja silhouettes in mist
            for (n in 0..2) {
                val nx = w * (0.24f + n * 0.26f)
                drawCircle(ink, radius = h * 0.09f, center = Offset(nx, h * 0.62f))
                drawRect(ink, topLeft = Offset(nx - w * 0.06f, h * 0.68f), size = Size(w * 0.12f, h * 0.32f))
            }
        }

        MangaPanelArt.WARLORD_HORNS -> {
            drawRect(color = ink.copy(alpha = 0.9f))
            drawCircle(crimson.copy(alpha = 0.45f), radius = h * 0.34f, center = Offset(w * 0.5f, h * 0.48f))
            // Towering Oni Helmet & Golden/Crimson Horns
            drawCircle(ink, radius = h * 0.22f, center = Offset(w * 0.5f, h * 0.60f))
            drawArc(
                color = crimson,
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(w * 0.24f, h * 0.14f),
                size = Size(w * 0.52f, h * 0.52f),
                style = Stroke(width = 16f, cap = StrokeCap.Round)
            )
            drawLine(crimson, Offset(w * 0.39f, h * 0.58f), Offset(w * 0.47f, h * 0.62f), strokeWidth = 9f)
            drawLine(crimson, Offset(w * 0.61f, h * 0.58f), Offset(w * 0.53f, h * 0.62f), strokeWidth = 9f)
        }
    }
}
