package com.llamacpp.mobile.data.tools

import com.llamacpp.mobile.data.remote.LocalNetwork
import com.llamacpp.mobile.data.remote.dto.ToolDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.UnknownHostException

/**
 * Fetches a public webpage or text/JSON document and extracts clean readable text.
 *
 * Blocks SSRF against LAN/private/loopback/link-local/metadata addresses via both
 * hostname rules and a custom [Dns] resolver that validates every resolved IP on
 * the actual TCP connection attempt (preventing DNS rebinding).
 */
class FetchUrlTool(
    baseClient: OkHttpClient,
) : ChatTool {

    private val safeDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            if (isBlockedHost(hostname)) {
                throw UnknownHostException("Blocked private/local address: $hostname.")
            }
            val addresses = Dns.SYSTEM.lookup(hostname)
            if (addresses.isEmpty() || addresses.any(::isBlockedAddress)) {
                throw UnknownHostException("Blocked non-public IP address for host: $hostname.")
            }
            return addresses
        }
    }

    private val client: OkHttpClient = baseClient.newBuilder()
        .dns(safeDns)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    override val name = NAME
    override val displayName = "Web page reader"
    override val description =
        "Fetch and read the text content of a public http/https webpage, article, or documentation URL. " +
            "Use this after web_search when you need full details from a page, or when the user shares a link."

    override fun definition(): ToolDto =
        functionTool(NAME, description, mapOf("url" to "The full http:// or https:// URL to read."))

    override suspend fun execute(arguments: String): String {
        val rawUrl = toolStringArg(arguments, "url", "link", "href")
            ?: return "No URL provided."
        return fetch(rawUrl)
    }

    suspend fun fetch(rawUrl: String): String {
        val initial = rawUrl.trim().toHttpUrlOrNull()
            ?: return "Invalid URL: \"$rawUrl\"."
        try {
            var current: HttpUrl = initial
            var redirects = 0
            while (true) {
                validatePublicUrl(current)?.let { reason -> return reason }
                val request = Request.Builder()
                    .url(current)
                    .header("User-Agent", TOOL_USER_AGENT)
                    .header("Accept", "text/html, text/plain, application/json;q=0.9, */*;q=0.5")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()

                val (code, contentType, location, body) = executeBounded(request)
                if (code in 300..399 && !location.isNullOrBlank()) {
                    if (redirects >= MAX_REDIRECTS) return "Too many redirects while fetching $rawUrl."
                    current = current.resolve(location)
                        ?: return "Redirect pointed to an invalid URL."
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    return "Could not fetch ${current.host}: HTTP $code"
                }
                if (isBinaryContentType(contentType)) {
                    return "Cannot read binary content (${contentType.substringBefore(';').trim()}) from ${current.host}."
                }
                val isHtml = contentType.contains("html", ignoreCase = true) ||
                    body.trimStart().startsWith("<!", ignoreCase = true) ||
                    body.trimStart().startsWith("<html", ignoreCase = true)

                val extracted = if (isHtml) extractReadableHtml(body) else body.trim()
                if (extracted.isBlank()) {
                    return "Fetched ${current.host}, but the page contained no readable text (it may require JavaScript)."
                }
                val truncated = if (extracted.length > MAX_TEXT_CHARS) {
                    extracted.take(MAX_TEXT_CHARS).trimEnd() + "\n\n... (page truncated)"
                } else {
                    extracted
                }
                return "Source: $current\n\n$truncated"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            return "Failed to fetch URL: ${t.message}"
        }
    }

    private data class BoundedResponse(
        val code: Int,
        val contentType: String,
        val location: String?,
        val body: String,
    )

    private suspend fun executeBounded(request: Request): BoundedResponse = withContext(Dispatchers.IO) {
        val call = client.newCall(request)
        kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : okhttp3.Callback {
                    override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                        if (cont.isActive) cont.resumeWith(Result.failure(e))
                    }

                    override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                        val result = runCatching {
                            response.use { res ->
                                val ct = res.header("Content-Type").orEmpty()
                                val loc = res.header("Location")
                                val text = if (res.code in 200..299 && !isBinaryContentType(ct)) {
                                    readUpTo(res.body.byteStream(), MAX_DOWNLOAD_BYTES)
                                } else {
                                    ""
                                }
                                BoundedResponse(res.code, ct, loc, text)
                            }
                        }
                        if (cont.isActive) cont.resumeWith(result)
                    }
                },
            )
        }
    }

    private fun readUpTo(stream: java.io.InputStream, maxBytes: Int): String {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val read = stream.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toString(Charsets.UTF_8.name())
    }

    /** Returns an error message if [url] is not a public http(s) address, or null if safe. */
    internal suspend fun validatePublicUrl(url: HttpUrl): String? {
        if (url.scheme != "http" && url.scheme != "https") {
            return "Only http:// and https:// URLs are supported."
        }
        val host = url.host
        if (isBlockedHost(host)) {
            return "Blocked private/local address: $host."
        }
        val addresses = withContext(Dispatchers.IO) {
            runCatching { InetAddress.getAllByName(host) }.getOrNull()
        } ?: return "Could not resolve host: $host."
        if (addresses.isEmpty() || addresses.any(::isBlockedAddress)) {
            return "Blocked non-public IP address for host: $host."
        }
        return null
    }

    companion object {
        const val NAME = "fetch_url"
        private const val MAX_REDIRECTS = 5
        private const val MAX_DOWNLOAD_BYTES = 512 * 1024 // 512 KB raw download cap
        private const val MAX_TEXT_CHARS = 11_000

        private val COMMENT_REGEX = Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL)
        private val STRIP_BLOCK_REGEX = Regex(
            """<(script|style|noscript|svg|nav|footer|iframe|template)\b[^>]*>.*?</\1>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        private val TITLE_REGEX = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private val BLOCK_BREAK_REGEX = Regex(
            """</?(?:p|div|br|li|tr|h[1-6]|section|article|blockquote|pre|hr)\b[^>]*>""",
            RegexOption.IGNORE_CASE,
        )
        private val TAG_REGEX = Regex("""<[^>]+>""")
        private val MULTI_SPACE = Regex("""[ \t\r]+""")
        private val MULTI_NEWLINE = Regex("""\n{3,}""")

        internal fun isBlockedHost(host: String): Boolean {
            val clean = host.trim().trimStart('[').trimEnd(']').trimEnd('.').lowercase()
            if (clean.isEmpty() || clean == "localhost" || clean.endsWith(".localhost")) return true
            if (clean == "0.0.0.0" || clean == "::" || clean == "::1") return true
            if (clean.startsWith("127.")) return true
            return LocalNetwork.isLocalHost(clean)
        }

        internal fun isBlockedAddress(addr: InetAddress): Boolean {
            if (addr.isAnyLocalAddress ||
                addr.isLoopbackAddress ||
                addr.isLinkLocalAddress ||
                addr.isSiteLocalAddress ||
                addr.isMulticastAddress
            ) {
                return true
            }
            val bytes = addr.address
            if (bytes.size == 4) {
                return isBlockedIpv4Bytes(bytes[0].toInt() and 0xFF, bytes[1].toInt() and 0xFF, bytes[2].toInt() and 0xFF)
            } else if (bytes.size == 16) {
                val b0 = bytes[0].toInt() and 0xFF
                val b1 = bytes[1].toInt() and 0xFF
                // fc00::/7 unique local IPv6
                if ((b0 and 0xFE) == 0xFC) return true
                // 2002::/16 (6to4)
                if (b0 == 0x20 && b1 == 0x02) return true
                // 64:ff9b::/96 (NAT64)
                val isNat64 = b0 == 0x00 && b1 == 0x64 &&
                    (bytes[2].toInt() and 0xFF) == 0xFF && (bytes[3].toInt() and 0xFF) == 0x9B &&
                    (4..11).all { bytes[it].toInt() == 0 }
                // ::ffff:0:0/96 (IPv4-mapped) or ::/96 (IPv4-compatible)
                val isIpv4Mapped = (0..9).all { bytes[it].toInt() == 0 } &&
                    ((bytes[10].toInt() and 0xFF) == 0xFF && (bytes[11].toInt() and 0xFF) == 0xFF ||
                        bytes[10].toInt() == 0 && bytes[11].toInt() == 0)
                if (isNat64 || isIpv4Mapped) {
                    val v4 = InetAddress.getByAddress(bytes.copyOfRange(12, 16))
                    return isBlockedAddress(v4)
                }
            }
            return false
        }

        private fun isBlockedIpv4Bytes(b0: Int, b1: Int, b2: Int): Boolean =
            b0 == 0 || // 0.0.0.0/8
                b0 == 10 || // 10.0.0.0/8
                b0 == 127 || // 127.0.0.0/8
                (b0 == 100 && b1 in 64..127) || // 100.64.0.0/10 CGNAT/Tailscale
                (b0 == 169 && b1 == 254) || // 169.254.0.0/16 link-local / cloud metadata
                (b0 == 172 && b1 in 16..31) || // 172.16.0.0/12
                (b0 == 192 && b1 == 168) || // 192.168.0.0/16
                (b0 == 192 && b1 == 0 && b2 == 0) || // 192.0.0.0/24
                (b0 == 198 && (b1 == 18 || b1 == 19)) || // 198.18.0.0/15 benchmark
                b0 >= 224 // multicast + 240.0.0.0/4 reserved & broadcast

        private fun isBinaryContentType(contentType: String): Boolean {
            val mime = contentType.substringBefore(';').trim().lowercase()
            if (mime.isEmpty()) return false
            return mime.startsWith("image/") ||
                mime.startsWith("audio/") ||
                mime.startsWith("video/") ||
                mime.startsWith("font/") ||
                mime == "application/pdf" ||
                mime == "application/zip" ||
                mime == "application/gzip" ||
                mime == "application/octet-stream"
        }

        internal fun extractReadableHtml(html: String): String {
            val title = TITLE_REGEX.find(html)?.groupValues?.get(1)
                ?.let { WebSearchTool.decodeHtmlEntities(it.replace(TAG_REGEX, "")).trim() }
                ?.takeIf { it.isNotBlank() }

            val stripped = html
                .replace(COMMENT_REGEX, " ")
                .replace(STRIP_BLOCK_REGEX, " ")
                .replace(BLOCK_BREAK_REGEX, "\n")
                .replace(TAG_REGEX, " ")

            val text = WebSearchTool.decodeHtmlEntities(stripped)
                .replace(MULTI_SPACE, " ")
                .lines()
                .map { it.trim() }
                .joinToString("\n")
                .replace(MULTI_NEWLINE, "\n\n")
                .trim()

            return if (title != null && !text.startsWith(title, ignoreCase = true)) {
                "$title\n\n$text"
            } else {
                text
            }
        }
    }
}
