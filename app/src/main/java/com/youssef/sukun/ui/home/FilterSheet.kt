package com.youssef.sukun.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.youssef.sukun.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youssef.sukun.ui.components.IosChip
import com.youssef.sukun.ui.components.IosCtaButton
import com.youssef.sukun.ui.components.IosIconButton
import com.youssef.sukun.ui.components.glassyPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.youssef.sukun.ui.theme.IosFonts
import com.youssef.sukun.ui.theme.naghmaColors
import java.time.LocalDate

/** String-resource id -> AniList genre value (labels resolve via resources). */
val FILTER_GENRES = listOf(
    R.string.genre_action to "Action",
    R.string.genre_adventure to "Adventure",
    R.string.genre_comedy to "Comedy",
    R.string.genre_drama to "Drama",
    R.string.genre_fantasy to "Fantasy",
    R.string.genre_horror to "Horror",
    R.string.genre_mystery to "Mystery",
    R.string.genre_romance to "Romance",
    R.string.genre_scifi to "Sci-Fi",
    R.string.genre_slice_of_life to "Slice of Life",
    R.string.genre_sports to "Sports",
    R.string.genre_thriller to "Thriller",
    R.string.genre_supernatural to "Supernatural",
    R.string.genre_psychological to "Psychological",
    R.string.genre_historical to "Historical",
    R.string.genre_music to "Music",
    R.string.genre_mecha to "Mecha",
    R.string.genre_school to "School"
)

val FILTER_SEASONS = listOf(
    R.string.season_winter to "WINTER",
    R.string.season_spring to "SPRING",
    R.string.season_summer to "SUMMER",
    R.string.season_fall to "FALL"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterSheet(
    initialFilter: AnimeFilter?,
    onDismiss: () -> Unit,
    onApply: (AnimeFilter) -> Unit,
    onSurprise: () -> Unit,
    onClear: () -> Unit
) {
    val colors = naghmaColors()
    // Labels resolve here (composable scope); the chip loops below are not one.
    val context = LocalContext.current
    val genreLabels = FILTER_GENRES.map { (resId, value) -> context.getString(resId) to value }
    val seasonLabels = FILTER_SEASONS.map { (resId, value) -> context.getString(resId) to value }
    var selectedGenres by remember { mutableStateOf(initialFilter?.genres ?: emptySet()) }
    var selectedSeason by remember { mutableStateOf(initialFilter?.season) }
    var yearText by remember { mutableStateOf(initialFilter?.seasonYear?.toString() ?: "") }
    var studioText by remember { mutableStateOf(initialFilter?.studio ?: "") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 8.dp)
                    .size(width = 38.dp, height = 5.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.filter_title),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = IosFonts,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IosIconButton(onClick = onDismiss) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            FilterLabel(stringResource(R.string.filter_genre))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                genreLabels.forEach { (label, value) ->
                    IosChip(
                        text = label,
                        selected = selectedGenres.contains(value),
                        onClick = {
                            selectedGenres = if (selectedGenres.contains(value)) {
                                selectedGenres - value
                            } else {
                                selectedGenres + value
                            }
                        }
                    )
                }
            }

            FilterLabel(stringResource(R.string.filter_season))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IosChip(
                    text = stringResource(R.string.filter_all),
                    selected = selectedSeason == null,
                    onClick = { selectedSeason = null }
                )
                seasonLabels.forEach { (label, value) ->
                    IosChip(
                        text = label,
                        selected = selectedSeason == value,
                        onClick = { selectedSeason = value }
                    )
                }
            }

            FilterLabel(stringResource(R.string.filter_year))
            PillField(
                value = yearText,
                onValueChange = { input ->
                    if (input.length <= 4 && input.all { it.isDigit() }) yearText = input
                },
                placeholder = stringResource(R.string.example_year, LocalDate.now().year),
                keyboardType = KeyboardType.Number
            )

            FilterLabel(stringResource(R.string.filter_studio))
            PillField(
                value = studioText,
                onValueChange = { studioText = it },
                placeholder = stringResource(R.string.example_studio),
                keyboardType = KeyboardType.Text
            )
            Text(
                text = stringResource(R.string.studio_note),
                color = colors.mute,
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 4.dp, top = 6.dp)
            )

            // Apply: the reference red pill CTA (58dp)
            IosCtaButton(
                text = stringResource(R.string.show_results),
                enabled = true,
                onClick = {
                    onApply(
                        AnimeFilter(
                            genres = selectedGenres,
                            season = selectedSeason,
                            seasonYear = yearText.toIntOrNull(),
                            studio = studioText.trim()
                        )
                    )
                    onDismiss()
                },
                modifier = Modifier.padding(top = 18.dp)
            )

            // "ماذا أشاهد؟" — secondary pill in the CTA's disabled look
            val surpriseInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .height(58.dp)
                    .background(
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                        CircleShape
                    )
                    .glassyPress(CircleShape, surpriseInteraction) {
                        onSurprise()
                        onDismiss()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.surprise_me),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    fontFamily = IosFonts
                )
            }

            val clearInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .glassyPress(RoundedCornerShape(8.dp), clearInteraction) {
                        onClear()
                        onDismiss()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.clear_filter),
                    color = colors.mute,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = IosFonts,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }
    }
}

/** The reference's 48dp pill input: fill background, 17sp text. */
@Composable
private fun PillField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            textStyle = TextStyle(
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 17.sp,
                fontFamily = IosFonts
            ),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        fontSize = 17.sp,
                        fontFamily = IosFonts
                    )
                }
                inner()
            }
        )
    }
}

@Composable
private fun FilterLabel(text: String) {
    Text(
        text = text,
        fontSize = 17.sp,
        fontWeight = FontWeight.Medium,
        fontFamily = IosFonts,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 18.dp, bottom = 10.dp)
    )
}
