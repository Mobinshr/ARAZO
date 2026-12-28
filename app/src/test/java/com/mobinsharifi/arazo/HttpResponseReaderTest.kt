package com.mobinsharifi.arazo

import java.io.ByteArrayInputStream
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class HttpResponseReaderTest {
    @Test
    fun readsUtf8ResponseWithinLimit() {
        val content = "سلام ARAZO"
        val bytes = content.toByteArray(Charsets.UTF_8)

        assertEquals(
            content,
            HttpResponseReader.readLimitedUtf8(ByteArrayInputStream(bytes), bytes.size)
        )
    }

    @Test(expected = IOException::class)
    fun rejectsResponseLargerThanLimit() {
        val bytes = "12345".toByteArray(Charsets.UTF_8)
        HttpResponseReader.readLimitedUtf8(ByteArrayInputStream(bytes), 4)
    }
}
