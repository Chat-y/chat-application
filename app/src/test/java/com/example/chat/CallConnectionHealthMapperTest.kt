package com.example.chat

import com.example.chat.data.services.CallConnectionHealthMapper
import com.example.chat.data.services.CallConnectionHealthText
import com.example.chat.data.services.CallMediaPath
import com.example.chat.data.services.CallRtcStat
import com.example.chat.data.services.CallVideoFormat
import java.math.BigInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallConnectionHealthMapperTest {
    private fun report(
        t: Double, sent: Long, received: Long, lost: Long = 0, got: Long = 1000,
        localType: String = "host", remoteType: String = "srflx",
    ) = listOf(
        CallRtcStat("T1", "transport", t, mapOf(
            "selectedCandidatePairId" to "CP1",
            // Unsigned 64-bit counters arrive as BigInteger.
            "bytesSent" to BigInteger.valueOf(sent), "bytesReceived" to BigInteger.valueOf(received),
        )),
        CallRtcStat("CP1", "candidate-pair", t, mapOf(
            "localCandidateId" to "L1", "remoteCandidateId" to "R1", "currentRoundTripTime" to 0.084, "state" to "succeeded",
        )),
        CallRtcStat("L1", "local-candidate", t, mapOf("candidateType" to localType, "protocol" to "udp")),
        CallRtcStat("R1", "remote-candidate", t, mapOf("candidateType" to remoteType, "protocol" to "udp")),
        CallRtcStat("IA", "inbound-rtp", t, mapOf("kind" to "audio", "packetsLost" to lost, "packetsReceived" to got,
            "jitter" to 0.012, "codecId" to "C1")),
        CallRtcStat("IV", "inbound-rtp", t, mapOf("kind" to "video", "packetsLost" to 0, "packetsReceived" to 0L,
            "frameWidth" to 1280L, "frameHeight" to 720L, "framesPerSecond" to 29.6, "codecId" to "C2")),
        CallRtcStat("OV", "outbound-rtp", t, mapOf("kind" to "video", "frameWidth" to 640L, "frameHeight" to 480L, "framesPerSecond" to 24.0, "codecId" to "C2")),
        CallRtcStat("RI", "remote-inbound-rtp", t, mapOf("kind" to "video", "fractionLost" to 0.02)),
        CallRtcStat("C1", "codec", t, mapOf("mimeType" to "audio/opus")),
        CallRtcStat("C2", "codec", t, mapOf("mimeType" to "video/VP8")),
    )

    @Test fun kbpsComesFromTheBytesBetweenTwoReports() {
        val first = report(t = 1_000_000.0, sent = 100_000, received = 200_000)
        // One second later: 40 000 bytes more sent (320 kbps), 125 000 more received (1000 kbps).
        val second = report(t = 2_000_000.0, sent = 140_000, received = 325_000)
        val health = CallConnectionHealthMapper.map(second, first)
        assertEquals(320, health.sendKbps)
        assertEquals(1000, health.receiveKbps)
        assertEquals(140_000L, health.sentBytes)
        assertEquals(325_000L, health.receivedBytes)
    }

    @Test fun firstReportHasTotalsButNoRateYet() {
        val health = CallConnectionHealthMapper.map(report(1_000_000.0, 5_000, 6_000), null)
        assertNull(health.sendKbps)
        assertNull(health.receiveKbps)
        assertEquals(5_000L, health.sentBytes)
        assertEquals("Measuring…", CallConnectionHealthText.rate(health.sendKbps))
    }

    @Test fun roundTripJitterCodecsAndVideo() {
        val health = CallConnectionHealthMapper.map(report(1_000_000.0, 1, 1), null)
        assertEquals(84, health.roundTripMs)
        assertEquals(12, health.jitterMs)
        assertEquals("Opus", health.audioCodec)
        assertEquals("VP8", health.videoCodec)
        assertEquals(CallVideoFormat(1280, 720, 30), health.receivedVideo)
        assertEquals(CallVideoFormat(640, 480, 24), health.sentVideo)
        assertEquals("1280 × 720 · 30 fps", CallConnectionHealthText.video(health.receivedVideo))
        assertEquals(2.0, health.outgoingLossPercent!!, 0.0001)
        assertEquals("UDP", health.protocol)
    }

    @Test fun lossUsesTheLastSecondWhenAnEarlierReportExists() {
        val first = report(1_000_000.0, 1, 1, lost = 10, got = 990)
        val second = report(2_000_000.0, 2, 2, lost = 15, got = 1085) // 5 lost of 100 in the last second
        assertEquals(5.0, CallConnectionHealthMapper.map(second, first).incomingLossPercent!!, 0.0001)
        assertEquals(1.0, CallConnectionHealthMapper.map(first, null).incomingLossPercent!!, 0.0001)
        assertEquals("5.0%", CallConnectionHealthText.loss(5.0))
        assertEquals("Under 0.1%", CallConnectionHealthText.loss(0.04))
        assertEquals("0.0%", CallConnectionHealthText.loss(0.0))
        assertEquals("—", CallConnectionHealthText.loss(null))
    }

    @Test fun directOrRelayedFromTheSelectedCandidates() {
        assertEquals(CallMediaPath.direct, CallConnectionHealthMapper.map(report(1.0, 1, 1), null).path)
        assertEquals(CallMediaPath.relayed, CallConnectionHealthMapper.map(report(1.0, 1, 1, localType = "relay"), null).path)
        assertEquals(CallMediaPath.relayed, CallConnectionHealthMapper.map(report(1.0, 1, 1, remoteType = "relay"), null).path)
        assertEquals(CallMediaPath.unknown, CallConnectionHealthMapper.map(emptyList(), null).path)
        assertEquals("Relayed through the server", CallConnectionHealthText.path(CallMediaPath.relayed))
        assertEquals("Direct, phone to phone", CallConnectionHealthText.path(CallMediaPath.direct))
    }

    @Test fun withoutATransportEntryTheRtpCountersAreSummed() {
        val stats = listOf(
            CallRtcStat("OA", "outbound-rtp", 1.0, mapOf("kind" to "audio", "bytesSent" to 1_000L, "headerBytesSent" to 200L)),
            CallRtcStat("OV", "outbound-rtp", 1.0, mapOf("kind" to "video", "bytesSent" to 3_000L, "headerBytesSent" to 300L)),
            CallRtcStat("IA", "inbound-rtp", 1.0, mapOf("kind" to "audio", "bytesReceived" to "2500")),
        )
        val health = CallConnectionHealthMapper.map(stats, null)
        assertEquals(4_500L, health.sentBytes)
        assertEquals(2_500L, health.receivedBytes)
    }

    @Test fun ratesAndTotalsReadPlainly() {
        assertEquals("320 kbps", CallConnectionHealthText.rate(320))
        assertEquals("1.5 Mbps", CallConnectionHealthText.rate(1500))
        assertEquals("0.50 MB", CallConnectionHealthText.total(512L * 1024))
        assertEquals("12.0 MB", CallConnectionHealthText.total(12L * 1024 * 1024))
        assertEquals("250 MB", CallConnectionHealthText.total(250L * 1024 * 1024))
        assertEquals("1.50 GB", CallConnectionHealthText.total(1536L * 1024 * 1024))
        assertEquals("84 ms", CallConnectionHealthText.millis(84))
    }
}
