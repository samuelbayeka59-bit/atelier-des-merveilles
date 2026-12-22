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
import com.example.data.local.LocalGameRepository
import com.example.data.local.RealLeaderboardStore
import com.example.util.ExternalLinkOpener
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

class GameRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val appContext: Context? = null,
    private val realLeaderboardStore: RealLeaderboardStore? = appContext?.let { RealLeaderboardStore(it) }
) : AtelierDataSource {
    private val mirrors = ConcurrentHashMap<String, LocalGameRepository>()

    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth,
        appContext = context.applicationContext,
        realLeaderboardStore = RealLeaderboardStore(context.applicationContext)
    )

    private fun localMirror(uid: String): LocalGameRepository? {
        val ctx = appContext ?: return null
        val store = realLeaderboardStore ?: RealLeaderboardStore(ctx)
        return mirrors.getOrPut(uid) {
            LocalGameRepository(ctx, accountId = uid, realLeaderboardStore = store)
        }
    }

    private fun isOnlineNow(): Boolean =
        appContext?.let { ExternalLinkOpener.hasInternetConnection(it) } ?: true

    private suspend fun <T> awaitCloudWrite(task: Task<T>) {
        if (!isOnlineNow()) return
        withTimeoutOrNull(3000L) {
            runCatching { task.await() }
        }
    }

    private suspend fun getDocOfflineSafe(docRef: DocumentReference): DocumentSnapshot? {
        if (isOnlineNow()) {
            val live = withTimeoutOrNull(3000L) {
                runCatching { docRef.get().await() }.getOrNull()
            }
            if (live != null) return live
        }
        return runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("L'utilisateur doit être connecté à Nexus Cloud.")
    }

    private fun currentUserEmail(): String =
        auth.currentUser?.email.orEmpty().trim().take(160)

    override fun observeProfile(): Flow<UserProfile?> = callbackFlow {
        val uid = requireUserId()
        val path = "users/$uid"
        val mirror = localMirror(uid)
        mirror?.getCachedProfileSnapshot()?.let { trySend(it) }

        val localJob = mirror?.let { m ->
            launch {
                m.observeProfile().collect { cached ->
                    if (cached != null) trySend(cached)
                }
            }
        }

        val remoteJob = launch {
            db.collection("users").document(uid)
                .snapshots()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    val fallback = mirror?.getCachedProfileSnapshot() ?: run {
                        mirror?.ensureProfileExists(auth.currentUser?.displayName)
                        mirror?.getCachedProfileSnapshot() ?: UserProfile(
                            id = uid,
                            userId = uid,
                            displayName = auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Architecte"
                        )
                    }
                    trySend(fallback)
                }
                .collect { snapshot ->
                    val mergedPair = resolveMergedProfile(snapshot, mirror)
                    if (mergedPair != null) {
                        val (merged, needsUndoSync) = mergedPair
                        if (needsUndoSync && isOnlineNow()) {
                            launch { pushPendingUndosToCloud(uid, merged) }
                        }
                        val local = mirror?.getCachedProfileSnapshot()
                        val shouldMirror = local == null ||
                            !snapshot.metadata.isFromCache ||
                            merged.totalPointsEarned >= local.totalPointsEarned
                        if (shouldMirror) {
                            mirror?.mirrorCloudProfile(merged)
                            trySend(merged)
                        }
                    } else if (mirror?.getCachedProfileSnapshot() == null) {
                        trySend(null)
                    }
                }
        }

        awaitClose {
            localJob?.cancel()
            remoteJob.cancel()
        }
    }

    override fun observeLevelProgress(): Flow<List<LevelProgress>> = callbackFlow {
        val uid = requireUserId()
        val path = "users/$uid/level_progress"
        val mirror = localMirror(uid)
        trySend(mirror?.getCachedLevelsSnapshot().orEmpty())

        val localJob = mirror?.let { m ->
            launch {
                m.observeLevelProgress().collect { cached ->
                    trySend(cached)
                }
            }
        }

        val remoteJob = launch {
            db.collection("users").document(uid).collection("level_progress")
                .snapshots()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    trySend(mirror?.getCachedLevelsSnapshot().orEmpty())
                }
                .collect { snapshot ->
                    val list = snapshot.toObjects(
                        LevelProgress::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    val local = mirror?.getCachedLevelsSnapshot().orEmpty()
                    if (list.isNotEmpty() || !snapshot.metadata.isFromCache || local.isEmpty()) {
                        mirror?.mirrorCloudLevels(list)
                        trySend(list)
                    }
                }
        }

        awaitClose {
            localJob?.cancel()
            remoteJob.cancel()
        }
    }

    override fun observeBuiltMonuments(): Flow<List<BuiltMonument>> = callbackFlow {
        val uid = requireUserId()
        val path = "users/$uid/built_monuments"
        val mirror = localMirror(uid)
        trySend(mirror?.getCachedMonumentsSnapshot().orEmpty())

        val localJob = mirror?.let { m ->
            launch {
                m.observeBuiltMonuments().collect { cached ->
                    trySend(cached)
                }
            }
        }

        val remoteJob = launch {
            db.collection("users").document(uid).collection("built_monuments")
                .snapshots()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    trySend(mirror?.getCachedMonumentsSnapshot().orEmpty())
                }
                .collect { snapshot ->
                    val list = snapshot.toObjects(
                        BuiltMonument::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    val local = mirror?.getCachedMonumentsSnapshot().orEmpty()
                    if (list.isNotEmpty() || !snapshot.metadata.isFromCache || local.isEmpty()) {
                        mirror?.mirrorCloudMonuments(list)
                        trySend(list)
                    }
                }
        }

        awaitClose {
            localJob?.cancel()
            remoteJob.cancel()
        }
    }

    override fun observeLeaderboard(): Flow<List<LeaderboardEntry>> = callbackFlow {
        requireUserId()
        val store = realLeaderboardStore
        store?.entries?.value?.let { trySend(it) }

        val localJob = store?.let { s ->
            launch {
                s.entries.collect { cached ->
                    trySend(cached)
                }
            }
        }

        val remoteJob = launch {
            db.collection("leaderboard")
                .orderBy("totalPointsEarned", Query.Direction.DESCENDING)
                .limit(500)
                .snapshots()
                .catch { error ->
                    if (error is CancellationException) throw error
                    trySend(store?.entries?.value.orEmpty())
                }
                .collect { snapshot ->
                    val entries = snapshot.toObjects(
                        LeaderboardEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    if (entries.isNotEmpty()) {
                        store?.mergeCloudEntries(entries)
                        trySend(store?.entries?.value ?: entries)
                    } else if (store == null) {
                        trySend(emptyList())
                    }
                }
        }

        awaitClose {
            localJob?.cancel()
            remoteJob.cancel()
        }
    }

    override suspend fun ensureProfileExists(displayNameHint: String?): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val email = currentUserEmail()
            val mirror = localMirror(uid)
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val safeName = (displayNameHint?.trim()?.takeIf { it.isNotEmpty() }
                ?: auth.currentUser?.displayName?.trim()?.takeIf { it.isNotEmpty() }
                ?: "Architecte").take(60)

            val snap = getDocOfflineSafe(docRef)
            if (snap == null) {
                mirror?.ensureProfileExists(safeName)
                val cached = mirror?.getCachedProfileSnapshot()
                if (cached != null) {
                    upsertLeaderboard(
                        uid = uid,
                        displayName = cached.displayName,
                        totalPointsEarned = cached.totalPointsEarned,
                        highestUnlockedLevel = cached.highestUnlockedLevel,
                        levelsCompletedCount = cached.levelsCompletedCount,
                        totalStars = cached.totalStars,
                        gamesWonCount = cached.gamesWonCount,
                        gamesLostCount = cached.gamesLostCount
                    )
                }
                return Result.success(Unit)
            }

            if (!snap.exists()) {
                val initialProfile = UserProfile(
                    id = uid,
                    userId = uid,
                    email = email,
                    displayName = safeName,
                    hasRegisteredPseudo = (safeName != "Architecte"),
                    currentGameId = UserProfile.CURRENT_GAME_ID,
                    currentGameName = UserProfile.CURRENT_GAME_NAME,
                    linkedGames = listOf(UserProfile.CURRENT_GAME_NAME),
                    points = 250L,
                    totalPointsEarned = 250L,
                    lives = UserProfile.MAX_LIVES,
                    hints = 3L,
                    bonusMoves = 2L,
                    undos = UserProfile.DEFAULT_INITIAL_UNDOS,
                    highestUnlockedLevel = 1L
                )
                mirror?.mirrorCloudProfile(initialProfile)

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
                    "undos" to UserProfile.DEFAULT_INITIAL_UNDOS,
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
                    "diamonds" to 0L,
                    "loginStreakDays" to 0L,
                    "lastLoginStreakDay" to 0L,
                    "weeklyStreakRewardDay" to 0L,
                    "bestComboStreak" to 0L,
                    "fantasticLevelsCompleted" to 0L,
                    "dailyChallengesCompletedToday" to 0L,
                    "dailyChallengeDay" to 0L,
                    "claimedChallengeIds" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                awaitCloudWrite(docRef.set(payload))
                upsertLeaderboard(uid, safeName, 250L, 1L, 0L, 0L, 0L, 0L)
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
                val mergedPair = resolveMergedProfile(snap, mirror)
                val existing = mergedPair?.first
                val needsUndoSync = mergedPair?.second == true || mirror?.hasPendingUndoSync() == true
                val existingLinked = existing?.linkedGames.orEmpty()
                val updatedLinked = (existingLinked + UserProfile.CURRENT_GAME_NAME)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(20)
                val resolvedEmail = email.ifBlank { existing?.email.orEmpty() }
                if (existing != null) {
                    val localCached = mirror?.getCachedProfileSnapshot()
                    if (localCached == null || existing.totalPointsEarned >= localCached.totalPointsEarned) {
                        mirror?.mirrorCloudProfile(
                            existing.copy(
                                email = resolvedEmail,
                                linkedGames = updatedLinked
                            )
                        )
                    }
                }
                val updateMap = mutableMapOf<String, Any>(
                    "currentGameId" to UserProfile.CURRENT_GAME_ID,
                    "currentGameName" to UserProfile.CURRENT_GAME_NAME,
                    "linkedGames" to updatedLinked,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (resolvedEmail.isNotBlank()) {
                    updateMap["email"] = resolvedEmail
                }
                if (needsUndoSync && existing != null) {
                    updateMap["undos"] = existing.undos.coerceIn(0L, 99999L)
                    updateMap["adsWatchedCount"] = existing.adsWatchedCount.coerceIn(0L, 10_000_000L)
                }
                awaitCloudWrite(docRef.update(updateMap))
                val effectiveProfile = mirror?.getCachedProfileSnapshot() ?: existing
                if (effectiveProfile != null) {
                    upsertLeaderboard(
                        uid = uid,
                        displayName = effectiveProfile.displayName.ifBlank { safeName },
                        totalPointsEarned = effectiveProfile.totalPointsEarned,
                        highestUnlockedLevel = effectiveProfile.highestUnlockedLevel,
                        levelsCompletedCount = effectiveProfile.levelsCompletedCount,
                        totalStars = effectiveProfile.totalStars,
                        gamesWonCount = effectiveProfile.gamesWonCount,
                        gamesLostCount = effectiveProfile.gamesLostCount
                    )
                    syncCurrentGameSummary(
                        uid = uid,
                        email = resolvedEmail,
                        displayName = effectiveProfile.displayName.ifBlank { safeName },
                        points = effectiveProfile.points,
                        totalPointsEarned = effectiveProfile.totalPointsEarned,
                        highestUnlockedLevel = effectiveProfile.highestUnlockedLevel,
                        levelsCompletedCount = effectiveProfile.levelsCompletedCount,
                        totalStars = effectiveProfile.totalStars,
                        monumentsBuiltCount = effectiveProfile.monumentsBuiltCount
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val uid = auth.currentUser?.uid
            val mirror = uid?.let { localMirror(it) }
            if (mirror != null) {
                mirror.ensureProfileExists(displayNameHint)
                Result.success(Unit)
            } else {
                handleFirestoreError(e, OperationType.CREATE, docPath)
                Result.failure(e)
            }
        }
    }

    override suspend fun registerDisplayName(displayName: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val clean = displayName.trim().take(60)
        if (clean.length < 2) {
            return Result.failure(IllegalArgumentException("Veuillez saisir au moins 2 caractères."))
        }
        val mirror = localMirror(uid)
        mirror?.registerDisplayName(clean)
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
            val cachedBeforeUpdate = mirror?.getCachedProfileSnapshot()
            if (cachedBeforeUpdate != null &&
                (mirror.hasPendingUndoSync() || cachedBeforeUpdate.undos < UserProfile.DEFAULT_INITIAL_UNDOS)
            ) {
                payload["undos"] = cachedBeforeUpdate.undos.coerceIn(0L, 99999L)
            }
            awaitCloudWrite(userRef.update(payload))
            val docSnap = getDocOfflineSafe(userRef)
            val userSnap = docSnap?.let { resolveMergedProfile(it, mirror)?.first }
                ?: mirror?.getCachedProfileSnapshot()
            if (userSnap != null) {
                upsertLeaderboard(
                    uid = uid,
                    displayName = clean,
                    totalPointsEarned = userSnap.totalPointsEarned,
                    highestUnlockedLevel = userSnap.highestUnlockedLevel,
                    levelsCompletedCount = userSnap.levelsCompletedCount,
                    totalStars = userSnap.totalStars,
                    gamesWonCount = userSnap.gamesWonCount,
                    gamesLostCount = userSnap.gamesLostCount
                )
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
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    override suspend fun syncRechargedLives(newLives: Long, newLastUpdateMs: Long): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        localMirror(uid)?.syncRechargedLives(newLives, newLastUpdateMs)
        val userRef = db.collection("users").document(uid)
        val clamped = newLives.coerceIn(0L, UserProfile.MAX_LIVES)
        return try {
            awaitCloudWrite(
                userRef.update(
                    mapOf(
                        "lives" to clamped,
                        "lastLifeUpdateMs" to if (clamped >= UserProfile.MAX_LIVES) 0L else newLastUpdateMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(Unit)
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
        newTotalStars: Int,
        diamondsEarned: Long,
        bestComboInRun: Int,
        isFantasticLevel: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val levelDocId = "level_$levelNumber"
        val levelRef = db.collection("users").document(uid).collection("level_progress").document(levelDocId)
        val userRef = db.collection("users").document(uid)
        val email = currentUserEmail().ifBlank { currentProfile.email }

        localMirror(uid)?.recordLevelCompletion(
            levelNumber = levelNumber,
            worldNumber = worldNumber,
            starsEarned = starsEarned,
            scoreEarned = scoreEarned,
            movesUsed = movesUsed,
            existingProgress = existingProgress,
            currentProfile = currentProfile,
            allLevelsCompletedCount = allLevelsCompletedCount,
            newTotalStars = newTotalStars,
            diamondsEarned = diamondsEarned,
            bestComboInRun = bestComboInRun,
            isFantasticLevel = isFantasticLevel
        )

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
                awaitCloudWrite(levelRef.set(payload))
            } else {
                val bestStars = maxOf(existingProgress.stars, clampedStars)
                val bestScore = maxOf(existingProgress.bestScore, scoreEarned.coerceIn(0L, 100_000_000L))
                val bestMoves = if (existingProgress.bestMovesUsed == 0L) safeMoves else minOf(existingProgress.bestMovesUsed, safeMoves)
                awaitCloudWrite(
                    levelRef.update(
                        mapOf(
                            "stars" to bestStars,
                            "bestScore" to bestScore,
                            "bestMovesUsed" to bestMoves,
                            "completed" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                )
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
            val newDiamonds = (currentProfile.diamonds + diamondsEarned.coerceAtLeast(0L)).coerceAtMost(100_000_000L)
            val newComboBest = maxOf(currentProfile.bestComboStreak, bestComboInRun.toLong()).coerceAtMost(1_000_000L)
            val newFantasticCompleted = if (isFantasticLevel && existingProgress?.completed != true) {
                (currentProfile.fantasticLevelsCompleted + 1L).coerceAtMost(10_000L)
            } else {
                currentProfile.fantasticLevelsCompleted
            }

            awaitCloudWrite(
                userRef.update(
                    mapOf(
                        "points" to newPoints,
                        "totalPointsEarned" to newTotalPoints,
                        "highestUnlockedLevel" to nextUnlocked,
                        "levelsCompletedCount" to safeCompleted,
                        "gamesWonCount" to nextWonCount,
                        "totalStars" to safeStarsTotal,
                        "diamonds" to newDiamonds,
                        "bestComboStreak" to newComboBest,
                        "fantasticLevelsCompleted" to newFantasticCompleted,
                        "currentGameId" to UserProfile.CURRENT_GAME_ID,
                        "currentGameName" to UserProfile.CURRENT_GAME_NAME,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )

            upsertLeaderboard(
                uid = uid,
                displayName = currentProfile.displayName,
                totalPointsEarned = newTotalPoints,
                highestUnlockedLevel = nextUnlocked,
                levelsCompletedCount = safeCompleted,
                totalStars = safeStarsTotal,
                gamesWonCount = nextWonCount,
                gamesLostCount = currentProfile.gamesLostCount
            )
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
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    override suspend fun recordLevelLoss(currentProfile: UserProfile, nowMs: Long): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val userRef = db.collection("users").document(uid)
        val nextLostCount = (currentProfile.gamesLostCount + 1L).coerceAtMost(100_000_000L)
        localMirror(uid)?.recordLevelLoss(currentProfile, nowMs)

        return try {
            if (currentProfile.isUnlimitedLivesActive(nowMs)) {
                awaitCloudWrite(
                    userRef.update(
                        mapOf(
                            "gamesLostCount" to nextLostCount,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                )
            } else {
                val effective = currentProfile.effectiveLives(nowMs)
                val nextLives = (effective - 1L).coerceIn(0L, UserProfile.MAX_LIVES)
                val nextTs = when {
                    nextLives >= UserProfile.MAX_LIVES -> 0L
                    currentProfile.lastLifeUpdateMs <= 0L -> nowMs
                    else -> currentProfile.lastLifeUpdateMs
                }
                awaitCloudWrite(
                    userRef.update(
                        mapOf(
                            "lives" to nextLives,
                            "lastLifeUpdateMs" to nextTs,
                            "gamesLostCount" to nextLostCount,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                )
            }
            upsertLeaderboard(
                uid = uid,
                displayName = currentProfile.displayName,
                totalPointsEarned = currentProfile.totalPointsEarned,
                highestUnlockedLevel = currentProfile.highestUnlockedLevel,
                levelsCompletedCount = currentProfile.levelsCompletedCount,
                totalStars = currentProfile.totalStars,
                gamesWonCount = currentProfile.gamesWonCount,
                gamesLostCount = nextLostCount
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    override suspend fun grantRewardedAdLife(currentProfile: UserProfile, nowMs: Long): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        localMirror(uid)?.grantRewardedAdLife(currentProfile, nowMs)
        val userRef = db.collection("users").document(uid)
        return try {
            val effective = currentProfile.effectiveLives(nowMs)
            val nextLives = (effective + 1L).coerceIn(0L, UserProfile.MAX_LIVES)
            awaitCloudWrite(
                userRef.update(
                    mapOf(
                        "lives" to nextLives,
                        "lastLifeUpdateMs" to if (nextLives >= UserProfile.MAX_LIVES) 0L else if (currentProfile.lastLifeUpdateMs > 0L) currentProfile.lastLifeUpdateMs else nowMs,
                        "adsWatchedCount" to (currentProfile.adsWatchedCount + 1L).coerceAtMost(10_000_000L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    override suspend fun grantRewardedAdHint(currentProfile: UserProfile): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        localMirror(uid)?.grantRewardedAdHint(currentProfile)
        val userRef = db.collection("users").document(uid)
        return try {
            val nextHints = (currentProfile.hints + 1L).coerceAtMost(99999L)
            awaitCloudWrite(
                userRef.update(
                    mapOf(
                        "hints" to nextHints,
                        "adsWatchedCount" to (currentProfile.adsWatchedCount + 1L).coerceAtMost(10_000_000L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    override suspend fun grantRewardedAdBonusMoves(currentProfile: UserProfile): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        localMirror(uid)?.grantRewardedAdBonusMoves(currentProfile)
        val userRef = db.collection("users").document(uid)
        return try {
            val nextMoves = (currentProfile.bonusMoves + 1L).coerceAtMost(99999L)
            awaitCloudWrite(
                userRef.update(
                    mapOf(
                        "bonusMoves" to nextMoves,
                        "adsWatchedCount" to (currentProfile.adsWatchedCount + 1L).coerceAtMost(10_000_000L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    override suspend fun grantRewardedAdUndos(
        currentProfile: UserProfile,
        count: Long,
        adsWatchedDelta: Long
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val updatedLocal = localMirror(uid)?.grantRewardedAdUndosAndGetProfile(
            currentProfile = currentProfile,
            count = count,
            adsWatchedDelta = adsWatchedDelta
        )
        val userRef = db.collection("users").document(uid)
        return try {
            val nextUndos = updatedLocal?.undos
                ?: (currentProfile.undos + count.coerceAtLeast(1L)).coerceAtMost(99999L)
            val nextAds = updatedLocal?.adsWatchedCount
                ?: (currentProfile.adsWatchedCount + adsWatchedDelta.coerceAtLeast(1L)).coerceAtMost(10_000_000L)
            awaitCloudWrite(
                userRef.update(
                    mapOf(
                        "undos" to nextUndos,
                        "adsWatchedCount" to nextAds,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    override suspend fun activateUnlimitedLivesPass(expiresAtMs: Long): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        localMirror(uid)?.activateUnlimitedLivesPass(expiresAtMs)
        val userRef = db.collection("users").document(uid)
        return try {
            awaitCloudWrite(
                userRef.update(
                    mapOf(
                        "lives" to UserProfile.MAX_LIVES,
                        "lastLifeUpdateMs" to 0L,
                        "unlimitedLivesUntilMs" to expiresAtMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    override suspend fun consumeHintToken(currentHints: Long): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        localMirror(uid)?.consumeHintToken(currentHints)
        val userRef = db.collection("users").document(uid)
        return try {
            val nextHints = (currentHints - 1L).coerceAtLeast(0L)
            awaitCloudWrite(
                userRef.update(
                    mapOf(
                        "hints" to nextHints,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    override suspend fun consumeBonusMoveToken(currentMoves: Long): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        localMirror(uid)?.consumeBonusMoveToken(currentMoves)
        val userRef = db.collection("users").document(uid)
        return try {
            val nextMoves = (currentMoves - 1L).coerceAtLeast(0L)
            awaitCloudWrite(
                userRef.update(
                    mapOf(
                        "bonusMoves" to nextMoves,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    override suspend fun consumeUndoToken(currentUndos: Long): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val mirror = localMirror(uid)
        val updatedLocal = if (mirror != null) {
            mirror.consumeUndoTokenAndGetProfile(currentUndos)
                ?: return Result.failure(IllegalStateException("Plus d'annulations disponibles."))
        } else null
        val userRef = db.collection("users").document(uid)
        return try {
            val nextUndos = updatedLocal?.undos ?: (currentUndos - 1L).coerceAtLeast(0L)
            awaitCloudWrite(
                userRef.update(
                    mapOf(
                        "undos" to nextUndos,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    private fun resolveMergedProfile(
        snapshot: DocumentSnapshot,
        mirror: LocalGameRepository?
    ): Pair<UserProfile, Boolean>? {
        if (!snapshot.exists()) return null
        val raw = snapshot.toObject(
            UserProfile::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        ) ?: return null
        val local = mirror?.getCachedProfileSnapshot()
        val serverHasUndos = snapshot.contains("undos")
        val serverUndos = if (serverHasUndos) snapshot.getLong("undos") ?: raw.undos else null
        val hasPendingUndo = mirror?.hasPendingUndoSync() == true
        val isServerAck = !snapshot.metadata.isFromCache && !snapshot.metadata.hasPendingWrites()

        val decision = UndoSyncPolicy.resolve(
            rawServerUndos = raw.undos,
            serverHasUndos = serverHasUndos,
            serverUndos = serverUndos,
            serverAdsWatched = raw.adsWatchedCount,
            localUndos = local?.undos,
            localAdsWatched = local?.adsWatchedCount ?: 0L,
            hasPendingUndoSync = hasPendingUndo,
            isServerAck = isServerAck
        )
        if (mirror != null) {
            if (decision.shouldClearPendingSync) {
                mirror.clearPendingUndoSync()
            } else if (decision.shouldMarkPendingSync) {
                mirror.markPendingUndoSync()
            }
        }

        val merged = if (decision.resolvedUndos != raw.undos) {
            raw.copy(undos = decision.resolvedUndos)
        } else {
            raw
        }
        return merged to decision.needsCloudUndoSync
    }

    private suspend fun pushPendingUndosToCloud(uid: String, profile: UserProfile) {
        if (!isOnlineNow()) return
        try {
            val userRef = db.collection("users").document(uid)
            awaitCloudWrite(
                userRef.update(
                    mapOf(
                        "undos" to profile.undos.coerceIn(0L, 99999L),
                        "adsWatchedCount" to profile.adsWatchedCount.coerceIn(0L, 10_000_000L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
        } catch (_: Exception) {
            // Pending sync flag remains set until server ack confirms match
        }
    }

    override suspend fun buildOrUpgradeMonument(
        spec: MonumentSpec,
        existingMonument: BuiltMonument?,
        currentProfile: UserProfile,
        newTotalMonumentsCount: Int,
        diamondsBonusOnComplete: Long
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val currentTier = existingMonument?.tier?.toInt() ?: 0
        if (currentTier >= WorldCatalog.MAX_MONUMENT_TIER) {
            return Result.failure(IllegalStateException("Ce monument est déjà au niveau maximal."))
        }
        val prevSpec = WorldCatalog.previousMonument(spec)
        if (prevSpec != null) {
            val cachedPrevTier = localMirror(uid)?.getCachedMonumentsSnapshot()
                ?.firstOrNull { it.monumentId == prevSpec.id }?.tier ?: 0L
            val prevTier = if (cachedPrevTier >= WorldCatalog.MAX_MONUMENT_TIER.toLong()) {
                cachedPrevTier
            } else {
                val prevDoc = getDocOfflineSafe(
                    db.collection("users").document(uid)
                        .collection("built_monuments").document(prevSpec.id)
                )
                prevDoc?.getLong("tier") ?: cachedPrevTier
            }
            if (prevTier < WorldCatalog.MAX_MONUMENT_TIER.toLong()) {
                return Result.failure(
                    IllegalStateException("Terminez d'abord « ${prevSpec.name} » au niveau maximal.")
                )
            }
        }
        val cost = spec.costForNextTier(currentTier)
        if (currentProfile.points < cost) {
            return Result.failure(IllegalStateException("Points insuffisants pour construire ce monument."))
        }

        val mirrorResult = localMirror(uid)?.buildOrUpgradeMonument(
            spec = spec,
            existingMonument = existingMonument,
            currentProfile = currentProfile,
            newTotalMonumentsCount = newTotalMonumentsCount,
            diamondsBonusOnComplete = diamondsBonusOnComplete
        )
        if (mirrorResult != null && mirrorResult.isFailure) {
            return mirrorResult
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
                awaitCloudWrite(monumentRef.set(payload))
            } else {
                awaitCloudWrite(
                    monumentRef.update(
                        mapOf(
                            "tier" to nextTier,
                            "pointsInvested" to (existingMonument.pointsInvested + cost).coerceAtMost(1_000_000_000L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                )
            }

            val newPoints = (currentProfile.points - cost).coerceAtLeast(0L)
            val safeMonuments = newTotalMonumentsCount.coerceIn(0, 5000).toLong()
            val bonusDiamonds = if (nextTier.toInt() >= WorldCatalog.MAX_MONUMENT_TIER) {
                diamondsBonusOnComplete.coerceAtLeast(0L)
            } else 0L
            val newDiamonds = (currentProfile.diamonds + bonusDiamonds).coerceAtMost(100_000_000L)
            awaitCloudWrite(
                userRef.update(
                    mapOf(
                        "points" to newPoints,
                        "monumentsBuiltCount" to safeMonuments,
                        "diamonds" to newDiamonds,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )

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
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    override suspend fun claimDailyBonus(currentProfile: UserProfile, todayEpochDay: Long): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        if (currentProfile.lastDailyClaimDay >= todayEpochDay) {
            return Result.failure(IllegalStateException("Coffre quotidien déjà récupéré aujourd'hui."))
        }
        localMirror(uid)?.claimDailyBonus(currentProfile, todayEpochDay)
        val userRef = db.collection("users").document(uid)
        val email = currentUserEmail().ifBlank { currentProfile.email }
        return try {
            val newPoints = (currentProfile.points + 250L).coerceAtMost(1_000_000_000L)
            val newTotalPoints = (currentProfile.totalPointsEarned + 250L).coerceAtMost(1_000_000_000L)
            awaitCloudWrite(
                userRef.update(
                    mapOf(
                        "points" to newPoints,
                        "totalPointsEarned" to newTotalPoints,
                        "hints" to (currentProfile.hints + 1L).coerceAtMost(99999L),
                        "dailyBonusCount" to (currentProfile.dailyBonusCount + 1L).coerceAtMost(1_000_000L),
                        "lastDailyClaimDay" to todayEpochDay.coerceIn(0L, 10_000_000L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            upsertLeaderboard(
                uid = uid,
                displayName = currentProfile.displayName,
                totalPointsEarned = newTotalPoints,
                highestUnlockedLevel = currentProfile.highestUnlockedLevel,
                levelsCompletedCount = currentProfile.levelsCompletedCount,
                totalStars = currentProfile.totalStars,
                gamesWonCount = currentProfile.gamesWonCount,
                gamesLostCount = currentProfile.gamesLostCount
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
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    override suspend fun claimChristmasGift(currentProfile: UserProfile, nowMs: Long): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        localMirror(uid)?.claimChristmasGift(currentProfile, nowMs)
        val userRef = db.collection("users").document(uid)
        val email = currentUserEmail().ifBlank { currentProfile.email }
        return try {
            val effectiveLives = currentProfile.effectiveLives(nowMs)
            val nextLives = (effectiveLives + 1L).coerceIn(0L, UserProfile.MAX_LIVES)
            val newPoints = (currentProfile.points + 250L).coerceAtMost(1_000_000_000L)
            val newTotalPoints = (currentProfile.totalPointsEarned + 250L).coerceAtMost(1_000_000_000L)
            val newDiamonds = (currentProfile.diamonds + 15L).coerceAtMost(100_000_000L)
            awaitCloudWrite(
                userRef.update(
                    mapOf(
                        "points" to newPoints,
                        "totalPointsEarned" to newTotalPoints,
                        "diamonds" to newDiamonds,
                        "hints" to (currentProfile.hints + 2L).coerceAtMost(99999L),
                        "bonusMoves" to (currentProfile.bonusMoves + 2L).coerceAtMost(99999L),
                        "undos" to (currentProfile.undos + 2L).coerceAtMost(99999L),
                        "lives" to nextLives,
                        "lastLifeUpdateMs" to if (nextLives >= UserProfile.MAX_LIVES) 0L else currentProfile.lastLifeUpdateMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            upsertLeaderboard(
                uid = uid,
                displayName = currentProfile.displayName,
                totalPointsEarned = newTotalPoints,
                highestUnlockedLevel = currentProfile.highestUnlockedLevel,
                levelsCompletedCount = currentProfile.levelsCompletedCount,
                totalStars = currentProfile.totalStars,
                gamesWonCount = currentProfile.gamesWonCount,
                gamesLostCount = currentProfile.gamesLostCount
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
        } catch (_: Exception) {
            Result.success(Unit)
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
        localMirror(uid)?.claimWheelSpinReward(currentProfile, reward, usedRewardedAd, todayEpochDay, nowMs)
        val userRef = db.collection("users").document(uid)
        val email = currentUserEmail().ifBlank { currentProfile.email }
        return try {
            val effectiveLives = currentProfile.effectiveLives(nowMs)
            val nextLives = (effectiveLives + reward.addLives).coerceIn(0L, UserProfile.MAX_LIVES)
            val newPoints = (currentProfile.points + reward.addPoints).coerceAtMost(1_000_000_000L)
            val newTotalPoints = (currentProfile.totalPointsEarned + reward.addPoints).coerceAtMost(1_000_000_000L)
            awaitCloudWrite(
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
                )
            )
            if (reward.addPoints > 0L) {
                upsertLeaderboard(
                    uid = uid,
                    displayName = currentProfile.displayName,
                    totalPointsEarned = newTotalPoints,
                    highestUnlockedLevel = currentProfile.highestUnlockedLevel,
                    levelsCompletedCount = currentProfile.levelsCompletedCount,
                    totalStars = currentProfile.totalStars,
                    gamesWonCount = currentProfile.gamesWonCount,
                    gamesLostCount = currentProfile.gamesLostCount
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
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    override suspend fun purchaseShopItem(
        currentProfile: UserProfile,
        costPoints: Long,
        costDiamonds: Long,
        addLives: Long,
        addHints: Long,
        addBonusMoves: Long,
        unlimitedDurationMs: Long,
        nowMs: Long
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        if (costPoints > 0L && currentProfile.points < costPoints) {
            return Result.failure(IllegalStateException("Points insuffisants."))
        }
        if (costDiamonds > 0L && currentProfile.diamonds < costDiamonds) {
            return Result.failure(IllegalStateException("Diamants insuffisants."))
        }
        localMirror(uid)?.purchaseShopItem(
            currentProfile = currentProfile,
            costPoints = costPoints,
            costDiamonds = costDiamonds,
            addLives = addLives,
            addHints = addHints,
            addBonusMoves = addBonusMoves,
            unlimitedDurationMs = unlimitedDurationMs,
            nowMs = nowMs
        )
        val userRef = db.collection("users").document(uid)
        val email = currentUserEmail().ifBlank { currentProfile.email }
        return try {
            val effectiveLives = currentProfile.effectiveLives(nowMs)
            val nextLives = if (unlimitedDurationMs > 0L) {
                UserProfile.MAX_LIVES
            } else {
                (effectiveLives + addLives).coerceIn(0L, UserProfile.MAX_LIVES)
            }
            val nextUnlimitedUntil = if (unlimitedDurationMs > 0L) {
                maxOf(nowMs, currentProfile.unlimitedLivesUntilMs) + unlimitedDurationMs
            } else {
                currentProfile.unlimitedLivesUntilMs
            }
            val newPoints = (currentProfile.points - costPoints.coerceAtLeast(0L)).coerceAtLeast(0L)
            val newDiamonds = (currentProfile.diamonds - costDiamonds.coerceAtLeast(0L)).coerceAtLeast(0L)
            awaitCloudWrite(
                userRef.update(
                    mapOf(
                        "points" to newPoints,
                        "diamonds" to newDiamonds,
                        "lives" to nextLives,
                        "lastLifeUpdateMs" to if (nextLives >= UserProfile.MAX_LIVES) 0L else currentProfile.lastLifeUpdateMs,
                        "unlimitedLivesUntilMs" to nextUnlimitedUntil,
                        "hints" to (currentProfile.hints + addHints).coerceIn(0L, 99999L),
                        "bonusMoves" to (currentProfile.bonusMoves + addBonusMoves).coerceIn(0L, 99999L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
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
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    override suspend fun recordDailyOnlineStreak(
        currentProfile: UserProfile,
        todayEpochDay: Long
    ): Result<Long> {
        val uid = auth.currentUser?.uid ?: return Result.success(0L)
        val mirrorRes = localMirror(uid)?.recordDailyOnlineStreak(currentProfile, todayEpochDay)
        val diamondsReward = mirrorRes?.getOrDefault(0L) ?: 0L
        if (currentProfile.lastLoginStreakDay >= todayEpochDay) {
            return Result.success(0L)
        }
        val isConsecutive = (todayEpochDay - currentProfile.lastLoginStreakDay) == 1L
        val nextStreak = if (isConsecutive) {
            (currentProfile.loginStreakDays + 1L).coerceAtMost(100_000L)
        } else {
            1L
        }
        val completedWeek = nextStreak >= 7L && (nextStreak % 7L == 0L) && currentProfile.weeklyStreakRewardDay < todayEpochDay
        val resolvedReward = if (completedWeek) UserProfile.WEEKLY_STREAK_BONUS_DIAMONDS else 0L
        val newDiamonds = (currentProfile.diamonds + resolvedReward).coerceAtMost(100_000_000L)
        val userRef = db.collection("users").document(uid)
        return try {
            awaitCloudWrite(
                userRef.update(
                    mapOf(
                        "loginStreakDays" to nextStreak,
                        "lastLoginStreakDay" to todayEpochDay,
                        "weeklyStreakRewardDay" to if (completedWeek) todayEpochDay else currentProfile.weeklyStreakRewardDay,
                        "diamonds" to newDiamonds,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            Result.success(resolvedReward.coerceAtLeast(diamondsReward))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(resolvedReward)
        }
    }

    override suspend fun claimDailyChallenge(
        currentProfile: UserProfile,
        challengeId: String,
        rewardDiamonds: Long,
        todayEpochDay: Long
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        val existingSet = currentProfile.resolvedClaimedChallengeIds(todayEpochDay)
        if (challengeId in existingSet) {
            return Result.failure(IllegalStateException("Défi déjà réclamé aujourd'hui."))
        }
        localMirror(uid)?.claimDailyChallenge(currentProfile, challengeId, rewardDiamonds, todayEpochDay)
        val updatedSet = (existingSet + challengeId).joinToString(",").take(230)
        val newDiamonds = (currentProfile.diamonds + rewardDiamonds.coerceAtLeast(0L)).coerceAtMost(100_000_000L)
        val userRef = db.collection("users").document(uid)
        return try {
            awaitCloudWrite(
                userRef.update(
                    mapOf(
                        "diamonds" to newDiamonds,
                        "dailyChallengeDay" to todayEpochDay,
                        "claimedChallengeIds" to updatedSet,
                        "dailyChallengesCompletedToday" to ((existingSet.size + 1).coerceAtMost(20)).toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    override suspend fun updatePreferences(
        seniorLargeText: Boolean,
        hapticsEnabled: Boolean,
        themeMode: ThemeMode
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Utilisateur non connecté"))
        localMirror(uid)?.updatePreferences(seniorLargeText, hapticsEnabled, themeMode)
        val userRef = db.collection("users").document(uid)
        return try {
            awaitCloudWrite(
                userRef.update(
                    mapOf(
                        "seniorLargeText" to seniorLargeText,
                        "hapticsEnabled" to hapticsEnabled,
                        "themeMode" to themeMode.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(Unit)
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
            if (!isOnlineNow()) return
            val gameRef = db.collection("users").document(uid)
                .collection("games").document(UserProfile.CURRENT_GAME_ID)
            val snap = getDocOfflineSafe(gameRef) ?: return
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
                    "highestUnlockedLevel" to highestUnlockedLevel.coerceIn(1L, 50000L),
                    "levelsCompletedCount" to levelsCompletedCount.coerceIn(0L, 50000L),
                    "totalStars" to totalStars.coerceIn(0L, 150000L),
                    "monumentsBuiltCount" to monumentsBuiltCount.coerceIn(0L, 5000L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanEmail.isNotBlank()) {
                    payload["email"] = cleanEmail
                }
                awaitCloudWrite(gameRef.set(payload))
            } else {
                val updates = mutableMapOf<String, Any>(
                    "gameName" to UserProfile.CURRENT_GAME_NAME,
                    "displayName" to cleanName,
                    "points" to points.coerceAtLeast(0L),
                    "totalPointsEarned" to totalPointsEarned.coerceAtLeast(0L),
                    "highestUnlockedLevel" to highestUnlockedLevel.coerceIn(1L, 50000L),
                    "levelsCompletedCount" to levelsCompletedCount.coerceIn(0L, 50000L),
                    "totalStars" to totalStars.coerceIn(0L, 150000L),
                    "monumentsBuiltCount" to monumentsBuiltCount.coerceIn(0L, 5000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanEmail.isNotBlank()) {
                    updates["email"] = cleanEmail
                }
                awaitCloudWrite(gameRef.update(updates))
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
        totalStars: Long,
        gamesWonCount: Long = 0L,
        gamesLostCount: Long = 0L
    ) {
        val cleanName = displayName.trim().ifBlank { "Architecte" }.take(60)
        val safeWins = gamesWonCount.coerceIn(0L, 100_000_000L)
        val safeLosses = gamesLostCount.coerceIn(0L, 100_000_000L)
        realLeaderboardStore?.upsertEntry(
            LeaderboardEntry(
                id = uid,
                userId = uid,
                displayName = cleanName,
                totalPointsEarned = totalPointsEarned.coerceAtLeast(0L),
                highestUnlockedLevel = highestUnlockedLevel.coerceIn(1L, 50000L),
                levelsCompletedCount = levelsCompletedCount.coerceIn(0L, 50000L),
                totalStars = totalStars.coerceIn(0L, 150000L),
                gamesWonCount = safeWins,
                gamesLostCount = safeLosses
            )
        )
        try {
            val lbRef = db.collection("leaderboard").document(uid)
            val snap = getDocOfflineSafe(lbRef) ?: return
            if (!snap.exists()) {
                awaitCloudWrite(
                    lbRef.set(
                        mapOf(
                            "userId" to uid,
                            "displayName" to cleanName,
                            "totalPointsEarned" to totalPointsEarned,
                            "highestUnlockedLevel" to highestUnlockedLevel,
                            "levelsCompletedCount" to levelsCompletedCount,
                            "totalStars" to totalStars,
                            "gamesWonCount" to safeWins,
                            "gamesLostCount" to safeLosses,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                )
            } else {
                awaitCloudWrite(
                    lbRef.update(
                        mapOf(
                            "displayName" to cleanName,
                            "totalPointsEarned" to totalPointsEarned,
                            "highestUnlockedLevel" to highestUnlockedLevel,
                            "levelsCompletedCount" to levelsCompletedCount,
                            "totalStars" to totalStars,
                            "gamesWonCount" to safeWins,
                            "gamesLostCount" to safeLosses,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                )
            }
        } catch (_: Exception) {
            // Non-fatal if leaderboard sync lags
        }
    }
}

internal data class UndoMergeDecision(
    val resolvedUndos: Long,
    val needsCloudUndoSync: Boolean,
    val shouldMarkPendingSync: Boolean,
    val shouldClearPendingSync: Boolean
)

internal object UndoSyncPolicy {
    fun resolve(
        rawServerUndos: Long,
        serverHasUndos: Boolean,
        serverUndos: Long?,
        serverAdsWatched: Long,
        localUndos: Long?,
        localAdsWatched: Long,
        hasPendingUndoSync: Boolean,
        isServerAck: Boolean
    ): UndoMergeDecision {
        var needsCloudUndoSync = false
        var shouldMark = false
        var shouldClear = false

        val resolvedUndos: Long = when {
            localUndos != null && hasPendingUndoSync -> {
                if (isServerAck && serverHasUndos && serverUndos == localUndos) {
                    shouldClear = true
                } else if (isServerAck) {
                    needsCloudUndoSync = true
                }
                localUndos
            }
            !serverHasUndos -> {
                val kept = localUndos ?: UserProfile.DEFAULT_INITIAL_UNDOS
                if (localUndos != null && kept != UserProfile.DEFAULT_INITIAL_UNDOS) {
                    shouldMark = true
                }
                needsCloudUndoSync = true
                kept
            }
            localUndos != null && serverUndos != null && serverUndos > localUndos &&
                (!isServerAck || (serverUndos == UserProfile.DEFAULT_INITIAL_UNDOS && serverAdsWatched <= localAdsWatched)) -> {
                if (isServerAck) {
                    shouldMark = true
                    needsCloudUndoSync = true
                }
                localUndos
            }
            else -> {
                serverUndos ?: rawServerUndos
            }
        }

        return UndoMergeDecision(
            resolvedUndos = resolvedUndos,
            needsCloudUndoSync = needsCloudUndoSync,
            shouldMarkPendingSync = shouldMark,
            shouldClearPendingSync = shouldClear
        )
    }
}

