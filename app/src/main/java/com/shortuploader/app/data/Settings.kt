package com.shortuploader.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.ds by preferencesDataStore(name = "settings")

data class Settings(
    val ytClientId: String = "",
    val ytClientSecret: String = "",
    val ytRefreshToken: String = "",
    val fbPageId: String = "",
    val fbPageToken: String = "",
    val igUserId: String = "",
    val igAccessToken: String = "",
    val dailyTime: String = "06:00"
)

class SettingsStore(private val context: Context) {
    private val kYtId = stringPreferencesKey("yt_client_id")
    private val kYtSecret = stringPreferencesKey("yt_client_secret")
    private val kYtRefresh = stringPreferencesKey("yt_refresh_token")
    private val kFbPage = stringPreferencesKey("fb_page_id")
    private val kFbToken = stringPreferencesKey("fb_page_token")
    private val kIgUser = stringPreferencesKey("ig_user_id")
    private val kIgToken = stringPreferencesKey("ig_access_token")
    private val kTime = stringPreferencesKey("daily_time")

    val flow: Flow<Settings> = context.ds.data.map { p ->
        Settings(
            ytClientId = p[kYtId] ?: "",
            ytClientSecret = p[kYtSecret] ?: "",
            ytRefreshToken = p[kYtRefresh] ?: "",
            fbPageId = p[kFbPage] ?: "",
            fbPageToken = p[kFbToken] ?: "",
            igUserId = p[kIgUser] ?: "",
            igAccessToken = p[kIgToken] ?: "",
            dailyTime = p[kTime] ?: "06:00"
        )
    }

    suspend fun save(s: Settings) {
        context.ds.edit { p ->
            p[kYtId] = s.ytClientId
            p[kYtSecret] = s.ytClientSecret
            p[kYtRefresh] = s.ytRefreshToken
            p[kFbPage] = s.fbPageId
            p[kFbToken] = s.fbPageToken
            p[kIgUser] = s.igUserId
            p[kIgToken] = s.igAccessToken
            p[kTime] = s.dailyTime
        }
    }
}
