package com.example.nexus

import android.content.Context
import android.content.SharedPreferences
import com.example.data.local.RealLeaderboardStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

data class NexusSessionState(
    val activeAccount: NexusAccountSummary? = null,
    val hasCompletedAuthChoice: Boolean = false
) {
    val sessionId: String
        get() = activeAccount?.nexusId ?: NexusAccountManager.GUEST_SESSION_ID

    val isNexusSignedIn: Boolean
        get() = activeAccount != null
}

data class LegacySaveInfo(
    val exists: Boolean,
    val displayName: String = "Architecte",
    val totalPointsEarned: Long = 0L,
    val highestLevel: Long = 1L
)

class NexusAccountManager(context: Context) {

    companion object {
        const val CURRENT_GAME_NAME = "Atelier des Merveilles"
        const val GUEST_SESSION_ID = "local_player"
        private const val REGISTRY_PREFS = "nexus_accounts_registry_v1"
        private const val LEGACY_SAVE_PREFS = "atelier_local_save"
        private const val KEY_ACCOUNTS_JSON = "accounts_json"
        private const val KEY_ACTIVE_NEXUS_ID = "active_nexus_id"
        private const val KEY_HAS_AUTH_CHOICE = "has_completed_auth_choice"
        private const val KEY_LEGACY_MIGRATED = "legacy_save_migrated_to_nexus"

        private val USERNAME_REGEX = Regex("^[a-zA-Z0-9._-]{3,24}$")
        private val SAFE_ID_REGEX = Regex("^[a-zA-Z0-9_-]{3,64}$")

        fun sanitizeAccountPrefsName(accountId: String): String {
            if (accountId == GUEST_SESSION_ID) return LEGACY_SAVE_PREFS
            val clean = accountId.replace(Regex("[^a-zA-Z0-9_-]"), "").take(48)
            return if (clean.isNotEmpty()) "atelier_save_$clean" else LEGACY_SAVE_PREFS
        }

        fun normalizeUsername(raw: String): String =
            raw.trim().lowercase(Locale.ROOT)
    }

    private val appContext = context.applicationContext
    private val registryPrefs: SharedPreferences =
        appContext.getSharedPreferences(REGISTRY_PREFS, Context.MODE_PRIVATE)
    private val lock = Any()

    private val _session = MutableStateFlow(loadSessionState())
    val session: StateFlow<NexusSessionState> = _session.asStateFlow()

    private val _savedAccounts = MutableStateFlow(loadSummaries())
    val savedAccounts: StateFlow<List<NexusAccountSummary>> = _savedAccounts.asStateFlow()

    fun refreshFromStorage() {
        synchronized(lock) {
            _session.value = loadSessionState()
            _savedAccounts.value = loadSummaries()
        }
    }

    fun getLegacySaveInfo(): LegacySaveInfo {
        synchronized(lock) {
            if (registryPrefs.getBoolean(KEY_LEGACY_MIGRATED, false)) {
                return LegacySaveInfo(exists = false)
            }
            val legacyPrefs = appContext.getSharedPreferences(LEGACY_SAVE_PREFS, Context.MODE_PRIVATE)
            val raw = legacyPrefs.getString("profile_json", null) ?: return LegacySaveInfo(exists = false)
            return runCatching {
                val obj = JSONObject(raw)
                val pts = obj.optLong("totalPointsEarned", 250L)
                val currentPts = obj.optLong("points", 250L)
                val lvl = obj.optLong("highestUnlockedLevel", 1L)
                val completed = obj.optLong("levelsCompletedCount", 0L)
                val pseudoDone = obj.optBoolean("hasRegisteredPseudo", false)
                val name = obj.optString("displayName", "Architecte").ifBlank { "Architecte" }
                val hasMeaningful = pseudoDone || completed > 0L || lvl > 1L || pts > 250L || currentPts != 250L
                LegacySaveInfo(
                    exists = hasMeaningful,
                    displayName = name,
                    totalPointsEarned = pts,
                    highestLevel = lvl
                )
            }.getOrElse { LegacySaveInfo(exists = false) }
        }
    }

