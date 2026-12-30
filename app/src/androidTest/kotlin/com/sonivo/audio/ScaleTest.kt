package com.sonivo.audio

import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sonivo.core.model.*
import com.sonivo.data.db.SonivoDatabase
import com.sonivo.data.db.SeriesCategoryEntity
import com.sonivo.data.db.toEntity
import kotlin.system.measureNanoTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

/** A catalog as large as the real one (335 series, 5,695 tracks) in a separate in-memory database. Figures go to the log under "SonivoScale". */
class ScaleTest {
    @Test fun fullSizeCatalogStaysFast() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), SonivoDatabase::class.java).build()
        fun ms(name: String, limit: Long, block: suspend () -> Unit) {
            val runs = (1..7).map { measureNanoTime { runBlocking { block() } } / 1e6 }.sorted()
            Log.i("SonivoScale", "$name: median ${"%.1f".format(runs[3])} ms, slowest ${"%.1f".format(runs[6])} ms"); assertTrue("$name took ${runs[3]} ms", runs[3] < limit)
        }
        try {
            val series = (1..335).map { AudioSeries("s$it", if (it % 2 == 0) "प्रवचन माला $it" else "Discourse Series $it", artistId = "o", artistName = "Osho", language = if (it % 2 == 0) ContentLanguage.HINDI else ContentLanguage.ENGLISH, trackCount = 17) }
            val tracks = series.flatMap { s -> (1..17).map { AudioTrack("${s.id}-$it", s.id, s.title, it, "${s.title} भाग $it", "", "o", "Osho", 3_600_000, language = s.language) } }.map { it.toEntity() }
            ms("replace catalog", 1_500) { db.catalog().replaceHome(setOf("mock"), setOf("mock"), emptySet(), emptyMap(), emptyList(), emptyList(), series.mapIndexed { i, s -> s.copy(providerId = "mock").toEntity(i) }, series.map { SeriesCategoryEntity(it.id, "hindi") }) }
            db.catalog().putTracks(tracks)
            ms("search tracks", 250) { db.catalog().searchTracks("%pravachan mala 33%", "%zzz%", 60) }
            ms("search without a match", 250) { db.catalog().searchTracks("%nothing%", "%nichts%", 60) }
            ms("home series list", 100) { db.catalog().series().first() }
            ms("tracks of a series", 50) { db.catalog().tracks("s100").first() }
        } finally { db.close() }
    }
}
