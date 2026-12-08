package com.example.data.model

import androidx.annotation.DrawableRes
import com.example.R
import kotlin.random.Random

data class WorldInfo(
    val number: Int,
    val name: String,
    val subtitle: String,
    val description: String,
    @DrawableRes val imageRes: Int,
    val levelRange: IntRange,
    val primaryHex: Long,
    val accentHex: Long,
    val isFantastic: Boolean = false
)

data class MonumentSpec(
    val id: String,
    val worldNumber: Int,
    val orderIndex: Int,
    val name: String,
    val architecturalStyle: String,
    val description: String,
    val tier1Cost: Long,
    val tier2Cost: Long,
    val tier3Cost: Long,
    val passiveBonusPerLevel: Long,
    val prevTierMaxBonus: Long = 0L,
    val completionDiamonds: Long = 3L
) {
    fun costForNextTier(currentTier: Int): Long = when (currentTier) {
        0 -> tier1Cost
        1 -> tier2Cost
        2 -> tier3Cost
        else -> 0L
    }

    fun bonusForTier(tier: Int): Long = when {
        tier <= 0 -> 0L
        tier >= 3 -> passiveBonusPerLevel
        else -> {
            val delta = (passiveBonusPerLevel - prevTierMaxBonus).coerceAtLeast(0L)
            prevTierMaxBonus + (delta * tier) / 3L
        }
    }

    fun tierLabel(tier: Int): String = when (tier) {
        0 -> "Terrain Vierge"
        1 -> "Fondations Posées"
        2 -> "Édifice Sculpté"
        else -> "Merveille Dorée"
    }
}

data class TrophySpec(
    val id: String,
    val title: String,
    val description: String,
    val requirementText: String,
    val isUnlocked: (UserProfile) -> Boolean
)

data class ArchitectRank(
    val tierNumber: Int,
    val title: String,
    val minPoints: Long,
    val nextPoints: Long?
)

data class WheelRewardSpec(
    val index: Int,
    val label: String,
    val shortLabel: String,
    val weight: Int,
    val addPoints: Long = 0L,
    val addLives: Long = 0L,
    val addHints: Long = 0L,
    val addBonusMoves: Long = 0L,
    val colorHex: Long
)

data class LeaderboardDisplayRow(
    val rank: Int,
    val userId: String,
    val displayName: String,
    val totalPointsEarned: Long,
    val highestLevel: Int,
    val isCurrentUser: Boolean,
    val gamesWonCount: Long = 0L,
    val gamesLostCount: Long = 0L,
    val winRatePercent: Double = 0.0
)

data class LeaderboardSnapshot(
    val topHundred: List<LeaderboardDisplayRow>,
    val currentUserRow: LeaderboardDisplayRow,
    val totalParticipantsCount: Int,
    val isCloudSource: Boolean
)

data class DailyChallengeSpec(
    val id: String,
    val title: String,
    val description: String,
    val targetCount: Int,
    val rewardDiamonds: Long
)

object WorldCatalog {

    const val CLASSIC_WORLDS = 800
    const val FANTASTIC_WORLDS = 200
    const val TOTAL_WORLDS = CLASSIC_WORLDS + FANTASTIC_WORLDS // 1 000 mondes
    const val LEVELS_PER_WORLD = 50
    const val CLASSIC_TOTAL_LEVELS = CLASSIC_WORLDS * LEVELS_PER_WORLD // 40 000 niveaux classiques
    const val FANTASTIC_START_WORLD = CLASSIC_WORLDS + 1 // Monde 801
    const val FANTASTIC_START_LEVEL = CLASSIC_TOTAL_LEVELS + 1 // Niveau 40 001
    const val TOTAL_LEVELS = TOTAL_WORLDS * LEVELS_PER_WORLD // 50 000 niveaux
    const val TOTAL_MAX_STARS = TOTAL_LEVELS * 3 // 150 000 étoiles
    const val MAX_MONUMENT_TIER = 3

    val worlds: List<WorldInfo> = buildAllWorlds()

    val monuments: List<MonumentSpec> = buildAllMonuments()

    private val monumentsByWorld: Map<Int, List<MonumentSpec>> = monuments.groupBy { it.worldNumber }
    private val monumentLookup: Map<String, MonumentSpec> = monuments.associateBy { it.id }
    private val previousMonumentById: Map<String, MonumentSpec?> =
        monuments.indices.associate { idx ->
            monuments[idx].id to monuments.getOrNull(idx - 1)
        }

