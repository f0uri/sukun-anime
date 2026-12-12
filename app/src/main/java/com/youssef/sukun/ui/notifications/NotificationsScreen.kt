package com.youssef.sukun.ui.notifications
import com.youssef.sukun.ui.theme.tapClickable
import com.youssef.sukun.data.db.NotificationType

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.youssef.sukun.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youssef.sukun.data.db.NotificationEntity
import com.youssef.sukun.ui.theme.NaghmaCard
import com.youssef.sukun.ui.theme.NaghmaEmptyState
import com.youssef.sukun.ui.theme.NaghmaLoading
import com.youssef.sukun.ui.theme.naghmaColors

@Composable
fun NotificationsScreen(
    viewModel: NotificationsViewModel,
    onAnimeClick: (Int) -> Unit
) {
    val notifications by viewModel.notifications.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val unreadCount by viewModel.unreadCount.collectAsState()
    
    val colors = naghmaColors()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .padding(bottom = 100.dp)
    ) {
        // Title - 34sp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 34.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.notifications),
                    style = MaterialTheme.typography.displayLarge,
                    color = colors.ink,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 34.sp
                )
                
                if (unreadCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.acc
                    ) {
                        Text(
                            text = unreadCount.toString(),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = androidx.compose.ui.graphics.Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            
            if (unreadCount > 0) {
                IconButton(onClick = { viewModel.markAllAsRead() }) {
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.Filled.Check,
                        contentDescription = stringResource(R.string.mark_all_read),
                        tint = colors.acc
                    )
                }
            }
        }

        if (isLoading) {
            NaghmaLoading(message = stringResource(R.string.loading_notifications))
        } else if (notifications.isEmpty()) {
            NaghmaEmptyState(
                modifier = Modifier.weight(1f),
                message = stringResource(R.string.no_notifications_empty)
            )
        } else {
            NaghmaCard(
                modifier = Modifier.weight(1f)
            ) {
                LazyColumn {
                    items(notifications) { notification ->
                        NotificationItem(
                            notification = notification,
                            onClick = {
                                viewModel.markAsRead(notification.id)
                                onAnimeClick(notification.animeId)
                            },
                            onDelete = { viewModel.deleteNotification(notification.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationItem(
    notification: NotificationEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = naghmaColors()
    
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .tapClickable { onClick() }
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Icon
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        if (!notification.isRead) colors.acc else colors.fill,
                        RoundedCornerShape(50.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Filled.Notifications,
                    contentDescription = null,
                    tint = if (!notification.isRead) androidx.compose.ui.graphics.Color.White else colors.mute,
                    modifier = Modifier.size(24.dp)
                )
            }
            
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Title row with type badge
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = notification.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.ink,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    
                    // Type badge
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = when (notification.type) {
                            NotificationType.EPISODE_RELEASED -> colors.on
                            NotificationType.EPISODE_CONFIRMED -> androidx.compose.ui.graphics.Color(0xFF007AFF)
                            NotificationType.EPISODE_EXPECTED -> androidx.compose.ui.graphics.Color(0xFFFF9500)
                        }
                    ) {
                        Text(
                            text = when (notification.type) {
                                NotificationType.EPISODE_RELEASED -> stringResource(R.string.badge_released)
                                NotificationType.EPISODE_CONFIRMED -> stringResource(R.string.badge_confirmed)
                                NotificationType.EPISODE_EXPECTED -> stringResource(R.string.badge_expected)
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = androidx.compose.ui.graphics.Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                
                Text(
                    text = notification.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.mute,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = formatRelativeTime(notification.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.mute,
                        fontSize = 12.sp
                    )
                    
                    Text(
                        text = stringResource(R.string.episode_label, notification.episodeNumber),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.acc,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp
                    )
                }
            }
            
            // Unread indicator
            if (!notification.isRead) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(colors.acc, RoundedCornerShape(5.dp))
                        .padding(top = 4.dp)
                )
            }
            
            // Delete button
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.delete),
                    tint = colors.mute,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        
        // Separator
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .padding(horizontal = 16.dp)
                .background(colors.sep)
        )
    }
}

/** Relative time ("منذ 5 د" / "5 minutes ago"), or a date for older items. */
@Composable
private fun formatRelativeTime(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp

    return when {
        diff < 60 * 1000 -> stringResource(R.string.time_now)
        diff < 60 * 60 * 1000 -> stringResource(R.string.time_ago_minutes, diff / (60 * 1000))
        diff < 24 * 60 * 60 * 1000 -> stringResource(R.string.time_ago_hours, diff / (60 * 60 * 1000))
        diff < 7 * 24 * 60 * 60 * 1000 -> stringResource(R.string.time_ago_days, diff / (24 * 60 * 60 * 1000))
        else -> {
            val date = java.util.Date(timestamp)
            val format = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.getDefault())
            format.format(date)
        }
    }
}
