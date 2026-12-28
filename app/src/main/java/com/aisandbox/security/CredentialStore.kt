package com.aisandbox.security

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class CredentialStore(context: Context) {
    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        context, "homunculi_credentials", masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    fun put(ref: String, value: String) = prefs.edit().putString(ref, value).apply()
    fun get(ref: String): String? = prefs.getString(ref, null)
    fun delete(ref: String) = prefs.edit().remove(ref).apply()
    fun has(ref: String): Boolean = prefs.contains(ref)
}
