// NTE_EMOJIS_154 — all frames are converted from Bytekwanza's supplied animated WebP.
// Android API 24+ can decode the static WebP atlas, independently of animated WebP support.
package com.example.ui.components

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal const val EMOJI_TILE = 192
internal const val EMOJI_COLUMNS = 6
internal const val EMOJI_FRAME_MS = 50

internal data class EmojiClip(
    val resourceId: Int, val frames: Int,
    val audioId: Int, val audioDurationMs: Int
) {
    val durationMs get() = frames * EMOJI_FRAME_MS
    val rows get() = (frames + EMOJI_COLUMNS - 1) / EMOJI_COLUMNS
}
internal data class EmojiFrame(val clip: EmojiClip, val index: Int)

// One source of truth for frame counts and order; separate from server protocol.
internal fun emojiClips(kind: ReactionKind): List<EmojiClip> = when (kind) {
    ReactionKind.LAUGH -> listOf(EmojiClip(R.drawable.nte_emoji_riso, 32, R.raw.nte_emoji_riso, 1810))
    ReactionKind.CRY -> listOf(EmojiClip(R.drawable.nte_emoji_choro, 36, R.raw.nte_emoji_choro, 2250))
    ReactionKind.GOAL -> listOf(EmojiClip(R.drawable.nte_emoji_flor, 40, R.raw.nte_emoji_flor, 2040))
    ReactionKind.DOUBLE -> listOf(EmojiClip(R.drawable.nte_emoji_diabo, 32, R.raw.nte_emoji_diabo, 2430))
    ReactionKind.ANGRY -> listOf(EmojiClip(R.drawable.nte_emoji_irritado, 28, R.raw.nte_emoji_irritado, 1520))
    ReactionKind.THINK -> listOf(EmojiClip(R.drawable.nte_emoji_pensativo, 40, R.raw.nte_emoji_pensativo, 1810))
    ReactionKind.SHIELD -> listOf(EmojiClip(R.drawable.nte_emoji_superpoder, 36, R.raw.nte_emoji_superpoder, 2590),
        EmojiClip(R.drawable.nte_emoji_escudo, 32, R.raw.nte_emoji_escudo, 2040))
    ReactionKind.VICTORY -> listOf(EmojiClip(R.drawable.nte_emoji_vitoria, 36, R.raw.nte_emoji_vitoria, 2330))
    ReactionKind.ENTRY -> listOf(EmojiClip(R.drawable.nte_emoji_celebracao, 30, R.raw.nte_emoji_celebracao, 2510))
}

internal fun emojiDuration(clips: List<EmojiClip>): Int = clips.sumOf { it.durationMs }

internal fun emojiFrameAt(clips: List<EmojiClip>, elapsedMs: Int): EmojiFrame {
    require(clips.isNotEmpty() && clips.all { it.frames > 0 })
    var remaining = elapsedMs.coerceIn(0, emojiDuration(clips) - 1)
    for (clip in clips) {
        if (remaining < clip.durationMs) return EmojiFrame(clip, remaining / EMOJI_FRAME_MS)
        remaining -= clip.durationMs
    }
    return EmojiFrame(clips.last(), clips.last().frames - 1)
}

// Audio uses the full supplied recording at its original speed/pitch.
// When longer than the animation, hold its last frame; do not loop or accelerate.
internal fun emojiPlaybackWindow(clip: EmojiClip, audible: Boolean): Int =
    if (audible) maxOf(clip.durationMs, clip.audioDurationMs) else clip.durationMs

internal fun emojiPlaybackDuration(clips: List<EmojiClip>, audible: Boolean): Int =
    clips.sumOf { emojiPlaybackWindow(it, audible) }

internal fun emojiPlaybackFrameAt(clips: List<EmojiClip>, elapsedMs: Int, audible: Boolean): EmojiFrame {
    require(clips.isNotEmpty() && clips.all { it.frames > 0 })
    var remaining = elapsedMs.coerceIn(0, emojiPlaybackDuration(clips, audible) - 1)
    for (clip in clips) {
        val window = emojiPlaybackWindow(clip, audible)
        if (remaining < window) {
            return EmojiFrame(clip, (remaining / EMOJI_FRAME_MS).coerceAtMost(clip.frames - 1))
        }
        remaining -= window
    }
    return EmojiFrame(clips.last(), clips.last().frames - 1)
}

/** Only simultaneous effects keep their own bitmaps; unused sheets are evicted from this 16 MiB LRU. */
internal object EmojiAtlasCache {
    private val lock = Mutex()
    private val cache = object : LruCache<Int, ImageBitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: ImageBitmap): Int = value.width * value.height * 4
    }

    suspend fun load(resources: Resources, clips: List<EmojiClip>): Map<Int, ImageBitmap> =
        withContext(Dispatchers.IO) {
            lock.withLock {
                buildMap {
                    for (clip in clips) {
                        val id = clip.resourceId
                        val bitmap = cache.get(id) ?: try {
                            val options = BitmapFactory.Options().apply { inScaled = false }
                            val decoded = BitmapFactory.decodeResource(resources, id, options)
                            if (decoded != null && decoded.width == EMOJI_COLUMNS * EMOJI_TILE &&
                                decoded.height == clip.rows * EMOJI_TILE) {
                                decoded.asImageBitmap().also { cache.put(id, it) }
                            } else null
                        } catch (_: RuntimeException) {
                            null
                        }
                        if (bitmap != null) put(id, bitmap)
                    }
                }
            }
        }
}
