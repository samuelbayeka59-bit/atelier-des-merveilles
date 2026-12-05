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
    val accentHex: Long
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
    val prevTierMaxBonus: Long = 0L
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
            val delta = (passiveBonusPerLevel - prevTierMaxBonus).coerceAtLeast(3L)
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

object WorldCatalog {

    const val TOTAL_WORLDS = 100
    const val LEVELS_PER_WORLD = 50
    const val TOTAL_LEVELS = TOTAL_WORLDS * LEVELS_PER_WORLD // 5 000
    const val TOTAL_MAX_STARS = TOTAL_LEVELS * 3 // 15 000
    const val MAX_MONUMENT_TIER = 3

    val worlds: List<WorldInfo> = buildAllWorlds()

    val monuments: List<MonumentSpec> = buildAllMonuments()

    private val monumentsByWorld: Map<Int, List<MonumentSpec>> = monuments.groupBy { it.worldNumber }
    private val monumentLookup: Map<String, MonumentSpec> = monuments.associateBy { it.id }
    private val previousMonumentById: Map<String, MonumentSpec?> =
        monuments.indices.associate { idx ->
            monuments[idx].id to monuments.getOrNull(idx - 1)
        }

    val wheelSegments: List<WheelRewardSpec> = listOf(
        WheelRewardSpec(0, "+50 Points d'Atelier", "+50 pts", weight = 30, addPoints = 50L, colorHex = 0xFF1F385C),
        WheelRewardSpec(1, "+100 Points d'Atelier", "+100 pts", weight = 25, addPoints = 100L, colorHex = 0xFF2B4D7E),
        WheelRewardSpec(2, "+1 Indice Lumineux", "+1 Indice", weight = 13, addHints = 1L, colorHex = 0xFF1E5F74),
        WheelRewardSpec(3, "+1 Jeton (+4 Coups)", "+1 Coup", weight = 10, addBonusMoves = 1L, colorHex = 0xFF3A2D5C),
        WheelRewardSpec(4, "+250 Points Royaux", "+250 pts", weight = 11, addPoints = 250L, colorHex = 0xFF7B4B2A),
        WheelRewardSpec(5, "+1 Vie Complète", "+1 Vie", weight = 6, addLives = 1L, colorHex = 0xFF9C2D41),
        WheelRewardSpec(6, "+600 Points Trésor", "+600 pts", weight = 3, addPoints = 600L, colorHex = 0xFFB8860B),
        WheelRewardSpec(7, "JACKPOT : +2 Vies & 300 pts", "JACKPOT", weight = 2, addPoints = 300L, addLives = 2L, colorHex = 0xFFD4AF37)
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
        TrophySpec("t_builder", "Première Pierre", "Construire votre premier monument.", "1 monument bâti") { it.monumentsBuiltCount >= 1 },
        TrophySpec("t_stars15", "Regard Étoilé", "Obtenir au moins 15 étoiles de maîtrise.", "15 ★ cumulées") { it.totalStars >= 15 },
        TrophySpec("t_boss1", "Vainqueur du Boss I", "Triompher du niveau Boss 50 de Syracuse.", "Niveau 51 atteint") { it.highestUnlockedLevel >= 51 },
        TrophySpec("t_mon10", "Bâtisseur Confirmé", "Construire 10 monuments à travers les mondes.", "10 monuments bâtis") { it.monumentsBuiltCount >= 10 },
        TrophySpec("t_pts10k", "Trésorier Royal", "Cumuler 10 000 points de carrière.", "10 000 pts cumulés") { it.totalPointsEarned >= 10_000 },
        TrophySpec("t_world10", "Explorateur des 10 Cités", "Atteindre le 10e monde de la campagne.", "Niveau 451 atteint") { it.highestUnlockedLevel >= 451 },
        TrophySpec("t_world25", "Maître du Quart de Siècle", "Atteindre le 25e monde.", "Niveau 1 201 atteint") { it.highestUnlockedLevel >= 1_201 },
        TrophySpec("t_mon50", "Urbaniste Impérial", "Construire 50 merveilles architecturales.", "50 monuments bâtis") { it.monumentsBuiltCount >= 50 },
        TrophySpec("t_world50", "Conquérant d'Horizons", "Atteindre la moitié de l'Odyssée (Monde 50).", "Niveau 2 451 atteint") { it.highestUnlockedLevel >= 2_451 },
        TrophySpec("t_mon150", "Empereur des Arts", "Construire 150 monuments légendaires.", "150 monuments bâtis") { it.monumentsBuiltCount >= 150 },
        TrophySpec("t_all5000", "Légende des 5 000 Épreuves", "Achever les 100 mondes et les 5 000 niveaux.", "5 000 niveaux terminés") { it.levelsCompletedCount >= 5_000 }
    )

    private val ranks = listOf(
        ArchitectRank("Apprenti Traceur", 0L, 1_500L),
        ArchitectRank("Compagnon Tailleur", 1_500L, 6_000L),
        ArchitectRank("Maître d'Œuvre", 6_000L, 20_000L),
        ArchitectRank("Architecte Royal", 20_000L, 60_000L),
        ArchitectRank("Grand Bâtisseur", 60_000L, 180_000L),
        ArchitectRank("Souverain des Cités", 180_000L, 500_000L),
        ArchitectRank("Immortel des Merveilles", 500_000L, null)
    )

