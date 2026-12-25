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
    val assetApiUrl: String,
    val sha256: String
)

internal class UpdateDownloadCancellation {
    private val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
    private val activeConnection =
        java.util.concurrent.atomic.AtomicReference<java.net.HttpURLConnection?>(null)

    fun reset() {
        activeConnection.set(null)
        cancelled.set(false)
    }

    fun cancel() {
        cancelled.set(true)
        activeConnection.getAndSet(null)?.disconnect()
    }

    fun isCancelled(): Boolean = cancelled.get()

    internal fun attach(connection: java.net.HttpURLConnection) {
        activeConnection.set(connection)
        if (cancelled.get() && activeConnection.compareAndSet(connection, null)) {
            connection.disconnect()
        }
    }

    internal fun detach(connection: java.net.HttpURLConnection) {
        activeConnection.compareAndSet(connection, null)
    }
}

internal object UpdateManager {
    private const val RELEASES_API =
        "https://api.github.com/repos/Mobinshr/ARAZO/releases/latest"
    private const val ASSET_API_PREFIX =
        "https://api.github.com/repos/Mobinshr/ARAZO/releases/assets/"
    private const val USER_AGENT = "ARAZO-Android-Updater"
    private const val MAX_APK_BYTES = 100L * 1024L * 1024L
    private const val MAX_RELEASE_METADATA_BYTES = 2 * 1024 * 1024
    private const val TOTAL_DOWNLOAD_TIMEOUT_MS = 15 * 60 * 1000L
    private const val IDLE_DOWNLOAD_TIMEOUT_MS = 3 * 60 * 1000

    fun checkForUpdate(context: Context, token: String): AppUpdate? {
        if (token.isBlank()) {
            throw IOException("برای دسترسی به انتشار خصوصی، توکن فقط‌خواندنی GitHub را در تنظیمات وارد کن.")
        }

        val release = JSONObject(readApiText(RELEASES_API, token))
        if (release.optBoolean("draft", false) || release.optBoolean("prerelease", false)) {
            return null
        }

        val tagName = release.optString("tag_name")
        if (!tagName.startsWith("v")) {
            throw IOException("برچسب نسخهٔ انتشار معتبر نیست.")
        }
        val version = tagName.removePrefix("v")
        val expectedVersionCode = versionCodeForSemver(version)
        val body = release.optString("body")

        val packageName = capture(body, APP_PACKAGE_PATTERN)
            ?: throw IOException("شناسهٔ برنامه در اطلاعات انتشار پیدا نشد.")
        if (packageName != context.packageName) {
            throw IOException(
                "این نصب، نسخهٔ آزمایشی ARAZO است. به‌روزرسان داخلی فقط نسخهٔ اصلی را به‌روزرسانی می‌کند."
            )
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
        ) {
            return null
        }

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

        val assetApiUrl = asset.optString("url")
        if (!assetApiUrl.startsWith(ASSET_API_PREFIX, ignoreCase = true)) {
            throw SecurityException("نشانی دریافت APK از API گیت‌هاب معتبر نیست.")
        }

        val assetSize = asset.optLong("size", 0L)
        if (assetSize < 0 || assetSize > MAX_APK_BYTES) {
            throw IOException("حجم فایل به‌روزرسانی از حد مجاز بیشتر است.")
        }

        val digestFromAsset = asset.optString("digest")
            .removePrefix("sha256:")
            .lowercase()
        val digestFromNotes = capture(body, SHA256_PATTERN)?.lowercase()
        val expectedDigest = digestFromAsset.takeIf { it.matches(SHA256_REGEX) }
            ?: digestFromNotes?.takeIf { it.matches(SHA256_REGEX) }
            ?: throw IOException("شناسهٔ SHA-256 فایل APK در انتشار معتبر نیست.")

        val notes = extractReleaseNotes(body)
        if (notes.isBlank()) {
            throw IOException("بخش تغییرات نسخهٔ جدید در اطلاعات انتشار خالی است.")
        }

        return AppUpdate(
            version = version,
            versionCode = publishedVersionCode,
            notes = notes,
            assetName = declaredApkName,
            assetApiUrl = assetApiUrl,
            sha256 = expectedDigest
        )
    }

