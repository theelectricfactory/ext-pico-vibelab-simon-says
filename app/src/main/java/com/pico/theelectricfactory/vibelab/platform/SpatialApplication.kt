package com.pico.theelectricfactory.vibelab.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.pico.theelectricfactory.vibelab.content.AppStrings
import com.pico.theelectricfactory.vibelab.content.SimonSession
import com.pico.theelectricfactory.vibelab.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppStrings.init(this)
        SimonSession.init(this)
        launch(::mainApp)
    }
}
