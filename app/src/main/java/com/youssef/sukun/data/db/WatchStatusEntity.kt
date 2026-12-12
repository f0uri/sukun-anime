package com.youssef.sukun.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(
    tableName = "watch_status",
    foreignKeys = [ForeignKey(entity = AnimeEntity::class, parentColumns = ["id"], childColumns = ["animeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("animeId", unique = true)]
)
@Serializable
data class WatchStatusEntity(
    @PrimaryKey val animeId: Int,
    val status: WatchStatus = WatchStatus.PLAN_TO_WATCH,
    val currentEpisode: Int = 0,
    val currentSeason: Int = 1,
    val isFavorite: Boolean = false,
    val addedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

enum class WatchStatus(val displayName: String) {
    WATCHING("أشاهد الآن"),
    COMPLETED("مكتمل"),
    ON_HOLD("متوقف مؤقتاً"),
    PLAN_TO_WATCH("أخطط للمشاهدة")
}
