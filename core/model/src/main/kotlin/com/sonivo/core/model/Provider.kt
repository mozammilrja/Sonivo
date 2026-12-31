package com.sonivo.core.model

data class ProviderInfo(
    val id: String,
    val name: String,
    val description: String,
    /** Credit line the source asks for or deserves. */
    val attribution: String,
    val website: String?,
    /** Development only: the UI labels its content as sample audio. */
    val isSample: Boolean = false,
    /** Sources whose rights depend on third parties start switched off; the listener decides. */
    val onByDefault: Boolean = true,
    /** Shown before switching the source on. */
    val notice: String = "",
)

/** What is missing before a source may be used. */
enum class Need(val label: String) { API_KEY("Needs an API key"), REGISTRATION("Needs registration"), PERMISSION("Needs permission"), LICENCE("Needs a licence") }

sealed interface ProviderAccess {
    data object Ready : ProviderAccess
    /** Permission, registration or configuration is missing. The source stays off and says why. */
    data class Blocked(val reason: String, val need: Need = Need.PERMISSION) : ProviderAccess
}

enum class AudioType(val label: String) { ALL("All audio"), SPOKEN("Spoken"), MUSIC("Music"), RADIO("Radio") }

data class SearchRequest(val query: String, val type: AudioType = AudioType.ALL, val language: ContentLanguage? = null, val page: Int = 0)

data class ProviderPage(val series: List<AudioSeries> = emptyList(), val tracks: List<AudioTrack> = emptyList(), val hasMore: Boolean = false, /** Part of the sources did not answer. */ val incomplete: Boolean = false)

/**
 * The start page of a source. When only a part could be loaded, [keepSeries] and [keepCategories] name what failed, so that its stored
 * titles stay instead of disappearing.
 */
data class ProviderHome(val series: List<AudioSeries>, val keepSeries: Set<String> = emptySet(), val keepCategories: Set<String> = emptySet())

/**
 * One source of audio. Ids are the provider's own; [ProviderManager] makes them unique across sources.
 * Functions throw [java.io.IOException] for network trouble and [CatalogException] for everything the listener should read.
 */
interface AudioProvider {
    val info: ProviderInfo
    val access: ProviderAccess get() = ProviderAccess.Ready
    suspend fun categories(): List<AudioCategory>
    /** The series Sonivo starts with. [AudioSeries.categoryIds] sorts them into categories. */
    suspend fun home(): ProviderHome
    suspend fun browse(categoryId: String, page: Int): ProviderPage = ProviderPage()
    suspend fun series(id: String): AudioSeries?
    suspend fun tracks(seriesId: String): List<AudioTrack>
    suspend fun search(request: SearchRequest): ProviderPage
    /** Called every time playback opens the track, so addresses that expire are always fresh. */
    suspend fun resolveStream(trackId: String): StreamResult
    suspend fun artists(): List<Artist> = emptyList()
    suspend fun transcript(trackId: String): List<TranscriptLine> = emptyList()
}

/** All sources this build knows. Removing one never affects the others. */
class ProviderRegistry(private val source: () -> List<AudioProvider>) {
    val all: List<AudioProvider> get() = source()
    operator fun get(id: String): AudioProvider? = all.firstOrNull { it.info.id == id }
}

enum class ProviderHealth { OFF, BLOCKED, NOT_LOADED, LOADING, CONNECTED, FAILED }

data class ProviderState(val info: ProviderInfo, val enabled: Boolean, val health: ProviderHealth, val detail: String = "")

data class ProviderFailure(val providerId: String, val name: String, val message: String)

data class SearchOutcome(val results: SearchResults, val failures: List<ProviderFailure> = emptyList(), val hasMore: Boolean = false)

/** `provider:id`. The sample catalog keeps its bare ids. */
object ProviderIds {
    const val SAMPLE = "mock"
    fun global(provider: String, id: String) = if (provider == SAMPLE || id.isEmpty()) id else "$provider:$id"
    fun provider(global: String): String = global.substringBefore(':', "").takeIf { it.isNotEmpty() && it.all { c -> c in 'a'..'z' || c in '0'..'9' } } ?: SAMPLE
    fun local(global: String): String = if (provider(global) == SAMPLE) global else global.substringAfter(':')
}
