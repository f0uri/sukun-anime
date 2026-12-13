package com.youssef.sukun.ui.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youssef.sukun.data.source.AkwamSource
import com.youssef.sukun.data.source.SourceShow
import com.youssef.sukun.data.source.Sources
import com.youssef.sukun.ui.common.MediaGridCard
import com.youssef.sukun.ui.components.IosChip
import com.youssef.sukun.ui.theme.naghmaColors
import com.youssef.sukun.ui.theme.tapClickable
import kotlinx.coroutines.delay

/**
 * The films and series section: the same search field and the same card as the anime grid,
 * with akwam's own categories as the chips rather than a taxonomy invented here.
 *
 * «الكل» draws the catalogue that ships inside the app, so it opens with no network. Every
 * other chip reads one listing page live, which is why it can be empty when the site is
 * unreachable: the row says so instead of pretending.
 */
@Composable
fun FilmsScreen(onOpen: (SourceShow) -> Unit) {
    val colors = naghmaColors()
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var chip by remember { mutableStateOf(FILM_CHIPS.first()) }
    var shows by remember { mutableStateOf<List<SourceShow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }

    val akwam = remember { Sources.filmSources.firstOrNull { it.id == "akwam" } as? AkwamSource }

    LaunchedEffect(chip, query) {
        loading = true
        message = null
        if (query.isNotBlank()) delay(450)
        val source = akwam
        if (source == null) {
            shows = emptyList()
            loading = false
            message = "لا يوجد مصدر"
            return@LaunchedEffect
        }
        val result = runCatching {
            when {
                query.isNotBlank() -> source.searchFilms(query.trim())
                chip.path.isEmpty() -> source.catalogue()
                else -> source.listing(chip.path)
            }
        }.getOrDefault(emptyList())
        shows = result
        loading = false
        if (result.isEmpty()) message = "لا يوجد شيء هنا"
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        Spacer(Modifier.statusBarsPadding())

        // Search field: the same pill the anime grid uses.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.card)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            if (query.isEmpty()) {
                Text(text = "ابحث عن فيلم أو مسلسل", color = colors.mute, fontSize = 15.sp)
            }
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = colors.ink, fontSize = 15.sp),
                cursorBrush = SolidColor(colors.acc),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = ImeAction.Search
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (query.isBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FILM_CHIPS.forEach { item ->
                    IosChip(
                        text = item.label,
                        selected = chip == item,
                        onClick = { chip = item }
                    )
                }
            }
        }

        when {
            loading -> Text(
                text = "جارٍ التحميل",
                color = colors.mute,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
            )
            shows.isEmpty() -> Text(
                text = message ?: "لا يوجد شيء هنا",
                color = colors.mute,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 40.dp)
            )
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 130.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(shows, key = { it.id }) { show ->
                    MediaGridCard(
                        poster = show.cover.ifEmpty { null },
                        title = show.title,
                        subtitle = if (show.year > 0) show.year.toString() else null,
                        onClick = { onOpen(show) }
                    )
                }
            }
        }
    }
}

/** One chip and the listing page behind it. The paths are akwam's own categories. */
data class FilmChip(val label: String, val path: String)

val FILM_CHIPS = listOf(
    FilmChip("الكل", ""),
    FilmChip("أفلام", "/movies"),
    FilmChip("مسلسلات", "/series"),
    FilmChip("دراما كورية", "/series?language=12"),
    FilmChip("أفلام أجنبية", "/movies?section=30"),
    FilmChip("أفلام عربية", "/movies?section=29"),
    FilmChip("أفلام هندية", "/movies?section=31"),
    FilmChip("أفلام آسيوية", "/movies?section=33"),
    FilmChip("كوميدي", "/movies?category=20"),
    FilmChip("جريمة", "/movies?category=21"),
    FilmChip("خيال علمي", "/movies?category=24"),
    FilmChip("حربية", "/movies?section=29&category=25"),
    FilmChip("مسلسلات تركية", "/series?section=32"),
    FilmChip("مسلسلات أجنبية", "/series?section=30")
)
