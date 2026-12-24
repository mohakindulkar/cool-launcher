package dev.coollauncher.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import dev.coollauncher.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class Release(val version: String, val notes: String, val apkUrl: String, val sizeBytes: Long)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data object Installing : UpdateState
    data class NeedsPermission(val release: Release) : UpdateState
    data class Failed(val message: String, val release: Release? = null) : UpdateState
}

/**
 * Updates the launcher straight from its GitHub repository, like Encore: `dist/version.json`
 * says what's newest and `dist/CoolLauncher.apk` is the build. Pushing a new APK and manifest
 * is the whole release process. GitHub Releases are still read as a fallback.
 */
object Updater {
    private const val REPO = "mohakindulkar/cool-launcher"
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    val currentVersion: String get() = BuildConfig.VERSION_NAME

    private const val CONTENTS = "https://api.github.com/repos/$REPO/contents"
    /**
     * raw.githubusercontent.com serves repo files from GitHub's CDN and doesn't count against the
     * API's 60-requests-an-hour limit, which phones behind a carrier's shared IP hit easily.
     */
    private const val RAW = "https://raw.githubusercontent.com/$REPO/claude/ecstatic-keller-eerrwb"
    private var lastCheck = 0L

    /** [quiet]: a background check (at most every few hours) that never shows "Checking…" or errors. */
    suspend fun check(quiet: Boolean = false) {
        if (quiet && System.currentTimeMillis() - lastCheck < 3 * 3600_000L) return
        val now = _state.value
        if (now is UpdateState.Downloading || now is UpdateState.Installing) return
        lastCheck = System.currentTimeMillis()
        if (!quiet) _state.value = UpdateState.Checking
        val result = withContext(Dispatchers.IO) {
            try {
                checkRepo() ?: checkReleases()
            } catch (_: IOException) {
                UpdateState.Failed("Couldn't reach GitHub. Check your connection and try again.")
            }
        }
        if (!quiet || result is UpdateState.Available) _state.value = result
    }

    /** dist/version.json in the repo; null if the repo has none. */
    private fun checkRepo(): UpdateState? {
        // CDN first; the API only if the CDN can't be reached or doesn't have the file.
        val raw = try {
            open("$RAW/dist/version.json?t=${System.currentTimeMillis() / 60_000}").takeIf { it.responseCode == 200 }
        } catch (_: IOException) { null }
        val conn = raw ?: open("$CONTENTS/dist/version.json")
        val apkUrl = if (raw != null) "$RAW/dist/CoolLauncher.apk" else "$CONTENTS/dist/CoolLauncher.apk"
        return when (conn.responseCode) {
            200 -> {
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val code = json.optLong("versionCode")
                val name = json.optString("versionName")
                val changes = json.optJSONArray("changes")?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty().filter { it.isNotBlank() }
                val notes = buildString {
                    append(json.optString("notes").trim())
                    changes.forEach { append("\n• ").append(it) }
                }.trim()
                if (code > BuildConfig.VERSION_CODE) UpdateState.Available(Release(name, notes, apkUrl, json.optLong("sizeBytes")))
                else UpdateState.UpToDate
            }
            404 -> null
            403, 429 -> UpdateState.Failed("GitHub is limiting update checks right now. Try again in an hour.")
            else -> UpdateState.Failed("GitHub answered with error ${conn.responseCode}. Try again later.")
        }
    }

    private fun checkReleases(): UpdateState {
        run {
                val conn = open("https://api.github.com/repos/$REPO/releases/latest")
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                return when (conn.responseCode) {
                    200 -> {
                        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                        val version = json.optString("tag_name").removePrefix("v")
                        val assets = json.optJSONArray("assets")
                        var url: String? = null
                        var size = 0L
                        for (i in 0 until (assets?.length() ?: 0)) {
                            val a = assets!!.getJSONObject(i)
                            if (a.optString("name").endsWith(".apk")) {
                                url = a.optString("browser_download_url"); size = a.optLong("size"); break
                            }
                        }
                        when {
                            url == null -> UpdateState.Failed("The latest release has no APK attached yet.")
                            isNewer(version, currentVersion) ->
                                UpdateState.Available(Release(version, json.optString("body").trim(), url, size))
                            else -> UpdateState.UpToDate
                        }
                    }
                    404 -> UpdateState.Failed("No update is published yet.")
                    403, 429 -> UpdateState.Failed("GitHub is limiting update checks right now. Try again in an hour.")
                    else -> UpdateState.Failed("GitHub answered with error ${conn.responseCode}. Try again later.")
                }
        }
    }

    suspend fun downloadAndInstall(context: Context, release: Release) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            _state.value = UpdateState.NeedsPermission(release)
            return
        }
        _state.value = UpdateState.Downloading(release, 0f)
        val file = try {
            download(context, release)
        } catch (_: IOException) {
            _state.value = UpdateState.Failed("The download stopped. Check your connection and try again.", release)
            return
        }
        _state.value = UpdateState.Installing
        try {
            withContext(Dispatchers.IO) { install(context, file) }
        } catch (e: Exception) {
            _state.value = UpdateState.Failed("Android refused the update: ${e.message ?: "unknown reason"}.", release)
        }
    }

    fun openInstallPermission(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    internal fun reportInstallFailure(message: String) {
        _state.value = UpdateState.Failed(message)
    }

    internal fun reportInstallCancelled() {
        _state.value = UpdateState.Idle
    }

    private suspend fun download(context: Context, release: Release): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "cool-launcher-${release.version}.apk")
        var conn = open(release.apkUrl)
        if (conn.responseCode != 200 && release.apkUrl.startsWith(RAW)) {
            conn = open(release.apkUrl.replace(RAW, CONTENTS))
        }
        if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
        val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
        conn.inputStream.use { input ->
            out.outputStream().use { output ->
                val buf = ByteArray(64 * 1024)
                var done = 0L
                var lastReport = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    done += n
                    if (total > 0 && done - lastReport > 64 * 1024) {
                        lastReport = done
                        _state.value = UpdateState.Downloading(release, (done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        }
        out
    }

    private fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val callback = PendingIntent.getBroadcast(
                context, id,
                Intent(context, InstallResultReceiver::class.java),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            session.commit(callback.intentSender)
        }
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "CoolLauncher-Updater")
            // The contents API returns the file itself (not JSON metadata) with this.
            if ("/contents/" in url) setRequestProperty("Accept", "application/vnd.github.raw")
        }

    /** "0.10.0" > "0.9.3". Non-numeric parts count as 0. */
    fun isNewer(candidate: String, current: String): Boolean {
        val a = candidate.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val b = current.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
