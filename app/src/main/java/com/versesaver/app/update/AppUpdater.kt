package com.versesaver.app.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.versesaver.app.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

// App updates without a store. A Cloudflare Worker serves /app/latest.json and the APK it names
// (updates/release.sh publishes them). The APK is served in pieces because Cloudflare limits each
// file to 25 MB. When Verse Saver comes to the front it reads latest.json; a newer versionCode
// shows as one quiet line on the start screen and a dot on Settings. Update downloads the pieces into one file, checks its size and
// SHA-256 against latest.json, and hands it to Android's PackageInstaller, which also refuses
// anything not signed with this app's key, so an update can never replace your data with
// someone else's app.

/** What /app/latest.json says. [parts] are paths on the update server, in order. */
data class Release(
    val versionCode: Int,
    val versionName: String,
    val parts: List<String>,
    val sha256: String,
    val size: Long,
    val notes: String = ""
)

sealed interface UpdateState {
    data object None : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    /** Android needs "Install unknown apps" turned on for Verse Saver first. */
    data class NeedsPermission(val release: Release) : UpdateState
    /** Handed to Android; its confirm screen is up, or the install is running. */
    data class Installing(val release: Release) : UpdateState
    data class Failed(val release: Release, val message: String) : UpdateState
}

enum class CheckResult { UpToDate, Available, Offline }

