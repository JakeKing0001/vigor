package app.vigor

import android.app.Application

class VigorApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Sync.createChannel(this)
        Sync.schedule(this)
    }
}
