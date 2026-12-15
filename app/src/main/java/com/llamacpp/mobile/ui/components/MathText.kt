package com.llamacpp.mobile.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.llamacpp.mobile.ui.theme.LocalLlamaColors
import kotlinx.coroutines.delay

// ---- Public Markdown <-> Math segmentation --------------------------------

internal sealed interface MathSegment {
    data class Markdown(val text: String) : MathSegment
    data class DisplayMath(val latex: String) : MathSegment
}

/**
 * Splits markdown into prose chunks and display-math blocks (`$$...$$` and
 * `\[...\]`), ignoring anything inside fenced code blocks (`` ``` `` / `~~~`).
 */
internal fun splitDisplayMathSegments(content: String): List<MathSegment> {
    if (!content.contains("$$") && !content.contains("\\[")) {
        return listOf(MathSegment.Markdown(content))
    }
    val out = ArrayList<MathSegment>()
    val buf = StringBuilder()
    var i = 0
    val n = content.length
    var inFence: String? = null
    var inlineCodeTicks = 0
    var lineStart = true

    fun flushMarkdown() {
        val text = buf.toString()
        if (text.isNotBlank()) out.add(MathSegment.Markdown(text))
        buf.setLength(0)
    }

    while (i < n) {
        if (lineStart && inlineCodeTicks == 0) {
            var j = i
            while (j < n && (content[j] == ' ' || content[j] == '\t')) j++
            if (inFence == null) {
                when {
                    content.startsWith("```", j) -> inFence = "```"
                    content.startsWith("~~~", j) -> inFence = "~~~"
                }
            } else if (content.startsWith(inFence, j)) {
                inFence = null
                val lineEnd = content.indexOf('\n', i).let { if (it == -1) n else it + 1 }
                buf.append(content, i, lineEnd)
                i = lineEnd
                lineStart = true
                continue
            }
        }

        if (inFence == null && content[i] == '`') {
            var ticks = 0
            while (i + ticks < n && content[i + ticks] == '`') ticks++
            if (inlineCodeTicks == 0) {
                inlineCodeTicks = ticks
            } else if (inlineCodeTicks == ticks) {
                inlineCodeTicks = 0
            }
            repeat(ticks) { buf.append('`') }
            i += ticks
            lineStart = false
            continue
        }

        if (inFence == null && inlineCodeTicks == 0) {
            // $$ ... $$
            if (i + 1 < n && content[i] == '$' && content[i + 1] == '$' && (i == 0 || content[i - 1] != '\\')) {
                val close = findUnescaped(content, "$$", i + 2)
                if (close != -1) {
                    val latex = content.substring(i + 2, close).trim()
                    if (latex.isNotEmpty()) {
                        flushMarkdown()
                        out.add(MathSegment.DisplayMath(latex))
                        i = close + 2
                        lineStart = false
                        continue
                    }
                }
            }
            // \[ ... \]
            if (i + 1 < n && content[i] == '\\' && content[i + 1] == '[') {
                val close = content.indexOf("\\]", i + 2)
                if (close != -1) {
                    val latex = content.substring(i + 2, close).trim()
                    if (latex.isNotEmpty()) {
                        flushMarkdown()
                        out.add(MathSegment.DisplayMath(latex))
                        i = close + 2
                        lineStart = false
                        continue
                    }
                }
            }
        }

        val ch = content[i]
        buf.append(ch)
        lineStart = ch == '\n'
        i++
    }
    flushMarkdown()
    return out
}

private fun findUnescaped(text: String, needle: String, start: Int): Int {
    var idx = text.indexOf(needle, start)
    while (idx != -1) {
        if (idx == 0 || text[idx - 1] != '\\') return idx
        idx = text.indexOf(needle, idx + 1)
    }
    return -1
}

/**
 * Replaces inline math (`$...$` and `\(...\)`) outside code blocks/inline code
 * with clean Unicode math notation, while leaving currency like `$10,000` untouched.
 */
