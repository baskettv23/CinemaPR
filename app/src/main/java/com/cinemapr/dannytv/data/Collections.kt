package com.cinemapr.dannytv.data

import com.cinemapr.dannytv.core.Prefs
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

data class CollectionCard(val id: Int, val name: String, val poster: String?, val backdrop: String?)

data class CollectionInfo(
    val id: Int,
    val name: String,
    val overview: String,
    val poster: String?,
    val backdrop: String?,
    val parts: List<Meta>
)

/**
 * Más de 150 sagas y colecciones de cine. Se buscan por nombre en TMDB
 * (así el ID siempre es el correcto) y se guardan para no volver a buscarlas.
 */
object CollectionsCatalog {
    val categories: List<Pair<String, List<String>>> = listOf(
        "🦸 Superhéroes" to listOf(
            "The Avengers Collection", "Iron Man Collection", "Captain America Collection", "Thor Collection",
            "Guardians of the Galaxy Collection", "Spider-Man (Avengers) Collection", "Spider-Man Collection",
            "The Amazing Spider-Man Collection", "Spider-Man: Spider-Verse Collection", "X-Men Collection",
            "Wolverine Collection", "Deadpool Collection", "Ant-Man Collection", "Black Panther Collection",
            "Doctor Strange Collection", "The Dark Knight Collection", "Batman Collection", "Superman Collection",
            "Venom Collection", "Hellboy Collection", "Kick-Ass Collection", "Blade Collection",
            "Aquaman Collection", "Shazam! Collection", "Wonder Woman Collection", "Fantastic Four Collection"
        ),
        "💥 Acción" to listOf(
            "The Fast and the Furious Collection", "Mission: Impossible Collection", "James Bond Collection",
            "John Wick Collection", "The Bourne Collection", "Die Hard Collection", "Lethal Weapon Collection",
            "Rambo Collection", "The Expendables Collection", "Taken Collection", "The Equalizer Collection",
            "Bad Boys Collection", "Rush Hour Collection", "The Transporter Collection", "Kill Bill Collection",
            "Mad Max Collection", "The Matrix Collection", "Terminator Collection", "Olympus Has Fallen Collection",
            "Jack Reacher Collection", "Top Gun Collection", "Kingsman Collection", "Extraction Collection",
            "Sicario Collection", "The Raid Collection", "Ip Man Collection", "Police Story Collection", "Ong-Bak Collection"
        ),
        "🗺️ Aventura" to listOf(
            "Indiana Jones Collection", "Pirates of the Caribbean Collection", "National Treasure Collection",
            "Jumanji Collection", "The Mummy Collection", "Sherlock Holmes Collection", "Ocean's Collection",
            "Now You See Me Collection", "The Hunger Games Collection", "Divergent Collection", "The Maze Runner Collection",
            "Night at the Museum Collection", "Tomb Raider Collection", "The Scorpion King Collection"
        ),
        "🚀 Ciencia ficción y fantasía" to listOf(
            "Star Wars Collection", "Star Trek: Kelvin Timeline Collection", "Alien Collection", "Predator Collection",
            "Jurassic Park Collection", "Back to the Future Collection", "Harry Potter Collection", "Fantastic Beasts Collection",
            "The Lord of the Rings Collection", "The Hobbit Collection", "The Chronicles of Narnia Collection",
            "Planet of the Apes (Reboot) Collection", "Avatar Collection", "Dune Collection", "Transformers Collection",
            "Men in Black Collection", "Independence Day Collection", "Pacific Rim Collection", "MonsterVerse Collection",
            "Tron Collection", "The Twilight Collection", "Ghostbusters Collection", "Blade Runner Collection",
            "The Chronicles of Riddick Collection", "Underworld Collection", "Resident Evil Collection"
        ),
        "🧸 Animación y familia" to listOf(
            "Toy Story Collection", "Shrek Collection", "Ice Age Collection", "Despicable Me Collection",
            "Minions Collection", "Cars Collection", "Finding Nemo Collection", "The Incredibles Collection",
            "Kung Fu Panda Collection", "Madagascar Collection", "How to Train Your Dragon Collection", "Frozen Collection",
            "Monsters, Inc. Collection", "Hotel Transylvania Collection", "The Lion King Collection", "Inside Out Collection",
            "Moana Collection", "Zootopia Collection", "Puss in Boots Collection", "The Secret Life of Pets Collection",
            "Sing Collection", "Rio Collection", "Cloudy with a Chance of Meatballs Collection", "Home Alone Collection",
            "Paddington Collection", "Sonic the Hedgehog Collection", "The Smurfs Collection", "Stuart Little Collection",
            "Wreck-It Ralph Collection", "The Lego Movie Collection", "Spy Kids Collection", "Teenage Mutant Ninja Turtles Collection"
        ),
        "👻 Terror" to listOf(
            "The Conjuring Collection", "Annabelle Collection", "Insidious Collection", "Saw Collection", "Scream Collection",
            "Halloween Collection", "A Nightmare on Elm Street Collection", "Friday the 13th Collection",
            "The Texas Chainsaw Massacre Collection", "Child's Play Collection", "Final Destination Collection",
            "Paranormal Activity Collection", "The Purge Collection", "It Collection", "A Quiet Place Collection",
            "Evil Dead Collection", "Sinister Collection", "The Exorcist Collection", "Hellraiser Collection",
            "Terrifier Collection", "Smile Collection", "28 Days/Weeks Later Collection", "Don't Breathe Collection",
            "Jaws Collection", "Alien vs. Predator Collection"
        ),
        "😂 Comedia" to listOf(
            "Meet the Parents Collection", "The Hangover Collection", "American Pie Collection", "Austin Powers Collection",
            "Scary Movie Collection", "Ace Ventura Collection", "21 Jump Street Collection", "Ted Collection",
            "Zombieland Collection", "Anchorman Collection", "Dumb and Dumber Collection", "Pitch Perfect Collection",
            "Grown Ups Collection", "Daddy's Home Collection", "Jackass Collection", "Police Academy Collection",
            "Legally Blonde Collection", "Bridget Jones Collection", "Mamma Mia! Collection", "Beverly Hills Cop Collection"
        ),
        "🎞️ Clásicos y drama" to listOf(
            "The Godfather Collection", "Rocky Collection", "Creed Collection", "Before... Collection",
            "Dirty Harry Collection", "The Karate Kid Collection", "Gremlins Collection", "Grease Collection",
            "Step Up Collection", "Fifty Shades Collection", "The Exorcist Collection", "Rambo Collection"
        )
    ).map { (c, l) -> c to l.distinct() }

