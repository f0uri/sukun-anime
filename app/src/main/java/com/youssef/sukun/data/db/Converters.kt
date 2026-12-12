package com.youssef.sukun.data.db

import androidx.room.TypeConverter
import com.youssef.sukun.data.db.WatchStatus
import com.youssef.sukun.data.db.NotificationType

class Converters {
    @TypeConverter
    fun fromWatchStatus(status: WatchStatus?): String? {
        return status?.name
    }

    @TypeConverter
    fun toWatchStatus(name: String?): WatchStatus? {
        return name?.let { WatchStatus.valueOf(it) }
    }

    @TypeConverter
    fun fromNotificationType(type: NotificationType?): String? {
        return type?.name
    }

    @TypeConverter
    fun toNotificationType(name: String?): NotificationType? {
        return name?.let { NotificationType.valueOf(it) }
    }
}
