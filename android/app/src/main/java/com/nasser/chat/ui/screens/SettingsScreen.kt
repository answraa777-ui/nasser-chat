package com.nasser.chat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nasser.chat.data.local.AppSettings
import com.nasser.chat.data.local.LastSeenVisibility
import com.nasser.chat.ui.components.ChatAvatar
import com.nasser.chat.ui.components.PinLockDialog
import com.nasser.chat.ui.theme.LocalNasserColors
import com.nasser.chat.ui.theme.WallpaperPreset
import com.nasser.chat.ui.theme.parseHexColor
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    isWsConnected: Boolean,
    onBack: () -> Unit,
    onUpdateProfile: (String, String, String, String) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onChangeWallpaper: (String) -> Unit,
    onChangeFontScale: (Float) -> Unit,
    onUpdateAppLock: (Boolean, String?, Boolean?) -> Unit,
    onUpdatePrivacy: (String, Boolean) -> Unit,
    onToggleAutoReplies: (Boolean) -> Unit,
    onTestServer: suspend (String) -> Result<String>,
    onConnectServer: suspend (String, String, String, String, String) -> Result<String>,
    onDisconnectServer: () -> Unit,
) {
    val colors = LocalNasserColors.current
    val scope = rememberCoroutineScope()

    var showProfileDialog by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showLastSeenDialog by remember { mutableStateOf(false) }
    var showWallpaperDialog by remember { mutableStateOf(false) }
    var showServerDialog by remember { mutableStateOf(false) }

    var serverUrlInput by remember(settings.serverUrl) { mutableStateOf(settings.serverUrl) }
    var serverStatusMsg by remember { mutableStateOf<String?>(null) }
    var serverBusy by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.topBar,
                    titleContentColor = colors.topBarContent,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = colors.topBarContent)
                    }
                },
                title = { Text("الإعدادات", fontWeight = FontWeight.Bold) },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(colors.background),
            contentPadding = PaddingValues(bottom = 36.dp),
        ) {
            // Profile Header
            item(key = "profile") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showProfileDialog = true }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChatAvatar(
                        name = settings.userName,
                        avatarColorHex = settings.userAvatarColor,
                        size = 64.dp,
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = settings.userName,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp,
                        )
                        Text(
                            text = settings.userAbout,
                            color = colors.textSecondary,
                            fontSize = 13.5.sp,
                        )
                        Text(
                            text = settings.userPhone,
                            color = colors.accentLight,
                            fontSize = 12.5.sp,
                        )
                    }
                    Icon(Icons.Rounded.Edit, contentDescription = "تعديل", tint = colors.accentLight)
                }
                HorizontalDivider(color = colors.divider)
            }

            // Section: Privacy & Security
            item(key = "privacy_section") {
                SectionHeader("الخصوصية والأمان")
                SettingsSwitchRow(
                    icon = Icons.Rounded.Lock,
                    title = "قفل التطبيق بالرمز السري والبصمة",
                    subtitle = if (settings.appLockEnabled) "مفعّل (الرمز الحالي: ${settings.appLockPin})" else "غير مفعّل",
                    checked = settings.appLockEnabled,
                    onCheckedChange = { enable ->
                        if (enable) {
                            showPinSetupDialog = true
                        } else {
                            onUpdateAppLock(false, null, null)
                        }
                    },
                )
                if (settings.appLockEnabled) {
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Fingerprint,
                        title = "فتح القفل بالبصمة",
                        subtitle = "استخدام مستشعر البصمة للدخول السريع",
                        checked = settings.useBiometric,
                        onCheckedChange = { onUpdateAppLock(true, null, it) },
                    )
                    SettingsClickableRow(
                        icon = Icons.Rounded.Pin,
                        title = "تغيير الرمز السري",
                        subtitle = "تعيين رمز جديد من 4 أرقام",
                        onClick = { showPinSetupDialog = true },
                    )
                }
                SettingsClickableRow(
                    icon = Icons.Rounded.VisibilityOff,
                    title = "آخر ظهور ومتصل الآن",
                    subtitle = LastSeenVisibility.fromId(settings.hideLastSeen).labelAr,
                    onClick = { showLastSeenDialog = true },
                )
                SettingsSwitchRow(
                    icon = Icons.Rounded.DoneAll,
                    title = "مؤشرات قراءة الرسائل (✓✓)",
                    subtitle = "عند الإيقاف لن تظهر علامات القراءة السماوية",
                    checked = settings.readReceiptsEnabled,
                    onCheckedChange = { onUpdatePrivacy(settings.hideLastSeen, it) },
                )
                HorizontalDivider(color = colors.divider)
            }

            // Section: Theme & Chats
            item(key = "theme_section") {
                SectionHeader("الثيم والمظهر والدردشات")
                SettingsSwitchRow(
                    icon = Icons.Rounded.DarkMode,
                    title = "ثيم بنفسجي داكن فخم (AMOLED)",
                    subtitle = if (settings.darkMode) "الوضع الليلي الفخم مفعّل" else "الوضع الفاتح البنفسجي مفعّل",
                    checked = settings.darkMode,
                    onCheckedChange = onToggleDarkMode,
                )
                SettingsClickableRow(
                    icon = Icons.Rounded.Wallpaper,
                    title = "خلفية شاشة المحادثة",
                    subtitle = WallpaperPreset.fromId(settings.wallpaperPreset).titleAr,
                    onClick = { showWallpaperDialog = true },
                )
                SettingsClickableRow(
                    icon = Icons.Rounded.FormatSize,
                    title = "حجم الخط في الرسائل",
                    subtitle = when {
                        settings.fontScale < 0.95f -> "صغير"
                        settings.fontScale > 1.08f -> "كبير"
                        else -> "متوسط"
                    },
                    onClick = {
                        val next = when {
                            settings.fontScale < 0.95f -> 1.0f
                            settings.fontScale > 1.08f -> 0.88f
                            else -> 1.15f
                        }
                        onChangeFontScale(next)
                    },
                )
                SettingsSwitchRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "ردود تفاعلية في الوضع المحلي",
                    subtitle = "محاكاة ردود جهات الاتصال عند التجربة بدون خادم",
                    checked = settings.autoSimulateReplies,
                    onCheckedChange = onToggleAutoReplies,
                )
                HorizontalDivider(color = colors.divider)
            }

            // Section: Real-time Server Connection
            item(key = "server_section") {
                SectionHeader("الخادم والمراسلة الحقيقية بين الهواتف")
                SettingsClickableRow(
                    icon = Icons.Rounded.CloudSync,
                    title = if (settings.serverEnabled) "متصل بالخادم الحقيقي" else "الوضع المحلي (ربط خادم Node.js)",
                    subtitle = if (settings.serverEnabled)
                        "${settings.serverUrl} • ${if (isWsConnected) "متصل الآن 🟢" else "جارٍ إعادة الاتصال..."}"
                    else "انقر لإدخال رابط خادم دردشة ناصر والتراسل مع الهواتف الأخرى",
                    onClick = { showServerDialog = true },
                )
                if (settings.serverEnabled) {
                    SettingsClickableRow(
                        icon = Icons.Rounded.CloudOff,
                        title = "العودة للوضع المحلي فقط",
                        subtitle = "قطع الاتصال بالخادم",
                        onClick = onDisconnectServer,
                    )
                }
                HorizontalDivider(color = colors.divider)
            }

            item(key = "about") {
                SectionHeader("حول التطبيق")
                SettingsClickableRow(
                    icon = Icons.Rounded.Info,
                    title = "دردشة ناصر",
                    subtitle = "الإصدار 1.0.0 • تصميم بنفسجي داكن خاص",
                    onClick = {},
                )
            }
        }
    }

    if (showProfileDialog) {
        var name by remember { mutableStateOf(settings.userName) }
        var about by remember { mutableStateOf(settings.userAbout) }
        var phone by remember { mutableStateOf(settings.userPhone) }
        var avatarColor by remember { mutableStateOf(settings.userAvatarColor) }
        val palette = listOf("#9333EA", "#7C3AED", "#EC4899", "#6366F1", "#0EA5E9", "#10B981")

        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            containerColor = colors.topBar,
            title = { Text("تعديل الملف الشخصي", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("الاسم", color = colors.textSecondary) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedBorderColor = colors.accentLight,
                            unfocusedBorderColor = colors.divider,
                        ),
                    )
                    OutlinedTextField(
                        value = about,
                        onValueChange = { about = it },
                        label = { Text("الخبر / الحالة", color = colors.textSecondary) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedBorderColor = colors.accentLight,
                            unfocusedBorderColor = colors.divider,
                        ),
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("رقم الهاتف", color = colors.textSecondary) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedBorderColor = colors.accentLight,
                            unfocusedBorderColor = colors.divider,
                        ),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        palette.forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(hex))
                                    .border(if (avatarColor == hex) 2.5.dp else 0.dp, Color.White, CircleShape)
                                    .clickable { avatarColor = hex }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onUpdateProfile(name, about, phone, avatarColor)
                            showProfileDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                ) {
                    Text("حفظ", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showProfileDialog = false }) {
                    Text("إلغاء", color = colors.textSecondary)
                }
            },
        )
    }

    if (showPinSetupDialog) {
        PinLockDialog(
            title = "تعيين رمز قفل التطبيق",
            subtitle = "أدخل رمزاً سرياً جديداً مكوّناً من 4 أرقام",
            expectedPin = settings.appLockPin,
            useBiometric = false,
            isSettingNewPin = true,
            onSuccess = { newPin ->
                onUpdateAppLock(true, newPin, settings.useBiometric)
                showPinSetupDialog = false
            },
            onDismiss = { showPinSetupDialog = false },
        )
    }

    if (showLastSeenDialog) {
        AlertDialog(
            onDismissRequest = { showLastSeenDialog = false },
            containerColor = colors.topBar,
            title = { Text("من يمكنه رؤية آخر ظهور", color = colors.textPrimary) },
            text = {
                Column {
                    LastSeenVisibility.entries.forEach { vis ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdatePrivacy(vis.id, settings.readReceiptsEnabled)
                                    showLastSeenDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = settings.hideLastSeen == vis.id,
                                onClick = {
                                    onUpdatePrivacy(vis.id, settings.readReceiptsEnabled)
                                    showLastSeenDialog = false
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = colors.accentLight),
                            )
                            Text(vis.labelAr, color = colors.textPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLastSeenDialog = false }) {
                    Text("إغلاق", color = colors.accentLight)
                }
            },
        )
    }

    if (showWallpaperDialog) {
        AlertDialog(
            onDismissRequest = { showWallpaperDialog = false },
            containerColor = colors.topBar,
            title = { Text("خلفية الدردشات", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WallpaperPreset.entries.forEach { preset ->
                        val selected = preset.id == settings.wallpaperPreset
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) colors.accentSoft else colors.surfaceCard)
                                .clickable {
                                    onChangeWallpaper(preset.id)
                                    showWallpaperDialog = false
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(preset.darkBg)
                                    .border(2.dp, preset.darkPattern, CircleShape)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(preset.titleAr, color = colors.textPrimary, modifier = Modifier.weight(1f))
                            if (selected) Icon(Icons.Rounded.Check, null, tint = colors.accentLight)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showWallpaperDialog = false }) {
                    Text("إغلاق", color = colors.accentLight)
                }
            },
        )
    }

    if (showServerDialog) {
        AlertDialog(
            onDismissRequest = { showServerDialog = false },
            containerColor = colors.topBar,
            title = { Text("الاتصال بخادم دردشة ناصر", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "شغّل مجلد server (Node.js) وأدخل عنوانه هنا للتراسل الفوري بين الهواتف:",
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                    )
                    OutlinedTextField(
                        value = serverUrlInput,
                        onValueChange = { serverUrlInput = it },
                        label = { Text("رابط الخادم (URL)", color = colors.textSecondary) },
                        placeholder = { Text("http://192.168.1.10:3000", color = colors.textMuted) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedBorderColor = colors.accentLight,
                            unfocusedBorderColor = colors.divider,
                        ),
                    )
                    if (serverStatusMsg != null) {
                        Text(serverStatusMsg!!, color = colors.accentLight, fontSize = 12.5.sp)
                    }
                    OutlinedButton(
                        enabled = !serverBusy,
                        onClick = {
                            scope.launch {
                                serverBusy = true
                                val res = onTestServer(serverUrlInput)
                                serverStatusMsg = res.fold(
                                    onSuccess = { "الخادم متاح: $it ✅" },
                                    onFailure = { "تعذر الوصول: ${it.message}" },
                                )
                                serverBusy = false
                            }
                        },
                    ) {
                        Text("اختبار الاتصال", color = colors.accentLight)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !serverBusy,
                    onClick = {
                        scope.launch {
                            serverBusy = true
                            val res = onConnectServer(
                                serverUrlInput,
                                settings.userPhone,
                                settings.userName,
                                settings.userAbout,
                                settings.userAvatarColor,
                            )
                            serverStatusMsg = res.fold(
                                onSuccess = {
                                    showServerDialog = false
                                    it
                                },
                                onFailure = { "فشل الربط: ${it.message}" },
                            )
                            serverBusy = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                ) {
                    Text(if (serverBusy) "جارٍ الربط..." else "حفظ والاتصال", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showServerDialog = false }) {
                    Text("إغلاق", color = colors.textSecondary)
                }
            },
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    val colors = LocalNasserColors.current
    Text(
        text = title,
        color = colors.accentLight,
        fontWeight = FontWeight.Bold,
        fontSize = 13.5.sp,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
private fun SettingsClickableRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = LocalNasserColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = colors.textPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = colors.textSecondary, fontSize = 13.sp)
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LocalNasserColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = colors.textPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = colors.textSecondary, fontSize = 12.5.sp)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.accent,
            ),
        )
    }
}
