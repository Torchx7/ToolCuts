package com.example.core

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.BuildConfig
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.install.InstallException
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallErrorCode
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

enum class UpdateSourceType(val label: String) {
    GOOGLE_PLAY("Automatic (In-App)"),
    GITHUB_REPO("GitHub Releases"),
    CUSTOM_JSON("Custom JSON Feed")
}

sealed class UpdateCheckState {
    data object Idle : UpdateCheckState()
    data object Checking : UpdateCheckState()
    data class UpToDate(val info: AppReleaseInfo) : UpdateCheckState()
    data class UpdateAvailable(val info: AppReleaseInfo) : UpdateCheckState()
    data class PlayUpdateAvailable(
        val appUpdateInfo: AppUpdateInfo,
        val availableVersionCode: Int,
        val isFlexibleAllowed: Boolean,
        val isImmediateAllowed: Boolean
    ) : UpdateCheckState()
    data class PlayDownloading(val bytesDownloaded: Long, val totalBytes: Long) : UpdateCheckState()
    data object PlayDownloadedReadyToInstall : UpdateCheckState()
    data class LocalSideloadedBuild(
        val versionName: String,
        val versionCode: Int,
        val installerLabel: String,
        val detail: String
    ) : UpdateCheckState()
    data class Error(val message: String) : UpdateCheckState()
}

data class AppReleaseInfo(
    val currentVersionName: String,
    val currentVersionCode: Int,
    val latestVersionName: String,
    val latestVersionCode: Int?,
    val releaseTitle: String,
    val releaseNotes: String,
    val publishedAt: String?,
    val releasePageUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long?,
    val sha256Hint: String?
)

object AppUpdateManager {

    fun getPlayStoreWebUrl(): String =
        "https://play.google.com/store/apps/details?id=${BuildConfig.APPLICATION_ID}"

    fun getPlayStoreMarketUrl(): String =
        "market://details?id=${BuildConfig.APPLICATION_ID}"

    fun detectInstallerLabel(context: Context): String {
        val installerPkg = runCatching {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(context.packageName)
            }
        }.getOrNull()

