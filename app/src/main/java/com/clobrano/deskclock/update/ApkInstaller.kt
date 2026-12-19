package com.clobrano.deskclock.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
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

    fun installIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
