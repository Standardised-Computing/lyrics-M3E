package io.github.standardisedcomputing.lyricsm3e.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CrashDiagnosticsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun report(
        timestamp: Long = 1_700_000_000_000L,
        breadcrumbs: List<Breadcrumb> = listOf(
            Breadcrumb(timestamp, "app", "process started"),
            Breadcrumb(timestamp + 5, "lyrics", "provider=lrclib outcome=found"),
        ),
    ) = CrashReport(
        timestampEpochMs = timestamp,
        appId = "io.github.standardisedcomputing.lyricsm3e",
        versionName = "0.1.0",
        versionCode = 1L,
        deviceManufacturer = "Google",
        deviceModel = "Pixel 8",
        androidVersion = "16",
        sdkInt = 36,
        threadName = "main",
        throwable = IllegalStateException("boom").apply {
            stackTrace = arrayOf(
                StackTraceElement("io.github.Foo", "bar", "Foo.kt", 42),
            )
        },
        breadcrumbs = breadcrumbs,
    )

    @Test
    fun `formatter includes header exception and breadcrumbs`() {
        val text = CrashReportFormatter.format(report())

        assertTrue(text.contains("=== Lyrics M3E crash report ==="))
        assertTrue(text.contains("app: io.github.standardisedcomputing.lyricsm3e 0.1.0 (1)"))
        assertTrue(text.contains("device: Google Pixel 8"))
        assertTrue(text.contains("android: 16 (SDK 36)"))
        assertTrue(text.contains("thread: main"))
        assertTrue(text.contains("java.lang.IllegalStateException: boom"))
        assertTrue(text.contains("io.github.Foo.bar(Foo.kt:42)"))
        assertTrue(text.contains("[lyrics] provider=lrclib outcome=found"))
    }

    @Test
    fun `formatter handles empty breadcrumbs`() {
        val text = CrashReportFormatter.format(report(breadcrumbs = emptyList()))
        assertTrue(text.contains("(none)"))
    }

    @Test
    fun `breadcrumb buffer caps at max size keeping newest`() {
        val buffer = BreadcrumbBuffer(maxSize = 3)
        repeat(5) { index -> buffer.add(Breadcrumb(index.toLong(), "tag", "m$index")) }

        assertEquals(listOf("m2", "m3", "m4"), buffer.snapshot().map { it.message })
    }

    @Test
    fun `file store writes and reads latest crash`() {
        val dir = tempFolder.newFolder("crashes")

        val written = CrashFileStore.write(dir, report(timestamp = 100L))
        CrashFileStore.write(dir, report(timestamp = 200L))

        assertEquals("crash_100.txt", written.name)
        assertEquals(2, CrashFileStore.list(dir).size)
        assertEquals("crash_200.txt", CrashFileStore.list(dir).first().name)
        assertTrue(CrashFileStore.readLatest(dir)!!.contains("=== Lyrics M3E crash report ==="))
    }

    @Test
    fun `readLatest on empty directory returns null`() {
        val dir = tempFolder.newFolder("empty")
        assertNull(CrashFileStore.readLatest(dir))
        assertEquals(emptyList<Any>(), CrashFileStore.list(dir))
    }
}
