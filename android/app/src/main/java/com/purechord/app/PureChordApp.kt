package com.purechord.app

import android.app.Application
import com.purechord.app.webrtc.PureChordEngine

class PureChordApp : Application() {
    val engine: PureChordEngine by lazy {
        PureChordEngine(
            appContext = applicationContext,
            signalingBaseUrl = BuildConfig.SIGNALING_BASE_URL,
        )
    }
}