    fun rankForPoints(totalPointsEarned: Long): ArchitectRank {
        return ranks.lastOrNull { totalPointsEarned >= it.minPoints } ?: ranks.first()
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
        if (localIndex == LEVELS_PER_WORLD) {
            return "BOSS • Citadelle du Monde ${world.number}"
        }
        val motif = when ((localIndex - 1) % 10) {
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
                subtitle = "Lagune Royale",
                description = "Des ponts de pierre blanche, campaniles élancés et palais reflétés sur l'eau.",
                imageRes = R.drawable.img_hero_atelier,
                levelRange = 151..200,
                primaryHex = 0xFF1A4B5C,
                accentHex = 0xFFE9C46A
            ),
            WorldInfo(
                number = 5,
                name = "Acropole des Nuages",
                subtitle = "Cité Céleste",
                description = "Des temples d'albâtre suspendus entre ciel et lumière.",
                imageRes = R.drawable.img_world_cites,
                levelRange = 201..250,
                primaryHex = 0xFF3A2D5C,
                accentHex = 0xFFF7D060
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
            Triple("Élysée", "Bastions Éternels", R.drawable.img_world_cites)
        )
        val prefixes = listOf(
            "Terrasses", "Thermes", "Bastion", "Palais", "Horloge",
            "Jardins", "Cloître", "Belvédère", "Citadelle", "Zénith"
        )
        val primaryColors = listOf(
            0xFF1E5F74, 0xFF23395B, 0xFF7B4B2A, 0xFF1A4B5C, 0xFF3A2D5C,
            0xFF2D4C3E, 0xFF5C2D42, 0xFF1B3A4B, 0xFF4A3728, 0xFF2B2D42
        )

        val generated = (6..TOTAL_WORLDS).map { worldNum ->
            val regionIdx = (worldNum - 6) % regions.size
            val prefixIdx = ((worldNum - 6) / regions.size) % prefixes.size
            val (regionName, subtitle, img) = regions[regionIdx]
            val prefix = prefixes[prefixIdx]
            val startLvl = (worldNum - 1) * LEVELS_PER_WORLD + 1
            val endLvl = worldNum * LEVELS_PER_WORLD
            WorldInfo(
                number = worldNum,
                name = "$prefix de $regionName",
                subtitle = "$subtitle • Monde $worldNum",
                description = "50 épreuves architecturales dont le défi Boss $endLvl au sommet de $regionName.",
                imageRes = img,
                levelRange = startLvl..endLvl,
                primaryHex = primaryColors[worldNum % primaryColors.size],
                accentHex = 0xFFE6AF2E
            )
        }
        return curatedFirstFive + generated
    }

