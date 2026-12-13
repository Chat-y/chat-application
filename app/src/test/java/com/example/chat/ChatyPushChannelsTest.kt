package com.example.chat

import com.example.chat.notifications.ChatyPushChannels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FCM phase two: the channel ids are a contract with the backend (chat-backend app/services/fcm.py sends
 * `android.notification.channel_id`). If either side renames one, a payload-displayed notification silently
 * falls back to FCM's own channel with the app's importance and sound ignored. These tests pin the contract.
 */
class ChatyPushChannelsTest {

    @Test
    fun serverMessageChannelIdMatchesTheBackendPayload() {
        assertEquals("chat_messages", ChatyPushChannels.SERVER_MESSAGES)
    }

    @Test
    fun serverCallChannelIdMatchesTheBackendPayload() {
        assertEquals("chaty_incoming_call_v1", ChatyPushChannels.SERVER_INCOMING_CALL)
    }

    @Test
    fun bothBackendChannelsAreCreatedAtStartup() {
        val created = ChatyPushChannels.requiredAtStartup()
        assertTrue(created.contains("chat_messages"))
        assertTrue(created.contains("chaty_incoming_call_v1"))
        assertEquals(2, created.size)
        assertEquals(created.distinct().size, created.size)
    }
}
