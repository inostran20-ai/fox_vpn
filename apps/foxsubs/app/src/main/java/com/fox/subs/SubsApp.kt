package com.fox.subs

import android.app.Application
import com.fox.subs.store.SubsStore

class SubsApp : Application() {

    lateinit var store: SubsStore
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        store = SubsStore(this)
    }

    companion object {
        lateinit var instance: SubsApp
            private set
    }
}
