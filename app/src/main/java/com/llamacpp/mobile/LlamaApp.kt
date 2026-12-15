package com.llamacpp.mobile

import android.app.Application
import com.llamacpp.mobile.di.AppContainer

class LlamaApp : Application() {

    /**
     * Lazily constructed so secondary processes (such as `:python`) never open
     * Room or DataStore files owned by the main app process.
     */
    val container: AppContainer by lazy { AppContainer(this) }
}
