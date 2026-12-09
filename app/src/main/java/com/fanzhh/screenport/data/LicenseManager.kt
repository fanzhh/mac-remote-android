package com.fanzhh.screenport.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.fanzhh.screenport.I18n
import com.fanzhh.screenport.R

sealed interface ActivationResult {
    data class Success(val license: VerifiedLicense) : ActivationResult
    data class Invalid(val message: String) : ActivationResult
}

/**
 * Persists the 7-day trial start timestamp (measured from the user's first
 * successful Mac connection) and offline Ed25519 lifetime license in
 * Android Keystore-encrypted SharedPreferences.
 */
class LicenseManager(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val vault = SecretVault()
    private val lock = Any()

    var status by mutableStateOf<LicenseStatus>(LicenseStatus.TrialNotStarted)
        private set

    init {
        refresh()
    }

    fun refresh(): LicenseStatus = synchronized(lock) {
        val now = System.currentTimeMillis()
        val storedKey = readEncrypted(KEY_LICENSE_CODE)
        val verified = storedKey.takeIf { it.isNotBlank() }?.let { LicenseVerifier.verify(it) }
        val firstConnected = readEncryptedLong(KEY_FIRST_CONNECTED_MS)
        val previousMaxWall = readEncryptedLong(KEY_MAX_WALL_MS)
        val updatedMaxWall = maxOf(previousMaxWall, now)
        if (updatedMaxWall > previousMaxWall && firstConnected > 0L) {
            writeEncryptedLong(KEY_MAX_WALL_MS, updatedMaxWall)
        }
        val computed = LicenseVerifier.evaluateStatus(
            verifiedLicense = verified,
            firstConnectedAtMillis = firstConnected,
            maxObservedWallMillis = updatedMaxWall,
            nowMillis = now,
        )
        status = computed
        computed
    }

    /** Starts the 7-day full-feature trial on the first successful Mac connection. */
    fun markTrialStartedIfNeeded() = synchronized(lock) {
        val storedKey = readEncrypted(KEY_LICENSE_CODE)
        if (storedKey.isNotBlank() && LicenseVerifier.verify(storedKey) != null) return@synchronized
        val existing = readEncryptedLong(KEY_FIRST_CONNECTED_MS)
        if (existing <= 0L) {
            val now = System.currentTimeMillis()
            writeEncryptedLong(KEY_FIRST_CONNECTED_MS, now)
            writeEncryptedLong(KEY_MAX_WALL_MS, now)
        }
        refresh()
    }

    fun activate(rawCode: String): ActivationResult = synchronized(lock) {
        val trimmed = rawCode.trim()
        if (trimmed.isEmpty()) {
            return@synchronized ActivationResult.Invalid(I18n.t(R.string.license_err_empty, "请输入激活码"))
        }
        val verified = LicenseVerifier.verify(trimmed)
            ?: return@synchronized ActivationResult.Invalid(I18n.t(R.string.license_err_invalid, "激活码无效或格式不正确，请检查后重试"))
        val normalized = trimmed.replace(Regex("\\s+"), "").uppercase()
        writeEncrypted(KEY_LICENSE_CODE, normalized)
        refresh()
        ActivationResult.Success(verified)
    }

    private fun readEncrypted(key: String): String {
        val raw = prefs.getString(key, null) ?: return ""
        return vault.decrypt(raw)
    }

    private fun writeEncrypted(key: String, plain: String) {
        prefs.edit().putString(key, vault.encrypt(plain)).apply()
    }

    private fun readEncryptedLong(key: String): Long {
        return readEncrypted(key).toLongOrNull() ?: 0L
    }

    private fun writeEncryptedLong(key: String, value: Long) {
        writeEncrypted(key, value.toString())
    }

    companion object {
        private const val PREFS_NAME = "glassport_license"
        private const val KEY_LICENSE_CODE = "lic_code_v1"
        private const val KEY_FIRST_CONNECTED_MS = "trial_first_conn_v1"
        private const val KEY_MAX_WALL_MS = "trial_max_wall_v1"
    }
}
