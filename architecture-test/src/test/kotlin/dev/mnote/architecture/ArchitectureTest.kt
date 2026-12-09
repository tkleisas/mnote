package dev.mnote.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ArchitectureTest {
    @Test
    fun `core model does not depend on Android`() {
        val files = Konsist.scopeFromProject()
            .files
            .filter { it.path.replace('\\', '/').contains("/core/model/src/") }

        assertTrue(files.size >= 5, "Expected to scan core model sources, found ${files.size}")
        files.assertFalse { file ->
            file.imports.any { import ->
                import.name.startsWith("android.") ||
                    import.name.startsWith("androidx.")
            }
        }
    }

    @Test
    fun `presentation server does not depend on Android`() {
        val files = Konsist.scopeFromProject()
            .files
            .filter { it.path.replace('\\', '/').contains("/present/server/src/main/") }

        assertTrue(files.size >= 4, "Expected to scan presentation server sources, found ${files.size}")
        files.assertFalse { file ->
            file.imports.any { import ->
                import.name.startsWith("android.") ||
                    import.name.startsWith("androidx.")
            }
        }
    }

    @Test
    fun `production files stay below one thousand lines`() {
        val files = Konsist.scopeFromProject()
            .files
            .filter { it.path.contains("/src/main/") && it.path.endsWith(".kt") }

        assertTrue(files.size >= 5, "Expected to scan production sources, found ${files.size}")
        files.assertFalse { file ->
            file.text.lines().size >= 1_000
        }
    }
}
