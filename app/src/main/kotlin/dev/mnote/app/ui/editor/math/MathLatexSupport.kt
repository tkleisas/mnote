package dev.mnote.app.ui.editor.math

import com.hrm.latex.parser.LatexParser
import com.hrm.latex.parser.ParseDiagnostic

/**
 * Detects source that the renderer's diagnostics mark as structurally broken.
 *
 * The parser is intentionally tolerant while the user is typing, so a plain
 * parse rarely throws. Missing braces and environments are reported as ERROR
 * diagnostics; those formulas open in the LaTeX tab instead of pretending the
 * visual tree is trustworthy. Unknown-but-well-formed commands remain in the
 * source and can always be opened with the explicit LaTeX toggle.
 */
internal object MathLatexSupport {
    fun hasBlockingErrors(latex: String): Boolean {
        if (latex.isBlank()) return false
        return runCatching {
            LatexParser()
                .parseWithDiagnostics(latex)
                .diagnostics
                .any { diagnostic -> diagnostic.severity == ParseDiagnostic.Severity.ERROR }
        }.getOrDefault(true)
    }
}