internal fun replaceInlineMath(markdown: String): String {
    if (!markdown.contains('$') && !markdown.contains("\\(")) return markdown
    val out = StringBuilder(markdown.length)
    var i = 0
    val n = markdown.length
    var inFence: String? = null
    var inlineCodeTicks = 0
    var lineStart = true

    while (i < n) {
        if (lineStart && inlineCodeTicks == 0) {
            var j = i
            while (j < n && (markdown[j] == ' ' || markdown[j] == '\t')) j++
            if (inFence == null) {
                when {
                    markdown.startsWith("```", j) -> inFence = "```"
                    markdown.startsWith("~~~", j) -> inFence = "~~~"
                }
            } else if (markdown.startsWith(inFence, j)) {
                inFence = null
                val lineEnd = markdown.indexOf('\n', i).let { if (it == -1) n else it + 1 }
                out.append(markdown, i, lineEnd)
                i = lineEnd
                lineStart = true
                continue
            }
        }

        val ch = markdown[i]
        if (inFence == null && ch == '`') {
            var ticks = 0
            while (i + ticks < n && markdown[i + ticks] == '`') ticks++
            if (inlineCodeTicks == 0) {
                inlineCodeTicks = ticks
            } else if (inlineCodeTicks == ticks) {
                inlineCodeTicks = 0
            }
            repeat(ticks) { out.append('`') }
            i += ticks
            lineStart = false
            continue
        }

        if (inFence == null && inlineCodeTicks == 0) {
            // \( ... \)
            if (ch == '\\' && i + 1 < n && markdown[i + 1] == '(') {
                val close = markdown.indexOf("\\)", i + 2)
                if (close != -1 && !markdown.substring(i + 2, close).contains('\n')) {
                    val expr = markdown.substring(i + 2, close).trim()
                    if (expr.isNotEmpty()) {
                        out.append(latexToUnicode(expr))
                        i = close + 2
                        lineStart = false
                        continue
                    }
                }
            }
            // $ ... $ (single dollar, not $$ and not currency)
            if (ch == '$' &&
                (i == 0 || markdown[i - 1] != '\\') &&
                (i + 1 < n && markdown[i + 1] != '$' && !markdown[i + 1].isWhitespace())
            ) {
                val close = findInlineDollarEnd(markdown, i + 1)
                if (close != -1) {
                    val expr = markdown.substring(i + 1, close)
                    if (looksLikeInlineMath(expr)) {
                        out.append(latexToUnicode(expr))
                        i = close + 1
                        lineStart = false
                        continue
                    }
                }
            }
        }

        out.append(ch)
        lineStart = ch == '\n'
        i++
    }
    return out.toString()
}

private fun findInlineDollarEnd(text: String, start: Int): Int {
    var i = start
    while (i < text.length) {
        val ch = text[i]
        if (ch == '\n') return -1
        if (ch == '\\') {
            i += 2
            continue
        }
        if (ch == '$') {
            val next = text.getOrNull(i + 1)
            if (i > start && !text[i - 1].isWhitespace() && next != '$' && (next == null || !next.isDigit())) {
                return i
            }
            return -1
        }
        i++
    }
    return -1
}

/** Rejects prose spans between two currency signs like "$10,000 grows at 7% to $80,000". */
private fun looksLikeInlineMath(expr: String): Boolean {
    val trimmed = expr.trim()
    if (trimmed.isBlank() || trimmed.length > 160) return false
    // Currency ranges like "$10-$20" or "$5/$10" end with a bare operator right before the next "$".
    if (CURRENCY_RANGE.matches(trimmed)) return false
    // Currency amounts like "10,000 grows ..." start with digits and contain ordinary English words.
    val hasMathSignal = trimmed.contains('\\') ||
        trimmed.contains('^') ||
        trimmed.contains('_') ||
        trimmed.contains('=') ||
        trimmed.contains('<') ||
        trimmed.contains('>') ||
        trimmed.contains('+') ||
        trimmed.contains('*') ||
        trimmed.contains('/') ||
        trimmed.contains('{') ||
        trimmed.contains('}')
    if (hasMathSignal) return true
    // Allow short variable/number/function spans like `$x$`, `$n$`, `$f(x)$`, `$-1$`, `$(a, b)$`.
    val words = trimmed.split(Regex("\\s+"))
    return words.size <= 2 && trimmed.none { it == '$' } && !CURRENCY_PREFIX.matches(trimmed)
}

private val CURRENCY_PREFIX = Regex("""^\d[\d,]*(?:\.\d+)?(?:\s+[A-Za-z]{2,})?$""")
private val CURRENCY_RANGE = Regex("""^\d[\d,]*(?:\.\d+)?(?:\s*(?:[-–—/]|to)\s*)$""")

// ---- Native LaTeX AST Parser ----------------------------------------------

internal sealed interface MathNode {
    data class Row(val items: List<MathNode>) : MathNode
    data class Text(val value: String, val italic: Boolean = false, val bold: Boolean = false) : MathNode
    data class Fraction(val num: MathNode, val den: MathNode) : MathNode
    data class Sqrt(val radicand: MathNode, val index: MathNode? = null) : MathNode
    data class Script(val base: MathNode, val sup: MathNode? = null, val sub: MathNode? = null) : MathNode
    data class BigOp(val symbol: String, val upper: MathNode? = null, val lower: MathNode? = null) : MathNode
    data class Delimited(val left: String, val right: String, val body: MathNode) : MathNode
    data class Matrix(val rows: List<List<MathNode>>, val left: String, val right: String) : MathNode
    data class Accent(val mark: String, val body: MathNode) : MathNode
    data class Space(val widthEm: Float) : MathNode
}