    fun createAccount(
        usernameInput: String,
        displayNameInput: String,
        password: String,
        confirmPassword: String? = null,
        gameName: String = CURRENT_GAME_NAME,
        migrateLegacySave: Boolean = true
    ): NexusAuthResult {
        val normalizedUser = normalizeUsername(usernameInput)
        if (!USERNAME_REGEX.matches(normalizedUser)) {
            return NexusAuthResult.Error(
                "L'identifiant Nexus doit contenir 3 à 24 caractères (lettres, chiffres, . _ -)."
            )
        }
        val cleanDisplay = displayNameInput.trim().ifBlank { usernameInput.trim() }.take(40)
        if (cleanDisplay.length < 2) {
            return NexusAuthResult.Error(
                "Le nom d'Architecte doit contenir au moins 2 caractères."
            )
        }
        if (password.length < 4) {
            return NexusAuthResult.Error(
                "Le mot de passe Nexus doit contenir au moins 4 caractères."
            )
        }
        if (confirmPassword != null && password != confirmPassword) {
            return NexusAuthResult.Error("Les deux mots de passe ne correspondent pas.")
        }

        synchronized(lock) {
            val existing = loadAccountsInternal()
            if (existing.any { normalizeUsername(it.username) == normalizedUser }) {
                return NexusAuthResult.Error(
                    "L'identifiant « $normalizedUser » existe déjà. Connectez-vous avec ce Compte Nexus."
                )
            }

            val now = System.currentTimeMillis()
            val nexusId = "nx_" + UUID.randomUUID().toString().replace("-", "").take(16)
            val salt = NexusPasswordHasher.generateSalt()
            val hash = NexusPasswordHasher.hashPassword(password, salt)

            val newAccount = NexusAccount(
                nexusId = nexusId,
                username = normalizedUser,
                displayName = cleanDisplay,
                passwordSalt = salt,
                passwordHash = hash,
                createdAtMs = now,
                lastLoginAtMs = now,
                linkedGames = listOf(gameName)
            )

            var didMigrate = false
            if (migrateLegacySave && !registryPrefs.getBoolean(KEY_LEGACY_MIGRATED, false)) {
                didMigrate = copyLegacySaveToNexusAccount(nexusId, cleanDisplay)
                if (didMigrate) {
                    registryPrefs.edit().putBoolean(KEY_LEGACY_MIGRATED, true).apply()
                    RealLeaderboardStore(appContext).removeEntry(GUEST_SESSION_ID)
                }
            }

            val updated = existing + newAccount
            saveAccountsInternal(updated)
            setActiveAccountInternal(newAccount.nexusId)

            val summary = NexusAccountSummary.from(newAccount)
            _savedAccounts.value = updated.map { NexusAccountSummary.from(it) }
            _session.value = NexusSessionState(activeAccount = summary, hasCompletedAuthChoice = true)
            return NexusAuthResult.Success(summary, migratedLegacySave = didMigrate)
        }
    }

    fun signIn(
        usernameInput: String,
        password: String,
        gameName: String = CURRENT_GAME_NAME
    ): NexusAuthResult {
        val normalizedUser = normalizeUsername(usernameInput)
        if (normalizedUser.isBlank() || password.isEmpty()) {
            return NexusAuthResult.Error("Veuillez saisir votre identifiant Nexus et votre mot de passe.")
        }

        synchronized(lock) {
            val existing = loadAccountsInternal()
            val idx = existing.indexOfFirst { normalizeUsername(it.username) == normalizedUser }
            if (idx < 0) {
                return NexusAuthResult.Error("Aucun Compte Nexus trouvé pour « $normalizedUser ».")
            }
            val account = existing[idx]
            if (!NexusPasswordHasher.verifyPassword(password, account.passwordSalt, account.passwordHash)) {
                return NexusAuthResult.Error("Mot de passe Nexus incorrect.")
            }

            val updatedGames = if (gameName in account.linkedGames) {
                account.linkedGames
            } else {
                account.linkedGames + gameName
            }
            val refreshed = account.copy(
                lastLoginAtMs = System.currentTimeMillis(),
                linkedGames = updatedGames
            )
            val updatedList = existing.toMutableList().apply { set(idx, refreshed) }
            saveAccountsInternal(updatedList)
            setActiveAccountInternal(refreshed.nexusId)

            val summary = NexusAccountSummary.from(refreshed)
            _savedAccounts.value = updatedList.map { NexusAccountSummary.from(it) }
            _session.value = NexusSessionState(activeAccount = summary, hasCompletedAuthChoice = true)
            return NexusAuthResult.Success(summary)
        }
    }

    fun continueAsGuest() {
        synchronized(lock) {
            registryPrefs.edit()
                .remove(KEY_ACTIVE_NEXUS_ID)
                .putBoolean(KEY_HAS_AUTH_CHOICE, true)
                .apply()
            _session.value = NexusSessionState(activeAccount = null, hasCompletedAuthChoice = true)
        }
    }

    fun signOut() {
        synchronized(lock) {
            registryPrefs.edit()
                .remove(KEY_ACTIVE_NEXUS_ID)
                .putBoolean(KEY_HAS_AUTH_CHOICE, false)
                .apply()
            _session.value = NexusSessionState(activeAccount = null, hasCompletedAuthChoice = false)
        }
    }

