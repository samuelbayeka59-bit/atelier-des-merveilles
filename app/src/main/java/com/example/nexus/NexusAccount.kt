package com.example.nexus

import androidx.annotation.Keep
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

@Keep
data class NexusAccount(
    val nexusId: String,
    val username: String,
    val displayName: String,
    val passwordSalt: String,
    val passwordHash: String,
    val createdAtMs: Long,
    val lastLoginAtMs: Long,
    val linkedGames: List<String> = emptyList()
)

@Keep
data class NexusAccountSummary(
    val nexusId: String,
    val username: String,
    val displayName: String,
    val createdAtMs: Long,
    val lastLoginAtMs: Long,
    val linkedGames: List<String> = emptyList()
) {
    companion object {
        fun from(account: NexusAccount): NexusAccountSummary = NexusAccountSummary(
            nexusId = account.nexusId,
            username = account.username,
            displayName = account.displayName,
            createdAtMs = account.createdAtMs,
            lastLoginAtMs = account.lastLoginAtMs,
            linkedGames = account.linkedGames
        )
    }
}

sealed interface NexusAuthResult {
    data class Success(
        val account: NexusAccountSummary,
        val migratedLegacySave: Boolean = false
    ) : NexusAuthResult

    data class Error(val message: String) : NexusAuthResult
}

object NexusPasswordHasher {
    private const val ITERATIONS = 12_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private val secureRandom = SecureRandom()

    fun generateSalt(): String {
        val bytes = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(bytes)
        return Base64.getEncoder().encodeToString(bytes)
    }

    fun hashPassword(password: String, saltBase64: String): String {
        val salt = runCatching { Base64.getDecoder().decode(saltBase64) }
            .getOrElse { saltBase64.toByteArray(Charsets.UTF_8) }
        val chars = password.toCharArray()
        val derived = runCatching {
            val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_LENGTH_BITS)
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        }.getOrElse {
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(salt)
            digest.digest(password.toByteArray(Charsets.UTF_8))
        }
        chars.fill('\u0000')
        return Base64.getEncoder().encodeToString(derived)
    }

    fun verifyPassword(password: String, saltBase64: String, expectedHashBase64: String): Boolean {
        if (saltBase64.isBlank() || expectedHashBase64.isBlank()) return false
        val actual = runCatching {
            Base64.getDecoder().decode(hashPassword(password, saltBase64))
        }.getOrNull() ?: return false
        val expected = runCatching {
            Base64.getDecoder().decode(expectedHashBase64)
        }.getOrNull() ?: return false
        return MessageDigest.isEqual(actual, expected)
    }
}
