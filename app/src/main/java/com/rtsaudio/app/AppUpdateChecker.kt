package com.rtsaudio.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * In-app updates for RTS AUDIO, straight from the project's GitHub Releases.
 *
 * On launch the app asks the RTS-AUDIO repository for its latest release and
 * compares the tag against this build. When a newer release exists the update
 * sheet offers to download the matching APK into the app cache and hand it to
 * the system package installer, without leaving the app.
 */
object AppUpdateChecker {

    private const val REPO = "hanzeroe-lang/RTS-AUDIO"
    private const val LATEST_URL = "https://api.github.com/repos/$REPO/releases/latest"
    private const val CACHE_SUBDIR = "updates"
    private const val PARTIAL_SUFFIX = ".part"
    private const val MAX_RETRIES = 4
    private const val RETRY_BASE_DELAY_MS = 1_000L

    data class UpdateInfo(
        val version: String,
        val releaseUrl: String,
        val apkUrl: String?,
        val apkSize: Long?,
        val notes: String?,
    )

    sealed interface DownloadState {
        data object Idle : DownloadState
        data class Downloading(val fraction: Float) : DownloadState
        data class Ready(val file: File) : DownloadState
        data class Failed(val message: String) : DownloadState
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null

    private val _available = MutableStateFlow<UpdateInfo?>(null)
    val available = _available.asStateFlow()

    private val _download = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val download = _download.asStateFlow()

    private val _checked = MutableStateFlow(false)
    val checked = _checked.asStateFlow()

    private val _checking = MutableStateFlow(false)
    val checking = _checking.asStateFlow()

    suspend fun check() = withContext(Dispatchers.IO) {
        if (_checking.value) return@withContext
        _checking.value = true
        try {
            runCatching {
                val release = getJson(LATEST_URL)
                val tag = release.optString("tag_name").removePrefix("v").trim()
                if (tag.isEmpty()) return@runCatching
                if (!isNewer(tag, BuildConfig.VERSION_NAME)) return@runCatching
                val url = release.optString("html_url")
                val apk = selectUpdateApk(release)
                _available.value = UpdateInfo(
                    version = tag,
                    releaseUrl = url,
                    apkUrl = apk?.first,
                    apkSize = apk?.second,
                    notes = release.optString("body").takeIf { it.isNotBlank() },
                )
            }
        } finally {
            _checking.value = false
            _checked.value = true
        }
    }

    /** Clears a stale downloaded APK unless one is ready to install right now. */
    suspend fun clearCache(context: Context) = withContext(Dispatchers.IO) {
        if (downloadJob?.isActive == true || _download.value is DownloadState.Ready) return@withContext
        File(context.cacheDir, CACHE_SUBDIR).listFiles()?.forEach {
            if (!it.name.endsWith(PARTIAL_SUFFIX)) it.delete()
        }
    }

