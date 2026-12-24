package com.example.toni.github

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class RepoAnalysisReport(
    val fullName: String,
    val description: String,
    val primaryLanguage: String,
    val licenseName: String,
    val defaultBranch: String,
    val stars: Int,
    val topLevelEntries: List<String>,
    val androidHints: List<String>,
    val securityNotes: List<String>
)

/**
 * Read-only GitHub Repository Intelligence module for TONI.
 * Inspects metadata, languages, license, file tree, and compatibility hints over HTTPS.
 * Never downloads or executes untrusted repository code automatically.
 */
class ToniGitHubAnalyzer {
    private val http = OkHttpClient.Builder()
        .followRedirects(false)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun analyze(repoInput: String, optionalToken: String = ""): Result<RepoAnalysisReport> =
        withContext(Dispatchers.IO) {
            runCatching {
                val slug = normalizeSlug(repoInput)
                    ?: error("Enter a valid GitHub repo (e.g. owner/repo or https://github.com/owner/repo).")
                val meta = getJson("https://api.github.com/repos/$slug", optionalToken)
                val branch = meta.optString("default_branch", "main")
                val license = meta.optJSONObject("license")?.optString("spdx_id").orEmpty()
                    .ifBlank { "Not declared" }
                val contents = runCatching {
                    getJsonArray("https://api.github.com/repos/$slug/contents?ref=$branch", optionalToken)
                }.getOrNull()
                val entries = buildList {
                    if (contents != null) {
                        for (i in 0 until contents.length().coerceAtMost(40)) {
                            add(contents.getJSONObject(i).optString("name"))
                        }
                    }
                }
                val hints = buildList {
                    if ("build.gradle.kts" in entries || "build.gradle" in entries) add("Gradle/Android project detected")
                    if ("settings.gradle.kts" in entries || "settings.gradle" in entries) add("Multi-module Gradle build")
                    if ("CMakeLists.txt" in entries) add("Native C/C++ code present (check ABI compatibility)")
                    if ("requirements.txt" in entries || "pyproject.toml" in entries) add("Python repo (needs porting for Android)")
                    if ("package.json" in entries) add("Node/JS repo (not directly native Kotlin)")
                }
                val securityNotes = buildList {
                    if (license.contains("GPL", ignoreCase = true)) {
                        add("Copyleft license ($license): check distribution obligations before copying source.")
                    }
                    if (license == "Not declared") {
                        add("No license declared: do not redistribute code without permission.")
                    }
                    add("Static metadata scan only; manually inspect source files before reusing.")
                }
                RepoAnalysisReport(
                    fullName = meta.optString("full_name", slug),
                    description = meta.optString("description", "").ifBlank { "No description." },
                    primaryLanguage = meta.optString("language", "Unknown").ifBlank { "Unknown" },
                    licenseName = license,
                    defaultBranch = branch,
                    stars = meta.optInt("stargazers_count", 0),
                    topLevelEntries = entries,
                    androidHints = hints,
                    securityNotes = securityNotes
                )
            }
        }

    private fun normalizeSlug(raw: String): String? {
        val trimmed = raw.trim().removeSuffix(".git").trimEnd('/')
        val match = Regex("""(?:https?://github\.com/)?([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+)$""").find(trimmed)
        return match?.groupValues?.get(1)
    }

    private fun getJson(url: String, token: String): JSONObject {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "TONI-Android")
            .apply { if (token.isNotBlank()) header("Authorization", "Bearer $token") }
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("GitHub API HTTP ${resp.code}")
            return JSONObject(resp.body?.string().orEmpty())
        }
    }

    private fun getJsonArray(url: String, token: String): JSONArray {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "TONI-Android")
            .apply { if (token.isNotBlank()) header("Authorization", "Bearer $token") }
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("GitHub API HTTP ${resp.code}")
            return JSONArray(resp.body?.string().orEmpty())
        }
    }
}
