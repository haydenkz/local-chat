package com.llamacpp.mobile

import com.llamacpp.mobile.ui.components.MathNode
import com.llamacpp.mobile.ui.components.MathSegment
import com.llamacpp.mobile.ui.components.latexToUnicode
import com.llamacpp.mobile.ui.components.parseLatex
import com.llamacpp.mobile.ui.components.replaceInlineMath
import com.llamacpp.mobile.ui.components.splitDisplayMathSegments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MathTextTest {

    @Test
    fun splitDisplayMathHandlesDollarAndBracketDelimiters() {
        val input = "Before\n\n$$\\frac{a}{b}$$\n\nMiddle\n\\[x^2 + y^2 = z^2\\]\nAfter"
        val segments = splitDisplayMathSegments(input)
        assertEquals(5, segments.size)
        assertEquals(MathSegment.Markdown("Before\n\n"), segments[0])
        assertEquals(MathSegment.DisplayMath("\\frac{a}{b}"), segments[1])
        assertEquals(MathSegment.Markdown("\n\nMiddle\n"), segments[2])
        assertEquals(MathSegment.DisplayMath("x^2 + y^2 = z^2"), segments[3])
        assertEquals(MathSegment.Markdown("\nAfter"), segments[4])
    }

    @Test
    fun splitDisplayMathIgnoresFencedCodeBlocks() {
        val input = "```tex\n\$\$x^2\$\$\n\\[y^2\\]\n```\n\nUse `\$\$a\$\$` inline.\n\n\$\$z^2\$\$"
        val segments = splitDisplayMathSegments(input)
        assertEquals(2, segments.size)
        assertTrue(segments[0] is MathSegment.Markdown)
        assertEquals(MathSegment.DisplayMath("z^2"), segments[1])
    }

    @Test
    fun replaceInlineMathConvertsExpressionsAndPreservesCurrencyAndCode() {
        assertEquals(
            "For x² + y² = r², see `\$a + b$` and \$10,000 to \$80,000 (\$10-\$20 or \$5/\$10).",
            replaceInlineMath("For \$x^2 + y^2 = r^2$, see `\$a + b$` and \$10,000 to \$80,000 (\$10-\$20 or \$5/\$10)."),
        )
        assertEquals(
            "Angle α + β = π",
            replaceInlineMath("Angle \\(\\alpha + \\beta = \\pi\\)"),
        )
    }

    @Test
    fun latexToUnicodeSupportsCalligraphicBlackboardFractionsAndMatrices() {
        assertEquals("𝒜ℬ𝒞𝒵", latexToUnicode("\\mathcal{ABCZ}"))
        assertEquals("ℝ ⊂ ℂ", latexToUnicode("\\mathbb{R} \\subset \\mathbb{C}"))
        assertEquals("a/b", latexToUnicode("\\frac{a}{b}"))
        assertEquals("√(x + 1)", latexToUnicode("\\sqrt{x+1}"))
        assertEquals("xⁿ⁺¹", latexToUnicode("x^{n+1}"))
        assertEquals("∑ᵢ₌₁ⁿ i", latexToUnicode("\\sum_{i=1}^{n} i"))
        assertEquals("f(a, b)", latexToUnicode("f(a, b)"))
        assertEquals("(1, 2; 3, 4)", latexToUnicode("\\begin{pmatrix} 1 & 2 \\\\ 3 & 4 \\end{pmatrix}"))
    }

    @Test
    fun parseLatexHandlesMalformedInputsWithoutHanging() {
        assertTrue(parseLatex("\\frac{a}{") is MathNode.Fraction)
        assertTrue(parseLatex("\\begin{bmatrix} 1 & 2 \\\\ 3") is MathNode.Matrix)
        assertTrue(parseLatex("\\left( x + 1") is MathNode.Delimited)
        assertTrue(parseLatex("\\text{unterminated\\") is MathNode.Text)
    }
}
