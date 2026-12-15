package com.llamacpp.mobile.data.tools

import android.content.Context
import com.llamacpp.mobile.data.remote.dto.ToolDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Lets the model create a file (text, markdown, CSV, JSON, code, SVG, HTML, …).
 * The file is written to app storage and the chat shows a card the user can save.
 */
class FileTool(context: Context) : ChatTool {

    private val dir: File = File(context.applicationContext.filesDir, "generated")

    override val name = NAME
    override val displayName = "File creation"
    override val description =
        "Create a file for the user to download — reports, CSV, JSON, code, SVG, HTML, etc. " +
            "Provide the full content and a filename with extension."

    override fun definition(): ToolDto = functionTool(
        NAME,
        description,
        mapOf(
            "filename" to "The file name including extension, e.g. report.md.",
            "content" to "The full file content.",
        ),
    )

    override suspend fun execute(arguments: String): String {
        val rawName = filenameArg(arguments)
        val content = contentArg(arguments) ?: return "No content provided."
        val safeName = sanitizeFilename(rawName)
        return withContext(Dispatchers.IO) {
            runCatching {
                dir.mkdirs()
                File(dir, safeName).writeText(content)
                val bytes = content.toByteArray(Charsets.UTF_8).size
                "Created \"$safeName\" ($bytes bytes). The user can save it from the file card."
            }.getOrElse { "Could not create file: ${it.message}" }
        }
    }

    companion object {
        const val NAME = "create_file"
        private const val MAX_NAME_LEN = 120

        fun filenameArg(arguments: String): String =
            toolStringArg(arguments, "filename", "name", "path")?.takeIf { it.isNotBlank() } ?: "file.txt"

        fun contentArg(arguments: String): String? =
            toolStringArg(arguments, "content", "text", "data", "body")

        /**
         * Strips directory components, control chars, and leading dots so model-supplied
         * names like `".."`, `"../secret.txt"`, or `".env"` can never escape or collide
         * with directory entries, while preserving the file extension when truncating.
         */
        internal fun sanitizeFilename(raw: String): String {
            val base = raw.trim().substringAfterLast('/').substringAfterLast('\\')
            val cleaned = base
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .trimStart('.', '_')
                .trimEnd('_')
            if (cleaned.isBlank() || cleaned == "." || cleaned == "..") return "file.txt"
            if (cleaned.length <= MAX_NAME_LEN) return cleaned
            val dot = cleaned.lastIndexOf('.')
            if (dot in 1 until cleaned.lastIndex && cleaned.length - dot <= 16) {
                val ext = cleaned.substring(dot)
                return cleaned.take(MAX_NAME_LEN - ext.length) + ext
            }
            return cleaned.take(MAX_NAME_LEN)
        }
    }
}
