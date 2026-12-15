package com.llamacpp.mobile.ui.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.llamacpp.mobile.data.tools.FetchUrlTool
import com.llamacpp.mobile.data.tools.FileTool
import com.llamacpp.mobile.data.tools.WebSearchTool
import com.llamacpp.mobile.data.tools.toolPartialStringArg
import com.llamacpp.mobile.domain.model.ChatMessage
import com.llamacpp.mobile.domain.model.ToolCall
import com.llamacpp.mobile.ui.components.AppIcons
import com.llamacpp.mobile.ui.components.MarkdownText
import com.llamacpp.mobile.ui.theme.CodeTextStyle
import com.llamacpp.mobile.ui.theme.LocalLlamaColors
import com.llamacpp.mobile.ui.util.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream

@Composable
internal fun ToolChip(call: ToolCall, result: ChatMessage?, turnActive: Boolean) {
    val summary = remember(call.arguments) { toolSummary(call.arguments) }
    val resultText = result?.content ?: if (turnActive) null else "(not run)"
    val running = resultText == null
    val label = toolLabel(call.name, running)
    var expanded by remember { mutableStateOf(false) }

    val isWeb = call.name == WebSearchTool.NAME
    val results = remember(resultText, isWeb) {
        if (isWeb) resultText?.let(::parseSearchResults).orEmpty() else emptyList()
    }
    val hosts = remember(results) { results.map { it.host }.filter { it.isNotBlank() }.distinct() }
    val colors = LocalLlamaColors.current

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.elevatedSurface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = resultText != null) { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (running) {
                    CircularProgressIndicator(
                        Modifier.size(15.dp),
                        strokeWidth = 1.8.dp,
                        color = colors.statusOnline,
                    )
                } else {
                    Icon(
                        imageVector = toolIcon(call.name),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(text = label, style = MaterialTheme.typography.bodyMedium)
                    if (summary.isNotBlank()) {
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (resultText != null) {
                    val chevronRotation by animateFloatAsState(
                        targetValue = if (expanded) 180f else 0f,
                        label = "toolChevron",
                    )
                    Icon(
                        imageVector = AppIcons.ChevronDown,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = chevronRotation },
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (isWeb && resultText != null && !expanded && hosts.isNotEmpty()) {
                FaviconRow(
                    hosts = hosts,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 9.dp),
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                ) {
                    if (isWeb && results.isNotEmpty()) {
                        results.forEachIndexed { index, item ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = colors.border,
                                    modifier = Modifier.padding(vertical = 2.dp),
                                )
                            }
                            SearchResultRow(item)
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.codeBackground,
                            contentColor = colors.codeForeground,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp),
                        ) {
                            Text(
                                text = resultText.orEmpty().ifBlank { "(no output)" },
                                style = CodeTextStyle,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A generated file card with in-app preview (Markdown, HTML/SVG, code/text) and Save. */
@Composable
internal fun FileRow(call: ToolCall, result: ChatMessage?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val filename = remember(call.arguments) { FileTool.sanitizeFilename(FileTool.filenameArg(call.arguments)) }
    val content = remember(call.arguments) { FileTool.contentArg(call.arguments).orEmpty() }
    val sizeBytes = remember(content) { content.toByteArray(Charsets.UTF_8).size.toLong() }
    val mime = remember(filename) { mimeFor(filename) }
    val created = result?.content?.startsWith("Created") == true
    val working = result == null
    var showPreview by remember { mutableStateOf(false) }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(mime),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(content.toByteArray(Charsets.UTF_8))
                    } != null
                }.getOrDefault(false)
            }
            val msg = if (saved) "Saved $filename" else "Could not save $filename"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val colors = LocalLlamaColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.elevatedSurface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = content.isNotBlank() && !working) { showPreview = true },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.accentSoft,
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (working) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.statusOnline)
                    } else {
                        Icon(
                            AppIcons.FileText,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = colors.statusOnline,
                        )
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = filename,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when {
                        working -> "Working on file…"
                        !created -> result.content.lineSequence().firstOrNull().orEmpty().take(80)
                        else -> "${formatBytes(sizeBytes)} · Tap to preview"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = { saveLauncher.launch(filename) },
                enabled = content.isNotBlank() && !working,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = AppIcons.Download,
                    contentDescription = "Save file",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showPreview) {
        FilePreviewDialog(
            filename = filename,
            content = content,
            onSave = { saveLauncher.launch(filename) },
            onDismiss = { showPreview = false },
        )
    }
}

@Composable
internal fun FilePreviewDialog(
    filename: String,
    content: String,
    onSave: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val ext = remember(filename) { filename.substringAfterLast('.', "").lowercase() }
    val supportsRich = ext in setOf("md", "markdown", "html", "htm", "svg")
    var richMode by remember(filename) { mutableStateOf(supportsRich) }
    val colors = LocalLlamaColors.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 28.dp),
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        AppIcons.FileText,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = colors.statusOnline,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = filename,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                                ?.setPrimaryClip(ClipData.newPlainText(filename, content))
                            Toast.makeText(context, "Copied $filename", Toast.LENGTH_SHORT).show()
                        },
                    ) {
                        Icon(AppIcons.Copy, "Copy", Modifier.size(18.dp))
                    }
                    if (onSave != null) {
                        TextButton(onClick = onSave) { Text("Save") }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(AppIcons.Close, "Close", Modifier.size(18.dp))
                    }
                }

                if (supportsRich) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(selected = richMode, onClick = { richMode = true }, label = { Text("Preview") })
                        FilterChip(selected = !richMode, onClick = { richMode = false }, label = { Text("Source") })
                    }
                }

                HorizontalDivider(color = colors.border)

                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        richMode && (ext == "md" || ext == "markdown") -> {
                            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                                SelectionContainer { MarkdownText(content = content) }
                            }
                        }

                        richMode && (ext == "html" || ext == "htm" || ext == "svg") -> {
                            val svgBg = if (colors.isDark) "#111" else "#FAFAFA"
                            val htmlPayload = remember(ext, content, svgBg) {
                                if (ext == "svg") {
                                    "<!DOCTYPE html><html><body style='margin:0;padding:16px;display:flex;justify-content:center;align-items:center;background:$svgBg'>$content</body></html>"
                                } else {
                                    content
                                }
                            }
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        settings.allowFileAccess = false
                                        settings.allowContentAccess = false
                                        settings.javaScriptEnabled = false
                                        // Block all external network loads and link navigations inside preview.
                                        webViewClient = object : WebViewClient() {
                                            override fun shouldOverrideUrlLoading(
                                                view: WebView?,
                                                request: WebResourceRequest?,
                                            ): Boolean = true

                                            override fun shouldInterceptRequest(
                                                view: WebView?,
                                                request: WebResourceRequest?,
                                            ): WebResourceResponse? {
                                                val scheme = request?.url?.scheme?.lowercase()
                                                if (scheme == "data" || scheme == "about") return null
                                                return WebResourceResponse(
                                                    "text/plain",
                                                    "utf-8",
                                                    ByteArrayInputStream(ByteArray(0)),
                                                )
                                            }
                                        }
                                        tag = htmlPayload
                                        loadDataWithBaseURL(null, htmlPayload, "text/html", "utf-8", null)
                                    }
                                },
                                update = { view ->
                                    if (view.tag != htmlPayload) {
                                        view.tag = htmlPayload
                                        view.loadDataWithBaseURL(null, htmlPayload, "text/html", "utf-8", null)
                                    }
                                },
                                onRelease = { view ->
                                    view.stopLoading()
                                    view.destroy()
                                },
                            )
                        }

                        else -> {
                            SelectionContainer {
                                Text(
                                    text = content,
                                    style = CodeTextStyle,
                                    color = colors.codeForeground,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(colors.codeBackground)
                                        .verticalScroll(rememberScrollState())
                                        .padding(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class SearchResult(val title: String, val url: String, val snippet: String) {
    val host: String get() = runCatching { java.net.URI(url).host?.removePrefix("www.") }.getOrNull().orEmpty()
}

@Composable
private fun SearchResultRow(result: SearchResult) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { openUrl(context, result.url) }
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Favicon(host = result.host, index = 0, size = 20.dp)
        Column(Modifier.weight(1f)) {
            Text(
                text = result.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (result.host.isNotBlank()) {
                Text(
                    text = result.host,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (result.snippet.isNotBlank()) {
                Text(
                    text = result.snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FaviconRow(hosts: List<String>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    LaunchedEffect(hosts) {
        val loader = SingletonImageLoader.get(context)
        hosts.take(6).forEach { host ->
            runCatching {
                loader.enqueue(ImageRequest.Builder(context).data(faviconUrl(host)).build())
            }
        }
    }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        hosts.take(6).forEachIndexed { index, host ->
            Favicon(host = host, index = index, size = 18.dp)
        }
    }
}

@Composable
private fun Favicon(host: String, index: Int, size: Dp) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index * 45L)
        visible = true
    }
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.5f,
        animationSpec = tween(durationMillis = 220),
        label = "faviconScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "faviconAlpha",
    )
    if (host.isBlank()) return
    AsyncImage(
        model = faviconUrl(host),
        contentDescription = host,
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    )
}

private fun faviconUrl(host: String): String = "https://icons.duckduckgo.com/ip3/$host.ico"

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

private fun parseSearchResults(text: String): List<SearchResult> {
    val results = mutableListOf<SearchResult>()
    var title: String? = null
    var url: String? = null
    val snippet = StringBuilder()

    fun flush() {
        if (title != null || url != null) {
            results.add(
                SearchResult(
                    title = title.orEmpty().ifBlank { "Result ${results.size + 1}" },
                    url = url.orEmpty(),
                    snippet = snippet.toString().trim(),
                ),
            )
        }
        title = null
        url = null
        snippet.clear()
    }

    text.lineSequence().forEach { raw ->
        val line = raw.trim()
        when {
            line.isEmpty() -> Unit
            NUMERIC_ENTRY.matches(line) -> {
                flush()
                title = NUMERIC_ENTRY.find(line)?.groupValues?.get(1)?.trim().orEmpty()
            }
            line.startsWith("http://") || line.startsWith("https://") -> url = line
            title != null -> {
                if (snippet.isNotEmpty()) snippet.append(' ')
                snippet.append(line)
            }
        }
    }
    flush()
    return results
}

private val NUMERIC_ENTRY = Regex("^\\d+\\.\\s*(.*)$")

private fun mimeFor(filename: String): String = when (filename.substringAfterLast('.', "").lowercase()) {
    "txt" -> "text/plain"
    "md" -> "text/markdown"
    "csv" -> "text/csv"
    "json" -> "application/json"
    "html", "htm" -> "text/html"
    "xml" -> "text/xml"
    "svg" -> "image/svg+xml"
    "png" -> "image/png"
    "jpg", "jpeg" -> "image/jpeg"
    "pdf" -> "application/pdf"
    "py" -> "text/x-python"
    "kt" -> "text/x-kotlin"
    "js" -> "text/javascript"
    "sh" -> "text/x-shellscript"
    else -> "application/octet-stream"
}

private val SUMMARY_KEYS = arrayOf("query", "url", "location", "expression", "code", "filename", "name", "title", "input", "text")

internal fun toolSummary(arguments: String): String {
    val value = toolPartialStringArg(arguments, *SUMMARY_KEYS)
    if (value != null) {
        val firstLine = value.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        if (firstLine.isNotBlank()) return firstLine.take(80)
    }
    if (arguments.trimStart().startsWith("{")) return ""
    return arguments.trim().take(80)
}

internal fun toolLabel(name: String, running: Boolean = false): String = when (name) {
    WebSearchTool.NAME -> if (running) "Searching the web" else "Searched the web"
    FetchUrlTool.NAME -> if (running) "Reading webpage" else "Read webpage"
    "get_current_time" -> if (running) "Checking the time" else "Checked the time"
    "get_weather" -> if (running) "Checking the weather" else "Checked the weather"
    "wikipedia_summary" -> if (running) "Looking up Wikipedia" else "Looked up Wikipedia"
    "calculate" -> if (running) "Calculating" else "Calculated"
    "run_python" -> if (running) "Running Python" else "Ran Python"
    FileTool.NAME -> if (running) "Writing a file" else "Created a file"
    else -> name
}

internal fun toolIcon(name: String): ImageVector = when (name) {
    WebSearchTool.NAME -> AppIcons.Search
    FetchUrlTool.NAME -> AppIcons.Globe
    "get_current_time" -> AppIcons.Clock
    "get_weather" -> AppIcons.Cloud
    "wikipedia_summary" -> AppIcons.Book
    "calculate" -> AppIcons.Calculator
    "run_python" -> AppIcons.Terminal
    FileTool.NAME -> AppIcons.FileText
    else -> AppIcons.Wrench
}
