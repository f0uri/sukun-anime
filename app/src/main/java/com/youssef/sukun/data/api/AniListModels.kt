package com.youssef.sukun.data.api

import com.youssef.sukun.data.db.AnimeEntity
import kotlinx.serialization.Serializable

@Serializable
data class AniListResponse<T>(
    val data: T? = null,
    val errors: List<AniListError>? = null
)

@Serializable
data class AniListError(
    val message: String,
    val status: Int? = null
)

/**
 * AniList Media — every field the API may return as null (or omit) is
 * nullable with a safe default, so one null never fails the whole page.
 * Checked against the AniList schema: title/coverImage/genres/studios/
 * source/updatedAt are all nullable in GraphQL.
 */
@Serializable
data class AniListMedia(
    val id: Int,
    val title: AniListTitle? = null,
    val coverImage: AniListImage? = null,
    val bannerImage: String? = null,
    val description: String? = null,
    val season: String? = null,
    val seasonYear: Int? = null,
    val format: String? = null,
    val status: String? = null,
    val episodes: Int? = null,
    val duration: Int? = null,
    val startDate: AniListDate? = null,
    val endDate: AniListDate? = null,
    val nextAiringEpisode: AniListNextAiring? = null,
    val averageScore: Float? = null,
    val popularity: Int? = null,
    val genres: List<String>? = null,
    val studios: AniListStudios? = null,
    val source: String? = null,
    val updatedAt: Long? = null,
    val isAdult: Boolean = false,
    /** What AniList itself says this entry is next to, and how. */
    val relations: AniListRelations? = null
)

@Serializable
data class AniListRelations(
    val edges: List<AniListRelationEdge>? = null
)

/**
 * One relation, with just enough of the other entry to place it: its id, its format and
 * its year. The relation type is what says whether it is the next part of the same run
 * (PREQUEL, SEQUEL) or a side story that is its own thing (SIDE_STORY, ALTERNATIVE).
 */
@Serializable
data class AniListRelationEdge(
    val relationType: String? = null,
    val node: AniListMedia? = null
)

@Serializable
data class AniListTitle(
    val romaji: String? = null,
    val english: String? = null,
    val native: String? = null
)

@Serializable
data class AniListImage(
    val large: String? = null,
    val medium: String? = null
)

@Serializable
data class AniListDate(
    val year: Int? = null,
    val month: Int? = null,
    val day: Int? = null
)

@Serializable
data class AniListNextAiring(
    val episode: Int? = null,
    val airingAt: Long? = null,
    val timeUntilAiring: Long? = null
)

@Serializable
data class AniListStudios(
    val nodes: List<AniListStudio?>? = null
)

@Serializable
data class AniListStudio(
    val name: String? = null
)

@Serializable
data class AniListPageInfo(
    val hasNextPage: Boolean = false,
    val lastPage: Int = 1
)

@Serializable
data class AniListMediaConnection(
    val pageInfo: AniListPageInfo = AniListPageInfo(),
    val nodes: List<AniListMedia?>? = null
)

@Serializable
data class AniListData(
    val Page: AniListPage? = null
)

@Serializable
data class AniListPage(
    val pageInfo: AniListPageInfo = AniListPageInfo(),
    val media: List<AniListMedia?>? = null
)

@Serializable
data class AniListMediaData(
    val Media: AniListMedia? = null
)

@Serializable
data class AniListAiringScheduleData(
    val Media: AniListMediaWithSchedule? = null
)

@Serializable
data class AniListMediaWithSchedule(
    val id: Int,
    val airingSchedule: AniListAiringScheduleConnection? = null
)

@Serializable
data class AniListAiringScheduleConnection(
    val nodes: List<AniListAiringScheduleNode?>? = null,
    val pageInfo: AniListPageInfo? = null
)

@Serializable
data class AniListAiringScheduleNode(
    val episode: Int? = null,
    val airingAt: Long? = null,
    val timeUntilAiring: Long? = null
)

@Serializable
data class AniListSchedulePageInfo(
    val hasNextPage: Boolean = false
)

@Serializable
data class AniListAiringScheduleItem(
    val airingAt: Long? = null,
    val episode: Int? = null,
    val media: AniListMedia? = null
)

@Serializable
data class AniListSchedulePage(
    val pageInfo: AniListSchedulePageInfo? = null,
    val airingSchedules: List<AniListAiringScheduleItem?>? = null
)

@Serializable
data class AniListDayScheduleData(
    val Page: AniListSchedulePage? = null
)

/** One airing entry of a day schedule, with its media already converted to an entity. */
data class AiringScheduleItem(
    val airingAtSec: Long,
    val episode: Int,
    val anime: AnimeEntity
)

/** One page of a day schedule. */
data class DayScheduleResult(
    val items: List<AiringScheduleItem>,
    val hasNextPage: Boolean
)

@Serializable
data class AniListStudioMediaData(
    val Studio: AniListStudioMedia? = null
)

@Serializable
data class AniListStudioMedia(
    val media: AniListMediaConnection? = null
)

// ===== Rich details (Media.trailer / characters / relations / recommendations) =====

@Serializable
data class AniListTrailer(
    val id: String? = null,
    val site: String? = null,
    val thumbnail: String? = null
)

@Serializable
data class AniListCharacterName(
    val full: String? = null
)

@Serializable
data class AniListCharacterImage(
    val large: String? = null
)

@Serializable
data class AniListVoiceActor(
    val name: AniListCharacterName = AniListCharacterName(),
    val languageV2: String? = null
)

@Serializable
data class AniListCharacter(
    val name: AniListCharacterName = AniListCharacterName(),
    val image: AniListCharacterImage? = null
)

/** Voice actors live on the CharacterEdge, not on the Character node. */
@Serializable
data class AniListCharacterEdge(
    val node: AniListCharacter? = null,
    val voiceActors: List<AniListVoiceActor?>? = null
)

@Serializable
data class AniListCharacterConnection(
    val edges: List<AniListCharacterEdge?>? = null
)

@Serializable
data class AniListRelationNode(
    val id: Int,
    val title: AniListTitle? = null,
    val coverImage: AniListImage? = null
)

@Serializable
data class AniListRelationEdge(
    val relationType: String? = null,
    val node: AniListRelationNode? = null
)

@Serializable
data class AniListRelationConnection(
    val edges: List<AniListRelationEdge?>? = null
)

@Serializable
data class AniListRecommendationNode(
    val mediaRecommendation: AniListRelationNode? = null
)

@Serializable
data class AniListRecommendationConnection(
    val nodes: List<AniListRecommendationNode?>? = null
)

@Serializable
data class AniListMediaDetails(
    val trailer: AniListTrailer? = null,
    val characters: AniListCharacterConnection? = null,
    val relations: AniListRelationConnection? = null,
    val recommendations: AniListRecommendationConnection? = null
)

@Serializable
data class AniListMediaDetailsData(
    val Media: AniListMediaDetails? = null
)

/** UI-ready rich details for one anime. */
data class CharacterInfo(
    val name: String,
    val imageUrl: String?,
    val voiceActor: String?
)

data class RelatedAnime(
    val id: Int,
    val relationType: String,
    val title: String,
    val coverUrl: String?
)

data class SimilarAnime(
    val id: Int,
    val title: String,
    val coverUrl: String?
)

data class MediaRichDetails(
    val trailerId: String?,
    val trailerSite: String?,
    val trailerThumbnail: String?,
    val characters: List<CharacterInfo>,
    val relations: List<RelatedAnime>,
    val similar: List<SimilarAnime>
)
