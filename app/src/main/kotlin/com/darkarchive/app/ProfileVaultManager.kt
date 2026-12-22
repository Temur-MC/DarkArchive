package com.darkarchive.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

data class UserProfile(
    val id: String,
    val username: String,
    val provider: String, // "LOCAL" yoki "GOOGLE"
    val passwordHash: String = "",
    val nickname: String = "",
    val avatarPath: String = "",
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
        val base = try {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        } catch (_: Exception) {
            null
        }
        val dir = if (base != null) File(base, "DarkArchive/Vault/$userId") else File("/sdcard/Documents/DarkArchive/Vault/$userId")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun importAvatarToVault(context: Context, userId: String, sourceUri: Uri): String? {
        return try {
            val input = context.contentResolver.openInputStream(sourceUri) ?: return null
            val targetDir = persistentVaultDir(userId)
            val outFile = File(targetDir, "avatar_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { out ->
                input.use { it.copyTo(out) }
            }
            if (outFile.exists() && outFile.length() > 0L) outFile.absolutePath else null
        } catch (_: Exception) {
            try {
                val fallbackDir = File(context.filesDir, "avatars/$userId").apply { mkdirs() }
                val outFile = File(fallbackDir, "avatar_${System.currentTimeMillis()}.jpg")
                context.contentResolver.openInputStream(sourceUri)?.use { inp ->
                    FileOutputStream(outFile).use { inp.copyTo(it) }
                }
                if (outFile.exists() && outFile.length() > 0L) outFile.absolutePath else null
            } catch (_: Exception) {
                null
            }
        }
    }

    fun saveImageToGallery(context: Context, imagePath: String): Boolean {
        val file = File(imagePath)
        if (!file.exists()) return false
        val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return false
        val name = "DarkArchive_${System.currentTimeMillis()}.jpg"

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/DarkArchive")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            } else {
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                val outDir = File(dir, "DarkArchive").apply { mkdirs() }
                val outFile = File(outDir, name)
                FileOutputStream(outFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                }
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private data class Extras(val nick: String, val avatar: String, val birth: String, val bio: String)

    private fun readExtras(context: Context, userId: String): Extras {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Extras(
            sp.getString("nick_$userId", "").orEmpty(),
            sp.getString("avatar_$userId", "").orEmpty(),
            sp.getString("birth_$userId", "").orEmpty(),
            sp.getString("bio_$userId", "").orEmpty()
        )
    }

    fun saveProfileDetails(
        context: Context,
        userId: String,
        nickname: String,
        avatarPath: String,
        birthDate: String,
        bio: String
    ) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("nick_$userId", nickname.trim())
            .putString("avatar_$userId", avatarPath.trim())
            .putString("birth_$userId", birthDate.trim())
            .putString("bio_$userId", bio.trim())
            .apply()
    }

    fun clearAvatar(context: Context, userId: String) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val path = sp.getString("avatar_$userId", "").orEmpty()
        if (path.isNotEmpty()) {
            try { File(path).delete() } catch (_: Exception) {}
        }
        sp.edit().putString("avatar_$userId", "").apply()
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
        val ex = readExtras(context, id)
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
        val ex = readExtras(context, id)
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
        val ex = readExtras(context, id)
        return UserProfile(id, emailOrName, "GOOGLE", "", ex.nick, ex.avatar, ex.birth, ex.bio)
    }

    fun currentUser(context: Context): UserProfile? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getString("active_user_id", null) ?: return null
        val name = prefs.getString("active_username", "User") ?: "User"
        val provider = prefs.getString("active_provider", "LOCAL") ?: "LOCAL"
        val ex = readExtras(context, id)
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

    fun saveFriendProfile(
        context: Context,
        friendId: String,
        username: String,
        nickname: String,
        bio: String,
        birthDate: String
    ) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("f_user_${friendId.uppercase()}", username)
            .putString("f_nick_${friendId.uppercase()}", nickname)
            .putString("f_bio_${friendId.uppercase()}", bio)
            .putString("f_birth_${friendId.uppercase()}", birthDate)
            .apply()
    }

    fun loadFriendProfile(context: Context, friendId: String): UserProfile {
        val key = friendId.uppercase()
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return UserProfile(
            id = key,
            username = sp.getString("f_user_$key", "demo_friend").orEmpty(),
            provider = "FRIEND",
            nickname = sp.getString("f_nick_$key", "Demo Do'st").orEmpty(),
            birthDate = sp.getString("f_birth_$key", "Kiritilmagan").orEmpty(),
            bio = sp.getString("f_bio_$key", "Dark Archive foydalanuvchisi").orEmpty()
        )
    }
}
