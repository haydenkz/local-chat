package com.llamacpp.mobile

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.llamacpp.mobile.di.SharedPayload
import com.llamacpp.mobile.ui.LlamaRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as LlamaApp).container
        if (savedInstanceState == null) {
            handleShareIntent(intent, container)
        }
        setContent {
            LlamaRoot(container)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent, (application as LlamaApp).container)
    }

    private fun handleShareIntent(intent: Intent?, container: com.llamacpp.mobile.di.AppContainer) {
        if (intent?.action != Intent.ACTION_SEND) return
        val type = intent.type.orEmpty()
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()?.takeIf { it.isNotBlank() }
        val uri = if (type.startsWith("image/")) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
        } else {
            null
        }
        if (text != null || uri != null) {
            container.offerSharedPayload(SharedPayload(text = text, imageUri = uri))
        }
    }
}
