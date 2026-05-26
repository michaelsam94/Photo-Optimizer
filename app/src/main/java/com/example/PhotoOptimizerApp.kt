package com.example

import android.app.Application
import com.example.di.DependencyProvider

class PhotoOptimizerApp : Application() {

    override fun onCreate() {
        super.onCreate()
        DependencyProvider.initialize(this)
    }
}