    private fun getJson(url: String): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 12_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "RTS-AUDIO/${BuildConfig.VERSION_NAME}")
        }
        try {
            if (connection.responseCode !in 200..299) throw IOException("HTTP ${connection.responseCode}")
            return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Picks the best APK asset: this device's ABI split, then the universal
     * build, then any RTS-AUDIO APK in the release. Returns url + size[0].
     */
    private fun selectUpdateApk(release: JSONObject): Pair<String, Long?>? {
        val assets = release.optJSONArray("assets") ?: return null
        data class Asset(val name: String, val url: String, val size: Long?)
        val apks = mutableListOf<Asset>()
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            val url = asset.optString("browser_download_url")
            val state = asset.optString("state", "uploaded")
            val ours = (name.startsWith("RTS-AUDIO-", ignoreCase = true) ||
                name.startsWith("RTSAUDIO-", ignoreCase = true) ||
                name.startsWith("rts-audio-", ignoreCase = true)) &&
                name.endsWith(".apk", ignoreCase = true) &&
                state == "uploaded" &&
                url.isNotBlank()
            if (ours) apks.add(Asset(name, url, asset.optLong("size", -1L).takeIf { it > 0 }))
        }
        if (apks.isEmpty()) return null
        for (abi in Build.SUPPORTED_ABIS) {
            apks.firstOrNull {
                val n = it.name.lowercase()
                n.contains(abi.lowercase())
            }?.let { return it.url to it.size }
        }
        apks.firstOrNull { it.name.contains("universal", ignoreCase = true) }?.let {
            return it.url to it.size
        }
        return apks.first().url to apks.first().size
    }

    fun startDownload(context: Context) {
        if (downloadJob?.isActive == true) return
        val appContext = context.applicationContext
        val previous = downloadJob
        downloadJob = scope.launch {
            previous?.join()
            downloadApk(appContext)
        }
    }

    private suspend fun downloadApk(context: Context): Unit = withContext(Dispatchers.IO) {
        val info = _available.value ?: return@withContext
        val url = info.apkUrl ?: return@withContext
        _download.value = DownloadState.Downloading(0f)
        val dir = File(context.cacheDir, CACHE_SUBDIR).apply { mkdirs() }
        val target = File(dir, "RTS-AUDIO-v${info.version}.apk")
        val partial = File(dir, target.name + PARTIAL_SUFFIX)
        dir.listFiles()?.forEach { if (it != partial) it.delete() }

        var attempt = 0
        while (true) {
            try {
                downloadTo(url, partial)
                if (info.apkSize != null && partial.length() != info.apkSize) {
                    partial.delete()
                    throw IOException("Downloaded APK size does not match the release")
                }
                if (!partial.renameTo(target)) throw IOException("Couldn't save the downloaded update")
                _download.value = DownloadState.Ready(target)
                return@withContext
            } catch (e: CancellationException) {
                _download.value = DownloadState.Idle
                throw e
            } catch (e: Exception) {
                if (++attempt > MAX_RETRIES) {
                    _download.value = DownloadState.Failed(e.message ?: "Download failed")
                    return@withContext
                }
                delay(RETRY_BASE_DELAY_MS shl (attempt - 1))
            }
        }
    }

    private fun downloadTo(url: String, partial: File) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            requestMethod = "GET"
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "RTS-AUDIO/${BuildConfig.VERSION_NAME}")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("Download failed: HTTP $code")
            val total = connection.contentLengthLong.takeIf { it > 0L }
            var written = 0L
            connection.inputStream.use { input ->
                FileOutputStream(partial, false).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        written += read
                        total?.let {
                            _download.value =
                                DownloadState.Downloading((written.toFloat() / it).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            if (total != null && written != total) throw IOException("Connection closed early")
        } finally {
            connection.disconnect()
        }
    }

    fun resetDownload() {
        _download.value = DownloadState.Idle
    }

    fun dismiss() {
        _available.value = null
        _download.value = DownloadState.Idle
    }

    /** Hands a verified update APK to the system package installer. */
    fun installApk(context: Context, file: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val opened = runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                        .setData(Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.isSuccess
            if (opened) return
        }
        val archive = runCatching {
            context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
        }.getOrNull()
        if (archive?.packageName != context.packageName) {
            file.delete()
            _download.value = DownloadState.Failed("Downloaded APK is not ${context.packageName}")
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(
            Intent(Intent.ACTION_INSTALL_PACKAGE)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
                .putExtra(Intent.EXTRA_RETURN_RESULT, true)
                .addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_ACTIVITY_NEW_TASK,
                ),
        )
    }

    private data class ParsedVersion(val parts: List<Int>, val isPreRelease: Boolean)

    private fun parseVersion(raw: String): ParsedVersion {
        val dash = raw.indexOf('-')
        val base = if (dash >= 0) raw.substring(0, dash) else raw
        return ParsedVersion(base.split(".").map { it.toIntOrNull() ?: 0 }, dash >= 0)
    }

    internal fun isNewer(latest: String, current: String): Boolean {
        val l = parseVersion(latest)
        val c = parseVersion(current)
        for (i in 0 until maxOf(l.parts.size, c.parts.size)) {
            val a = l.parts.getOrElse(i) { 0 }
            val b = c.parts.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return c.isPreRelease && !l.isPreRelease
    }
}
