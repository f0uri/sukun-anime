package com.youssef.sukun.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.youssef.sukun.BuildConfig
import com.youssef.sukun.R
import com.youssef.sukun.util.LocaleHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.core.content.FileProvider
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.net.Uri
import android.os.Build
import java.security.MessageDigest

class SettingsViewModel(private val context: Context) : ViewModel() {

    private val prefs = context.getSharedPreferences("anime_radar_settings", Context.MODE_PRIVATE)

    private val _notificationsEnabled = MutableStateFlow(prefs.getBoolean("notifications_enabled", true))
    val notificationsEnabled: StateFlow<Boolean> = _notificationsEnabled

    private val _autoUpdate = MutableStateFlow(prefs.getBoolean("auto_update", true))
    val autoUpdate: StateFlow<Boolean> = _autoUpdate

    private val _darkMode = MutableStateFlow(prefs.getBoolean("dark_mode", false))
    val darkMode: StateFlow<Boolean> = _darkMode

    private val _timezone = MutableStateFlow(prefs.getString("timezone", "Asia/Tokyo") ?: "Asia/Tokyo")
    val timezone: StateFlow<String> = _timezone

    private val _language = MutableStateFlow(prefs.getString("language", "ar") ?: "ar")
    val language: StateFlow<String> = _language

    private val _reminderHour = MutableStateFlow(prefs.getInt("reminder_hour", 9))
    val reminderHour: StateFlow<Int> = _reminderHour

    private val _reminderMinute = MutableStateFlow(prefs.getInt("reminder_minute", 0))
    val reminderMinute: StateFlow<Int> = _reminderMinute

    private val _tapSoundEnabled = MutableStateFlow(prefs.getBoolean("tap_sound_enabled", true))
    val tapSoundEnabled: StateFlow<Boolean> = _tapSoundEnabled

    private val _notificationOffsetMinutes = MutableStateFlow(prefs.getInt("notification_offset_minutes", 0))
    val notificationOffsetMinutes: StateFlow<Int> = _notificationOffsetMinutes

    private val _morningSummaryEnabled = MutableStateFlow(prefs.getBoolean("morning_summary_enabled", true))
    val morningSummaryEnabled: StateFlow<Boolean> = _morningSummaryEnabled

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState

    private val _currentVersion = MutableStateFlow(BuildConfig.VERSION_NAME)
    val currentVersion: StateFlow<String> = _currentVersion

    sealed class UpdateState {
        object Idle : UpdateState()
        object Checking : UpdateState()
        object NoUpdate : UpdateState()
        data class UpdateAvailable(val version: String, val notes: String?, val downloadUrl: String) : UpdateState()
        /** Live download progress 0..100, or -1 when the size is unknown. */
        data class Downloading(val progress: Int) : UpdateState()
        object Installing : UpdateState()
        /** Resource id of the (generic) error message; the screen renders it. */
        data class Error(val messageRes: Int) : UpdateState()
    }

    /**
     * Set by the silent background check (app start) when a newer release
     * exists, so Home can show the update banner without the user having
     * to open Settings and check manually.
     */
    private val _availableUpdate = MutableStateFlow<UpdateState.UpdateAvailable?>(null)
    val availableUpdate: StateFlow<UpdateState.UpdateAvailable?> = _availableUpdate

    fun setNotificationsEnabled(enabled: Boolean) {
        _notificationsEnabled.value = enabled
        prefs.edit().putBoolean("notifications_enabled", enabled).apply()
    }

    fun setAutoUpdate(enabled: Boolean) {
        _autoUpdate.value = enabled
        prefs.edit().putBoolean("auto_update", enabled).apply()
    }

    fun setDarkMode(enabled: Boolean) {
        _darkMode.value = enabled
        prefs.edit().putBoolean("dark_mode", enabled).apply()
    }

    fun setTimezone(timezone: String) {
        _timezone.value = timezone
        prefs.edit().putString("timezone", timezone).apply()
    }

    fun setLanguage(language: String) {
        _language.value = language
        prefs.edit().putString("language", language).apply()
        // Apply immediately: refresh the app-wide locale; MainActivity
        // watches `language` and recreates so the UI switches at once.
        LocaleHelper.refreshResources(context.applicationContext)
    }

    fun setReminderTime(hour: Int, minute: Int) {
        _reminderHour.value = hour
        _reminderMinute.value = minute
        prefs.edit()
            .putInt("reminder_hour", hour)
            .putInt("reminder_minute", minute)
            .apply()
    }

    fun setTapSoundEnabled(enabled: Boolean) {
        _tapSoundEnabled.value = enabled
        prefs.edit().putBoolean("tap_sound_enabled", enabled).apply()
    }

    /** 0 = at airing, 10 or 30 = minutes before. Re-schedules every alarm. */
    fun setNotificationOffsetMinutes(minutes: Int) {
        val value = when (minutes) {
            10, 30 -> minutes
            else -> 0
        }
        _notificationOffsetMinutes.value = value
        prefs.edit().putInt("notification_offset_minutes", value).apply()
        viewModelScope.launch {
            com.youssef.sukun.notification.AlarmScheduler.scheduleAllFromDb(context)
        }
    }

