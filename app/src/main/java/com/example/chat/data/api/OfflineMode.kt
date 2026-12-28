package com.example.chat.data.api

import java.io.IOException
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Chaty's own offline switch. While on, every request fails the way it does with no signal, so the existing
 * offline paths apply: sent messages wait in the saved queue and stored chats stay readable. It does not touch
 * the phone's airplane mode or other apps. Android itself delivers push notifications, so those can still arrive.
 */
object OfflineMode {
    @Volatile var on: Boolean = false

    val gate = Interceptor { chain ->
        if (on) throw IOException("Chaty is offline because airplane mode is on in the app.")
        val response: Response = chain.proceed(chain.request())
        response
    }
}
