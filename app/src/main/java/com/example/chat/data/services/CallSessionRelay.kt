package com.example.chat.data.services

import java.io.DataInputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.CRC32
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Call sessions (owner, 2026-12-28): calls between phones on different networks failed because no relay on the
 * internet could carry them. The backend now holds a session for each call, reached over the same address the app
 * uses for chat. This class is the phone's half: a small TURN server on 127.0.0.1 that WebRTC uses like any relay.
 * Every packet WebRTC sends to the other phone's relay address is carried through the session socket, and packets
 * from the other phone come back the same way. WebRTC keeps its own end-to-end encryption (DTLS-SRTP), echo
 * cancellation, jitter buffer and quality control for voice and video, so the server only carries ciphertext.
 *
 * Relay addresses are made up and only mean something inside one session: the caller's are 10.200.1.x and the
 * callee's 10.200.2.x. A packet goes through the session only when it is addressed to the other side's range.
 */
class CallSessionRelay(
    private val isCaller: Boolean,
    /** Sends one frame to the other phone through the session; false when the socket is gone. */
    private val sendFrame: (ByteArray) -> Boolean,
) {
    val username = "chaty-session"
    val password: String = ByteArray(18).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    private val realm = "chaty"
    private val nonce = ByteArray(12).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    private val key: ByteArray = MessageDigest.getInstance("MD5").digest("$username:$realm:$password".toByteArray())
    private val myRange = if (isCaller) 1 else 2
    private val peerRange = if (isCaller) 2 else 1
    private val nextAllocation = AtomicInteger(1)
    private val allocations = ConcurrentHashMap<Long, Allocation>()
    @Volatile private var server: ServerSocket? = null
    @Volatile private var closed = false

    /** The ICE server WebRTC should use, or null before [start]. */
    fun iceServer(): Map<String, Any?>? = server?.let {
        mapOf("urls" to listOf("turn:127.0.0.1:${it.localPort}?transport=tcp"), "username" to username, "credential" to password)
    }

    fun start(): Int {
        val socket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        server = socket
        Thread({
            while (!closed) {
                val client = try { socket.accept() } catch (_: Exception) { break }
                Thread({ serve(client) }, "chaty-relay-conn").apply { isDaemon = true }.start()
            }
        }, "chaty-relay-accept").apply { isDaemon = true }.start()
        return socket.localPort
    }

    fun close() {
        closed = true
        runCatching { server?.close() }
        allocations.values.forEach { runCatching { it.socket.close() } }
        allocations.clear()
    }

    /** A frame from the other phone: [dst ip 4][dst port 2][src ip 4][src port 2][packet]. */
    fun onFrame(frame: ByteArray) {
        if (frame.size < 12) return
        val dst = addressKey(frame, 0)
        val src = addressKey(frame, 6)
        if (rangeOf(src) != peerRange) return
        val allocation = allocations[dst] ?: return
        allocation.deliver(src, frame.copyOfRange(12, frame.size))
    }

    private inner class Allocation(val socket: Socket, val relay: Long) {
        private val out: OutputStream = socket.getOutputStream()
        val channels = ConcurrentHashMap<Int, Long>()
        val channelFor = ConcurrentHashMap<Long, Int>()

        @Synchronized fun write(bytes: ByteArray) {
            out.write(bytes)
            val pad = (4 - bytes.size % 4) % 4
            if (pad > 0) out.write(ByteArray(pad))
            out.flush()
        }

        fun deliver(from: Long, data: ByteArray) {
            val channel = channelFor[from]
            runCatching {
                if (channel != null) {
                    val b = ByteBuffer.allocate(4 + data.size)
                    b.putShort(channel.toShort()); b.putShort(data.size.toShort()); b.put(data)
                    write(b.array())
                } else {
                    val msg = Stun(0x0017, ByteArray(12).also { SecureRandom().nextBytes(it) })
                    msg.addAddress(ATTR_XOR_PEER_ADDRESS, from)
                    msg.add(ATTR_DATA, data)
                    write(msg.encode(null))
                }
            }
        }

        fun forward(to: Long, data: ByteArray) {
            if (rangeOf(to) != peerRange) return
            val frame = ByteBuffer.allocate(12 + data.size)
            putAddress(frame, to); putAddress(frame, relay); frame.put(data)
            sendFrame(frame.array())
        }
    }

    private fun serve(socket: Socket) {
        socket.tcpNoDelay = true
        val input = DataInputStream(socket.getInputStream())
        var allocation: Allocation? = null
        val plain = PlainWriter(socket.getOutputStream())
        try {
            while (!closed) {
                val head = ByteArray(4)
                input.readFully(head)
                val first = head[0].toInt() and 0xFF
                val length = ((head[2].toInt() and 0xFF) shl 8) or (head[3].toInt() and 0xFF)
                if (first in 0x40..0x7F) {
                    val body = ByteArray(length)
                    input.readFully(body)
                    val pad = (4 - length % 4) % 4
                    if (pad > 0) input.readFully(ByteArray(pad))
                    val channel = ((head[0].toInt() and 0xFF) shl 8) or (head[1].toInt() and 0xFF)
                    val a = allocation ?: continue
                    a.channels[channel]?.let { peer -> a.forward(peer, body) }
                    continue
                }
                val rest = ByteArray(16 + length)
                input.readFully(rest)
                val raw = head + rest
                val request = Stun.decode(raw) ?: continue
                // Security review 2026-12-28 (A5): any app on the phone can reach 127.0.0.1, so every request that
                // creates or changes relay state must carry a MESSAGE-INTEGRITY made with this call's random password.
                // Unsigned or wrongly signed requests are dropped; Binding stays open as in TURN.
                val signed = request.type != 0x0001 && request.has(ATTR_MESSAGE_INTEGRITY)
                if (signed && !Stun.integrityValid(raw, key)) continue
                val writer: (ByteArray) -> Unit = { bytes -> allocation?.write(bytes) ?: plain.write(bytes) }
                when (request.type) {
                    0x0001 -> { // Binding
                        val reply = Stun(0x0101, request.txid)
                        reply.addAddress(ATTR_XOR_MAPPED_ADDRESS, encodeAddress(127, 0, 0, 1, socket.port))
                        writer(reply.encode(null))
                    }
                    0x0003 -> { // Allocate
                        if (!signed) {
                            val reply = Stun(0x0113, request.txid)
                            reply.add(ATTR_ERROR_CODE, byteArrayOf(0, 0, 4, 1) + "Unauthorized".toByteArray())
                            reply.add(ATTR_REALM, realm.toByteArray())
                            reply.add(ATTR_NONCE, nonce.toByteArray())
                            writer(reply.encode(null))
                        } else {
                            val current = allocation ?: run {
                                val n = nextAllocation.getAndIncrement().coerceAtMost(250)
                                val relay = encodeAddress(10, 200, myRange, n, 50000 + n)
                                Allocation(socket, relay).also { allocations[relay] = it; allocation = it }
                            }
                            val reply = Stun(0x0103, request.txid)
                            reply.addAddress(ATTR_XOR_RELAYED_ADDRESS, current.relay)
                            reply.addAddress(ATTR_XOR_MAPPED_ADDRESS, encodeAddress(10, 201, myRange, 1, 40000))
                            reply.add(ATTR_LIFETIME, int32(600))
                            current.write(reply.encode(key))
                        }
                    }
                    0x0004 -> { // Refresh
                        if (!signed || allocation == null) continue
                        val reply = Stun(0x0104, request.txid)
                        reply.add(ATTR_LIFETIME, request.get(ATTR_LIFETIME) ?: int32(600))
                        writer(reply.encode(key))
                    }
                    0x0008 -> { // CreatePermission
                        if (!signed || allocation == null) continue
                        writer(Stun(0x0108, request.txid).encode(key))
                    }
                    0x0009 -> { // ChannelBind
                        if (!signed) continue
                        val a = allocation
                        val channelBytes = request.get(ATTR_CHANNEL_NUMBER)
                        val peer = request.address(ATTR_XOR_PEER_ADDRESS)
                        if (a != null && channelBytes != null && channelBytes.size >= 2 && peer != null) {
                            val channel = ((channelBytes[0].toInt() and 0xFF) shl 8) or (channelBytes[1].toInt() and 0xFF)
                            a.channels[channel] = peer
                            a.channelFor[peer] = channel
                        }
                        writer(Stun(0x0109, request.txid).encode(key))
                    }
                    0x0016 -> { // Send indication
                        val a = allocation ?: continue
                        val peer = request.address(ATTR_XOR_PEER_ADDRESS) ?: continue
                        val data = request.get(ATTR_DATA) ?: continue
                        a.forward(peer, data)
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            allocation?.let { allocations.remove(it.relay) }
            runCatching { socket.close() }
        }
    }

    private class PlainWriter(private val out: OutputStream) {
        @Synchronized fun write(bytes: ByteArray) { out.write(bytes); out.flush() }
    }

    private fun rangeOf(address: Long): Int {
        val ip = (address ushr 16).toInt()
        val a = (ip ushr 24) and 0xFF
        val b = (ip ushr 16) and 0xFF
        return if (a == 10 && b == 200) (ip ushr 8) and 0xFF else -1
    }

    /** One STUN message: a type, a transaction id and attributes in order. */
    internal class Stun(val type: Int, val txid: ByteArray) {
        val attributes = mutableListOf<Pair<Int, ByteArray>>()
        fun add(attr: Int, value: ByteArray) { attributes.add(attr to value) }
        fun get(attr: Int): ByteArray? = attributes.firstOrNull { it.first == attr }?.second
        fun has(attr: Int) = attributes.any { it.first == attr }
        fun addAddress(attr: Int, address: Long) {
            val ip = (address ushr 16).toInt()
            val port = (address and 0xFFFF).toInt()
            val b = ByteBuffer.allocate(8)
            b.put(0); b.put(1); b.putShort((port xor 0x2112).toShort()); b.putInt(ip xor MAGIC)
            add(attr, b.array())
        }
        fun address(attr: Int): Long? {
            val v = get(attr) ?: return null
            if (v.size < 8 || v[1].toInt() != 1) return null
            val b = ByteBuffer.wrap(v)
            b.get(); b.get()
            val port = (b.short.toInt() and 0xFFFF) xor 0x2112
            val ip = b.int xor MAGIC
            return ((ip.toLong() and 0xFFFFFFFFL) shl 16) or port.toLong()
        }

        /** With [key], adds MESSAGE-INTEGRITY and FINGERPRINT, as WebRTC checks on authenticated replies. */
        fun encode(key: ByteArray?): ByteArray {
            val body = java.io.ByteArrayOutputStream()
            for ((attr, value) in attributes) writeAttr(body, attr, value)
            var bytes = header(body.size()) + body.toByteArray()
            if (key != null) {
                val withMi = header(body.size() + 24) + body.toByteArray()
                val mac = Mac.getInstance("HmacSHA1").apply { init(SecretKeySpec(key, "HmacSHA1")) }.doFinal(withMi)
                val b2 = java.io.ByteArrayOutputStream(); b2.write(body.toByteArray()); writeAttr(b2, ATTR_MESSAGE_INTEGRITY, mac)
                bytes = header(b2.size()) + b2.toByteArray()
                val forCrc = header(b2.size() + 8) + b2.toByteArray()
                val crc = CRC32().apply { update(forCrc) }.value.toInt() xor 0x5354554e
                writeAttr(b2, ATTR_FINGERPRINT, int32(crc))
                bytes = header(b2.size()) + b2.toByteArray()
            }
            return bytes
        }

        private fun header(length: Int): ByteArray {
            val b = ByteBuffer.allocate(20)
            b.putShort(type.toShort()); b.putShort(length.toShort()); b.putInt(MAGIC); b.put(txid)
            return b.array()
        }

        private fun writeAttr(out: java.io.ByteArrayOutputStream, attr: Int, value: ByteArray) {
            out.write(attr ushr 8); out.write(attr and 0xFF)
            out.write(value.size ushr 8); out.write(value.size and 0xFF)
            out.write(value)
            repeat((4 - value.size % 4) % 4) { out.write(0) }
        }

        companion object {
            /** True when [raw] holds a MESSAGE-INTEGRITY (HMAC-SHA1, RFC 5389 section 15.4) that matches [key]. */
            fun integrityValid(raw: ByteArray, key: ByteArray): Boolean {
                if (raw.size < 20) return false
                val length = ((raw[2].toInt() and 0xFF) shl 8) or (raw[3].toInt() and 0xFF)
                val end = minOf(raw.size, 20 + length)
                var offset = 20
                while (offset + 4 <= end) {
                    val attr = ((raw[offset].toInt() and 0xFF) shl 8) or (raw[offset + 1].toInt() and 0xFF)
                    val size = ((raw[offset + 2].toInt() and 0xFF) shl 8) or (raw[offset + 3].toInt() and 0xFF)
                    if (offset + 4 + size > end) return false
                    if (attr == ATTR_MESSAGE_INTEGRITY) {
                        if (size != 20) return false
                        val header = raw.copyOfRange(0, 20)
                        val signedLength = offset - 20 + 24
                        header[2] = (signedLength ushr 8).toByte(); header[3] = (signedLength and 0xFF).toByte()
                        val mac = Mac.getInstance("HmacSHA1").apply { init(SecretKeySpec(key, "HmacSHA1")) }
                        mac.update(header); mac.update(raw, 20, offset - 20)
                        return MessageDigest.isEqual(mac.doFinal(), raw.copyOfRange(offset + 4, offset + 24))
                    }
                    offset += 4 + size + (4 - size % 4) % 4
                }
                return false
            }

            fun decode(raw: ByteArray): Stun? {
                if (raw.size < 20) return null
                val b = ByteBuffer.wrap(raw)
                val type = b.short.toInt() and 0xFFFF
                val length = b.short.toInt() and 0xFFFF
                if (b.int != MAGIC || raw.size < 20 + length) return null
                val txid = ByteArray(12).also { b.get(it) }
                val msg = Stun(type, txid)
                var offset = 20
                while (offset + 4 <= 20 + length) {
                    val attr = ((raw[offset].toInt() and 0xFF) shl 8) or (raw[offset + 1].toInt() and 0xFF)
                    val size = ((raw[offset + 2].toInt() and 0xFF) shl 8) or (raw[offset + 3].toInt() and 0xFF)
                    if (offset + 4 + size > raw.size) break
                    msg.add(attr, raw.copyOfRange(offset + 4, offset + 4 + size))
                    offset += 4 + size + (4 - size % 4) % 4
                }
                return msg
            }
        }
    }

    companion object {
        const val MAGIC = 0x2112A442
        const val ATTR_XOR_MAPPED_ADDRESS = 0x0020
        const val ATTR_XOR_RELAYED_ADDRESS = 0x0016
        const val ATTR_XOR_PEER_ADDRESS = 0x0012
        const val ATTR_LIFETIME = 0x000D
        const val ATTR_DATA = 0x0013
        const val ATTR_CHANNEL_NUMBER = 0x000C
        const val ATTR_ERROR_CODE = 0x0009
        const val ATTR_REALM = 0x0014
        const val ATTR_NONCE = 0x0015
        const val ATTR_MESSAGE_INTEGRITY = 0x0008
        const val ATTR_FINGERPRINT = 0x8028

        fun int32(v: Int): ByteArray = ByteBuffer.allocate(4).putInt(v).array()
        fun encodeAddress(a: Int, b: Int, c: Int, d: Int, port: Int): Long =
            (((a.toLong() shl 24) or (b.toLong() shl 16) or (c.toLong() shl 8) or d.toLong()) shl 16) or port.toLong()
        private fun addressKey(frame: ByteArray, at: Int): Long {
            val b = ByteBuffer.wrap(frame, at, 6)
            val ip = b.int.toLong() and 0xFFFFFFFFL
            val port = b.short.toLong() and 0xFFFF
            return (ip shl 16) or port
        }
        private fun putAddress(b: ByteBuffer, address: Long) {
            b.putInt((address ushr 16).toInt()); b.putShort((address and 0xFFFF).toInt().toShort())
        }
    }
}
