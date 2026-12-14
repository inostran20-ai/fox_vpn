package com.fox.vpn

import android.app.Application
import com.fox.vpn.store.ProfileStore

class FoxApp : Application() {

    lateinit var store: ProfileStore
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        store = ProfileStore(this)
    }

    companion object {
        lateinit var instance: FoxApp
            private set
    }
}
