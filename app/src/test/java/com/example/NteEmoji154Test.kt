package com.example

import com.example.ui.components.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NteEmoji154Test {
    @Test fun everyReactionHasAnOriginalClip() {
        val assets = ReactionKind.entries.flatMap { emojiClips(it) }
        assertEquals(10, assets.size)
        assertEquals(10, assets.map { it.resourceId }.distinct().size)
        assertTrue(assets.all { it.frames in 28..40 })
    }

    @Test fun frameTimingIsTwentyFramesPerSecondWithNoWrap() {
        val clips = emojiClips(ReactionKind.LAUGH)
        assertEquals(1600, emojiDuration(clips))
        assertEquals(0, emojiFrameAt(clips, -50).index)
        assertEquals(0, emojiFrameAt(clips, 49).index)
        assertEquals(1, emojiFrameAt(clips, 50).index)
        assertEquals(31, emojiFrameAt(clips, 1599).index)
        assertEquals(31, emojiFrameAt(clips, 10000).index)
    }

    @Test fun superpowerPrecedesShield() {
        val clips = emojiClips(ReactionKind.SHIELD)
        assertEquals(2, clips.size)
        assertEquals(3400, emojiDuration(clips))
        assertEquals(R.drawable.nte_emoji_superpoder, emojiFrameAt(clips, 1799).clip.resourceId)
        assertEquals(35, emojiFrameAt(clips, 1799).index)
        assertEquals(R.drawable.nte_emoji_escudo, emojiFrameAt(clips, 1800).clip.resourceId)
        assertEquals(0, emojiFrameAt(clips, 1800).index)
        assertEquals(31, emojiFrameAt(clips, 3399).index)
    }
}
