package com.sonivo.provider.mock

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.sonivo.core.model.*
import kotlinx.coroutines.delay

/**
 * Development catalog: the titles of the frozen design with synthesised sample tones. Only the debug build contains this module.
 * [latencyMs] makes loading states visible.
 */
class MockProvider(private val context: Context, private val latencyMs: Long = 250) : AudioProvider {
    override val info = ProviderInfo("mock", "Sample catalogue", "Test tones for development", "Development sample catalogue: titles from the design, synthesised test tones as audio. It contains no Osho World recordings.", null, isSample = true)

    private data class S(
        val id: String, val title: String, val alt: String, val desc: String, val art: String, val kind: SeriesKind, val lang: ContentLanguage, val count: Int,
        val cats: List<String>, val tracks: List<Pair<String, String>>, val artist: String = "osho", val artistName: String = "Osho",
    )

    private val catalog = listOf(
        S("ashtavakra", "अष्टावक्र महागीता", "Ashtavakra Mahageeta", "Ashtavakra Mahageeta — Osho's timeless Hindi discourses on pure awareness and non-duality.", "ripple", SeriesKind.SERIES, ContentLanguage.HINDI, 91, listOf(CategoryIds.HINDI, "ashtavakra"),
            listOf("महाक्रांति की उदघोषणा" to "Mahakranti", "साक्षी भाव ही धर्म है" to "Sakshi Bhav", "जागरण महामंत्र है" to "Jagran", "कर्म, विचार, भाव और साक्षी" to "Karma Vichar", "साधना नहीं, निष्ठा" to "Sadhana", "जागो और भोगो" to "Jago", "जानना और तैरना" to "Janana", "नियंता नहीं, साक्षी बनो" to "Niyanta", "मेरा मुझको नमस्कार" to "Namaskar", "हरि ॐ तत्सत्" to "Hari Om", "दुख का मूल" to "Dukh ka Mool", "शून्य का संगीत" to "Shunya ka Sangeet", "असंग और अद्वैत" to "Asang", "स्वयं में विश्राम" to "Vishram")),
        S("book-of-secrets", "The Book of Secrets", "", "112 Meditations to Discover the Mystery Within — Vigyan Bhairav Tantra commentary.", "light_ray", SeriesKind.SERIES, ContentLanguage.ENGLISH, 80, listOf(CategoryIds.ENGLISH),
            listOf("The World of Tantra" to "", "Breathing: The Bridge to Reality" to "", "Awareness Between Two Breaths" to "", "Overcoming the Deceptions of the Mind" to "")),
        S("geeta-darshan", "गीता दर्शन", "Geeta Darshan", "Discourses on the eighteen chapters of the Bhagavad Gita.", "mountains", SeriesKind.SERIES, ContentLanguage.HINDI, 180, listOf(CategoryIds.HINDI, "krishna"),
            listOf("विचारवान अर्जुन" to "Vicharvan Arjun", "अर्जुन के विषाद का विश्लेषण" to "Vishad", "विषाद और संताप" to "Santap", "दलीलों के पीछे छिपा ममत्व" to "Mamatva")),
        S("bamboo-silence", "Bamboo Silence", "", "Evening bansuri, santoor, and ambient acoustic music for quiet sitting.", "flute", SeriesKind.ALBUM, ContentLanguage.NONE, 12, listOf(CategoryIds.MUSIC, CategoryIds.MEDITATION),
            listOf("Evening Bansuri" to "", "Monsoon Santoor" to "", "White Cloud Chants" to "", "Whirling in Silence" to "", "Evening Bansuri in Raga Yaman" to "", "Lake at First Light" to ""), "ensemble", "Osho Music Ensemble"),
        S("dhammapada", "The Dhammapada", "", "The way of the Buddha: talks on the sutras of Gautama the Buddha.", "lotus", SeriesKind.SERIES, ContentLanguage.ENGLISH, 120, listOf(CategoryIds.ENGLISH, "buddha"), listOf("We Are What We Think" to "", "Love Is the Law" to "", "Wakefulness Is Life" to "")),
        S("amrit-ki-disha", "अमृत की दिशा", "Amrit ki Disha", "Talks on the search for the deathless within.", "forest", SeriesKind.SERIES, ContentLanguage.HINDI, 20, listOf(CategoryIds.HINDI), listOf("जीवन क्या है" to "Jeevan", "मौन की ओर" to "Maun")),
        S("dhyan-sutra", "ध्यान सूत्र", "Dhyan Sutra", "Meditation camp talks on body, breath, thought and feeling.", "lake", SeriesKind.SERIES, ContentLanguage.HINDI, 14, listOf(CategoryIds.HINDI, CategoryIds.MEDITATION), listOf("अंतर्यात्रा" to "Antaryatra", "शरीर शुद्धि" to "Sharir Shuddhi", "विचार शुद्धि" to "Vichar Shuddhi")),
        S("mustard-seed", "The Mustard Seed", "", "Commentaries on the Gospel according to Thomas.", "leaf", SeriesKind.SERIES, ContentLanguage.ENGLISH, 21, listOf(CategoryIds.ENGLISH), listOf("The Quality of a Seed" to "", "On Fasting and Prayer" to "")),
        S("zen-manifesto", "The Zen Manifesto", "", "Freedom from oneself: the last series of Zen talks.", "zen_garden", SeriesKind.SERIES, ContentLanguage.ENGLISH, 16, listOf(CategoryIds.ENGLISH, "zen"), listOf("Freedom from Oneself" to "", "No Mind" to "")),
        S("sambhog-samadhi", "संभोग से समाधि की ओर", "Sambhog se Samadhi ki Or", "Early Hindi talks on energy and its transformation.", "silk", SeriesKind.SERIES, ContentLanguage.HINDI, 18, listOf(CategoryIds.HINDI), listOf("परमात्मा की सृजन-ऊर्जा" to "Srijan Urja", "जगत का अस्तित्व" to "Astitva")),
        S("kabir-suno", "सुनो भई साधो", "Suno Bhai Sadho", "Talks on the songs of Kabir.", "leaf", SeriesKind.SERIES, ContentLanguage.HINDI, 20, listOf(CategoryIds.HINDI, "kabir", CategoryIds.SONGS), listOf("माया महाठगिनी" to "Maya", "मन गोरख मन गोविंदा" to "Man Gorakh")),
        S("whirling-heart", "Whirling Heart", "", "Celebration music and keertans.", "silk", SeriesKind.KEERTAN, ContentLanguage.NONE, 14, listOf(CategoryIds.MUSIC, CategoryIds.KEERTANS, CategoryIds.SONGS, "sufi"), listOf("La Ilaha — Celebration Keertan" to "", "Turning Song" to ""), "commune", "Osho Commune Music"),
        S("sufi-ecstasy", "Sufi Ecstasy", "", "Music for whirling.", "silk", SeriesKind.ALBUM, ContentLanguage.NONE, 10, listOf(CategoryIds.MUSIC, "sufi"), listOf("Desert Moon" to "", "Turning Inward" to ""), "ensemble", "Osho Music Ensemble"),
        S("dynamic", "Dynamic Meditation", "", "A morning meditation in five stages.", "lake", SeriesKind.MEDITATION, ContentLanguage.NONE, 5, listOf(CategoryIds.MEDITATION), listOf("Breathing" to "", "Catharsis" to "", "Hoo" to "", "Silence" to "", "Celebration" to ""), "meditations", "Osho Meditation"),
        S("kundalini", "Kundalini Meditation", "", "An evening meditation in four stages.", "zen_garden", SeriesKind.MEDITATION, ContentLanguage.NONE, 4, listOf(CategoryIds.MEDITATION), listOf("Shaking" to "", "Dancing" to "", "Sitting" to "", "Lying Down" to ""), "meditations", "Osho Meditation"),
        S("nadabrahma", "Nadabrahma Meditation", "", "A humming meditation.", "lotus", SeriesKind.MEDITATION, ContentLanguage.NONE, 3, listOf(CategoryIds.MEDITATION), listOf("Humming" to "", "Hand Movements" to "", "Stillness" to ""), "meditations", "Osho Meditation"),
    )

