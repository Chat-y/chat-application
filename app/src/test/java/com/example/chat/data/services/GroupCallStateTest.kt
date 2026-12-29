package com.example.chat.data.services

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupCallStateTest {
    private fun person(id: String, joined: Long) = GroupCallPerson(id, id.uppercase(), joinedAt = joined)

    @Test fun parsesTheServerViewOfACall() {
        val json = JSONObject()
            .put("call_id", "abc").put("room_id", "room-1").put("kind", "video").put("state", "active")
            .put("ended_reason", JSONObject.NULL).put("started_by", "a").put("started_by_name", "Asha")
            .put("max_participants", 4).put("joined", true)
            .put("participants", JSONArray()
                .put(JSONObject().put("user_id", "a").put("name", "Asha").put("muted", true).put("video", true).put("connected", true).put("joined_at", 10))
                .put(JSONObject().put("user_id", "b").put("name", "Ben").put("joined_at", 20))
                .put(JSONObject().put("name", "no id, skipped")))
        val info = GroupCallJson.parse(json)!!
        assertEquals("abc", info.callId)
        assertTrue(info.isVideo && info.active && info.joined)
        assertNull(info.endedReason)
        assertEquals(listOf("a", "b"), info.participants.map { it.userId })
        assertTrue(info.person("a")!!.muted && info.person("a")!!.video && info.person("a")!!.connected)
        assertEquals(4, info.maxParticipants)
        assertNull(GroupCallJson.parse(JSONObject().put("room_id", "x")))
        val ended = GroupCallJson.parse(JSONObject().put("call_id", "c").put("state", "ended").put("ended_reason", "everyone_left"))!!
        assertFalse(ended.active)
        assertEquals("everyone_left", ended.endedReason)
        assertFalse(ended.isVideo)
    }

    @Test fun laterJoinerOffersAndBothSidesAgree() {
        val a = person("a", 100)
        val b = person("b", 200)
        assertTrue(GroupMeshPlan.iOffer(b, a))
        assertFalse(GroupMeshPlan.iOffer(a, b))
        // Same moment: the larger id offers, seen the same way from both sides.
        val x = person("x", 5); val y = person("y", 5)
        assertTrue(GroupMeshPlan.iOffer(y, x) != GroupMeshPlan.iOffer(x, y))
        assertTrue(GroupMeshPlan.relayIsCaller("a", "b") != GroupMeshPlan.relayIsCaller("b", "a"))
    }

    @Test fun planConnectsNewPeopleAndDropsThoseWhoLeft() {
        val roster = listOf(person("a", 1), person("b", 2), person("c", 3))
        val first = GroupMeshPlan.plan("b", emptySet(), roster)
        assertEquals(listOf("a" to true, "c" to false), first.connect)
        assertTrue(first.drop.isEmpty())
        // c leaves, d joins: b keeps a, drops c, waits for d's offer.
        val next = GroupMeshPlan.plan("b", setOf("a", "c"), listOf(person("a", 1), person("b", 2), person("d", 4)))
        assertEquals(listOf("d" to false), next.connect)
        assertEquals(listOf("c"), next.drop)
        // No longer in the roster myself: drop everyone.
        val out = GroupMeshPlan.plan("b", setOf("a", "d"), listOf(person("a", 1)))
        assertTrue(out.connect.isEmpty())
        assertEquals(listOf("a", "d"), out.drop)
    }

    @Test fun everyPairHasExactlyOneOfferer() {
        val roster = (1..8).map { person("u$it", it * 10L) }
        val offers = mutableSetOf<Pair<String, String>>()
        for (me in roster) for ((peer, iOffer) in GroupMeshPlan.plan(me.userId, emptySet(), roster).connect) {
            if (iOffer) offers.add(me.userId to peer)
        }
        assertEquals(28, offers.size)
        for ((from, to) in offers) assertFalse(offers.contains(to to from))
    }

    @Test fun ringOnlyWhenFreeAndNotFromMyself() {
        assertTrue(GroupCallPolicy.shouldRing("me", "them", GroupCallPhase.idle, oneToOneBusy = false))
        assertTrue(GroupCallPolicy.shouldRing("me", "them", GroupCallPhase.ended, oneToOneBusy = false))
        assertFalse(GroupCallPolicy.shouldRing("me", "me", GroupCallPhase.idle, oneToOneBusy = false))
        assertFalse(GroupCallPolicy.shouldRing("me", "them", GroupCallPhase.inCall, oneToOneBusy = false))
        assertFalse(GroupCallPolicy.shouldRing("me", "them", GroupCallPhase.ringing, oneToOneBusy = false))
        assertFalse(GroupCallPolicy.shouldRing("me", "them", GroupCallPhase.idle, oneToOneBusy = true))
        assertFalse(GroupCallPolicy.shouldRing(null, "them", GroupCallPhase.idle, oneToOneBusy = false))
    }

    @Test fun cameraAndGridRules() {
        val small = GroupCallInfo("c", "r", "audio", true, participants = (1..4).map { person("p$it", it.toLong()) })
        val big = small.copy(participants = (1..5).map { person("p$it", it.toLong()) })
        assertTrue(GroupCallPolicy.canTurnOnCamera(small))
        assertFalse(GroupCallPolicy.canTurnOnCamera(big))
        assertTrue(GroupCallPolicy.canTurnOnCamera(big.copy(kind = "video")))
        assertFalse(GroupCallPolicy.canTurnOnCamera(null))
        assertEquals(1, GroupCallPolicy.tileColumns(1))
        assertEquals(1, GroupCallPolicy.tileColumns(2))
        assertEquals(2, GroupCallPolicy.tileColumns(4))
        assertEquals(2, GroupCallPolicy.tileColumns(8))
        assertEquals(4, GroupCallPolicy.tileColumns(8, landscape = true))
    }

    @Test fun tileStatusWords() {
        assertEquals("Joining…", GroupCallPolicy.linkText(null, connected = false))
        assertEquals("Connecting…", GroupCallPolicy.linkText(GroupPeerLink.connecting, connected = true))
        assertEquals("", GroupCallPolicy.linkText(GroupPeerLink.connected, connected = true))
        assertEquals("Reconnecting…", GroupCallPolicy.linkText(GroupPeerLink.reconnecting, connected = true))
        assertEquals("No one joined", GroupCallPolicy.endedText("no_answer"))
    }

    @Test fun uiListsOthersWithoutMe() {
        val info = GroupCallInfo("c", "r", "audio", true, participants = listOf(person("me", 1), person("x", 2)))
        val ui = GroupCallUi(phase = GroupCallPhase.inCall, info = info, myUserId = "me")
        assertEquals(listOf("x"), ui.others.map { it.userId })
        assertFalse(ui.isVideoCall)
    }

    @Test fun socketEventsAreDispatchedWithTheirData() {
        var seen: Pair<String, String>? = null
        val previous = GroupCallEvents.sink
        GroupCallEvents.sink = { type, data -> seen = type to data.optString("call_id") }
        try {
            GroupCallEvents.dispatch("group_call_ring", JSONObject().put("type", "group_call_ring").put("data", JSONObject().put("call_id", "z")))
            assertEquals("group_call_ring" to "z", seen)
            assertTrue("group_call_state" in GroupCallEvents.TYPES)
        } finally { GroupCallEvents.sink = previous }
    }
}