internal fun parseLatex(input: String): MathNode = LatexParser(input).parseUntil()

private class LatexParser(private val src: String) {
    private var pos = 0

    fun parseUntil(stopAt: Set<String> = emptySet()): MathNode {
        val items = ArrayList<MathNode>()
        while (pos < src.length) {
            skipSpaces()
            if (pos >= src.length) break
            if (stopAt.any { src.startsWith(it, pos) }) break
            if (src[pos] == '}') break

            val atom = parseAtom() ?: break
            var node: MathNode = atom

            // Attach postfix superscripts/subscripts (`^` / `_`) in any order.
            var sup: MathNode? = null
            var sub: MathNode? = null
            while (true) {
                skipSpaces()
                if (pos < src.length && src[pos] == '^') {
                    pos++
                    sup = parseGroupOrAtom()
                } else if (pos < src.length && src[pos] == '_') {
                    pos++
                    sub = parseGroupOrAtom()
                } else {
                    break
                }
            }

            node = when {
                node is MathNode.BigOp && (sup != null || sub != null) ->
                    node.copy(upper = sup ?: node.upper, lower = sub ?: node.lower)
                sup != null || sub != null ->
                    MathNode.Script(base = node, sup = sup, sub = sub)
                else -> node
            }
            items.add(node)
        }
        return if (items.size == 1) items[0] else MathNode.Row(items)
    }

    private fun parseGroupOrAtom(): MathNode {
        skipSpaces()
        if (pos >= src.length) return MathNode.Text("")
        if (src[pos] == '{') {
            pos++
            val inner = parseUntil()
            if (pos < src.length && src[pos] == '}') pos++
            return inner
        }
        return parseAtom() ?: MathNode.Text("")
    }

    private fun parseOptionalBracket(): MathNode? {
        skipSpaces()
        if (pos >= src.length || src[pos] != '[') return null
        pos++
        val inner = parseUntil(setOf("]"))
        if (pos < src.length && src[pos] == ']') pos++
        return inner
    }

    private fun parseAtom(): MathNode? {
        skipSpaces()
        if (pos >= src.length) return null
        val ch = src[pos]
        return when {
            ch == '{' -> {
                pos++
                val inner = parseUntil()
                if (pos < src.length && src[pos] == '}') pos++
                inner
            }
            ch == '\\' -> parseCommand()
            ch.isDigit() -> {
                val start = pos
                while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
                MathNode.Text(src.substring(start, pos), italic = false)
            }
            ch.isLetter() -> {
                pos++
                MathNode.Text(ch.toString(), italic = true)
            }
            ch == '-' -> {
                pos++
                MathNode.Text("−", italic = false)
            }
            ch == ',' -> {
                pos++
                MathNode.Text(", ", italic = false)
            }
            ch in "+=<>" -> {
                pos++
                MathNode.Text(" $ch ", italic = false)
            }
            else -> {
                pos++
                MathNode.Text(ch.toString(), italic = false)
            }
        }
    }

