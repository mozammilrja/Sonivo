package com.sonivo.service.playback

import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import android.util.Log
import com.sonivo.core.model.UserSettings

/** Equalizer and volume levelling on the player's audio session. Devices without these effects simply play unchanged. */
class AudioEffects {
    private var session = 0
    private var eq: Equalizer? = null
    private var leveller: AutoCloseable? = null
    private var settings = UserSettings()

    fun attach(audioSessionId: Int) { if (audioSessionId != session) { release(); session = audioSessionId; apply(settings) } }

    fun apply(s: UserSettings) {
        settings = s
        if (session == 0) return
        guarded("equalizer") {
            if (!s.eqEnabled) { eq?.release(); eq = null } else {
                val e = eq ?: Equalizer(0, session).also { eq = it }
                val range = e.bandLevelRange
                for (band in 0 until e.numberOfBands) {
                    val hz = e.getCenterFreq(band.toShort()) / 1000
                    e.setBandLevel(band.toShort(), level(gainAt(hz, s.eqBands), range[0].toInt(), range[1].toInt()).toShort())
                }
                e.enabled = true
            }
        }
        guarded("leveller") {
            if (!s.normalizeVolume || Build.VERSION.SDK_INT < 28) { leveller?.close(); leveller = null } else if (leveller == null) leveller = leveller(session)
        }
    }

    fun release() { guarded("release") { eq?.release(); leveller?.close() }; eq = null; leveller = null; session = 0 }

    /** A gentle compressor with make-up gain: quiet archive recordings come up, loud ones are held back. */
    @androidx.annotation.RequiresApi(28)
    private fun leveller(session: Int): AutoCloseable {
        val config = DynamicsProcessing.Config.Builder(DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2, false, 0, true, 1, false, 0, true).build()
        val fx = DynamicsProcessing(0, session, config)
        val mbc = DynamicsProcessing.MbcBand(true, 20_000f, 10f, 200f, 3f, -24f, 6f, -80f, 1f, 0f, 7f)
        for (ch in 0 until fx.channelCount) fx.setMbcBandByChannelIndex(ch, 0, mbc)
        fx.setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -1f, 0f))
        fx.enabled = true
        return AutoCloseable { fx.release() }
    }

    private inline fun guarded(what: String, block: () -> Unit) = try { block() } catch (e: RuntimeException) { Log.w("AudioEffects", "$what not available", e); Unit }

    companion object {
        private fun has(type: java.util.UUID) = try { android.media.audiofx.AudioEffect.queryEffects().orEmpty().any { it.type == type } } catch (_: RuntimeException) { false }
        /** Whether this device offers the effects at all. */
        val equalizerSupported by lazy { has(android.media.audiofx.AudioEffect.EFFECT_TYPE_EQUALIZER) }
        val levellingSupported by lazy { Build.VERSION.SDK_INT >= 28 && has(android.media.audiofx.AudioEffect.EFFECT_TYPE_DYNAMICS_PROCESSING) }

        private val BANDS = listOf(60, 230, 910, 3_600, 14_000)

        /** Interpolates the five designed bands (on a logarithmic scale) at the frequency of a device band. */
        fun gainAt(hz: Int, gains: List<Float>): Float {
            if (hz <= BANDS.first()) return gains.first()
            if (hz >= BANDS.last()) return gains.last()
            val i = BANDS.indexOfLast { it <= hz }
            val t = (Math.log(hz.toDouble() / BANDS[i]) / Math.log(BANDS[i + 1].toDouble() / BANDS[i])).toFloat()
            return gains[i] + (gains[i + 1] - gains[i]) * t
        }

        /** 0.5 is flat; the ends are ±10 dB or what the device allows. Values are millibels. */
        fun level(gain: Float, min: Int, max: Int): Int = ((gain - .5f) * 2 * 1000).toInt().coerceIn(maxOf(min, -1000), minOf(max, 1000))
    }
}
