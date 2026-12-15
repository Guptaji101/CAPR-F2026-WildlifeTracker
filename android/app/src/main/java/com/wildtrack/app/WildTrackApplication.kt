package com.wildtrack.app

import android.app.Application
import com.wildtrack.app.data.AppContainer
import com.wildtrack.app.data.DefaultAppContainer

/** Creates the AppContainer once when the app starts; the ViewModel factories take the repository from it. */
class WildTrackApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = DefaultAppContainer()
    }
}