    private fun parseCommand(): MathNode {
        pos++ // consume '\'
        if (pos >= src.length) return MathNode.Text("")
        val first = src[pos]
        if (!first.isLetter()) {
            pos++
            return when (first) {
                ',', ';' -> MathNode.Space(0.25f)
                ':' -> MathNode.Space(0.2f)
                '!' -> MathNode.Space(0f)
                ' ' -> MathNode.Space(0.35f)
                '\\' -> MathNode.Text("\n")
                '{', '}', '%', '$', '&', '#', '_' -> MathNode.Text(first.toString())
                '|' -> MathNode.Text("‖")
                else -> MathNode.Text(first.toString())
            }
        }

        val start = pos
        while (pos < src.length && src[pos].isLetter()) pos++
        val cmd = src.substring(start, pos)

        return when (cmd) {
            "frac", "dfrac", "tfrac", "cfrac" -> {
                val num = parseGroupOrAtom()
                val den = parseGroupOrAtom()
                MathNode.Fraction(num, den)
            }
            "sqrt" -> {
                val idx = parseOptionalBracket()
                val rad = parseGroupOrAtom()
                MathNode.Sqrt(rad, idx)
            }
            "left" -> {
                val leftDelim = readDelimiter()
                val body = parseUntil(setOf("\\right"))
                val rightDelim = if (src.startsWith("\\right", pos)) {
                    pos += 6
                    readDelimiter()
                } else {
                    ""
                }
                MathNode.Delimited(leftDelim, rightDelim, body)
            }
            "right" -> MathNode.Text("")
            "begin" -> parseEnvironment()
            "text", "textrm", "mathrm", "operatorname", "mbox" -> {
                MathNode.Text(readRawBraced(), italic = false)
            }
            "mathbf", "boldsymbol", "bm" -> {
                MathNode.Text(readRawBraced(), italic = false, bold = true)
            }
            "mathbb" -> {
                val raw = readRawBraced()
                MathNode.Text(raw.map { BLACKBOARD_BOLD[it] ?: it }.joinToString(""), italic = false)
            }
            "mathcal" -> {
                val raw = readRawBraced()
                MathNode.Text(raw.map { CALLIGRAPHIC[it] ?: it.toString() }.joinToString(""), italic = true)
            }
            "vec" -> MathNode.Accent("→", parseGroupOrAtom())
            "hat", "widehat" -> MathNode.Accent("^", parseGroupOrAtom())
            "bar", "overline" -> MathNode.Accent("¯", parseGroupOrAtom())
            "tilde", "widetilde" -> MathNode.Accent("~", parseGroupOrAtom())
            "dot" -> MathNode.Accent("·", parseGroupOrAtom())
            "ddot" -> MathNode.Accent("··", parseGroupOrAtom())
            "quad" -> MathNode.Space(0.8f)
            "qquad" -> MathNode.Space(1.4f)
            "sum" -> MathNode.BigOp("∑")
            "prod" -> MathNode.BigOp("∏")
            "int" -> MathNode.BigOp("∫")
            "iint" -> MathNode.BigOp("∬")
            "iiint" -> MathNode.BigOp("∭")
            "oint" -> MathNode.BigOp("∮")
            "bigcup" -> MathNode.BigOp("⋃")
            "bigcap" -> MathNode.BigOp("⋂")
            "lim" -> MathNode.BigOp("lim")
            "limits", "nolimits", "displaystyle", "textstyle", "scriptstyle", "big", "Big", "bigg", "Bigg" -> MathNode.Text("")
            in NAMED_FUNCTIONS -> MathNode.Text(cmd, italic = false)
            else -> MathNode.Text(LATEX_SYMBOLS[cmd] ?: cmd, italic = false)
        }
    }

    private fun parseEnvironment(): MathNode {
        val env = readRawBraced().trim()
        val endTag = "\\end{$env}"
        val rows = ArrayList<List<MathNode>>()
        var currentRow = ArrayList<MathNode>()

        while (pos < src.length && !src.startsWith(endTag, pos)) {
            val cell = parseUntil(setOf("&", "\\\\", endTag))
            currentRow.add(cell)
            when {
                src.startsWith("&", pos) -> pos++
                src.startsWith("\\\\", pos) -> {
                    pos += 2
                    // Skip optional spacing argument like \\[4pt]
                    if (pos < src.length && src[pos] == '[') {
                        val close = src.indexOf(']', pos)
                        if (close != -1) pos = close + 1
                    }
                    rows.add(currentRow)
                    currentRow = ArrayList()
                }
                src.startsWith(endTag, pos) -> break
                else -> break
            }
        }
        if (currentRow.isNotEmpty()) rows.add(currentRow)
        if (src.startsWith(endTag, pos)) pos += endTag.length

        val (left, right) = when (env) {
            "pmatrix" -> "(" to ")"
            "bmatrix" -> "[" to "]"
            "Bmatrix" -> "{" to "}"
            "vmatrix" -> "|" to "|"
            "Vmatrix" -> "‖" to "‖"
            "cases" -> "{" to ""
            else -> "" to ""
        }
        return MathNode.Matrix(rows, left, right)
    }

    private fun readDelimiter(): String {
        skipSpaces()
        if (pos >= src.length) return ""
        return when (val c = src[pos]) {
            '.' -> { pos++; "" }
            '\\', -> {
                pos++
                if (pos >= src.length) return ""
                val next = src[pos]
                if (!next.isLetter()) {
                    pos++
                    if (next == '|') "‖" else next.toString()
                } else {
                    val s = pos
                    while (pos < src.length && src[pos].isLetter()) pos++
                    LATEX_SYMBOLS[src.substring(s, pos)] ?: ""
                }
            }
            else -> { pos++; c.toString() }
        }
    }

    private fun readRawBraced(): String {
        skipSpaces()
        if (pos >= src.length) return ""
        if (src[pos] != '{') {
            val ch = src[pos++]
            return ch.toString()
        }
        pos++
        var depth = 1
        val start = pos
        while (pos < src.length && depth > 0) {
            when (src[pos]) {
                '\\' -> pos += 2
                '{' -> { depth++; pos++ }
                '}' -> { depth--; if (depth > 0) pos++ }
                else -> pos++
            }
        }
        val content = src.substring(start, pos.coerceAtMost(src.length))
        if (pos < src.length && src[pos] == '}') pos++
        return content
    }

