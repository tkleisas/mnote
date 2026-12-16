package dev.mnote.app.kernel

import android.os.Debug
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.mnote.core.kernel.KernelCorpus
import dev.mnote.core.kernel.KernelCorpusExpectation
import dev.mnote.core.kernel.KernelOperation
import dev.mnote.core.kernel.KernelRequest
import dev.mnote.core.kernel.KernelResult
import dev.mnote.core.kernel.symja.SymjaMathKernel
import kotlin.system.measureNanoTime
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SymjaTabletBenchmarkTest {
    @Test
    fun measureSymjaOnTablet(): Unit = runBlocking {
        val pssBefore = Debug.getPss()
        val heapBefore = usedHeapKb()

        lateinit var kernel: SymjaMathKernel
        var constructorNs = 0L
        var coldFirstNs = 0L
        val firstResult: KernelResult
        constructorNs = measureNanoTime { kernel = SymjaMathKernel() }
        coldFirstNs = measureNanoTime {
            firstResult = kernel.execute(
                KernelRequest(
                    id = "symja-cold",
                    operation = KernelOperation.SIMPLIFY,
                    latex = "\\frac{x^2-1}{x-1}"
                )
            )
        }
        assertTrue(firstResult is KernelResult.Success)
        val pssAfterCold = Debug.getPss()
        val heapAfterCold = usedHeapKb()

        val representativeIds = listOf(
            "fraction-simplify-rational",
            "power-expand-binomial",
            "power-factor-difference",
            "power-solve-quadratic",
            "power-differentiate-cubic",
            "power-integrate-quadratic",
            "numeric-pi-half",
            "plot2d-parabola",
            "plot3d-paraboloid",
            "matrix-simplify-pmatrix",
            "piecewise-cases",
            "calculus-integral-notation",
            "greek-solve-linear"
        )
        val representativeCases = representativeIds.map(KernelCorpus.byId::getValue)
        val warmLatenciesNs = mutableListOf<Long>()
        val perCase = mutableMapOf<String, Long>()
        representativeCases.forEach { case ->
            val samples = (0 until WARM_REPETITIONS).map {
                var result: KernelResult? = null
                val ns = measureNanoTime {
                    result = kernel.execute(case.toRequest("warm"))
                }
                assertTrue("case=${case.id}", result is KernelResult.Success)
                ns
            }
            warmLatenciesNs += samples
            perCase[case.id] = samples.average().toLong()
        }

        val corpusStart = System.nanoTime()
        KernelCorpus.cases.forEach { case ->
            val result = kernel.execute(case.toRequest("corpus"))
            if (case.expectation == KernelCorpusExpectation.SUCCESS) {
                assertTrue("case=${case.id} result=$result", result is KernelResult.Success)
            }
        }
        val corpusNs = System.nanoTime() - corpusStart
        val pssAfterCorpus = Debug.getPss()
        val heapAfterCorpus = usedHeapKb()

        val sorted = warmLatenciesNs.sorted()
        val report = JSONObject()
            .put("constructorMs", constructorNs / 1_000_000.0)
            .put("coldFirstResultMs", coldFirstNs / 1_000_000.0)
            .put("coldTotalMs", (constructorNs + coldFirstNs) / 1_000_000.0)
            .put("warmSamples", warmLatenciesNs.size)
            .put("warmMeanMs", warmLatenciesNs.average() / 1_000_000.0)
            .put("warmMedianMs", sorted[sorted.size / 2] / 1_000_000.0)
            .put("warmP95Ms", sorted[(sorted.size * 0.95).toInt().coerceAtMost(sorted.lastIndex)] / 1_000_000.0)
            .put("warmMaxMs", sorted.last() / 1_000_000.0)
            .put("corpusCases", KernelCorpus.cases.size)
            .put("corpusTotalMs", corpusNs / 1_000_000.0)
            .put("pssBeforeKb", pssBefore)
            .put("pssAfterColdKb", pssAfterCold)
            .put("pssAfterCorpusKb", pssAfterCorpus)
            .put("heapBeforeKb", heapBefore)
            .put("heapAfterColdKb", heapAfterCold)
            .put("heapAfterCorpusKb", heapAfterCorpus)
        val perCaseJson = JSONObject()
        perCase.forEach { (id, ns) -> perCaseJson.put(id, ns / 1_000_000.0) }
        report.put("perCaseAvgMs", perCaseJson)
        Log.i(TAG, "SYMJA_BENCH $report")
    }

    private fun usedHeapKb(): Long {
        val runtime = Runtime.getRuntime()
        return (runtime.totalMemory() - runtime.freeMemory()) / 1024L
    }

    private companion object {
        const val TAG = "MnoteSymjaBench"
        const val WARM_REPETITIONS = 5
    }
}
