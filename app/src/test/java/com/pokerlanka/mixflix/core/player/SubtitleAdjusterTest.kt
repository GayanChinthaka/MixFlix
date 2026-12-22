package com.pokerlanka.mixflix.core.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleAdjusterTest {

    private val srt = "﻿1\r\n00:00:01,000 --> 00:00:02,500\r\nHello\r\n\r\n" +
        "2\r\n00:01:00,000 --> 00:01:03,000\r\n<i>Two</i>\r\nlines\r\n\r\n"

    @Test
    fun readsSubRip() {
        val cues = parseSubtitles(srt)
        assertEquals(listOf(SubtitleCue(1000, 2500, "Hello"), SubtitleCue(60_000, 63_000, "<i>Two</i>\nlines")), cues)
    }

    @Test
    fun readsWebVtt() {
        val vtt = "WEBVTT\n\n00:01.5 --> 00:02.000 align:start\nShort\n\n01:00:00.000 --> 01:00:01.000\nLong\n"
        assertEquals(listOf(SubtitleCue(1500, 2000, "Short"), SubtitleCue(3_600_000, 3_601_000, "Long")), parseSubtitles(vtt))
    }

    @Test
    fun shiftsAndDropsLinesBeforeTheStart() {
        val cues = parseSubtitles(srt).retimed(-3000, SubtitleSpeed.NORMAL)
        assertEquals(listOf(SubtitleCue(57_000, 60_000, "<i>Two</i>\nlines")), cues)
        assertEquals(1500L, parseSubtitles(srt).retimed(500, SubtitleSpeed.NORMAL).first().startMs)
    }

    @Test
    fun stretchesForAnotherFrameRate() {
        val cue = listOf(SubtitleCue(3_600_000, 3_601_000, "x")).retimed(0, SubtitleSpeed.SLOWER).single()
        // An hour at 25 fps is about 1 h 2.5 min at 23.976 fps.
        assertEquals(3_753_754L, cue.startMs)
    }

    @Test
    fun findsTheLinesOnScreen() {
        val cues = listOf(SubtitleCue(1000, 3000, "One"), SubtitleCue(2000, 4000, "Two"), SubtitleCue(6000, 7000, "Three"))
        assertEquals(null, cues.textAt(999))
        assertEquals("One", cues.textAt(1000))
        // Lines that overlap are shown together, one under the other.
        assertEquals("One\nTwo", cues.textAt(2500))
        // A line is gone at its end time.
        assertEquals("Two", cues.textAt(3000))
        assertEquals(null, cues.textAt(5000))
        assertEquals("Three", cues.textAt(6500))
        assertEquals(null, emptyList<SubtitleCue>().textAt(0))
    }

    @Test
    fun writesSubRip() {
        assertEquals(
            "1\n00:00:01,000 --> 00:00:02,500\nHello\n\n",
            listOf(SubtitleCue(1000, 2500, "Hello")).toSrt()
        )
    }

    @Test
    fun timingAtDisplayMatchesARetimedFile() {
        val cues = parseSubtitles(srt)
        for (speed in SubtitleSpeed.entries) {
            for (offset in listOf(-1500L, 0L, 2300L)) {
                val retimed = cues.retimed(offset, speed)
                // The line that a retimed file shows at a time, the display timing shows too.
                for (position in listOf(1_200L, 2_000L, 3_700L, 59_000L, 61_000L, 62_900L, 64_000L)) {
                    assertEquals(
                        "speed $speed, offset $offset, at $position",
                        retimed.textAt(position),
                        cues.textAt(subtitleTimeAt(position, offset, speed))
                    )
                }
            }
        }
    }

    @Test
    fun theLinePickedAsSpokenNowShowsNow() {
        val cue = SubtitleCue(60_000, 63_000, "Two")
        for (speed in SubtitleSpeed.entries) {
            val offset = offsetToShowNow(cue, positionMs = 75_250L, speed = speed)
            assertEquals(75_250L, shownAt(cue, offset, speed))
            assertEquals("Two", listOf(cue).textAt(subtitleTimeAt(75_250L, offset, speed)))
        }
    }

    @Test
    fun findsTheLinesAroundATime() {
        val cues = (0 until 10).map { SubtitleCue(it * 1000L, it * 1000L + 500, "L$it") }
        assertEquals(listOf(3, 4, 5, 6, 7), cues.linesAround(4_200L).map { it.index })
        assertEquals(listOf(0, 1, 2), cues.linesAround(-5L).map { it.index })
        assertEquals(listOf(8, 9), cues.linesAround(99_000L).map { it.index })
        assertEquals(emptyList<Int>(), emptyList<SubtitleCue>().linesAround(1_000L).map { it.index })
    }
}
