package com.happypuppy.puppybounce.sim

/**
 * Handcrafted 5-chapter x 3-wave campaign (15 stages) plus Classic 1984 and Endless configs.
 * Pure Kotlin (zero android.* or com.badlogic.gdx.* imports).
 */
object StageCatalog {
    const val TOTAL_ARCADE_STAGES = 15

    private val ch1Breeds = listOf(PuppyBreed.BISCUIT, PuppyBreed.FLUFFY)
    private val ch2Breeds = listOf(PuppyBreed.BISCUIT, PuppyBreed.FLUFFY, PuppyBreed.CORGI)
    private val classicBreeds = listOf(PuppyBreed.BISCUIT)
    private val allWindows = listOf(0, 1, 2)
    private val allBreeds = listOf(
        PuppyBreed.BISCUIT,
        PuppyBreed.FLUFFY,
        PuppyBreed.CORGI,
        PuppyBreed.PUG,
    )

    val stages: List<StageConfig> = listOf(
        // Chapter 1: Sunny Treehouse Yard
        StageConfig(1, 1, 1, "Sunny Treehouse Yard", "bg_treehouse_yard", 6, 1, 0.92f, 2.35f, ch1Breeds, listOf(1, 2), false),
        StageConfig(2, 1, 2, "Sunny Treehouse Yard", "bg_treehouse_yard", 8, 1, 0.96f, 2.05f, ch1Breeds, listOf(0, 1, 2), false),
        StageConfig(3, 1, 3, "Sunny Treehouse Yard", "bg_treehouse_yard", 10, 1, 1.00f, 1.80f, ch1Breeds, listOf(0, 1, 2), true),
        // Chapter 2: Bakery Balcony
        StageConfig(4, 2, 1, "Bakery Balcony", "bg_bakery_balcony", 9, 1, 1.04f, 1.72f, ch2Breeds, listOf(0, 1, 2), true),
        StageConfig(5, 2, 2, "Bakery Balcony", "bg_bakery_balcony", 11, 1, 1.08f, 1.58f, ch2Breeds, listOf(0, 1, 2), true),
        StageConfig(6, 2, 3, "Bakery Balcony", "bg_bakery_balcony", 13, 1, 1.12f, 1.45f, ch2Breeds, listOf(0, 1, 2), true),
        // Chapter 3: Boardwalk Pier
        StageConfig(7, 3, 1, "Boardwalk Pier", "bg_boardwalk_pier", 11, 2, 1.14f, 1.42f, allBreeds, listOf(0, 1, 2), true),
        StageConfig(8, 3, 2, "Boardwalk Pier", "bg_boardwalk_pier", 13, 2, 1.18f, 1.32f, allBreeds, listOf(0, 1, 2), true),
        StageConfig(9, 3, 3, "Boardwalk Pier", "bg_boardwalk_pier", 15, 2, 1.22f, 1.22f, allBreeds, listOf(0, 1, 2), true),
        // Chapter 4: Starlight Barn
        StageConfig(10, 4, 1, "Starlight Barn", "bg_starlight_barn", 13, 2, 1.24f, 1.18f, allBreeds, listOf(0, 1), true),
        StageConfig(11, 4, 2, "Starlight Barn", "bg_starlight_barn", 15, 2, 1.27f, 1.10f, allBreeds, listOf(0, 1), true),
        StageConfig(12, 4, 3, "Starlight Barn", "bg_starlight_barn", 17, 2, 1.30f, 1.04f, allBreeds, listOf(0, 1, 2), true),
        // Chapter 5: Cloudtop Carnival
        StageConfig(13, 5, 1, "Cloudtop Carnival", "bg_cloudtop_carnival", 15, 3, 1.32f, 1.00f, allBreeds, listOf(0, 1, 2), true),
        StageConfig(14, 5, 2, "Cloudtop Carnival", "bg_cloudtop_carnival", 18, 3, 1.35f, 0.94f, allBreeds, listOf(0, 1, 2), true),
        StageConfig(15, 5, 3, "Cloudtop Carnival", "bg_cloudtop_carnival", 20, 3, 1.38f, 0.88f, allBreeds, listOf(0, 1, 2), true),
    )

    private val classicConfigs: Array<StageConfig> = Array(9) { tier ->
        val speed = 1.05f + tier * 0.055f
        val interval = (1.65f - tier * 0.10f).coerceAtLeast(0.82f)
        StageConfig(
            stageNumber = tier + 1,
            chapter = 1,
            waveInChapter = tier + 1,
            chapterTitle = "Classic 1984",
            backdropId = "bg_treehouse_yard",
            targetPuppies = Int.MAX_VALUE,
            rallyVolleys = 0,
            speedMultiplier = speed,
            baseSpawnInterval = interval,
            allowedBreeds = classicBreeds,
            allowedWindows = allWindows,
            boneEnabled = false,
        )
    }

    private val endlessConfigs: Array<StageConfig> = Array(9) { tier ->
        val chapter = (tier % 5) + 1
        val backdrop = when (chapter) {
            1 -> "bg_treehouse_yard"
            2 -> "bg_bakery_balcony"
            3 -> "bg_boardwalk_pier"
            4 -> "bg_starlight_barn"
            else -> "bg_cloudtop_carnival"
        }
        val speed = 1.00f + tier * 0.045f
        val interval = (1.85f - tier * 0.11f).coerceAtLeast(0.86f)
        StageConfig(
            stageNumber = tier + 1,
            chapter = chapter,
            waveInChapter = 1,
            chapterTitle = "Endless Meadow",
            backdropId = backdrop,
            targetPuppies = Int.MAX_VALUE,
            rallyVolleys = 1 + (tier / 3).coerceAtMost(2),
            speedMultiplier = speed,
            baseSpawnInterval = interval,
            allowedBreeds = allBreeds,
            allowedWindows = allWindows,
            boneEnabled = true,
        )
    }

    fun stageAt(indexZeroBased: Int): StageConfig {
        val clamped = indexZeroBased.coerceIn(0, stages.lastIndex)
        return stages[clamped]
    }

    fun classicConfig(rescuedCount: Int): StageConfig {
        val tier = (rescuedCount / 10).coerceIn(0, classicConfigs.lastIndex)
        return classicConfigs[tier]
    }

    fun endlessConfig(rescuedCount: Int): StageConfig {
        val tier = (rescuedCount / 12).coerceIn(0, endlessConfigs.lastIndex)
        return endlessConfigs[tier]
    }
}