    private fun buildAllMonuments(): List<MonumentSpec> {
        val firstFiveWorlds = listOf(
            MonumentSpec("monument_1_1", 1, 1, "Fontaine d'Azur", "Marbre & Turquoise", "Une fontaine sculptée qui accueille les voyageurs sur la grand-place.", 150, 280, 460, 15),
            MonumentSpec("monument_1_2", 1, 2, "Colonnade Dorée", "Style Dorique", "Douze colonnes cannelées encadrant la promenade maritime.", 240, 400, 640, 20),
            MonumentSpec("monument_1_3", 1, 3, "Jardins Suspendus", "Terrasses Fleuries", "Des terrasses de bougainvilliers irriguées par des rigoles d'or.", 360, 580, 900, 25),
            MonumentSpec("monument_1_4", 1, 4, "Phare du Port", "Pierre Calcaire", "Sa lanterne guide les navires à travers les eaux méditerranéennes.", 520, 820, 1250, 35),
            MonumentSpec("monument_1_5", 1, 5, "Grand Aqueduc", "Génie Antique", "L'ouvrage majestueux reliant les sources des collines à la cité.", 750, 1150, 1750, 50),

            MonumentSpec("monument_2_1", 2, 1, "Chalet des Étoiles", "Mélèze & Granit", "Un refuge chaleureux illuminé par des lanternes de laiton.", 450, 720, 1100, 30),
            MonumentSpec("monument_2_2", 2, 2, "Pont de Granit", "Arche Alpine", "Un pont audacieux enjambant le torrent argenté de la vallée.", 620, 980, 1480, 40),
            MonumentSpec("monument_2_3", 2, 3, "Cadran Solaire Géant", "Bronze Gravé", "Mesure la course du soleil sur la terrasse panoramique.", 850, 1300, 1950, 50),
            MonumentSpec("monument_2_4", 2, 4, "Coupole Boréale", "Cuivre Patiné", "Abrite les lunettes astronomiques orientées vers les sommets.", 1100, 1700, 2550, 65),
            MonumentSpec("monument_2_5", 2, 5, "Grand Observatoire", "Merveille Stellaire", "Le joyau scientifique et architectural des hautes cimes.", 1450, 2200, 3300, 80),

            MonumentSpec("monument_3_1", 3, 1, "Bassin d'Émeraude", "Zellige & Grès", "Des bassins miroirs entourés de palmiers rafraîchissants.", 800, 1250, 1850, 45),
            MonumentSpec("monument_3_2", 3, 2, "Porte des Sables", "Arcs Sculptés", "Une porte monumentale ornée de géométries sacrées.", 1050, 1600, 2400, 55),
            MonumentSpec("monument_3_3", 3, 3, "Tour des Vents", "Brique Ocre", "Capture la brise du désert pour tempérer les galeries royales.", 1350, 2050, 3050, 70),
            MonumentSpec("monument_3_4", 3, 4, "Cour des Astrolabes", "Laiton & Saphir", "Un cloître ouvert où les maîtres tracent les cartes du ciel.", 1700, 2600, 3900, 90),
            MonumentSpec("monument_3_5", 3, 5, "Dôme d'Al-Qamar", "Or & Lapis-Lazuli", "Une coupole céleste constellée d'or visible à des lieues.", 2200, 3300, 4900, 115),

            MonumentSpec("monument_4_1", 4, 1, "Pont des Soupirs", "Marbre d'Istrie", "Une passerelle sculptée enjambant le grand canal calme.", 1200, 1850, 2750, 65),
            MonumentSpec("monument_4_2", 4, 2, "Palais des Doges", "Gothique Vénitien", "Façades rosées et loggias ouvragées au bord de la lagune.", 1550, 2350, 3500, 80),
            MonumentSpec("monument_4_3", 4, 3, "Campanile de Lumière", "Brique & Bronze", "S'élève fièrement au-dessus des toits de terre cuite.", 1950, 2950, 4400, 100),
            MonumentSpec("monument_4_4", 4, 4, "Arsenal Maritime", "Chantier Royal", "Les quais d'apparat où naissent les navires d'apparat.", 2450, 3700, 5500, 125),
            MonumentSpec("monument_4_5", 4, 5, "Basilique d'Or", "Mosaïques Byzantines", "Cinq coupoles resplendissantes reflétant l'aube sur l'eau.", 3100, 4600, 6900, 155),

            MonumentSpec("monument_5_1", 5, 1, "Temple des Zéphyrs", "Albâtre Pur", "Un sanctuaire ouvert aux vents doux des hautes altitudes.", 1800, 2700, 4050, 95),
            MonumentSpec("monument_5_2", 5, 2, "Terrasse de Cristal", "Quartz & Or", "Une esplanade translucide surplombant la mer de nuages.", 2300, 3450, 5150, 120),
            MonumentSpec("monument_5_3", 5, 3, "Arc-en-Ciel de Pierre", "Voûte Suspendue", "Un pont aérien reliant deux plateaux flottants.", 2900, 4350, 6500, 145),
            MonumentSpec("monument_5_4", 5, 4, "Bibliothèque Éternelle", "Parchemins & Cèdre", "Conserve tous les plans secrets des grands maîtres.", 3600, 5400, 8100, 180),
            MonumentSpec("monument_5_5", 5, 5, "Merveille Suprême", "Chef-d'Œuvre Absolu", "Le monument ultime du 5e monde.", 4500, 6750, 10000, 220)
        )

        val archTypes = listOf(
            Triple("Portique", "Marbre Sculpté", "Une entrée monumentale marquant la porte d'entrée de la cité."),
            Triple("Beffroi", "Bronze & Pierre", "Domine les toits et sonne chaque victoire architecturale."),
            Triple("Grand Sanctuaire", "Or & Cristal", "L'ouvrage majeur couronnant le monde et son Boss.")
        )

        val generated = (6..TOTAL_WORLDS).flatMap { w ->
            val worldFactor = w.toLong()
            archTypes.mapIndexed { idx, (prefix, style, desc) ->
                val ord = idx + 1
                val baseCost = 900L + (worldFactor * 320L) + (ord * 450L)
                MonumentSpec(
                    id = "monument_${w}_$ord",
                    worldNumber = w,
                    orderIndex = ord,
                    name = "$prefix du Monde $w",
                    architecturalStyle = style,
                    description = desc,
                    tier1Cost = baseCost,
                    tier2Cost = (baseCost * 3) / 2,
                    tier3Cost = baseCost * 2 + 200L,
                    passiveBonusPerLevel = 40L + worldFactor * 12L + ord * 15L
                )
            }
        }
        val rawAll = firstFiveWorlds + generated
        var runningPrevMax = 0L
        return rawAll.mapIndexed { seqIdx, spec ->
            val stepBonus = when {
                seqIdx == 0 -> 60L
                seqIdx < 5 -> 30L
                seqIdx < 25 -> 20L
                else -> 10L
            }
            val newMaxBonus = runningPrevMax + stepBonus
            val normalized = spec.copy(
                passiveBonusPerLevel = newMaxBonus,
                prevTierMaxBonus = runningPrevMax
            )
            runningPrevMax = newMaxBonus
            normalized
        }
    }
}
