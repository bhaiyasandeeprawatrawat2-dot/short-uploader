package com.shortuploader.app.upload

import android.content.Context
import android.net.Uri
import com.shortuploader.app.data.Settings
import com.shortuploader.app.data.VideoItem
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * YouTube Data API v3 — refresh token से access token लेकर resumable upload करता है।
 */
object YouTubeUploader {

    private fun readResponse(c: HttpURLConnection): String {
        val stream = if (c.responseCode in 200..299) c.inputStream else c.errorStream
        return stream?.bufferedReader()?.readText().orEmpty()
    }

    private fun token(settings: Settings): String {
        val url = URL("https://oauth2.googleapis.com/token")
        val body = "client_id=${Uri.encode(settings.ytClientId)}" +
            "&client_secret=${Uri.encode(settings.ytClientSecret)}" +
            "&refresh_token=${Uri.encode(settings.ytRefreshToken)}" +
            "&grant_type=refresh_token"
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        conn.outputStream.use { it.write(body.toByteArray()) }
        val resp = readResponse(conn)
        if (conn.responseCode !in 200..299) throw RuntimeException("YouTube token failed: $resp")
        return JSONObject(resp).getString("access_token")
    }

    fun upload(ctx: Context, settings: Settings, item: VideoItem): String {
        val access = token(settings)
        val uri = Uri.parse(item.uri)
        val size = ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.length ?: -1L
        if (size <= 0) throw RuntimeException("Video file not found: ${item.uri}")

        val meta = JSONObject().apply {
            put("snippet", JSONObject().apply {
                put("title", item.title)
                put("description", item.description)
                put("categoryId", "22")
            })
            put("status", JSONObject().apply {
                put("privacyStatus", "public")
                put("selfDeclaredMadeForKids", false)
            })
        }
        val initUrl = URL(
            "https://www.googleapis.com/upload/youtube/v3/videos" +
                "?uploadType=resumable&part=snippet,status"
        )
        val init = initUrl.openConnection() as HttpURLConnection
        init.requestMethod = "POST"
        init.doOutput = true
        init.setRequestProperty("Authorization", "Bearer $access")
        init.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        init.setRequestProperty("X-Upload-Content-Type", "video/*")
        init.setRequestProperty("X-Upload-Content-Length", size.toString())
        init.outputStream.use { it.write(meta.toString().toByteArray()) }
        val initResp = readResponse(init)
        if (init.responseCode !in 200..299) {
            throw RuntimeException("YouTube init ${init.responseCode}: $initResp")
        }
        val uploadUrl = URL(init.getHeaderField("Location"))

        val put = uploadUrl.openConnection() as HttpURLConnection
        put.requestMethod = "PUT"
        put.doOutput = true
        put.setRequestProperty("Authorization", "Bearer $access")
        put.setRequestProperty("Content-Type", "video/*")
        put.setRequestProperty("Content-Length", size.toString())
        put.setChunkedStreamingMode(0)
        ctx.contentResolver.openInputStream(uri)?.use { input: InputStream ->
            put.outputStream.use { out -> input.copyTo(out, 1 shl 16) }
        } ?: throw RuntimeException("Cannot open input stream")

        val text = readResponse(put)
        if (put.responseCode !in 200..299) throw RuntimeException("YouTube upload ${put.responseCode}: $text")
        return JSONObject(text).optString("id")
    }
}
