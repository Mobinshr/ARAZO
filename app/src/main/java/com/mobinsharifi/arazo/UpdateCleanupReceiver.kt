package com.mobinsharifi.arazo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.io.File

class UpdateCleanupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val updateDirectory = File(context.cacheDir, UPDATE_DIRECTORY)
        updateDirectory.listFiles()?.forEach { file ->
            if (file.name.startsWith(UPDATE_FILE_PREFIX) ||
                file.name.endsWith(".partial")
            ) {
                file.delete()
            }
        }
        updateDirectory.delete()
    }

    companion object {
        const val UPDATE_DIRECTORY = "updates"
        const val UPDATE_FILE_PREFIX = "arazo-update-"
    }
}
