package io.github.standardisedcomputing.lyricsm3e.lyrics.parser

import io.github.standardisedcomputing.lyricsm3e.core.model.LyricsFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParsersTest {

    @Test
    fun `plain text trims outer blanks keeps internal blanks and preserves leading spaces`() {
        val raw = "\n\n  first line  \r\n\r\nsecond line\r\n\n"

        val lines = PlainTextParser.parse(raw)

        assertEquals(listOf("  first line", "", "second line"), lines.map { it.text })
        assertEquals(listOf(0L, 1000L, 2000L), lines.map { it.startMs })
        assertTrue(lines.all { it.endMs == null })
        assertTrue(lines.all { it.words.isEmpty() })
    }

    @Test
    fun `plain text and factory return empty for blank input`() {
        assertEquals(emptyList<Any>(), PlainTextParser.parse(""))
        assertEquals(emptyList<Any>(), PlainTextParser.parse("  \n\n \r\n"))
        assertEquals(emptyList<Any>(), LrcParser.parse(""))
        assertEquals(emptyList<Any>(), EnhancedLrcParser.parse(" \n"))
        assertEquals(emptyList<Any>(), TtmlParser.parse(""))

        val parsed = LyricsParserFactory.parse("")
        assertEquals(LyricsFormat.PLAIN_TEXT, parsed.format)
        assertEquals(false, parsed.isSynced)
        assertTrue(parsed.lines.isEmpty())
    }

    @Test
    fun `lrc multiple timestamps produce one line each and end is next start`() {
        val raw = "[00:01.00][00:10.00]Chorus\n[00:05.50]Verse\n"

        val lines = LrcParser.parse(raw)

        assertEquals(listOf(1000L, 5500L, 10000L), lines.map { it.startMs })
        assertEquals(listOf("Chorus", "Verse", "Chorus"), lines.map { it.text })
        assertEquals(listOf(5500L, 10000L), lines.take(2).map { it.endMs })
        assertNull(lines.last().endMs)
    }

    @Test
    fun `lrc fraction digits scale as tenths centiseconds and millis`() {
        val raw = "[00:01.5]tenths\n[00:02.50]centis\n[00:03.123]millis\n[00:04]whole\n[0:05.05]one digit minute\n"

        val lines = LrcParser.parse(raw)

        assertEquals(listOf(1500L, 2500L, 3123L, 4000L, 5050L), lines.map { it.startMs })
    }

    @Test
    fun `lrc metadata tags are skipped and offset shifts timestamps`() {
        val raw = """
            [ti:Song title]
            [ar:Artist]
            [al:Album]
            [offset:+250]
            [00:01.00]First
            [00:02.00]Second
        """.trimIndent()

        val lines = LrcParser.parse(raw)

        assertEquals(listOf(750L, 1750L), lines.map { it.startMs })
        assertEquals(listOf("First", "Second"), lines.map { it.text })
    }

    @Test
    fun `lrc offset clamps shifted timestamps at zero`() {
        val lines = LrcParser.parse("[offset:2500]\n[00:01.00]Early\n[00:03.00]Later\n")

        assertEquals(listOf(0L, 500L), lines.map { it.startMs })
    }

    @Test
    fun `lrc malformed bracket lines and untimed lines are skipped`() {
        val raw = """
            [00:99.00]Bad seconds
            [not-a-time]Bad
            [00:01.00]Good
            plain untimed line
            [missing close
            [00:02.00]Also good
        """.trimIndent()

        val lines = LrcParser.parse(raw)

        assertEquals(listOf("Good", "Also good"), lines.map { it.text })
        assertEquals(listOf(1000L, 2000L), lines.map { it.startMs })
    }

    @Test
    fun `lrc lines are sorted stably by start and empty text lines are kept`() {
        val raw = "[00:05.00]First at five\n[00:01.00]\n[00:05.00]Second at five\n"

        val lines = LrcParser.parse(raw)

        assertEquals(listOf("", "First at five", "Second at five"), lines.map { it.text })
        assertEquals(listOf(1000L, 5000L, 5000L), lines.map { it.startMs })
        assertEquals(5000L, lines[0].endMs)
        assertEquals(5000L, lines[1].endMs)
        assertNull(lines[2].endMs)
    }

    @Test
    fun `enhanced lrc word timings use next word and next line starts`() {
        val raw = """
            [00:01.00]<00:01.00>Hello <00:02.00>world
            [00:04.00]<00:04.00>Next <00:05.00>line
            [00:07.00]No word tags
        """.trimIndent()

        val lines = EnhancedLrcParser.parse(raw)

        assertEquals(listOf("Hello world", "Next line", "No word tags"), lines.map { it.text })
        assertEquals(listOf(1000L to 2000L, 2000L to 4000L), lines[0].words.map { it.startMs to it.endMs })
        assertEquals(listOf("Hello", "world"), lines[0].words.map { it.text })
        assertEquals(listOf(4000L to 5000L, 5000L to 7000L), lines[1].words.map { it.startMs to it.endMs })
        assertTrue(lines[2].words.isEmpty())
        assertEquals(listOf(4000L, 7000L), lines.take(2).map { it.endMs })
        assertNull(lines[2].endMs)
    }

    @Test
    fun `enhanced lrc last word falls back to start plus 1000 when line end is unknown`() {
        val lines = EnhancedLrcParser.parse("[00:03.00]<00:03.00>Only\n")

        assertEquals(1, lines.size)
        assertNull(lines[0].endMs)
        assertEquals(listOf("Only"), lines[0].words.map { it.text })
        assertEquals(3000L, lines[0].words[0].startMs)
        assertEquals(4000L, lines[0].words[0].endMs)
    }

    @Test
    fun `enhanced lrc normalizes whitespace in line text`() {
        val lines = EnhancedLrcParser.parse("[00:01.00]  <00:01.00>  Hello   <00:02.50>world  \n")

        assertEquals("Hello world", lines[0].text)
        assertEquals(listOf("Hello", "world"), lines[0].words.map { it.text })
        assertEquals(2500L, lines[0].words[1].startMs)
    }

    @Test
    fun `ttml spans outside text entities and breaks become lines and words`() {
        val raw = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tt xmlns="http://www.w3.org/ns/ttml"><body><div>
            <p begin="00:00:05.000" end="00:00:07.500">
                <span begin="00:00:05.000" end="00:00:06.000">Hello</span>
                <span begin="00:00:06.000" end="00:00:07.500">w&amp;rld &lt;3</span>
            </p>
            <p begin="00:02.000" end="00:04.000">Outside &amp; &#65;&#x42; &quot;quoted&quot; it&apos;s</p>
            <p begin="00:08.000" end="00:09.000">Line<br/>break</p>
            </div></body></tt>
        """.trimIndent()

        val lines = TtmlParser.parse(raw)

        assertEquals(listOf(2000L, 5000L, 8000L), lines.map { it.startMs })
        assertEquals(listOf(4000L, 7500L, 9000L), lines.map { it.endMs })
        assertEquals("Outside & AB \"quoted\" it's", lines[0].text)
        assertEquals(listOf("Outside", "&", "AB", "\"quoted\"", "it's"), lines[0].words.map { it.text })
        assertTrue(lines[0].words.all { it.startMs == 2000L && it.endMs == 4000L })

        assertEquals("Hello w&rld <3", lines[1].text)
        assertEquals(listOf("Hello", "w&rld <3"), lines[1].words.map { it.text })
        assertEquals(listOf(5000L to 6000L, 6000L to 7500L), lines[1].words.map { it.startMs to it.endMs })

        assertEquals("Line break", lines[2].text)
        assertEquals(listOf("Line", "break"), lines[2].words.map { it.text })
        assertTrue(lines[2].words.all { it.startMs == 8000L && it.endMs == 9000L })
    }

    @Test
    fun `unicode text is preserved`() {
        val lrc = LrcParser.parse("[00:01.00]こんにちは世界 🎵\n[00:02.00]café — naïve\n")
        val plain = PlainTextParser.parse("héllo 🌍\n")

        assertEquals(listOf("こんにちは世界 🎵", "café — naïve"), lrc.map { it.text })
        assertEquals(listOf("héllo 🌍"), plain.map { it.text })
    }

    @Test
    fun `detect format covers all four formats`() {
        assertEquals(LyricsFormat.TTML, LyricsParserFactory.detectFormat("  <?xml version=\"1.0\"?><tt></tt>"))
        assertEquals(LyricsFormat.TTML, LyricsParserFactory.detectFormat("<TT><body></body></TT>"))
        assertEquals(LyricsFormat.ENHANCED_LRC, LyricsParserFactory.detectFormat("[00:01.00]<00:01.00>Hi"))
        assertEquals(LyricsFormat.ENHANCED_LRC, LyricsParserFactory.detectFormat("<00:01.00>Hi"))
        assertEquals(LyricsFormat.LRC, LyricsParserFactory.detectFormat("[ti:Title]\n[00:01.00]Hi"))
        assertEquals(LyricsFormat.PLAIN_TEXT, LyricsParserFactory.detectFormat("hello\nworld"))
        assertEquals(LyricsFormat.PLAIN_TEXT, LyricsParserFactory.detectFormat(""))
    }

    @Test
    fun `factory parses each format and reports sync state`() {
        val plain = LyricsParserFactory.parse("hello\nworld")
        val lrc = LyricsParserFactory.parse("[00:01.00]hello\r\n")
        val enhanced = LyricsParserFactory.parse("[00:01.00]<00:01.00>hello\n")
        val ttml = LyricsParserFactory.parse("<tt><p begin=\"00:01.000\" end=\"00:02.000\">hi</p></tt>")

        assertEquals(LyricsFormat.PLAIN_TEXT, plain.format)
        assertEquals(false, plain.isSynced)
        assertEquals(LyricsFormat.LRC, lrc.format)
        assertEquals(true, lrc.isSynced)
        assertEquals("hello", lrc.lines[0].text)
        assertEquals(LyricsFormat.ENHANCED_LRC, enhanced.format)
        assertEquals(true, enhanced.isSynced)
        assertEquals(1, enhanced.lines[0].words.size)
        assertEquals(LyricsFormat.TTML, ttml.format)
        assertEquals(true, ttml.isSynced)
        assertEquals("hi", ttml.lines[0].text)
    }
}
