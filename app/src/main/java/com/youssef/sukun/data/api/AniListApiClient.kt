package com.youssef.sukun.data.api

import com.youssef.sukun.data.db.AnimeEntity
import com.youssef.sukun.data.db.EpisodeEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class AniListApiClient(private val client: OkHttpClient) {
    private val BASE_URL = "https://graphql.anilist.co"
    // ignoreUnknownKeys: extra API fields are skipped.
    // coerceInputValues: a JSON null on a non-null property falls back to
    // its default instead of failing the whole parse.
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val mediaType = "application/json".toMediaType()

    private val SEARCH_QUERY = """
        query (${'$'}search: String, ${'$'}page: Int, ${'$'}perPage: Int) {
            Page(page: ${'$'}page, perPage: ${'$'}perPage) {
                pageInfo { hasNextPage, lastPage }
                media(search: ${'$'}search, type: ANIME, sort: [POPULARITY_DESC]) {
                    id
                    title { romaji, english, native }
                    coverImage { large, medium }
                    bannerImage
                    description
                    season
                    seasonYear
                    format
                    status
                    episodes
                    duration
                    startDate { year, month, day }
                    endDate { year, month, day }
                    nextAiringEpisode { episode, airingAt, timeUntilAiring }
                    averageScore
                    popularity
                    genres
                    studios { nodes { name } }
                    source
                    updatedAt
                    relations {
                        edges {
                            relationType
                            node { id title { romaji english native } format seasonYear }
                        }
                    }
                }
            }
        }
    """.trimIndent()

    private val GET_MEDIA_QUERY = """
        query (${'$'}id: Int) {
            Media(id: ${'$'}id, type: ANIME) {
                id
                title { romaji, english, native }
                coverImage { large, medium }
                bannerImage
                description
                season
                seasonYear
                format
                status
                episodes
                duration
                startDate { year, month, day }
                endDate { year, month, day }
                nextAiringEpisode { episode, airingAt, timeUntilAiring }
                averageScore
                popularity
                genres
                studios { nodes { name } }
                source
                updatedAt
            }
        }
    """.trimIndent()

    private val GET_AIRING_SCHEDULE = """
        query (${'$'}id: Int) {
            Media(id: ${'$'}id, type: ANIME) {
                id
                airingSchedule(notYetAired: true, perPage: 50) {
                    nodes { episode, airingAt, timeUntilAiring }
                    pageInfo { hasNextPage }
                }
            }
        }
    """.trimIndent()

    private val GET_TRENDING = """
        query (${'$'}page: Int, ${'$'}perPage: Int) {
            Page(page: ${'$'}page, perPage: ${'$'}perPage) {
                pageInfo { hasNextPage, lastPage }
                media(type: ANIME, sort: [TRENDING_DESC, POPULARITY_DESC]) {
                    id
                    title { romaji, english, native }
                    coverImage { large, medium }
                    bannerImage
                    description
                    season
                    seasonYear
                    format
                    status
                    episodes
                    duration
                    startDate { year, month, day }
                    endDate { year, month, day }
                    nextAiringEpisode { episode, airingAt, timeUntilAiring }
                    averageScore
                    popularity
                    genres
                    studios { nodes { name } }
                    source
                    updatedAt
                    relations {
                        edges {
                            relationType
                            node { id title { romaji english native } format seasonYear }
                        }
                    }
                }
            }
        }
    """.trimIndent()

    // Full media field list, same fields as the other queries (matches Claude HTML fragment F)
    private val MEDIA_FIELDS = """
        id
        title { romaji, english, native }
        coverImage { large, medium }
        bannerImage
        description
        season
        seasonYear
        format
        status
        episodes
        duration
        startDate { year, month, day }
        endDate { year, month, day }
        nextAiringEpisode { episode, airingAt, timeUntilAiring }
        averageScore
        popularity
        genres
        studios { nodes { name } }
        source
        updatedAt
        isAdult
    """.trimIndent()

    private val GET_AIRING_TRENDING = """
        query (${'$'}page: Int) {
            Page(page: ${'$'}page, perPage: 15) {
                pageInfo { hasNextPage, lastPage }
                media(type: ANIME, isAdult: false, status: RELEASING, sort: TRENDING_DESC) {
                    $MEDIA_FIELDS
                }
            }
        }
    """.trimIndent()

    private val GET_UPCOMING = """
        query (${'$'}page: Int) {
            Page(page: ${'$'}page, perPage: 15) {
                pageInfo { hasNextPage, lastPage }
                media(type: ANIME, isAdult: false, status: NOT_YET_RELEASED, sort: POPULARITY_DESC) {
                    $MEDIA_FIELDS
                }
            }
        }
    """.trimIndent()

    private val GET_TOP_SCORED = """
        query (${'$'}page: Int) {
            Page(page: ${'$'}page, perPage: 15) {
                pageInfo { hasNextPage, lastPage }
                media(type: ANIME, isAdult: false, status: RELEASING, sort: SCORE_DESC) {
                    $MEDIA_FIELDS
                }
            }
        }
    """.trimIndent()

    private val GET_OLD_ANIME = """
        query (${'$'}page: Int) {
            Page(page: ${'$'}page, perPage: 15) {
                pageInfo { hasNextPage, lastPage }
                media(type: ANIME, isAdult: false, status: FINISHED, sort: POPULARITY_DESC) {
                    $MEDIA_FIELDS
                }
            }
        }
    """.trimIndent()

    private val SEARCH_NETWORK_QUERY = """
        query (${'$'}search: String) {
            Page(perPage: 25) {
                pageInfo { hasNextPage, lastPage }
                media(type: ANIME, isAdult: false, search: ${'$'}search, sort: SEARCH_MATCH) {
                    $MEDIA_FIELDS
                }
            }
        }
    """.trimIndent()

    private val GET_DAY_SCHEDULE = """
        query (${'$'}from: Int, ${'$'}to: Int, ${'$'}page: Int) {
            Page(page: ${'$'}page, perPage: 50) {
                pageInfo { hasNextPage }
                airingSchedules(airingAt_greater: ${'$'}from, airingAt_lesser: ${'$'}to, sort: TIME) {
                    airingAt
                    episode
                    media {
                        $MEDIA_FIELDS
                    }
                }
            }
        }
    """.trimIndent()

    private val GET_MEDIA_DETAILS = """
        query (${'$'}id: Int) {
            Media(id: ${'$'}id, type: ANIME) {
                trailer { id site thumbnail }
                characters(perPage: 8, sort: ROLE) {
                    edges {
                        node {
                            name { full }
                            image { large }
                        }
                        voiceActors { name { full } languageV2 }
                    }
                }
                relations {
                    edges {
                        relationType
                        node { id title { romaji english } coverImage { large } format seasonYear }
                    }
                }
                recommendations(perPage: 10, sort: RATING_DESC) {
                    nodes {
                        mediaRecommendation { id title { romaji english } coverImage { large } }
                    }
                }
            }
        }
    """.trimIndent()

    /** Advanced filter: genres + season + year (AniList Page.media). */
    suspend fun filterAnime(genres: List<String>, season: String?, seasonYear: Int?): Result<List<AnimeEntity>> =
        queryMediaList(
            GET_FILTERED,
            mapOf(
                "genres" to genres.ifEmpty { null },
                "season" to season,
                "year" to seasonYear
            )
        )

    /** Studio filter: AniList has no studio arg on Page.media, so query the Studio itself. */
    suspend fun searchByStudio(studio: String): Result<List<AnimeEntity>> {
        return try {
            val response = executeQuery(GET_BY_STUDIO, mapOf("studio" to studio))
            val data = json.decodeFromString<AniListResponse<AniListStudioMediaData>>(response)
            if (data.errors != null && data.errors!!.isNotEmpty()) {
                return Result.failure(Exception(data.errors!![0].message))
            }
            val mediaList = (data.data?.Studio?.media?.nodes ?: emptyList()).filterNotNull()
            Result.success(mediaList.filter { !it.isAdult }.map { convertToEntity(it) })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** One trending page (used by "ماذا أشاهد؟" to pick a random anime). */
    suspend fun getTrendingPage(page: Int, perPage: Int = 20): Result<List<AnimeEntity>> =
        queryMediaList(GET_TRENDING, mapOf("page" to page, "perPage" to perPage))

    /**
     * One page of the huge library: every anime, most popular first,
     * optionally limited to one season. A null season/year means "all".
     */
    suspend fun getBrowsePage(
        page: Int,
        season: String?,
        seasonYear: Int?,
        perPage: Int = 30
    ): Result<BrowsePageResult> {
        return try {
            val response = executeQuery(
                GET_BROWSE,
                mapOf(
                    "page" to page,
                    "perPage" to perPage,
                    "season" to season,
                    "year" to seasonYear
                )
            )
            val data = json.decodeFromString<AniListResponse<AniListData>>(response)
            val firstError = data.errors?.firstOrNull()
            if (firstError != null) {
                return Result.failure(Exception(firstError.message))
            }
            val mediaList = (data.data?.Page?.media ?: emptyList()).filterNotNull()
            Result.success(
                BrowsePageResult(
                    items = mediaList.filter { !it.isAdult }.map { convertToEntity(it) },
                    hasNextPage = data.data?.Page?.pageInfo?.hasNextPage ?: false
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Rich details: trailer, top characters, PREQUEL/SEQUEL relations, recommendations. */
    suspend fun getMediaDetails(id: Int): Result<MediaRichDetails> {
        return try {
            val response = executeQuery(GET_MEDIA_DETAILS, mapOf("id" to id))
            val data = json.decodeFromString<AniListResponse<AniListMediaDetailsData>>(response)
            if (data.errors != null && data.errors!!.isNotEmpty()) {
                return Result.failure(Exception(data.errors!![0].message))
            }
            val media = data.data?.Media
                ?: return Result.failure(Exception("لم يتم العثور على الأنمي"))
            val characters = (media.characters?.edges ?: emptyList())
                .filterNotNull()
                .mapNotNull { edge ->
                    val character = edge.node ?: return@mapNotNull null
                    val voiceActors = (edge.voiceActors ?: emptyList()).filterNotNull()
                    val va = voiceActors.firstOrNull { it.languageV2 == "Arabic" }
                        ?: voiceActors.firstOrNull { it.languageV2 == "Japanese" }
                        ?: voiceActors.firstOrNull()
                    CharacterInfo(
                        name = character.name.full ?: "",
                        imageUrl = character.image?.large,
                        voiceActor = va?.name?.full
                    )
                }.filter { it.name.isNotEmpty() }
            val relations = (media.relations?.edges ?: emptyList())
                .filterNotNull()
                // A parent is a part of the same run too, and it is what makes a "season 0"
                // join the row instead of standing alone.
                .filter {
                    it.relationType == "PREQUEL" ||
                        it.relationType == "SEQUEL" ||
                        it.relationType == "PARENT"
                }
                .mapNotNull { edge ->
                    val node = edge.node ?: return@mapNotNull null
                    val title = node.title
                    RelatedAnime(
                        id = node.id,
                        relationType = edge.relationType ?: "",
                        title = title?.english?.takeIf { it.isNotBlank() }
                            ?: title?.romaji
                            ?: title?.native
                            ?: "",
                        coverUrl = node.coverImage?.large,
                        format = node.format,
                        seasonYear = node.seasonYear
                    )
                }
            val similar = (media.recommendations?.nodes ?: emptyList())
                .filterNotNull()
                .mapNotNull { it.mediaRecommendation }
                .map {
                    val title = it.title
                    SimilarAnime(
                        id = it.id,
                        title = title?.english?.takeIf { t -> t.isNotBlank() }
                            ?: title?.romaji
                            ?: title?.native
                            ?: "",
                        coverUrl = it.coverImage?.large
                    )
                }
            Result.success(
                MediaRichDetails(
                    trailerId = media.trailer?.id,
                    trailerSite = media.trailer?.site,
                    trailerThumbnail = media.trailer?.thumbnail,
                    characters = characters,
                    relations = relations,
                    similar = similar
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Runs a Page.media query and returns the converted entities, or a failure. */
    private suspend fun queryMediaList(query: String, variables: Map<String, Any?>): Result<List<AnimeEntity>> {
        return try {
            val response = executeQuery(query, variables)
            val data = json.decodeFromString<AniListResponse<AniListData>>(response)
            if (data.errors != null && data.errors!!.isNotEmpty()) {
                return Result.failure(Exception(data.errors!![0].message))
            }
            val mediaList = (data.data?.Page?.media ?: emptyList()).filterNotNull()
            Result.success(mediaList.filter { !it.isAdult }.map { convertToEntity(it) })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Releasing now, most trending first (Claude home section 1). */
    suspend fun getAiringTrending(page: Int = 1): Result<List<AnimeEntity>> =
        queryMediaList(GET_AIRING_TRENDING, mapOf("page" to page))

    /** Not yet released, most popular first (Claude home section 2). */
    suspend fun getUpcoming(page: Int = 1): Result<List<AnimeEntity>> =
        queryMediaList(GET_UPCOMING, mapOf("page" to page))

    /** Releasing now, best scored first (Claude home section 3). */
    suspend fun getTopScored(page: Int = 1): Result<List<AnimeEntity>> =
        queryMediaList(GET_TOP_SCORED, mapOf("page" to page))

    /** Finished anime, most popular first (home section 4: old anime). */
    suspend fun getOldAnime(page: Int = 1): Result<List<AnimeEntity>> =
        queryMediaList(GET_OLD_ANIME, mapOf("page" to page))

    /** Network search, best match first (Claude search, 25 results). */
    suspend fun searchNetwork(query: String): Result<List<AnimeEntity>> =
        queryMediaList(SEARCH_NETWORK_QUERY, mapOf("search" to query))

    /** Huge library: one page, popularity order, optional season filter. */
    private val GET_BROWSE = """
        query (${'$'}page: Int, ${'$'}perPage: Int, ${'$'}season: MediaSeason, ${'$'}year: Int) {
            Page(page: ${'$'}page, perPage: ${'$'}perPage) {
                pageInfo { hasNextPage }
                media(type: ANIME, isAdult: false, season: ${'$'}season, seasonYear: ${'$'}year, sort: POPULARITY_DESC) {
                    $MEDIA_FIELDS
                }
            }
        }
    """.trimIndent()

    /** The browse text a test reads, so a lost field fails loudly instead of on his screen. */
    internal val browseQuery: String get() = GET_BROWSE

    private val GET_FILTERED = """
        query (${'$'}genres: [String], ${'$'}season: MediaSeason, ${'$'}year: Int) {
            Page(perPage: 25) {
                pageInfo { hasNextPage, lastPage }
                media(type: ANIME, isAdult: false, genre_in: ${'$'}genres, season: ${'$'}season, seasonYear: ${'$'}year, sort: POPULARITY_DESC) {
                    $MEDIA_FIELDS
                }
            }
        }
    """.trimIndent()

    private val GET_BY_STUDIO = """
        query (${'$'}studio: String) {
            Studio(search: ${'$'}studio) {
                media(perPage: 25, sort: POPULARITY_DESC) {
                    pageInfo { hasNextPage lastPage }
                    nodes {
                        $MEDIA_FIELDS
                    }
                }
            }
        }
    """.trimIndent()

    /** One page of the airing schedule for a day window (unix seconds, exclusive bounds). */
    suspend fun getDaySchedule(fromSec: Long, toSec: Long, page: Int): Result<DayScheduleResult> {
        return try {
            val variables = mapOf(
                "from" to fromSec.toInt(),
                "to" to toSec.toInt(),
                "page" to page
            )
            val response = executeQuery(GET_DAY_SCHEDULE, variables)
            val data = json.decodeFromString<AniListResponse<AniListDayScheduleData>>(response)
            if (data.errors != null && data.errors!!.isNotEmpty()) {
                return Result.failure(Exception(data.errors!![0].message))
            }
            val pageData = data.data?.Page
            val items = (pageData?.airingSchedules ?: emptyList())
                .filterNotNull()
                .filter { entry ->
                    entry.media != null && entry.airingAt != null && entry.episode != null &&
                        !(entry.media!!.isAdult)
                }
                .map { entry -> AiringScheduleItem(entry.airingAt!!, entry.episode!!, convertToEntity(entry.media!!)) }
            Result.success(DayScheduleResult(items, pageData?.pageInfo?.hasNextPage ?: false))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchAnime(query: String, page: Int = 1, perPage: Int = 20): Flow<Result<List<AnimeEntity>>> = flow {
        try {
            val variables = mapOf(
                "search" to query,
                "page" to page,
                "perPage" to perPage
            )
            val response = executeQuery(SEARCH_QUERY, variables)
            val data = json.decodeFromString<AniListResponse<AniListData>>(response)
            
            if (data.errors != null && data.errors!!.isNotEmpty()) {
                emit(Result.failure(Exception(data.errors!![0].message)))
                return@flow
            }

            val mediaList = (data.data?.Page?.media ?: emptyList()).filterNotNull()
            val animeList = mediaList.map { convertToEntity(it) }
            emit(Result.success(animeList))
        } catch (e: Exception) {
            emit(Result.failure(e))
        }
    }

    suspend fun getAnimeById(id: Int): Flow<Result<AnimeEntity?>> = flow {
        try {
            val variables = mapOf("id" to id)
            val response = executeQuery(GET_MEDIA_QUERY, variables)
            val data = json.decodeFromString<AniListResponse<AniListMediaData>>(response)

            if (data.errors != null && data.errors!!.isNotEmpty()) {
                emit(Result.failure(Exception(data.errors!![0].message)))
                return@flow
            }

            val media = data.data?.Media
            emit(Result.success(media?.let { convertToEntity(it) }))
        } catch (e: Exception) {
            emit(Result.failure(e))
        }
    }

    suspend fun getAiringSchedule(id: Int): Flow<Result<List<EpisodeEntity>>> = flow {
        try {
            val variables = mapOf("id" to id)
            val response = executeQuery(GET_AIRING_SCHEDULE, variables)
            val data = json.decodeFromString<AniListResponse<AniListAiringScheduleData>>(response)

            if (data.errors != null && data.errors!!.isNotEmpty()) {
                emit(Result.failure(Exception(data.errors!![0].message)))
                return@flow
            }

            val nodes = (data.data?.Media?.airingSchedule?.nodes ?: emptyList()).filterNotNull()
            val episodes = nodes.mapNotNull { node ->
                val episode = node.episode ?: return@mapNotNull null
                val airingAt = node.airingAt ?: return@mapNotNull null
                EpisodeEntity(
                    animeId = id,
                    episodeNumber = episode,
                    title = null,
                    airDate = airingAt * 1000L,
                    isAired = false,
                    isConfirmed = true
                )
            }
            emit(Result.success(episodes))
        } catch (e: Exception) {
            emit(Result.failure(e))
        }
    }

    suspend fun getTrending(page: Int = 1, perPage: Int = 20): Flow<Result<List<AnimeEntity>>> = flow {
        try {
            val variables = mapOf("page" to page, "perPage" to perPage)
            val response = executeQuery(GET_TRENDING, variables)
            val data = json.decodeFromString<AniListResponse<AniListData>>(response)

            if (data.errors != null && data.errors!!.isNotEmpty()) {
                emit(Result.failure(Exception(data.errors!![0].message)))
                return@flow
            }

            val mediaList = (data.data?.Page?.media ?: emptyList()).filterNotNull()
            val animeList = mediaList.map { convertToEntity(it) }
            emit(Result.success(animeList))
        } catch (e: Exception) {
            emit(Result.failure(e))
        }
    }

    /**
     * Runs the HTTP call + JSON decode OFF the main thread. The old code
     * called OkHttp's execute() on the dispatcher of the caller (the main
     * thread), which threw NetworkOnMainThreadException and made every
     * screen show "تعذر الاتصال بالخادم" with empty sections.
     */
    private suspend fun executeQuery(query: String, variables: Map<String, Any?>): String {
        val jsonObject = buildJsonObject {
            put("query", query)
            putJsonObject("variables") {
                variables.forEach { (key, value) ->
                    when (value) {
                        null -> put(key, JsonNull)
                        is String -> put(key, value)
                        is Int -> put(key, value)
                        is Long -> put(key, value)
                        is Boolean -> put(key, value)
                        is List<*> -> put(key, buildJsonArray {
                            value.forEach { item -> add(JsonPrimitive(item.toString())) }
                        })
                        else -> put(key, value.toString())
                    }
                }
            }
        }
        val requestBody = jsonObject.toString().toRequestBody(mediaType)

        return withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(BASE_URL)
                .post(requestBody)
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "application/json")
                .build()

            fun callOnce(): Triple<Int, String?, String> {
                val response = client.newCall(request).execute()
                val code = response.code
                val retryAfter = response.header("Retry-After")
                val body = response.use { resp ->
                    resp.body?.string() ?: throw Exception("Empty response")
                }
                return Triple(code, retryAfter, body)
            }

            var (code, retryAfter, body) = callOnce()
            // AniList rate-limits hard (429) on rapid use; one polite retry
            // after the server's own wait fixes most transient failures.
            if (code == 429 || code == 503) {
                val waitSec = (retryAfter?.toLongOrNull() ?: 2L).coerceIn(1L, 6L)
                kotlinx.coroutines.delay(waitSec * 1000L)
                val second = callOnce()
                code = second.first
                body = second.third
            }
            body
        }
    }

    private fun convertToEntity(media: AniListMedia): AnimeEntity {
        val title = media.title
        val cover = media.coverImage
        return AnimeEntity(
            id = media.id,
            titleRomaji = title?.romaji ?: title?.native ?: "",
            titleEnglish = title?.english,
            titleNative = title?.native ?: title?.romaji ?: "",
            coverImageUrl = cover?.large ?: cover?.medium,
            bannerImageUrl = media.bannerImage,
            description = media.description?.replace("<br>", "\n")?.replace("<i>", "")?.replace("</i>", "")?.replace("~!", "")?.replace("!~", ""),
            season = media.season,
            seasonYear = media.seasonYear,
            format = media.format,
            status = media.status,
            episodes = media.episodes,
            duration = media.duration,
            startDate = media.startDate?.let { dateToString(it) },
            endDate = media.endDate?.let { dateToString(it) },
            nextAiringEpisode = media.nextAiringEpisode?.episode,
            nextAiringAt = media.nextAiringEpisode?.airingAt?.let { it * 1000L },
            averageScore = media.averageScore,
            popularity = media.popularity,
            genres = media.genres?.joinToString(",") ?: "",
            studios = media.studios?.nodes
                ?.filterNotNull()
                ?.mapNotNull { it.name }
                ?.joinToString(",") ?: "",
            source = media.source ?: "",
            // AniList returns seconds; the entity contract (and the Jikan
            // path) uses milliseconds, so convert before storing.
            updatedAt = media.updatedAt?.let { it * 1000L } ?: System.currentTimeMillis()
        )
    }

    private fun dateToString(date: AniListDate): String {
        return "${date.year ?: 0}-${"%02d".format(date.month ?: 1)}-${"%02d".format(date.day ?: 1)}"
    }
}

/** One page of the huge library (defined here, not in AniListModels). */
data class BrowsePageResult(
    val items: List<AnimeEntity>,
    val hasNextPage: Boolean
)
