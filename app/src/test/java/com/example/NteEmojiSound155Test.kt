package com.example

import com.example.ui.components.*
import org.junit.Assert.*
import org.junit.Test

class NteEmojiSound155Test {
    @Test fun eachOriginalImageHasItsOwnAudioResource() {
        val clips = ReactionKind.entries.flatMap { emojiClips(it) }
        assertEquals(10, clips.size)
        assertEquals(10, clips.map { it.audioId }.distinct().size)
        assertTrue(clips.all { it.audioDurationMs in 1400..2700 })
        assertEquals(R.raw.nte_emoji_riso, emojiClips(ReactionKind.LAUGH).single().audioId)
        assertEquals(R.raw.nte_emoji_choro, emojiClips(ReactionKind.CRY).single().audioId)
    }

    @Test fun audioTailHoldsLastFrameWithoutLooping() {
        val clips = emojiClips(ReactionKind.DOUBLE)
        assertEquals(1600, emojiPlaybackDuration(clips, false))
        assertEquals(2430, emojiPlaybackDuration(clips, true))
        assertEquals(31, emojiPlaybackFrameAt(clips, 1599, true).index)
        assertEquals(31, emojiPlaybackFrameAt(clips, 2429, true).index)
        assertEquals(31, emojiPlaybackFrameAt(clips, 9999, true).index)
    }

    @Test fun superpowerThenShieldPlayEachSoundExactlyAtOwnClipBoundary() {
        val clips = emojiClips(ReactionKind.SHIELD)
        assertEquals(R.raw.nte_emoji_superpoder, clips[0].audioId)
        assertEquals(R.raw.nte_emoji_escudo, clips[1].audioId)
        assertEquals(4630, emojiPlaybackDuration(clips, true))
        assertEquals(3400, emojiPlaybackDuration(clips, false))
        assertEquals(35, emojiPlaybackFrameAt(clips, 2589, true).index)
        assertEquals(clips[0], emojiPlaybackFrameAt(clips, 2589, true).clip)
        assertEquals(clips[1], emojiPlaybackFrameAt(clips, 2590, true).clip)
        assertEquals(0, emojiPlaybackFrameAt(clips, 2590, true).index)
        assertEquals(31, emojiPlaybackFrameAt(clips, 4629, true).index)
        assertEquals(clips[1], emojiPlaybackFrameAt(clips, 1800, false).clip)
    }
}