    private fun skipSpaces() {
        while (pos < src.length && src[pos].isWhitespace()) pos++
    }
}

// ---- Inline Unicode converter ---------------------------------------------

internal fun latexToUnicode(latex: String): String = renderUnicode(parseLatex(latex)).replace(Regex(" {2,}"), " ").trim()

private fun renderUnicode(node: MathNode): String = when (node) {
    is MathNode.Row -> node.items.joinToString("") { renderUnicode(it) }
    is MathNode.Text -> node.value
    is MathNode.Space -> if (node.widthEm > 0f) " " else ""
    is MathNode.Fraction -> {
        val n = renderUnicode(node.num).trim()
        val d = renderUnicode(node.den).trim()
        val ns = if (n.contains(' ') || n.contains('+') || n.contains('−')) "($n)" else n
        val ds = if (d.contains(' ') || d.contains('+') || d.contains('−')) "($d)" else d
        "$ns/$ds"
    }
    is MathNode.Sqrt -> {
        val rad = renderUnicode(node.radicand).trim()
        val prefix = node.index?.let { toSuperscript(renderUnicode(it)) }.orEmpty()
        if (rad.length == 1) "${prefix}√$rad" else "${prefix}√($rad)"
    }
    is MathNode.Script -> {
        val b = renderUnicode(node.base)
        val sub = node.sub?.let { toSubscript(renderUnicode(it).trim()) }.orEmpty()
        val sup = node.sup?.let { toSuperscript(renderUnicode(it).trim()) }.orEmpty()
        "$b$sub$sup"
    }
    is MathNode.BigOp -> {
        val lower = node.lower?.let { toSubscript(renderUnicode(it).trim()) }.orEmpty()
        val upper = node.upper?.let { toSuperscript(renderUnicode(it).trim()) }.orEmpty()
        "${node.symbol}$lower$upper "
    }
    is MathNode.Delimited -> "${node.left}${renderUnicode(node.body)}${node.right}"
    is MathNode.Matrix -> {
        val body = node.rows.joinToString("; ") { r -> r.joinToString(", ") { renderUnicode(it).trim() } }
        "${node.left}$body${node.right}"
    }
    is MathNode.Accent -> {
        val b = renderUnicode(node.body)
        val combining = when (node.mark) {
            "→" -> "\u20D7"
            "^" -> "\u0302"
            "¯" -> "\u0304"
            "~" -> "\u0303"
            "·" -> "\u0307"
            "··" -> "\u0308"
            else -> ""
        }
        if (b.length == 1 && combining.isNotEmpty()) "$b$combining" else b
    }
}

private fun toSuperscript(text: String): String {
    val compact = text.replace(" ", "")
    if (compact.isNotEmpty() && compact.all { it in SUPERSCRIPTS }) {
        return compact.map { SUPERSCRIPTS[it]!! }.joinToString("")
    }
    return "^($text)"
}

private fun toSubscript(text: String): String {
    val compact = text.replace(" ", "")
    if (compact.isNotEmpty() && compact.all { it in SUBSCRIPTS }) {
        return compact.map { SUBSCRIPTS[it]!! }.joinToString("")
    }
    return "_($text)"
}

// ---- Native Compose Display Math Renderer ---------------------------------

