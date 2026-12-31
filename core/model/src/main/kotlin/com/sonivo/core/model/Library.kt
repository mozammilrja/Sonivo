package com.sonivo.core.model

data class Playlist(val id: Long, val name: String, val trackCount: Int, val durationMs: Long, val artworkUrl: String?, val createdAt: Long)

data class HistoryItem(val track: AudioTrack, val playedAt: Long, val positionMs: Long, val completed: Boolean)

enum class DownloadStatus { QUEUED, RUNNING, PAUSED, COMPLETED, FAILED }

enum class DownloadError { NETWORK, STORAGE_FULL, NOT_PERMITTED, UNAVAILABLE }

data class DownloadItem(
    val track: AudioTrack,
    val status: DownloadStatus,
    val bytesDone: Long,
    val bytesTotal: Long,
    val error: DownloadError? = null,
    val updatedAt: Long = 0,
) {
    val progress: Float get() = if (bytesTotal > 0) (bytesDone.toFloat() / bytesTotal).coerceIn(0f, 1f) else 0f
}

enum class ThemeMode { DARK, LIGHT, SYSTEM }

enum class EqPreset(val label: String, val gains: List<Float>) {
    // Heights of the five bands (60 Hz, 230 Hz, 910 Hz, 3.6 kHz, 14 kHz) in the frozen design; 0.5 is flat.
    SPOKEN_WORD("Spoken Word", listOf(.40f, .60f, .80f, .75f, .50f)),
    ACOUSTIC("Acoustic", listOf(.62f, .56f, .50f, .60f, .66f)),
    DEEP_MEDITATION("Deep Meditation", listOf(.75f, .65f, .50f, .42f, .35f)),
    FLAT("Flat", List(5) { .5f }),
    CUSTOM("Custom", List(5) { .5f }),
}

data class UserSettings(
    val theme: ThemeMode = ThemeMode.DARK,
    val showHindi: Boolean = true,
    val showEnglish: Boolean = true,
    val crossfadeSec: Int = 0,
    val gapless: Boolean = true,
    val autoplayNext: Boolean = true,
    val normalizeVolume: Boolean = false,
    val skipSilence: Boolean = false,
    /** Applies to discourses only; music always plays at normal speed. */
    val discourseSpeed: Float = 1f,
    val eqEnabled: Boolean = false,
    val eqPreset: EqPreset = EqPreset.SPOKEN_WORD,
    val eqBands: List<Float> = EqPreset.SPOKEN_WORD.gains,
    val lastSyncAt: Long = 0,
    val splashSeen: Boolean = false,
    /** Audio sources the listener switched on or off; others follow their default. */
    val providerChoices: Map<String, Boolean> = emptyMap(),
    /** When the listener accepted the terms for YouTube videos; 0 = not yet. */
    val youTubeAgreedAt: Long = 0,
    /** Names of [LanguageFilter] the listener chose; they come first on Home. Empty means no preference. */
    val languages: Set<String> = emptySet(),
    /** The welcome page was answered. */
    val welcomed: Boolean = false,
    /** A new listener who hasn't answered it yet. */
    val welcomePending: Boolean = false,
)

/** What was playing when the app was last used, for resuming after a restart. */
data class PlaybackSnapshot(val trackIds: List<String>, val index: Int, val positionMs: Long, val contextTitle: String, val shuffle: Boolean, val repeat: RepeatSetting)

enum class RepeatSetting { OFF, ALL, ONE }
