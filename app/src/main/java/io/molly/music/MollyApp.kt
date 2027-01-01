package io.molly.music

import android.app.Application
import io.molly.music.data.Store

class MollyApp : Application() {
    lateinit var store: Store
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        store = Store(this)
        // If the app was killed while previewing a scene volume, put the earlier volume back.
        io.molly.music.scene.VolumePreview.restore(this)
    }

    companion object {
        lateinit var instance: MollyApp
            private set
    }
}