    private val clips = listOf(R.raw.sample_a to 180_000L, R.raw.sample_b to 150_000L, R.raw.sample_c to 30_000L)

    private fun art(name: String) = "art:$name"
    /** The last clip is short on purpose: it makes automatic advance easy to test. */
    private fun clip(number: Int) = clips[(number - 1) % 3]

    private fun tracksOf(s: S): List<AudioTrack> = (1..s.count).map { n ->
        val named = s.tracks.getOrNull(n - 1)
        val kind = when (s.kind) { SeriesKind.SERIES -> TrackKind.DISCOURSE; SeriesKind.MEDITATION -> TrackKind.MEDITATION; else -> TrackKind.MUSIC }
        val part = if (s.lang == ContentLanguage.HINDI) "भाग" else "Part"
        AudioTrack(
            "${s.id}-$n", s.id, s.title, n, named?.first ?: "${s.title} — $part ${"%02d".format(n)}", listOfNotNull(named?.second?.takeIf { it.isNotEmpty() }, s.alt.takeIf { it.isNotEmpty() }).joinToString(" "),
            s.artist, s.artistName, clip(n).second, art(s.art), kind, s.lang, available = !(s.id == "geeta-darshan" && n == 3), downloadable = true,
        )
    }

    private fun S.model() = AudioSeries(id, title, alt, desc, artist, artistName, art(art), kind, lang, count, (1..count).sumOf { clip(it).second }, cats)

