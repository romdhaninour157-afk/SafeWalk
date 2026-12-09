package com.safewalk.app

import android.app.Application
import android.content.Context
import org.osmdroid.config.Configuration
import java.io.File

class SafeWalkApp : Application() {

    override fun onCreate() {
        super.onCreate()
        val config = Configuration.getInstance()
        config.load(this, getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
        // OpenStreetMap tile servers require an identifying user agent
        config.userAgentValue = packageName
        // Keep the tile cache inside the app's private cache (no storage permission needed)
        val base = File(cacheDir, "osmdroid").apply { mkdirs() }
        config.osmdroidBasePath = base
        config.osmdroidTileCache = File(base, "tiles").apply { mkdirs() }
    }
}