package com.sonivo.core.ui

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.sonivo.core.model.*

// The words for everything the model knows. The model itself has none, so each word exists once and can be translated.

val SeriesKind.label get() = when (this) {
    SeriesKind.SERIES -> R.string.kind_series; SeriesKind.ALBUM -> R.string.kind_album; SeriesKind.KEERTAN -> R.string.kind_keertan; SeriesKind.MEDITATION -> R.string.kind_meditation
    SeriesKind.AUDIOBOOK -> R.string.kind_audiobook; SeriesKind.PODCAST -> R.string.kind_podcast; SeriesKind.STATION -> R.string.kind_station
}
/** What such a title consists of. */
@get:PluralsRes
val SeriesKind.parts get() = when (this) { SeriesKind.SERIES, SeriesKind.PODCAST -> R.plurals.episodes; SeriesKind.AUDIOBOOK -> R.plurals.chapters; SeriesKind.MEDITATION -> R.plurals.stages; else -> R.plurals.tracks }

val ContentLanguage.label get() = when (this) { ContentLanguage.HINDI -> R.string.language_hindi; ContentLanguage.ENGLISH -> R.string.language_english; ContentLanguage.NONE -> null }

val LanguageFilter.label get() = when (this) {
    LanguageFilter.HINDI -> R.string.language_hindi; LanguageFilter.PUNJABI -> R.string.language_punjabi; LanguageFilter.ENGLISH -> R.string.language_english; LanguageFilter.TAMIL -> R.string.language_tamil; LanguageFilter.TELUGU -> R.string.language_telugu
    LanguageFilter.MALAYALAM -> R.string.language_malayalam; LanguageFilter.KANNADA -> R.string.language_kannada; LanguageFilter.BENGALI -> R.string.language_bengali; LanguageFilter.MARATHI -> R.string.language_marathi
    LanguageFilter.BHOJPURI -> R.string.language_bhojpuri; LanguageFilter.INTERNATIONAL -> R.string.language_international
}

/** A letter of the script, as a picture for the language. It is not translated. */
val LanguageFilter.letter: String? get() = when (this) {
    LanguageFilter.HINDI -> "हि"; LanguageFilter.PUNJABI -> "ਪੰ"; LanguageFilter.ENGLISH -> "En"; LanguageFilter.TAMIL -> "த"; LanguageFilter.TELUGU -> "తె"; LanguageFilter.MALAYALAM -> "മ"; LanguageFilter.KANNADA -> "ಕ"
    LanguageFilter.BENGALI -> "বা"; LanguageFilter.MARATHI -> "म"; LanguageFilter.BHOJPURI -> "भो"; LanguageFilter.INTERNATIONAL -> null
}

val EqPreset.label get() = when (this) { EqPreset.SPOKEN_WORD -> R.string.preset_spoken; EqPreset.ACOUSTIC -> R.string.preset_acoustic; EqPreset.DEEP_MEDITATION -> R.string.preset_meditation; EqPreset.FLAT -> R.string.preset_flat; EqPreset.CUSTOM -> R.string.preset_custom }

val HomeSectionType.title get() = when (this) {
    HomeSectionType.POPULAR -> R.string.videos_popular; HomeSectionType.HINDI -> R.string.videos_hindi; HomeSectionType.PUNJABI -> R.string.videos_punjabi; HomeSectionType.ENGLISH -> R.string.videos_english; HomeSectionType.TAMIL -> R.string.videos_tamil
    HomeSectionType.TELUGU -> R.string.videos_telugu; HomeSectionType.MALAYALAM -> R.string.videos_malayalam; HomeSectionType.KANNADA -> R.string.videos_kannada; HomeSectionType.BENGALI -> R.string.videos_bengali
    HomeSectionType.MARATHI -> R.string.videos_marathi; HomeSectionType.BHOJPURI -> R.string.videos_bhojpuri; HomeSectionType.INTERNATIONAL -> R.string.videos_international
    HomeSectionType.ARTISTS -> R.string.videos_artists; HomeSectionType.PLAYLISTS -> R.string.videos_playlists; HomeSectionType.DISCOVERY -> R.string.videos_discovery; HomeSectionType.LATEST -> R.string.videos_latest
}

val VideoObstacle.title get() = when (this) { VideoObstacle.EMBEDDING_OFF -> R.string.obstacle_embedding; VideoObstacle.AGE_RESTRICTED -> R.string.obstacle_age; VideoObstacle.REGION -> R.string.obstacle_region }
val VideoObstacle.message get() = when (this) { VideoObstacle.EMBEDDING_OFF -> R.string.obstacle_embedding_why; VideoObstacle.AGE_RESTRICTED -> R.string.obstacle_age_why; VideoObstacle.REGION -> R.string.obstacle_region_why }

val VideoProblem.message get() = when (this) {
    VideoProblem.NOT_CONFIGURED -> R.string.youtube_not_configured; VideoProblem.KEY_REJECTED -> R.string.youtube_key_rejected; VideoProblem.QUOTA -> R.string.youtube_quota; VideoProblem.BUSY -> R.string.youtube_busy
    VideoProblem.NETWORK -> R.string.youtube_network; VideoProblem.NOT_FOUND -> R.string.youtube_not_found; VideoProblem.UNEXPECTED -> R.string.youtube_unexpected; VideoProblem.OFF -> R.string.youtube_off
}

/** "1 track", "2 tracks". */
@Composable fun count(@PluralsRes things: Int, n: Int) = pluralStringResource(things, n, n)
fun Resources.count(@PluralsRes things: Int, n: Int) = getQuantityString(things, n, n)
