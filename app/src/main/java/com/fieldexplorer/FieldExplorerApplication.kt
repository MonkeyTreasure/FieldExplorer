package com.fieldexplorer

import android.app.Application
import org.maplibre.android.MapLibre

class FieldExplorerApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
        container = AppContainer(this)
    }
}
