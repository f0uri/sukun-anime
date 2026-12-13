package com.youssef.sukun.ui

import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.youssef.sukun.data.api.AniListApiClient
import com.youssef.sukun.data.api.JikanApiClient
import com.youssef.sukun.data.db.AnimeDatabase
import com.youssef.sukun.data.repository.AnimeRepository
import com.youssef.sukun.sync.SyncWorker
import com.youssef.sukun.ui.browse.BrowseScreen
import com.youssef.sukun.ui.browse.BrowseViewModel
import com.youssef.sukun.ui.details.AnimeDetailsSheet
import com.youssef.sukun.ui.home.HomeScreen
import com.youssef.sukun.ui.home.HomeViewModel
import com.youssef.sukun.ui.library.LibraryScreen
import com.youssef.sukun.ui.library.LibraryViewModel
import com.youssef.sukun.ui.schedule.ScheduleScreen
import com.youssef.sukun.ui.schedule.ScheduleViewModel
import com.youssef.sukun.ui.settings.DiagnosticsScreen
import com.youssef.sukun.ui.settings.SettingsScreen
import com.youssef.sukun.ui.watch.BrowseScreen
import com.youssef.sukun.ui.watch.Playback
import com.youssef.sukun.ui.watch.PlayerScreen
import com.youssef.sukun.ui.watch.WatchScreen
import com.youssef.sukun.ui.settings.SettingsViewModel
import com.youssef.sukun.ui.components.BottomTabBar
import com.youssef.sukun.ui.components.NaghmaTab
import com.youssef.sukun.ui.components.glassyPress
import com.youssef.sukun.ui.theme.IosColors
import com.youssef.sukun.ui.theme.NaghmaTheme
import com.youssef.sukun.ui.theme.naghmaColors
import com.youssef.sukun.R
import com.youssef.sukun.util.ClickSound
import com.youssef.sukun.util.LocaleHelper
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ClickSound.init(this)
        setContent {
            AnimeRadarApp()
        }
    }
}

/** Island banner payload (Claude HTML .isl). */
private data class IslandData(
    val title: String,
    val subtitle: String,
    val coverUrl: String?,
    val animeId: Int
)