/** Renders a display-math (`$$...$$` / `\[...\]`) card natively at 120fps with tap-to-copy LaTeX. */
@Composable
fun DisplayMathBlock(
    latex: String,
    modifier: Modifier = Modifier,
) {
    val ast = remember(latex) { parseLatex(latex) }
    val context = LocalContext.current
    val colors = LocalLlamaColors.current
    var copied by remember(latex) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1_500L)
            copied = false
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.codeBackground,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Box(Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 18.dp, end = 40.dp, top = 16.dp, bottom = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                MathNodeView(
                    node = ast,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                            ?.setPrimaryClip(ClipData.newPlainText("latex", latex))
                        copied = true
                    }
                    .padding(6.dp),
            ) {
                AnimatedContent(targetState = copied, label = "mathCopy") { isCopied ->
                    Icon(
                        imageVector = if (isCopied) AppIcons.Check else AppIcons.Copy,
                        contentDescription = if (isCopied) "Copied LaTeX" else "Copy LaTeX",
                        modifier = Modifier.size(13.dp),
                        tint = if (isCopied) colors.statusOnline else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun MathNodeView(
    node: MathNode,
    fontSize: TextUnit,
    color: Color,
) {
    when (node) {
        is MathNode.Row -> Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            node.items.forEach { child ->
                MathNodeView(child, fontSize, color)
            }
        }

        is MathNode.Text -> {
            if (node.value.isNotEmpty()) {
                Text(
                    text = node.value,
                    fontFamily = FontFamily.Serif,
                    fontSize = fontSize,
                    lineHeight = fontSize * 1.25f,
                    fontStyle = if (node.italic) FontStyle.Italic else FontStyle.Normal,
                    fontWeight = if (node.bold) FontWeight.Bold else FontWeight.Normal,
                    color = color,
                )
            }
        }

        is MathNode.Space -> {
            if (node.widthEm > 0f) {
                Spacer(Modifier.width((fontSize.value * node.widthEm).dp))
            }
        }

        is MathNode.Fraction -> {
            val childSize = (fontSize.value * 0.84f).coerceAtLeast(10f).sp
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(IntrinsicSize.Max)
                    .padding(horizontal = 3.dp),
            ) {
                Box(Modifier.padding(horizontal = 4.dp, vertical = 1.dp), contentAlignment = Alignment.Center) {
                    MathNodeView(node.num, childSize, color)
                }
                HorizontalDivider(
                    thickness = 1.1.dp,
                    color = color.copy(alpha = 0.85f),
                    modifier = Modifier.fillMaxWidth(),
                )
                Box(Modifier.padding(horizontal = 4.dp, vertical = 1.dp), contentAlignment = Alignment.Center) {
                    MathNodeView(node.den, childSize, color)
                }
            }
        }

        is MathNode.Sqrt -> {
            val idxSize = (fontSize.value * 0.62f).coerceAtLeast(9f).sp
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 2.dp),
            ) {
                if (node.index != null) {
                    Box(Modifier.padding(end = 1.dp, bottom = 8.dp)) {
                        MathNodeView(node.index, idxSize, color)
                    }
                }
                Box(
                    modifier = Modifier
                        .drawBehind {
                            val strokePx = 1.3.dp.toPx()
                            val radW = 10.dp.toPx()
                            val path = Path().apply {
                                moveTo(0f, size.height * 0.58f)
                                lineTo(radW * 0.30f, size.height * 0.54f)
                                lineTo(radW * 0.62f, size.height - strokePx)
                                lineTo(radW, strokePx)
                                lineTo(size.width, strokePx)
                            }
                            drawPath(
                                path = path,
                                color = color,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }
                        .padding(start = 12.dp, top = 3.dp, end = 3.dp, bottom = 1.dp),
                ) {
                    MathNodeView(node.radicand, fontSize, color)
                }
            }
        }

        is MathNode.Script -> {
            val scriptSize = (fontSize.value * 0.70f).coerceAtLeast(9.5f).sp
            Row(verticalAlignment = Alignment.CenterVertically) {
                MathNodeView(node.base, fontSize, color)
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(start = 1.dp),
                ) {
                    if (node.sup != null) {
                        Box(Modifier.padding(bottom = if (node.sub != null) 2.dp else 7.dp)) {
                            MathNodeView(node.sup, scriptSize, color)
                        }
                    }
                    if (node.sub != null) {
                        Box(Modifier.padding(top = if (node.sup != null) 2.dp else 7.dp)) {
                            MathNodeView(node.sub, scriptSize, color)
                        }
                    }
                }
            }
        }

        is MathNode.BigOp -> {
            val limitSize = (fontSize.value * 0.68f).coerceAtLeast(9.5f).sp
            val opSize = if (node.symbol == "lim") fontSize else (fontSize.value * 1.45f).sp
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 4.dp),
            ) {
                if (node.upper != null) {
                    MathNodeView(node.upper, limitSize, color)
                }
                Text(
                    text = node.symbol,
                    fontFamily = FontFamily.Serif,
                    fontSize = opSize,
                    lineHeight = opSize,
                    color = color,
                )
                if (node.lower != null) {
                    MathNodeView(node.lower, limitSize, color)
                }
            }
        }

        is MathNode.Delimited -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (node.left.isNotEmpty()) {
                    Text(
                        text = node.left,
                        fontFamily = FontFamily.Serif,
                        fontSize = (fontSize.value * 1.25f).sp,
                        color = color,
                        modifier = Modifier.padding(end = 1.dp),
                    )
                }
                MathNodeView(node.body, fontSize, color)
                if (node.right.isNotEmpty()) {
                    Text(
                        text = node.right,
                        fontFamily = FontFamily.Serif,
                        fontSize = (fontSize.value * 1.25f).sp,
                        color = color,
                        modifier = Modifier.padding(start = 1.dp),
                    )
                }
            }
        }

        is MathNode.Matrix -> {
            val cellSize = (fontSize.value * 0.90f).sp
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 3.dp)) {
                if (node.left.isNotEmpty()) {
                    MatrixBracket(symbol = node.left, rowCount = node.rows.size.coerceAtLeast(1), color = color)
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 6.dp),
                ) {
                    node.rows.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            row.forEach { cell ->
                                MathNodeView(cell, cellSize, color)
                            }
                        }
                    }
                }
                if (node.right.isNotEmpty()) {
                    MatrixBracket(symbol = node.right, rowCount = node.rows.size.coerceAtLeast(1), color = color)
                }
            }
        }

        is MathNode.Accent -> {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (node.mark == "¯") {
                    Box(
                        Modifier
                            .drawBehind {
                                drawLine(
                                    color = color,
                                    start = Offset(0f, 1.dp.toPx()),
                                    end = Offset(size.width, 1.dp.toPx()),
                                    strokeWidth = 1.1.dp.toPx(),
                                )
                            }
                            .padding(top = 3.dp),
                    ) {
                        MathNodeView(node.body, fontSize, color)
                    }
                } else {
                    Text(
                        text = node.mark,
                        fontFamily = FontFamily.Serif,
                        fontSize = (fontSize.value * 0.65f).sp,
                        lineHeight = (fontSize.value * 0.65f).sp,
                        color = color,
                    )
                    MathNodeView(node.body, fontSize, color)
                }
            }
        }
    }
}

