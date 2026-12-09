package dev.mnote.app.ui.editor.math

import dev.mnote.app.R

/**
 * Data-driven palette for the visual math editor.
 *
 * A template marks the first caret slot with [CURSOR]; insertion removes the
 * marker and places the caret there. All other slots are reachable with
 * Enter/Tab or by tapping the rendered formula.
 */
internal data class MathPaletteItem(val glyph: String, val latex: String, val cursorOffset: Int, val label: String)

internal data class MathPaletteCategory(val titleRes: Int, val items: List<MathPaletteItem>)

private const val CURSOR = "\u0001"

private fun template(glyph: String, latexWithCaret: String, label: String): MathPaletteItem {
    val caretIndex = latexWithCaret.indexOf(CURSOR)
    val latex = latexWithCaret.replace(CURSOR, "")
    return MathPaletteItem(
        glyph = glyph,
        latex = latex,
        cursorOffset = if (caretIndex >= 0) caretIndex else latex.length,
        label = label
    )
}

private fun symbol(glyph: String, latex: String): MathPaletteItem {
    val command = latex.trim()
    val needsSeparator = command.startsWith("\\") &&
        command.length > 1 &&
        command.drop(1).all { it.isLetter() }
    val text = if (needsSeparator) "$command " else command
    return MathPaletteItem(
        glyph = glyph,
        latex = text,
        cursorOffset = text.length,
        label = command.removePrefix("\\")
    )
}

