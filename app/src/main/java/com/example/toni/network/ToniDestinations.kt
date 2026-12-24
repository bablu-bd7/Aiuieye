// Adapted from fazakis/magicphone (commit a3a0293)
// Copyright 2026 Nikos Fazakis. SPDX-License-Identifier: MIT OR Apache-2.0
package com.example.toni.network

import com.example.toni.ai.Endpoints
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.net.InetAddress

/**
 * Strict endpoint validation for TONI cloud and local HTTP calls.
 * Rejects embedded credentials, fragments, and non-HTTPS cloud URLs.
 * Query strings are rejected by default and permitted only when [allowQuery] is true
 * (e.g. Gemini model listing `?pageSize=200` and signed Hugging Face CDN download redirects).
 * Loopback / LAN HTTP is allowed only when [localOptIn] is explicitly enabled.
 */
object ToniDestinations {
    fun url(
        raw: String,
        localOptIn: Boolean = false,
        allowQuery: Boolean = false
    ): HttpUrl {
        val trimmed = raw.trim()
        require(trimmed.length in 1..4096) { "Invalid URL length" }
        val u = trimmed.toHttpUrl()
        require(
            u.username.isEmpty() &&
                u.password.isEmpty() &&
                u.fragment == null &&
                (allowQuery || u.query == null)
        ) { "Disallowed URL components" }
        val isHttps = u.scheme == "https"
        val isAllowedLocalHttp = localOptIn && u.scheme == "http" && Endpoints.isLocal(trimmed)
        require(isHttps || isAllowedLocalHttp) { "HTTPS required for remote endpoints" }
        return u
    }

    fun origin(u: HttpUrl): String = "${u.scheme}://${u.host}:${u.port}"

    fun validateAddresses(host: String, localOptIn: Boolean): List<InetAddress> =
        InetAddress.getAllByName(host).toList().also { values ->
            require(values.isNotEmpty()) { "Host did not resolve" }
            require(values.none { it.isAnyLocalAddress || it.isMulticastAddress }) { "Blocked address" }
            if (!localOptIn) {
                require(
                    values.none {
                        it.isLoopbackAddress ||
                            it.isSiteLocalAddress ||
                            it.isLinkLocalAddress ||
                            (it.address.size == 16 && (it.address[0].toInt() and 0xfe) == 0xfc)
                    }
                ) { "Private/loopback address blocked for cloud calls" }
            }
        }
}
