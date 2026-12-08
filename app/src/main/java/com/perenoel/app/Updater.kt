package com.perenoel.app

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Mise à jour automatique : regarde la dernière version publiée sur GitHub (Releases),
 * la télécharge si elle est plus récente et lance l'installation.
 */
object Updater {

    private val executor = Executors.newSingleThreadExecutor()

    @Volatile
    private var busy = false

    private class Release(val versionCode: Int, val name: String, val apkUrl: String)

    fun checkAndInstall(activity: Activity, manual: Boolean) {
        val repo = Prefs(activity).updateRepo.trim().removePrefix("https://github.com/").trim('/')
        if (repo.isEmpty() || !repo.contains('/')) {
            if (manual) toast(activity, activity.getString(R.string.update_no_repo))
            return
        }
        if (busy) return
        busy = true
        val app = activity.applicationContext
        executor.execute {
            try {
                val rel = fetchLatest(repo)
                when {
                    rel == null -> {
                        if (manual) ui(activity) { toast(activity, activity.getString(R.string.update_not_found)) }
                    }
                    rel.versionCode <= BuildConfig.VERSION_CODE -> {
                        if (manual) ui(activity) {
                            toast(activity, activity.getString(R.string.update_none, BuildConfig.VERSION_NAME))
                        }
                    }
                    !app.packageManager.canRequestPackageInstalls() -> {
                        ui(activity) { askInstallPermission(activity) }
                    }
                    else -> {
                        ui(activity) { toast(activity, activity.getString(R.string.update_downloading, rel.name)) }
                        val file = download(app, rel.apkUrl)
                        install(app, file)
                    }
                }
            } catch (e: Exception) {
                if (manual) ui(activity) {
                    toast(activity, activity.getString(R.string.update_error, e.message ?: e.javaClass.simpleName))
                }
            } finally {
                busy = false
            }
        }
    }

    private fun fetchLatest(repo: String): Release? {
        val conn = URL("https://api.github.com/repos/$repo/releases/latest").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10000
            conn.readTimeout = 15000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            if (conn.responseCode == 404) return null
            if (conn.responseCode !in 200..299) throw IOException("GitHub HTTP ${conn.responseCode}")
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = json.optString("tag_name")
            val code = Regex("(\\d+)$").find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: return null
            val assets = json.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk")) {
                    return Release(code, tag, a.optString("browser_download_url"))
                }
            }
            return null
        } finally {
            conn.disconnect()
        }
    }

    private fun download(context: Context, url: String): File {
        val file = File(context.cacheDir, "mise-a-jour.apk")
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15000
            conn.readTimeout = 60000
            conn.instanceFollowRedirects = true
            if (conn.responseCode !in 200..299) throw IOException("Téléchargement HTTP ${conn.responseCode}")
            conn.inputStream.use { input -> file.outputStream().use { input.copyTo(it) } }
        } finally {
            conn.disconnect()
        }
        return file
    }

    private fun install(context: Context, file: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            file.inputStream().use { input ->
                session.openWrite("perenoel.apk", 0, file.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val intent = Intent(context, InstallReceiver::class.java)
            var flags = PendingIntent.FLAG_UPDATE_CURRENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) flags = flags or PendingIntent.FLAG_MUTABLE
            val pending = PendingIntent.getBroadcast(context, sessionId, intent, flags)
            session.commit(pending.intentSender)
        }
        file.delete()
    }

    private fun askInstallPermission(activity: Activity) {
        AlertDialog.Builder(activity)
            .setTitle(R.string.update_title)
            .setMessage(R.string.update_permission)
            .setPositiveButton(R.string.open_settings) { _, _ ->
                activity.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + activity.packageName)
                    )
                )
            }
            .setNegativeButton(R.string.later, null)
            .show()
    }

    private fun ui(activity: Activity, block: () -> Unit) {
        activity.runOnUiThread {
            if (!activity.isFinishing && !activity.isDestroyed) block()
        }
    }

    private fun toast(context: Context, msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
    }
}
