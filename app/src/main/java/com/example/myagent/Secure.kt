package com.example.myagent

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class ApiEntry(
    val id: Long,
    val name: String,
    val url: String,
    val model: String,
    val key: String
)

// API কী এনক্রিপ্ট করে রাখা: পাসওয়ার্ডের ভল্ট (ব্যাকআপের জন্য) + ফোনের Keystore কপি (চালানোর জন্য)
object Secure {
    private const val ALIAS = "myagent_runtime_key"
    private const val ITER = 100000

    private fun vaultFile(ctx: Context) = File(ctx.applicationContext.filesDir, "vault.json")
    private fun runtimeFile(ctx: Context) = File(ctx.applicationContext.filesDir, "runtime.bin")

    fun entriesToJson(list: List<ApiEntry>): String {
        val arr = JSONArray()
        for (e in list) {
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("name", e.name)
                    .put("url", e.url)
                    .put("model", e.model)
                    .put("key", e.key)
            )
        }
        return arr.toString()
    }

    fun entriesFromJson(s: String): List<ApiEntry> {
        val out = ArrayList<ApiEntry>()
        val arr = JSONArray(s)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(
                ApiEntry(
                    o.getLong("id"),
                    o.optString("name"),
                    o.optString("url"),
                    o.optString("model"),
                    o.optString("key")
                )
            )
        }
        return out
    }

    private fun b64(b: ByteArray): String = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String): ByteArray = Base64.decode(s, Base64.NO_WRAP)

    private fun deriveKey(pw: CharArray, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(pw, salt, ITER, 256)
        val f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(f.generateSecret(spec).encoded, "AES")
    }

    fun hasVault(ctx: Context): Boolean = vaultFile(ctx).exists()

    // পাসওয়ার্ড দিয়ে এনক্রিপ্ট করা ফাইল (এটাই ব্যাকআপ হয়)
    fun saveVault(ctx: Context, pw: CharArray, list: List<ApiEntry>) {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val key = deriveKey(pw, salt)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key)
        val ct = c.doFinal(entriesToJson(list).toByteArray(Charsets.UTF_8))
        val o = JSONObject()
            .put("v", 1)
            .put("salt", b64(salt))
            .put("iv", b64(c.iv))
            .put("ct", b64(ct))
        vaultFile(ctx).writeText(o.toString())
    }

    // ভুল পাসওয়ার্ড হলে null
    fun openVault(ctx: Context, pw: CharArray): List<ApiEntry>? {
        return try {
            val o = JSONObject(vaultFile(ctx).readText())
            val key = deriveKey(pw, unb64(o.getString("salt")))
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, unb64(o.getString("iv"))))
            val plain = c.doFinal(unb64(o.getString("ct")))
            entriesFromJson(String(plain, Charsets.UTF_8))
        } catch (_: Throwable) {
            null
        }
    }

    private fun ksKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        val e = ks.getEntry(ALIAS, null)
        if (e is KeyStore.SecretKeyEntry) return e.secretKey
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return kg.generateKey()
    }

    // ফোনের নিরাপদ স্টোরে কপি (চ্যাটের সময় পাসওয়ার্ড ছাড়া পড়া যায়)
    fun saveRuntime(ctx: Context, list: List<ApiEntry>): Boolean {
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, ksKey())
            val ct = c.doFinal(entriesToJson(list).toByteArray(Charsets.UTF_8))
            runtimeFile(ctx).writeBytes(c.iv + ct)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun loadRuntime(ctx: Context): List<ApiEntry> {
        return try {
            val f = runtimeFile(ctx)
            if (!f.exists()) {
                emptyList()
            } else {
                val all = f.readBytes()
                val iv = all.copyOfRange(0, 12)
                val ct = all.copyOfRange(12, all.size)
                val c = Cipher.getInstance("AES/GCM/NoPadding")
                c.init(Cipher.DECRYPT_MODE, ksKey(), GCMParameterSpec(128, iv))
                entriesFromJson(String(c.doFinal(ct), Charsets.UTF_8))
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }
}

object ApiStore {
    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("app", Context.MODE_PRIVATE)

    fun list(ctx: Context): List<ApiEntry> = Secure.loadRuntime(ctx)

    fun activeId(ctx: Context): Long = prefs(ctx).getLong("api_active", 0L)

    fun setActive(ctx: Context, id: Long) {
        prefs(ctx).edit().putLong("api_active", id).apply()
    }

    fun active(ctx: Context): ApiEntry? {
        val l = list(ctx)
        val id = activeId(ctx)
        return l.firstOrNull { it.id == id } ?: l.firstOrNull()
    }
}
