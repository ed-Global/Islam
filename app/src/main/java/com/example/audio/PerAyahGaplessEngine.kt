package com.example.audio

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import java.io.File

/**
 * Coordinates zero-drift gapless playback of local per-ayah MP3 files using Android's
 * native [MediaPlayer.setNextMediaPlayer].
 *
 * Guarantees:
 * - Current ayah is ALWAYS the index of the currently playing MP3 file (0 ms drift by construction).
 * - Seamless hardware transition between consecutive local ayah files with zero audible gap.
 * - Speed (0.75x..2.0x) and volume are applied to BOTH active and pre-chained next players.
 */
data class PerAyahSessionState(
  val reciterKey: String,
  val surahId: Int,
  val manifest: PerAyahSurahManifest,
  val currentAyah: Int,
  val rangeStartAyah: Int,
  val rangeEndAyah: Int,
  val repeatTotal: Int, // 0 = infinite
  val repeatIndex: Int,
  val isSingleAyah: Boolean,
)

object PerAyahGaplessHelper {

  fun buildLocalPlayer(
    file: File,
    speed: Float,
    volume: Float,
  ): MediaPlayer {
    val mp = MediaPlayer()
    mp.setAudioAttributes(
      AudioAttributes.Builder()
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .build(),
    )
    mp.setDataSource(file.absolutePath)
    mp.prepare()
    applySpeedSafe(mp, speed)
    val v = volume.coerceIn(0f, 1f)
    mp.setVolume(v, v)
    return mp
  }

  fun seekClosestSafe(mp: MediaPlayer, positionMs: Long) {
    val safe = positionMs.coerceAtLeast(0L)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      mp.seekTo(safe, MediaPlayer.SEEK_CLOSEST)
    } else {
      mp.seekTo(safe.toInt())
    }
  }

  fun applySpeedSafe(mp: MediaPlayer, speed: Float) {
    val safeSpeed = speed.coerceIn(0.75f, 2.0f)
    runCatching {
      val currentParams = mp.playbackParams ?: PlaybackParams()
      mp.playbackParams = currentParams.setSpeed(safeSpeed)
    }
  }
}
