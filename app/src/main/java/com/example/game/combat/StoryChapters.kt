package com.example.game.combat

import com.example.R

data class DialogueLine(
    val speaker: String,
    val role: String,
    val line: String
)

enum class EnemyArchetype(
    val chapter: Int,
    val chapterTitle: String,
    val displayName: String,
    val title: String,
    val maxHp: Float,
    val maxPosture: Float,
    val scale: Float,
    val bladeLength: Float,
    val hasHorns: Boolean,
    val isTengu: Boolean,
    val hasShield: Boolean,
    val hasDualBlades: Boolean,
    val hasNaginata: Boolean,
    val hasTwoPhases: Boolean,
    val illustrationRes: Int,
    val dialogue: List<DialogueLine>
) {
    GENERAL_KUROSAWA(
        chapter = 1,
        chapterTitle = "CHAPTER I — THE ASH-FALLEN FOREST",
        displayName = "GENERAL KUROSAWA",
        title = "Armored Shrine Commander",
        maxHp = 140f,
        maxPosture = 100f,
        scale = 1.08f,
        bladeLength = 1.24f,
        hasHorns = false,
        isTengu = false,
        hasShield = true,
        hasDualBlades = false,
        hasNaginata = false,
        hasTwoPhases = false,
        illustrationRes = R.drawable.img_ch1_gate,
        dialogue = listOf(
            DialogueLine(
                speaker = "NARRATOR",
                role = "Chronicle of the Ash Curse",
                line = "Beneath a pale moon, the Ash Curse crawls up the mountain shrines—turning iron cold and oaths to soot."
            ),
            DialogueLine(
                speaker = "GENERAL KUROSAWA",
                role = "Armored Shrine Commander",
                line = "Halt, wandering Ronin. None pass the Ash-Fallen Gate unless their blade can withstand the weight of iron."
            ),
            DialogueLine(
                speaker = "RONIN",
                role = "Bearer of the Crimson Scarf",
                line = "Stand aside, Commander. Your shield will crack before my resolve does."
            )
        )
    ),
    KAZE_THE_TENGU(
        chapter = 2,
        chapterTitle = "CHAPTER II — STORM-SWEPT BAMBOO GROVE",
        displayName = "KAZE THE TENGU",
        title = "Twin-Blade Storm Assassin",
        maxHp = 175f,
        maxPosture = 120f,
        scale = 1.04f,
        bladeLength = 1.15f,
        hasHorns = false,
        isTengu = true,
        hasShield = false,
        hasDualBlades = true,
        hasNaginata = false,
        hasTwoPhases = false,
        illustrationRes = R.drawable.img_ch2_bamboo,
        dialogue = listOf(
            DialogueLine(
                speaker = "NARRATOR",
                role = "Storm on the Ridge",
                line = "Beyond the gate, rain lashes the bamboo grove. Shadows flicker between lightning strikes where the Tengu hunts."
            ),
            DialogueLine(
                speaker = "KAZE THE TENGU",
                role = "Twin-Blade Storm Assassin",
                line = "You carry the scent of ash and blood, stranger. Can your eyes follow twin steel through storm smoke?"
            ),
            DialogueLine(
                speaker = "RONIN",
                role = "Bearer of the Crimson Scarf",
                line = "Even the fastest wind breaks against a steady edge."
            )
        )
    ),
    LADY_KAEDE(
        chapter = 3,
        chapterTitle = "CHAPTER III — THE BURNING PAGODA",
        displayName = "LADY KAEDE OF THE CINDER",
        title = "Naginata Keeper of Embers",
        maxHp = 210f,
        maxPosture = 135f,
        scale = 1.04f,
        bladeLength = 1.82f,
        hasHorns = true,
        isTengu = false,
        hasShield = false,
        hasDualBlades = false,
        hasNaginata = true,
        hasTwoPhases = false,
        illustrationRes = R.drawable.img_ch3_pagoda,
        dialogue = listOf(
            DialogueLine(
                speaker = "NARRATOR",
                role = "The Cinder Sanctum",
                line = "At the summit's outer tier, the ancient pagoda burns without turning to timber—fed by Lady Kaede's undying flame."
            ),
            DialogueLine(
                speaker = "LADY KAEDE",
                role = "Naginata Keeper of Embers",
                line = "Better to burn in purified fire than rot beneath the Shogun's Ash Curse. Leap my flames—or kneel!"
            ),
            DialogueLine(
                speaker = "RONIN",
                role = "Bearer of the Crimson Scarf",
                line = "Then I will cut the ember from your polearm and end this vigil."
            )
        )
    ),
    LORD_AKUMA(
        chapter = 4,
        chapterTitle = "CHAPTER IV — THRONE OF THE ECLIPSE SHOGUN",
        displayName = "LORD AKUMA",
        title = "Corrupted Eclipse Shogun",
        maxHp = 230f,
        maxPosture = 155f,
        scale = 1.32f,
        bladeLength = 2.05f,
        hasHorns = true,
        isTengu = false,
        hasShield = false,
        hasDualBlades = false,
        hasNaginata = false,
        hasTwoPhases = true,
        illustrationRes = R.drawable.img_ch4_eclipse,
        dialogue = listOf(
            DialogueLine(
                speaker = "NARRATOR",
                role = "The Lunar Eclipse",
                line = "Above the obsidian dais, the moon bleeds crimson. From the throne rises Lord Akuma—source of the Ash Curse."
            ),
            DialogueLine(
                speaker = "LORD AKUMA",
                role = "Corrupted Eclipse Shogun",
                line = "A nameless blade dares climb my mountain? My cursed odachi has severed legends—and twice shall you fall!"
            ),
            DialogueLine(
                speaker = "RONIN",
                role = "Bearer of the Crimson Scarf",
                line = "One strike for the fallen shrines. One strike to break the eclipse."
            )
        )
    );

    companion object {
        fun forChapter(chapter: Int): EnemyArchetype =
            entries.firstOrNull { it.chapter == chapter } ?: GENERAL_KUROSAWA
    }
}