    val total: Int get() = categories.sumOf { it.second.size }
}

/** Busca cada nombre en TMDB una sola vez y lo recuerda. */
class CollectionsRepo(private val prefs: Prefs, private val tmdb: Tmdb) {
    private val mem = ConcurrentHashMap<String, CollectionCard>()
    private val misses = ConcurrentHashMap.newKeySet<String>()

    init {
        runCatching {
            val o = JSONObject(prefs.str("col_cache", "{}"))
            o.keys().forEach { k ->
                val c = o.getJSONObject(k)
                mem[k] = CollectionCard(c.getInt("id"), c.optString("name"), c.optString("poster").ifBlank { null }, c.optString("backdrop").ifBlank { null })
            }
        }
    }

    private fun save() {
        val o = JSONObject()
        mem.forEach { (k, c) ->
            o.put(k, JSONObject().put("id", c.id).put("name", c.name).put("poster", c.poster ?: "").put("backdrop", c.backdrop ?: ""))
        }
        prefs.putStr("col_cache", o.toString())
    }

    fun cached(query: String): CollectionCard? = mem["${prefs.language}|$query"]

    suspend fun resolve(query: String): CollectionCard? {
        val key = "${prefs.language}|$query"
        mem[key]?.let { return it }
        if (key in misses) return null
        val found = runCatching { tmdb.searchCollections(query).firstOrNull() }.getOrNull()
            ?: runCatching { tmdb.searchCollections(query.removeSuffix(" Collection")).firstOrNull() }.getOrNull()
        if (found == null) { misses += key; return null }
        mem[key] = found
        return found
    }

    /** Resuelve muchas a la vez (6 en paralelo) y guarda al final. */
    suspend fun resolveAll(queries: List<String>, onEach: (String, CollectionCard) -> Unit) {
        val gate = Semaphore(6)
        coroutineScope {
            queries.map { q ->
                async { gate.withPermit { resolve(q)?.let { onEach(q, it) } } }
            }.awaitAll()
        }
        save()
    }
}
