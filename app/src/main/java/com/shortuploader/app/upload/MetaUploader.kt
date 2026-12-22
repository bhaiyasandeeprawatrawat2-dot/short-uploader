package com.shortuploader.app.upload

import android.content.Context
import android.net.Uri
import com.shortuploader.app.data.Settings
import com.shortuploader.app.data.VideoItem
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Facebook Page Video + Instagram Reel (Graph API)। */
object MetaUploader {

    private fun readResponse(c: HttpURLConnection): String {
        val stream = if (c.responseCode in 200..299) c.inputStream else c.errorStream
        return stream?.bufferedReader()?.readText().orEmpty()
    }

    private fun post(url: String, body: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        c.outputStream.use { it.write(body.toByteArray()) }
        val text = readResponse(c)
        if (c.responseCode !in 200..299) throw RuntimeException("Meta ${c.responseCode}: $text")
        return text
    }

    /** Facebook Page पर वीडियो अपलोड (multipart तरीके से)। */
    fun uploadFacebookPage(ctx: Context, settings: Settings, item: VideoItem): String {
        val url = "https://graph-video.facebook.com/v20.0/${settings.fbPageId}/videos"
        val boundary = "----ShortUploaderBoundary"
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.setChunkedStreamingMode(0)
        c.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")

        c.outputStream.use { out ->
            out.write("--$boundary\r\nContent-Disposition: form-data; name=\"access_token\"\r\n\r\n${settings.fbPageToken}\r\n".toByteArray())
            out.write("--$boundary\r\nContent-Disposition: form-data; name=\"title\"\r\n\r\n${item.title}\r\n".toByteArray())
            out.write("--$boundary\r\nContent-Disposition: form-data; name=\"description\"\r\n\r\n${item.description}\r\n".toByteArray())
            out.write("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"video.mp4\"\r\nContent-Type: video/mp4\r\n\r\n".toByteArray())
            ctx.contentResolver.openInputStream(Uri.parse(item.uri))?.use { it.copyTo(out, 1 shl 16) }
            out.write("\r\n--$boundary--\r\n".toByteArray())
        }
        val text = readResponse(c)
        if (c.responseCode !in 200..299) throw RuntimeException("FB upload ${c.responseCode}: $text")
        return JSONObject(text).optString("id")
    }

    /**
     * Instagram Reels: Graph API video_url (सार्वजनिक URL) माँगता है, direct file upload नहीं।
     * विवरण के अंत में `#url=https://...` डालें; उसी URL से Reel बनेगी।
     */
    fun uploadInstagramReel(ctx: Context, settings: Settings, item: VideoItem): String {
        val marker = "#url="
        val idx = item.description.lastIndexOf(marker)
        if (idx < 0) throw RuntimeException("IG Reels: विवरण में #url=<public video URL> डालें")
        val videoUrl = item.description.substring(idx + marker.length).trim().substringBefore(' ')
        val caption = item.description.substring(0, idx).trim()

        val created = post(
            "https://graph.facebook.com/v20.0/${settings.igUserId}/media",
            "media_type=REELS" +
                "&video_url=${Uri.encode(videoUrl)}" +
                "&caption=${Uri.encode(caption.ifBlank { item.title })}" +
                "&access_token=${Uri.encode(settings.igAccessToken)}"
        )
        val creationId = JSONObject(created).optString("id")
        if (creationId.isEmpty()) throw RuntimeException("IG container failed: $created")

        val published = post(
            "https://graph.facebook.com/v20.0/${settings.igUserId}/media_publish",
            "creation_id=${Uri.encode(creationId)}&access_token=${Uri.encode(settings.igAccessToken)}"
        )
        return JSONObject(published).optString("id")
    }
}