data class ForestStageSpec(
    val stage: Int,
    val title: String,
    val subtitle: String,
    val waveSizes: List<Int>,
    val speedMult: Float,
    val aggressionMult: Float,
    val enemyHp: Float,
    val enemyPosture: Float,
    val isBossStage: Boolean = false,
    val goldReward: Int
)

object ForestStages {
    val chapter1Stages: List<ForestStageSpec> = listOf(
        ForestStageSpec(1, "STAGE 1 — SAKURA GATE", "Lone Shadow Scout & Twin Ambush", listOf(1, 2), 0.90f, 0.80f, 65f, 55f, false, 90),
        ForestStageSpec(2, "STAGE 2 — MOSS STEPPING STONES", "Patrol in the Moonlit Mist", listOf(2, 2), 0.96f, 0.90f, 72f, 60f, false, 110),
        ForestStageSpec(3, "STAGE 3 — PETAL DRIFT PATH", "Swift Shinobi Flankers", listOf(2, 2), 1.02f, 0.98f, 78f, 66f, false, 125),
        ForestStageSpec(4, "STAGE 4 — LANTERN CROSSING", "Rising Steel Aggression", listOf(2, 3), 1.08f, 1.06f, 84f, 72f, false, 140),
        ForestStageSpec(5, "STAGE 5 — SHADOW GROVE", "Deep Forest Ambush Wave", listOf(2, 3), 1.14f, 1.14f, 92f, 78f, false, 175),
        ForestStageSpec(6, "STAGE 6 — WEEPING CHERRY RIDGE", "Coordinated Blade Combos", listOf(3, 3), 1.20f, 1.22f, 98f, 84f, false, 195),
        ForestStageSpec(7, "STAGE 7 — ASH-STAINED TORII", "Three-Wave Shinobi Gauntlet", listOf(2, 3, 3), 1.25f, 1.28f, 104f, 90f, false, 220),
        ForestStageSpec(8, "STAGE 8 — ECLIPSED BOUGHS", "Relentless Night Stalkers", listOf(3, 3, 3), 1.30f, 1.36f, 110f, 96f, false, 250),
        ForestStageSpec(9, "STAGE 9 — SANCTUM APPROACH", "Vanguard Before the Throne", listOf(3, 4, 4), 1.36f, 1.44f, 118f, 102f, false, 300),
        ForestStageSpec(10, "STAGE 10 — CORRUPTED WARLORD", "2-Phase Boss • Unblockable Slams", listOf(1), 1.18f, 1.40f, 225f, 155f, true, 500)
    )

    fun forStage(stage: Int): ForestStageSpec =
        chapter1Stages.getOrElse((stage - 1).coerceIn(0, chapter1Stages.lastIndex)) { chapter1Stages.first() }
}

enum class MangaCutsceneMilestone {
    BEFORE_STAGE_1,
    BEFORE_STAGE_5,
    BEFORE_STAGE_10,
    AFTER_STAGE_10
}

