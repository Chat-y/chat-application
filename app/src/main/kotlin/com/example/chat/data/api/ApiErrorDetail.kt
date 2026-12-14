package com.example.chat.data.api

import org.json.JSONArray
import org.json.JSONObject

/** The server's `detail` field as a sentence a person can read.
 *
 *  FastAPI answers a simple refusal with a string, a coded conflict with an
 *  object ({"code": "IDEMPOTENCY_CONFLICT", "message": ...}) and a validation
 *  error with an array of {loc, msg, type}. Reading it with `optString` turned
 *  the last two into raw JSON in the snackbar, so a 409 showed
 *  {"code":"IDEMPOTENCY_CONFLICT",...} to the user. */
internal object ApiErrorDetail {
    fun readable(body: String, maxItems: Int = 3): String? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val detail = root.opt("detail") ?: return null
        val text = when (detail) {
            is String -> detail
            is JSONObject -> detail.optString("message").ifBlank { detail.optString("code") }
            is JSONArray -> (0 until minOf(detail.length(), maxItems)).mapNotNull { index ->
                when (val item = detail.opt(index)) {
                    is JSONObject -> item.optString("msg").ifBlank { item.optString("message") }
                    is String -> item
                    else -> null
                }?.takeIf { it.isNotBlank() }
            }.joinToString("; ")
            else -> ""
        }
        return text.trim().ifBlank { null }
    }
}
