package com.rtsaudio.app

import android.app.Application
import com.music.bitchord.data.settings.AppSettings

class RtsAudioApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppSettings.init(this)
        RtsPlayer.init(this)
    }
}
