package com.youssef.sukun.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(
    tableName = "episodes",
    foreignKeys = [ForeignKey(entity = AnimeEntity::class, parentColumns = ["id"], childColumns = ["animeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("animeId"), Index("airDate")]
)
@Serializable
data class EpisodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val animeId: Int,
    val episodeNumber: Int,
    val title: String?,
    val airDate: Long?,
    val isAired: Boolean = false,
    val isConfirmed: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)
