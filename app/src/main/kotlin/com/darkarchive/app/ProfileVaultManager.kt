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
    val passwordHash: String = ""
)

data class FriendRequestItem(val fromId: String, val fromName: String, val status: String)
data class ChatMessageItem(
    val id: String,
    val senderId: String,
    val receiverId: String,
    val type: String, // "TEXT", "FILE", "VOICE", "VIDEO"
    val content: String,
    val fileUri: String = "",
    val timestamp: Long = System.currentTimeMillis()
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

    // Ilova o'chsa ham saqlanib qolishi uchun tashqi papka
    fun persistentVaultDir(userId: String): File {
        val base = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        val dir = File(base, "DarkArchive/Vault/$userId")
        if (!dir.exists()) dir.mkdirs()
        return dir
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
        return UserProfile(id, username, "LOCAL", hash)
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
        return UserProfile(id, username, "LOCAL", savedHash)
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
        return UserProfile(id, emailOrName, "GOOGLE")
    }

    fun currentUser(context: Context): UserProfile? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getString("active_user_id", null) ?: return null
        val name = prefs.getString("active_username", "User") ?: "User"
        val provider = prefs.getString("active_provider", "LOCAL") ?: "LOCAL"
        return UserProfile(id, name, provider)
    }
}
