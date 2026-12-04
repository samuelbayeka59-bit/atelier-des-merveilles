package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.AtelierDataSource
import com.example.data.model.BuiltMonument
import com.example.data.model.GameProgressSummary
import com.example.data.model.LeaderboardEntry
import com.example.data.model.LevelProgress
import com.example.data.model.MonumentSpec
import com.example.data.model.ThemeMode
import com.example.data.model.UserProfile
import com.example.data.model.WheelRewardSpec
import com.example.data.model.WorldCatalog
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class GameRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : AtelierDataSource {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("L'utilisateur doit être connecté à Nexus Cloud.")
    }

    private fun currentUserEmail(): String =
        auth.currentUser?.email.orEmpty().trim().take(160)

    override fun observeProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    override fun observeLevelProgress(): Flow<List<LevelProgress>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/level_progress"
        emitAll(
            db.collection("users").document(uid).collection("level_progress")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(LevelProgress::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeBuiltMonuments(): Flow<List<BuiltMonument>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/built_monuments"
        emitAll(
            db.collection("users").document(uid).collection("built_monuments")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(BuiltMonument::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeLeaderboard(): Flow<List<LeaderboardEntry>> = flow {
        requireUserId()
        emitAll(
            db.collection("leaderboard")
                .orderBy("totalPointsEarned", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(LeaderboardEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    override suspend fun ensureProfileExists(displayNameHint: String?): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val email = currentUserEmail()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val snap = docRef.get().await()
            val safeName = (displayNameHint?.trim()?.takeIf { it.isNotEmpty() }
                ?: auth.currentUser?.displayName?.trim()?.takeIf { it.isNotEmpty() }
                ?: "Architecte").take(60)

            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "email" to email,
                    "displayName" to safeName,
                    "hasRegisteredPseudo" to (safeName != "Architecte"),
                    "currentGameId" to UserProfile.CURRENT_GAME_ID,
                    "currentGameName" to UserProfile.CURRENT_GAME_NAME,
                    "linkedGames" to listOf(UserProfile.CURRENT_GAME_NAME),
                    "points" to 250L,
                    "totalPointsEarned" to 250L,
                    "lives" to 5L,
                    "lastLifeUpdateMs" to 0L,
                    "unlimitedLivesUntilMs" to 0L,
                    "hints" to 3L,
                    "bonusMoves" to 2L,
                    "highestUnlockedLevel" to 1L,
                    "levelsCompletedCount" to 0L,
                    "gamesWonCount" to 0L,
                    "gamesLostCount" to 0L,
                    "totalStars" to 0L,
                    "monumentsBuiltCount" to 0L,
                    "adsWatchedCount" to 0L,
                    "dailyBonusCount" to 0L,
                    "lastDailyClaimDay" to 0L,
                    "wheelLastDay" to 0L,
                    "wheelFreeUsedDay" to 0L,
                    "wheelExtraAdsToday" to 0L,
                    "seniorLargeText" to false,
                    "hapticsEnabled" to true,
                    "themeMode" to ThemeMode.DARK.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                upsertLeaderboard(uid, safeName, 250L, 1L, 0L, 0L)
                syncCurrentGameSummary(
                    uid = uid,
                    email = email,
                    displayName = safeName,
                    points = 250L,
                    totalPointsEarned = 250L,
                    highestUnlockedLevel = 1L,
                    levelsCompletedCount = 0L,
                    totalStars = 0L,
                    monumentsBuiltCount = 0L
                )
            } else {
                val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val existingLinked = existing?.linkedGames.orEmpty()
                val updatedLinked = (existingLinked + UserProfile.CURRENT_GAME_NAME)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(20)
                val resolvedEmail = email.ifBlank { existing?.email.orEmpty() }
                val updateMap = mutableMapOf<String, Any>(
                    "currentGameId" to UserProfile.CURRENT_GAME_ID,
                    "currentGameName" to UserProfile.CURRENT_GAME_NAME,
                    "linkedGames" to updatedLinked,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (resolvedEmail.isNotBlank()) {
                    updateMap["email"] = resolvedEmail
                }
                docRef.update(updateMap).await()
                if (existing != null) {
                    syncCurrentGameSummary(
                        uid = uid,
                        email = resolvedEmail,
                        displayName = existing.displayName.ifBlank { safeName },
                        points = existing.points,
                        totalPointsEarned = existing.totalPointsEarned,
                        highestUnlockedLevel = existing.highestUnlockedLevel,
                        levelsCompletedCount = existing.levelsCompletedCount,
                        totalStars = existing.totalStars,
                        monumentsBuiltCount = existing.monumentsBuiltCount
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun registerDisplayName(displayName: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val clean = displayName.trim().take(60)
        if (clean.length < 2) {
            return Result.failure(IllegalArgumentException("Veuillez saisir au moins 2 caractères."))
        }
        val userRef = db.collection("users").document(uid)
        val email = currentUserEmail()
        return try {
            val payload = mutableMapOf<String, Any>(
                "displayName" to clean,
                "hasRegisteredPseudo" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (email.isNotBlank()) {
                payload["email"] = email
            }
            userRef.update(payload).await()
            val lbRef = db.collection("leaderboard").document(uid)
            val lbSnap = lbRef.get().await()
            if (lbSnap.exists()) {
                lbRef.update(
                    mapOf(
                        "displayName" to clean,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                upsertLeaderboard(uid, clean, 250L, 1L, 0L, 0L)
            }
            val userSnap = userRef.get().await()
                .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (userSnap != null) {
                syncCurrentGameSummary(
                    uid = uid,
                    email = email.ifBlank { userSnap.email },
                    displayName = clean,
                    points = userSnap.points,
                    totalPointsEarned = userSnap.totalPointsEarned,
                    highestUnlockedLevel = userSnap.highestUnlockedLevel,
                    levelsCompletedCount = userSnap.levelsCompletedCount,
                    totalStars = userSnap.totalStars,
                    monumentsBuiltCount = userSnap.monumentsBuiltCount
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    override suspend fun syncRechargedLives(newLives: Long, newLastUpdateMs: Long): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val userRef = db.collection("users").document(uid)
        val clamped = newLives.coerceIn(0L, UserProfile.MAX_LIVES)
        return try {
            userRef.update(
                mapOf(
                    "lives" to clamped,
                    "lastLifeUpdateMs" to if (clamped >= UserProfile.MAX_LIVES) 0L else newLastUpdateMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun recordLevelCompletion(
        levelNumber: Int,
        worldNumber: Int,
        starsEarned: Int,
        scoreEarned: Long,
        movesUsed: Int,
        existingProgress: LevelProgress?,
        currentProfile: UserProfile,
        allLevelsCompletedCount: Int,
        newTotalStars: Int
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val levelDocId = "level_$levelNumber"
        val levelRef = db.collection("users").document(uid).collection("level_progress").document(levelDocId)
        val userRef = db.collection("users").document(uid)
        val email = currentUserEmail().ifBlank { currentProfile.email }

        return try {
            val clampedStars = starsEarned.coerceIn(1, 3).toLong()
            val safeLevel = levelNumber.coerceIn(1, WorldCatalog.TOTAL_LEVELS).toLong()
            val safeWorld = worldNumber.coerceIn(1, WorldCatalog.TOTAL_WORLDS).toLong()
            val safeMoves = movesUsed.coerceIn(0, 2000).toLong()

            if (existingProgress == null) {
                val payload = mapOf(
                    "userId" to uid,
                    "levelNumber" to safeLevel,
                    "worldNumber" to safeWorld,
                    "stars" to clampedStars,
                    "bestScore" to scoreEarned.coerceIn(0L, 100_000_000L),
                    "bestMovesUsed" to safeMoves,
                    "completed" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                levelRef.set(payload).await()
            } else {
                val bestStars = maxOf(existingProgress.stars, clampedStars)
                val bestScore = maxOf(existingProgress.bestScore, scoreEarned.coerceIn(0L, 100_000_000L))
                val bestMoves = if (existingProgress.bestMovesUsed == 0L) safeMoves else minOf(existingProgress.bestMovesUsed, safeMoves)
                levelRef.update(
                    mapOf(
                        "stars" to bestStars,
                        "bestScore" to bestScore,
                        "bestMovesUsed" to bestMoves,
                        "completed" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val nextUnlocked = maxOf(
                currentProfile.highestUnlockedLevel,
                (levelNumber + 1).coerceAtMost(WorldCatalog.TOTAL_LEVELS).toLong()
            )
            val newPoints = (currentProfile.points + scoreEarned).coerceAtMost(1_000_000_000L)
            val newTotalPoints = (currentProfile.totalPointsEarned + scoreEarned).coerceAtMost(1_000_000_000L)
            val safeCompleted = allLevelsCompletedCount.coerceIn(0, WorldCatalog.TOTAL_LEVELS).toLong()
            val nextWonCount = (currentProfile.gamesWonCount + 1L).coerceAtMost(100_000_000L)
            val safeStarsTotal = newTotalStars.coerceIn(0, WorldCatalog.TOTAL_MAX_STARS).toLong()

            userRef.update(
                mapOf(
                    "points" to newPoints,
                    "totalPointsEarned" to newTotalPoints,
                    "highestUnlockedLevel" to nextUnlocked,
                    "levelsCompletedCount" to safeCompleted,
                    "gamesWonCount" to nextWonCount,
                    "totalStars" to safeStarsTotal,
                    "currentGameId" to UserProfile.CURRENT_GAME_ID,
                    "currentGameName" to UserProfile.CURRENT_GAME_NAME,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            upsertLeaderboard(uid, currentProfile.displayName, newTotalPoints, nextUnlocked, safeCompleted, safeStarsTotal)
            syncCurrentGameSummary(
                uid = uid,
                email = email,
                displayName = currentProfile.displayName,
                points = newPoints,
                totalPointsEarned = newTotalPoints,
                highestUnlockedLevel = nextUnlocked,
                levelsCompletedCount = safeCompleted,
                totalStars = safeStarsTotal,
                monumentsBuiltCount = currentProfile.monumentsBuiltCount
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, levelRef.path)
            Result.failure(e)
        }
    }

    override suspend fun recordLevelLoss(currentProfile: UserProfile, nowMs: Long): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val userRef = db.collection("users").document(uid)
        val nextLostCount = (currentProfile.gamesLostCount + 1L).coerceAtMost(100_000_000L)
        return try {
            if (currentProfile.isUnlimitedLivesActive(nowMs)) {
                userRef.update(
                    mapOf(
                        "gamesLostCount" to nextLostCount,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                return Result.success(Unit)
            }
            val effective = currentProfile.effectiveLives(nowMs)
            val nextLives = (effective - 1L).coerceIn(0L, UserProfile.MAX_LIVES)
            val nextTs = when {
                nextLives >= UserProfile.MAX_LIVES -> 0L
                currentProfile.lastLifeUpdateMs <= 0L -> nowMs
                else -> currentProfile.lastLifeUpdateMs
            }
            userRef.update(
                mapOf(
                    "lives" to nextLives,
                    "lastLifeUpdateMs" to nextTs,
                    "gamesLostCount" to nextLostCount,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    override suspend fun grantRewardedAdLife(currentProfile: UserProfile, nowMs: Long): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val userRef = db.collection("users").document(uid)
        return try {
            val effective = currentProfile.effectiveLives(nowMs)
            val nextLives = (effective + 1L).coerceIn(0L, UserProfile.MAX_LIVES)
            userRef.update(
                mapOf(
                    "lives" to nextLives,
                    "lastLifeUpdateMs" to if (nextLives >= UserProfile.MAX_LIVES) 0L else if (currentProfile.lastLifeUpdateMs > 0L) currentProfile.lastLifeUpdateMs else nowMs,
                    "adsWatchedCount" to (currentProfile.adsWatchedCount + 1L).coerceAtMost(10_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    override suspend fun grantRewardedAdHint(currentProfile: UserProfile): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val userRef = db.collection("users").document(uid)
        return try {
            val nextHints = (currentProfile.hints + 1L).coerceAtMost(99999L)
            userRef.update(
                mapOf(
                    "hints" to nextHints,
                    "adsWatchedCount" to (currentProfile.adsWatchedCount + 1L).coerceAtMost(10_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    override suspend fun grantRewardedAdBonusMoves(currentProfile: UserProfile): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val userRef = db.collection("users").document(uid)
        return try {
            val nextMoves = (currentProfile.bonusMoves + 1L).coerceAtMost(99999L)
            userRef.update(
                mapOf(
                    "bonusMoves" to nextMoves,
                    "adsWatchedCount" to (currentProfile.adsWatchedCount + 1L).coerceAtMost(10_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    override suspend fun activateUnlimitedLivesPass(expiresAtMs: Long): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val userRef = db.collection("users").document(uid)
        return try {
            userRef.update(
                mapOf(
                    "lives" to UserProfile.MAX_LIVES,
                    "lastLifeUpdateMs" to 0L,
                    "unlimitedLivesUntilMs" to expiresAtMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    override suspend fun consumeHintToken(currentHints: Long): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val userRef = db.collection("users").document(uid)
        return try {
            val nextHints = (currentHints - 1L).coerceAtLeast(0L)
            userRef.update(
                mapOf(
                    "hints" to nextHints,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    override suspend fun consumeBonusMoveToken(currentMoves: Long): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val userRef = db.collection("users").document(uid)
        return try {
            val nextMoves = (currentMoves - 1L).coerceAtLeast(0L)
            userRef.update(
                mapOf(
                    "bonusMoves" to nextMoves,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    override suspend fun buildOrUpgradeMonument(
        spec: MonumentSpec,
        existingMonument: BuiltMonument?,
        currentProfile: UserProfile,
        newTotalMonumentsCount: Int
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val currentTier = existingMonument?.tier?.toInt() ?: 0
        if (currentTier >= 3) {
            return Result.failure(IllegalStateException("Ce monument est déjà au niveau maximal."))
        }
        val cost = spec.costForNextTier(currentTier)
        if (currentProfile.points < cost) {
            return Result.failure(IllegalStateException("Points insuffisants pour construire ce monument."))
        }

        val monumentRef = db.collection("users").document(uid)
            .collection("built_monuments").document(spec.id)
        val userRef = db.collection("users").document(uid)
        val email = currentUserEmail().ifBlank { currentProfile.email }

        return try {
            val nextTier = (currentTier + 1).coerceIn(1, 3).toLong()
            if (existingMonument == null) {
                val payload = mapOf(
                    "userId" to uid,
                    "monumentId" to spec.id,
                    "worldNumber" to spec.worldNumber.toLong(),
                    "tier" to nextTier,
                    "pointsInvested" to cost,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                monumentRef.set(payload).await()
            } else {
                monumentRef.update(
                    mapOf(
                        "tier" to nextTier,
                        "pointsInvested" to (existingMonument.pointsInvested + cost).coerceAtMost(1_000_000_000L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val newPoints = (currentProfile.points - cost).coerceAtLeast(0L)
            val safeMonuments = newTotalMonumentsCount.coerceIn(0, 500).toLong()
            userRef.update(
                mapOf(
                    "points" to newPoints,
                    "monumentsBuiltCount" to safeMonuments,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            syncCurrentGameSummary(
                uid = uid,
                email = email,
                displayName = currentProfile.displayName,
                points = newPoints,
                totalPointsEarned = currentProfile.totalPointsEarned,
                highestUnlockedLevel = currentProfile.highestUnlockedLevel,
                levelsCompletedCount = currentProfile.levelsCompletedCount,
                totalStars = currentProfile.totalStars,
                monumentsBuiltCount = safeMonuments
            )

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, monumentRef.path)
            Result.failure(e)
        }
    }

    override suspend fun claimDailyBonus(currentProfile: UserProfile, todayEpochDay: Long): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val userRef = db.collection("users").document(uid)
        val email = currentUserEmail().ifBlank { currentProfile.email }
        return try {
            if (currentProfile.lastDailyClaimDay >= todayEpochDay) {
                return Result.failure(IllegalStateException("Coffre quotidien déjà récupéré aujourd'hui."))
            }
            val newPoints = (currentProfile.points + 250L).coerceAtMost(1_000_000_000L)
            val newTotalPoints = (currentProfile.totalPointsEarned + 250L).coerceAtMost(1_000_000_000L)
            userRef.update(
                mapOf(
                    "points" to newPoints,
                    "totalPointsEarned" to newTotalPoints,
                    "hints" to (currentProfile.hints + 1L).coerceAtMost(99999L),
                    "dailyBonusCount" to (currentProfile.dailyBonusCount + 1L).coerceAtMost(1_000_000L),
                    "lastDailyClaimDay" to todayEpochDay.coerceIn(0L, 10_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            upsertLeaderboard(
                uid, currentProfile.displayName, newTotalPoints,
                currentProfile.highestUnlockedLevel, currentProfile.levelsCompletedCount, currentProfile.totalStars
            )
            syncCurrentGameSummary(
                uid = uid,
                email = email,
                displayName = currentProfile.displayName,
                points = newPoints,
                totalPointsEarned = newTotalPoints,
                highestUnlockedLevel = currentProfile.highestUnlockedLevel,
                levelsCompletedCount = currentProfile.levelsCompletedCount,
                totalStars = currentProfile.totalStars,
                monumentsBuiltCount = currentProfile.monumentsBuiltCount
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    override suspend fun claimWheelSpinReward(
        currentProfile: UserProfile,
        reward: WheelRewardSpec,
        usedRewardedAd: Boolean,
        todayEpochDay: Long,
        nowMs: Long
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val currentAdsToday = currentProfile.wheelAdsUsedToday(todayEpochDay)
        if (!usedRewardedAd && !currentProfile.canSpinWheelFree(todayEpochDay)) {
            return Result.failure(IllegalStateException("Tour gratuit déjà utilisé aujourd'hui."))
        }
        if (usedRewardedAd && currentAdsToday >= UserProfile.MAX_WHEEL_ADS_PER_DAY) {
            return Result.failure(IllegalStateException("Limite de 5 tours publicitaires atteinte pour aujourd'hui."))
        }
        val userRef = db.collection("users").document(uid)
        val email = currentUserEmail().ifBlank { currentProfile.email }
        return try {
            val effectiveLives = currentProfile.effectiveLives(nowMs)
            val nextLives = (effectiveLives + reward.addLives).coerceIn(0L, UserProfile.MAX_LIVES)
            val newPoints = (currentProfile.points + reward.addPoints).coerceAtMost(1_000_000_000L)
            val newTotalPoints = (currentProfile.totalPointsEarned + reward.addPoints).coerceAtMost(1_000_000_000L)
            userRef.update(
                mapOf(
                    "points" to newPoints,
                    "totalPointsEarned" to newTotalPoints,
                    "lives" to nextLives,
                    "lastLifeUpdateMs" to if (nextLives >= UserProfile.MAX_LIVES) 0L else currentProfile.lastLifeUpdateMs,
                    "hints" to (currentProfile.hints + reward.addHints).coerceAtMost(99999L),
                    "bonusMoves" to (currentProfile.bonusMoves + reward.addBonusMoves).coerceAtMost(99999L),
                    "adsWatchedCount" to (currentProfile.adsWatchedCount + if (usedRewardedAd) 1L else 0L),
                    "wheelLastDay" to todayEpochDay,
                    "wheelFreeUsedDay" to if (!usedRewardedAd) todayEpochDay else currentProfile.wheelFreeUsedDay,
                    "wheelExtraAdsToday" to (if (usedRewardedAd) currentAdsToday + 1 else currentAdsToday).toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (reward.addPoints > 0L) {
                upsertLeaderboard(
                    uid, currentProfile.displayName, newTotalPoints,
                    currentProfile.highestUnlockedLevel, currentProfile.levelsCompletedCount, currentProfile.totalStars
                )
                syncCurrentGameSummary(
                    uid = uid,
                    email = email,
                    displayName = currentProfile.displayName,
                    points = newPoints,
                    totalPointsEarned = newTotalPoints,
                    highestUnlockedLevel = currentProfile.highestUnlockedLevel,
                    levelsCompletedCount = currentProfile.levelsCompletedCount,
                    totalStars = currentProfile.totalStars,
                    monumentsBuiltCount = currentProfile.monumentsBuiltCount
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    override suspend fun purchaseShopItem(
        currentProfile: UserProfile,
        costPoints: Long,
        addLives: Long,
        addHints: Long,
        addBonusMoves: Long,
        nowMs: Long
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        if (currentProfile.points < costPoints) {
            return Result.failure(IllegalStateException("Points insuffisants."))
        }
        val userRef = db.collection("users").document(uid)
        val email = currentUserEmail().ifBlank { currentProfile.email }
        return try {
            val effectiveLives = currentProfile.effectiveLives(nowMs)
            val nextLives = (effectiveLives + addLives).coerceIn(0L, UserProfile.MAX_LIVES)
            val newPoints = (currentProfile.points - costPoints).coerceAtLeast(0L)
            userRef.update(
                mapOf(
                    "points" to newPoints,
                    "lives" to nextLives,
                    "lastLifeUpdateMs" to if (nextLives >= UserProfile.MAX_LIVES) 0L else currentProfile.lastLifeUpdateMs,
                    "hints" to (currentProfile.hints + addHints).coerceIn(0L, 99999L),
                    "bonusMoves" to (currentProfile.bonusMoves + addBonusMoves).coerceIn(0L, 99999L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            syncCurrentGameSummary(
                uid = uid,
                email = email,
                displayName = currentProfile.displayName,
                points = newPoints,
                totalPointsEarned = currentProfile.totalPointsEarned,
                highestUnlockedLevel = currentProfile.highestUnlockedLevel,
                levelsCompletedCount = currentProfile.levelsCompletedCount,
                totalStars = currentProfile.totalStars,
                monumentsBuiltCount = currentProfile.monumentsBuiltCount
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    override suspend fun updatePreferences(
        seniorLargeText: Boolean,
        hapticsEnabled: Boolean,
        themeMode: ThemeMode
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val userRef = db.collection("users").document(uid)
        return try {
            userRef.update(
                mapOf(
                    "seniorLargeText" to seniorLargeText,
                    "hapticsEnabled" to hapticsEnabled,
                    "themeMode" to themeMode.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    private suspend fun syncCurrentGameSummary(
        uid: String,
        email: String,
        displayName: String,
        points: Long,
        totalPointsEarned: Long,
        highestUnlockedLevel: Long,
        levelsCompletedCount: Long,
        totalStars: Long,
        monumentsBuiltCount: Long
    ) {
        try {
            val gameRef = db.collection("users").document(uid)
                .collection("games").document(UserProfile.CURRENT_GAME_ID)
            val snap = gameRef.get().await()
            val cleanName = displayName.trim().ifBlank { "Architecte" }.take(60)
            val cleanEmail = email.trim().take(160)
            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "gameId" to UserProfile.CURRENT_GAME_ID,
                    "gameName" to UserProfile.CURRENT_GAME_NAME,
                    "displayName" to cleanName,
                    "points" to points.coerceAtLeast(0L),
                    "totalPointsEarned" to totalPointsEarned.coerceAtLeast(0L),
                    "highestUnlockedLevel" to highestUnlockedLevel.coerceIn(1L, 5000L),
                    "levelsCompletedCount" to levelsCompletedCount.coerceIn(0L, 5000L),
                    "totalStars" to totalStars.coerceIn(0L, 15000L),
                    "monumentsBuiltCount" to monumentsBuiltCount.coerceIn(0L, 500L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanEmail.isNotBlank()) {
                    payload["email"] = cleanEmail
                }
                gameRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "gameName" to UserProfile.CURRENT_GAME_NAME,
                    "displayName" to cleanName,
                    "points" to points.coerceAtLeast(0L),
                    "totalPointsEarned" to totalPointsEarned.coerceAtLeast(0L),
                    "highestUnlockedLevel" to highestUnlockedLevel.coerceIn(1L, 5000L),
                    "levelsCompletedCount" to levelsCompletedCount.coerceIn(0L, 5000L),
                    "totalStars" to totalStars.coerceIn(0L, 15000L),
                    "monumentsBuiltCount" to monumentsBuiltCount.coerceIn(0L, 500L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanEmail.isNotBlank()) {
                    updates["email"] = cleanEmail
                }
                gameRef.update(updates).await()
            }
        } catch (_: Exception) {
            // Non-fatal if subcollection summary lags
        }
    }

    private suspend fun upsertLeaderboard(
        uid: String,
        displayName: String,
        totalPointsEarned: Long,
        highestUnlockedLevel: Long,
        levelsCompletedCount: Long,
        totalStars: Long
    ) {
        try {
            val lbRef = db.collection("leaderboard").document(uid)
            val snap = lbRef.get().await()
            if (!snap.exists()) {
                lbRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to displayName.take(60),
                        "totalPointsEarned" to totalPointsEarned,
                        "highestUnlockedLevel" to highestUnlockedLevel,
                        "levelsCompletedCount" to levelsCompletedCount,
                        "totalStars" to totalStars,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                lbRef.update(
                    mapOf(
                        "displayName" to displayName.take(60),
                        "totalPointsEarned" to totalPointsEarned,
                        "highestUnlockedLevel" to highestUnlockedLevel,
                        "levelsCompletedCount" to levelsCompletedCount,
                        "totalStars" to totalStars,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (_: Exception) {
            // Non-fatal if leaderboard sync lags
        }
    }
}