        return when (installerPkg) {
            "com.android.vending" -> "Google Play Store"
            "com.google.android.packageinstaller", "com.android.packageinstaller" -> "Android APK Installer"
            null, "" -> "Direct / Sideloaded APK"
            else -> installerPkg
        }
    }

    fun normalizeGitHubRepo(raw: String): String? {
        val trimmed = raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .removeSuffix(".git")
            .trim('/')
        val parts = trimmed.split("/").filter { it.isNotBlank() }
        return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else null
    }

    suspend fun checkForUpdates(
        context: Context,
        sourceType: UpdateSourceType,
        sourceInput: String
    ): UpdateCheckState {
        return when (sourceType) {
            UpdateSourceType.GOOGLE_PLAY -> checkGooglePlayUpdates(context)
            UpdateSourceType.GITHUB_REPO, UpdateSourceType.CUSTOM_JSON ->
                checkRemoteManifestUpdates(sourceType, sourceInput)
        }
    }

    private suspend fun checkGooglePlayUpdates(context: Context): UpdateCheckState = withContext(Dispatchers.Main) {
        val currentName = BuildConfig.VERSION_NAME
        val currentCode = BuildConfig.VERSION_CODE
        val installerLabel = detectInstallerLabel(context)

        try {
            val playManager = AppUpdateManagerFactory.create(context.applicationContext)
            val info = playManager.appUpdateInfo.await()

            if (info.installStatus() == InstallStatus.DOWNLOADED) {
                return@withContext UpdateCheckState.PlayDownloadedReadyToInstall
            }

            return@withContext when (info.updateAvailability()) {
                UpdateAvailability.UPDATE_AVAILABLE,
                UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS -> {
                    UpdateCheckState.PlayUpdateAvailable(
                        appUpdateInfo = info,
                        availableVersionCode = info.availableVersionCode(),
                        isFlexibleAllowed = info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE),
                        isImmediateAllowed = info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
                    )
                }

                else -> {
                    UpdateCheckState.UpToDate(
                        AppReleaseInfo(
                            currentVersionName = currentName,
                            currentVersionCode = currentCode,
                            latestVersionName = currentName,
                            latestVersionCode = currentCode,
                            releaseTitle = "ToolCuts Raft v$currentName",
                            releaseNotes = "Verified via $installerLabel.",
                            publishedAt = null,
                            releasePageUrl = getPlayStoreWebUrl(),
                            apkDownloadUrl = null,
                            apkFileName = null,
                            apkSizeBytes = null,
                            sha256Hint = null
                        )
                    )
                }
            }
        } catch (e: Exception) {
            val code = (e as? InstallException)?.errorCode
            val isSideloadOrUnavailable = code == InstallErrorCode.ERROR_APP_NOT_OWNED ||
                code == InstallErrorCode.ERROR_API_NOT_AVAILABLE ||
                code == InstallErrorCode.ERROR_PLAY_STORE_NOT_FOUND ||
                code == InstallErrorCode.ERROR_INTERNAL_ERROR ||
                e.message?.contains("ERROR_APP_NOT_OWNED", ignoreCase = true) == true ||
                e.message?.contains("ERROR_API_NOT_AVAILABLE", ignoreCase = true) == true

            if (isSideloadOrUnavailable) {
                UpdateCheckState.LocalSideloadedBuild(
                    versionName = currentName,
                    versionCode = currentCode,
                    installerLabel = installerLabel,
                    detail = "Running local APK v$currentName (Build $currentCode) via $installerLabel. Automatic in-app updates activate automatically for Google Play installs, or you can check Play Store or attach an optional release feed below."
                )
            } else {
                UpdateCheckState.Error(
                    e.localizedMessage ?: "Unable to query Play In-App Updates right now."
                )
            }
        }
    }

    private suspend fun checkRemoteManifestUpdates(
        sourceType: UpdateSourceType,
        sourceInput: String
    ): UpdateCheckState = withContext(Dispatchers.IO) {
        val currentName = BuildConfig.VERSION_NAME
        val currentCode = BuildConfig.VERSION_CODE

        if (sourceInput.isBlank()) {
            return@withContext UpdateCheckState.Error(
                when (sourceType) {
                    UpdateSourceType.GITHUB_REPO -> "Enter a GitHub repository (owner/repo) or switch to Automatic (In-App)."
                    UpdateSourceType.CUSTOM_JSON -> "Enter an HTTPS JSON update feed URL or switch to Automatic (In-App)."
                    UpdateSourceType.GOOGLE_PLAY -> ""
                }
            )
        }

        try {
            val release = when (sourceType) {
                UpdateSourceType.GITHUB_REPO -> fetchLatestFromGitHub(sourceInput, currentName, currentCode)
                UpdateSourceType.CUSTOM_JSON -> fetchFromCustomJson(sourceInput, currentName, currentCode)
                UpdateSourceType.GOOGLE_PLAY -> error("Handled by Play Core")
            }

            val isNewer = isRemoteNewer(
                currentVersionName = currentName,
                currentVersionCode = currentCode,
                remoteVersionName = release.latestVersionName,
                remoteVersionCode = release.latestVersionCode
            )

            if (isNewer) {
                UpdateCheckState.UpdateAvailable(release)
            } else {
                UpdateCheckState.UpToDate(release)
            }
        } catch (e: Exception) {
            UpdateCheckState.Error(
                e.localizedMessage ?: "Unable to check for updates. Verify your network connection and source."
            )
        }
    }

    private fun fetchLatestFromGitHub(
        rawRepo: String,
        currentName: String,
        currentCode: Int
    ): AppReleaseInfo {
        val slug = normalizeGitHubRepo(rawRepo)
            ?: throw IllegalArgumentException("Use owner/repo format, e.g. octocat/ToolCuts-Raft")

        val latestUrl = "https://api.github.com/repos/$slug/releases/latest"
        val jsonText = httpGet(latestUrl, accept = "application/vnd.github+json")
        val obj = JSONObject(jsonText)

        val tag = obj.optString("tag_name").ifBlank { obj.optString("name", "0.0") }
        val cleanVersion = tag.trim().removePrefix("v").removePrefix("V")
        val title = obj.optString("name").ifBlank { "Release $tag" }
        val notes = obj.optString("body").ifBlank { "No release notes provided." }
        val published = obj.optString("published_at").takeIf { it.isNotBlank() }?.substringBefore("T")
        val htmlUrl = obj.optString("html_url").ifBlank { "https://github.com/$slug/releases" }

        val assets: JSONArray? = obj.optJSONArray("assets")
        var apkUrl: String? = null
        var apkName: String? = null
        var apkSize: Long? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkName = name
                    apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                    apkSize = asset.optLong("size").takeIf { it > 0L }
                    break
                }
            }
        }

        return AppReleaseInfo(
            currentVersionName = currentName,
            currentVersionCode = currentCode,
            latestVersionName = cleanVersion,
            latestVersionCode = null,
            releaseTitle = title,
            releaseNotes = notes,
            publishedAt = published,
            releasePageUrl = htmlUrl,
            apkDownloadUrl = apkUrl,
            apkFileName = apkName,
            apkSizeBytes = apkSize,
            sha256Hint = extractSha256(notes)
        )
    }

    private fun fetchFromCustomJson(
        rawUrl: String,
        currentName: String,
        currentCode: Int
    ): AppReleaseInfo {
        val url = rawUrl.trim().let {
            if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
        }
        val obj = JSONObject(httpGet(url, accept = "application/json"))
        val latestName = obj.optString("versionName")
            .ifBlank { obj.optString("version", "0.0") }
            .trim()
            .removePrefix("v")
            .removePrefix("V")
        val latestCode = if (obj.has("versionCode") && !obj.isNull("versionCode")) {
            obj.optInt("versionCode").takeIf { it > 0 }
        } else null
        val downloadUrl = obj.optString("apkDownloadUrl")
            .ifBlank { obj.optString("downloadUrl") }
            .ifBlank { obj.optString("url") }
            .takeIf { it.isNotBlank() }
        val pageUrl = obj.optString("releasePageUrl")
            .ifBlank { downloadUrl ?: url }

        return AppReleaseInfo(
            currentVersionName = currentName,
            currentVersionCode = currentCode,
            latestVersionName = latestName,
            latestVersionCode = latestCode,
            releaseTitle = obj.optString("title").ifBlank { "ToolCuts Raft v$latestName" },
            releaseNotes = obj.optString("releaseNotes").ifBlank { "Update manifest fetched." },
            publishedAt = obj.optString("publishedAt").takeIf { it.isNotBlank() },
            releasePageUrl = pageUrl,
            apkDownloadUrl = downloadUrl,
            apkFileName = obj.optString("apkFileName").takeIf { it.isNotBlank() },
            apkSizeBytes = obj.optLong("apkSizeBytes").takeIf { it > 0L },
            sha256Hint = obj.optString("sha256").takeIf { it.isNotBlank() }
        )
    }

    private fun httpGet(urlString: String, accept: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6000
            readTimeout = 6000
            setRequestProperty("Accept", accept)
            setRequestProperty("User-Agent", "ToolCutsRaft/${BuildConfig.VERSION_NAME}")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code == 404) {
                throw IllegalStateException("No published release found at that source (HTTP 404). Push a tag or publish an APK release first.")
            }
            if (code !in 200..299) {
                throw IllegalStateException("Update server returned HTTP $code")
            }
            body
        } finally {
            conn.disconnect()
        }
    }

    fun isRemoteNewer(
        currentVersionName: String,
        currentVersionCode: Int,
        remoteVersionName: String,
        remoteVersionCode: Int?
    ): Boolean {
        if (remoteVersionCode != null) {
            if (remoteVersionCode > currentVersionCode) return true
            if (remoteVersionCode < currentVersionCode) return false
        }
        val curParts = parseVersionParts(currentVersionName)
        val remParts = parseVersionParts(remoteVersionName)
        val maxLen = maxOf(curParts.size, remParts.size)
        for (i in 0 until maxLen) {
            val c = curParts.getOrElse(i) { 0 }
            val r = remParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    private fun parseVersionParts(version: String): List<Int> {
        return version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
            .split(".")
            .mapNotNull { part -> part.filter { it.isDigit() }.toIntOrNull() }
    }

    private fun extractSha256(text: String): String? {
        return Regex("\\b[a-fA-F0-9]{64}\\b").find(text)?.value
    }
}
