@file:Suppress("MagicNumber")

package dev.mnote.app.mathspike

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrm.latex.renderer.Latex
import com.hrm.latex.renderer.export.LatexExporterState
import com.hrm.latex.renderer.export.SvgExportConfig
import com.hrm.latex.renderer.export.SvgTextMode
import com.hrm.latex.renderer.export.rememberLatexExporter
import com.hrm.latex.renderer.measure.rememberLatexMeasurer
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.latex.renderer.model.LatexTheme
import com.hrm.latex.renderer.model.systemLatexFontFamilies
import dev.mnote.app.ui.theme.MnoteTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "MathSpike"

class MathSpikeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MnoteTheme {
                MathSpikeScreen(onBack = ::finish)
            }
        }
    }
}

private val sampleFormulas = listOf(
    "Quadratic" to "\\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}",
    "Greek letters" to "\\alpha + \\beta + \\gamma + \\Gamma + \\Delta + \\Omega",
    "Integral" to "\\int_{0}^{\\infty} e^{-x^2}\\,dx = \\frac{\\sqrt{\\pi}}{2}",
    "Matrix" to "\\begin{pmatrix} a & b \\\\ c & d \\end{pmatrix}",
    "Cases" to "f(x) = \\begin{cases} x^2 & x \\ge 0 \\\\ -x & x < 0 \\end{cases}",
    "Greek text" to "\\text{Ελληνικά: } \\alpha \\to \\omega",
    "Greek text accents" to "\\text{ά έ ή ί ό ύ ώ Ά Έ Ή Ί Ό Ύ Ώ}",
    "Chemistry" to "\\ce{H2O}",
    "Series" to "\\sum_{n=1}^{\\infty} \\frac{1}{n^2} = \\frac{\\pi^2}{6}",
    "Vectors" to "\\vec{F} = m\\vec{a}, \\quad \\hat{x}, \\quad \\overline{AB}",
    "Limit" to "\\lim_{x \\to 0} \\frac{\\sin x}{x} = 1",
    "Cases as array" to "\\left\\{ \\begin{array}{ll} x^2 & x \\ge 0 \\\\ -x & x < 0 \\end{array} \\right.",
    "Aligned simple" to "\\begin{aligned} a^2 + b^2 &= c^2 \\\\ x + y &= 1 \\end{aligned}",
    "Aligned" to "\\begin{aligned} a^2 + b^2 &= c^2 \\\\ \\sin^2 x + \\cos^2 x &= 1 \\end{aligned}",
    "Sin squared" to "\\sin^2 x + \\cos^2 x = 1",
    "Sin squared parens" to "\\sin^2(x) + \\cos^2(x) = 1",
    "Nested fraction" to "\\frac{1}{1 + \\frac{1}{1 + \\frac{1}{x}}}",
    "Roots" to "\\sqrt[3]{x^3 + y^3} + \\sqrt{x + \\sqrt{y}}",
    "Arrows" to "A \\xrightarrow{f} B \\xRightarrow{g} C",
    "Overbrace" to "\\overbrace{a + b + \\cdots + z}^{26}",
    "Fonts" to "\\mathbb{R}, \\mathbb{N}, \\mathcal{F}, \\mathfrak{g}, \\mathsf{ABC}, \\mathtt{xyz}",
    "Equation" to
        "\\begin{aligned} \\nabla \\cdot \\vec{E} &= \\frac{\\rho}{\\varepsilon_0} \\\\ \\nabla \\times \\vec{B} &= \\mu_0 \\vec{J} + \\mu_0 \\varepsilon_0 \\frac{\\partial \\vec{E}}{\\partial t} \\end{aligned}"
)

