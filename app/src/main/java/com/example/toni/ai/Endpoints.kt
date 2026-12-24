// Adapted from judejulius/jarvis (commit 855bdd0)
// SPDX-License-Identifier: GPL-3.0-only
package com.example.toni.ai

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.URI

/**
 * URL, loopback, and local-network detection helpers for TONI cloud/local routing.
 */
object Endpoints {
    fun parse(url: String): URI? = runCatching { URI(url.trim()) }.getOrNull()

    fun isSafeCloudUrl(url: String): Boolean {
        val u = url.trim().toHttpUrlOrNull() ?: return false
        return u.isHttps && u.username.isEmpty() && u.password.isEmpty() && u.query == null && u.fragment == null
    }

    fun credentialOrigin(url: String): String? {
        val u = url.trim().toHttpUrlOrNull() ?: return null
        return "${u.scheme}://${u.host}:${u.port}"
    }

    fun sameOrigin(first: String, second: String): Boolean {
        val a = first.trim().toHttpUrlOrNull() ?: return false
        val b = second.trim().toHttpUrlOrNull() ?: return false
        return a.scheme == b.scheme && a.host == b.host && a.port == b.port
    }

    fun host(url: String): String? = parse(url)?.host?.lowercase()

    fun isLoopback(url: String): Boolean {
        val h = host(url) ?: return false
        return h == "localhost" || h == "::1" || h == "[::1]" || (h.startsWith("127.") && ipv4(h) != null)
    }

    private fun ipv4(host: String): List<Int>? {
        val parts = host.split('.')
        if (parts.size != 4) return null
        return parts.map { part ->
            part.toIntOrNull()?.takeIf { it in 0..255 && it.toString() == part } ?: return null
        }
    }

    fun isLocal(url: String): Boolean {
        if (isLoopback(url)) return true
        val h = host(url) ?: return false
        if (h.endsWith(".local")) return true
        val p = ipv4(h) ?: return false
        return p[0] == 10 || (p[0] == 192 && p[1] == 168) || (p[0] == 172 && p[1] in 16..31)
    }

    fun origin(url: String): String? {
        val u = parse(url) ?: return null
        val h = u.host ?: return null
        val port = if (u.port > 0) ":${u.port}" else ""
        return "${u.scheme ?: "http"}://$h$port"
    }
}