internal val mathPaletteCategories: List<MathPaletteCategory> = listOf(
    MathPaletteCategory(
        titleRes = R.string.math_palette_structures,
        items = listOf(
            template("½", "\\frac{$CURSOR}{}", "Fraction"),
            template("a⁄b", "\\dfrac{$CURSOR}{}", "Display fraction"),
            template("√", "\\sqrt{$CURSOR}", "Square root"),
            template("∛", "\\sqrt[n]{$CURSOR}", "Nth root"),
            template("x²", "^{$CURSOR}", "Superscript"),
            template("x₂", "_{$CURSOR}", "Subscript"),
            template("x²ₙ", "_{$CURSOR}^{}", "Subscript and superscript"),
            template("∑", "\\sum_{$CURSOR}^{}", "Sum"),
            template("∏", "\\prod_{$CURSOR}^{}", "Product"),
            template("∫", "\\int_{$CURSOR}^{}", "Integral"),
            template("lim", "\\lim_{$CURSOR}", "Limit"),
            template("( )", "\\left( $CURSOR\\right)", "Parentheses"),
            template("[ ]", "\\left[ $CURSOR\\right]", "Brackets"),
            template("| |", "\\left| $CURSOR\\right|", "Absolute value"),
            template("{ }", "\\left\\{ $CURSOR\\right\\}", "Braces"),
            template("C(n,k)", "\\binom{$CURSOR}{}", "Binomial coefficient"),
            template("T", "\\text{$CURSOR}", "Text")
        )
    ),
    MathPaletteCategory(
        titleRes = R.string.math_palette_accents,
        items = listOf(
            template("x̂", "\\hat{$CURSOR}", "Hat"),
            template("x̂", "\\widehat{$CURSOR}", "Wide hat"),
            template("x̄", "\\bar{$CURSOR}", "Bar"),
            template("x̄", "\\overline{$CURSOR}", "Overline"),
            template("x̲", "\\underline{$CURSOR}", "Underline"),
            template("x⃗", "\\vec{$CURSOR}", "Vector"),
            template("x̃", "\\tilde{$CURSOR}", "Tilde"),
            template("ẋ", "\\dot{$CURSOR}", "Dot"),
            template("ẍ", "\\ddot{$CURSOR}", "Double dot"),
            template("⏞", "\\overbrace{$CURSOR}", "Overbrace"),
            template("⏟", "\\underbrace{$CURSOR}", "Underbrace")
        )
    ),
    MathPaletteCategory(
        titleRes = R.string.math_palette_greek,
        items = listOf(
            symbol("α", "\\alpha"), symbol("β", "\\beta"), symbol("γ", "\\gamma"),
            symbol("δ", "\\delta"), symbol("ε", "\\epsilon"), symbol("ϵ", "\\varepsilon"),
            symbol("ζ", "\\zeta"), symbol("η", "\\eta"), symbol("θ", "\\theta"),
            symbol("ϑ", "\\vartheta"), symbol("ι", "\\iota"), symbol("κ", "\\kappa"),
            symbol("λ", "\\lambda"), symbol("μ", "\\mu"), symbol("ν", "\\nu"),
            symbol("ξ", "\\xi"), symbol("π", "\\pi"), symbol("ϖ", "\\varpi"),
            symbol("ρ", "\\rho"), symbol("ϱ", "\\varrho"), symbol("σ", "\\sigma"),
            symbol("ς", "\\varsigma"), symbol("τ", "\\tau"), symbol("υ", "\\upsilon"),
            symbol("φ", "\\phi"), symbol("ϕ", "\\varphi"), symbol("χ", "\\chi"),
            symbol("ψ", "\\psi"), symbol("ω", "\\omega"),
            symbol("Γ", "\\Gamma"), symbol("Δ", "\\Delta"), symbol("Θ", "\\Theta"),
            symbol("Λ", "\\Lambda"), symbol("Ξ", "\\Xi"), symbol("Π", "\\Pi"),
            symbol("Σ", "\\Sigma"), symbol("Υ", "\\Upsilon"), symbol("Φ", "\\Phi"),
            symbol("Ψ", "\\Psi"), symbol("Ω", "\\Omega")
        )
    ),
    MathPaletteCategory(
        titleRes = R.string.math_palette_operators,
        items = listOf(
            symbol("+", "+"), symbol("−", "-"), symbol("×", "\\times"),
            symbol("÷", "\\div"), symbol("·", "\\cdot"), symbol("±", "\\pm"),
            symbol("∓", "\\mp"), symbol("∗", "\\ast"), symbol("⋆", "\\star"),
            symbol("∘", "\\circ"), symbol("•", "\\bullet"), symbol("⊕", "\\oplus"),
            symbol("⊗", "\\otimes"), symbol("⊙", "\\odot"), symbol("∪", "\\cup"),
            symbol("∩", "\\cap"), symbol("∖", "\\setminus"), symbol("∧", "\\wedge"),
            symbol("∨", "\\vee")
        )
    ),
    MathPaletteCategory(
        titleRes = R.string.math_palette_relations,
        items = listOf(
            symbol("=", "="), symbol("≠", "\\ne"), symbol("<", "<"), symbol(">", ">"),
            symbol("≤", "\\le"), symbol("≥", "\\ge"), symbol("≈", "\\approx"),
            symbol("≡", "\\equiv"), symbol("∼", "\\sim"), symbol("≃", "\\simeq"),
            symbol("≅", "\\cong"), symbol("∝", "\\propto"), symbol("⊂", "\\subset"),
            symbol("⊃", "\\supset"), symbol("⊆", "\\subseteq"),
            symbol("⊇", "\\supseteq"), symbol("∈", "\\in"), symbol("∉", "\\notin"),
            symbol("∋", "\\ni"), symbol("∣", "\\mid"), symbol("∤", "\\nmid"),
            symbol("⊥", "\\perp"), symbol("∥", "\\parallel"), symbol("≪", "\\ll"),
            symbol("≫", "\\gg"), symbol("≺", "\\prec"), symbol("≻", "\\succ")
        )
    ),
    MathPaletteCategory(
        titleRes = R.string.math_palette_arrows,
        items = listOf(
            symbol("→", "\\to"), symbol("←", "\\leftarrow"),
            symbol("↔", "\\leftrightarrow"), symbol("⇒", "\\Rightarrow"),
            symbol("⇐", "\\Leftarrow"), symbol("⇔", "\\Leftrightarrow"),
            symbol("↦", "\\mapsto"), symbol("↑", "\\uparrow"),
            symbol("↓", "\\downarrow"), symbol("↕", "\\updownarrow"),
            symbol("⟶", "\\longrightarrow"), symbol("⟵", "\\longleftarrow"),
            symbol("⟺", "\\Longleftrightarrow"), symbol("⇌", "\\rightleftharpoons"),
            symbol("↗", "\\nearrow"), symbol("↘", "\\searrow"),
            symbol("↙", "\\swarrow"), symbol("↖", "\\nwarrow")
        )
    ),
    MathPaletteCategory(
        titleRes = R.string.math_palette_sets_logic,
        items = listOf(
            symbol("∅", "\\emptyset"), symbol("ℕ", "\\mathbb{N}"),
            symbol("ℤ", "\\mathbb{Z}"), symbol("ℚ", "\\mathbb{Q}"),
            symbol("ℝ", "\\mathbb{R}"), symbol("ℂ", "\\mathbb{C}"),
            symbol("∀", "\\forall"), symbol("∃", "\\exists"),
            symbol("∄", "\\nexists"), symbol("¬", "\\neg"), symbol("∧", "\\land"),
            symbol("∨", "\\lor"), symbol("⟹", "\\implies"), symbol("⟺", "\\iff"),
            symbol("∴", "\\therefore"), symbol("∵", "\\because"),
            symbol("□", "\\Box"), symbol("◇", "\\Diamond"),
            symbol("∞", "\\infty"), symbol("ℵ", "\\aleph"), symbol("ℓ", "\\ell"),
            symbol("ℏ", "\\hbar"), symbol("∂", "\\partial"), symbol("∇", "\\nabla")
        )
    ),
    MathPaletteCategory(
        titleRes = R.string.math_palette_functions,
        items = listOf(
            symbol("sin", "\\sin"), symbol("cos", "\\cos"), symbol("tan", "\\tan"),
            symbol("cot", "\\cot"), symbol("sec", "\\sec"), symbol("csc", "\\csc"),
            symbol("arcsin", "\\arcsin"), symbol("arccos", "\\arccos"),
            symbol("arctan", "\\arctan"), symbol("sinh", "\\sinh"),
            symbol("cosh", "\\cosh"), symbol("tanh", "\\tanh"),
            symbol("coth", "\\coth"), symbol("log", "\\log"), symbol("ln", "\\ln"),
            symbol("exp", "\\exp"), symbol("lim", "\\lim"), symbol("max", "\\max"),
            symbol("min", "\\min"), symbol("sup", "\\sup"), symbol("inf", "\\inf"),
            symbol("det", "\\det"), symbol("gcd", "\\gcd"), symbol("Pr", "\\Pr")
        )
    ),
    MathPaletteCategory(
        titleRes = R.string.math_palette_environments,
        items = listOf(
            template(
                "▦",
                "\\begin{matrix} {$CURSOR} & {} \\\\ {} & {} \\end{matrix}",
                "Matrix"
            ),
            template(
                "(▦)",
                "\\begin{pmatrix} {$CURSOR} & {} \\\\ {} & {} \\end{pmatrix}",
                "Parenthesised matrix"
            ),
            template(
                "[▦]",
                "\\begin{bmatrix} {$CURSOR} & {} \\\\ {} & {} \\end{bmatrix}",
                "Bracketed matrix"
            ),
            template(
                "|▦|",
                "\\begin{vmatrix} {$CURSOR} & {} \\\\ {} & {} \\end{vmatrix}",
                "Determinant matrix"
            ),
            template(
                "{",
                "\\begin{cases} {$CURSOR} & {} \\\\ {} & {} \\end{cases}",
                "Cases"
            ),
            template(
                "≡",
                "\\begin{aligned} {$CURSOR} & {} \\\\ {} & {} \\end{aligned}",
                "Aligned"
            ),
            template(
                "▤",
                "\\begin{array}{cc} {$CURSOR} & {} \\\\ {} & {} \\end{array}",
                "Array"
            ),
            template(
                "⋮",
                "\\begin{split} {$CURSOR} & {} \\\\ {} & {} \\end{split}",
                "Split"
            )
        )
    )
)