    fun downloadVerified(
        update: AppUpdate,
        token: String,
        destination: File,
        onProgress: (Float) -> Unit,
        cancellation: UpdateDownloadCancellation? = null,
        isCancelled: () -> Boolean = { false }
    ): File {
        require(token.isNotBlank()) { "توکن دسترسی GitHub وارد نشده است." }
        val parent = destination.parentFile
            ?: throw IOException("مسیر ذخیرهٔ فایل به‌روزرسانی معتبر نیست.")
        if (!parent.exists() && !parent.mkdirs()) {
            throw IOException("ساخت پوشهٔ موقت دانلود ناموفق بود.")
        }

        val partial = File(parent, destination.name + ".partial")
        if (partial.exists()) partial.delete()

        var apiConnection: HttpURLConnection? = null
        var downloadConnection: HttpURLConnection? = null
        val deadline = SystemClock.elapsedRealtime() + TOTAL_DOWNLOAD_TIMEOUT_MS

        try {
            val initialConnection = (URL(update.assetApiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = IDLE_DOWNLOAD_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/octet-stream")
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            }
            apiConnection = initialConnection
            cancellation?.attach(initialConnection)

            val apiStatus = initialConnection.responseCode
            val streamConnection: HttpURLConnection = when (apiStatus) {
                HttpURLConnection.HTTP_OK -> initialConnection
                HttpURLConnection.HTTP_MOVED_TEMP,
                HttpURLConnection.HTTP_MOVED_PERM,
                HttpURLConnection.HTTP_SEE_OTHER,
                307,
                308 -> {
                    val location = initialConnection.getHeaderField("Location")
                        ?: throw IOException("نشانی امن دانلود APK از گیت‌هاب دریافت نشد.")
                    val redirect = URL(location)
                    if (!isTrustedDownloadHost(redirect)) {
                        throw SecurityException("مسیر تغییرمسیر دانلود APK مورد اعتماد نیست.")
                    }
                    initialConnection.disconnect()
                    apiConnection = null
                    val redirectConnection = (redirect.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 20_000
                        readTimeout = IDLE_DOWNLOAD_TIMEOUT_MS
                        instanceFollowRedirects = false
                        setRequestProperty("User-Agent", USER_AGENT)
                        setRequestProperty("Accept", "application/octet-stream")
                    }
                    cancellation?.attach(redirectConnection)
                    redirectConnection
                }
                401, 403, 404 -> throw IOException(
                    "دسترسی دریافت APK رد شد؛ اعتبار توکن فقط‌خواندنی GitHub را بررسی کن."
                )
                else -> throw IOException("دریافت APK از گیت‌هاب ناموفق بود (HTTP $apiStatus).")
            }
            downloadConnection = streamConnection

            val responseCode = streamConnection.responseCode
            if (responseCode !in 200..299) {
                throw IOException("دریافت فایل به‌روزرسانی ناموفق بود (HTTP $responseCode).")
            }

            val contentLength = streamConnection.contentLengthLong
            if (contentLength > MAX_APK_BYTES) {
                throw IOException("حجم فایل به‌روزرسانی از حد مجاز بیشتر است.")
            }

            val digest = MessageDigest.getInstance("SHA-256")
            var received = 0L
            var lastReportedPercent = -1
            streamConnection.inputStream.use { input ->
                FileOutputStream(partial).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        if (cancellation?.isCancelled() == true || isCancelled()) {
                            throw InterruptedIOException("دانلود توسط کاربر لغو شد.")
                        }
                        val remaining = deadline - SystemClock.elapsedRealtime()
                        if (remaining <= 0) {
                            throw SocketTimeoutException("دانلود پس از رسیدن به محدودیت ۱۵ دقیقه متوقف شد.")
                        }
                        streamConnection.readTimeout = minOf(
                            IDLE_DOWNLOAD_TIMEOUT_MS.toLong(),
                            remaining
                        ).coerceAtLeast(1L).toInt()

                        val count = try {
                            input.read(buffer)
                        } catch (error: SocketTimeoutException) {
                            if (SystemClock.elapsedRealtime() >= deadline) {
                                throw SocketTimeoutException(
                                    "دانلود پس از رسیدن به محدودیت ۱۵ دقیقه متوقف شد."
                                ).apply { initCause(error) }
                            }
                            throw SocketTimeoutException(
                                "به مدت ۳ دقیقه داده‌ای دریافت نشد؛ اتصال اینترنت را بررسی و دوباره تلاش کن."
                            ).apply { initCause(error) }
                        }
                        if (count < 0) break

                        received += count
                        if (received > MAX_APK_BYTES ||
                            (contentLength > 0 && received > contentLength)
                        ) {
                            throw IOException("حجم فایل دانلودشده غیرعادی است.")
                        }
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        if (contentLength > 0) {
                            val percent = ((received * 100L) / contentLength)
                                .toInt().coerceIn(0, 100)
                            if (percent != lastReportedPercent) {
                                lastReportedPercent = percent
                                onProgress(percent / 100f)
                            }
                        }
                    }
                    output.fd.sync()
                }
            }

            if (SystemClock.elapsedRealtime() >= deadline) {
                throw SocketTimeoutException("دانلود پس از رسیدن به محدودیت ۱۵ دقیقه متوقف شد.")
            }
            if (contentLength > 0 && received != contentLength) {
                throw IOException("دانلود APK کامل نشد؛ حجم دریافتی با اندازهٔ انتشار مطابقت ندارد.")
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
            downloadConnection?.let { connection ->
                try { connection.disconnect() } catch (_: Exception) { }
                cancellation?.detach(connection)
            }
            apiConnection?.let { connection ->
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
            parts[1].toLong() * 1_000L +
            parts[2].toLong()
        if (versionCode > Int.MAX_VALUE) {
            throw IOException("کد نسخه از حد مجاز اندروید بیشتر است.")
        }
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

    private fun readApiText(address: String, token: String): String {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }
        try {
            val statusCode = connection.responseCode
            if (statusCode == 401 || statusCode == 403 || statusCode == 404) {
                throw IOException(
                    "دسترسی به Release خصوصی ARAZO برقرار نشد؛ توکن GitHub باید فقط دسترسی Contents: Read-only به مخزن Mobinshr/ARAZO داشته باشد."
                )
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
        return url.host.equals("release-assets.githubusercontent.com", ignoreCase = true) ||
            url.host.equals("objects.githubusercontent.com", ignoreCase = true) ||
            url.host.equals("github-cloud.s3.amazonaws.com", ignoreCase = true)
    }

    private val SEMVER_REGEX = Regex("""(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)""")
    private val SHA256_REGEX = Regex("""[a-f0-9]{64}""")
    private val APP_PACKAGE_PATTERN =
        Regex("""(?im)^\s*(?:[-*]\s*)?(?:\*\*)?Package:(?:\*\*)?\s*(\S+)\s*$""")
    private val VERSION_CODE_PATTERN =
        Regex("""(?im)^\s*(?:[-*]\s*)?(?:\*\*)?Version code:(?:\*\*)?\s*(\d+)\s*$""")
    private val APK_NAME_PATTERN =
        Regex("""(?im)^\s*(?:[-*]\s*)?(?:\*\*)?APK file:(?:\*\*)?\s*(\S+\.apk)\s*$""")
    private val SHA256_PATTERN =
        Regex("""(?im)^\s*(?:[-*]\s*)?(?:\*\*)?SHA-256:(?:\*\*)?\s*([a-f0-9]{64})\s*$""")
}
