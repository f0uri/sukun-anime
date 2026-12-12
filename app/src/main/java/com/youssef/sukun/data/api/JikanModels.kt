package com.youssef.sukun.data.api

import kotlinx.serialization.Serializable

@Serializable
data class JikanResponse<T>(
    val data: T,
    val pagination: JikanPagination?
)

@Serializable
data class JikanPagination(
    val last_visible_page: Int,
    val has_next_page: Boolean
)

@Serializable
data class JikanAnime(
    val mal_id: Int,
    val title: String,
    val title_english: String?,
    val title_japanese: String?,
    val images: JikanImages,
    val synopsis: String?,
    val season: String?,
    val year: Int?,
    val type: String?,
    val status: String?,
    val episodes: Int?,
    val duration: Int?,
    val aired: JikanAired?,
    val score: Float?,
    val popularity: Int?,
    val genres: List<JikanGenre>,
    val studios: List<JikanStudio>,
    val source: String?
)

@Serializable
data class JikanImages(
    val jpg: JikanImageUrls,
    val webp: JikanImageUrls
)

@Serializable
data class JikanImageUrls(
    val image_url: String?,
    val small_image_url: String?,
    val large_image_url: String?
)

@Serializable
data class JikanAired(
    val from: String?,
    val to: String?
)

@Serializable
data class JikanGenre(
    val mal_id: Int,
    val name: String
)

@Serializable
data class JikanStudio(
    val mal_id: Int,
    val name: String
)

@Serializable
data class JikanScheduleResponse(
    val data: Map<String, List<JikanScheduleItem>>
)

@Serializable
data class JikanScheduleItem(
    val mal_id: Int,
    val title: String,
    val images: JikanImages,
    val broadcast: JikanBroadcast?
)

@Serializable
data class JikanBroadcast(
    val day: String?,
    val time: String?,
    val timezone: String?,
    val string: String?
)

@Serializable
data class JikanEpisodesResponse(
    val data: List<JikanEpisode>
)

@Serializable
data class JikanEpisode(
    val mal_id: Int,
    val title: String?,
    val episode: Int?,
    val aired: String?,
    val filler: Boolean?,
    val recap: Boolean?,
    val forum_url: String?
)
