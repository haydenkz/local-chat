package com.llamacpp.mobile.data.tools

import com.llamacpp.mobile.data.remote.dto.ToolDto
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Client-side `web_search` tool.
 *
 * Uses a self-hosted SearXNG JSON endpoint when configured in Settings → Tools;
 * otherwise queries DuckDuckGo HTML with automatic `202`/CAPTCHA detection and
 * DuckDuckGo Lite fallback.
 */
class WebSearchTool(
    private val client: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
    private val searxngUrlProvider: suspend () -> String = { "" },
) : ChatTool {
    override val name = NAME
    override val displayName = "Web search"
    override val description =
        "Search the public web for up-to-date information. Use this whenever the answer depends on " +
            "recent events, facts you are unsure about, or anything that happened after your training data."

    override fun definition(): ToolDto =
        functionTool(NAME, description, mapOf("query" to "The search query."))

    override suspend fun execute(arguments: String): String =
        search(toolStringArg(arguments, "query") ?: arguments.trim().trim('{', '}', ' '))

    suspend fun search(query: String, maxResults: Int = 6): String {
        if (query.isBlank()) return "No query provided."
        return try {
            val searx = searxngUrlProvider().trim()
            if (searx.isNotBlank()) {
                return searchSearxng(searx, query, maxResults)
            }
            searchDuckDuckGo(query, maxResults)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            "Search error: ${t.message}"
        }
    }

    /** Verifies a SearXNG endpoint responds with JSON search results. */
    suspend fun testSearxng(baseUrl: String): Result<String> {
        val trimmed = baseUrl.trim()
        if (trimmed.isBlank()) return Result.failure(IllegalStateException("Enter a SearXNG URL"))
        return try {
            val url = trimmed.trimEnd('/') + "/search?q=test&format=json"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", APP_USER_AGENT)
                .header("Accept", "application/json")
                .build()
            val (code, body) = client.awaitText(request)
            if (code !in 200..299) {
                return Result.failure(IllegalStateException("HTTP $code (ensure format=json is enabled in SearXNG)"))
            }
            val results = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray
            if (results != null) {
                Result.success("Connected · ${results.size} results")
            } else {
                Result.failure(IllegalStateException("Unexpected response (not SearXNG JSON)"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private suspend fun searchSearxng(baseUrl: String, query: String, maxResults: Int): String {
        val url = baseUrl.trimEnd('/') + "/search?q=${urlEncode(query)}&format=json"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", APP_USER_AGENT)
            .header("Accept", "application/json")
            .build()
        val (code, body) = client.awaitText(request)
        if (code !in 200..299) return "SearXNG search failed: HTTP $code"
        val items = runCatching {
            json.parseToJsonElement(body).jsonObject["results"]?.jsonArray.orEmpty()
        }.getOrDefault(emptyList())
        val hits = items.take(maxResults).mapIndexedNotNull { idx, el ->
            val obj = el.jsonObject
            val hitUrl = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
            val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "Result ${idx + 1}" }
            val snippet = obj["content"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            SearchHit(title = title, url = hitUrl, snippet = snippet)
        }
        return formatHits(query, hits)
    }

    private suspend fun searchDuckDuckGo(query: String, maxResults: Int): String {
        val form = "q=" + urlEncode(query)
        val htmlReq = Request.Builder()
            .url("https://html.duckduckgo.com/html/")
            .header("User-Agent", TOOL_USER_AGENT)
            .header("Accept", "text/html")
            .post(form.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()
        val (code, html) = client.awaitText(htmlReq)
        val blockedPrimary = isBotChallenge(code, html)
        if (!blockedPrimary && code in 200..299) {
            val hits = parseResults(html, maxResults)
            if (hits.isNotEmpty()) return formatHits(query, hits)
        }

        // Fallback to DuckDuckGo Lite when the HTML endpoint returns HTTP 202 / bot challenge.
        val liteReq = Request.Builder()
            .url("https://lite.duckduckgo.com/lite/")
            .header("User-Agent", TOOL_USER_AGENT)
            .header("Accept", "text/html")
            .post(form.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()
        val (liteCode, liteHtml) = client.awaitText(liteReq)
        if (isBotChallenge(liteCode, liteHtml)) {
            return "Web search was temporarily rate-limited by DuckDuckGo (CAPTCHA challenge). " +
                "Try again shortly, or configure a self-hosted SearXNG URL in Settings → Tools."
        }
        if (liteCode !in 200..299) {
            return if (blockedPrimary) {
                "Web search was rate-limited by DuckDuckGo (HTTP $code / $liteCode)."
            } else {
                "Search failed: HTTP $liteCode"
            }
        }
        val liteHits = parseLiteResults(liteHtml, maxResults)
        return formatHits(query, liteHits)
    }

    private fun formatHits(query: String, hits: List<SearchHit>): String {
        if (hits.isEmpty()) return "No web results found for \"$query\"."
        return buildString {
            append("Web results for \"").append(query).append("\" (searched ")
                .append(java.time.LocalDate.now().format(searchDateFormat))
                .append("):\n\n")
            hits.forEachIndexed { index, result ->
                append(index + 1).append(". ").append(result.title).append('\n')
                append(result.url).append('\n')
                if (result.snippet.isNotBlank()) append(result.snippet).append('\n')
                append('\n')
            }
        }.trim()
    }

    internal data class SearchHit(val title: String, val url: String, val snippet: String)

    /** Detects DuckDuckGo HTTP 202 and CAPTCHA/bot-challenge pages. */
    internal fun isBotChallenge(statusCode: Int, html: String): Boolean {
        if (statusCode == 202 || statusCode == 403 || statusCode == 429) return true
        return html.contains("anomaly.js", ignoreCase = true) ||
            html.contains("challenge-form", ignoreCase = true) ||
            html.contains("bots use DuckDuckGo", ignoreCase = true)
    }

    internal fun parseResults(html: String, max: Int): List<SearchHit> {
        val starts = CARD_START.findAll(html).toList()
        if (starts.isEmpty()) return parseFallback(html, max)

        val out = ArrayList<SearchHit>(max)
        for (i in starts.indices) {
            if (out.size >= max) break
            val openTag = starts[i].value
            if ("result--ad" in openTag) continue
            val blockEnd = starts.getOrNull(i + 1)?.range?.first ?: html.length
            val block = html.substring(starts[i].range.first, blockEnd)
            val link = LINK_REGEX.find(block) ?: continue
            val snippet = SNIPPET_REGEX.find(block)?.groupValues?.get(1)?.let(::clean).orEmpty()
            val url = resolveUrl(link.groupValues[1])
            if (url.isBlank()) continue
            out.add(
                SearchHit(
                    title = clean(link.groupValues[2]).ifBlank { "Result ${out.size + 1}" },
                    url = url,
                    snippet = snippet,
                ),
            )
        }
        return out
    }

    internal fun parseLiteResults(html: String, max: Int): List<SearchHit> {
        val links = LITE_ANCHOR_REGEX.findAll(html).mapNotNull { match ->
            val attrs = match.groupValues[1]
            if (!LITE_CLASS_REGEX.containsMatchIn(attrs)) return@mapNotNull null
            val href = HREF_ATTR_REGEX.find(attrs)?.groupValues?.get(1) ?: return@mapNotNull null
            href to match.groupValues[2]
        }.toList()
        val snippets = LITE_SNIPPET_REGEX.findAll(html).map { clean(it.groupValues[1]) }.toList()
        return links.take(max).mapIndexedNotNull { index, (href, rawTitle) ->
            val url = resolveUrl(href)
            if (url.isBlank()) return@mapIndexedNotNull null
            SearchHit(
                title = clean(rawTitle).ifBlank { "Result ${index + 1}" },
                url = url,
                snippet = snippets.getOrNull(index).orEmpty(),
            )
        }
    }

    private fun parseFallback(html: String, max: Int): List<SearchHit> {
        val links = LINK_REGEX.findAll(html).toList()
        val snippets = SNIPPET_REGEX.findAll(html).map { clean(it.groupValues[1]) }.toList()
        return links.take(max).mapIndexed { index, match ->
            SearchHit(
                title = clean(match.groupValues[2]).ifBlank { "Result ${index + 1}" },
                url = resolveUrl(match.groupValues[1]),
                snippet = snippets.getOrNull(index).orEmpty(),
            )
        }
    }

    private fun resolveUrl(href: String): String {
        val decoded = decodeHtmlEntities(href).trim()
        val uddg = UDDG_PARAM.find(decoded)?.groupValues?.get(1)
        if (uddg != null) {
            return runCatching { java.net.URLDecoder.decode(uddg, "UTF-8") }.getOrDefault(uddg)
        }
        return if (decoded.startsWith("//")) "https:$decoded" else decoded
    }

    internal fun clean(raw: String): String = decodeHtmlEntities(
        raw.replace(HTML_TAG, ""),
    ).replace(WHITESPACE, " ").trim()

    companion object {
        const val NAME = "web_search"

        private val CARD_START = Regex("""<div[^>]*class="[^"]*\bresult\b[^"]*"[^>]*>""")
        private val LINK_REGEX = Regex(
            """<a[^>]*class="[^"]*\bresult__a\b[^"]*"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""",
            RegexOption.DOT_MATCHES_ALL,
        )
        private val SNIPPET_REGEX = Regex(
            """class="[^"]*\bresult__snippet\b[^"]*"[^>]*>(.*?)</(?:a|div|span)>""",
            RegexOption.DOT_MATCHES_ALL,
        )
        private val LITE_ANCHOR_REGEX = Regex(
            """<a\b([^>]*)>(.*?)</a>""",
            RegexOption.DOT_MATCHES_ALL,
        )
        private val LITE_CLASS_REGEX = Regex("""class\s*=\s*['"][^'"]*\bresult-link\b[^'"]*['"]""")
        private val HREF_ATTR_REGEX = Regex("""href\s*=\s*['"]([^'"]+)['"]""")
        private val LITE_SNIPPET_REGEX = Regex(
            """<td[^>]*class=['"]result-snippet['"][^>]*>(.*?)</td>""",
            RegexOption.DOT_MATCHES_ALL,
        )
        private val UDDG_PARAM = Regex("""[?&]uddg=([^&]+)""")
        private val HTML_TAG = Regex("<[^>]+>")
        private val WHITESPACE = Regex("\\s+")
        private val NUMERIC_ENTITY = Regex("""&#(x?[0-9a-fA-F]+);""")

        internal fun decodeHtmlEntities(input: String): String {
            val numeric = NUMERIC_ENTITY.replace(input) { match ->
                val raw = match.groupValues[1]
                val codePoint = if (raw.startsWith("x", ignoreCase = true)) {
                    raw.substring(1).toIntOrNull(16)
                } else {
                    raw.toIntOrNull(10)
                }
                if (codePoint != null && Character.isValidCodePoint(codePoint)) {
                    String(Character.toChars(codePoint))
                } else {
                    match.value
                }
            }
            return numeric
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&nbsp;", " ")
                .replace("&ndash;", "–")
                .replace("&mdash;", "—")
                .replace("&hellip;", "…")
                .replace("&lsquo;", "‘")
                .replace("&rsquo;", "’")
                .replace("&ldquo;", "“")
                .replace("&rdquo;", "”")
                .replace("&amp;", "&")
        }
    }
}

private val searchDateFormat: java.time.format.DateTimeFormatter =
    java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy")
