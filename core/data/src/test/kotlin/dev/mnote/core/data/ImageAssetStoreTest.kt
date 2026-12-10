package dev.mnote.core.data

import java.nio.file.Files
import kotlin.io.path.createTempDirectory
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.Test

class ImageAssetStoreTest {
    @Test
    fun fileStoreRoundTripsAndDeletes() {
        val root = createTempDirectory().toFile()
        try {
            val store = FileImageAssetStore(root)
            val bytes = byteArrayOf(1, 2, 3, 4)
            val hash = sha256(bytes)

            store.write(hash, bytes)

            assertContentEquals(bytes, store.read(hash))
            assertEquals(listOf(hash), store.list())
            store.delete(hash)
            assertNull(store.read(hash))
            assertEquals(emptyList(), store.list())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun fileStoreOverwritesAtomically() {
        val root = Files.createTempDirectory("mnote-assets").toFile()
        try {
            val store = FileImageAssetStore(root)
            val first = byteArrayOf(1)
            val second = byteArrayOf(2, 3)
            store.write("abc", first)
            store.write("abc", second)

            assertContentEquals(second, store.read("abc"))
        } finally {
            root.deleteRecursively()
        }
    }
}
