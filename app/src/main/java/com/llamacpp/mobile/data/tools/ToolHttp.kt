package com.llamacpp.mobile.data.tools

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

internal const val TOOL_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

internal const val APP_USER_AGENT =
    "LocalChat/0.4 (Android; https://github.com/haydenkz/local-chat)"

/** Enqueues [request] and cancels the underlying OkHttp call promptly on coroutine cancellation. */
internal suspend fun OkHttpClient.awaitText(request: Request): Pair<Int, String> =
    suspendCancellableCoroutine { cont ->
        val call = newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWith(Result.failure(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching { response.use { it.code to it.body.string() } }
                    if (cont.isActive) cont.resumeWith(result)
                }
            },
        )
    }

/** GET a URL and return the body as text. */
internal suspend fun OkHttpClient.getText(
    url: String,
    userAgent: String = TOOL_USER_AGENT,
): String {
    val request = Request.Builder()
        .url(url)
        .header("User-Agent", userAgent)
        .header("Accept", "application/json, text/html;q=0.9, */*;q=0.8")
        .build()
    val (code, body) = awaitText(request)
    if (code !in 200..299) error("HTTP $code")
    return body
}

internal fun urlEncode(value: String): String = java.net.URLEncoder.encode(value, "UTF-8")

/** Encode a URL *path* segment: spaces become %20 (a `+` is literal in a path). */
internal fun urlEncodePath(value: String): String =
    java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")
