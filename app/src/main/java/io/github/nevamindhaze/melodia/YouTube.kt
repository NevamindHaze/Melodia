package io.github.nevamindhaze.melodia

import android.net.Uri
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.exceptions.YoutubeMusicPremiumContentException
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object YouTube {
    // YouTube stream URLs expire after about 6 hours.
    private const val URL_TTL_MS = 5 * 60 * 60 * 1000L
    private val streamUrls = ConcurrentHashMap<String, Pair<String, Long>>()

    /** Drop cached links, e.g. after YouTube rejected one before its expiry. */
    fun clearStreamCache() = streamUrls.clear()

    /** Turns extractor failures into a message a listener can act on. */
    fun friendlyError(e: Throwable): String = when (e) {
        is ReCaptchaException, is SignInConfirmNotBotException ->
            "YouTube is blocking requests for now. Try again later or switch networks."
        is YoutubeMusicPremiumContentException -> "This song needs YouTube Music Premium."
        is AgeRestrictedContentException -> "This song is age-restricted."
        is GeographicRestrictionException -> "This song isn't available in your country."
        is ContentNotAvailableException -> "This song isn't available on YouTube."
        is IOException -> "Couldn't reach YouTube. Check your internet connection."
        // Parsing failures usually mean YouTube changed its site and the extractor needs updating.
        else -> "YouTube changed something on its side. Update Melodia to fix it."
    }

    /** Blocking: call off the main thread. */
    fun search(query: String): List<Song> {
        val yt = ServiceList.YouTube
        val handler = yt.searchQHFactory.fromQuery(
            query, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS), "",
        )
        return SearchInfo.getInfo(yt, handler).relatedItems
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { item ->
                val videoId = Uri.parse(item.url).getQueryParameter("v") ?: return@mapNotNull null
                Song(
                    id = "yt:$videoId",
                    title = item.name,
                    artist = item.uploaderName.orEmpty().removeSuffix(" - Topic"),
                    artUri = item.thumbnails.maxByOrNull { it.height }?.url,
                    playUri = "ytm://$videoId",
                    durationMs = item.duration.coerceAtLeast(0) * 1000,
                )
            }
    }

    /** Blocking: picks the highest-bitrate audio-only stream. */
    fun streamUrl(videoId: String): String {
        streamUrls[videoId]?.let { (url, at) ->
            if (System.currentTimeMillis() - at < URL_TTL_MS) return url
        }
        val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
        val url = info.audioStreams.maxByOrNull { it.averageBitrate }?.content
            ?: error("No audio stream available")
        streamUrls[videoId] = url to System.currentTimeMillis()
        return url
    }
}

class YtDownloader : Downloader() {
    private val client = OkHttpClient.Builder().readTimeout(30, TimeUnit.SECONDS).build()

    override fun execute(request: Request): Response {
        val body = request.dataToSend()?.toRequestBody()
            ?: if (request.httpMethod() == "POST") ByteArray(0).toRequestBody() else null
        val builder = okhttp3.Request.Builder()
            .url(request.url())
            .method(request.httpMethod(), body)
            .header("User-Agent", USER_AGENT)
        request.headers().forEach { (name, values) ->
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }
        client.newCall(builder.build()).execute().use { r ->
            if (r.code == 429) throw ReCaptchaException("reCaptcha challenge requested", request.url())
            return Response(r.code, r.message, r.headers.toMultimap(), r.body?.string(), r.request.url.toString())
        }
    }

    private companion object {
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"
    }
}