    val dailyChallenges: List<DailyChallengeSpec> = listOf(
        DailyChallengeSpec(
            id = "ch_three_stars_1",
            title = "Précision d'Architecte",
            description = "Terminer 1 niveau avec 3 étoiles aujourd'hui",
            targetCount = 1,
            rewardDiamonds = 3L
        ),
        DailyChallengeSpec(
            id = "ch_wins_3",
            title = "Série Victorieuse",
            description = "Remporter 3 niveaux aujourd'hui",
            targetCount = 3,
            rewardDiamonds = 4L
        ),
        DailyChallengeSpec(
            id = "ch_sanctuaries_12",
            title = "Maître de Lumière",
            description = "Illuminer 12 sanctuaires aujourd'hui",
            targetCount = 12,
            rewardDiamonds = 5L
        ),
        DailyChallengeSpec(
            id = "ch_wins_5",
            title = "Stratège Infatigable",
            description = "Remporter 5 niveaux (ou 1 Boss/Fantastique)",
            targetCount = 5,
            rewardDiamonds = 7L
        )
    )

    val wheelSegments: List<WheelRewardSpec> = listOf(
        WheelRewardSpec(0, "+50 Points d'Atelier", "+50 pts", weight = 30, addPoints = 50L, colorHex = 0xFF1F385C),
        WheelRewardSpec(1, "+100 Points d'Atelier", "+100 pts", weight = 25, addPoints = 100L, colorHex = 0xFF2B4D7E),
        WheelRewardSpec(2, "+1 Indice Lumineux", "+1 Indice", weight = 13, addHints = 1L, colorHex = 0xFF1E5F74),
        WheelRewardSpec(3, "+1 Jeton (+4 Coups)", "+1 Coup", weight = 10, addBonusMoves = 1L, colorHex = 0xFF3A2D5C),
        WheelRewardSpec(4, "+250 Points Royaux", "+250 pts", weight = 11, addPoints = 250L, colorHex = 0xFF7B4B2A),
        WheelRewardSpec(5, "+1 Vie Complète", "+1 Vie", weight = 6, addLives = 1L, colorHex = 0xFF9C2D41),
        WheelRewardSpec(6, "+500 Points Trésor", "+500 pts", weight = 3, addPoints = 500L, colorHex = 0xFFB8860B),
        WheelRewardSpec(7, "JACKPOT : +2 Vies & 350 pts", "JACKPOT", weight = 2, addPoints = 350L, addLives = 2L, colorHex = 0xFFD4AF37)
    )

    fun spinWeightedWheel(random: Random = Random.Default): WheelRewardSpec {
        val totalWeight = wheelSegments.sumOf { it.weight }
        var roll = random.nextInt(totalWeight)
        for (segment in wheelSegments) {
            roll -= segment.weight
            if (roll < 0) return segment
        }
        return wheelSegments.first()
    }

