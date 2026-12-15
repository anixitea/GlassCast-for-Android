package com.glasscast.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * API keys a listener brings for transcription.
 *
 * On the phone, each is encrypted with an AES key that lives in the Android
 * Keystore — in the phone's secure hardware where it has some — and can't be
 * read out of it, so the stored text is useless copied anywhere else. They
 * never go into the backup file.
 *
 * Signed in with Google (2.5), they also go with the library to the
 * account's own Drive file (GoogleAccount), so the listener's other phones
 * and the TV can transcribe without pasting the key again. Each key carries
 * when it was set or removed, and the latest wins on every device.
 *
 * If the Keystore key is ever lost (a restore onto a new phone, say), what's
 * stored can't be read and is treated as no key at all: the listener pastes
 * it again, or it comes back with the next sync.
 */
class SecretStore(context: Context) {

    private val prefs = context.getSharedPreferences("glasscast_secrets", Context.MODE_PRIVATE)
    /** When each key was last set or removed, for sync. No secrets in it. */
    private val times = context.getSharedPreferences("glasscast_secret_times", Context.MODE_PRIVATE)

    /** Told when a key is set or removed here (not by a sync), so the account can be updated. */
    var onChanged: (() -> Unit)? = null

    private val _names = MutableStateFlow(storedNames())
    /** Which secrets are set, so screens update when one is added or removed. */
    val names: StateFlow<Set<String>> = _names.asStateFlow()

    fun has(name: String): Boolean = name in _names.value

    /** The last four characters, to tell keys apart without showing them. */
    fun hint(name: String): String = prefs.getString("$name$HINT", null).orEmpty()

    fun get(name: String): String? {
        val stored = prefs.getString(name, null) ?: return null
        return try {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_LENGTH))
            String(cipher.doFinal(bytes, IV_LENGTH, bytes.size - IV_LENGTH), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun put(name: String, value: String) = put(name, value, System.currentTimeMillis(), notify = true)

    private fun put(name: String, value: String, at: Long, notify: Boolean) {
        val clean = value.trim()
        if (clean.isEmpty()) return remove(name, at, notify)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val sealed = cipher.doFinal(clean.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString(name, Base64.encodeToString(iv + sealed, Base64.NO_WRAP))
            .putString("$name$HINT", clean.takeLast(4))
            .apply()
        _names.value = storedNames() + name
        times.edit().putLong(name, at).remove("$name$REMOVED").apply()
        if (notify) onChanged?.invoke()
    }

    fun remove(name: String) = remove(name, System.currentTimeMillis(), notify = true)

    private fun remove(name: String, at: Long, notify: Boolean) {
        prefs.edit().remove(name).remove("$name$HINT").apply()
        _names.value = _names.value - name
        times.edit().putLong(name, at).putBoolean("$name$REMOVED", true).apply()
        if (notify) onChanged?.invoke()
    }

    /** Every key set or removed here, with when, for the account's file. */
    fun syncedJson(): org.json.JSONObject {
        val out = org.json.JSONObject()
        for ((name, at) in times.all) {
            if (name.endsWith(REMOVED) || at !is Long) continue
            val entry = org.json.JSONObject().put("at", at)
            if (times.getBoolean("$name$REMOVED", false)) {
                entry.put("removed", true)
            } else {
                entry.put("value", get(name) ?: continue)
            }
            out.put(name, entry)
        }
        // A key pasted before keys were timed (the 2.5 test builds) has no
        // time, and wasn't sent at all (2.6.5): it goes as the oldest, so a
        // device with nothing takes it and one with its own keeps its own.
        for (name in storedNames()) {
            if (out.has(name) || times.contains(name)) continue
            val value = get(name) ?: continue
            out.put(name, org.json.JSONObject().put("at", 1L).put("value", value))
        }
        return out
    }

    /** The account's keys, each taken where it was set or removed after this phone's. */
    fun mergeSynced(remote: org.json.JSONObject?) {
        remote ?: return
        for (name in remote.keys()) {
            if (!name.startsWith("transcribe_")) continue
            val entry = remote.optJSONObject(name) ?: continue
            val at = entry.optLong("at")
            if (at <= times.getLong(name, 0L)) continue
            if (entry.optBoolean("removed")) {
                remove(name, at, notify = false)
            } else {
                val value = entry.optString("value").takeIf { it.isNotBlank() } ?: continue
                put(name, value, at, notify = false)
            }
        }
    }

    private fun storedNames(): Set<String> =
        prefs.all.keys.filterTo(HashSet()) { !it.endsWith(HINT) }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        private const val KEYSTORE = "AndroidKeyStore"
        private const val ALIAS = "glasscast_secrets"
        private const val TRANSFORM = "AES/GCM/NoPadding"
        private const val IV_LENGTH = 12
        private const val HINT = ".hint"
        private const val REMOVED = ".removed"

        /** The name a service's key is stored under. */
        fun keyFor(service: TranscriptService) = "transcribe_${service.name.lowercase()}"
    }
}
