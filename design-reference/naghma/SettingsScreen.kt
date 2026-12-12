package com.youssef.naghma.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youssef.naghma.NaghmaViewModel
import com.youssef.naghma.ui.components.IosChip
import com.youssef.naghma.ui.components.IosRow
import com.youssef.naghma.ui.components.IosSwitch
import com.youssef.naghma.ui.theme.IosColors
import com.youssef.naghma.ui.theme.IosFonts

/** Settings tab, copied from the user's HTML design. */
@Composable
fun SettingsScreen(viewModel: NaghmaViewModel) {
    val updateInfo by viewModel.updateInfo.collectAsState()
    val autoDownload by viewModel.autoDownload.collectAsState()
    val musicFolder by viewModel.musicFolder.collectAsState()
    val notifyOnFinish by viewModel.notifyOnFinish.collectAsState()
    val checkingUpdate by viewModel.checkingUpdate.collectAsState()
    val updateMessage by viewModel.updateMessage.collectAsState()
    val pendingInstallVersion by viewModel.pendingInstallVersion.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 34.dp, bottom = 230.dp)
    ) {
        // Title, mirroring the home + library tabs: with it, the boxes
        // start below the title, level with the other tabs, instead of
        // crowding the top of the screen.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "الإعدادات",
                fontSize = 34.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = IosFonts,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))

        // Update banner (green) when a newer release exists
        if (updateInfo != null) {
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
                        text = "يتوفر تحديث ${updateInfo?.versionName}",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = IosFonts
                    )
                    Text(
                        text = "اضغط تنزيل باش تحمّل النسخة الجديدة.",
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 13.sp,
                        fontFamily = IosFonts
                    )
                }
                IosChip(
                    text = "تنزيل",
                    selected = false,
                    onClick = viewModel::downloadUpdate
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        // Install banner (green) when an update APK finished downloading:
        // installs it from inside the app, no trip to the Downloads folder.
        if (pendingInstallVersion != null) {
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
                        text = "التحديث $pendingInstallVersion جاهز",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = IosFonts
                    )
                    Text(
                        text = "اضغط تثبيت باش يتبت من داخل التطبيق.",
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 13.sp,
                        fontFamily = IosFonts
                    )
                }
                IosChip(
                    text = "تثبيت",
                    selected = false,
                    onClick = viewModel::installUpdate
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        // Update group
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
        ) {
            IosRow(
                label = "تحديث التطبيق",
                subLabel = "الإصدار الحالي ${com.youssef.naghma.BuildConfig.VERSION_NAME}",
                trailing = {
                    IosChip(
                        text = if (checkingUpdate) "جارٍ التحقق…" else "تحقق من التحديث",
                        selected = false,
                        onClick = { viewModel.checkUpdate(manual = true) }
                    )
                }
            )
            // Result of a manual check: "لا يوجد تحديث" or the failure reason.
            val message = updateMessage
            if (message != null) {
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    fontSize = 14.sp,
                    fontFamily = IosFonts,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Preferences group
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
        ) {
            IosRow(
                label = "إشعار عند الانتهاء",
                trailing = {
                    IosSwitch(
                        checked = notifyOnFinish,
                        onCheckedChange = viewModel::setNotifyOnFinish
                    )
                }
            )
            IosRow(
                label = "التنزيل بعد اللصق مباشرة",
                subLabel = "يبدأ دون الضغط على الزر",
                showDivider = true,
                trailing = {
                    IosSwitch(
                        checked = autoDownload,
                        onCheckedChange = viewModel::setAutoDownload
                    )
                }
            )
            IosRow(
                label = "الحفظ في مجلد الموسيقى",
                showDivider = true,
                trailing = {
                    IosSwitch(
                        checked = musicFolder,
                        onCheckedChange = viewModel::setMusicFolder
                    )
                }
            )
        }
    }
}
