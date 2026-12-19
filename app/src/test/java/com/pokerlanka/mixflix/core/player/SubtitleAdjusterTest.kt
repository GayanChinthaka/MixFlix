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
}
