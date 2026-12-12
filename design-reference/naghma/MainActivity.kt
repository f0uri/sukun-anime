package com.youssef.naghma

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.youssef.naghma.ui.components.BottomTabBar
import com.youssef.naghma.ui.components.CoverArt
import com.youssef.naghma.ui.components.IosIconButton
import com.youssef.naghma.ui.components.NaghmaTab
import com.youssef.naghma.ui.screens.LibraryScreen
import com.youssef.naghma.ui.screens.MainScreen
import com.youssef.naghma.ui.screens.SettingsScreen
import com.youssef.naghma.ui.theme.IosColors
import com.youssef.naghma.ui.theme.IosFonts
import com.youssef.naghma.ui.theme.NaghmaTheme
import com.youssef.naghma.util.ClickSound

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ClickSound.init(this)

        // If the app was opened via the share menu with a YouTube link,
        // seed the input field from the intent.
        val sharedText = intent?.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()

        setContent {
            val viewModel: NaghmaViewModel = viewModel()
            val themeOverride by viewModel.darkThemeOverride.collectAsState()
            val darkTheme = themeOverride ?: isSystemInDarkTheme()
            // The whole UI is Arabic: force right-to-left layout even when
            // the phone's system language is not Arabic, otherwise every
            // row renders flipped (labels left, switches right).
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                NaghmaTheme(darkTheme = darkTheme) {
                    NaghmaAppContent(
                        sharedText = sharedText,
                        viewModel = viewModel,
                        darkTheme = darkTheme
                    )
                }
            }
        }
    }
}

@Composable
private fun NaghmaAppContent(
    sharedText: String,
    viewModel: NaghmaViewModel,
    darkTheme: Boolean
) {
    var currentTab by remember { mutableStateOf(NaghmaTab.HOME) }
    // Tapping the tab you are already on changes no screen, so count it
    // and let the tab bar pulse the selected tab instead of doing nothing.
    var retapTick by remember { mutableStateOf(0) }
    val updateInfo by viewModel.updateInfo.collectAsState()
    val playingItem by viewModel.playingItem.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val previewTitle by viewModel.previewTitle.collectAsState()
    val previewPlaying by viewModel.previewPlaying.collectAsState()
    val playProgress by viewModel.playProgress.collectAsState()

    // Seed the URL field when a link was shared into the app.
    if (sharedText.isNotEmpty() && viewModel.urlInput.value.isEmpty()) {
        viewModel.setUrl(sharedText)
        viewModel.loadVideo()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AnimatedContent(
            targetState = currentTab,
            transitionSpec = {
                (fadeIn(animationSpec = tween(250)) +
                    slideInHorizontally(animationSpec = tween(250)) { it / 4 }) togetherWith
                    (fadeOut(animationSpec = tween(200)) +
                        slideOutHorizontally(animationSpec = tween(200)) { -it / 4 })
            },
            label = "tabTransition"
        ) { tab ->
            when (tab) {
                NaghmaTab.HOME -> MainScreen(
                    viewModel = viewModel,
                    darkTheme = darkTheme,
                    onToggleTheme = { viewModel.setThemeOverride(!darkTheme) }
                )
                NaghmaTab.LIBRARY -> LibraryScreen(viewModel = viewModel)
                NaghmaTab.SETTINGS -> SettingsScreen(viewModel = viewModel)
            }
        }

        // Mini player, floating above the tab bar (HTML .mini). Shows for a
        // library file and for the pre-download preview alike.
        val item = playingItem
        val miniTitle = item?.title ?: previewTitle
        if (miniTitle != null) {
            val previewActive = item == null
            MiniPlayerBar(
                title = miniTitle,
                subtitle = if (previewActive) "استمع قبل التنزيل" else "M4A",
                isPlaying = if (previewActive) previewPlaying else isPlaying,
                progress = playProgress,
                onToggle = if (previewActive) viewModel::togglePreview
                    else viewModel::togglePlayPause,
                onClose = if (previewActive) viewModel::stopPreview
                    else viewModel::stopPlayback,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 86.dp)
            )
        }

        BottomTabBar(
            current = currentTab,
            hasUpdate = updateInfo != null,
            retapTick = retapTick,
            onTabSelected = { if (it == currentTab) retapTick++ else currentTab = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 16.dp)
        )
    }
}

/** Floating mini player (HTML .mini): cover, title, play/pause, progress. */
@Composable
private fun MiniPlayerBar(
    title: String,
    subtitle: String,
    isPlaying: Boolean,
    progress: Float,
    onToggle: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
            .padding(8.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoverArt(title = title, thumbnailUrl = "", size = 44.dp, corner = 12.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = IosFonts,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        fontFamily = IosFonts
                    )
                }
                IosIconButton(onClick = onToggle) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(IosColors.Accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause
                                else Icons.Filled.PlayArrow,
                            contentDescription = "تشغيل أو إيقاف",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                IosIconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "إغلاق",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp)
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(IosColors.Accent)
                )
            }
        }
    }
}
