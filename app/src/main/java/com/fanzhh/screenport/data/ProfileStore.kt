package com.fanzhh.screenport.data

import android.content.Context
import com.fanzhh.screenport.protocol.AuthMode
import org.json.JSONArray
import org.json.JSONObject

/**
 * Profile persistence. Passwords/keys are encrypted with [SecretVault] before
 * touching SharedPreferences; hosts are stored as a JSON array.
 */
class ProfileStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("screenport", Context.MODE_PRIVATE)
    private val vault = SecretVault()
    private val lock = Any()

    fun loadHosts(): List<HostProfile> = synchronized(lock) {
        val raw = prefs.getString(KEY_HOSTS, null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        buildList {
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                runCatching { parseHost(obj) }.getOrNull()?.let(::add)
            }
        }
    }

    fun saveHosts(hosts: List<HostProfile>) = synchronized(lock) {
        val array = JSONArray()
        hosts.forEach { array.put(serializeHost(it)) }
        prefs.edit().putString(KEY_HOSTS, array.toString()).apply()
    }

    fun upsert(host: HostProfile): List<HostProfile> = synchronized(lock) {
        val hosts = loadHosts().toMutableList()
        val index = hosts.indexOfFirst { it.id == host.id }
        if (index >= 0) hosts[index] = host else hosts.add(host)
        saveHosts(hosts)
        hosts
    }

    fun delete(id: String): List<HostProfile> = synchronized(lock) {
        val all = loadHosts()
        val target = all.firstOrNull { it.id == id }
        val hosts = all.filterNot { it.id == id }
        if (target != null && target.sshEnabled) {
            // Allow a re-added host to re-pin its key (e.g. after a clean macOS install).
            prefs.edit()
                .remove(hostKeyName(target.effectiveSshHost, target.sshPort))
                .apply {
                    if (target.fallbackHost.isNotBlank()) {
                        remove(hostKeyName(target.fallbackHost, target.sshPort))
                    }
                }
                .apply()
        }
        saveHosts(hosts)
        hosts
    }

    fun loadSettings(): AppSettings {
        return AppSettings(
            clipboardSync = prefs.getBoolean(KEY_CLIPBOARD, false),
            pictureInPicture = prefs.getBoolean(KEY_PIP, true),
            keepScreenOn = prefs.getBoolean(KEY_KEEP_AWAKE, true),
            autoKeyboardOnText = prefs.getBoolean(KEY_AUTO_KEYBOARD, true),
        )
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putBoolean(KEY_CLIPBOARD, settings.clipboardSync)
            .putBoolean(KEY_PIP, settings.pictureInPicture)
            .putBoolean(KEY_KEEP_AWAKE, settings.keepScreenOn)
            .putBoolean(KEY_AUTO_KEYBOARD, settings.autoKeyboardOnText)
            .apply()
    }

    fun sshHostKeyFingerprint(host: String, port: Int): String? {
        return prefs.getString(hostKeyName(host, port), null)
    }

    fun saveSshHostKeyFingerprint(host: String, port: Int, fingerprint: String) {
        prefs.edit().putString(hostKeyName(host, port), fingerprint).apply()
    }

    fun clearSshHostKeyFingerprint(host: String, port: Int) {
        prefs.edit().remove(hostKeyName(host, port)).apply()
    }

    private fun hostKeyName(host: String, port: Int): String {
        return "ssh_hostkey_${host.replace(':', '_')}_$port"
    }

    private fun serializeHost(host: HostProfile): JSONObject = JSONObject().apply {
        put("id", host.id)
        put("name", host.name)
        put("host", host.host)
        put("fallbackHost", host.fallbackHost)
        put("port", host.port)
        put("username", host.username)
        put("password", vault.encrypt(host.password))
        put("authMode", host.authMode.name)
        put("viewOnly", host.viewOnly)
        put("sshEnabled", host.sshEnabled)
        put("appleVirtualDisplay", host.appleVirtualDisplay)
        put("chinesePasteChannel", host.chinesePasteChannel.name)
        put("preferredMode", host.preferredMode.name)
        put("preferredQuality", host.preferredQuality.name)
        put("preferredResolution", host.preferredResolution ?: "")
        put("preferredVirtualHiDpi", host.preferredVirtualHiDpi)
        put("preferredZoom", host.preferredZoom.toDouble())
        put("sshHost", host.sshHost)
        put("sshPort", host.sshPort)
        put("sshUser", host.sshUser)
        put("sshAuth", host.sshAuth.name)
        put("sshPassword", vault.encrypt(host.sshPassword))
        put("sshKey", vault.encrypt(host.sshKey))
    }

    private fun parseHost(obj: JSONObject): HostProfile {
        val authMode = runCatching { AuthMode.valueOf(obj.optString("authMode", "AUTO")) }
            .getOrDefault(AuthMode.AUTO)
        val sshAuth = runCatching { SshAuth.valueOf(obj.optString("sshAuth", "PASSWORD")) }
            .getOrDefault(SshAuth.PASSWORD)
        val chinesePasteChannel = runCatching {
            ChinesePasteChannel.valueOf(obj.optString("chinesePasteChannel", "SSH"))
        }.getOrDefault(ChinesePasteChannel.SSH)
        val preferredMode = runCatching {
            SessionMode.valueOf(obj.optString("preferredMode", SessionMode.TOUCHPAD.name))
        }.getOrDefault(SessionMode.TOUCHPAD)
        val preferredQuality = when (val raw = obj.optString("preferredQuality", QualityMode.AUTO.name)) {
            "FAST" -> QualityMode.BALANCED
            else -> runCatching { QualityMode.valueOf(raw) }.getOrDefault(QualityMode.AUTO)
        }
        val preferredResolution = obj.optString("preferredResolution", "").ifBlank { null }
        val preferredVirtualHiDpi = obj.optBoolean("preferredVirtualHiDpi", true)
        val preferredZoom = obj.optDouble("preferredZoom", 1.0).toFloat().coerceIn(1.0f, 3.0f)
        return HostProfile(
            id = obj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
            name = obj.optString("name"),
            host = obj.optString("host"),
            fallbackHost = obj.optString("fallbackHost"),
            port = obj.optInt("port", 5900),
            username = obj.optString("username"),
            password = vault.decrypt(obj.optString("password")),
            authMode = authMode,
            viewOnly = obj.optBoolean("viewOnly", false),
            sshEnabled = obj.optBoolean("sshEnabled", false),
            appleVirtualDisplay = obj.optBoolean("appleVirtualDisplay", false),
            chinesePasteChannel = chinesePasteChannel,
            preferredMode = preferredMode,
            preferredQuality = preferredQuality,
            preferredResolution = preferredResolution,
            preferredVirtualHiDpi = preferredVirtualHiDpi,
            preferredZoom = preferredZoom,
            sshHost = obj.optString("sshHost"),
            sshPort = obj.optInt("sshPort", 22),
            sshUser = obj.optString("sshUser"),
            sshAuth = sshAuth,
            sshPassword = vault.decrypt(obj.optString("sshPassword")),
            sshKey = vault.decrypt(obj.optString("sshKey")),
        )
    }

    companion object {
        private const val KEY_HOSTS = "hosts_v1"
        private const val KEY_CLIPBOARD = "clipboard_sync"
        private const val KEY_PIP = "picture_in_picture"
        private const val KEY_KEEP_AWAKE = "keep_screen_on"
        private const val KEY_AUTO_KEYBOARD = "auto_keyboard_on_text"
    }
}