enum class MangaPanelArt {
    RONIN_SILHOUETTE,
    NINJA_EYES_MIST,
    BLADE_DRAW_SLASH,
    SAKURA_AMBUSH,
    WARLORD_HORNS,
    CLASH_SPARKS,
    ECLIPSE_CLEARED
}

data class MangaCutscenePanel(
    val panelNumber: Int,
    val title: String,
    val kanjiSfx: String,
    val speaker: String,
    val caption: String,
    val art: MangaPanelArt
)

object MangaCutscenes {
    fun forMilestone(milestone: MangaCutsceneMilestone): List<MangaCutscenePanel> = when (milestone) {
        MangaCutsceneMilestone.BEFORE_STAGE_1 -> listOf(
            MangaCutscenePanel(
                1,
                "ACT I — THE ASH-FALLEN FOREST",
                "ゴゴゴ...",
                "NARRATOR",
                "Moonlight bleeds through weeping sakura trees. Beneath drifting ash, ancient steel awakens.",
                MangaPanelArt.RONIN_SILHOUETTE
            ),
            MangaCutscenePanel(
                2,
                "EYES IN THE MIST",
                "ヒュッ!",
                "SHADOW NINJA",
                "Crimson eyes flare behind black masks. None climb toward the Warlord's sanctum alive.",
                MangaPanelArt.NINJA_EYES_MIST
            ),
            MangaCutscenePanel(
                3,
                "UNSHEATHE",
                "シャキーン!",
                "RONIN",
                "Stay sharp—deflect incoming steel and step-dodge at the final heartbeat to slow time itself.",
                MangaPanelArt.BLADE_DRAW_SLASH
            )
        )
        MangaCutsceneMilestone.BEFORE_STAGE_5 -> listOf(
            MangaCutscenePanel(
                1,
                "THE SHADOW GROVE",
                "ザワ...",
                "NARRATOR",
                "Halfway through the forest, petals turn crimson with soot. The Shadow Clan closes the circle.",
                MangaPanelArt.SAKURA_AMBUSH
            ),
            MangaCutscenePanel(
                2,
                "SURROUNDED",
                "シュバッ!",
                "SHADOW VANGUARD",
                "One blade is a duel. Three blades in the dark are an execution!",
                MangaPanelArt.NINJA_EYES_MIST
            ),
            MangaCutscenePanel(
                3,
                "NO STEP BACKWARD",
                "斬!!",
                "RONIN",
                "Let them come. My scarf only remembers forward.",
                MangaPanelArt.CLASH_SPARKS
            )
        )
        MangaCutsceneMilestone.BEFORE_STAGE_10 -> listOf(
            MangaCutscenePanel(
                1,
                "THRESHOLDS OF CORRUPTION",
                "ドドド...",
                "NARRATOR",
                "At the forest's heart, towering golden horns pierce the mist. Embers swirl around cursed iron.",
                MangaPanelArt.WARLORD_HORNS
            ),
            MangaCutscenePanel(
                2,
                "THE CORRUPTED WARLORD",
                "ギラリ!",
                "CORRUPTED WARLORD",
                "You felled my shinobi? Come then—my blade carries two lives of wrath and earth-shattering slams!",
                MangaPanelArt.CLASH_SPARKS
            ),
            MangaCutscenePanel(
                3,
                "FINAL VOW OF CHAPTER I",
                "覚悟!",
                "RONIN",
                "Deflect the storm, break his posture twice, and sever the curse from this forest.",
                MangaPanelArt.BLADE_DRAW_SLASH
            )
        )
        MangaCutsceneMilestone.AFTER_STAGE_10 -> listOf(
            MangaCutscenePanel(
                1,
                "STILLNESS RETURNS",
                "パキィン!",
                "NARRATOR",
                "The Warlord's Oni helm splits in two. Dark ash scatters into the night wind.",
                MangaPanelArt.CLASH_SPARKS
            ),
            MangaCutscenePanel(
                2,
                "UNDER PURE MOONLIGHT",
                "ヒラヒラ...",
                "RONIN",
                "The first shrine forest breathes again—yet heavier shadows gather in Chapters II, III, and IV.",
                MangaPanelArt.ECLIPSE_CLEARED
            ),
            MangaCutscenePanel(
                3,
                "CHAPTER I CONQUERED",
                "完!",
                "CHRONICLER",
                "Forge stronger blades in the Dojo Armory or challenge friends online while the next chapters awaken.",
                MangaPanelArt.RONIN_SILHOUETTE
            )
        )
    }
}
