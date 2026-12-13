package com.example.chat.data.api

/** Optional response metadata; existing status/body clients keep their unchanged contract. */
data class ApiHeaderResponse(
    val code: Int,
    val body: String,
    val etag: String?,
    val retryAfter: String? = null,
    /** 13 Dec 2026: X-Next-Cursor. Cursor for the next OLDER message page; null when the
     *  server has nothing older, or when this response is not a paged history page. */
    val nextCursor: String? = null,
    /** 13 Dec 2026: X-Latest-Cursor. Position of the NEWEST message in this page, used to
     *  bootstrap after_cursor catch-up. */
    val latestCursor: String? = null,
)
interface ApiHeaderHttpTransport : ApiHttpTransport {
    fun executeWithHeaders(method: String, url: String, headers: Map<String, String>, body: String?): ApiHeaderResponse
}
