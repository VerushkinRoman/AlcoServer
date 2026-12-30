package ru.alcoserver.admin

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdminRegistryTest {
    @Test
    fun missingFileUsesDefaultAdmin() {
        val file = File(System.getProperty("java.io.tmpdir"), "missing-admins-${System.nanoTime()}.txt")
        val registry = AdminRegistry(file)
        assertTrue(registry.isAdmin("verushkinroman@gmail.com"))
        assertTrue(registry.isAdmin("VerushkinRoman@Gmail.com"))
        assertFalse(registry.isAdmin("someone@example.com"))
    }

    @Test
    fun emptyFileUsesDefaultAdmin() {
        val file = File.createTempFile("admins", ".txt").apply { writeText("\n# comment\n   \n") }
        try {
            val registry = AdminRegistry(file)
            assertTrue(registry.isAdmin("verushkinroman@gmail.com"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun readsEmailsSkipsCommentsAndIgnoresCase() {
        val file = File.createTempFile("admins", ".txt").apply {
            writeText("# admins\nAdmin@Example.com\n  second@example.com  # inline\n\n")
        }
        try {
            val registry = AdminRegistry(file)
            assertTrue(registry.isAdmin("admin@example.com"))
            assertTrue(registry.isAdmin("SECOND@EXAMPLE.COM"))
            assertFalse(registry.isAdmin("verushkinroman@gmail.com"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun rereadsFileOnEveryCheck() {
        val file = File.createTempFile("admins", ".txt").apply { writeText("one@example.com\n") }
        try {
            val registry = AdminRegistry(file)
            assertFalse(registry.isAdmin("two@example.com"))
            file.writeText("one@example.com\ntwo@example.com\n")
            assertTrue(registry.isAdmin("two@example.com"))
        } finally {
            file.delete()
        }
    }
}
