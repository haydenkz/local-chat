package com.llamacpp.mobile.data.tools

import com.llamacpp.mobile.data.remote.dto.ToolDto

/**
 * Runs Python code on-device in an embedded CPython runtime hosted inside an
 * isolated `:python` process with timeouts, output caps, and restricted imports.
 */
class PythonTool(
    private val executor: PythonExecutor,
) : ChatTool {
    override val name = NAME
    override val displayName = "Python"
    override val description =
        "Run Python 3 code on-device using the standard library (math, statistics, decimal, " +
            "datetime, json, csv, re, collections, etc.) and return its output. " +
            "Use this for calculations, data processing, string manipulation, or anything better done in code."

    override fun definition(): ToolDto =
        functionTool(NAME, description, mapOf("code" to "The Python 3 code to run."))

    override suspend fun execute(arguments: String): String {
        val code = toolStringArg(arguments, "code", "input", "source")
            ?: return "No code provided."
        return executor.execute(code, RUN_TIMEOUT_MS)
    }

    /** Verifies the embedded CPython runtime starts cleanly and returns its version. */
    suspend fun testRuntime(): Result<String> = executor.runtimeInfo()

    companion object {
        const val NAME = "run_python"
        private const val RUN_TIMEOUT_MS = 5_000L
    }
}
