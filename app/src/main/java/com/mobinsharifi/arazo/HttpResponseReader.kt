package com.mobinsharifi.arazo

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

internal object HttpResponseReader {
    fun readLimitedUtf8(input: InputStream, maxBytes: Int): String {
        require(maxBytes > 0) { "Maximum response size must be positive." }

        val output = ByteArrayOutputStream(minOf(maxBytes, BUFFER_SIZE))
        val buffer = ByteArray(BUFFER_SIZE)
        var totalBytes = 0

        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count == 0) continue

            if (count > maxBytes - totalBytes) {
                throw IOException("پاسخ سرویس بیش از اندازهٔ مجاز است.")
            }

            output.write(buffer, 0, count)
            totalBytes += count
        }

        return output.toString(Charsets.UTF_8.name())
    }

    private const val BUFFER_SIZE = 8 * 1024
}
