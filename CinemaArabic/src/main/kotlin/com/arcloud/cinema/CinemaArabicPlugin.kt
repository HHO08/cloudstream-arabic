package com.arcloud.cinema

import android.content.Context
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin

@CloudstreamPlugin
class CinemaArabicPlugin : Plugin() {
    override fun load(context: Context) {
        registerMainAPI(ArchiveArabic())
        registerMainAPI(PublicDomain())
    }
}
