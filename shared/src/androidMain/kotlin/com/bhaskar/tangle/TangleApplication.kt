package com.bhaskar.tangle

import android.app.Application
import android.content.Context
import com.bhaskar.tangle.di.appModule
import com.bhaskar.tangle.di.platformModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class TangleApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        appContext = this
        
        startKoin {
            androidContext(this@TangleApplication)
            modules(appModule, platformModule())
        }
    }

    companion object {
        var appContext: Context? = null
    }
}
