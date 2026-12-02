package io.github.hazm8.heimdall

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The Thor's own credential: which Bifrost, and this device's token.
 *
 * The token is sealed with an AndroidKeyStore AES key, so a copy of the app's
 * preferences is not a copy of the credential (ADR-0003). The address is not a
 * secret and is stored as typed.
 *
 * A token that cannot be unsealed — the Keystore key was invalidated or the prefs
 * were restored onto another device — is treated as no token at all, which sends the
 * user back to pairing instead of failing forever.
 */
class DeviceCredentials(
    context: Context,
) {
    data class Stored(
        val endpoint: String,
        val token: String,
        val name: String,
        val role: String,
    )

    private val prefs = context.applicationContext.getSharedPreferences("bifrost", Context.MODE_PRIVATE)

    /**
     * Why [load] came back null, for the Setup screen: a token that could not be unsealed
     * is worth telling the user about, since pairing again is the only cure.
     */
    var loadError: String? = null
        private set

    fun load(): Stored? {
        val endpoint = prefs.getString(ENDPOINT, null)
        val sealed = prefs.getString(TOKEN, null)
        val unsealed = sealed?.let { runCatching { unseal(it) } }
        val token = unsealed?.getOrNull()
        // A token that will not unseal is worse than none: forget it rather than fail forever.
        if (unsealed?.isFailure == true) {
            Log.e(TAG, "Stored device token could not be unsealed; discarding it", unsealed.exceptionOrNull())
            loadError = "The stored token could not be read. Pair again."
            clear()
        }
        return if (endpoint == null || token == null) {
            null
        } else {
            Stored(endpoint, token, prefs.getString(NAME, "").orEmpty(), prefs.getString(ROLE, "").orEmpty())
        }
    }

    fun save(stored: Stored) {
        prefs
            .edit()
            .putString(ENDPOINT, stored.endpoint)
            .putString(TOKEN, seal(stored.token))
            .putString(NAME, stored.name)
            .putString(ROLE, stored.role)
            .apply()
    }

    fun clear() = prefs.edit().clear().apply()

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (store.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec
                .Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    /** `iv:ciphertext`, both base64: GCM supplies its own tag at the end of the ciphertext. */
    private fun seal(token: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val sealed = cipher.doFinal(token.toByteArray())
        return "${b64(cipher.iv)}:${b64(sealed)}"
    }

    private fun unseal(sealed: String): String {
        val (iv, body) = sealed.split(':', limit = 2)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, Base64.decode(iv, Base64.NO_WRAP)))
        return String(cipher.doFinal(Base64.decode(body, Base64.NO_WRAP)))
    }

    private fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private companion object {
        const val TAG = "Heimdall"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "heimdall-device-token"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val ENDPOINT = "endpoint"
        const val TOKEN = "token"
        const val NAME = "name"
        const val ROLE = "role"
    }
}
