package com.baptiste.monedt

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Mise à jour depuis les « Releases » GitHub du dépôt : l'app compare son numéro de version à celui de la dernière
 * release, télécharge l'APK puis ouvre l'installateur Android (un dernier appui sur « Installer » reste nécessaire).
 */
object Updater {
    private const val REPO = "BaptisteTrix/monEDTplus"

    data class Release(val code: Int, val name: String, val notes: String, val apkUrl: String, val size: Long)

    val currentCode: Int get() = BuildConfig.VERSION_CODE
    val currentName: String get() = BuildConfig.VERSION_NAME

    /** Dernière release publiée, ou null si aucune. */
    suspend fun latest(): Release? = withContext(Dispatchers.IO) {
        val c = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "MonEDTplus")
        c.connectTimeout = 15000
        c.readTimeout = 20000
        try {
            if (c.responseCode == 404) return@withContext null
            if (c.responseCode !in 200..299) throw IllegalStateException("GitHub a répondu ${c.responseCode}")
            val j = JSONObject(c.inputStream.bufferedReader().readText())
            val tag = j.getString("tag_name")
            val code = tag.filter { it.isDigit() }.toIntOrNull() ?: return@withContext null
            val assets = j.getJSONArray("assets")
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) {
                    return@withContext Release(code, j.optString("name", tag), j.optString("body", ""), a.getString("browser_download_url"), a.optLong("size"))
                }
            }
            null
        } finally {
            c.disconnect()
        }
    }

    /** Télécharge l'APK dans le cache de l'app ; onProgress reçoit une valeur entre 0 et 1. */
    suspend fun download(ctx: Context, r: Release, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "MonEDT-plus.apk")
        val c = URL(r.apkUrl).openConnection() as HttpURLConnection // suit les redirections GitHub vers le CDN
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "MonEDTplus")
        c.connectTimeout = 15000
        c.readTimeout = 30000
        try {
            if (c.responseCode !in 200..299) throw IllegalStateException("Téléchargement impossible (${c.responseCode})")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: r.size
            c.inputStream.use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        o.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        out
    }

    /** Ouvre l'installateur ; renvoie false si l'utilisateur doit d'abord autoriser l'installation depuis MonEDT+. */
    fun install(ctx: Context, apk: File): Boolean {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return false
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apk)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        return true
    }
}

