package com.example.chat.data.api

import java.io.File
import org.json.JSONObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import okio.buffer

/** Media upload plane of the api branch's ApiBackendService.uploadMedia
 *  (lib/data/services/api_backend_service.dart:1569-1606): POST a single
 *  multipart 'file' part to {restApiBaseUrl}/chat/upload with Bearer auth and
 *  the x-tenant-id header, retry once against /api/v1/chat/upload when the
 *  primary path 404s, decode the 200 body as {data: {...}} (falling back to
 *  the bare body), and surface the server's detail/message on any other
 *  status. The service layer (chat_media_service.dart:80-166) owns picking,
 *  compression and attachment construction; this client is only the wire
 *  call, so it stays context-free and JVM-testable through the injected
 *  [Transport] seam exactly like ApiRealtimeClient's socket seam.
 */
class ApiMediaUploadClient(
    private val restApiBaseUrl: () -> String,
    private val tenantId: () -> String,
    private val token: () -> String?,
    private val transport: Transport = OkHttpTransport(),
    /** Waits between upload attempts; a seam so the retry loop is testable without sleeping. */
    private val pause: (Long) -> Unit = { millis -> Thread.sleep(millis) },
) {

    /** Minimal transport seam so the client is JVM-testable without OkHttp. */
    interface Transport {
        /** POSTs [fileBytes] as the multipart 'file' part and returns the
         *  status code plus decoded body text. */
        fun upload(
            url: String,
            authorization: String,
            tenantId: String,
            filename: String,
            fileBytes: ByteArray,
        ): Response
    }

    /** Optional progress-capable seam; existing JVM fakes remain source-compatible. */
    interface ProgressTransport : Transport {
        fun uploadWithProgress(
            url: String,
            authorization: String,
            tenantId: String,
            filename: String,
            fileBytes: ByteArray,
            onProgress: (transferred: Long, total: Long) -> Unit,
        ): Response
    }

    /** File-backed multipart path: never materializes a voice note/video in RAM. */
    interface FileProgressTransport : Transport {
        fun uploadFileWithProgress(
            url: String,
            authorization: String,
            tenantId: String,
            filename: String,
            file: File,
            onProgress: (transferred: Long, total: Long) -> Unit,
        ): Response
    }

    data class Response(val statusCode: Int, val body: String)

    class UploadException(message: String) : Exception(message)

    /** Exact port of ApiBackendService.uploadMedia using a streaming file body. */
    fun uploadMedia(file: File): Map<String, Any> = uploadMedia(file, { _, _ -> })

    fun uploadMedia(
        file: File,
        onProgress: (transferred: Long, total: Long) -> Unit,
        onRetry: (attempt: Int, maxAttempts: Int) -> Unit = { _, _ -> },
    ): Map<String, Any> {
        val bearer = token() ?: throw UploadException("Not authenticated")
        return uploadFile(file, bearer, restApiBaseUrl(), tenantId(), onProgress, onRetry = onRetry)
    }

    private fun uploadFile(
        file: File,
        bearer: String,
        baseUrl: String,
        requestTenantId: String,
        onProgress: (transferred: Long, total: Long) -> Unit,
        // Conversation the media belongs to, when the caller knows it. The streaming upload is
        // the path real media takes, so it needs the same ?room_id= the byte path sends; null
        // keeps the URL exactly as it was before this parameter existed.
        roomId: String? = null,
        checkScope: () -> Unit = {},
        onRetry: (attempt: Int, maxAttempts: Int) -> Unit = { _, _ -> },
    ): Map<String, Any> {
        if (!file.isFile || !file.canRead() || file.length() <= 0L) {
            throw UploadException("Selected media file is unavailable or empty.")
        }
        if (bearer.isBlank()) throw UploadException("Not authenticated")
        val base = baseUrl.trimEnd('/')
        val fileTransport = transport as? FileProgressTransport
            ?: throw UploadException("Streaming upload is unavailable; refusing to load the full file into memory.")
        val safeFilename = safeMultipartFilename(file.name)
        val response = try {
            // The query is built by uploadRoomQuery and applied inside sendFileWithRetry, which
            // owns URL construction so that every attempt carries it and no attempt can lose it.
            sendFileWithRetry(
                fileTransport, base, bearer, requestTenantId, safeFilename, file, onProgress,
                uploadRoomQuery(roomId), checkScope, onRetry,
            )
        } catch (error: ApiScopeChangedException) {
            throw error
        } catch (error: UploadException) {
            throw error
        } catch (error: Exception) {
            throw UploadException("Failed to stream media to custom backend: $error")
        }
        checkScope()
        return decodeResponse(response)
    }

    /** The one place the conversation scope is turned into a query string. Every upload
     *  attempt builds its URL from this value, so a retry cannot lose the scope and the
     *  primary and the /api/v1 fallback cannot disagree about it. Empty when the caller
     *  does not know the room. */
    private fun uploadRoomQuery(roomId: String?): String =
        roomId?.takeIf { it.isNotBlank() }
            ?.let { "?room_id=" + java.net.URLEncoder.encode(it, "UTF-8") }
            .orEmpty()

    /** One multipart POST, attempted again only when the previous attempt produced no HTTP
     *  response. [roomQuery] is applied to both the primary URL and the /api/v1 fallback on
     *  every attempt, so the scope of the upload is identical on a retry; nothing is cached
     *  between attempts except the file itself. [onProgress] restarts at zero on each attempt
     *  because the transport counts bytes per request, and [onRetry] is told before each new
     *  attempt so a caller that shows a bar can label the restart instead of leaving it
     *  looking stalled. */
    private fun sendFileWithRetry(
        fileTransport: FileProgressTransport,
        base: String,
        bearer: String,
        requestTenantId: String,
        safeFilename: String,
        file: File,
        onProgress: (transferred: Long, total: Long) -> Unit,
        roomQuery: String,
        checkScope: () -> Unit,
        onRetry: (attempt: Int, maxAttempts: Int) -> Unit,
    ): Response {
        var attempt = 0
        while (true) {
            attempt += 1
            checkScope()
            try {
                val primary = fileTransport.uploadFileWithProgress(
                    "$base/chat/upload$roomQuery", "Bearer $bearer", requestTenantId, safeFilename, file, onProgress,
                )
                checkScope()
                if (primary.statusCode != 404) return primary
                return fileTransport.uploadFileWithProgress(
                    "$base/api/v1/chat/upload$roomQuery", "Bearer $bearer", requestTenantId, safeFilename, file, onProgress,
                )
            } catch (scopeChanged: ApiScopeChangedException) {
                throw scopeChanged
            } catch (failure: java.io.IOException) {
                if (attempt >= UploadRetryPolicy.MAX_ATTEMPTS || !UploadRetryPolicy.retryable(failure)) throw failure
                onRetry(attempt + 1, UploadRetryPolicy.MAX_ATTEMPTS)
                pause(UploadRetryPolicy.backoffMillis(attempt))
            }
        }
    }

    private fun safeMultipartFilename(value: String): String {
        val sanitized = value.map { ch ->
            if (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '.' || ch == '_' || ch == '-') ch else '_'
        }.joinToString("").trim('.', '_')
        if (sanitized.isBlank()) return "upload.bin"
        if (sanitized.length <= 120) return sanitized
        val dot = sanitized.lastIndexOf('.')
        return if (dot in 1 until sanitized.length) {
            val ext = sanitized.substring(dot).take(15)
            val name = sanitized.substring(0, dot).take(120 - ext.length)
            "$name$ext"
        } else {
            sanitized.take(120)
        }
    }

    /** Account-scoped file upload uses the captured account credentials, never live getters. */
    fun uploadMedia(
        expectedScope: ApiAccountScope,
        isScopeCurrent: () -> Boolean,
        file: File,
        onProgress: (transferred: Long, total: Long) -> Unit,
        // Conversation the media belongs to; sent as ?room_id= so the server can
        // bind the stored file to its participants (audit CHATY-057).
        roomId: String? = null,
        onRetry: (attempt: Int, maxAttempts: Int) -> Unit = { _, _ -> },
    ): Map<String, Any> {
        if (!isScopeCurrent()) throw ApiScopeChangedException()
        val bearer = expectedScope.token?.takeIf { it.isNotBlank() && !expectedScope.userId.isNullOrBlank() }
            ?: throw UploadException("Not authenticated")
        val result = uploadFile(
            file = file,
            bearer = bearer,
            baseUrl = expectedScope.baseUrl,
            requestTenantId = expectedScope.tenantId,
            onProgress = onProgress,
            roomId = roomId,
            checkScope = { if (!isScopeCurrent()) throw ApiScopeChangedException() },
            onRetry = onRetry,
        )
        if (!isScopeCurrent()) throw ApiScopeChangedException()
        return result
    }

    /** Byte-array form for callers that already hold the payload. */
    fun uploadMedia(
        filename: String,
        bytes: ByteArray,
        onProgress: ((transferred: Long, total: Long) -> Unit)? = null,
    ): Map<String, Any> {
        val bearer = token() ?: throw UploadException("Not authenticated")
        return uploadBytes(filename, bytes, bearer, restApiBaseUrl(), tenantId(), onProgress)
    }

    private fun uploadBytes(
        filename: String,
        bytes: ByteArray,
        bearer: String,
        baseUrl: String,
        requestTenantId: String,
        onProgress: ((transferred: Long, total: Long) -> Unit)?,
        roomId: String? = null,
        checkScope: () -> Unit = {},
    ): Map<String, Any> {
        if (bearer.isBlank()) throw UploadException("Not authenticated")
        if (bytes.isEmpty()) throw UploadException("Selected media file is unavailable or empty.")
        val base = baseUrl.trimEnd('/')
        val safeFilename = safeMultipartFilename(filename)
        val response: Response = try {
            fun send(url: String): Response =
                if (onProgress != null && transport is ProgressTransport) {
                    transport.uploadWithProgress(url, "Bearer $bearer", requestTenantId, safeFilename, bytes, onProgress)
                } else {
                    transport.upload(url, "Bearer $bearer", requestTenantId, safeFilename, bytes)
                }
            // Conversation scope travels as a query parameter, not a multipart
            // part: the request body and its assembly are unchanged (audit
            // CHATY-057). A server that does not know the field ignores it.
            val roomQuery = roomId?.takeIf { it.isNotBlank() }
                ?.let { "?room_id=" + java.net.URLEncoder.encode(it, "UTF-8") }
                .orEmpty()
            checkScope()
            val primary = send("$base/chat/upload$roomQuery")
            checkScope()
            if (primary.statusCode == 404) send("$base/api/v1/chat/upload$roomQuery") else primary
        } catch (error: ApiScopeChangedException) {
            throw error
        } catch (error: UploadException) {
            throw error
        } catch (error: Exception) {
            throw UploadException("Failed to connect to upload server: $error")
        }
        checkScope()
        return decodeResponse(response)
    }

    /**
     * Account-scoped byte upload uses the captured account credentials and
     * refuses to return an attachment reference if the account changed.
     */
    fun uploadMedia(
        expectedScope: ApiAccountScope,
        isScopeCurrent: () -> Boolean,
        filename: String,
        bytes: ByteArray,
        onProgress: ((transferred: Long, total: Long) -> Unit)? = null,
        // Conversation the media belongs to; sent as ?room_id= so the server can
        // bind the stored file to its participants (audit CHATY-057).
        roomId: String? = null,
    ): Map<String, Any> {
        if (!isScopeCurrent()) throw ApiScopeChangedException()
        val bearer = expectedScope.token?.takeIf { it.isNotBlank() && !expectedScope.userId.isNullOrBlank() }
            ?: throw UploadException("Not authenticated")
        val result = uploadBytes(filename, bytes, bearer, expectedScope.baseUrl, expectedScope.tenantId, onProgress, roomId) {
            if (!isScopeCurrent()) throw ApiScopeChangedException()
        }
        if (!isScopeCurrent()) throw ApiScopeChangedException()
        return result
    }

    /**
     * Parses both supported server envelopes: {data:{...}} and the legacy
     * top-level object. Never returns a partial success object for malformed
     * or non-2xx responses.
     */
    private fun decodeResponse(response: Response): Map<String, Any> {
        val root = runCatching { org.json.JSONObject(response.body) }.getOrNull()
        if (response.statusCode !in 200..299) {
            val detail = ApiErrorDetail.readable(response.body) ?: root?.let { json ->
                json.optString("message").takeIf { it.isNotBlank() }
                    ?: json.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: json.optString("error").takeIf { it.isNotBlank() }
            }
            throw UploadException(detail ?: "Failed to upload media (${response.statusCode})")
        }
        val payload = root?.let { json ->
            if (json.has("data") && !json.isNull("data")) {
                json.optJSONObject("data")
            } else json
        } ?: throw UploadException("Upload response did not contain a media object.")

        return ApiChatClient.deepMap(payload)
            .mapNotNull { (key, value) -> value?.let { key to it } }
            .toMap()
    }

    /** Device transport over OkHttp, mirroring http.MultipartRequest: one
     *  'file' part, Bearer + x-tenant-id headers, no extra fields. */
    class OkHttpTransport : ProgressTransport, FileProgressTransport {
        private val client = com.example.chat.data.api.ChatyOkHttp.shared

        override fun upload(
            url: String,
            authorization: String,
            tenantId: String,
            filename: String,
            fileBytes: ByteArray,
        ): Response = uploadWithProgress(url, authorization, tenantId, filename, fileBytes) { _, _ -> }

        override fun uploadFileWithProgress(
            url: String,
            authorization: String,
            tenantId: String,
            filename: String,
            file: File,
            onProgress: (Long, Long) -> Unit,
        ): Response {
            val mime = when (filename.substringAfterLast('.', "").lowercase()) {
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                "gif" -> "image/gif"
                "mp4" -> "video/mp4"
                "m4a" -> "audio/mp4"
                "mp3" -> "audio/mpeg"
                "pdf" -> "application/pdf"
                else -> "application/octet-stream"
            }
            val fileBody = file.asRequestBody(mime.toMediaType())
            val multipart = okhttp3.MultipartBody.Builder()
                .setType(okhttp3.MultipartBody.FORM)
                .addFormDataPart("file", filename, fileBody)
                .build()
            val total = multipart.contentLength()
            val body = object : okhttp3.RequestBody() {
                override fun contentType() = multipart.contentType()
                override fun contentLength() = total
                override fun writeTo(sink: okio.BufferedSink) {
                    var transferred = 0L
                    val forwarding = object : okio.ForwardingSink(sink) {
                        override fun write(source: okio.Buffer, byteCount: Long) {
                            super.write(source, byteCount)
                            transferred += byteCount
                            onProgress(transferred, total)
                        }
                    }
                    val buffered = forwarding.buffer()
                    multipart.writeTo(buffered)
                    buffered.flush()
                }
            }
            val request = okhttp3.Request.Builder()
                .url(url)
                .header("Authorization", authorization)
                .header("x-tenant-id", tenantId)
                .post(body)
                .build()
            client.newCall(request).execute().use { resp ->
                return Response(resp.code, resp.body?.string() ?: "")
            }
        }

        override fun uploadWithProgress(
            url: String,
            authorization: String,
            tenantId: String,
            filename: String,
            fileBytes: ByteArray,
            onProgress: (Long, Long) -> Unit,
        ): Response {
            val mime = when (filename.substringAfterLast('.', "").lowercase()) {
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                "gif" -> "image/gif"
                "mp4" -> "video/mp4"
                "m4a" -> "audio/mp4"
                "mp3" -> "audio/mpeg"
                "pdf" -> "application/pdf"
                else -> "application/octet-stream"
            }
            val multipart = okhttp3.MultipartBody.Builder()
                .setType(okhttp3.MultipartBody.FORM)
                .addFormDataPart("file", filename, okhttp3.RequestBody.create(mime.toMediaType(), fileBytes))
                .build()
            val total = multipart.contentLength()
            val body = object : okhttp3.RequestBody() {
                override fun contentType() = multipart.contentType()
                override fun contentLength() = total
                override fun writeTo(sink: okio.BufferedSink) {
                    var transferred = 0L
                    val forwarding = object : okio.ForwardingSink(sink) {
                        override fun write(source: okio.Buffer, byteCount: Long) {
                            super.write(source, byteCount)
                            transferred += byteCount
                            onProgress(transferred, total)
                        }
                    }
                    val buffered = forwarding.buffer()
                    multipart.writeTo(buffered)
                    buffered.flush()
                }
            }
            val request = okhttp3.Request.Builder()
                .url(url)
                .header("Authorization", authorization)
                .header("x-tenant-id", tenantId)
                .post(body)
                .build()
            client.newCall(request).execute().use { resp ->
                return Response(resp.code, resp.body?.string() ?: "")
            }
        }
    }
}