    override suspend fun categories(): List<AudioCategory> {
        delay(latencyMs)
        fun c(id: String, t: String, d: String, color: Long, a: String) = AudioCategory(id, t, d, color, art(a))
        return listOf(
            c(CategoryIds.HINDI, "Hindi discourses", "Original Hindi discourse series by Osho", 0xFF8D67AB, "ripple"),
            c(CategoryIds.ENGLISH, "English discourses", "Original English discourse series by Osho", 0xFF1E3264, "light_ray"),
            c(CategoryIds.MUSIC, "Music", "Instrumental albums and celebration music", 0xFFE8115B, "flute"),
            c(CategoryIds.MEDITATION, "Meditation", "Guided stages and music for meditation", 0xFF148A08, "lake"),
            c(CategoryIds.SONGS, "Spiritual songs", "Songs of the mystics", 0xFFBC5900, "forest"),
            c(CategoryIds.KEERTANS, "Keertans", "Celebration and singing", 0xFFD84000, "silk"),
            c("buddha", "Buddha", "On the sutras of Gautama the Buddha", 0xFF503750, "lotus"),
            c("krishna", "Krishna", "On the Bhagavad Gita", 0xFF0D73EC, "mountains"),
            c("kabir", "Kabir", "On the songs of Kabir", 0xFF477D95, "leaf"),
            c("zen", "Zen", "On Zen stories and masters", 0xFF27856A, "zen_garden"),
            c("sufi", "Sufi", "Whirling and Sufi music", 0xFF777777, "silk"),
            c("ashtavakra", "Ashtavakra", "The Ashtavakra dialogues", 0xFFB02897, "ripple"),
        )
    }

    override suspend fun artists() = listOf(
        Artist("osho", "Osho", "Speaker", art("osho"), "Hindi and English"),
        Artist("ensemble", "Osho Music Ensemble", "Artist", art("flute"), "Instrumental music"),
        Artist("commune", "Osho Commune Music", "Artist", art("silk"), "Celebration music"),
        Artist("meditations", "Osho Meditation", "Artist", art("lake"), "Music for meditation"),
    )

    override suspend fun home(): ProviderHome { delay(latencyMs * 2); return ProviderHome(catalog.map { it.model() }) }

    override suspend fun series(id: String) = catalog.firstOrNull { it.id == id }?.model()
    override suspend fun tracks(seriesId: String): List<AudioTrack> { delay(latencyMs); return catalog.firstOrNull { it.id == seriesId }?.let(::tracksOf).orEmpty() }

    override suspend fun search(request: SearchRequest): ProviderPage {
        delay(latencyMs)
        val q = SearchText.fold(request.query)
        if (q.isEmpty()) return ProviderPage()
        val all = catalog.asSequence().flatMap { tracksOf(it) }.filter { q in SearchText.key(it.title, it.altTitle, it.seriesTitle) }.drop(request.page * 30).take(31).toList()
        return ProviderPage(tracks = all.take(30), hasMore = all.size > 30)
    }

    override suspend fun resolveStream(trackId: String): StreamResult {
        val number = trackId.substringAfterLast('-').toIntOrNull() ?: return StreamResult.Unavailable("Unknown track")
        if (trackId == "geeta-darshan-3") return StreamResult.Unavailable("Unavailable in catalog")
        val url = Uri.Builder().scheme(ContentResolver.SCHEME_ANDROID_RESOURCE).authority(context.packageName).appendPath(clip(number).first.toString()).build()
        return StreamResult.Available(url.toString(), "audio/mp4", downloadable = true)
    }

    override suspend fun transcript(trackId: String) = if (!trackId.startsWith("ashtavakra-")) emptyList() else listOf(
        TranscriptLine(0, "जब मन मौन होता है, तब पहली बार तुम स्वयं के भीतर के संगीत को सुनते हो।"),
        TranscriptLine(20_000, "अष्टावक्र कहते हैं—कुछ करना नहीं है, बस साक्षी होकर देख लेना है। देखना ही क्रांति है।"),
        TranscriptLine(45_000, "विचार आते हैं और चले जाते हैं; तुम आकाश हो, बादल नहीं।"),
        TranscriptLine(70_000, "Silence is not the absence of sound; it is the presence of awareness beyond words."),
        TranscriptLine(100_000, "जैसे ही तुम साक्षी बनते हो, भीतर का कोलाहल अपने आप शांत हो जाता है।"),
    )
}
