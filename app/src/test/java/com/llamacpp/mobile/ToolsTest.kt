package com.llamacpp.mobile

import com.llamacpp.mobile.data.tools.CalculatorTool
import com.llamacpp.mobile.data.tools.ChatTool
import com.llamacpp.mobile.data.tools.FetchUrlTool
import com.llamacpp.mobile.data.tools.FileTool
import com.llamacpp.mobile.data.tools.PythonExecutor
import com.llamacpp.mobile.data.tools.PythonTool
import com.llamacpp.mobile.data.tools.ToolRegistry
import com.llamacpp.mobile.data.tools.WebSearchTool
import com.llamacpp.mobile.data.tools.functionTool
import com.llamacpp.mobile.data.tools.toolPartialStringArg
import com.llamacpp.mobile.data.tools.toolStringArg
import com.llamacpp.mobile.data.tools.unescapeJsonString
import com.llamacpp.mobile.domain.model.AttachedFile
import com.llamacpp.mobile.domain.model.ToolCall
import com.llamacpp.mobile.domain.model.composeMessageWithFiles
import com.llamacpp.mobile.domain.model.parseMessageAttachments
import com.llamacpp.mobile.ui.chat.ChatViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.InetAddress

class ToolsTest {

    @Test
    fun calculatorFormatsIntegersAndEdgeCases() = runBlocking {
        val calc = CalculatorTool()
        assertEquals("(2 + 3) * 4^2 = 80", calc.execute("""{"expression":"(2 + 3) * 4^2"}"""))
        assertEquals("-0 = 0", calc.execute("""{"expression":"-0"}"""))
        assertTrue(calc.execute("""{"expression":"2^63"}""").contains("E18"))
    }

    @Test
    fun fileToolSanitizesTraversalAndPreservesExtension() {
        assertEquals("file.txt", FileTool.sanitizeFilename(".."))
        assertEquals("file.txt", FileTool.sanitizeFilename("."))
        assertEquals("file.txt", FileTool.sanitizeFilename(":.."))
        assertEquals("file.txt", FileTool.sanitizeFilename("_.."))
        assertEquals("env", FileTool.sanitizeFilename("$.env"))
        assertEquals("passwd", FileTool.sanitizeFilename("../../../etc/passwd"))
        assertEquals("env", FileTool.sanitizeFilename(".env"))
        val longName = "a".repeat(150) + ".md"
        val sanitized = FileTool.sanitizeFilename(longName)
        assertTrue(sanitized.length <= 120)
        assertTrue(sanitized.endsWith(".md"))
    }

    @Test
    fun fileToolExtractsAliasedArguments() {
        val args = """{"name":"notes.md","text":"hello world"}"""
        assertEquals("notes.md", FileTool.filenameArg(args))
        assertEquals("hello world", FileTool.contentArg(args))
    }