    val trophies: List<TrophySpec> = listOf(
        TrophySpec("t_first", "Premier Trait", "Résoudre votre tout premier puzzle.", "1 niveau terminé") { it.levelsCompletedCount >= 1 },
        TrophySpec("t_wins10", "Apprenti Régulier", "Remporter 10 parties victorieuses.", "10 victoires") { it.gamesWonCount >= 10 },
        TrophySpec("t_builder", "Première Pierre", "Construire votre premier monument.", "1 monument bâti") { it.monumentsBuiltCount >= 1 },
        TrophySpec("t_stars15", "Regard Étoilé", "Obtenir au moins 15 étoiles de maîtrise.", "15 ★ cumulées") { it.totalStars >= 15 },
        TrophySpec("t_combo5", "Étincelle d'Or", "Réussir un enchaînement combo de 5 coups.", "Combo 5+") { it.bestComboStreak >= 5 },
        TrophySpec("t_boss1", "Vainqueur du Boss I", "Triompher du Boss 50 de Syracuse.", "Niveau 51 atteint") { it.highestUnlockedLevel >= 51 },
        TrophySpec("t_streak7", "Fidèle de la Semaine", "Valider une série de 7 jours en ligne.", "Série 7 jours") { it.loginStreakDays >= 7 },
        TrophySpec("t_diamonds25", "Chercheur de Gemmes", "Collecter 25 Diamants dans l'Atelier.", "25 💎 possédés") { it.diamonds >= 25 },
        TrophySpec("t_mon10", "Bâtisseur Confirmé", "Construire 10 monuments à travers les mondes.", "10 monuments bâtis") { it.monumentsBuiltCount >= 10 },
        TrophySpec("t_pts10k", "Trésorier Royal", "Cumuler 10 000 points de carrière.", "10 000 pts cumulés") { it.totalPointsEarned >= 10_000 },
        TrophySpec("t_stars150", "Voûte Scintillante", "Obtenir 150 étoiles de perfection.", "150 ★ cumulées") { it.totalStars >= 150 },
        TrophySpec("t_combo10", "Cerveau Éclair", "Réussir un enchaînement combo de 10 coups.", "Combo 10+") { it.bestComboStreak >= 10 },
        TrophySpec("t_world10", "Explorateur des 10 Cités", "Atteindre le 10e monde de la campagne.", "Niveau 451 atteint") { it.highestUnlockedLevel >= 451 },
        TrophySpec("t_wins100", "Vétéran des Remparts", "Remporter 100 parties au total.", "100 victoires") { it.gamesWonCount >= 100 },
        TrophySpec("t_world25", "Maître du Quart de Siècle", "Atteindre le 25e monde.", "Niveau 1 201 atteint") { it.highestUnlockedLevel >= 1_201 },
        TrophySpec("t_mon50", "Urbaniste Impérial", "Construire 50 merveilles architecturales.", "50 monuments bâtis") { it.monumentsBuiltCount >= 50 },
        TrophySpec("t_diamonds500", "Trésor de Diamants", "Accumuler 500 Diamants.", "500 💎 possédés") { it.diamonds >= 500 },
        TrophySpec("t_world100", "Seigneur du Centenaire", "Atteindre le 100e monde.", "Niveau 4 951 atteint") { it.highestUnlockedLevel >= 4_951 },
        TrophySpec("t_lvl10k", "Grand Chroniqueur", "Terminer 10 000 niveaux d'Atelier.", "10 000 niveaux terminés") { it.levelsCompletedCount >= 10_000 },
        TrophySpec("t_mon200", "Empereur des Arts", "Construire 200 monuments légendaires.", "200 monuments bâtis") { it.monumentsBuiltCount >= 200 },
        TrophySpec("t_world400", "Conquérant d'Horizons", "Atteindre le 400e monde.", "Niveau 19 951 atteint") { it.highestUnlockedLevel >= 19_951 },
        TrophySpec("t_stars10k", "Constellation Royale", "Collecter 10 000 étoiles.", "10 000 ★ cumulées") { it.totalStars >= 10_000 },
        TrophySpec("t_world800", "Héros des 800 Mondes", "Achever les 800 mondes classiques.", "Niveau 40 001 atteint") { it.highestUnlockedLevel >= 40_001 },
        TrophySpec("t_fant_1", "Éveil Fantastique", "Terminer votre premier niveau Fantastique.", "1 niveau Fantastique") { it.fantasticLevelsCompleted >= 1 },
        TrophySpec("t_fant_100", "Dompteur d'Abysses", "Terminer 100 niveaux Fantastiques.", "100 niveaux Fantastiques") { it.fantasticLevelsCompleted >= 100 },
        TrophySpec("t_mon1000", "Divinité Architecturale", "Construire 1 000 monuments.", "1 000 monuments bâtis") { it.monumentsBuiltCount >= 1_000 },
        TrophySpec("t_fant_5000", "Maître de l'Impossible", "Terminer 5 000 niveaux Fantastiques.", "5 000 niveaux Fantastiques") { it.fantasticLevelsCompleted >= 5_000 },
        TrophySpec("t_all50k", "Légende des 50 000 Épreuves", "Achever les 1 000 mondes et 50 000 niveaux.", "50 000 niveaux terminés") { it.levelsCompletedCount >= 50_000 }
    )

    const val TOTAL_RANKS = 800

    private val ranks: List<ArchitectRank> = buildAllRanks()

    val totalRanksCount: Int get() = ranks.size

    fun allRanks(): List<ArchitectRank> = ranks

