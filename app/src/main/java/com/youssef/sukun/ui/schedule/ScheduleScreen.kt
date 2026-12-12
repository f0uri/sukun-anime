package com.youssef.sukun.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youssef.sukun.ui.common.GroupedAnimeRow
import com.youssef.sukun.ui.common.ScreenHeader
import com.youssef.sukun.ui.common.displayTitle
import com.youssef.sukun.ui.common.formatTimeHHmm
import com.youssef.sukun.ui.common.timeUntilText
import com.youssef.sukun.ui.components.IosChip
import com.youssef.sukun.ui.components.IosIconButton
import com.youssef.sukun.ui.theme.naghmaColors
import com.youssef.sukun.ui.theme.tapClickable
import com.youssef.sukun.util.CalendarHelper
import java.time.ZoneId
import androidx.compose.ui.res.stringResource
import com.youssef.sukun.R

@Composable
fun ScheduleScreen(
    viewModel: ScheduleViewModel,
    isDarkTheme: Boolean,
    onThemeToggle: () -> Unit,
    onSettingsClick: () -> Unit,
    onAnimeClick: (Int) -> Unit
) {
    val days by viewModel.days.collectAsState()
    val selectedDayIndex by viewModel.selectedDayIndex.collectAsState()
    val episodesByDay by viewModel.episodesByDay.collectAsState()
    val hasMoreByDay by viewModel.hasMoreByDay.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()
    val followedIds by viewModel.followedIds.collectAsState()
    val timezone by viewModel.timezone.collectAsState()

    val colors = naghmaColors()
    val zone = ZoneId.of(timezone)
    val episodes = episodesByDay[selectedDayIndex].orEmpty()
    val hasMore = hasMoreByDay[selectedDayIndex] == true
    val nowMs = System.currentTimeMillis()
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 30.dp)
    ) {
        ScreenHeader(
            title = stringResource(R.string.tab_schedule),
            isDarkTheme = isDarkTheme,
            onThemeToggle = onThemeToggle,
            onSettingsClick = onSettingsClick
        )

        // Day strip: 7 days from today, first one labelled «اليوم» —
        // pill chips (reference IosChip shape), selected in red. The
        // strip sits on a rounded pill bar (like the bottom tab bar)
        // so scrolled episodes visibly disappear behind it instead of
        // colliding with floating circles on the plain background.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 4.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(colors.card)
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            days.forEachIndexed { index, date ->
                val isSelected = index == selectedDayIndex
                Column(
                    modifier = Modifier
                        .width(58.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) colors.acc
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                        )
                        .tapClickable { viewModel.selectDay(index) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (index == 0) stringResource(R.string.today) else viewModel.getDayShortName(date),
                        fontSize = 12.sp,
                        color = if (isSelected) Color.White else colors.mute
                    )
                    Text(
                        text = date.dayOfMonth.toString(),
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) Color.White else colors.ink
                    )
                }
            }
        }
        }

        when {
            isLoading && episodes.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = colors.acc, modifier = Modifier.size(32.dp))
                    Text(
                        text = stringResource(R.string.loading_dots),
                        color = colors.mute,
                        fontSize = 17.sp,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            }
            error != null && episodes.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = stringResource(R.string.connection_error),
                        color = colors.mute,
                        fontSize = 17.sp,
                        textAlign = TextAlign.Center
                    )
                    Box(modifier = Modifier.padding(top = 12.dp)) {
                        IosChip(
                            text = stringResource(R.string.retry),
                            selected = false,
                            onClick = { viewModel.refresh() }
                        )
                    }
                }
            }
            episodes.isEmpty() -> {
                Text(
                    text = stringResource(R.string.no_episodes_on_day),
                    color = colors.mute,
                    fontSize = 17.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 56.dp, horizontal = 20.dp)
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    // Bottom padding inside the list (like Home/Library):
                    // episodes scroll right down behind the floating tab
                    // bar instead of being cut by a dead black zone above it.
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 140.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(episodes, key = { "${it.anime.id}-${it.episode}" }) { item ->
                        val airingAtMs = item.airingAtSec * 1000L
                        val aired = airingAtMs < nowMs
                        GroupedAnimeRow(
                            anime = item.anime,
                            subtitle1 = stringResource(
                                R.string.episode_badge,
                                item.episode,
                                if (aired) stringResource(R.string.aired) else timeUntilText(airingAtMs)
                            ),
                            subtitle2 = null,
                            followed = followedIds.contains(item.anime.id),
                            dimmed = aired,
                            leading = {
                                Text(
                                    text = formatTimeHHmm(airingAtMs, zone),
                                    color = colors.mute,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.widthIn(min = 44.dp)
                                )
                            },
                            extraAction = {
                                IosIconButton(onClick = {
                                    CalendarHelper.addEpisodeToCalendar(
                                        context,
                                        displayTitle(item.anime),
                                        item.episode,
                                        airingAtMs,
                                        item.anime.duration
                                    )
                                }) {
                                    Icon(
                                        imageVector = Icons.Filled.CalendarToday,
                                        contentDescription = stringResource(R.string.add_to_calendar),
                                        tint = colors.acc,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            },
                            onToggleFollow = { viewModel.toggleFollow(item.anime) },
                            onClick = { onAnimeClick(item.anime.id) }
                        )
                    }
                    if (hasMore) {
                        item {
                            // Unlimited schedule: reaching the end loads
                            // the next page automatically; the chip stays
                            // as a manual retry if a load fails.
                            LaunchedEffect(episodes.size) {
                                viewModel.loadDay(selectedDayIndex, loadMore = true)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                IosChip(
                                    text = stringResource(R.string.show_more),
                                    selected = false,
                                    onClick = { viewModel.loadDay(selectedDayIndex, loadMore = true) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
