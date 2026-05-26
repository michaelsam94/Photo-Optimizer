package com.michael.photo.optimizer

import android.app.Application
import com.michael.photo.optimizer.di.DependencyProvider

class PhotoOptimizerApp : Application() {

    override fun onCreate() {
        super.onCreate()
        DependencyProvider.initialize(this)
    }
}
