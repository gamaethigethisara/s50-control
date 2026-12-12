package lk.thisara.s50control.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lk.thisara.s50control.BuildConfig
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks the GitHub "latest release" of the app's repository and installs a newer APK.
 * Releases are tagged "build-<N>", where N is the GitHub Actions run number and also the
 * app's versionCode.
 */
class Updater(private val context: Context) {

    data class Release(
        val build: Int,
        val name: String,
        val notes: String,
        val apkUrl: String,
        val sizeBytes: Long,
    )

    val currentBuild: Int get() = BuildConfig.VERSION_CODE
    val currentVersion: String get() = BuildConfig.VERSION_NAME

    /** Returns the latest release if it is newer than the installed build, otherwise null. */
    suspend fun checkForUpdate(): Release? = withContext(Dispatchers.IO) {
        val json = JSONObject(httpGet("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest"))
        val build = json.optString("tag_name").substringAfter("build-", "").toIntOrNull()
            ?: throw IOException("Unexpected release tag")
        val assets = json.optJSONArray("assets")
        var url = ""
        var size = 0L
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk")) {
                    url = a.optString("browser_download_url"); size = a.optLong("size"); break
                }
            }
        }
        if (url.isEmpty()) throw IOException("The latest release has no APK")
        if (!isTrusted(url)) throw IOException("Update link isn't from GitHub")
        if (build <= currentBuild) null
        else Release(build, json.optString("name", "Build $build"), json.optString("body").trim(), url, size)
    }

    /** Downloads the APK into the app cache, reporting progress from 0 to 1. */
    suspend fun download(release: Release, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "S50Control-${release.build}.apk")
        var conn = open(release.apkUrl)
        // GitHub redirects release downloads to its file storage host.
        var redirects = 0
        while (conn.responseCode in 300..399 && redirects < 5) {
            val next = conn.getHeaderField("Location") ?: break
            if (!isTrusted(next)) { conn.disconnect(); throw IOException("Update download was redirected to an untrusted address") }
            conn.disconnect(); conn = open(next); redirects++
        }
        if (conn.responseCode !in 200..299) throw IOException("Download failed (HTTP ${conn.responseCode})")
        val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
        try {
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        } finally { conn.disconnect() }
        out
    }

    /** True if Android lets this app open the package installer. */
    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Opens the system screen where the person allows installs from this app. */
    fun openInstallPermissionSettings() {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** Hands the downloaded APK to Android's installer, which asks the person to confirm. */
    fun install(apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** Only HTTPS links on GitHub's own hosts are followed for updates. */
    private fun isTrusted(url: String): Boolean {
        val u = runCatching { URL(url) }.getOrNull() ?: return false
        val host = u.host.lowercase()
        return u.protocol == "https" && (host == "github.com" || host == "api.github.com" ||
            host.endsWith(".githubusercontent.com"))
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream")
            setRequestProperty("User-Agent", "S50Control/${BuildConfig.VERSION_NAME}")
        }

    private fun httpGet(url: String): String {
        val conn = open(url)
        try {
            if (conn.responseCode !in 200..299) throw IOException("Update check failed (HTTP ${conn.responseCode})")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally { conn.disconnect() }
    }
}
