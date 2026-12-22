package com.darkarchive.app

import android.content.Context
import android.os.Environment
import java.io.File
import java.security.MessageDigest
import java.util.UUID

data class UserProfile(
    val id: String,
    val username: String,
    val provider: String, // "LOCAL" yoki "GOOGLE"
    val passwordHash: String = "",
    val nickname: String = "",
    val avatarUri: String = "",
    val birthDate: String = "",
    val bio: String = ""
)

object ProfileVaultManager {
    private const val PREFS = "dark_social_vault"

    fun hashPassword(raw: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun generateUniqueId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val used = prefs.getStringSet("used_ids", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
        var candidate: String
        do {
            val code = UUID.randomUUID().toString().replace("-", "").take(8).uppercase()
            candidate = "DA-$code"
        } while (used.contains(candidate))
        used.add(candidate)
        prefs.edit().putStringSet("used_ids", used).apply()
        return candidate
    }

    fun persistentVaultDir(userId: String): File {
        val base = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        val dir = File(base, "DarkArchive/Vault/$userId")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun readProfileExtras(context: Context, userId: String): Quadruple {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Quadruple(
            sp.getString("nick_$userId", "").orEmpty(),
            sp.getString("avatar_$userId", "").orEmpty(),
            sp.getString("birth_$userId", "").orEmpty(),
            sp.getString("bio_$userId", "").orEmpty()
        )
    }

    private data class Quadruple(val nick: String, val avatar: String, val birth: String, val bio: String)

    fun saveProfileDetails(
        context: Context,
        userId: String,
        nickname: String,
        avatarUri: String,
        birthDate: String,
        bio: String
    ) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("nick_$userId", nickname.trim())
            .putString("avatar_$userId", avatarUri.trim())
            .putString("birth_$userId", birthDate.trim())
            .putString("bio_$userId", bio.trim())
            .apply()
    }

    fun saveLocalAccount(context: Context, username: String, password: String): UserProfile {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existingId = prefs.getString("local_id_${username.lowercase()}", null)
        val id = existingId ?: generateUniqueId(context)
        val hash = hashPassword(password)
        prefs.edit()
            .putString("local_id_${username.lowercase()}", id)
            .putString("local_pass_$id", hash)
            .putString("active_user_id", id)
            .putString("active_username", username)
            .putString("active_provider", "LOCAL")
            .apply()
        persistentVaultDir(id)
        val ex = readProfileExtras(context, id)
        return UserProfile(id, username, "LOCAL", hash, ex.nick, ex.avatar, ex.birth, ex.bio)
    }

    fun loginLocalAccount(context: Context, username: String, password: String): UserProfile? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getString("local_id_${username.lowercase()}", null) ?: return null
        val savedHash = prefs.getString("local_pass_$id", null) ?: return null
        if (savedHash != hashPassword(password)) return null
        prefs.edit()
            .putString("active_user_id", id)
            .putString("active_username", username)
            .putString("active_provider", "LOCAL")
            .apply()
        val ex = readProfileExtras(context, id)
        return UserProfile(id, username, "LOCAL", savedHash, ex.nick, ex.avatar, ex.birth, ex.bio)
    }

    fun loginGoogleAccount(context: Context, emailOrName: String): UserProfile {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = "google_id_${emailOrName.lowercase()}"
        val id = prefs.getString(key, null) ?: generateUniqueId(context)
        prefs.edit()
            .putString(key, id)
            .putString("active_user_id", id)
            .putString("active_username", emailOrName)
            .putString("active_provider", "GOOGLE")
            .apply()
        persistentVaultDir(id)
        val ex = readProfileExtras(context, id)
        return UserProfile(id, emailOrName, "GOOGLE", "", ex.nick, ex.avatar, ex.birth, ex.bio)
    }

    fun currentUser(context: Context): UserProfile? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getString("active_user_id", null) ?: return null
        val name = prefs.getString("active_username", "User") ?: "User"
        val provider = prefs.getString("active_provider", "LOCAL") ?: "LOCAL"
        val ex = readProfileExtras(context, id)
        return UserProfile(id, name, provider, "", ex.nick, ex.avatar, ex.birth, ex.bio)
    }

    fun isBlocked(context: Context, userId: String): Boolean {
        val set = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet("blocked_ids", emptySet()).orEmpty()
        return set.contains(userId.uppercase())
    }

    fun setBlocked(context: Context, userId: String, blocked: Boolean) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val set = prefs.getStringSet("blocked_ids", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
        val key = userId.uppercase()
        if (blocked) set.add(key) else set.remove(key)
        prefs.edit().putStringSet("blocked_ids", set).apply()
    }

    fun isBlockedByPeer(context: Context, friendId: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean("blocked_by_${friendId.uppercase()}", false)
    }

    fun friendPresence(context: Context, friendId: String): String {
        if (isBlocked(context, friendId) || isBlockedByPeer(context, friendId)) return "BLOCKED"
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString("presence_${friendId.uppercase()}", "ONLINE") ?: "ONLINE"
    }
}
