package com.sonivo.provider.youtube

import com.sonivo.core.model.LanguageFilter
import com.sonivo.core.model.VideoTopic

/**
 * Which channels and searches Sonivo starts from. These are only starting points: every title, picture and name on screen comes from
 * YouTube at run time. To add a language, extend [LanguageFilter], HomeSectionType and this file.
 */
internal object Curated {
    /** The name is for readers of this file; the app shows the one YouTube sends. */
    class Channel(val id: String, val name: String)

    // Each id was compared with the channel name and uploads in YouTube's public feed on 31 December 2026. scripts/youtube-check.sh repeats that.
    val labels: Map<LanguageFilter, List<Channel>> = mapOf(
        LanguageFilter.HINDI to listOf(Channel("UCq-Fj5jknLsUf-MWSy4_brA", "T-Series"), Channel("UCJrDMFOdv1I2k8n9oK_V21w", "Tips Official"), Channel("UC56gTxNs4f9xZ7Pa2i5xNzg", "Sony Music India"), Channel("UCFFbwnve3yF62-tVXkTyHqg", "Zee Music Company")),
        LanguageFilter.PUNJABI to listOf(Channel("UCOsyDsO5tIt-VZ1iwjdQmew", "Speed Records"), Channel("UCxQRUQmsAHA5GMAI4nddx_w", "White Hill Music"), Channel("UCcvNYxWXR_5TjVK7cSCdW-g", "T-Series Apna Punjab"), Channel("UClZF7OsrECe3t_ADrjZEh_Q", "Geet MP3")),
        LanguageFilter.ENGLISH to listOf(Channel("UCGgf_k1y-_d-4Eh922iCCJg", "Interscope Records"), Channel("UCqECaJ8Gagnn7YCbPEzWH6g", "Taylor Swift"), Channel("UC0C-w0YjGpqDXGB8IHb662A", "Ed Sheeran"), Channel("UCDPM_n1atn2ijUwHd0NNRQw", "Coldplay")),
        LanguageFilter.TAMIL to listOf(Channel("UCLbdVvreihwZRL6kwuEUYsA", "Think Music India"), Channel("UCAEv0ANkT221wXsTnxFnBsQ", "T-Series Tamil"), Channel("UCn4rEMqKtwBQ6-oEwbd4PcA", "Sony Music South")),
        LanguageFilter.TELUGU to listOf(Channel("UCNApqoVYJbYSrni4YsbXzyQ", "Aditya Music"), Channel("UC68nKdrLbLL0Vj7ilVkLmmg", "Saregama Telugu")),
        LanguageFilter.MALAYALAM to listOf(Channel("UCUoj77TIUy9DhLNe5EVmF-A", "T-Series Malayalam"), Channel("UCqow9MwWxJyKZfWbZ-JFI7Q", "Manorama Music Songs"), Channel("UChRi1dpwnsZcIo1LSwzY0Iw", "Muzik247")),
        LanguageFilter.KANNADA to listOf(Channel("UCLtCejNl8eAg4PO_9lf2TIg", "Anand Audio"), Channel("UCovxnbWKPCA5iJDxa9zbBew", "T-Series Kannada"), Channel("UC3nd8KWMTo8w_KOyPBs1HsA", "Lahari Music Kannada")),
        LanguageFilter.BENGALI to listOf(Channel("UCCPPUrQOQ12l9Xr-B7A351Q", "SVF Music"), Channel("UC2GXNqco-k7fwg2SMM6SAzQ", "SVF")),
        LanguageFilter.MARATHI to listOf(Channel("UCe7UKRSJM6ITMfXX-CbET0w", "Everest Marathi"), Channel("UCYZG6B766qsa2UlztyjgbCA", "Sagarika Music - Marathi"), Channel("UCf40kH47yvowumzzK9LVKKg", "Zee Music Marathi")),
        // YouTube's feed didn't answer for these two; id and name agree in YouTube's own page titles and at Social Blade.
        LanguageFilter.BHOJPURI to listOf(Channel("UCpN-WGQgGsOrXm7nHXDdTDA", "T-Series Hamaar Bhojpuri"), Channel("UCYLlkv4hivYJlOk6Lo-RHNQ", "Wave Music Bhojpuri")),
        LanguageFilter.INTERNATIONAL to listOf(Channel("UCYLNGLIzMhRTi6ZOLjAPSmw", "Shakira"), Channel("UCweOkPb1wVVH0Q0Tlj4a5Pw", "1theK (원더케이)"), Channel("UC3IZKseVpdzPSBaWxBxundA", "HYBE LABELS"), Channel("UCaO6TYtlC8U5ttz62hTrZgg", "JYP Entertainment")),
    )
    val artists = listOf(Channel("UCtFOW7jJXChfFNoucRFqRmw", "Arijit Singh"), Channel("UCcL78rRNuUQ8t7Dx4CLmRqA", "Shreya Ghoshal Official"), Channel("UC3mb5QRlm4VQmOZD_P0ctGw", "A. R. Rahman"), Channel("UC1mupr-2YbkxQVmcO3ve6SA", "Anirudh Ravichander"), Channel("UCUQg_UBQfVjptn7Wqcgzz-w", "Badshah"), Channel("UCf0KybguYN3FqbRoxCbR6kw", "U1 Records"), Channel("UCqECaJ8Gagnn7YCbPEzWH6g", "Taylor Swift"), Channel("UC0C-w0YjGpqDXGB8IHb662A", "Ed Sheeran"), Channel("UCDPM_n1atn2ijUwHd0NNRQw", "Coldplay"), Channel("UCLkAepWjdylmXSltofFvsYQ", "BANGTANTV"), Channel("UCOmHUn--16B90oW2L6FRR3A", "BLACKPINK"), Channel("UCDYFISYJx2tSc6cyhvx0N5Q", "Sonu Nigam"), Channel("UCYLNGLIzMhRTi6ZOLjAPSmw", "Shakira"))

