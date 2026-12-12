package com.youssef.sukun.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "anime")
@Serializable
data class AnimeEntity(
    @PrimaryKey val id: Int,
    val titleRomaji: String,
    val titleEnglish: String?,
    val titleNative: String,
    val coverImageUrl: String?,
    val bannerImageUrl: String?,
    val description: String?,
    val season: String?,
    val seasonYear: Int?,
    val format: String?,
    val status: String?,
    val episodes: Int?,
    val duration: Int?,
    val startDate: String?,
    val endDate: String?,
    val nextAiringEpisode: Int?,
    val nextAiringAt: Long?,
    val averageScore: Float?,
    val popularity: Int?,
    val genres: String,
    val studios: String,
    val source: String,
    val updatedAt: Long = System.currentTimeMillis()
)