    @Test
    fun unescapeJsonStringHandlesSinglePassEscapes() {
        assertEquals("line1\nline2", unescapeJsonString("""line1\nline2"""))
        assertEquals("""\n""", unescapeJsonString("""\\n"""))
        assertEquals("""say "hi"""", unescapeJsonString("""say \"hi\""""))
        assertEquals("A", unescapeJsonString("""\u0041"""))
    }

    @Test
    fun toolStringArgAndPartialStreamingFallback() {
        assertEquals("hello\nworld", toolStringArg("""{"query":"hello\nworld"}""", "query"))
        assertEquals("weather in Par", toolPartialStringArg("""{"query": "weather in Par""", "query"))
    }

    @Test
    fun webSearchParsesCardsSkipsAdsAndDoesNotShiftSnippets() {
        val html = """
            <div class="result result--ad">
                <a class="result__a" href="https://ad.example.com">Buy Stuff</a>
                <a class="result__snippet">Sponsored</a>
            </div>
            <div class="result results_links">
                <a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Ffirst.example.com%2Fa">First &amp;amp; &lt;Title&gt;</a>
            </div>
            <div class="result results_links">
                <a class="result__a" href="https://second.example.com">Second &#x27;Result&#x27;</a>
                <a class="result__snippet">Second snippet &mdash; clean</a>
            </div>
        """.trimIndent()

        val tool = WebSearchTool(OkHttpClient())
        val hits = tool.parseResults(html, max = 5)
        assertEquals(2, hits.size)
        assertEquals("First &amp; <Title>", hits[0].title)
        assertEquals("https://first.example.com/a", hits[0].url)
        assertEquals("", hits[0].snippet)
        assertEquals("Second 'Result'", hits[1].title)
        assertEquals("Second snippet — clean", hits[1].snippet)
    }

    @Test
    fun toolRegistryRethrowsCancellationException() = runBlocking {
        val cancellingTool = object : ChatTool {
            override val name = "cancel_me"
            override val displayName = "Cancel"
            override val description = ""
            override fun definition() = functionTool(name, description, emptyMap())
            override suspend fun execute(arguments: String): String {
                throw CancellationException("user stopped")
            }
        }
        val registry = ToolRegistry(listOf(cancellingTool))
        try {
            registry.execute(ToolCall(id = "1", name = "cancel_me", arguments = "{}"))
            fail("Expected CancellationException to propagate")
        } catch (_: CancellationException) {
            // expected
        }
    }

    @Test
    fun pythonToolDelegatesToExecutor() = runBlocking {
        val fake = object : PythonExecutor {
            override suspend fun execute(code: String, timeoutMs: Long): String = "ran: $code"
            override suspend fun runtimeInfo(): Result<String> = Result.success("On-device CPython 3.14")
        }
        val tool = PythonTool(fake)
        assertEquals("ran: print(42)", tool.execute("""{"code":"print(42)"}"""))
        assertEquals("No code provided.", tool.execute("{}"))
        assertEquals("On-device CPython 3.14", tool.testRuntime().getOrThrow())
    }

    @Test
    fun fetchUrlBlocksPrivateAndMetadataAddresses() {
        listOf(
            "localhost", "localhost.", "foo.localhost.", "127.0.0.1",
            "192.168.1.1", "10.0.0.5", "169.254.169.254", "nas.local", "::1", "fd00::1",
        ).forEach { assertTrue(it, FetchUrlTool.isBlockedHost(it)) }
        assertFalse(FetchUrlTool.isBlockedHost("example.com"))
        assertTrue(FetchUrlTool.isBlockedAddress(InetAddress.getByName("169.254.169.254")))
        assertTrue(FetchUrlTool.isBlockedAddress(InetAddress.getByName("100.64.0.1")))
        assertTrue(FetchUrlTool.isBlockedAddress(InetAddress.getByName("127.0.0.1")))
        assertTrue(FetchUrlTool.isBlockedAddress(InetAddress.getByName("255.255.255.255")))
        assertTrue(FetchUrlTool.isBlockedAddress(InetAddress.getByName("64:ff9b::192.168.1.1")))
        assertFalse(FetchUrlTool.isBlockedAddress(InetAddress.getByName("93.184.216.34")))
    }

    @Test
    fun fetchUrlExtractsReadableTextFromHtml() {
        val html = """
            <html><head><title>Test &amp; Page</title><style>body{color:red}</style></head>
            <body><nav>Menu</nav><script>alert(1)</script>
            <article><h1>Hello</h1><p>First paragraph.</p><p>Second &mdash; line.</p></article>
            <footer>Copyright</footer></body></html>
        """.trimIndent()
        val text = FetchUrlTool.extractReadableHtml(html)
        assertTrue(text.contains("Test & Page"))
        assertTrue(text.contains("First paragraph."))
        assertTrue(text.contains("Second — line."))
        assertFalse(text.contains("alert(1)"))
        assertFalse(text.contains("color:red"))
        assertFalse(text.contains("Copyright"))
    }

    @Test
    fun webSearchDetectsBotChallengeAndParsesLiteFallback() {
        val tool = WebSearchTool(OkHttpClient())
        assertTrue(tool.isBotChallenge(202, "<html></html>"))
        assertTrue(tool.isBotChallenge(200, "Unfortunately, bots use DuckDuckGo too."))
        assertFalse(tool.isBotChallenge(200, "<html>normal results</html>"))

        val lite = """
            <a rel="nofollow" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fdocs.python.org%2F3%2F" class='result-link'>Python Docs</a>
            <td class='result-snippet'>Official documentation &amp; tutorials.</td>
        """.trimIndent()
        val hits = tool.parseLiteResults(lite, 5)
        assertEquals(1, hits.size)
        assertEquals("Python Docs", hits[0].title)
        assertEquals("https://docs.python.org/3/", hits[0].url)
        assertEquals("Official documentation & tutorials.", hits[0].snippet)
    }

    @Test
    fun toolRegistryCapsOversizedOutputs() {
        val huge = "a".repeat(20_000)
        val capped = ToolRegistry.capToolOutput(huge, limit = 100)
        assertTrue(capped.startsWith("a".repeat(100)))
        assertTrue(capped.contains("truncated"))
    }

    @Test
    fun detectsToolsUnsupportedServerErrors() {
        assertTrue(ChatViewModel.isToolsUnsupportedError("registry.ollama.ai/library/llama3 does not support tools"))
        assertTrue(ChatViewModel.isToolsUnsupportedError("Tool calling requires --jinja"))
        assertTrue(ChatViewModel.isToolsUnsupportedError("Pass --enable-auto-tool-choice to use tools"))
        assertFalse(ChatViewModel.isToolsUnsupportedError("HTTP 500 Internal Server Error"))
    }

    @Test
    fun attachedFilesRoundTripThroughMessageEncoding() {
        val files = listOf(AttachedFile("main.py", "print(42)"), AttachedFile("notes.txt", "hello"))
        val encoded = composeMessageWithFiles("Explain these files", files)
        val parsed = parseMessageAttachments(encoded)
        assertEquals("Explain these files", parsed.text)
        assertEquals(2, parsed.files.size)
        assertEquals("main.py", parsed.files[0].name)
        assertEquals("print(42)", parsed.files[0].content)
    }
}
