package io.quickpitch.android

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import androidx.core.content.FileProvider
import io.quickpitch.app.Release
import io.quickpitch.app.Updater
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** The replacement can't read the signature of a file on every version of Android. */
@Suppress("DEPRECATION")
private const val SIGNATURES = PackageManager.GET_SIGNATURES

fun updater(context: Context): Updater? = ApkUpdater(context)

/** Fetches the APK from GitHub and opens it in the phone's own installer, which asks before it replaces anything. */
private class ApkUpdater(private val context: Context) : Updater {
    private val apk = File(context.cacheDir, "updates/quick-pitch.apk")

    init {
        // Left over from the update that brought this version in.
        apk.delete()
    }

    override val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    override val beta = context.packageName.endsWith(".beta")
    override val file = if (beta) "quick-pitch-beta.apk" else "quick-pitch.apk"

    /** Without the release key, every build gets a different one, and Android won't put one over another. */
    override val installs by lazy {
        val certificates = CertificateFactory.getInstance("X.509")
        signers(context.packageManager.getPackageInfo(context.packageName, SIGNATURES)).none {
            "Android Debug" in (certificates.generateCertificate(it.toByteArray().inputStream()) as X509Certificate).subjectX500Principal.name
        }
    }

    override suspend fun download(release: Release, onProgress: (Float) -> Unit): String? = withContext(Dispatchers.IO) {
        val problem = try {
            fetch(release) { done -> withContext(Dispatchers.Main) { onProgress(done) } }
        } catch (_: IOException) {
            if (context.cacheDir.usableSpace < release.bytes) "There isn't enough free space on this phone." else "The download stopped. Check your connection."
        }
        if (problem != null) apk.delete()
        problem
    }

    private suspend fun fetch(release: Release, onProgress: suspend (Float) -> Unit): String? = withContext(Dispatchers.IO) {
        apk.parentFile?.mkdirs()
        val digest = MessageDigest.getInstance("SHA-256")
        val connection = URL(release.url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            if (connection.responseCode != 200) throw IOException("GitHub answered ${connection.responseCode}")
            var done = 0L
            var shown = 0
            connection.inputStream.use { input ->
                apk.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        done += count
                        val percent = if (release.bytes > 0) (done * 100 / release.bytes).toInt().coerceAtMost(100) else 0
                        if (percent > shown) {
                            shown = percent
                            onProgress(percent / 100f)
                        }
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
        val sum = digest.digest().joinToString("") { "%02x".format(it) }
        when {
            release.sha256 != null && !release.sha256.equals(sum, ignoreCase = true) -> "The download arrived damaged."
            // Android refuses these too, but only says that the app wasn't installed.
            !sameSigner() -> "This version has a different signing key, so it can't replace the one you have. You'd need to uninstall first, which deletes your pitches."
            else -> null
        }
    }

    private fun sameSigner(): Boolean {
        val packages = context.packageManager
        val theirs = signers(packages.getPackageArchiveInfo(apk.path, SIGNATURES))
        return theirs.isEmpty() || theirs == signers(packages.getPackageInfo(context.packageName, SIGNATURES))
    }

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo?): Set<Signature> = info?.signatures?.toSet().orEmpty()

    override fun install() {
        if (!apk.exists()) throw IOException("The update is gone")
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(FileProvider.getUriForFile(context, "${context.packageName}.updates", apk), "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
