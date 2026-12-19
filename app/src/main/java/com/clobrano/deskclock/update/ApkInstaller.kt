package com.clobrano.deskclock.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/** Hands a downloaded APK to Android's package installer. */
object ApkInstaller {

    fun updateFile(context: Context, version: String): File =
        File(context.cacheDir, "updates/deskclock-$version.apk")

    /** Deletes older downloaded updates. */
    fun cleanUp(context: Context, keep: File? = null) {
        File(context.cacheDir, "updates").listFiles()?.forEach { if (it != keep) it.delete() }
    }

    /** Whether the user still has to allow Deskclock to install apps (Android 8+). */
    fun needsInstallPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()

    fun installPermissionIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))

    /**
     * Saves a release APK to the phone's public Downloads folder with Android's download
     * manager: it shows a notification with progress, and the file stays there even if
     * Deskclock is uninstalled, so it can be installed from the notification or a file manager.
     */
    fun saveToDownloads(context: Context, release: ReleaseInfo): String {
        val url = requireNotNull(release.apkUrl) { "The release has no APK" }
        val name = "deskclock-${release.tag}.apk"
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("Deskclock ${release.version}")
            .setDescription(name)
            .setMimeType(APK_MIME)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
        context.getSystemService(DownloadManager::class.java).enqueue(request)
        return name
    }

    /** Android 8–9 need storage permission to write to Downloads; 10+ don't. */
    fun needsStoragePermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    const val APK_MIME = "application/vnd.android.package-archive"

    fun installIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
