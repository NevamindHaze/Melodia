package io.github.nevamindhaze.melodia

import android.app.Application
import org.schabi.newpipe.extractor.NewPipe

class MelodiaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NewPipe.init(YtDownloader())
    }
}
