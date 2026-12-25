package com.example.chat.ui.calls.bundles

import com.example.chat.data.services.CallSessionState
import com.example.chat.ui.calls.CallScreenTemplate
import org.junit.Assert.*
import org.junit.Test

class CallBundlePresentationPolicyTest {
    @Test fun allBundlesSurviveEveryRealStateWithoutChangingSelection() {
        for (bundle in CallBundleId.entries) for (state in CallSessionState.entries) {
            val spec = resolveCallBundlePresentation(bundle.id, state)
            assertEquals(bundle, spec.bundleId)
            assertEquals(state == CallSessionState.incoming, spec.incoming)
            assertEquals(state == CallSessionState.connected, spec.showConnectedDuration)
        }
    }
    @Test fun unknownOrMissingBundleFallsBackWithoutLegacyTemplateInput() {
        for (raw in listOf(null, "", "corrupt", "sheet")) {
            assertEquals(CallBundleId.LIQUID_GLASS, resolveCallBundlePresentation(raw, CallSessionState.connecting).bundleId)
        }
    }
    @Test fun renamedOptionsPreserveStableIdsAndDistinctPresentation() {
        val old = resolveCallBundlePresentation("chaty_default", CallSessionState.incoming)
        val fresh = resolveCallBundlePresentation("apple_ios", CallSessionState.incoming)
        assertEquals(CallBundleId.CHATY_DEFAULT, old.bundleId)
        assertEquals(CallBundleId.APPLE_IOS, fresh.bundleId)
        assertNotEquals(old.template, fresh.template)
        assertEquals("Immersive", old.bundleId.displayName)
        // The owner made Liquid Glass the Chaty default on Dec 24; apple_ios keeps its ID as the iOS design.
        assertEquals("iOS", fresh.bundleId.displayName)
        assertEquals("Chaty default", CallBundleId.LIQUID_GLASS.displayName)
        assertEquals("Default", CallBundleId.LIQUID_GLASS.badge)
    }
    @Test fun outgoingStatesNeverOfferAnswerOrPrematureTimer() {
        for (state in listOf(CallSessionState.initiating, CallSessionState.ringing, CallSessionState.connecting, CallSessionState.reconnecting)) {
            val spec = resolveCallBundlePresentation("google_phone_latest", state)
            assertFalse(spec.incoming)
            assertFalse(spec.showConnectedDuration)
            assertEquals(CallScreenTemplate.sheet, spec.template)
        }
    }
    @Test fun terminalStatesNeverExposeIncomingOrRunningDuration() {
        for (state in listOf(CallSessionState.failed, CallSessionState.busy, CallSessionState.missed, CallSessionState.declined, CallSessionState.ended, CallSessionState.idle)) {
            val spec = resolveCallBundlePresentation("apple_ios", state)
            assertFalse(spec.incoming)
            assertFalse(spec.showConnectedDuration)
        }
    }
    @Test fun tenDesignsAreOfferedAndEveryEarlierSavedIdStillResolves() {
        assertEquals(10, CallBundleId.all.size)
        assertEquals(CallBundleId.entries.toSet(), CallBundleId.all.toSet())
        assertEquals(10, CallBundleId.all.map { it.displayName }.toSet().size)
        for (id in listOf("chaty_default", "apple_ios", "samsung_one_ui", "google_phone_latest", "google_phone_classic", "vivo_iqoo",
            "azure_ring_vertical", "mono_chevron_dark", "nextcloud_talk", "liquid_glass")) assertEquals(id, CallBundleId.fromId(id).id)
    }
}
