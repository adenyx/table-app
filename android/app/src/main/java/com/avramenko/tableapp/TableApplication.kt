package com.avramenko.tableapp

import android.app.Application
import com.avramenko.tableapp.data.dataModule
import com.avramenko.tableapp.ui.uiModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class TableApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@TableApplication)
            modules(dataModule(BuildConfig.API_BASE_URL, logHttp = BuildConfig.DEBUG), uiModule)
        }
    }
}
