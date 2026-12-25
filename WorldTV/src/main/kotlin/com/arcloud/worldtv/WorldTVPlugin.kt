package com.arcloud.worldtv

import android.content.Context
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin

@CloudstreamPlugin
class WorldTVPlugin : Plugin() {
    override fun load(context: Context) {
        registerMainAPI(WorldLive())
        registerMainAPI(ArabicRadio())
    }
}
