package com.gamechargepro.app

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        DB.h = Db(this)
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(Prefs.lang))
    }
}
