package com.noirgame.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.annotation.RawRes
// R lives in your app's package. Change this line if your namespace isn't com.example.noirgame.
import com.example.noirgame.R

enum class Sfx(@RawRes val res: Int) {
    TAP(R.raw.sfx_tap),
    SLIDE(R.raw.sfx_slide),
    KILL(R.raw.sfx_kill),
    STAMP(R.raw.sfx_stamp),
    WRONG(R.raw.sfx_wrong),
    WIN(R.raw.sfx_win),
    LOSE(R.raw.sfx_lose),
}

/**
 * Short sound effects through SoundPool. The WAVs in res/raw are synthesized placeholders:
 * drop in real recordings with the same names to replace them.
 */
class SoundFx(context: Context) {

    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    private val ids: Map<Sfx, Int> = Sfx.entries.associateWith { pool.load(context, it.res, 1) }

    var enabled = true

    fun play(sfx: Sfx, volume: Float = 1f) {
        if (!enabled) return
        ids[sfx]?.let { pool.play(it, volume, volume, 1, 0, 1f) }
    }

    fun release() = pool.release()
}
