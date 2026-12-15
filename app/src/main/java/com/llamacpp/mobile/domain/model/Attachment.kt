package com.llamacpp.mobile.domain.model

import androidx.compose.runtime.Immutable

/** A text/code file attached to a user message. */
@Immutable
data class AttachedFile(
    val name: String,
    val content: String,
) {
    val sizeBytes: Long get() = content.toByteArray(Charsets.UTF_8).size.toLong()
}

/** Parsed user message separating attached files from the user's typed prompt. */
data class ParsedAttachments(
    val files: List<AttachedFile>,
    val text: String,
)

private const val BLOCK_START = "<attached_file name=\""
private const val BLOCK_MID = "\">\n"
private const val BLOCK_END = "\n</attached_file>"
private val ATTACHED_REGEX = Regex(
    """<attached_file name="([^"]+)">\n(.*?)\n</attached_file>""",
    RegexOption.DOT_MATCHES_ALL,
)

/** Combines attached text files and typed prompt into one model-friendly string. */
fun composeMessageWithFiles(text: String, files: List<AttachedFile>): String {
    if (files.isEmpty()) return text
    return buildString {
        files.forEach { file ->
            val safeName = file.name.replace("\"", "'").replace('\n', ' ').trim().ifBlank { "file.txt" }
            append(BLOCK_START).append(safeName).append(BLOCK_MID)
            append(file.content.trimEnd())
            append(BLOCK_END).append("\n\n")
        }
        append(text.trim())
    }.trim()
}

/** Splits embedded `<attached_file>` blocks back into display chips + clean prompt text. */
fun parseMessageAttachments(raw: String): ParsedAttachments {
    if (!raw.contains(BLOCK_START)) return ParsedAttachments(emptyList(), raw)
    val files = ArrayList<AttachedFile>()
    val remaining = ATTACHED_REGEX.replace(raw) { match ->
        files += AttachedFile(name = match.groupValues[1], content = match.groupValues[2])
        ""
    }.trim()
    return ParsedAttachments(files = files, text = remaining)
}