    fun updateDisplayName(nexusId: String, newDisplayName: String) {
        val clean = newDisplayName.trim().take(40)
        if (clean.length < 2 || !SAFE_ID_REGEX.matches(nexusId)) return
        synchronized(lock) {
            val existing = loadAccountsInternal()
            val idx = existing.indexOfFirst { it.nexusId == nexusId }
            if (idx < 0) return
            val updatedAccount = existing[idx].copy(displayName = clean)
            val updatedList = existing.toMutableList().apply { set(idx, updatedAccount) }
            saveAccountsInternal(updatedList)
            _savedAccounts.value = updatedList.map { NexusAccountSummary.from(it) }
            val current = _session.value.activeAccount
            if (current?.nexusId == nexusId) {
                _session.value = _session.value.copy(
                    activeAccount = NexusAccountSummary.from(updatedAccount)
                )
            }
        }
    }

    private fun copyLegacySaveToNexusAccount(nexusId: String, displayName: String): Boolean {
        val legacyPrefs = appContext.getSharedPreferences(LEGACY_SAVE_PREFS, Context.MODE_PRIVATE)
        val profileJson = legacyPrefs.getString("profile_json", null) ?: return false
        val targetPrefs = appContext.getSharedPreferences(sanitizeAccountPrefsName(nexusId), Context.MODE_PRIVATE)
        if (targetPrefs.contains("profile_json")) return false

        val updatedProfileJson = runCatching {
            JSONObject(profileJson).apply {
                put("displayName", displayName)
                put("hasRegisteredPseudo", true)
            }.toString()
        }.getOrDefault(profileJson)

        val editor = targetPrefs.edit()
        editor.putString("profile_json", updatedProfileJson)
        legacyPrefs.getString("levels_json", null)?.let { editor.putString("levels_json", it) }
        legacyPrefs.getString("monuments_json", null)?.let { editor.putString("monuments_json", it) }
        editor.apply()
        return true
    }

    private fun setActiveAccountInternal(nexusId: String) {
        registryPrefs.edit()
            .putString(KEY_ACTIVE_NEXUS_ID, nexusId)
            .putBoolean(KEY_HAS_AUTH_CHOICE, true)
            .apply()
    }

    private fun loadSessionState(): NexusSessionState {
        val accounts = loadAccountsInternal()
        val activeId = registryPrefs.getString(KEY_ACTIVE_NEXUS_ID, null)
        val hasChoice = registryPrefs.getBoolean(KEY_HAS_AUTH_CHOICE, false)
        val active = activeId?.let { id ->
            accounts.firstOrNull { it.nexusId == id }?.let { NexusAccountSummary.from(it) }
        }
        return NexusSessionState(
            activeAccount = active,
            hasCompletedAuthChoice = active != null || hasChoice
        )
    }

    private fun loadSummaries(): List<NexusAccountSummary> =
        loadAccountsInternal().map { NexusAccountSummary.from(it) }

    private fun loadAccountsInternal(): List<NexusAccount> {
        val raw = registryPrefs.getString(KEY_ACCOUNTS_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val nexusId = obj.optString("nexusId", "")
                    val username = obj.optString("username", "")
                    if (nexusId.isNotBlank() && username.isNotBlank()) {
                        val gamesArr = obj.optJSONArray("linkedGames")
                        val games = buildList {
                            if (gamesArr != null) {
                                for (g in 0 until gamesArr.length()) {
                                    val gameName = gamesArr.optString(g, "")
                                    if (gameName.isNotBlank()) add(gameName)
                                }
                            }
                        }
                        add(
                            NexusAccount(
                                nexusId = nexusId,
                                username = username,
                                displayName = obj.optString("displayName", username),
                                passwordSalt = obj.optString("passwordSalt", ""),
                                passwordHash = obj.optString("passwordHash", ""),
                                createdAtMs = obj.optLong("createdAtMs", 0L),
                                lastLoginAtMs = obj.optLong("lastLoginAtMs", 0L),
                                linkedGames = games
                            )
                        )
                    }
                }
            }
        }.getOrElse { emptyList() }
    }

    private fun saveAccountsInternal(accounts: List<NexusAccount>) {
        val arr = JSONArray()
        accounts.forEach { acc ->
            arr.put(JSONObject().apply {
                put("nexusId", acc.nexusId)
                put("username", acc.username)
                put("displayName", acc.displayName)
                put("passwordSalt", acc.passwordSalt)
                put("passwordHash", acc.passwordHash)
                put("createdAtMs", acc.createdAtMs)
                put("lastLoginAtMs", acc.lastLoginAtMs)
                put("linkedGames", JSONArray(acc.linkedGames))
            })
        }
        registryPrefs.edit().putString(KEY_ACCOUNTS_JSON, arr.toString()).apply()
    }
}