object AppUpdater {
    const val BASE = "https://versesaver-updates.rameninmytrombone.workers.dev"
    private const val TAG = "AppUpdater"
    private const val CHECK_EVERY_MS = 30 * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.None)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private var lastCheck = 0L
    /** The version whose line on the start screen was closed (it can still be installed from Settings). */
    private val _hidden = MutableStateFlow(0)
    val hidden: StateFlow<Int> = _hidden.asStateFlow()
    private var job: Job? = null
    private lateinit var app: Context

    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        _hidden.value = prefs().getInt("hidden", 0)
        // An APK from an earlier update is no use once it's installed.
        scope.launch(Dispatchers.IO) { dir().listFiles()?.forEach { it.delete() } }
    }

    private fun prefs() = app.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private fun dir() = File(app.cacheDir, "update")

    /** Checks the server, at most every half hour unless [force]d (the Settings button). */
    suspend fun check(force: Boolean = false): CheckResult {
        val now = System.currentTimeMillis()
        if (!force && now - lastCheck < CHECK_EVERY_MS) {
            return if (_state.value is UpdateState.None) CheckResult.UpToDate else CheckResult.Available
        }
        val release = try {
            fetchLatest()
        } catch (e: Exception) {
            Log.d(TAG, "update check failed: $e")
            return CheckResult.Offline
        }
        lastCheck = now
        if (release == null || release.versionCode <= BuildConfig.VERSION_CODE) {
            if (_state.value !is UpdateState.Installing) _state.value = UpdateState.None
            return CheckResult.UpToDate
        }
        val busy = _state.value.let { it is UpdateState.Downloading || it is UpdateState.Installing }
        if (!busy) _state.value = UpdateState.Available(release)
        return CheckResult.Available
    }

    /** The ✕ on the start screen's line: not shown there again until a newer version comes out. */
    fun hide() {
        val release = _state.value.release() ?: return
        _hidden.value = release.versionCode
        prefs().edit().putInt("hidden", release.versionCode).apply()
    }

    /** "Update": download, verify, install. */
    fun update() {
        val release = _state.value.release() ?: return
        if (job?.isActive == true) return
        if (!app.packageManager.canRequestPackageInstalls()) {
            _state.value = UpdateState.NeedsPermission(release)
            app.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        job = scope.launch {
            _state.value = UpdateState.Downloading(release, 0f)
            val apk = try {
                download(release)
            } catch (e: IOException) {
                Log.d(TAG, "download failed: $e")
                _state.value = UpdateState.Failed(release, (e as? BadDownload)?.message ?: "Couldn't download the update. Check your connection.")
                return@launch
            }
            _state.value = UpdateState.Installing(release)
            try {
                withContext(Dispatchers.IO) { install(apk) }
            } catch (e: Exception) {
                Log.w(TAG, "install failed to start", e)
                _state.value = UpdateState.Failed(release, "Couldn't start the install.")
            }
        }
    }

    /** The app came back to the front: carry on if "Install unknown apps" was just allowed. */
    fun onResume() {
        val s = _state.value
        if (s is UpdateState.NeedsPermission && app.packageManager.canRequestPackageInstalls()) {
            _state.value = UpdateState.Available(s.release)
            update()
        }
    }

    /** From Android's installer. Success needs nothing: Android replaces the app and closes it. */
    fun installResult(status: Int, message: String?) {
        val release = _state.value.release() ?: return
        _state.value = when (status) {
            PackageInstaller.STATUS_FAILURE_ABORTED -> UpdateState.Available(release) // cancelled
            PackageInstaller.STATUS_FAILURE_STORAGE -> UpdateState.Failed(release, "Not enough space for the update.")
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                UpdateState.Failed(release, "This update can't install over your copy of Verse Saver.")
            else -> UpdateState.Failed(release, "The update didn't install." + (message?.let { " ($it)" } ?: ""))
        }
    }

    private fun connect(path: String): HttpURLConnection =
        (URL(BASE + path).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 60_000
            useCaches = false
            setRequestProperty("Cache-Control", "no-cache")
        }

    private suspend fun fetchLatest(): Release? = withContext(Dispatchers.IO) {
        val conn = connect("/app/latest.json?t=${System.currentTimeMillis()}")
        try {
            when (val code = conn.responseCode) {
                404 -> null // nothing published yet
                200 -> runCatching {
                    val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val parts = o.getJSONArray("parts")
                    Release(
                        o.getInt("versionCode"), o.getString("versionName"),
                        (0 until parts.length()).map { parts.getString(it) },
                        o.getString("sha256"), o.getLong("size"), o.optString("notes")
                    )
                }.getOrNull()
                else -> throw IOException("HTTP $code")
            }
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun download(release: Release): File = withContext(Dispatchers.IO) {
        val folder = dir().apply { mkdirs() }
        val file = File(folder, "VerseSaver-${release.versionCode}.apk")
        val digest = MessageDigest.getInstance("SHA-256")
        var read = 0L
        var shown = -1
        file.outputStream().use { out ->
            for (part in release.parts) {
                val conn = connect(part)
                try {
                    if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
                    conn.inputStream.use { input ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            digest.update(buf, 0, n)
                            read += n
                            if (read > release.size) throw BadDownload()
                            val pct = (read * 100 / release.size.coerceAtLeast(1)).toInt()
                            if (pct != shown) {
                                shown = pct
                                _state.value = UpdateState.Downloading(release, pct / 100f)
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            }
        }
        val sha = digest.digest().joinToString("") { "%02x".format(it) }
        if (read != release.size || !sha.equals(release.sha256, ignoreCase = true)) {
            file.delete()
            throw BadDownload()
        }
        file
    }

    private fun install(apk: File) {
        val installer = app.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(app.packageName)
            setSize(apk.length())
            // Once Verse Saver has installed itself, Android 12+ can update it without asking again.
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val result = PendingIntent.getBroadcast(app, id, Intent(app, InstallResultReceiver::class.java), flags)
            session.commit(result.intentSender)
        }
    }

    private class BadDownload : IOException("The download was damaged. Try again.")

    fun UpdateState.release(): Release? = when (this) {
        UpdateState.None -> null
        is UpdateState.Available -> release
        is UpdateState.Downloading -> release
        is UpdateState.NeedsPermission -> release
        is UpdateState.Installing -> release
        is UpdateState.Failed -> release
    }
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            // Android's "Do you want to update this app?" screen.
            @Suppress("DEPRECATION")
            val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            else intent.getParcelableExtra(Intent.EXTRA_INTENT)
            confirm?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            return
        }
        if (status == PackageInstaller.STATUS_SUCCESS) return
        AppUpdater.init(context)
        AppUpdater.installResult(status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
    }
}
