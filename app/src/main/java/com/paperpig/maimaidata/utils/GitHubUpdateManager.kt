package com.paperpig.maimaidata.utils

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.LayoutInflater
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.paperpig.maimaidata.BuildConfig
import com.paperpig.maimaidata.R
import com.paperpig.maimaidata.model.GitHubRelease
import com.paperpig.maimaidata.model.GitHubReleaseAsset
import com.paperpig.maimaidata.network.MaimaiDataRequests
import io.reactivex.disposables.Disposable
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object GitHubUpdateManager {

    private val downloadExecutor = Executors.newSingleThreadExecutor()

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    @Volatile
    private var activeCall: Call? = null

    private var activeCancelFlag: AtomicBoolean? = null

    fun checkUpdate(
        activity: Activity,
        manual: Boolean = false,
        onComplete: (() -> Unit)? = null
    ): Disposable {
        if (manual) {
            Toast.makeText(activity, R.string.checking_update, Toast.LENGTH_SHORT).show()
        }
        return MaimaiDataRequests.fetchLatestGitHubRelease().subscribe({ release ->
            onComplete?.invoke()
            if (activity.isFinishing || activity.isDestroyed) return@subscribe

            if (release.draft || release.tagName.isBlank()) {
                if (manual) {
                    Toast.makeText(
                        activity,
                        activity.getString(R.string.already_latest_version, BuildConfig.VERSION_NAME),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                return@subscribe
            }

            if (isNewerVersion(release.tagName, BuildConfig.VERSION_NAME)) {
                showUpdateDialog(activity, release)
            } else if (manual) {
                Toast.makeText(
                    activity,
                    activity.getString(R.string.already_latest_version, BuildConfig.VERSION_NAME),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }, { error ->
            error.printStackTrace()
            onComplete?.invoke()
            if (manual && !activity.isFinishing && !activity.isDestroyed) {
                Toast.makeText(activity, R.string.check_update_failed, Toast.LENGTH_SHORT).show()
            }
        })
    }

    /**
     * Compare semantic versions with optional suffixes like:
     * "v2.7.0_md3_20261211", "v2.7.0_md3_20261211_ver2.0", "v2.7.0-md3".
     */
    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remote = remoteTag.trim().removePrefix("v").removePrefix("V")
        val current = currentVersion.trim().removePrefix("v").removePrefix("V")
        if (remote.equals(current, ignoreCase = true)) return false

        val splitRegex = Regex("[-_]")
        val remoteSplit = remote.split(splitRegex, limit = 2)
        val currentSplit = current.split(splitRegex, limit = 2)

        val remoteCore = parseNumbers(remoteSplit[0])
        val currentCore = parseNumbers(currentSplit[0])
        val coreMaxLen = maxOf(remoteCore.size, currentCore.size)
        for (i in 0 until coreMaxLen) {
            val r = remoteCore.getOrElse(i) { 0 }
            val c = currentCore.getOrElse(i) { 0 }
            if (r != c) return r > c
        }

        val remoteSuffix = remoteSplit.getOrNull(1)
        val currentSuffix = currentSplit.getOrNull(1)
        if (remoteSuffix == null && currentSuffix == null) return false
        if (remoteSuffix != null && currentSuffix == null) return true
        if (remoteSuffix == null && currentSuffix != null) return false

        val remoteSuffixNums = parseNumbers(remoteSuffix!!)
        val currentSuffixNums = parseNumbers(currentSuffix!!)
        val suffixMaxLen = maxOf(remoteSuffixNums.size, currentSuffixNums.size)
        for (i in 0 until suffixMaxLen) {
            val r = remoteSuffixNums.getOrElse(i) { 0 }
            val c = currentSuffixNums.getOrElse(i) { 0 }
            if (r != c) return r > c
        }

        return remoteSuffix.compareTo(currentSuffix, ignoreCase = true) > 0
    }

    private fun parseNumbers(text: String): List<Int> {
        return Regex("\\d+").findAll(text).mapNotNull { it.value.toIntOrNull() }.toList()
    }

    private fun pickApkAsset(release: GitHubRelease): GitHubReleaseAsset? {
        val apkAssets = release.assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
        }
        return apkAssets.firstOrNull { it.name.contains("release", ignoreCase = true) }
            ?: apkAssets.firstOrNull()
    }

    private fun showUpdateDialog(activity: Activity, release: GitHubRelease) {
        val apkAsset = pickApkAsset(release)
        val releaseNotes = release.body?.trim().takeUnless { it.isNullOrEmpty() }
            ?: activity.getString(R.string.maimai_data_update_default_content)

        val messageBuilder = StringBuilder()
        if (!release.name.isNullOrBlank() && release.name != release.tagName) {
            messageBuilder.append(release.name).append("\n\n")
        }
        messageBuilder.append(releaseNotes)
        if (apkAsset != null && apkAsset.size > 0) {
            messageBuilder.append("\n\n")
            messageBuilder.append(
                activity.getString(R.string.update_apk_size, formatBytes(apkAsset.size))
            )
        }

        val builder = MaterialAlertDialogBuilder(activity)
            .setTitle(activity.getString(R.string.maimai_data_update_title, release.tagName))
            .setMessage(messageBuilder.toString())
            .setNegativeButton(R.string.update_later, null)

        if (apkAsset != null) {
            builder.setPositiveButton(R.string.update_install_now) { _, _ ->
                downloadAndInstallApk(activity, apkAsset, release.htmlUrl)
            }
            if (release.htmlUrl.isNotBlank()) {
                builder.setNeutralButton(R.string.update_open_in_browser) { _, _ ->
                    openInBrowser(activity, release.htmlUrl)
                }
            }
        } else if (release.htmlUrl.isNotBlank()) {
            builder.setPositiveButton(R.string.update_open_in_browser) { _, _ ->
                openInBrowser(activity, release.htmlUrl)
            }
        }

        builder.show()
    }

    private fun cancelActiveDownload() {
        activeCancelFlag?.set(true)
        activeCall?.cancel()
        activeCall = null
        activeCancelFlag = null
    }

    private fun downloadAndInstallApk(
        activity: Activity,
        asset: GitHubReleaseAsset,
        fallbackUrl: String
    ) {
        val baseDir = activity.externalCacheDir ?: activity.cacheDir
        val updateDir = File(baseDir, "updates").apply { if (!exists()) mkdirs() }
        // 清理旧安装包与临时文件
        updateDir.listFiles()?.forEach { oldFile ->
            if (oldFile.isFile && (oldFile.name.endsWith(".apk") || oldFile.name.endsWith(".part"))) {
                oldFile.delete()
            }
        }

        val safeName = asset.name
            .ifBlank { "MaimaiData-update.apk" }
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
        val targetFile = File(updateDir, safeName)
        val tempFile = File(updateDir, "$safeName.part")

        val dialogView = LayoutInflater.from(activity)
            .inflate(R.layout.dialog_update_download_md3, null)
        val progressBar = dialogView.findViewById<LinearProgressIndicator>(R.id.update_progress_bar)
        val progressText = dialogView.findViewById<TextView>(R.id.update_progress_text)

        cancelActiveDownload()
        val cancelFlag = AtomicBoolean(false)
        activeCancelFlag = cancelFlag

        val progressDialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.maimai_data_download_title)
            .setView(dialogView)
            .setCancelable(false)
            .setNegativeButton(R.string.common_cancel) { _, _ ->
                cancelActiveDownload()
            }
            .show()

        val request = Request.Builder()
            .url(asset.browserDownloadUrl)
            .header("User-Agent", "MaimaiData/${BuildConfig.VERSION_NAME}")
            .header("Accept", "application/octet-stream")
            .get()
            .build()

        val call = downloadClient.newCall(request)
        activeCall = call

        downloadExecutor.execute {
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IOException("响应内容为空")
                    val contentLength = body.contentLength()
                    val total = if (contentLength > 0) contentLength else asset.size

                    var downloaded = 0L
                    var lastUiUpdate = 0L
                    val buffer = ByteArray(32 * 1024)

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            while (true) {
                                if (cancelFlag.get()) {
                                    break
                                }
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read

                                val now = SystemClock.elapsedRealtime()
                                if (now - lastUiUpdate >= 80L || (total > 0 && downloaded >= total)) {
                                    lastUiUpdate = now
                                    val currentDownloaded = downloaded
                                    activity.runOnUiThread {
                                        if (!progressDialog.isShowing) return@runOnUiThread
                                        if (total > 0) {
                                            val percent = ((currentDownloaded * 100) / total)
                                                .toInt()
                                                .coerceIn(0, 100)
                                            progressBar.isIndeterminate = false
                                            progressBar.setProgressCompat(percent, true)
                                            progressText.text =
                                                "${formatBytes(currentDownloaded)} / ${formatBytes(total)} ($percent%)"
                                        } else {
                                            progressText.text = formatBytes(currentDownloaded)
                                        }
                                    }
                                }
                            }
                            output.flush()
                        }
                    }

                    if (cancelFlag.get()) {
                        tempFile.delete()
                        return@execute
                    }

                    if (contentLength > 0 && downloaded != contentLength) {
                        throw IOException("文件不完整 (${formatBytes(downloaded)} / ${formatBytes(contentLength)})")
                    }
                    if (!isValidApkFile(tempFile)) {
                        throw IOException("下载的文件不是有效的 APK 安装包")
                    }

                    if (targetFile.exists()) {
                        targetFile.delete()
                    }
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }
                }

                activeCall = null
                activeCancelFlag = null
                activity.runOnUiThread {
                    if (progressDialog.isShowing) progressDialog.dismiss()
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        installApk(activity, targetFile)
                    }
                }
            } catch (e: Exception) {
                tempFile.delete()
                if (cancelFlag.get()) {
                    return@execute
                }
                activeCall = null
                activeCancelFlag = null
                e.printStackTrace()
                val reason = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                activity.runOnUiThread {
                    if (progressDialog.isShowing) progressDialog.dismiss()
                    if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                    val errorDialog = MaterialAlertDialogBuilder(activity)
                        .setTitle(R.string.update_download_failed_title)
                        .setMessage(activity.getString(R.string.update_download_failed_message, reason))
                        .setPositiveButton(R.string.update_retry) { _, _ ->
                            downloadAndInstallApk(activity, asset, fallbackUrl)
                        }
                        .setNegativeButton(R.string.common_cancel, null)
                    if (fallbackUrl.isNotBlank()) {
                        errorDialog.setNeutralButton(R.string.update_open_in_browser) { _, _ ->
                            openInBrowser(activity, fallbackUrl)
                        }
                    }
                    errorDialog.show()
                }
            }
        }
    }

    private fun isValidApkFile(file: File): Boolean {
        if (!file.exists() || file.length() < 4) return false
        return try {
            file.inputStream().use { input ->
                val header = ByteArray(2)
                input.read(header) == 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun installApk(activity: Activity, apkFile: File) {
        if (!apkFile.exists()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !activity.packageManager.canRequestPackageInstalls()
        ) {
            MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.update_permission_title)
                .setMessage(R.string.update_permission_message)
                .setPositiveButton(R.string.update_go_settings) { _, _ ->
                    try {
                        val settingsIntent = Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${activity.packageName}")
                        )
                        activity.startActivity(settingsIntent)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    // 引导返回后可直接继续安装，无需重新下载
                    showContinueInstallDialog(activity, apkFile)
                }
                .setNeutralButton(R.string.update_continue_install) { _, _ ->
                    installApk(activity, apkFile)
                }
                .setNegativeButton(R.string.common_cancel, null)
                .show()
            return
        }

        try {
            val apkUri = FileProvider.getUriForFile(
                activity,
                "${activity.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(installIntent)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(
                activity,
                activity.getString(R.string.update_install_failed, e.localizedMessage ?: e.javaClass.simpleName),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun showContinueInstallDialog(activity: Activity, apkFile: File) {
        if (activity.isFinishing || activity.isDestroyed || !apkFile.exists()) return
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.update_permission_title)
            .setMessage(R.string.update_permission_message)
            .setPositiveButton(R.string.update_continue_install) { _, _ ->
                installApk(activity, apkFile)
            }
            .setNegativeButton(R.string.common_cancel, null)
            .show()
    }

    private fun openInBrowser(context: Context, url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
        }
    }

    private fun formatBytes(bytes: Long): String {
        return when {
            bytes >= 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
            bytes >= 1024 -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}
