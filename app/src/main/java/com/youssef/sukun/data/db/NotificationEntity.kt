package com.youssef.sukun.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "notifications", indices = [androidx.room.Index("animeId"), androidx.room.Index("timestamp")])
@Serializable
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val animeId: Int,
    val episodeNumber: Int,
    val title: String,
    val message: String,
    val type: NotificationType = NotificationType.EPISODE_RELEASED,
    val isRead: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

enum class NotificationType {
    EPISODE_RELEASED,
    EPISODE_EXPECTED,
    EPISODE_CONFIRMED
}
