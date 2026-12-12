package com.youssef.sukun.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youssef.sukun.notification.notificationOffsetLabel
import com.youssef.sukun.ui.common.GroupedAnimeRow
import com.youssef.sukun.ui.common.ScreenHeader
import com.youssef.sukun.ui.common.SectionTitle
import com.youssef.sukun.ui.common.timeUntilText
import com.youssef.sukun.ui.components.IosRow
import com.youssef.sukun.ui.components.IosSwitch
import com.youssef.sukun.ui.theme.naghmaColors
import androidx.compose.ui.res.stringResource
import com.youssef.sukun.R

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    isDarkTheme: Boolean,
    onThemeToggle: () -> Unit,
    onSettingsClick: () -> Unit,
    notificationsEnabled: Boolean,
    onNotificationsToggle: (Boolean) -> Unit,
    notificationOffsetMinutes: Int,
    onNotificationOffsetChange: (Int) -> Unit,
    onTestNotification: () -> Unit,
    onAnimeClick: (Int) -> Unit
) {
    val followedAnime by viewModel.followedAnime.collectAsState()

    val colors = naghmaColors()
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 30.dp, bottom = 140.dp)
    ) {
        item {
            ScreenHeader(
                title = stringResource(R.string.tab_following),
                isDarkTheme = isDarkTheme,
                onThemeToggle = onThemeToggle,
                onSettingsClick = onSettingsClick
            )
        }

        // Notification settings group (reference SettingsScreen: grouped
        // card with IosRow rows + iOS switches)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                IosRow(
                    label = stringResource(R.string.notif_new_episodes),
                    subLabel = stringResource(R.string.notif_new_episodes_sub),
                    trailing = {
                        IosSwitch(
                            checked = notificationsEnabled,
                            onCheckedChange = onNotificationsToggle
                        )
                    }
                )
                // Notification timing: tap cycles عند البث / قبل 10 دقائق / قبل 30 دقيقة
                IosRow(
                    label = stringResource(R.string.notif_offset),
                    value = notificationOffsetLabel(notificationOffsetMinutes),
                    showDivider = true,
                    onClick = {
                        onNotificationOffsetChange(
                            when (notificationOffsetMinutes) {
                                0 -> 10
                                10 -> 30
                                else -> 0
                            }
                        )
                    }
                )
                IosRow(
                    label = stringResource(R.string.send_test_notification),
                    showDivider = true,
                    onClick = { onTestNotification() }
                )
            }
        }

        item {
            // Section header inside the screen's 20dp gutter, the way the
            // reference stacks IosSectionHeader inside its h20 column.
            Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                SectionTitle(stringResource(R.string.following_title))
            }
        }

        if (followedAnime.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.no_following),
                    color = colors.mute,
                    fontSize = 17.sp,
                    lineHeight = 30.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 56.dp, horizontal = 20.dp)
                )
            }
        } else {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    followedAnime.forEach { anime ->
                        val ep = anime.nextAiringEpisode
                        val at = anime.nextAiringAt
                        GroupedAnimeRow(
                            anime = anime,
                            subtitle1 = if (ep != null && at != null) {
                                context.getString(R.string.episode_and_time, ep, timeUntilText(context, at))
                            } else {
                                context.getString(R.string.no_next_episode)
                            },
                            subtitle2 = null,
                            followed = true,
                            onToggleFollow = { viewModel.toggleFollow(anime) },
                            onClick = { onAnimeClick(anime.id) }
                        )
                    }
                }
            }
        }
    }
}