@Composable
private fun MatrixBracket(symbol: String, rowCount: Int, color: Color) {
    val height = (rowCount * 24).coerceAtLeast(28).dp
    Canvas(Modifier.width(9.dp).height(height)) {
        val sw = 1.4.dp.toPx()
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (symbol) {
            "[" -> drawPath(
                Path().apply { moveTo(w, sw); lineTo(sw, sw); lineTo(sw, h - sw); lineTo(w, h - sw) },
                color,
                style = stroke,
            )
            "]" -> drawPath(
                Path().apply { moveTo(0f, sw); lineTo(w - sw, sw); lineTo(w - sw, h - sw); lineTo(0f, h - sw) },
                color,
                style = stroke,
            )
            "(" -> drawPath(
                Path().apply { moveTo(w, sw); cubicTo(sw, h * 0.25f, sw, h * 0.75f, w, h - sw) },
                color,
                style = stroke,
            )
            ")" -> drawPath(
                Path().apply { moveTo(0f, sw); cubicTo(w - sw, h * 0.25f, w - sw, h * 0.75f, 0f, h - sw) },
                color,
                style = stroke,
            )
            "{" -> drawPath(
                Path().apply {
                    moveTo(w, sw)
                    cubicTo(w * 0.35f, sw, w * 0.55f, h * 0.45f, sw, h * 0.5f)
                    cubicTo(w * 0.55f, h * 0.55f, w * 0.35f, h - sw, w, h - sw)
                },
                color,
                style = stroke,
            )
            "}" -> drawPath(
                Path().apply {
                    moveTo(0f, sw)
                    cubicTo(w * 0.65f, sw, w * 0.45f, h * 0.45f, w - sw, h * 0.5f)
                    cubicTo(w * 0.45f, h * 0.55f, w * 0.65f, h - sw, 0f, h - sw)
                },
                color,
                style = stroke,
            )
            "|" -> drawLine(color, Offset(w / 2f, sw), Offset(w / 2f, h - sw), sw)
            "‖" -> {
                drawLine(color, Offset(w * 0.3f, sw), Offset(w * 0.3f, h - sw), sw)
                drawLine(color, Offset(w * 0.7f, sw), Offset(w * 0.7f, h - sw), sw)
            }
        }
    }
}

// ---- Symbol tables --------------------------------------------------------

private val NAMED_FUNCTIONS = setOf(
    "sin", "cos", "tan", "cot", "sec", "csc", "arcsin", "arccos", "arctan",
    "sinh", "cosh", "tanh", "log", "ln", "exp", "det", "dim", "ker", "gcd",
    "max", "min", "sup", "inf", "arg", "deg", "mod", "Pr", "hom",
)

private val BLACKBOARD_BOLD = mapOf(
    'C' to 'ℂ', 'H' to 'ℍ', 'N' to 'ℕ', 'P' to 'ℙ', 'Q' to 'ℚ', 'R' to 'ℝ', 'Z' to 'ℤ',
)

private val CALLIGRAPHIC: Map<Char, String> = mapOf(
    'A' to "𝒜", 'B' to "ℬ", 'C' to "𝒞", 'D' to "𝒟", 'E' to "ℰ", 'F' to "ℱ",
    'G' to "𝒢", 'H' to "ℋ", 'I' to "ℐ", 'J' to "𝒥", 'K' to "𝒦", 'L' to "ℒ",
    'M' to "ℳ", 'N' to "𝒩", 'O' to "𝒪", 'P' to "𝒫", 'Q' to "𝒬", 'R' to "ℛ",
    'S' to "𝒮", 'T' to "𝒯", 'U' to "𝒰", 'V' to "𝒱", 'W' to "𝒲", 'X' to "𝒳",
    'Y' to "𝒴", 'Z' to "𝒵",
)

