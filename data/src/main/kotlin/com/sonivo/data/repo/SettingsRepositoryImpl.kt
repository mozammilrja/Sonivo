package com.sonivo.data.repo

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.sonivo.core.model.*
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("settings", ReplaceFileCorruptionHandler { emptyPreferences() })

@Singleton
class SettingsRepositoryImpl(private val store: DataStore<Preferences>) : SettingsRepository {
    @Inject constructor(@ApplicationContext context: Context) : this(context.store)

    override val settings = store.data.map(::read).distinctUntilChanged()
    override suspend fun update(transform: (UserSettings) -> UserSettings) { store.edit { p -> write(p, transform(read(p))) } }

    private fun read(p: Preferences): UserSettings {
        val d = UserSettings()
        return UserSettings(
            theme = enumOr(p[THEME], d.theme), showHindi = p[HINDI] ?: d.showHindi, showEnglish = p[ENGLISH] ?: d.showEnglish,
            crossfadeSec = p[CROSSFADE] ?: d.crossfadeSec, gapless = p[GAPLESS] ?: d.gapless, autoplayNext = p[AUTOPLAY] ?: d.autoplayNext,
            normalizeVolume = p[NORMALIZE] ?: d.normalizeVolume, skipSilence = p[SILENCE] ?: d.skipSilence, discourseSpeed = p[SPEED] ?: d.discourseSpeed,
            eqEnabled = p[EQ] ?: d.eqEnabled, eqPreset = enumOr(p[EQ_PRESET], d.eqPreset),
            eqBands = p[EQ_BANDS]?.split(',')?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 5 } ?: d.eqBands,
            lastSyncAt = p[SYNC] ?: 0, splashSeen = p[SPLASH] ?: false,
            providerChoices = p[SOURCES].orEmpty().associate { it.substringBeforeLast('=') to it.endsWith("=1") }, youTubeAgreedAt = p[YOUTUBE] ?: 0, languages = p[LANGUAGES].orEmpty(), welcomed = p[WELCOMED] ?: false, welcomePending = p[WELCOME_PENDING] ?: false,
        )
    }

    private fun write(p: MutablePreferences, s: UserSettings) {
        p[THEME] = s.theme.name; p[HINDI] = s.showHindi; p[ENGLISH] = s.showEnglish; p[CROSSFADE] = s.crossfadeSec; p[GAPLESS] = s.gapless
        p[AUTOPLAY] = s.autoplayNext; p[NORMALIZE] = s.normalizeVolume; p[SILENCE] = s.skipSilence; p[SPEED] = s.discourseSpeed; p[EQ] = s.eqEnabled
        p[EQ_PRESET] = s.eqPreset.name; p[EQ_BANDS] = s.eqBands.joinToString(","); p[SYNC] = s.lastSyncAt; p[SPLASH] = s.splashSeen
        p[SOURCES] = s.providerChoices.map { (id, on) -> id + if (on) "=1" else "=0" }.toSet(); p[YOUTUBE] = s.youTubeAgreedAt; p[LANGUAGES] = s.languages; p[WELCOMED] = s.welcomed; p[WELCOME_PENDING] = s.welcomePending
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T) = enumValues<T>().firstOrNull { it.name == name } ?: default

    private companion object {
        val THEME = stringPreferencesKey("theme"); val HINDI = booleanPreferencesKey("show_hindi"); val ENGLISH = booleanPreferencesKey("show_english")
        val CROSSFADE = intPreferencesKey("crossfade_sec"); val GAPLESS = booleanPreferencesKey("gapless"); val AUTOPLAY = booleanPreferencesKey("autoplay_next")
        val NORMALIZE = booleanPreferencesKey("normalize"); val SILENCE = booleanPreferencesKey("skip_silence"); val SPEED = floatPreferencesKey("discourse_speed")
        val EQ = booleanPreferencesKey("eq"); val EQ_PRESET = stringPreferencesKey("eq_preset"); val EQ_BANDS = stringPreferencesKey("eq_bands")
        val SYNC = longPreferencesKey("last_sync"); val SPLASH = booleanPreferencesKey("splash_seen"); val SOURCES = stringSetPreferencesKey("audio_sources"); val YOUTUBE = longPreferencesKey("youtube_agreed"); val LANGUAGES = stringSetPreferencesKey("languages"); val WELCOMED = booleanPreferencesKey("welcomed"); val WELCOME_PENDING = booleanPreferencesKey("welcome_pending")
    }
}
