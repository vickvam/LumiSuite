package com.vickvam.lumibox

import com.vickvam.lumibox.api.Api
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The MovieBox catalogue: only against the live service, as the build runs with LIVE=1. */
class MovieboxTest {
    @Test fun liveMovieboxCatalogue() = runBlocking {
        assumeTrue(System.getenv("LIVE") == "1")
        val api = Api()
        val home = api.home()
        println("LIVE MovieBox home: heroes=${home.heroes.size} shelves=${home.shelves.map { it.title }}")
        assertTrue(home.heroes.isNotEmpty())
        assertTrue(home.shelves.isNotEmpty())
        assertTrue(home.shelves.any { it.title == "Film Trending di Indonesia" })

        val genres = api.genres()
        println("LIVE MovieBox genres: ${genres.size} ${genres.take(6)}")
        assertTrue(genres.isNotEmpty())

        val fresh = api.fresh()
        println("LIVE MovieBox fresh: ${fresh.map { "${it.title}=${it.films.size}" }}")
        assertTrue(fresh.isNotEmpty())
        val popular = api.popular()
        println("LIVE MovieBox popular: ${popular.size}")
        assertTrue(popular.isNotEmpty())
        val byGenre = api.genre(genres.first())
        println("LIVE MovieBox genre ${genres.first()}: ${byGenre.size}")
        assertTrue(byGenre.isNotEmpty())

        val found = api.search("avatar")
        println("LIVE MovieBox search: ${found.size} ${found.take(3).map { it.title }}")
        assertTrue(found.isNotEmpty())
        val movie = found.firstOrNull { !it.series } ?: found.first()
        val details = api.details(movie.id)
        println("LIVE MovieBox detail: ${details.film.title} ${details.film.year} cast=${details.film.cast.size} about=${details.film.about.take(60)}")
        assertTrue(details.film.title.isNotBlank())
        assertTrue(details.film.about.isNotBlank())

        val related = api.related(movie)
        println("LIVE MovieBox related: ${related.size} ${related.take(3).map { it.title }}")
        assertTrue(related.isNotEmpty())
        assertTrue(related.none { it.id == movie.id })

        val adult = api.search("18+")
        println("LIVE MovieBox adult hidden: ${adult.size} ${adult.take(3).map { it.title to it.genres }}")
        assertTrue(adult.none { f -> f.genres.any { it.lowercase() in setOf("adult", "erotis", "panas", "xxx") } })

        val play = api.stream(movie.id, null)
        println("LIVE MovieBox stream: videos=${play.videos.size} subs=${play.subtitles.size} langs=${play.subtitles.map { it.language }} heights=${play.videos.map { it.height }}")
        assertTrue(play.videos.isNotEmpty())
        assertTrue(play.headers["User-Agent"]?.isNotBlank() == true)
        assertTrue(play.subtitles.any { it.language == "id" })

        val series = found.firstOrNull { it.series }
        if (series != null) {
            val all = api.details(series.id)
            val episode = all.seasons.firstOrNull()?.episodes?.firstOrNull()
            println("LIVE MovieBox series: ${all.film.title} seasons=${all.seasons.size} firstEpisode=${episode?.id}")
            assertTrue(all.seasons.isNotEmpty())
            if (episode != null) {
                val ep = api.stream(series.id, episode.id)
                println("LIVE MovieBox episode stream: videos=${ep.videos.size} heights=${ep.videos.map { it.height }}")
                assertTrue(ep.videos.isNotEmpty())
            }
        }
    }
}
