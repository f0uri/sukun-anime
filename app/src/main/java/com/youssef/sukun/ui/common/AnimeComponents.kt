package com.youssef.sukun.ui.common

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.youssef.sukun.R
import com.youssef.sukun.data.db.AnimeEntity
import com.youssef.sukun.ui.components.CoverArt
import com.youssef.sukun.ui.components.IosIconButton
import com.youssef.sukun.ui.components.IosSectionHeader
import com.youssef.sukun.ui.components.glassyPress
import com.youssef.sukun.ui.theme.hueGradient
import com.youssef.sukun.ui.theme.naghmaColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// ===== Labels (Claude HTML: ST / FM / ttl) =====
// The @Composable overloads resolve labels through string resources for
// UI code; the Context overloads do the same for non-composable callers
// (share card, widget). Never hardcode a user-visible label here.

/** Display title: English first, Romaji fallback (HTML ttl). */
fun displayTitle(anime: AnimeEntity): String =
    anime.titleEnglish?.takeIf { it.isNotBlank() } ?: anime.titleRomaji

@Composable
fun statusLabel(status: String?): String = when (status) {
    "RELEASING" -> stringResource(R.string.status_releasing)
    "FINISHED" -> stringResource(R.string.status_finished)
    "NOT_YET_RELEASED" -> stringResource(R.string.status_upcoming)
    "CANCELLED" -> stringResource(R.string.status_cancelled)
    "HIATUS" -> stringResource(R.string.status_hiatus)
    else -> ""
}

fun statusLabel(context: Context, status: String?): String = when (status) {
    "RELEASING" -> context.getString(R.string.status_releasing)
    "FINISHED" -> context.getString(R.string.status_finished)
    "NOT_YET_RELEASED" -> context.getString(R.string.status_upcoming)
    "CANCELLED" -> context.getString(R.string.status_cancelled)
    "HIATUS" -> context.getString(R.string.status_hiatus)
    else -> ""
}

@Composable
fun formatLabel(anime: AnimeEntity): String {
    val format = when (anime.format) {
        "TV" -> stringResource(R.string.format_tv)
        "TV_SHORT" -> stringResource(R.string.format_tv_short)
        "MOVIE" -> stringResource(R.string.format_movie)
        "OVA" -> "OVA"
        "ONA" -> "ONA"
        "SPECIAL" -> stringResource(R.string.format_special)
        "MUSIC" -> stringResource(R.string.format_music)
        else -> ""
    }
    return format + (anime.seasonYear?.let { " · $it" } ?: "")
}

fun formatLabel(context: Context, anime: AnimeEntity): String {
    val format = when (anime.format) {
        "TV" -> context.getString(R.string.format_tv)
        "TV_SHORT" -> context.getString(R.string.format_tv_short)
        "MOVIE" -> context.getString(R.string.format_movie)
        "OVA" -> "OVA"
        "ONA" -> "ONA"
        "SPECIAL" -> context.getString(R.string.format_special)
        "MUSIC" -> context.getString(R.string.format_music)
        else -> ""
    }
    return format + (anime.seasonYear?.let { " · $it" } ?: "")
}

// ===== Time (Claude HTML: left / hm / fd) =====

/**
 * "بعد 2 يوم 3 س" / "in 2d 3h" — the same branch logic for composables
 * (stringResource) and for non-composable callers (Context.getString).
 */
@Composable
fun timeUntilText(airingAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val (resId, args) = buildTimeUntil(airingAtMs, nowMs)
    return stringResource(resId, *args)
}

fun timeUntilText(context: Context, airingAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val (resId, args) = buildTimeUntil(airingAtMs, nowMs)
    return context.getString(resId, *args)
}

private fun buildTimeUntil(
    airingAtMs: Long,
    nowMs: Long
): Pair<Int, Array<out Any>> {
    val s = (airingAtMs - nowMs) / 1000
    if (s <= 0) return R.string.time_now to emptyArray()
    val d = s / 86400
    val h = (s % 86400) / 3600
    val m = (s % 3600) / 60
    return when {
        d > 0 -> if (h > 0) R.string.time_in_days_hours to arrayOf(d, h)
            else R.string.time_in_days to arrayOf(d)
        h > 0 -> if (m > 0) R.string.time_in_hours_minutes to arrayOf(h, m)
            else R.string.time_in_hours to arrayOf(h)
        else -> R.string.time_in_minutes to arrayOf(maxOf(1, m))
    }
}

/** "21:30" (HTML hm, en-GB 24h). */
fun formatTimeHHmm(airingAtMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val formatter = DateTimeFormatter.ofPattern("HH:mm", Locale("en-GB"))
    return Instant.ofEpochMilli(airingAtMs).atZone(zone).format(formatter)
}

private val arabicLatnLocale: Locale =
    Locale.Builder().setLanguage("ar").setExtension('u', "nu-latn").build()

/**
 * Full date, e.g. "الثلاثاء، 15 ديسمبر، 21:30" in Arabic (ar-u-nu-latn,
 * Latin digits) or "Tuesday, 15 December, 21:30" in English. Follows the
 * app language (Locale.getDefault, set by LocaleHelper), not a hardcoded
 * locale.
 */
