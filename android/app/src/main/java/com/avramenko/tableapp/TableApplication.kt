package com.avramenko.tableapp

import android.app.Application
import com.avramenko.tableapp.data.createTableRepository
import com.avramenko.tableapp.domain.TableRepository

class TableApplication : Application() {
    val repository: TableRepository by lazy {
        createTableRepository(BuildConfig.API_BASE_URL, logHttp = BuildConfig.DEBUG)
    }
}