    fun rankForPoints(totalPointsEarned: Long): ArchitectRank {
        if (totalPointsEarned <= 0L) return ranks.first()
        var low = 0
        var high = ranks.lastIndex
        var ans = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (ranks[mid].minPoints <= totalPointsEarned) {
                ans = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return ranks[ans]
    }

    fun nextRankFor(rank: ArchitectRank): ArchitectRank? =
        ranks.getOrNull(rank.tierNumber)

    private fun buildAllRanks(): List<ArchitectRank> {
        val openingTitles = listOf(
            "Apprenti Traceur",
            "Compagnon Tailleur",
            "Maître d'Œuvre",
            "Architecte des Bassins",
            "Bâtisseur Royal",
            "Chevalier des Coupoles",
            "Gardien des Sanctuaires",
            "Maître des Labyrinthes",
            "Seigneur d'Albâtre",
            "Stratège de Lumière",
            "Grand Urbaniste",
            "Commandeur des Citadelles",
            "Prince des Arcades",
            "Sage des Astrolabes",
            "Duc des Merveilles",
            "Archonte Solaire"
        )
        val grades = listOf(
            "Initié",
            "Artisan",
            "Traceur",
            "Maître",
            "Gardien",
            "Stratège",
            "Architecte",
            "Commandeur",
            "Consul",
            "Sage",
            "Archonte",
            "Prince",
            "Souverain",
            "Empereur",
            "Titan",
            "Oracle"
        )
        val domains = listOf(
            // Classic World Eras (Domains 1..37)
            "du Marbre Blanc",
            "de la Pierre Dorée",
            "des Fontaines d'Azur",
            "du Granit Alpin",
            "des Terrasses Royales",
            "de l'Oasis Sacrée",
            "des Arcs Pourpres",
            "de la Lagune d'Or",
            "des Nuages d'Albâtre",
            "de Delphes",
            "de Samarcande",
            "des Fjords Étoilés",
            "du Phare d'Alexandrie",
            "des Cèdres de Kyoto",
            "des Falaises de Pétra",
            "des Cent Flèches",
            "des Arcs de Jasmin",
            "des Crêtes d'Argent",
            "des Bastions Élyséens",
            "de Carthage",
            "des Temples de Jade",
            "du Lapis-Lazuli",
            "de la Voûte Céleste",
            "des Cadrans Solaires",
            "de l'Émeraude Antique",
            "du Cuivre Patiné",
            "des Cloîtres Éternels",
            "des Belvédères d'Or",
            "des Colonnes Sacrées",
            "des Cités Radieuses",
            "des Astrolabes d'Or",
            "des Jardins Suspendus",
            "du Quartz Éternel",
            "des Palais de Saphir",
            "de la Couronne Solaire",
            "des Horizons Infinis",
            "des 800 Mondes",
            // Fantastic Realms (Domains 38..49)
            "de l'Éveil Fantastique",
            "des Cristaux Arcanes",
            "d'Obsidienne",
            "des Nébuleuses",
            "des Failles de Plasma",
            "des Sanctuaires Éthérés",
            "du Vortex Cristallin",
            "du Néant Doré",
            "d'Antimatière",
            "des Horizons Quantiques",
            "des Forges d'Éclipse",
            "des Abysses Bioluminescents"
        )

        fun pointsStepForTier(tier: Int): Long = when {
            tier <= 10 -> 12_000L + (tier - 1) * 1_000L
            tier <= 150 -> 22_000L + (((tier - 11) * 14_000L) / 139L / 500L) * 500L
            tier <= 580 -> 36_500L + (((tier - 151) * 13_000L) / 429L / 500L) * 500L
            else -> 50_000L + (((tier - 581) * 6_000L) / 218L / 500L) * 500L
        }

        val out = ArrayList<ArchitectRank>(TOTAL_RANKS)
        var currentMin = 0L
        for (tier in 1..TOTAL_RANKS) {
            val title = when {
                tier <= openingTitles.size -> openingTitles[tier - 1]
                tier == TOTAL_RANKS -> "Légende Suprême des 1 000 Mondes"
                else -> {
                    val idx = tier - openingTitles.size - 1
                    val domainIdx = idx / grades.size
                    val gradeIdx = idx % grades.size
                    "${grades[gradeIdx]} ${domains[domainIdx]}"
                }
            }
            val nextPoints = if (tier < TOTAL_RANKS) currentMin + pointsStepForTier(tier) else null
            out.add(ArchitectRank(tier, title, currentMin, nextPoints))
            if (nextPoints != null) {
                currentMin = nextPoints
            }
        }
        return out
    }

    fun worldForNumber(number: Int): WorldInfo =
        worlds.getOrElse((number - 1).coerceIn(0, worlds.lastIndex)) { worlds.first() }

    fun worldForLevel(levelNumber: Int): WorldInfo {
        val clamped = levelNumber.coerceIn(1, TOTAL_LEVELS)
        val worldIdx = (clamped - 1) / LEVELS_PER_WORLD
        return worlds.getOrElse(worldIdx) { worlds.first() }
    }

    fun isBossLevel(levelNumber: Int): Boolean =
        levelNumber in 1..TOTAL_LEVELS && levelNumber % LEVELS_PER_WORLD == 0

    fun isFantasticWorld(worldNumber: Int): Boolean =
        worldNumber >= FANTASTIC_START_WORLD

    fun isFantasticLevel(levelNumber: Int): Boolean =
        levelNumber >= FANTASTIC_START_LEVEL

    fun localIndexInWorld(levelNumber: Int): Int =
        ((levelNumber.coerceIn(1, TOTAL_LEVELS) - 1) % LEVELS_PER_WORLD) + 1

    fun monumentsForWorld(worldNumber: Int): List<MonumentSpec> =
        monumentsByWorld[worldNumber.coerceIn(1, TOTAL_WORLDS)].orEmpty()

    fun monumentById(id: String): MonumentSpec? = monumentLookup[id]

    fun previousMonument(spec: MonumentSpec): MonumentSpec? = previousMonumentById[spec.id]

    fun isMonumentUnlocked(spec: MonumentSpec, builtMonuments: Map<String, BuiltMonument>): Boolean {
        val prev = previousMonument(spec) ?: return true
        return (builtMonuments[prev.id]?.tier ?: 0L) >= MAX_MONUMENT_TIER.toLong()
    }

    fun nextBuildableMonument(builtMonuments: Map<String, BuiltMonument>): MonumentSpec? =
        monuments.firstOrNull { (builtMonuments[it.id]?.tier ?: 0L) < MAX_MONUMENT_TIER.toLong() }

    /**
     * Non-stacking active monument bonus: equals the highest tier bonus earned
     * across built monuments (never summed across monuments).
     */
    fun calculateActiveMonumentBonus(builtMonuments: Map<String, BuiltMonument>): Long =
        builtMonuments.values.maxOfOrNull { built ->
            val spec = monumentById(built.monumentId) ?: return@maxOfOrNull 0L
            spec.bonusForTier(built.tier.toInt())
        } ?: 0L

    fun levelTitle(levelNumber: Int): String {
        val world = worldForLevel(levelNumber)
        val localIndex = localIndexInWorld(levelNumber)
        val isFant = isFantasticLevel(levelNumber)
        if (localIndex == LEVELS_PER_WORLD) {
            return if (isFant) {
                "BOSS FANTASTIQUE • Abysse ${world.number}"
            } else {
                "BOSS • Citadelle du Monde ${world.number}"
            }
        }
        val motif = if (isFant) {
            when ((localIndex - 1) % 8) {
                0 -> "Nébuleuse"
                1 -> "Relais"
                2 -> "Faille"
                3 -> "Vortex"
                4 -> "Prisme"
                5 -> "Abîme"
                6 -> "Eclipse"
                else -> "Apex Arcane"
            }
        } else {
            when ((localIndex - 1) % 10) {
                0 -> "Esquisse"
                1 -> "Fondation"
                2 -> "Arcade"
                3 -> "Galerie"
                4 -> "Cloître"
                5 -> "Voûte"
                6 -> "Coupole"
                7 -> "Belvédère"
                8 -> "Sanctuaire"
                else -> "Chef-d'Œuvre"
            }
        }
        return "$motif $localIndex/50"
    }

    fun buildLeaderboardSnapshot(
        profile: UserProfile,
        cloudEntries: List<LeaderboardEntry>,
        isCloudMode: Boolean
    ): LeaderboardSnapshot {
        val isVisitor = !isCloudMode && profile.userId == "local_player"
        val selfEntry = LeaderboardEntry(
            userId = profile.userId.ifBlank { "local_player" },
            displayName = profile.displayName.ifBlank { if (isVisitor) "Visiteur" else "Architecte" },
            totalPointsEarned = profile.totalPointsEarned,
            highestUnlockedLevel = profile.highestUnlockedLevel,
            levelsCompletedCount = profile.levelsCompletedCount,
            totalStars = profile.totalStars,
            gamesWonCount = profile.gamesWonCount,
            gamesLostCount = profile.gamesLostCount
        )

        val realOthers = cloudEntries
            .filter {
                it.userId.isNotBlank() &&
                    it.userId != "local_player" &&
                    it.userId != selfEntry.userId &&
                    !it.userId.startsWith("league_bot_")
            }
            .distinctBy { it.userId }

        val sourceEntries = if (isVisitor) realOthers else (realOthers + selfEntry)
        val ranked = sourceEntries
            .sortedWith(
                compareByDescending<LeaderboardEntry> { it.totalPointsEarned }
                    .thenByDescending { it.levelsCompletedCount }
                    .thenByDescending { it.totalStars }
                    .thenByDescending { it.userId == selfEntry.userId }
                    .thenBy { it.userId }
            )
            .mapIndexed { idx, item ->
                LeaderboardDisplayRow(
                    rank = idx + 1,
                    userId = item.userId,
                    displayName = item.displayName,
                    totalPointsEarned = item.totalPointsEarned,
                    highestLevel = item.highestUnlockedLevel.toInt(),
                    isCurrentUser = !isVisitor && item.userId == selfEntry.userId,
                    gamesWonCount = item.gamesWonCount,
                    gamesLostCount = item.gamesLostCount,
                    winRatePercent = item.winRatePercent
                )
            }
        val userRow = if (isVisitor) {
            LeaderboardDisplayRow(
                rank = 0,
                userId = selfEntry.userId,
                displayName = selfEntry.displayName,
                totalPointsEarned = selfEntry.totalPointsEarned,
                highestLevel = selfEntry.highestUnlockedLevel.toInt(),
                isCurrentUser = false,
                gamesWonCount = profile.gamesWonCount,
                gamesLostCount = profile.gamesLostCount,
                winRatePercent = profile.winRatePercent
            )
        } else {
            ranked.first { it.isCurrentUser }
        }
        return LeaderboardSnapshot(
            topHundred = ranked.take(100),
            currentUserRow = userRow,
            totalParticipantsCount = ranked.size,
            isCloudSource = isCloudMode && realOthers.isNotEmpty()
        )
    }

    private fun buildAllWorlds(): List<WorldInfo> {
        val curatedFirstFive = listOf(
            WorldInfo(
                number = 1,
                name = "Jardins de Syracuse",
                subtitle = "Rivage Méditerranéen",
                description = "Des colonnades de marbre baignées de soleil, berceau de vos premières créations.",
                imageRes = R.drawable.img_world_cites,
                levelRange = 1..50,
                primaryHex = 0xFF1E5F74,
                accentHex = 0xFFE6AF2E
            ),
            WorldInfo(
                number = 2,
                name = "Observatoire Alpin",
                subtitle = "Sommets Boréaux",
                description = "Un sanctuaire de bois et de granit perché au-dessus des vallées étoilées.",
                imageRes = R.drawable.img_world_alpin,
                levelRange = 51..100,
                primaryHex = 0xFF23395B,
                accentHex = 0xFFF4A261
            ),
            WorldInfo(
                number = 3,
                name = "Citadelle d'Al-Qamar",
                subtitle = "Oasis des Astrolabes",
                description = "Des bassins d'émeraude et des coupoles dorées au cœur des dunes millénaires.",
                imageRes = R.drawable.img_world_celeste,
                levelRange = 101..150,
                primaryHex = 0xFF7B4B2A,
                accentHex = 0xFFD4AF37
            ),
            WorldInfo(
                number = 4,
                name = "Canaux de Venise",
                subtitle = "Lagune Pourpre & Or",
                description = "Des ponts de marbre rose, campaniles rubis et palais reflétés au crépuscule.",
                imageRes = R.drawable.img_hero_atelier,
                levelRange = 151..200,
                primaryHex = 0xFF8E2949,
                accentHex = 0xFFF6C453
            ),
            WorldInfo(
                number = 5,
                name = "Acropole des Nuages",
                subtitle = "Cité Céleste d'Améthyste",
                description = "Des temples d'albâtre suspendus entre ciel violet et lumière.",
                imageRes = R.drawable.img_world_cites,
                levelRange = 201..250,
                primaryHex = 0xFF4A256D,
                accentHex = 0xFF64DFDF
            )
        )

        val regions = listOf(
            Triple("Delphes", "Montagnes Sacrées", R.drawable.img_world_cites),
            Triple("Samarcande", "Route de la Soie", R.drawable.img_world_celeste),
            Triple("Fjords d'Oslo", "Terres du Nord", R.drawable.img_world_alpin),
            Triple("Alexandrie", "Port des Phares", R.drawable.img_hero_atelier),
            Triple("Kyoto", "Sanctuaires de Cèdre", R.drawable.img_world_cites),
            Triple("Pétra", "Falaises de Rose", R.drawable.img_world_celeste),
            Triple("Prague", "Cité aux Cent Flèches", R.drawable.img_hero_atelier),
            Triple("Cordoue", "Arcs de Jasmin", R.drawable.img_world_celeste),
            Triple("Chamonix", "Crêtes d'Argent", R.drawable.img_world_alpin),
            Triple("Élysée", "Bastions Éternels", R.drawable.img_world_cites),
            Triple("Carthage", "Ports de Pourpre", R.drawable.img_hero_atelier),
            Triple("Angkor", "Temples de Jade", R.drawable.img_world_celeste)
        )
        val prefixes = listOf(
            "Terrasses", "Thermes", "Bastion", "Palais", "Horloge",
            "Jardins", "Cloître", "Belvédère", "Citadelle", "Zénith",
            "Couronne", "Colonnades"
        )
        val classicPalettes = listOf(
            0xFF2B6E4F to 0xFFF4D35E,
            0xFF6D2E46 to 0xFFF9A03F,
            0xFF1D4E89 to 0xFF7BDFF2,
            0xFF7C4D1E to 0xFFE9C46A,
            0xFF4E2A6B to 0xFFE07A5F,
            0xFF165B5B to 0xFFFFB703,
            0xFF8C2F39 to 0xFFF3D58D,
            0xFF284B63 to 0xFF81B29A,
            0xFF5A3E2B to 0xFFF4A261,
            0xFF393E6F to 0xFF4EA8DE,
            0xFF3A5A40 to 0xFFFAEDCD
        )

        val fantasticNames = listOf(
            "Abysses d'Obsidienne", "Nébuleuse Astrale", "Faille de Plasma",
            "Sanctuaire Éthéré", "Vortex Cristallin", "Citadelle du Néant",
            "Villes d'Antimatière", "Horizons Quantiques", "Forges d'Éclipse",
            "Palais Bioluminescent"
        )
        val fantasticPalettes = listOf(
            0xFF0A102A to 0xFF00F5D4,
            0xFF1D0B38 to 0xFFFF2A85,
            0xFF071E2E to 0xFF38BDF8,
            0xFF240B29 to 0xFFFFD166,
            0xFF0B2239 to 0xFFA855F7
        )

        val generated = (6..TOTAL_WORLDS).map { worldNum ->
            val startLvl = (worldNum - 1) * LEVELS_PER_WORLD + 1
            val endLvl = worldNum * LEVELS_PER_WORLD
            if (worldNum >= FANTASTIC_START_WORLD) {
                val fIdx = worldNum - FANTASTIC_START_WORLD
                val baseName = fantasticNames[fIdx % fantasticNames.size]
                val cycle = (fIdx / fantasticNames.size) + 1
                val (pHex, aHex) = fantasticPalettes[worldNum % fantasticPalettes.size]
                WorldInfo(
                    number = worldNum,
                    name = if (cycle == 1) baseName else "$baseName • Strate $cycle",
                    subtitle = "Royaume Fantastique • Monde $worldNum",
                    description = "Niveaux Fantastiques extrêmes ($startLvl–$endLvl) : Relais Cristaux obligatoires & Ancres Scellées.",
                    imageRes = R.drawable.img_world_celeste,
                    levelRange = startLvl..endLvl,
                    primaryHex = pHex,
                    accentHex = aHex,
                    isFantastic = true
                )
            } else {
                val regionIdx = (worldNum - 6) % regions.size
                val prefixIdx = ((worldNum - 6) / regions.size) % prefixes.size
                val (regionName, subtitle, img) = regions[regionIdx]
                val prefix = prefixes[prefixIdx]
                val (pHex, aHex) = classicPalettes[(worldNum - 6) % classicPalettes.size]
                WorldInfo(
                    number = worldNum,
                    name = "$prefix de $regionName",
                    subtitle = "$subtitle • Monde $worldNum",
                    description = "50 épreuves architecturales dont le Boss $endLvl préparant au Monde ${worldNum + 1}.",
                    imageRes = img,
                    levelRange = startLvl..endLvl,
                    primaryHex = pHex,
                    accentHex = aHex,
                    isFantastic = false
                )
            }
        }
        return curatedFirstFive + generated
    }

    private fun buildAllMonuments(): List<MonumentSpec> {
        val firstFiveWorlds = listOf(
            MonumentSpec("monument_1_1", 1, 1, "Fontaine d'Azur", "Marbre & Turquoise", "Une fontaine sculptée qui accueille les voyageurs sur la grand-place.", 150, 280, 460, 20),
            MonumentSpec("monument_1_2", 1, 2, "Colonnade Dorée", "Style Dorique", "Douze colonnes cannelées encadrant la promenade maritime.", 240, 400, 640, 28),
            MonumentSpec("monument_1_3", 1, 3, "Jardins Suspendus", "Terrasses Fleuries", "Des terrasses de bougainvilliers irriguées par des rigoles d'or.", 360, 580, 900, 36),
            MonumentSpec("monument_1_4", 1, 4, "Phare du Port", "Pierre Calcaire", "Sa lanterne guide les navires à travers les eaux méditerranéennes.", 520, 820, 1250, 44),
            MonumentSpec("monument_1_5", 1, 5, "Grand Aqueduc", "Génie Antique", "L'ouvrage majestueux reliant les sources des collines à la cité.", 750, 1150, 1750, 52),

            MonumentSpec("monument_2_1", 2, 1, "Chalet des Étoiles", "Mélèze & Granit", "Un refuge chaleureux illuminé par des lanternes de laiton.", 450, 720, 1100, 60),
            MonumentSpec("monument_2_2", 2, 2, "Pont de Granit", "Arche Alpine", "Un pont audacieux enjambant le torrent argenté de la vallée.", 620, 980, 1480, 68),
            MonumentSpec("monument_2_3", 2, 3, "Cadran Solaire Géant", "Bronze Gravé", "Mesure la course du soleil sur la terrasse panoramique.", 850, 1300, 1950, 76),
            MonumentSpec("monument_2_4", 2, 4, "Coupole Boréale", "Cuivre Patiné", "Abrite les lunettes astronomiques orientées vers les sommets.", 1100, 1700, 2550, 84),
            MonumentSpec("monument_2_5", 2, 5, "Grand Observatoire", "Merveille Stellaire", "Le joyau scientifique et architectural des hautes cimes.", 1450, 2200, 3300, 92),

            MonumentSpec("monument_3_1", 3, 1, "Bassin d'Émeraude", "Zellige & Grès", "Des bassins miroirs entourés de palmiers rafraîchissants.", 800, 1250, 1850, 100),
            MonumentSpec("monument_3_2", 3, 2, "Porte des Sables", "Arcs Sculptés", "Une porte monumentale ornée de géométries sacrées.", 1050, 1600, 2400, 106),
            MonumentSpec("monument_3_3", 3, 3, "Tour des Vents", "Brique Ocre", "Capture la brise du désert pour tempérer les galeries royales.", 1350, 2050, 3050, 112),
            MonumentSpec("monument_3_4", 3, 4, "Cour des Astrolabes", "Laiton & Saphir", "Un cloître ouvert où les maîtres tracent les cartes du ciel.", 1700, 2600, 3900, 118),
            MonumentSpec("monument_3_5", 3, 5, "Dôme d'Al-Qamar", "Or & Lapis-Lazuli", "Une coupole céleste constellée d'or visible à des lieues.", 2100, 3150, 4600, 124),

            MonumentSpec("monument_4_1", 4, 1, "Pont des Soupirs", "Marbre d'Istrie", "Une passerelle sculptée enjambant le grand canal calme.", 1200, 1850, 2750, 130),
            MonumentSpec("monument_4_2", 4, 2, "Palais des Doges", "Gothique Vénitien", "Façades rosées et loggias ouvragées au bord de la lagune.", 1550, 2350, 3500, 136),
            MonumentSpec("monument_4_3", 4, 3, "Campanile de Lumière", "Brique & Bronze", "S'élève fièrement au-dessus des toits de terre cuite.", 1950, 2950, 4400, 142),
            MonumentSpec("monument_4_4", 4, 4, "Arsenal Maritime", "Chantier Royal", "Les quais d'apparat où naissent les navires d'apparat.", 2350, 3500, 5200, 148),
            MonumentSpec("monument_4_5", 4, 5, "Basilique d'Or", "Mosaïques Byzantines", "Cinq coupoles resplendissantes reflétant l'aube sur l'eau.", 2800, 4100, 6100, 154),

            MonumentSpec("monument_5_1", 5, 1, "Temple des Zéphyrs", "Albâtre Pur", "Un sanctuaire ouvert aux vents doux des hautes altitudes.", 1800, 2700, 4050, 160),
            MonumentSpec("monument_5_2", 5, 2, "Terrasse de Cristal", "Quartz & Or", "Une esplanade translucide surplombant la mer de nuages.", 2200, 3250, 4800, 166),
            MonumentSpec("monument_5_3", 5, 3, "Arc-en-Ciel de Pierre", "Voûte Suspendue", "Un pont aérien reliant deux plateaux flottants.", 2600, 3850, 5600, 172),
            MonumentSpec("monument_5_4", 5, 4, "Bibliothèque Éternelle", "Parchemins & Cèdre", "Conserve tous les plans secrets des grands maîtres.", 3000, 4450, 6500, 178),
            MonumentSpec("monument_5_5", 5, 5, "Merveille Suprême", "Chef-d'Œuvre Absolu", "Le monument ultime du 5e monde.", 3500, 5200, 7600, 184)
        )

        val archTypes = listOf(
            Triple("Portique", "Marbre Sculpté", "Une entrée monumentale marquant la porte d'entrée de la cité."),
            Triple("Beffroi", "Bronze & Pierre", "Domine les toits et sonne chaque victoire architecturale."),
            Triple("Grand Sanctuaire", "Or & Cristal", "L'ouvrage majeur couronnant le monde et son Boss.")
        )
        val fantasticArchTypes = listOf(
            Triple("Autel de Plasma", "Obsidienne & Néon", "Conduit l'énergie brute des Abysses Fantastiques."),
            Triple("Flèche Quantique", "Cristal Éthéré", "Amplifie les ondes à travers les failles dimensionnelles."),
            Triple("Citadelle Arcane", "Or Astral", "Chef-d'œuvre ultime du Royaume Fantastique.")
        )

        val generated = (6..TOTAL_WORLDS).flatMap { w ->
            val worldFactor = w.toLong().coerceAtMost(250L)
            val isFant = w >= FANTASTIC_START_WORLD
            val specs = if (isFant) fantasticArchTypes else archTypes
            specs.mapIndexed { idx, (prefix, style, desc) ->
                val ord = idx + 1
                val baseCost = 1_100L + (worldFactor * 42L) + (ord * 380L)
                MonumentSpec(
                    id = "monument_${w}_$ord",
                    worldNumber = w,
                    orderIndex = ord,
                    name = "$prefix du Monde $w",
                    architecturalStyle = style,
                    description = desc,
                    tier1Cost = baseCost,
                    tier2Cost = (baseCost * 3) / 2,
                    tier3Cost = baseCost * 2 + 300L,
                    passiveBonusPerLevel = 185L,
                    completionDiamonds = if (isFant) 5L else 3L
                )
            }
        }
        val rawAll = firstFiveWorlds + generated
        var runningPrevMax = 0L
        return rawAll.mapIndexed { seqIdx, spec ->
            // Passive monument bonus climbs meaningfully early on and caps cleanly at 250 pts/level
            // so total victory rewards stay <= 700 pts/level forever.
            val newMaxBonus = when {
                seqIdx < 25 -> spec.passiveBonusPerLevel
                else -> (185L + ((seqIdx - 24) * 65L) / (rawAll.size - 25).coerceAtLeast(1))
                    .coerceAtMost(250L)
                    .coerceAtLeast(runningPrevMax)
            }
            val normalized = spec.copy(
                passiveBonusPerLevel = newMaxBonus,
                prevTierMaxBonus = runningPrevMax,
                completionDiamonds = if (spec.worldNumber >= FANTASTIC_START_WORLD) 5L else 3L
            )
            runningPrevMax = newMaxBonus
            normalized
        }
    }
}