fun formatFullDate(airingAtMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val useArabic = Locale.getDefault().language == "ar"
    val formatter = DateTimeFormatter.ofPattern(
        if (useArabic) "EEEE، d MMMM، HH:mm" else "EEEE, d MMMM, HH:mm",
        if (useArabic) arabicLatnLocale else Locale.ENGLISH
    )
    return Instant.ofEpochMilli(airingAtMs).atZone(zone).format(formatter)
}

/** Poster badge: "الحلقة N · بعد X" / "Episode N · in X", or the status label (HTML card). */
@Composable
fun nextEpisodeBadge(anime: AnimeEntity): String {
    val ep = anime.nextAiringEpisode
    val at = anime.nextAiringAt
    return if (ep != null && at != null) {
        stringResource(R.string.episode_badge, ep, timeUntilText(at))
    } else {
        statusLabel(anime.status).ifEmpty { formatLabel(anime) }
    }
}

// ===== Shared pieces (Naghma design reference) =====

/**
 * Screen header (reference MainScreen .top): 34sp SemiBold title + the
 * 44dp circular settings gear next to the 44dp theme toggle. Pass
 * onBackClick to show the 44dp back arrow first (Browse screen).
 */
@Composable
fun ScreenHeader(
    title: String,
    isDarkTheme: Boolean,
    onThemeToggle: () -> Unit,
    onSettingsClick: () -> Unit,
    onBackClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBackClick != null) {
            // Back button: same 44dp circle as the details sheet.
            IosIconButton(onClick = onBackClick) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Settings gear (44dp circle, fill background)
            IosIconButton(onClick = onSettingsClick) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = stringResource(R.string.settings),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            // Theme toggle (44dp circle, fill background)
            IosIconButton(onClick = onThemeToggle) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Filled.WbSunny
                            else Icons.Filled.DarkMode,
                        contentDescription = stringResource(R.string.theme_cd),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

/** Section title — the reference IosSectionHeader (13sp muted). */
@Composable
fun SectionTitle(text: String) {
    IosSectionHeader(text = text)
}

/** 40dp circle bell button, accent color, filled when followed (HTML .ib). */
@Composable
fun FollowBellButton(
    followed: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = naghmaColors()
    Box(modifier = modifier.size(40.dp), contentAlignment = Alignment.Center) {
        IosIconButton(onClick = onToggle) {
            Icon(
                imageVector = if (followed) Icons.Filled.NotificationsActive
                    else Icons.Filled.Notifications,
                contentDescription = stringResource(R.string.follow_cd),
                tint = colors.acc,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/**
 * Poster card: 136dp wide, 2:3, 14dp corners (CoverArt's corner), hue
 * gradient while the image loads, glass badge at the bottom, title below
 * (14sp medium, max 2 lines).
 */
@Composable
/**
 * Home poster card: 136dp fixed width in carousels. Pass fillWidth = true
 * to stretch it to the grid cell instead (Browse 3-column grid).
 */
fun PosterCard(
    anime: AnimeEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false
) {
    val colors = naghmaColors()
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val widthModifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(136.dp)
    Column(
        modifier = modifier
            .then(widthModifier)
            .glassyPress(RoundedCornerShape(14.dp), interaction) { onClick() }
    ) {
        Box(
            modifier = widthModifier
                .clip(RoundedCornerShape(14.dp))
                .background(hueGradient(displayTitle(anime)))
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(anime.coverImageUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = displayTitle(anime),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
            )
            // Glass badge (HTML .bg): rgba(0,0,0,.45), white 11sp, centered
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                    .background(Color(0x73000000), RoundedCornerShape(12.dp))
                    .padding(vertical = 5.dp, horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = nextEpisodeBadge(anime),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
        Text(
            text = displayTitle(anime),
            color = colors.ink,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 19.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

/**
 * One grouped-list row, styled like the reference HistoryScreen row:
 * standalone 18dp card, 56dp CoverArt, 17sp Medium title, 14sp muted
 * subtitles, actions grouped in equal 40dp targets — plus the app's
 * follow bell, calendar action and optional schedule-time column.
 */
@Composable
fun GroupedAnimeRow(
    anime: AnimeEntity,
    subtitle1: String?,
    subtitle2: String?,
    followed: Boolean,
    dimmed: Boolean = false,
    leading: @Composable (() -> Unit)? = null,
    extraAction: @Composable (() -> Unit)? = null,
    onToggleFollow: () -> Unit,
    onClick: () -> Unit
) {
    val colors = naghmaColors()
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .glassyPress(RoundedCornerShape(18.dp), interaction) { onClick() }
            .alpha(if (dimmed) 0.55f else 1f)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        leading?.invoke()
        CoverArt(
            title = displayTitle(anime),
            thumbnailUrl = anime.coverImageUrl ?: "",
            size = 56.dp
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = displayTitle(anime),
                color = colors.ink,
                fontWeight = FontWeight.Medium,
                fontSize = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            subtitle1?.let {
                Text(
                    text = it,
                    color = colors.mute,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            subtitle2?.let {
                Text(
                    text = it,
                    color = colors.mute,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        // The actions sit in one aligned group: equal 40dp targets,
        // equal gaps, vertically centred.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            extraAction?.invoke()
            FollowBellButton(followed = followed, onToggle = onToggleFollow)
        }
    }
}
