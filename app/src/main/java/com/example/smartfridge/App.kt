package com.example.smartfridge

import android.app.Application
import androidx.room.Room
import com.example.smartfridge.data.Api
import com.example.smartfridge.data.AppDb
import com.example.smartfridge.data.Prefs
import com.example.smartfridge.data.Repo
import com.example.smartfridge.work.ExpiryWorker
import com.example.smartfridge.work.Notifier

class App : Application() {
    lateinit var repo: Repo
    lateinit var speaker: Speaker

    override fun onCreate() {
        super.onCreate()
        instance = this
        val prefs = Prefs(this)
        val db = Room.databaseBuilder(this, AppDb::class.java, "fresh_butler.db")
            .fallbackToDestructiveMigration(dropAllTables = true) // ponytail: 只是快取，結構改了就重抓
            .build()
        repo = Repo(this, prefs, Api(prefs), db.dao())
        speaker = Speaker(this, prefs)
        Notifier.createChannel(this)
        ExpiryWorker.schedule(this)
    }

    companion object {
        lateinit var instance: App
    }
}

val repo get() = App.instance.repo
val speaker get() = App.instance.speaker
