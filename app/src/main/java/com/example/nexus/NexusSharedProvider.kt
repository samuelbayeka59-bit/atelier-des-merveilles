package com.example.nexus

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle

/**
 * Signature-protected ContentProvider enabling any future game signed with the same
 * developer certificate to share Compte Nexus accounts locally without exposing password hashes.
 */
class NexusSharedProvider : ContentProvider() {

    companion object {
        const val METHOD_CREATE_ACCOUNT = "create_nexus_account"
        const val METHOD_SIGN_IN = "sign_in_nexus_account"
        const val METHOD_ACTIVE_SESSION = "get_active_nexus_session"

        private val ACCOUNT_COLUMNS = arrayOf(
            "nexusId",
            "username",
            "displayName",
            "createdAtMs",
            "lastLoginAtMs",
            "linkedGames"
        )
    }

    private var manager: NexusAccountManager? = null

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        manager = NexusAccountManager(ctx)
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val mgr = manager ?: return MatrixCursor(ACCOUNT_COLUMNS)
        mgr.refreshFromStorage()
        val cursor = MatrixCursor(ACCOUNT_COLUMNS)
        mgr.savedAccounts.value.forEach { acc ->
            cursor.addRow(
                arrayOf<Any?>(
                    acc.nexusId,
                    acc.username,
                    acc.displayName,
                    acc.createdAtMs,
                    acc.lastLoginAtMs,
                    acc.linkedGames.joinToString(",")
                )
            )
        }
        return cursor
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val mgr = manager ?: return Bundle().apply {
            putBoolean("ok", false)
            putString("error", "Service Compte Nexus indisponible.")
        }
        mgr.refreshFromStorage()
        return when (method) {
            METHOD_ACTIVE_SESSION -> {
                val active = mgr.session.value.activeAccount
                Bundle().apply {
                    putBoolean("ok", active != null)
                    if (active != null) {
                        putString("nexusId", active.nexusId)
                        putString("username", active.username)
                        putString("displayName", active.displayName)
                    }
                }
            }

            METHOD_CREATE_ACCOUNT -> {
                val username = extras?.getString("username").orEmpty()
                val displayName = extras?.getString("displayName").orEmpty()
                val password = extras?.getString("password").orEmpty()
                val gameName = extras?.getString("gameName").orEmpty().ifBlank {
                    NexusAccountManager.CURRENT_GAME_NAME
                }
                when (
                    val res = mgr.createAccount(
                        usernameInput = username,
                        displayNameInput = displayName,
                        password = password,
                        gameName = gameName,
                        migrateLegacySave = false
                    )
                ) {
                    is NexusAuthResult.Success -> Bundle().apply {
                        putBoolean("ok", true)
                        putString("nexusId", res.account.nexusId)
                        putString("username", res.account.username)
                        putString("displayName", res.account.displayName)
                    }
                    is NexusAuthResult.Error -> Bundle().apply {
                        putBoolean("ok", false)
                        putString("error", res.message)
                    }
                }
            }

            METHOD_SIGN_IN -> {
                val username = extras?.getString("username").orEmpty()
                val password = extras?.getString("password").orEmpty()
                val gameName = extras?.getString("gameName").orEmpty().ifBlank {
                    NexusAccountManager.CURRENT_GAME_NAME
                }
                when (val res = mgr.signIn(username, password, gameName)) {
                    is NexusAuthResult.Success -> Bundle().apply {
                        putBoolean("ok", true)
                        putString("nexusId", res.account.nexusId)
                        putString("username", res.account.username)
                        putString("displayName", res.account.displayName)
                    }
                    is NexusAuthResult.Error -> Bundle().apply {
                        putBoolean("ok", false)
                        putString("error", res.message)
                    }
                }
            }

            else -> Bundle().apply {
                putBoolean("ok", false)
                putString("error", "Méthode inconnue.")
            }
        }
    }

    override fun getType(uri: Uri): String = "vnd.android.cursor.dir/vnd.nexus.accounts"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
