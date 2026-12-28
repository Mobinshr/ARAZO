package com.mobinsharifi.arazo

import android.content.Context
import android.os.SystemClock
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.security.MessageDigest

internal data class AppUpdate(
    val version: String,
    val versionCode: Long,
    val notes: String,
    val assetName: String,
    val assetUrl: String,
    val sha256: String
)

internal class UpdateDownloadCancellation {
    private val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
    private val activeConnection =
        java.util.concurrent.atomic.AtomicReference<HttpURLConnection?>(null)

    fun reset() {
        activeConnection.set(null)
        cancelled.set(false)
    }

    fun cancel() {
        cancelled.set(true)
        activeConnection.getAndSet(null)?.disconnect()
    }

    fun isCancelled(): Boolean = cancelled.get()

    internal fun attach(connection: HttpURLConnection) {
        activeConnection.set(connection)
        if (cancelled.get() && activeConnection.compareAndSet(connection, null)) {
            connection.disconnect()
        }
    }

    internal fun detach(connection: HttpURLConnection) {
        activeConnection.compareAndSet(connection, null)
    }
}

internal object UpdateManager {
    private const val RELEASES_API =
        "https://api.github.com/repos/Mobinshr/ARAZO/releases/latest"
    private const val USER_AGENT = "ARAZO-Android-Updater"
    private const val MAX_APK_BYTES = 100L * 1024L * 1024L
    private const val MAX_RELEASE_METADATA_BYTES = 2 * 1024 * 1024
    private const val TOTAL_DOWNLOAD_TIMEOUT_MS = 15 * 60 * 1000L
    private const val IDLE_DOWNLOAD_TIMEOUT_MS = 3 * 60 * 1000

    fun checkForUpdate(context: Context): AppUpdate? {
        val release = JSONObject(readApiText(RELEASES_API))
        if (release.optBoolean("draft", false) || release.optBoolean("prerelease", false)) {
            return null
        }

        val tagName = release.optString("tag_name")
        if (!tagName.startsWith("v")) throw IOException("برچسب نسخهٔ انتشار معتبر نیست.")
        val version = tagName.removePrefix("v")
        val expectedVersionCode = versionCodeForSemver(version)
        val body = release.optString("body")

        val packageName = capture(body, APP_PACKAGE_PATTERN)
            ?: throw IOException("شناسهٔ برنامه در اطلاعات انتشار پیدا نشد.")
        if (packageName != context.packageName) {
            throw IOException("این انتشار برای شناسهٔ برنامهٔ دیگری ساخته شده است.")
        }

        val publishedVersionCode = capture(body, VERSION_CODE_PATTERN)?.toLongOrNull()
            ?: throw IOException("کد نسخه در اطلاعات انتشار پیدا نشد.")
        if (publishedVersionCode != expectedVersionCode) {
            throw IOException("کد نسخه با شمارهٔ نسخهٔ انتشار هماهنگ نیست.")
        }

        @Suppress("DEPRECATION")
        val installed = context.packageManager.getPackageInfo(context.packageName, 0)
        val installedVersion = installed.versionName.orEmpty()
        val installedVersionCode = installed.longVersionCode
        if (!isNewerVersion(version, installedVersion) ||
            publishedVersionCode <= installedVersionCode
        ) return null

        val declaredApkName = capture(body, APK_NAME_PATTERN)
            ?: throw IOException("نام فایل APK در اطلاعات انتشار مشخص نیست.")
        val expectedApkName = "ARAZO-$version.apk"
        if (declaredApkName != expectedApkName) {
            throw IOException("نام APK با شمارهٔ نسخه هماهنگ نیست.")
        }

        val assets = release.optJSONArray("assets")
            ?: throw IOException("فهرست فایل‌های انتشار موجود نیست.")
        val asset = (0 until assets.length())
            .mapNotNull { assets.optJSONObject(it) }
            .firstOrNull { it.optString("name") == declaredApkName }
            ?: throw IOException("فایل APK نسخهٔ جدید در انتشار پیدا نشد.")

        val assetUrl = asset.optString("browser_download_url")
        val expectedUrl =
            "https://github.com/Mobinshr/ARAZO/releases/download/v$version/$expectedApkName"
        if (!assetUrl.equals(expectedUrl, ignoreCase = true)) {
            throw SecurityException("نشانی دانلود APK با انتشار رسمی ARAZO هماهنگ نیست.")
        }

        val assetSize = asset.optLong("size", 0L)
        if (assetSize <= 0L || assetSize > MAX_APK_BYTES) {
            throw IOException("حجم فایل به‌روزرسانی معتبر نیست.")
        }

        val digestFromAsset = asset.optString("digest")
            .removePrefix("sha256:")
            .lowercase()
        val digestFromNotes = capture(body, SHA256_PATTERN)?.lowercase()
        val expectedDigest = digestFromAsset.takeIf { it.matches(SHA256_REGEX) }
            ?: digestFromNotes?.takeIf { it.matches(SHA256_REGEX) }
            ?: throw IOException("شناسهٔ SHA-256 فایل APK در انتشار معتبر نیست.")

        val notes = extractReleaseNotes(body)
        if (notes.isBlank()) throw IOException("بخش تغییرات نسخهٔ جدید خالی است.")

        return AppUpdate(
            version = version,
            versionCode = publishedVersionCode,
            notes = notes,
            assetName = declaredApkName,
            assetUrl = assetUrl,
            sha256 = expectedDigest
        )
    }

