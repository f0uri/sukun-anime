package com.youssef.sukun.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.youssef.sukun.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youssef.sukun.ui.components.IosChip
import com.youssef.sukun.ui.components.IosRow
import com.youssef.sukun.ui.components.IosSectionHeader
import com.youssef.sukun.ui.components.IosSwitch
import com.youssef.sukun.ui.components.glassyPress
import com.youssef.sukun.ui.theme.IosColors
import com.youssef.sukun.ui.theme.NaghmaRow
import com.youssef.sukun.ui.theme.IosFonts
import com.youssef.sukun.ui.theme.naghmaColors
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onThemeChanged: (Boolean) -> Unit,
    onOpenDiagnostics: () -> Unit = {},
    onOpenDownloads: () -> Unit = {}
) {
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsState()
    val autoUpdate by viewModel.autoUpdate.collectAsState()
    val tapSoundEnabled by viewModel.tapSoundEnabled.collectAsState()
    val notificationOffsetMinutes by viewModel.notificationOffsetMinutes.collectAsState()
    val morningSummaryEnabled by viewModel.morningSummaryEnabled.collectAsState()
    val darkMode by viewModel.darkMode.collectAsState()
    val timezone by viewModel.timezone.collectAsState()
    val language by viewModel.language.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val currentVersion by viewModel.currentVersion.collectAsState()

    val colors = naghmaColors()

    var showTimezoneDialog by remember { mutableStateOf(false) }
    var showOffsetDialog by remember { mutableStateOf(false) }
    var showReminderDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showUpdateCard by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<SettingsViewModel.UpdateState.UpdateAvailable?>(null) }

    // Listen for update state changes
    androidx.compose.runtime.LaunchedEffect(updateState) {
        when (val state = updateState) {
            is SettingsViewModel.UpdateState.UpdateAvailable -> {
                updateInfo = state
                showUpdateCard = true
            }
            is SettingsViewModel.UpdateState.NoUpdate -> {
                // Show no update message
            }
            else -> {}
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 34.dp, bottom = 100.dp)
    ) {
        // Title - 34sp SemiBold (reference SettingsScreen)
        Text(
            text = stringResource(R.string.settings),
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(16.dp))

        // Green banner (permanent while an update exists) with an install
        // button — installs from inside the app, no trip to Downloads.
        if (showUpdateCard) {
            // `updateInfo` is state: read it once via `let` instead of a
            // null check followed by `!!` (the value could change between
            // the check and the read). Nothing renders when it is null.
            updateInfo?.let { update ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(IosColors.On)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.update_available_banner, update.version),
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = IosFonts
                    )
                    update.notes?.let { notes ->
                        Text(
                            text = notes,
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 13.sp,
                            fontFamily = IosFonts,
                            maxLines = 2
                        )
                    } ?: Text(
                        text = stringResource(R.string.install_tap_hint),
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 13.sp,
                        fontFamily = IosFonts
                    )
                }
                IosChip(
                    text = stringResource(R.string.install),
                    selected = false,
                    onClick = { viewModel.installUpdate(update.downloadUrl) }
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            }
        }

        // ===== Update group =====
        IosSectionHeader(stringResource(R.string.update_section))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
        ) {
            IosRow(
                label = stringResource(R.string.update_section),
                subLabel = getUpdateStatusText(updateState, currentVersion),
                trailing = {
                    IosChip(
                        text = if (updateState is SettingsViewModel.UpdateState.Checking)
                            stringResource(R.string.checking) else stringResource(R.string.check_updates),
                        selected = false,
                        onClick = { viewModel.checkForUpdates() }
                    )
                }
            )
            // Result / progress of the check: "أنت على أحدث إصدار",
            // checking, downloading, installing or the failure reason.
            UpdateStatusBlock(state = updateState)
        }

        // ===== Notifications group =====
        IosSectionHeader(stringResource(R.string.notifications))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
        ) {
            IosRow(
                label = stringResource(R.string.notifications_enabled),
                subLabel = stringResource(R.string.enable_notif_sub),
                trailing = {
                    IosSwitch(
                        checked = notificationsEnabled,
                        onCheckedChange = { viewModel.setNotificationsEnabled(it) }
                    )
                }
            )
            IosRow(
                label = stringResource(R.string.notif_offset),
                subLabel = com.youssef.sukun.notification.notificationOffsetLabel(
                    notificationOffsetMinutes
                ),
                showDivider = true,
                onClick = { showOffsetDialog = true }
            )
            IosRow(
                label = stringResource(R.string.morning_summary),
                subLabel = stringResource(R.string.morning_summary_sub),
                showDivider = true,
                trailing = {
                    IosSwitch(
                        checked = morningSummaryEnabled,
                        onCheckedChange = { viewModel.setMorningSummaryEnabled(it) }
                    )
                }
            )
            IosRow(
                label = stringResource(R.string.reminder_time),
                subLabel = stringResource(R.string.reminder_time_sub),
                value = viewModel.getReminderTimeString(),
                showDivider = true,
                onClick = { showReminderDialog = true }
            )
            IosRow(
                label = stringResource(R.string.auto_update),
                subLabel = stringResource(R.string.auto_update_sub),
                showDivider = true,
                trailing = {
                    IosSwitch(
                        checked = autoUpdate,
                        onCheckedChange = { viewModel.setAutoUpdate(it) }
                    )
                }
            )
            IosRow(
                label = stringResource(R.string.tap_sound),
                subLabel = stringResource(R.string.tap_sound_sub),
                showDivider = true,
                trailing = {
                    IosSwitch(
                        checked = tapSoundEnabled,
                        onCheckedChange = { viewModel.setTapSoundEnabled(it) }
                    )
                }
            )
        }

        // ===== Appearance group =====
        IosSectionHeader(stringResource(R.string.appearance_section))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
        ) {
            IosRow(
                label = stringResource(R.string.dark_mode),
                subLabel = stringResource(R.string.dark_mode_sub),
                trailing = {
                    IosSwitch(
                        checked = darkMode,
                        onCheckedChange = { enabled ->
                            viewModel.setDarkMode(enabled)
                            onThemeChanged(enabled)
                        }
                    )
                }
            )
            IosRow(
                label = stringResource(R.string.language),
                value = getLanguageLabel(language),
                showDivider = true,
                onClick = { showLanguageDialog = true }
            )
        }

        // ===== Timezone group =====
        IosSectionHeader(stringResource(R.string.timezone))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
        ) {
            IosRow(
                label = stringResource(R.string.timezone),
                value = if (timezone == "Asia/Tokyo") stringResource(R.string.timezone_japan) else stringResource(R.string.timezone_morocco),
                onClick = { showTimezoneDialog = true }
            )
            Text(
                text = stringResource(R.string.timezone_note),
                fontSize = 12.sp,
                color = colors.mute,
                fontFamily = IosFonts,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        NaghmaRow(
            title = "التنزيلات",
            subtitle = "ما هو محفوظ على الجهاز",
            onClick = onOpenDownloads,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        NaghmaRow(
            title = stringResource(R.string.diagnostics_title),
            subtitle = stringResource(R.string.diagnostics_sub),
            onClick = onOpenDiagnostics,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        // The last crash, if there was one, so it can be sent instead of guessed at.
        val context = androidx.compose.ui.platform.LocalContext.current
        NaghmaRow(
            title = stringResource(R.string.copy_crash_report),
            subtitle = if (com.youssef.sukun.util.CrashLog.read(context).isEmpty()) null
            else stringResource(R.string.copy_crash_report_sub),
            onClick = {
                val report = com.youssef.sukun.util.CrashLog.read(context)
                val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                clipboard?.setPrimaryClip(
                    android.content.ClipData.newPlainText("crash", report.ifEmpty { "no crash" })
                )
            },
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        // Version line under Settings: the name and the build number, so a fault report can
        // say which build it came from instead of which one it was supposed to be.
        val buildName = runCatching { com.youssef.sukun.BuildConfig.VERSION_NAME }.getOrNull()
            ?: currentVersion
        val buildCode = runCatching { com.youssef.sukun.BuildConfig.VERSION_CODE.toString() }
            .getOrNull().orEmpty()
        Text(
            text = stringResource(
                R.string.version_line,
                if (buildCode.isEmpty()) buildName else "$buildName ($buildCode)"
            ),
            fontSize = 12.sp,
            color = colors.mute,
            fontFamily = IosFonts,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }

    // ===== Timezone Dialog =====
    if (showTimezoneDialog) {
        AlertDialog(
            onDismissRequest = { showTimezoneDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = stringResource(R.string.timezone_dialog_title),
                    fontFamily = IosFonts,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column {
                    OptionRow(
                        title = stringResource(R.string.japan_timezone),
                        subtitle = stringResource(R.string.timezone_japan_sub),
                        selected = timezone == "Asia/Tokyo",
                        onClick = {
                            viewModel.setTimezone("Asia/Tokyo")
                            showTimezoneDialog = false
                        }
                    )
                    OptionRow(
                        title = stringResource(R.string.morocco_timezone),
                        subtitle = stringResource(R.string.timezone_morocco_sub),
                        selected = timezone == "Africa/Casablanca",
                        onClick = {
                            viewModel.setTimezone("Africa/Casablanca")
                            showTimezoneDialog = false
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showTimezoneDialog = false }) {
                    Text(stringResource(R.string.cancel), color = IosColors.Accent, fontFamily = IosFonts)
                }
            }
        )
    }

    // ===== Language Dialog =====
    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = stringResource(R.string.language_dialog_title),
                    fontFamily = IosFonts,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column {
                    OptionRow(
                        title = stringResource(R.string.language_ar),
                        subtitle = stringResource(R.string.language_ar_sub),
                        selected = language == "ar",
                        onClick = {
                            viewModel.setLanguage("ar")
                            showLanguageDialog = false
                        }
                    )
                    OptionRow(
                        title = stringResource(R.string.language_en),
                        subtitle = stringResource(R.string.language_en_sub),
                        selected = language == "en",
                        onClick = {
                            viewModel.setLanguage("en")
                            showLanguageDialog = false
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(stringResource(R.string.cancel), color = IosColors.Accent, fontFamily = IosFonts)
                }
            }
        )
    }

    // ===== Reminder Time Dialog (hour + minute pickers) =====
    if (showReminderDialog) {
        ReminderTimeDialog(
            currentHour = viewModel.reminderHour.value,
            currentMinute = viewModel.reminderMinute.value,
            onDismiss = { showReminderDialog = false },
            onConfirm = { hour, minute ->
                viewModel.setReminderTime(hour, minute)
                showReminderDialog = false
            }
        )
    }

    // ===== Notification Timing Dialog =====
    if (showOffsetDialog) {
        AlertDialog(
            onDismissRequest = { showOffsetDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = stringResource(R.string.notif_offset),
                    fontFamily = IosFonts,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column {
                    OptionRow(
                        title = stringResource(R.string.offset_at_airing),
                        subtitle = stringResource(R.string.offset_at_airing_sub),
                        selected = notificationOffsetMinutes == 0,
                        onClick = {
                            viewModel.setNotificationOffsetMinutes(0)
                            showOffsetDialog = false
                        }
                    )
                    OptionRow(
                        title = stringResource(R.string.offset_10),
                        subtitle = stringResource(R.string.offset_10_sub),
                        selected = notificationOffsetMinutes == 10,
                        onClick = {
                            viewModel.setNotificationOffsetMinutes(10)
                            showOffsetDialog = false
                        }
                    )
                    OptionRow(
                        title = stringResource(R.string.offset_30),
                        subtitle = stringResource(R.string.offset_30_sub),
                        selected = notificationOffsetMinutes == 30,
                        onClick = {
                            viewModel.setNotificationOffsetMinutes(30)
                            showOffsetDialog = false
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showOffsetDialog = false }) {
                    Text(stringResource(R.string.cancel), color = IosColors.Accent, fontFamily = IosFonts)
                }
            }
        )
    }
}

/** Status line inside the update group: checking / up-to-date / progress / error. */
@Composable
private fun UpdateStatusBlock(state: SettingsViewModel.UpdateState) {
    val colors = naghmaColors()
    when (state) {
        is SettingsViewModel.UpdateState.NoUpdate -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = IosColors.On,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.up_to_date),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = IosFonts,
                    color = IosColors.On
                )
            }
        }
        is SettingsViewModel.UpdateState.Error -> {
            Text(
                text = stringResource(state.messageRes),
                fontSize = 14.sp,
                fontFamily = IosFonts,
                color = colors.acc,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
        is SettingsViewModel.UpdateState.Downloading -> {
            // Live download progress bar + percent, so the wait is visible.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (state.progress >= 0) {
                        stringResource(R.string.downloading_update_progress, state.progress)
                    } else {
                        stringResource(R.string.downloading_update)
                    },
                    fontSize = 15.sp,
                    fontFamily = IosFonts,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (state.progress >= 0) {
                    LinearProgressIndicator(
                        progress = { state.progress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = colors.acc,
                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = colors.acc,
                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                    )
                }
            }
        }
        is SettingsViewModel.UpdateState.Installing -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = colors.acc,
                    strokeWidth = 2.dp
                )
                Text(
                    text = stringResource(R.string.installing_update),
                    fontSize = 15.sp,
                    fontFamily = IosFonts,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        else -> {}
    }
}

@Composable
private fun getUpdateStatusText(
    state: SettingsViewModel.UpdateState,
    currentVersion: String
): String {
    return when (state) {
        is SettingsViewModel.UpdateState.Idle -> stringResource(R.string.update_status_current, currentVersion)
        is SettingsViewModel.UpdateState.Checking -> stringResource(R.string.update_status_checking)
        is SettingsViewModel.UpdateState.NoUpdate -> stringResource(R.string.update_status_noupdate, currentVersion)
        is SettingsViewModel.UpdateState.UpdateAvailable -> stringResource(R.string.update_available_banner, state.version)
        is SettingsViewModel.UpdateState.Downloading ->
            if (state.progress >= 0) stringResource(R.string.downloading_update_progress, state.progress)
            else stringResource(R.string.downloading_update)
        is SettingsViewModel.UpdateState.Installing -> stringResource(R.string.installing_update)
        is SettingsViewModel.UpdateState.Error -> stringResource(R.string.update_status_error)
    }
}

@Composable
private fun getLanguageLabel(language: String): String {
    return when (language) {
        "ar" -> stringResource(R.string.language_ar)
        "en" -> stringResource(R.string.language_en)
        else -> language
    }
}

/** One selectable option row in the settings dialogs (check when selected). */
@Composable
private fun OptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    // Same option row as the reference MainScreen's FormatOption: 16/12
    // padding, glassy press, accent check when selected.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glassyPress(RoundedCornerShape(12.dp), interaction) { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = IosFonts,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontSize = 13.sp,
                fontFamily = IosFonts,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = stringResource(R.string.selected_cd),
                tint = IosColors.Accent,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** Daily reminder time: functional hour (0-23) and minute (0-59) pickers. */
@Composable
private fun ReminderTimeDialog(
    currentHour: Int,
    currentMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    var selectedHour by remember { mutableIntStateOf(currentHour) }
    var selectedMinute by remember { mutableIntStateOf(currentMinute) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = stringResource(R.string.reminder_time),
                fontFamily = IosFonts,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.reminder_dialog_sub),
                    fontSize = 15.sp,
                    fontFamily = IosFonts,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center
                )

                // Live preview of the chosen time
                val time = LocalTime.of(selectedHour, selectedMinute)
                val formatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
                Text(
                    text = time.format(formatter),
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TimeStepper(
                        label = stringResource(R.string.hour),
                        value = selectedHour,
                        format = { it.toString() },
                        onChange = { selectedHour = it.coerceIn(0, 23) }
                    )
                    Text(
                        text = ":",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = IosFonts,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TimeStepper(
                        label = stringResource(R.string.minute),
                        value = selectedMinute,
                        format = { String.format("%02d", it) },
                        onChange = { selectedMinute = it.coerceIn(0, 59) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selectedHour, selectedMinute) }) {
                Text(
                    text = stringResource(R.string.save),
                    color = IosColors.Accent,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = IosFonts
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), fontFamily = IosFonts)
            }
        }
    )
}

/** Up/down arrow stepper for one time component. */
@Composable
private fun TimeStepper(
    label: String,
    value: Int,
    format: (Int) -> String,
    onChange: (Int) -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontFamily = IosFonts,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            ArrowButton(
                icon = Icons.Filled.KeyboardArrowUp,
                contentDescription = stringResource(R.string.increase_label, label),
                onClick = { onChange(value + 1) }
            )
            Text(
                text = format(value),
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = IosFonts,
                color = IosColors.Accent,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            ArrowButton(
                icon = Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(R.string.decrease_label, label),
                onClick = { onChange(value - 1) }
            )
        }
    }
}

@Composable
private fun ArrowButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(36.dp)
            .glassyPress(CircleShape, interaction) { onClick() }
            .background(
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp)
        )
    }
}