private val SUPERSCRIPTS = mapOf(
    '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
    '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
    '+' to '⁺', '-' to '⁻', '−' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾',
    'n' to 'ⁿ', 'i' to 'ⁱ', 'x' to 'ˣ', 'y' to 'ʸ', 'k' to 'ᵏ', 't' to 'ᵗ',
)

private val SUBSCRIPTS = mapOf(
    '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
    '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
    '+' to '₊', '-' to '₋', '−' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
    'a' to 'ₐ', 'e' to 'ₑ', 'i' to 'ᵢ', 'j' to 'ⱼ', 'k' to 'ₖ', 'm' to 'ₘ',
    'n' to 'ₙ', 'o' to 'ₒ', 'p' to 'ₚ', 'r' to 'ᵣ', 's' to 'ₛ', 't' to 'ₜ',
    'u' to 'ᵤ', 'v' to 'ᵥ', 'x' to 'ₓ',
)

private val LATEX_SYMBOLS = mapOf(
    // Lowercase Greek
    "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ",
    "epsilon" to "ε", "varepsilon" to "ε", "zeta" to "ζ", "eta" to "η",
    "theta" to "θ", "vartheta" to "ϑ", "iota" to "ι", "kappa" to "κ",
    "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ",
    "pi" to "π", "varpi" to "ϖ", "rho" to "ρ", "varrho" to "ϱ",
    "sigma" to "σ", "varsigma" to "ς", "tau" to "τ", "upsilon" to "υ",
    "phi" to "φ", "varphi" to "ϕ", "chi" to "χ", "psi" to "ψ", "omega" to "ω",
    // Uppercase Greek
    "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ",
    "Xi" to "Ξ", "Pi" to "Π", "Sigma" to "Σ", "Upsilon" to "Υ",
    "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω",
    // Operators & Relations
    "pm" to " ± ", "mp" to " ∓ ", "times" to " × ", "cdot" to " · ", "div" to " ÷ ",
    "ast" to " ∗ ", "star" to " ⋆ ", "circ" to " ∘ ", "bullet" to " • ",
    "oplus" to " ⊕ ", "otimes" to " ⊗ ", "odot" to " ⊙ ",
    "leq" to " ≤ ", "le" to " ≤ ", "geq" to " ≥ ", "ge" to " ≥ ",
    "neq" to " ≠ ", "ne" to " ≠ ", "approx" to " ≈ ", "equiv" to " ≡ ",
    "sim" to " ∼ ", "simeq" to " ≃ ", "cong" to " ≅ ", "propto" to " ∝ ",
    "ll" to " ≪ ", "gg" to " ≫ ", "perp" to " ⊥ ", "parallel" to " ∥ ",
    "in" to " ∈ ", "notin" to " ∉ ", "ni" to " ∋ ", "subset" to " ⊂ ",
    "subseteq" to " ⊆ ", "supset" to " ⊃ ", "supseteq" to " ⊇ ",
    "cup" to " ∪ ", "cap" to " ∩ ", "setminus" to " ∖ ", "emptyset" to "∅", "varnothing" to "∅",
    // Logic & Arrows
    "forall" to "∀", "exists" to "∃", "nexists" to "∄", "neg" to "¬", "lnot" to "¬",
    "land" to " ∧ ", "wedge" to " ∧ ", "lor" to " ∨ ", "vee" to " ∨ ",
    "to" to " → ", "rightarrow" to " → ", "leftarrow" to " ← ", "leftrightarrow" to " ↔ ",
    "Rightarrow" to " ⇒ ", "Leftarrow" to " ⇐ ", "Leftrightarrow" to " ⇔ ", "iff" to " ⟺ ",
    "implies" to " ⟹ ", "mapsto" to " ↦ ", "uparrow" to "↑", "downarrow" to "↓",
    // Calculus & Misc
    "infty" to "∞", "partial" to "∂", "nabla" to "∇", "hbar" to "ℏ", "ell" to "ℓ",
    "aleph" to "ℵ", "Re" to "ℜ", "Im" to "ℑ", "wp" to "℘",
    "ldots" to "…", "cdots" to "⋯", "dots" to "…", "vdots" to "⋮", "ddots" to "⋱",
    "therefore" to " ∴ ", "because" to " ∵ ", "angle" to "∠", "degree" to "°",
    "prime" to "′", "dagger" to "†", "ddagger" to "‡", "checkmark" to "✓",
    "langle" to "⟨", "rangle" to "⟩", "lceil" to "⌈", "rceil" to "⌉",
    "lfloor" to "⌊", "rfloor" to "⌋", "lvert" to "|", "rvert" to "|", "lVert" to "‖", "rVert" to "‖",
    "mid" to " | ", "colon" to ": ",
)
