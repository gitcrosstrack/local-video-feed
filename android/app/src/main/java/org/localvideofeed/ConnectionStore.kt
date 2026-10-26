package org.localvideofeed

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class ConnectionStore(context: Context) {
    private val preferences = context.getSharedPreferences("connection", Context.MODE_PRIVATE)
    private var lastSaved: Pair<String, String>? = null
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return (store.getKey("lvf-token", null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("lvf-token", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    fun load(): Pair<String, String> {
        val token = runCatching {
            val bytes = Base64.decode(preferences.getString("token", ""), Base64.NO_WRAP)
            require(bytes.size >= 28)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12))) }
            String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)))
        }.getOrDefault("")
        return (preferences.getString("base", "").orEmpty().ifBlank { "http://" } to token).also { lastSaved = it }
    }
    // Older versions only saved successful connections, so retain their auto-connect behavior.
    fun shouldAutoConnect(): Boolean = preferences.getBoolean("connected", preferences.contains("base"))

    fun save(base: String, token: String, connected: Boolean = false) {
        val previous = lastSaved ?: load()
        val editor = preferences.edit().putString("base", base).putBoolean("connected", connected)
        if (token.isEmpty()) {
            editor.remove("token")
        } else if (token != previous.second) {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
            val encrypted = Base64.encodeToString(cipher.iv + cipher.doFinal(token.toByteArray()), Base64.NO_WRAP)
            editor.putString("token", encrypted)
        }
        editor.apply()
        lastSaved = base to token
    }
}
