package com.mobinsharifi.arazo

import java.net.HttpURLConnection
import java.net.URL
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateDownloadCancellationTest {
    private class RecordingConnection : HttpURLConnection(URL("https://example.com")) {
        var wasDisconnected = false
        override fun connect() = Unit
        override fun disconnect() { wasDisconnected = true }
        override fun usingProxy(): Boolean = false
    }

    @Test
    fun cancelDisconnectsTheCurrentNetworkConnection() {
        val cancellation = UpdateDownloadCancellation()
        val connection = RecordingConnection()
        cancellation.attach(connection)
        cancellation.cancel()
        assertTrue(cancellation.isCancelled())
        assertTrue(connection.wasDisconnected)
    }

    @Test
    fun aConnectionAttachedAfterCancellationIsDisconnectedImmediately() {
        val cancellation = UpdateDownloadCancellation()
        cancellation.cancel()
        val connection = RecordingConnection()
        cancellation.attach(connection)
        assertTrue(connection.wasDisconnected)
    }

    @Test
    fun resetAllowsANewDownloadAndDetachDoesNotCancelIt() {
        val cancellation = UpdateDownloadCancellation()
        val connection = RecordingConnection()
        cancellation.cancel()
        cancellation.reset()
        cancellation.attach(connection)
        cancellation.detach(connection)
        assertFalse(cancellation.isCancelled())
        assertFalse(connection.wasDisconnected)
    }
}
