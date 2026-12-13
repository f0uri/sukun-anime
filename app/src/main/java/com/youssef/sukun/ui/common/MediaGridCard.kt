package com.youssef.sukun.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.youssef.sukun.ui.theme.IosFonts
import com.youssef.sukun.ui.theme.naghmaColors
import com.youssef.sukun.ui.theme.tapClickable

/**
 * The one catalogue card: poster in a rounded card, a small mark at the top start, a pill
 * at the bottom end, the title under the poster and a muted line under that. Anime and
 * films both draw with this, so the two sections cannot drift apart.
 */
@Composable
fun MediaGridCard(
    poster: String?,
    title: String,
    subtitle: String?,
    topStart: String? = null,
    topStartTint: Color = Color(0xFFFFD60A),
    bottomEnd: String? = null,
    onClick: () -> Unit
) {
    val colors = naghmaColors()
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(colors.card)
            .tapClickable { onClick() }
            .padding(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(15.dp))
                .background(colors.fill)
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(poster).crossfade(true).build(),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (!topStart.isNullOrEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(Color(0x8C000000))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = topStart,
                        color = topStartTint,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = IosFonts
                    )
                }
            }
            if (!bottomEnd.isNullOrEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(Color(0x8C000000))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(text = bottomEnd, color = Color.White, fontSize = 10.sp, fontFamily = IosFonts)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = title,
            color = colors.ink,
            fontSize = 12.sp,
            fontFamily = IosFonts,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
        if (!subtitle.isNullOrEmpty()) {
            Text(
                text = subtitle,
                color = colors.mute,
                fontSize = 10.sp,
                fontFamily = IosFonts,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp)
            )
        }
    }
}
