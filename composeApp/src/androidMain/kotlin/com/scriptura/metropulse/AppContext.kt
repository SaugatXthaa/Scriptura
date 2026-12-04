package com.scriptura.metropulse

import android.app.Application
import android.content.Context

/* Holds the application context for libraries that need it (settings, audio). */
object AppContext {
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) { appContext = context.applicationContext }

    fun get(): Context = appContext ?: throw IllegalStateException("AppContext not initialised")
}

class MetroApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppContext.init(this)
    }
}