private val quadratic = "\\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}"
private val greekText = "\\text{Ελληνικά: } \\alpha + \\beta = \\gamma"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MathSpikeScreen(onBack: () -> Unit) {
    val config = remember {
        LatexConfig(
            fontSize = 22.sp,
            theme = LatexTheme.light(),
            accessibilityEnabled = true
        )
    }
    val serifTextConfig = remember {
        config.copy(fontFamilies = systemLatexFontFamilies().copy(main = FontFamily.Serif))
    }
    val measurer = rememberLatexMeasurer(config)
    val exporter = rememberLatexExporter(config)
    val filesDir = LocalContext.current.filesDir
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("Ready. Fonts load asynchronously; wait a moment before benchmarking.") }
    var customFormula by remember {
        mutableStateOf("\\begin{cases} x^2 & x \\ge 0 \\\\ -x & x < 0 \\end{cases}")
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Math renderer spike") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("Back") }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "huarangmeng/latex 1.7.6 on the Lenovo Tab Plus. " +
                    "Checks Greek coverage, layout quality, 100-formula measurement, and vector SVG export.",
                style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {
                    status = "Benchmarking…"
                    scope.launch {
                        val formulas = benchmarkFormulas()
                        val result = withContext(Dispatchers.Default) {
                            val firstStarted = System.nanoTime()
                            val first = measurer.measureBatch(formulas, config)
                            val firstMs = (System.nanoTime() - firstStarted) / 1_000_000.0
                            val warmStarted = System.nanoTime()
                            val warm = measurer.measureBatch(formulas, config)
                            val warmMs = (System.nanoTime() - warmStarted) / 1_000_000.0
                            BenchmarkResult(
                                formulas.size,
                                firstMs,
                                warmMs,
                                first.count { it != null },
                                warm.count {
                                    it !=
                                        null
                                }
                            )
                        }
                        val message = "100 formulas: cold ${"%.1f".format(result.coldMs)} ms " +
                            "(${"%.2f".format(result.coldMs / result.count)} ms/formula), " +
                            "warm ${"%.1f".format(result.warmMs)} ms; " +
                            "${result.coldOk}/100 measured"
                        Log.i(TAG, message)
                        status = message
                    }
                }) {
                    Text("Benchmark 100")
                }
                Button(onClick = {
                    status = "Exporting SVG…"
                    scope.launch {
                        val outcome = withContext(Dispatchers.Default) {
                            exportSamples(exporter, config, filesDir)
                        }
                        Log.i(TAG, outcome)
                        status = outcome
                    }
                }) {
                    Text("Export SVG")
                }
            }
            Text(text = status, style = MaterialTheme.typography.bodyMedium)

            OutlinedTextField(
                value = customFormula,
                onValueChange = { customFormula = it },
                label = { Text("Custom LaTeX") },
                modifier = Modifier.fillMaxWidth()
            )
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(text = "Custom preview", style = MaterialTheme.typography.labelMedium)
                    Latex(latex = customFormula, config = config)
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Greek text with serif main font (system math fonts)",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Latex(
                        latex = "\\text{ά έ ή ί ό ύ ώ — Καλημέρα κόσμε}",
                        config = serifTextConfig
                    )
                }
            }

            sampleFormulas.forEach { (label, formula) ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(text = label, style = MaterialTheme.typography.labelMedium)
                        Latex(latex = formula, config = config)
                    }
                }
            }
        }
    }
}

private data class BenchmarkResult(
    val count: Int,
    val coldMs: Double,
    val warmMs: Double,
    val coldOk: Int,
    val warmOk: Int
)

private fun benchmarkFormulas(): List<String> = (1..100).map { index ->
    "f_{$index}(x) = \\frac{x^{$index} + \\sqrt{x + $index}}{1 + x^{2 \\cdot $index}}"
}

private fun exportSamples(exporter: LatexExporterState, config: LatexConfig, directory: File): String {
    val quadraticFile = File(directory, "math-spike-quadratic.svg")
    val greekFile = File(directory, "math-spike-greek.svg")
    val svgConfig = SvgExportConfig(
        scale = 2f,
        transparentBackground = true,
        textMode = SvgTextMode.PATH
    )
    val quadraticResult = exporter.exportSvg(quadratic, config, svgConfig)
    val greekResult = exporter.exportSvg(greekText, config, svgConfig)
    if (quadraticResult == null || greekResult == null) {
        return "SVG export failed"
    }
    quadraticFile.writeBytes(quadraticResult.bytes)
    greekFile.writeBytes(greekResult.bytes)
    return "SVG: ${quadraticFile.absolutePath} (${quadraticResult.width}×${quadraticResult.height}, " +
        "${quadraticResult.bytes.size} B), ${greekFile.absolutePath} " +
        "(${greekResult.width}×${greekResult.height}, ${greekResult.bytes.size} B)"
}
