package com.llamacpp.mobile.data.tools

import com.llamacpp.mobile.data.remote.dto.ToolDto
import net.objecthunter.exp4j.ExpressionBuilder
import kotlin.math.abs
import kotlin.math.floor

/** Deterministic arithmetic via exp4j. */
class CalculatorTool : ChatTool {
    override val name = NAME
    override val displayName = "Calculator"
    override val description =
        "Evaluate a mathematical expression exactly. Use this for arithmetic instead of guessing."

    override fun definition(): ToolDto =
        functionTool(NAME, description, mapOf("expression" to "The expression, e.g. (2 + 3) * 4^2."))

    override suspend fun execute(arguments: String): String {
        val expression = toolStringArg(arguments, "expression", "input", "query")
            ?: return "No expression provided."
        return runCatching {
            val raw = ExpressionBuilder(expression).build().evaluate()
            val value = if (raw == 0.0) 0.0 else raw // avoid "-0"
            val formatted = when {
                value.isNaN() -> "NaN"
                value.isInfinite() -> if (value > 0) "Infinity" else "-Infinity"
                abs(value) < EXACT_INT_LIMIT && value == floor(value) -> value.toLong().toString()
                else -> value.toString()
            }
            "$expression = $formatted"
        }.getOrElse {
            "Could not evaluate \"$expression\": ${it.message}"
        }
    }

    companion object {
        const val NAME = "calculate"
        // IEEE-754 double represents all integers up to 2^53 exactly.
        private const val EXACT_INT_LIMIT = 9_007_199_254_740_992.0
    }
}
