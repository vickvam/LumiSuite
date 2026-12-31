package com.vickvam.lumibox.free

import com.vickvam.lumibox.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException

/**
 * What LumiBox shows as long as the folder `api` is empty: films that everyone may watch and pass on. The open films of the Blender
 * studio (CC BY) and silent films and others whose rights have run out, from Wikimedia Commons and the Internet Archive.
 * They stand in `assets/films.json`, their pictures in `assets/films/`. Also an example of a `Source`.
 */
object FreeFilms : Source {
    @Serializable private data class Row(val title: String, val shape: RowStyle = RowStyle.Posters, val ids: List<String>)
    @Serializable private data class All(val heroes: List<String>, val rows: List<Row>, val fresh: List<Row>, val popular: List<String>, val films: List<Film>, val seasons: Map<String, List<Season>>, val streams: Map<String, Stream>)

    private val all: All by lazy { Json { ignoreUnknownKeys = true }.decodeFromString(All.serializer(), Store.ctx.assets.open("films.json").bufferedReader().use { it.readText() }) }
    private val by by lazy { all.films.associateBy { it.id } }
    private fun of(ids: List<String>) = ids.mapNotNull(by::get)
    private suspend fun <T> read(f: () -> T): T = withContext(Dispatchers.IO) { f() }

    override val name = "Film bebas"
    override suspend fun home() = read { Home(of(all.heroes), all.rows.map { Shelf(it.title, of(it.ids), it.shape) }) }
    override suspend fun genres() = read { all.films.flatMap { it.genres }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
    override suspend fun genre(name: String) = read { all.films.filter { name in it.genres } }
    override suspend fun fresh() = read { all.fresh.map { Shelf(it.title, of(it.ids), it.shape) } }
    override suspend fun popular() = read { of(all.popular) }
    override suspend fun search(words: String) = read {
        val q = words.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        all.films.map { f ->
            val title = f.title.lowercase(); val rest = (f.genres + f.mood + f.cast + f.makers + listOfNotNull(f.year?.toString(), if (f.series) "serial" else "film")).joinToString(" ").lowercase()
            f to if (q.any { it !in title && it !in rest }) 0 else q.sumOf { w -> (if (title.startsWith(w)) 5 else if (w in title) 3 else 1).toInt() }
        }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
    }
    override suspend fun details(id: String) = read {
        val f = by[id] ?: throw IOException("Film ini tidak ada lagi")
        Details(f, all.seasons[id].orEmpty(), all.films.filter { it.id != id }.map { o -> o to o.genres.count { it in f.genres } * 3 + o.mood.count { it in f.mood } }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }.take(9))
    }
    override suspend fun stream(id: String, episode: String?) = read { all.streams[episode ?: id] ?: throw IOException("Video ini tidak ada lagi") }
}
