package com.paperpig.maimaidata.utils

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.LayoutInflater
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import com.liulishuo.okdownload.core.listener.DownloadListener3
import com.paperpig.maimaidata.BuildConfig
import com.paperpig.maimaidata.R
import com.paperpig.maimaidata.model.GitHubRelease
import com.paperpig.maimaidata.model.GitHubReleaseAsset
import com.paperpig.maimaidata.network.MaimaiDataRequests
import io.reactivex.disposables.Disposable
import java.io.File
import java.util.Locale

object GitHubUpdateManager {

    private var activeDownloadTask: DownloadTask? = null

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

    private fun downloadAndInstallApk(
        activity: Activity,
        asset: GitHubReleaseAsset,
        fallbackUrl: String
    ) {
        val baseDir = activity.externalCacheDir ?: activity.cacheDir
        val updateDir = File(baseDir, "updates").apply { if (!exists()) mkdirs() }
        val fileName = asset.name.ifBlank { "MaimaiData-update.apk" }
        val targetFile = File(updateDir, fileName)
        if (targetFile.exists()) {
            targetFile.delete()
        }

        val dialogView = LayoutInflater.from(activity)
            .inflate(R.layout.dialog_update_download_md3, null)
        val progressBar = dialogView.findViewById<LinearProgressIndicator>(R.id.update_progress_bar)
        val progressText = dialogView.findViewById<TextView>(R.id.update_progress_text)

        val progressDialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.maimai_data_download_title)
            .setView(dialogView)
            .setCancelable(false)
            .setNegativeButton(R.string.common_cancel) { _, _ ->
                activeDownloadTask?.cancel()
            }
            .show()

        activeDownloadTask?.cancel()
        val task = DownloadTask.Builder(asset.browserDownloadUrl, updateDir.path, fileName)
            .setMinIntervalMillisCallbackProcess(80)
            .setPassIfAlreadyCompleted(false)
            .build()
        activeDownloadTask = task

        task.enqueue(object : DownloadListener3() {
            override fun started(task: DownloadTask) {}

            override fun connected(
                task: DownloadTask,
                blockCount: Int,
                currentOffset: Long,
                totalLength: Long
            ) {
                activity.runOnUiThread {
                    if (totalLength > 0) {
                        progressBar.isIndeterminate = false
                    }
                }
            }

            override fun progress(task: DownloadTask, currentOffset: Long, totalLength: Long) {
                val total = if (totalLength > 0) totalLength else asset.size
                activity.runOnUiThread {
                    if (total > 0) {
                        val percent = ((currentOffset * 100) / total).toInt().coerceIn(0, 100)
                        progressBar.isIndeterminate = false
                        progressBar.setProgressCompat(percent, true)
                        progressText.text =
                            "${formatBytes(currentOffset)} / ${formatBytes(total)} ($percent%)"
                    } else {
                        progressText.text = formatBytes(currentOffset)
                    }
                }
            }

            override fun completed(task: DownloadTask) {
                activeDownloadTask = null
                activity.runOnUiThread {
                    if (progressDialog.isShowing) progressDialog.dismiss()
                    installApk(activity, targetFile)
                }
            }

            override fun canceled(task: DownloadTask) {
                activeDownloadTask = null
                activity.runOnUiThread {
                    if (progressDialog.isShowing) progressDialog.dismiss()
                }
            }

            override fun error(task: DownloadTask, e: Exception) {
                activeDownloadTask = null
                e.printStackTrace()
                activity.runOnUiThread {
                    if (progressDialog.isShowing) progressDialog.dismiss()
                    Toast.makeText(
                        activity,
                        R.string.maimai_data_download_error,
                        Toast.LENGTH_SHORT
                    ).show()
                    if (fallbackUrl.isNotBlank()) {
                        openInBrowser(activity, fallbackUrl)
                    }
                }
            }

            override fun retry(task: DownloadTask, cause: ResumeFailedCause) {}
            override fun warn(task: DownloadTask) {}
        })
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
                    val settingsIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${activity.packageName}")
                    )
                    activity.startActivity(settingsIntent)
                }
                .setNegativeButton(R.string.common_cancel, null)
                .show()
            return
        }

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
