package com.keeperduel.app

import android.os.Bundle
import com.getcapacitor.BridgeActivity

class MainActivity : BridgeActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Local plugins in the app module must be registered by hand.
        registerPlugin(NearbyPlugin::class.java)
        super.onCreate(savedInstanceState)
    }
}
