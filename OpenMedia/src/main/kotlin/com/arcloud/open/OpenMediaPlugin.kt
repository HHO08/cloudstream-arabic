package com.arcloud.open

import android.content.Context
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin

@CloudstreamPlugin
class OpenMediaPlugin : Plugin() {
    override fun load(context: Context) {
        registerMainAPI(Podcasts())
        registerMainAPI(QuranRecitations())
        registerMainAPI(Audiobooks())
        registerMainAPI(WikimediaVideos())
        registerMainAPI(NasaVideos())
    }
}
