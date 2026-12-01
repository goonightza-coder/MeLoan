package com.meloan.app

import android.app.Application
import android.content.Context

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        ctx = applicationContext
        CrashLog.install(this)          // ต้องเป็นอย่างแรกสุด
        prefs = Prefs(this)
        Store.load(this)
        runCatching { Importer.runOnce() }.onFailure { CrashLog.record(it) }
        Reminders.createChannel(this)
        Reminders.schedule(this)
    }

    companion object {
        lateinit var ctx: Context
        lateinit var prefs: Prefs
    }
}