@Composable
fun AnimeRadarApp() {
    val navController = rememberNavController()
    val context = LocalContext.current

    // Create dependencies
    val database = remember { AnimeDatabase.getDatabase(context) }
    val httpClient = remember { OkHttpClient.Builder().dns(com.youssef.sukun.data.net.DohDns).build() }
    val anilistClient = remember { AniListApiClient(httpClient) }
    val jikanClient = remember { JikanApiClient(httpClient) }
    val repository = remember { AnimeRepository(database, anilistClient, jikanClient, context = context) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        SyncWorker.schedulePeriodicSync(context)
        // Exact-alarm engine + daily morning summary (work even when closed)
        try {
            com.youssef.sukun.notification.AlarmScheduler.scheduleAllFromDb(context)
        } catch (e: Exception) {
        }
        try {
            com.youssef.sukun.sync.MorningSummaryWorker.schedule(context)
        } catch (e: Exception) {
        }
        try {
            com.youssef.sukun.widget.TodayWidgetProvider.updateAll(context)
        } catch (e: Exception) {
        }
    }

    // Theme state, hoisted here so the header toggle flips it (Claude HTML #tg)
    val prefs = remember { context.getSharedPreferences("anime_radar_settings", Context.MODE_PRIVATE) }
    var isDarkTheme by remember { mutableStateOf(prefs.getBoolean("dark_mode", false)) }
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = viewModelFactory { initializer { SettingsViewModel(context) } }
    )
    val notificationsEnabled by settingsViewModel.notificationsEnabled.collectAsState()
    val availableUpdate by settingsViewModel.availableUpdate.collectAsState()
    // Silent update check on start: Home banner + one notification per
    // new version, so updates are never discovered by accident.
    LaunchedEffect(Unit) {
        settingsViewModel.checkForUpdatesSilently()
    }
    // Language: when the saved language changes, recreate so the new
    // locale + layout direction apply immediately (no manual restart).
    val language by settingsViewModel.language.collectAsState()
    val appliedLanguage = remember { LocaleHelper.getLanguage(context) }
    LaunchedEffect(language) {
        if (language != appliedLanguage) {
            (context as? android.app.Activity)?.recreate()
        }
    }
    val onThemeToggle: () -> Unit = {
        isDarkTheme = !isDarkTheme
        settingsViewModel.setDarkMode(isDarkTheme)
    }

    // Details bottom sheet + island banner state
    // Cold start from a notification/widget tap opens that anime's details.
    val launchAnimeId = (context as? ComponentActivity)?.intent
        ?.getIntExtra("anime_id", 0)?.takeIf { it != 0 }
    var selectedAnimeId by remember { mutableStateOf<Int?>(launchAnimeId) }
    var island by remember { mutableStateOf<IslandData?>(null) }
    LaunchedEffect(island) {
        if (island != null) {
            delay(7000)
            island = null
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    // Exactly 3 tabs (reference .bar): الأنمي / الجدول / متابعاتي
    val currentTab = when (currentRoute) {
        "catalog" -> NaghmaTab.FILMS
        "library" -> NaghmaTab.FOLLOWING
        else -> NaghmaTab.ANIME
    }
    // Tapping the tab you are already on changes no screen, so count it
    // and let the tab bar pulse the selected tab instead of doing nothing.
    var retapTick by remember { mutableStateOf(0) }
    // Set when both API sources failed: the browser opens on this title and plays it.
    var fallbackTitle by remember { mutableStateOf<String?>(null) }

    // Hide tab bar on the settings screen and on Browse (full screen,
    // closed with its back arrow). The 3 tabs stay exactly as they are.
    val showTabBar = currentRoute != "settings" && currentRoute != "browse" &&
        currentRoute != "watch" && currentRoute != "player" &&
        currentRoute != "downloads"

    // Layout direction follows the app language — RTL for Arabic, LTR
    // for English — not the phone's system language, otherwise Arabic
    // rows render flipped on a non-Arabic phone.
    val layoutDirection = if (language == "en") LayoutDirection.Ltr else LayoutDirection.Rtl
    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
    NaghmaTheme(darkTheme = isDarkTheme) {
        val colors = naghmaColors()
        val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
        androidx.compose.runtime.LaunchedEffect(Unit) {
            com.youssef.sukun.data.source.Sources.registerFilms(
                com.youssef.sukun.data.source.AkwamSource(appContext)
            )
            com.youssef.sukun.data.download.DownloadStore.init(appContext)
            Playback.prepare(appContext)
            Playback.applyNetworkDefault(appContext)
        }
        // Coming back to the app re-reads the catalogues, so an episode published while it
        // was in the background is there on the next look.
        val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
        androidx.compose.runtime.DisposableEffect(lifecycle) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_START) {
                    com.youssef.sukun.data.source.Sources.refresh()
                }
            }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer) }
        }
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = colors.bg,
            bottomBar = {
                if (showTabBar) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Transparent)
                            .padding(bottom = 14.dp)
                    ) {
                        BottomTabBar(
                            current = currentTab,
                            retapTick = retapTick,
                            onTabSelected = { tab ->
                                if (tab == currentTab) {
                                    retapTick++
                                } else {
                                    val route = when (tab) {
                                        NaghmaTab.ANIME -> "home"
                                        NaghmaTab.FILMS -> "catalog"
                                        NaghmaTab.FOLLOWING -> "library"
                                    }
                                    navController.navigate(route) {
                                        popUpTo("home") { inclusive = false }
                                        launchSingleTop = true
                                    }
                                }
                            }
                        )
                    }
                }
            },
            snackbarHost = {
                SnackbarHost(hostState = remember { SnackbarHostState() })
            }
        ) { paddingValues ->
            Box(modifier = Modifier.fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = "home",
                    modifier = Modifier.padding(paddingValues)
                ) {
                    composable("home") {
                        val viewModel: HomeViewModel = viewModel(factory = viewModelFactory { initializer { HomeViewModel(repository) } })
                        // The film source is registered by the start effect above, so the
                        // latest rails are read here, when both sources exist.
                        androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.loadLatest() }
                        HomeScreen(
                            viewModel = viewModel,
                            isDarkTheme = isDarkTheme,
                            onThemeToggle = onThemeToggle,
                            onSettingsClick = { navController.navigate("settings") },
                            onAnimeClick = { animeId -> selectedAnimeId = animeId },
                            onBrowseClick = { navController.navigate("browse") },
                            updateVersion = availableUpdate?.version,
                            onUpdateClick = { navController.navigate("settings") },
                            onPlayStream = { stream ->
                                Playback.play(stream.url, stream.title, stream.quality)
                                navController.navigate("player") { launchSingleTop = true }
                            }
                        )
                    }

                    composable("schedule") {
                        val viewModel: ScheduleViewModel = viewModel(factory = viewModelFactory { initializer { ScheduleViewModel(repository) } })
                        ScheduleScreen(
                            viewModel = viewModel,
                            isDarkTheme = isDarkTheme,
                            onThemeToggle = onThemeToggle,
                            onSettingsClick = { navController.navigate("settings") },
                            onAnimeClick = { animeId -> selectedAnimeId = animeId }
                        )
                    }

                    composable("library") {
                        val viewModel: LibraryViewModel = viewModel(factory = viewModelFactory { initializer { LibraryViewModel(repository) } })
                        val notificationOffsetMinutes by settingsViewModel.notificationOffsetMinutes.collectAsState()
                        LibraryScreen(
                            viewModel = viewModel,
                            isDarkTheme = isDarkTheme,
                            onThemeToggle = onThemeToggle,
                            onSettingsClick = { navController.navigate("settings") },
                            notificationsEnabled = notificationsEnabled,
                            onNotificationsToggle = { settingsViewModel.setNotificationsEnabled(it) },
                            notificationOffsetMinutes = notificationOffsetMinutes,
                            onNotificationOffsetChange = { settingsViewModel.setNotificationOffsetMinutes(it) },
                            onTestNotification = {
                                island = IslandData(
                                    title = context.getString(R.string.test_notification_title),
                                    subtitle = context.getString(R.string.notif_new_episodes_sub, 1),
                                    coverUrl = null,
                                    animeId = 0
                                )
                            },
                            onAnimeClick = { animeId -> selectedAnimeId = animeId }
                        )
                    }

                    composable("settings") {
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            onThemeChanged = { isDark -> isDarkTheme = isDark },
                            onOpenDiagnostics = {
                                navController.navigate("diagnostics") { launchSingleTop = true }
                            },
                            onOpenDownloads = {
                                navController.navigate("downloads") { launchSingleTop = true }
                            }
                        )
                    }

                    // Huge library: full screen, NOT a 4th tab.
                    composable("diagnostics") {
                        DiagnosticsScreen(onBack = { navController.popBackStack() })
                    }
                    composable("downloads") {
                        com.youssef.sukun.ui.downloads.DownloadsScreen(
                            onBack = { navController.popBackStack() },
                            onPlay = { record ->
                                val file = com.youssef.sukun.data.download.DownloadStore.fileFor(record)
                                Playback.playLocal(file, record.showTitle)
                                Playback.rememberEpisode(record.showTitle, record.episodeNumber)
                                navController.navigate("player") { launchSingleTop = true }
                            }
                        )
                    }
                    composable("catalog") {
                        var openFilm by androidx.compose.runtime.remember {
                            androidx.compose.runtime.mutableStateOf<com.youssef.sukun.data.source.SourceShow?>(null)
                        }
                        com.youssef.sukun.ui.watch.FilmsScreen(onOpen = { openFilm = it })
                        openFilm?.let { film ->
                            com.youssef.sukun.ui.watch.FilmDetailsSheet(
                                show = film,
                                onDismiss = { openFilm = null },
                                onPlay = { url, name ->
                                    Playback.play(url, name)
                                    openFilm = null
                                    navController.navigate("player") { launchSingleTop = true }
                                }
                            )
                        }
                    }
                    composable("watch") {
                        val query = fallbackTitle
                        WatchScreen(
                            initialQuery = query,
                            auto = query != null,
                            onPlay = {
                                fallbackTitle = null
                                navController.navigate("player") { launchSingleTop = true }
                            },
                            onCancel = {
                                fallbackTitle = null
                                navController.popBackStack()
                            }
                        )
                    }
                    composable("player") {
                        PlayerScreen(onClose = { navController.popBackStack() })
                    }
                    composable("browse") {
                        val viewModel: BrowseViewModel = viewModel(factory = viewModelFactory { initializer { BrowseViewModel(repository) } })
                        BrowseScreen(
                            viewModel = viewModel,
                            isDarkTheme = isDarkTheme,
                            onThemeToggle = onThemeToggle,
                            onSettingsClick = { navController.navigate("settings") },
                            onBackClick = { navController.popBackStack() },
                            onAnimeClick = { animeId -> selectedAnimeId = animeId }
                        )
                    }
                }

                // Island banner (Claude HTML .isl): fixed black pill at the top
                val islandData = island
                AnimatedVisibility(
                    visible = islandData != null,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp),
                    enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut()
                ) {
                    if (islandData != null) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .widthIn(max = 372.dp)
                                .height(68.dp)
                                .glassyPress(
                                    RoundedCornerShape(40.dp),
                                    remember { MutableInteractionSource() }
                                ) {
                                    island = null
                                    if (islandData.animeId != 0) {
                                        selectedAnimeId = islandData.animeId
                                    }
                                },
                            shape = RoundedCornerShape(40.dp),
                            color = Color.Black,
                            shadowElevation = 8.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 12.dp, end = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (islandData.coverUrl != null) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(LocalContext.current)
                                            .data(islandData.coverUrl)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = islandData.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(colors.fill)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color(0xFF2C2C2E))
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = islandData.title,
                                        color = Color.White,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = islandData.subtitle,
                                        color = Color.White.copy(alpha = 0.65f),
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Filled.Notifications,
                                    contentDescription = null,
                                    tint = IosColors.On,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Details bottom sheet (Claude HTML .sheet)
        val detailsId = selectedAnimeId
        if (detailsId != null) {
            AnimeDetailsSheet(
                animeId = detailsId,
                repository = repository,
                onPlay = { resolved ->
                    Playback.play(resolved.url, resolved.title, resolved.quality)
                    selectedAnimeId = null
                    navController.navigate("player") { launchSingleTop = true }
                },
                onPlayLocal = { file, name ->
                    Playback.playLocal(file, name)
                    selectedAnimeId = null
                    navController.navigate("player") { launchSingleTop = true }
                },
                onBrowserFallback = { title ->
                    // The last resort of the same chain: witanime inside the browser view.
                    fallbackTitle = title
                    selectedAnimeId = null
                    navController.navigate("watch") { launchSingleTop = true }
                },
                onDismiss = { selectedAnimeId = null },
                onAnimeClick = { selectedAnimeId = it }
            )
        }
    }
    }
}
