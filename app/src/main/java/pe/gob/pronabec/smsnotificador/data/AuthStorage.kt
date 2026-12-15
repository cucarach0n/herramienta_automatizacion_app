package pe.gob.pronabec.smsnotificador.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object AuthEvents {
    private val _sessionExpired = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val sessionExpired: SharedFlow<String> = _sessionExpired

    private val _passwordChangeRequired = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val passwordChangeRequired: SharedFlow<Unit> = _passwordChangeRequired

    fun emitSessionExpired(reason: String = "Tu sesión expiró o fue revocada. Inicia sesión nuevamente.") {
        _sessionExpired.tryEmit(reason)
    }

    fun emitPasswordChangeRequired() {
        _passwordChangeRequired.tryEmit(Unit)
    }
}

class AuthStorage(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String?): String? {
        if (encoded.isNullOrBlank()) return null
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LEN) return null
            val iv = combined.copyOfRange(0, GCM_IV_LEN)
            val cipherBytes = combined.copyOfRange(GCM_IV_LEN, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun getAccessToken(): String? = decrypt(prefs.getString(KEY_ACCESS_TOKEN, null))

    fun getRefreshToken(): String? = decrypt(prefs.getString(KEY_REFRESH_TOKEN, null))

    fun getSavedUser(): MobileUser? {
        val id = prefs.getString(KEY_USER_ID, null)?.trim().orEmpty()
        val username = prefs.getString(KEY_USER_USERNAME, null)?.trim().orEmpty()
        if (id.isEmpty() || username.isEmpty()) return null
        return MobileUser(
            id = id,
            username = username,
            nombreCompleto = prefs.getString(KEY_USER_FULLNAME, username).orEmpty(),
            email = prefs.getString(KEY_USER_EMAIL, null),
            rol = prefs.getString(KEY_USER_ROL, "OPERADOR").orEmpty(),
            mustChangePassword = prefs.getBoolean(KEY_USER_MUST_CHANGE, false),
        )
    }

    fun hasSession(): Boolean {
        return !getAccessToken().isNullOrBlank() &&
            !getRefreshToken().isNullOrBlank() &&
            getSavedUser() != null
    }

    fun saveSession(accessToken: String, refreshToken: String, user: MobileUser) {
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, encrypt(accessToken))
            .putString(KEY_REFRESH_TOKEN, encrypt(refreshToken))
            .putString(KEY_USER_ID, user.id)
            .putString(KEY_USER_USERNAME, user.username)
            .putString(KEY_USER_FULLNAME, user.nombreCompleto)
            .putString(KEY_USER_EMAIL, user.email)
            .putString(KEY_USER_ROL, user.rol)
            .putBoolean(KEY_USER_MUST_CHANGE, user.mustChangePassword)
            .apply()
    }

    fun updateUser(user: MobileUser) {
        prefs.edit()
            .putString(KEY_USER_ID, user.id)
            .putString(KEY_USER_USERNAME, user.username)
            .putString(KEY_USER_FULLNAME, user.nombreCompleto)
            .putString(KEY_USER_EMAIL, user.email)
            .putString(KEY_USER_ROL, user.rol)
            .putBoolean(KEY_USER_MUST_CHANGE, user.mustChangePassword)
            .apply()
    }

    fun clearSession() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "sgdtools_auth_secure_prefs"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "sgdtools_app_auth_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LEN = 12
        private const val GCM_TAG_BITS = 128

        private const val KEY_ACCESS_TOKEN = "enc_access_token"
        private const val KEY_REFRESH_TOKEN = "enc_refresh_token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USER_USERNAME = "user_username"
        private const val KEY_USER_FULLNAME = "user_fullname"
        private const val KEY_USER_EMAIL = "user_email"
        private const val KEY_USER_ROL = "user_rol"
        private const val KEY_USER_MUST_CHANGE = "user_must_change_pwd"
    }
}
