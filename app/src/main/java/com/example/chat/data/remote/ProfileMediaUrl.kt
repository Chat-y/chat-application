package com.example.chat.data.remote

import java.net.URI
import java.util.Locale

/** Resolve server-relative media references without turning them into device file paths.
 * Does not fetch, rewrite query strings, or claim that the resulting image is reachable. */
object ProfileMediaUrl {
    fun form(raw: String?): String {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value.equals("null", ignoreCase = true)) return "missing"
        return try {
            val uri = URI(value)
            when {
                uri.scheme != null -> if (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) "absolute-http" else "non-http"
                value.startsWith("//") -> "network-relative"
                value.startsWith("/") -> "root-relative"
                else -> "path-relative"
            }
        } catch (_: Exception) { "malformed" }
    }

    fun resolve(raw: String?, apiBase: String): String? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", true) } ?: return null
        return try {
            val supplied = URI(value)
            // A bare query/fragment is not a media reference.
            if (supplied.scheme == null && supplied.rawAuthority == null && supplied.rawPath.isNullOrBlank()) return null
            // Owner, 2026-12-25: profile photos saved by a server whose public address was left at localhost (or an
            // internal address) pointed at a host the phone cannot reach, so Home showed letters only. Such an
            // address now loads from the server this account is signed in to, keeping its path.
            val internalHost = supplied.isAbsolute && (supplied.host?.lowercase(Locale.ROOT)?.let { h ->
                h == "localhost" || h == "127.0.0.1" || h == "0.0.0.0" || h == "10.0.2.2" || h.startsWith("192.168.") || h.startsWith("10.") ||
                    Regex("^172\\.(1[6-9]|2\\d|3[01])\\.").containsMatchIn(h)
            } == true) && supplied.rawPath?.startsWith("/uploads/") == true
            val apiHost = runCatching { URI(apiBase.trim()).host?.lowercase(Locale.ROOT) }.getOrNull()
            val apiScheme = runCatching { URI(apiBase.trim()).scheme?.lowercase(Locale.ROOT) }.getOrNull()
            // Owner, 2026-12-28: photos still showed letters on Home after the server update. A photo address saved
            // with the server's own name over plain http (Android refuses unencrypted image loads) or under another
            // name of the same site (so the sign-in that the server needs for photos was not sent) never loaded.
            // Such an address now loads from the server this account is signed in to, keeping its path.
            val suppliedHost = supplied.host?.lowercase(Locale.ROOT)
            val sameSite = supplied.isAbsolute && apiHost != null && suppliedHost != null &&
                supplied.rawPath?.startsWith("/uploads/") == true &&
                (suppliedHost == apiHost || siteOf(suppliedHost) == siteOf(apiHost)) &&
                (suppliedHost != apiHost || supplied.scheme?.lowercase(Locale.ROOT) != apiScheme)
            val usable = if ((internalHost && apiHost != null && apiHost != suppliedHost) || sameSite)
                URI(supplied.rawPath + (supplied.rawQuery?.let { "?$it" } ?: "")) else supplied
            val resolved = if (usable.isAbsolute) usable else {
                val base = URI(apiBase.trim().trimEnd('/') + "/")
                if (base.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https") || base.host.isNullOrBlank() || base.rawUserInfo != null) return null
                base.resolve(usable)
            }
            if (resolved.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https") || resolved.host.isNullOrBlank() || resolved.rawUserInfo != null) return null
            if (resolved.rawPath.isNullOrBlank() || resolved.rawPath == "/") return null
            resolved.toASCIIString()
        } catch (_: Exception) { null }
    }

    /** The last two labels of a host name ("api.chat.example.in" -> "example.in"); an IP address stays whole. */
    private fun siteOf(host: String): String {
        if (host.all { it.isDigit() || it == '.' } || host.contains(':')) return host
        val labels = host.split('.').filter { it.isNotEmpty() }
        return if (labels.size <= 2) host else labels.takeLast(2).joinToString(".")
    }
}