    fun setMorningSummaryEnabled(enabled: Boolean) {
        _morningSummaryEnabled.value = enabled
        prefs.edit().putBoolean("morning_summary_enabled", enabled).apply()
        if (enabled) {
            com.youssef.sukun.sync.MorningSummaryWorker.schedule(context)
        } else {
            com.youssef.sukun.sync.MorningSummaryWorker.cancel(context)
        }
    }

    fun getReminderTimeString(): String {
        val time = LocalTime.of(_reminderHour.value, _reminderMinute.value)
        val formatter = java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.getDefault())
        return time.format(formatter)
    }

    /** Fetches (version, notes, apkUrl) of the latest GitHub release. */
    private suspend fun fetchLatestRelease(): Triple<String, String?, String> =
        withContext(Dispatchers.IO) {
            val conn = (URL("https://api.github.com/repos/f0uri/sukun-anime/releases/latest").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                connectTimeout = 15000
                readTimeout = 15000
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText() ?: ""
            if (code !in 200..299) throw Exception("HTTP $code")
            val tagName = Regex("\"tag_name\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1)?.removePrefix("v") ?: ""
            val releaseNotes = Regex("\"body\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(body)?.groupValues?.get(1)
                ?.replace("\\r\\n", "\n")?.replace("\\n", "\n")?.replace("\\\"", "\"")
            val apkUrl = Regex("\"browser_download_url\"\\s*:\\s*\"([^\"]+\\.apk)\"").find(body)?.groupValues?.get(1) ?: ""
            Triple(tagName, releaseNotes, apkUrl)
        }

    fun checkForUpdates() {
        viewModelScope.launch {
            _updateState.value = UpdateState.Checking
            try {
                val (tag, notes, downloadUrl) = fetchLatestRelease()
                val current = BuildConfig.VERSION_NAME
                if (tag.isEmpty()) {
                    _updateState.value = UpdateState.Error(R.string.update_error_read_version)
                } else if (isNewerVersion(tag, current)) {
                    if (downloadUrl.isEmpty()) {
                        // A release without a usable apk is not something to offer.
                        _updateState.value = UpdateState.Error(R.string.update_error_read_version)
                        return@launch
                    }
                    val available = UpdateState.UpdateAvailable(tag, notes, downloadUrl)
                    _updateState.value = available
                    _availableUpdate.value = available
                } else {
                    _updateState.value = UpdateState.NoUpdate
                    _availableUpdate.value = null
                }
            } catch (e: Exception) {
                // A check that could not reach GitHub must never read as "you are up to
                // date"; the failure stays on screen until the next attempt.
                _updateState.value = UpdateState.Error(R.string.update_error_check)
            }
        }
    }

    /**
     * Silent check on app start (throttled to once per 6 hours): when a
     * newer release exists, Home shows the update banner and one system
     * notification is posted per new version, so the user never has to
     * discover updates by checking Settings manually.
     */
    fun checkForUpdatesSilently() {
        val now = System.currentTimeMillis()
        val lastCheck = prefs.getLong("last_update_check", 0L)
        if (now - lastCheck < 6 * 60 * 60 * 1000L) return
        prefs.edit().putLong("last_update_check", now).apply()
        viewModelScope.launch {
            try {
                val (tag, notes, downloadUrl) = fetchLatestRelease()
                if (tag.isNotEmpty() && isNewerVersion(tag, BuildConfig.VERSION_NAME)) {
                    _availableUpdate.value = UpdateState.UpdateAvailable(tag, notes, downloadUrl)
                    if (prefs.getString("last_notified_update", null) != tag) {
                        prefs.edit().putString("last_notified_update", tag).apply()
                        try {
                            com.youssef.sukun.notification.NotificationManager(context.applicationContext)
                                .showUpdateNotification(tag, notes)
                        } catch (e: Exception) {
                            // Notification is best-effort; the banner still shows.
                        }
                    }
                } else {
                    _availableUpdate.value = null
                }
            } catch (e: Exception) {
                // Silent: a failed background check must never bother the user.
            }
        }
    }

    private fun isNewerVersion(latest: String, current: String): Boolean {
        val latestParts = latest.split(".", "-").mapNotNull { it.toIntOrNull() }
        val currentParts = current.split(".", "-").mapNotNull { it.toIntOrNull() }
        val length = maxOf(latestParts.size, currentParts.size)
        for (i in 0 until length) {
            val latestPart = latestParts.getOrElse(i) { 0 }
            val currentPart = currentParts.getOrElse(i) { 0 }
            if (latestPart != currentPart) return latestPart > currentPart
        }
        return false
    }

    fun installUpdate(downloadUrl: String) {
        viewModelScope.launch {
            _updateState.value = UpdateState.Downloading(0)
            try {
                val apkFile = withContext(Dispatchers.IO) { download(downloadUrl) }
                // Nothing reaches the installer unless it is this app's own package,
                // signed by the same certificate as the copy already on the phone.
                // A substituted response, a redirected download or an HTML error page
                // therefore ends here instead of on an install prompt.
                if (!isSignedByThisApp(apkFile)) {
                    apkFile.delete()
                    _updateState.value = UpdateState.Error(R.string.update_error_signature)
                    return@launch
                }
                _updateState.value = UpdateState.Installing
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                    val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    _updateState.value = UpdateState.Error(R.string.update_error_permission)
                } else {
                    val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", apkFile)
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    _updateState.value = UpdateState.Idle
                }
            } catch (e: Exception) {
                _updateState.value = UpdateState.Error(R.string.update_error_install)
            }
            kotlinx.coroutines.delay(3000)
            if (_updateState.value is UpdateState.Downloading || _updateState.value is UpdateState.Installing || _updateState.value is UpdateState.Error) {
                _updateState.value = UpdateState.Idle
            }
        }
    }

    /**
     * Fetches the APK to the cache, refusing anything that is not an https GitHub download.
     * Redirects are followed because a release asset redirects to githubusercontent, and the
     * host is re-checked after the redirect: the final URL has to be a GitHub host too.
     */
    private fun download(downloadUrl: String): File {
        val url = trustedUpdateUrl(downloadUrl) ?: throw IllegalArgumentException("untrusted update url")
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, "sukun-update.apk")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 30000
            readTimeout = 120000
        }
        try {
            if (conn.responseCode !in 200..299) throw Exception("HTTP ${conn.responseCode}")
            if (!isGitHubHost(conn.url?.host)) throw IllegalStateException("update redirected off GitHub")
            val totalBytes = conn.contentLengthLong
            if (totalBytes > MAX_UPDATE_BYTES) throw IllegalStateException("update too large")
            // Live progress: copy in chunks and publish the percent
            // so the user watches the download move instead of
            // staring at a spinner on a slow connection.
            var downloadedBytes = 0L
            var lastReported = -1
            conn.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        downloadedBytes += read
                        if (downloadedBytes > MAX_UPDATE_BYTES) throw IllegalStateException("update too large")
                        out.write(buffer, 0, read)
                        val percent = if (totalBytes > 0) {
                            ((downloadedBytes * 100) / totalBytes).toInt().coerceIn(0, 100)
                        } else -1
                        if (percent != lastReported) {
                            lastReported = percent
                            _updateState.value = UpdateState.Downloading(percent)
                        }
                    }
                }
            }
            return file
        } finally {
            conn.disconnect()
        }
    }

    /** The release is only ever read from a GitHub host, over https. */
    private fun trustedUpdateUrl(raw: String): URL? = runCatching {
        val url = URL(raw)
        when {
            !url.protocol.equals("https", ignoreCase = true) -> null
            !isGitHubHost(url.host) -> null
            else -> url
        }
    }.getOrNull()

    private fun isGitHubHost(host: String?): Boolean {
        val name = host?.lowercase() ?: return false
        return name == "github.com" || name.endsWith(".github.com") ||
            name == "githubusercontent.com" || name.endsWith(".githubusercontent.com")
    }

    /**
     * True only when [apk] parses as a package, carries this app's package name and every
     * signer digest matches the installed app's. The system installer refuses a mismatched
     * signature on its own; this refuses it before the prompt, and it also rejects a file
     * that is not an APK at all.
     */
    @Suppress("DEPRECATION")
    private fun isSignedByThisApp(apk: File): Boolean {
        if (!apk.isFile || apk.length() == 0L) return false
        val manager = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val archive = runCatching { manager.getPackageArchiveInfo(apk.absolutePath, flags) }
            .getOrNull() ?: return false
        if (archive.packageName != context.packageName) return false
        val incoming = signerDigests(archive) ?: return false
        val installed = runCatching { manager.getPackageInfo(context.packageName, flags) }
            .getOrNull() ?: return false
        val current = signerDigests(installed) ?: return false
        return incoming.isNotEmpty() && incoming == current
    }

    @Suppress("DEPRECATION")
    private fun signerDigests(info: android.content.pm.PackageInfo): Set<String>? {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        } ?: return null
        if (signatures.isEmpty()) return null
        return signatures.mapNotNull { signature ->
            runCatching {
                MessageDigest.getInstance("SHA-256")
                    .digest(signature.toByteArray())
                    .joinToString("") { b -> String.format(java.util.Locale.ROOT, "%02x", b) }
            }.getOrNull()
        }.toSet()
    }

    companion object {
        /** An APK is 21 MB today; anything past this is not our update. */
        private const val MAX_UPDATE_BYTES = 200L * 1024 * 1024

        fun getVersionName(context: Context): String {
            return try {
                val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                packageInfo.versionName ?: BuildConfig.VERSION_NAME
            } catch (e: Exception) {
                BuildConfig.VERSION_NAME
            }
        }
    }
}