    fun downloadVerified(
        update: AppUpdate,
        destination: File,
        onProgress: (Float) -> Unit,
        cancellation: UpdateDownloadCancellation? = null,
        isCancelled: () -> Boolean = { false }
    ): File {
        val parent = destination.parentFile
            ?: throw IOException("مسیر ذخیرهٔ فایل به‌روزرسانی معتبر نیست.")
        if (!parent.exists() && !parent.mkdirs()) {
            throw IOException("ساخت پوشهٔ موقت دانلود ناموفق بود.")
        }

        val partial = File(parent, destination.name + ".partial")
        if (partial.exists()) partial.delete()

        var activeConnection: HttpURLConnection? = null
        val deadline = SystemClock.elapsedRealtime() + TOTAL_DOWNLOAD_TIMEOUT_MS

        try {
            var nextUrl = URL(update.assetUrl)
            if (nextUrl.toExternalForm() != update.assetUrl ||
                !nextUrl.protocol.equals("https", true) ||
                !nextUrl.host.equals("github.com", true) ||
                runCatching { nextUrl.toURI().rawUserInfo != null }.getOrDefault(true)
            ) throw SecurityException("نشانی اولیهٔ دانلود مورد اعتماد نیست.")

            var finalConnection: HttpURLConnection? = null
            var redirects = 0
            while (redirects <= MAX_REDIRECTS) {
                val connection = (nextUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 20_000
                    readTimeout = IDLE_DOWNLOAD_TIMEOUT_MS
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "application/vnd.android.package-archive")
                }
                activeConnection = connection
                cancellation?.attach(connection)
                val code = connection.responseCode

                if (code in 200..299) {
                    finalConnection = connection
                    break
                }

                if (code in REDIRECT_CODES) {
                    val location = connection.getHeaderField("Location")
                        ?: throw IOException("نشانی تغییرمسیر دانلود دریافت نشد.")
                    val redirect = URL(nextUrl, location)
                    if (!isTrustedDownloadHost(redirect)) {
                        throw SecurityException("مقصد تغییرمسیر دانلود مورد اعتماد نیست.")
                    }
                    cancellation?.detach(connection)
                    connection.disconnect()
                    activeConnection = null
                    nextUrl = redirect
                    redirects += 1
                    continue
                }

                if (code == 403 || code == 404) {
                    throw IOException("فایل انتشار عمومی در دسترس نیست (HTTP $code).")
                }
                throw IOException("دریافت APK از گیت‌هاب ناموفق بود (HTTP $code).")
            }

            val connection = finalConnection
                ?: throw IOException("تعداد تغییرمسیرهای دانلود از حد مجاز بیشتر شد.")

            val contentLength = connection.contentLengthLong
            if (contentLength <= 0L || contentLength > MAX_APK_BYTES) {
                throw IOException("اندازهٔ فایل دانلودی معتبر نیست.")
            }

            val digest = MessageDigest.getInstance("SHA-256")
            var received = 0L
            var lastReportedPercent = -1
            connection.inputStream.use { input ->
                FileOutputStream(partial).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        if (cancellation?.isCancelled() == true || isCancelled()) {
                            throw InterruptedIOException("دانلود توسط کاربر لغو شد.")
                        }
                        val remaining = deadline - SystemClock.elapsedRealtime()
                        if (remaining <= 0L) {
                            throw SocketTimeoutException("دانلود پس از ۱۵ دقیقه متوقف شد.")
                        }
                        connection.readTimeout = minOf(
                            IDLE_DOWNLOAD_TIMEOUT_MS.toLong(),
                            remaining
                        ).coerceAtLeast(1L).toInt()

                        val count = try {
                            input.read(buffer)
                        } catch (error: SocketTimeoutException) {
                            if (SystemClock.elapsedRealtime() >= deadline) {
                                throw SocketTimeoutException("مهلت کل دانلود به پایان رسید.")
                                    .apply { initCause(error) }
                            }
                            throw SocketTimeoutException(
                                "سه دقیقه داده‌ای دریافت نشد؛ اتصال اینترنت را بررسی کن."
                            ).apply { initCause(error) }
                        }
                        if (count < 0) break

                        received += count
                        if (received > MAX_APK_BYTES || received > contentLength) {
                            throw IOException("حجم فایل دانلودشده غیرعادی است.")
                        }
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        val percent = ((received * 100L) / contentLength).toInt().coerceIn(0, 100)
                        if (percent != lastReportedPercent) {
                            lastReportedPercent = percent
                            onProgress(percent / 100f)
                        }
                    }
                    output.fd.sync()
                }
            }

            if (SystemClock.elapsedRealtime() >= deadline) {
                throw SocketTimeoutException("دانلود پس از ۱۵ دقیقه متوقف شد.")
            }
            if (received != contentLength) {
                throw IOException("دانلود APK کامل نشد؛ اندازهٔ فایل با انتشار مطابقت ندارد.")
            }

            val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualHash.equals(update.sha256, ignoreCase = true)) {
                throw SecurityException("صحت فایل APK تأیید نشد؛ فایل نصب نخواهد شد.")
            }

            if (destination.exists() && !destination.delete()) {
                throw IOException("جایگزینی فایل قبلی به‌روزرسانی ناموفق بود.")
            }
            if (!partial.renameTo(destination)) {
                throw IOException("ذخیرهٔ فایل به‌روزرسانی ناموفق بود.")
            }
            onProgress(1f)
            return destination
        } catch (error: Exception) {
            partial.delete()
            throw error
        } finally {
            activeConnection?.let { connection ->
                try { connection.disconnect() } catch (_: Exception) { }
                cancellation?.detach(connection)
            }
        }
    }

    internal fun isNewerVersion(remote: String, local: String): Boolean {
        val remoteParts = parseVersion(remote) ?: return false
        val localParts = parseVersion(local) ?: return false
        for (index in 0..2) {
            if (remoteParts[index] != localParts[index]) {
                return remoteParts[index] > localParts[index]
            }
        }
        return false
    }

    internal fun versionCodeForSemver(version: String): Long {
        val parts = parseVersion(version)
            ?: throw IOException("شمارهٔ نسخه باید به شکل MAJOR.MINOR.PATCH باشد.")
        if (parts[1] >= 1000 || parts[2] >= 1000) {
            throw IOException("شمارهٔ نسخه برای محاسبهٔ کد نسخه معتبر نیست.")
        }
        val versionCode = parts[0].toLong() * 1_000_000L +
            parts[1].toLong() * 1_000L + parts[2].toLong()
        if (versionCode > Int.MAX_VALUE) throw IOException("کد نسخه از حد مجاز اندروید بیشتر است.")
        return versionCode
    }

    internal fun extractReleaseNotes(body: String): String {
        val lines = body.lineSequence().toList()
        val headerIndex = lines.indexOfFirst { line ->
            line.trim().matches(
                Regex("""#{1,6}\s*(?:changes|تغییرات)\s*""", RegexOption.IGNORE_CASE)
            )
        }
        if (headerIndex < 0) return ""
        return lines.drop(headerIndex + 1)
            .takeWhile { !it.trim().startsWith("#") }
            .joinToString("\n")
            .trim()
    }

    private fun readApiText(address: String): String {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }
        try {
            val statusCode = connection.responseCode
            if (statusCode == 403 || statusCode == 404) {
                throw IOException("دریافت اطلاعات انتشار عمومی ARAZO ناموفق بود (HTTP $statusCode).")
            }
            if (statusCode !in 200..299) {
                throw IOException("بررسی نسخه در گیت‌هاب ناموفق بود (HTTP $statusCode).")
            }
            return connection.inputStream.use {
                HttpResponseReader.readLimitedUtf8(it, MAX_RELEASE_METADATA_BYTES)
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun capture(source: String, pattern: Regex): String? =
        pattern.find(source)?.groupValues?.getOrNull(1)

    private fun parseVersion(value: String): List<Int>? {
        if (!value.matches(SEMVER_REGEX)) return null
        return value.split(".").map { it.toIntOrNull() ?: return null }
    }

    private fun isTrustedDownloadHost(url: URL): Boolean {
        if (!url.protocol.equals("https", ignoreCase = true)) return false
        if (runCatching { url.toURI().rawUserInfo != null }.getOrDefault(true)) return false
        return TRUSTED_DOWNLOAD_HOSTS.any { it.equals(url.host, ignoreCase = true) }
    }

    private val SEMVER_REGEX =
        Regex("""(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)""")
    private val SHA256_REGEX = Regex("""[a-f0-9]{64}""")
    private val APP_PACKAGE_PATTERN =
        Regex("""(?im)^\s*(?:[-*]\s*)?(?:\*\*)?Package:(?:\*\*)?\s*(\S+)\s*$""")
    private val VERSION_CODE_PATTERN =
        Regex("""(?im)^\s*(?:[-*]\s*)?(?:\*\*)?Version code:(?:\*\*)?\s*(\d+)\s*$""")
    private val APK_NAME_PATTERN =
        Regex("""(?im)^\s*(?:[-*]\s*)?(?:\*\*)?APK file:(?:\*\*)?\s*(\S+\.apk)\s*$""")
    private val SHA256_PATTERN =
        Regex("""(?im)^\s*(?:[-*]\s*)?(?:\*\*)?SHA-256:(?:\*\*)?\s*([a-f0-9]{64})\s*$""")

    private val TRUSTED_DOWNLOAD_HOSTS = setOf(
        "github.com",
        "release-assets.githubusercontent.com",
        "objects.githubusercontent.com",
        "github-cloud.s3.amazonaws.com"
    )
    private val REDIRECT_CODES = setOf(
        HttpURLConnection.HTTP_MOVED_PERM,
        HttpURLConnection.HTTP_MOVED_TEMP,
        HttpURLConnection.HTTP_SEE_OTHER,
        307,
        308
    )
    private const val MAX_REDIRECTS = 3
}
