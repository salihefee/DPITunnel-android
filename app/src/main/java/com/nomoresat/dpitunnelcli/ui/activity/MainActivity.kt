package com.nomoresat.dpitunnelcli.ui.activity

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.nomoresat.dpitunnelcli.preferences.AppPreferences
import com.nomoresat.dpitunnelcli.ui.App
import com.nomoresat.dpitunnelcli.ui.theme.DPITunnelTheme
import com.nomoresat.dpitunnelcli.utils.Constants
import java.io.File
import java.io.IOException

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val appPreferences = AppPreferences.getInstance(this)
        // Always refresh the inbuilt CA bundle so app updates ship current root certificates
        extractFileFromAssets(Constants.INBUILT_CA_BUNDLE_FILE_NAME)
        if (appPreferences.firstRun || appPreferences.caBundlePath == null) {
            appPreferences.caBundlePath = filesDir.absolutePath + "/${Constants.INBUILT_CA_BUNDLE_FILE_NAME}"
        }

        setContent {
            DPITunnelTheme {
                App()
            }
        }
    }

    private fun extractFileFromAssets(filename: String) {
        try {
            assets.open(filename).use { input ->
                File(filesDir, filename).outputStream().use { input.copyTo(it) }
            }
        } catch (e: IOException) {
            Log.e(TAG, "Failed to copy asset file: $filename", e)
        }
    }

    private companion object {
        const val TAG = "MainActivity"
    }
}
