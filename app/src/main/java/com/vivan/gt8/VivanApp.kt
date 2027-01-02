package com.vivan.gt8

import android.app.Application
import com.vivan.gt8.protocol.VivanGt8Client

class VivanApp : Application() {
    lateinit var budsClient: VivanGt8Client
        private set

    override fun onCreate() {
        super.onCreate()
        budsClient = VivanGt8Client(this)
    }
}
