package com.example.chat.data.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpusResilienceTest {
    private val base = listOf(
        "v=0", "m=audio 9 UDP/TLS/RTP/SAVPF 111 63", "a=rtpmap:111 opus/48000/2",
        "a=fmtp:111 minptime=10;useinbandfec=1", "a=rtpmap:63 red/48000/2", "",
    ).joinToString("\r\n")

    @Test fun addsDtxAndMonoAndKeepsExisting() {
        val out = OpusResilience.apply(base)
        val fmtp = out.split("\r\n").first { it.startsWith("a=fmtp:111 ") }
        assertTrue(fmtp.contains("minptime=10"))
        assertTrue(fmtp.contains("useinbandfec=1"))
        assertTrue(fmtp.contains("usedtx=1"))
        assertTrue(fmtp.contains("stereo=0"))
        assertEquals(base.split("\r\n").size, out.split("\r\n").size)
    }

    @Test fun addsFmtpWhenMissing() {
        val sdp = base.replace("a=fmtp:111 minptime=10;useinbandfec=1\r\n", "")
        val out = OpusResilience.apply(sdp)
        assertTrue(out.contains("a=fmtp:111 useinbandfec=1;usedtx=1"))
    }

    @Test fun leavesSdpWithoutOpusAlone() {
        val sdp = "v=0\r\nm=audio 9 RTP 0\r\na=rtpmap:0 PCMU/8000\r\n"
        assertEquals(sdp, OpusResilience.apply(sdp))
    }
}
