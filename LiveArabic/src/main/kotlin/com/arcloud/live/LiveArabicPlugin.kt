package com.arcloud.live

import android.content.Context
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin

@CloudstreamPlugin
class LiveArabicPlugin : Plugin() {
    override fun load(context: Context) {
        registerMainAPI(IptvArabic())
        registerMainAPI(ArabicNews())
    }
}