    /** One label per language that keeps real playlists. */
    val playlistLabels get() = listOf(LanguageFilter.HINDI, LanguageFilter.PUNJABI, LanguageFilter.TAMIL, LanguageFilter.TELUGU).map { labels.getValue(it).first() }

    val searches = mapOf(
        LanguageFilter.HINDI to "hindi songs official video", LanguageFilter.PUNJABI to "punjabi songs official video", LanguageFilter.ENGLISH to "english pop songs official video", LanguageFilter.TAMIL to "tamil songs video song",
        LanguageFilter.TELUGU to "telugu songs video song", LanguageFilter.MALAYALAM to "malayalam songs video song", LanguageFilter.KANNADA to "kannada songs video song", LanguageFilter.BENGALI to "bengali songs official video",
        LanguageFilter.MARATHI to "marathi songs official video", LanguageFilter.BHOJPURI to "bhojpuri songs video song", LanguageFilter.INTERNATIONAL to "international hits official music video",
    )

    val topics = listOf(
        VideoTopic("Bollywood", "bollywood songs official video", 0xFFB5451B), VideoTopic("Romantic", "hindi romantic songs official video", 0xFF9C2F5B), VideoTopic("Devotional", "bhajan devotional songs", 0xFF8A5A00),
        VideoTopic("Indie India", "indian indie music official video", 0xFF27756A), VideoTopic("Hip-hop", "hip hop official music video", 0xFF5A4FB0), VideoTopic("Dance", "dance party songs official video", 0xFF1E5FA8),
        VideoTopic("Classical", "indian classical music performance", 0xFF4B6B1F), VideoTopic("Ghazals", "ghazal live performance", 0xFF8D4A9E), VideoTopic("K-pop", "kpop official mv", 0xFFA3371F), VideoTopic("Rock", "rock official music video", 0xFF1E3264),
    )
}
