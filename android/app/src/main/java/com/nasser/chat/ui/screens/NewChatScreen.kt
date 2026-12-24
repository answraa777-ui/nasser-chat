package com.nasser.chat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nasser.chat.data.local.AppSettings
import com.nasser.chat.data.local.ChatEntity
import com.nasser.chat.data.remote.RemoteUser
import com.nasser.chat.ui.components.AuroraBackground
import com.nasser.chat.ui.components.ChatAvatar
import com.nasser.chat.ui.components.GlassTextField
import com.nasser.chat.ui.components.glassHeader
import com.nasser.chat.ui.theme.LocalNasserColors
import com.nasser.chat.ui.theme.parseHexColor
import kotlinx.coroutines.delay

private val AvatarPalette = listOf(
    "#9333EA", "#7C3AED", "#EC4899", "#6366F1", "#0EA5E9", "#10B981", "#F59E0B"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewChatScreen(
    settings: AppSettings,
    existingChats: List<ChatEntity>,
    fetchRemoteUsers: suspend (String) -> List<RemoteUser>,
    onBack: () -> Unit,
    onOpenChat: (ChatEntity) -> Unit,
    onCreateLocalContact: (String, String, String) -> Unit,
    onOpenNewGroup: () -> Unit,
    onSelectRemoteUser: (RemoteUser) -> Unit,
) {
    val colors = LocalNasserColors.current
    var showAddDialog by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newPhone by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf(AvatarPalette.first()) }
    var query by remember { mutableStateOf("") }
    var remoteUsers by remember { mutableStateOf<List<RemoteUser>>(emptyList()) }
    var loadingRemote by remember { mutableStateOf(false) }

    val cleanQuery = query.trim().removePrefix("@")

    // Search the server once typing pauses. The server matches @username, name and phone digits.
    LaunchedEffect(cleanQuery, settings.isSignedIn) {
        remoteUsers = emptyList()
        if (!settings.isSignedIn || cleanQuery.length < 2) {
            loadingRemote = false
            return@LaunchedEffect
        }
        loadingRemote = true
        delay(350)
        remoteUsers = fetchRemoteUsers(cleanQuery)
        loadingRemote = false
    }

    val localContacts = existingChats.filter { contact ->
        !contact.isGroup &&
            !contact.isLocked &&
            (query.isBlank() || contact.name.contains(query.trim(), ignoreCase = true))
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AuroraBackground()
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    modifier = Modifier.glassHeader(colors),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = colors.topBarContent,
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = colors.topBarContent)
                        }
                    },
                    title = { Text("اختيار جهة اتصال", fontWeight = FontWeight.Bold) },
                )
            },
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                item(key = "search") {
                    GlassTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = "ابحث بالاسم أو @اسم_المستخدم أو رقم الهاتف",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }

                item(key = "actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenNewGroup)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(colors.accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.GroupAdd, null, tint = Color.White)
                        }
                        Spacer(Modifier.width(14.dp))
                        Text("مجموعة جديدة", color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAddDialog = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(colors.accentSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.PersonAdd, null, tint = colors.accentLight)
                        }
                        Spacer(Modifier.width(14.dp))
                        Text("جهة اتصال جديدة", color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    }
                }

                if (settings.isSignedIn && query.isNotBlank()) {
                    item(key = "srv_header") {
                        SearchSectionTitle("نتائج البحث على الخادم")
                    }
                    if (loadingRemote) {
                        item(key = "srv_loading") {
                            Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = colors.accentLight, modifier = Modifier.size(28.dp))
                            }
                        }
                    } else if (remoteUsers.isEmpty()) {
                        item(key = "srv_empty") {
                            Text(
                                text = if (cleanQuery.length < 2) "اكتب حرفين على الأقل" else "لا توجد نتائج مطابقة",
                                color = colors.textMuted,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    } else {
                        items(remoteUsers, key = { "rem_${it.id}" }) { user ->
                            RemoteUserRow(user = user, onClick = { onSelectRemoteUser(user) })
                        }
                    }
                }

                item(key = "local_header") {
                    SearchSectionTitle("جهات الاتصال في دردشة ناصر")
                }

                items(localContacts, key = { it.id }) { contact ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenChat(contact) }
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChatAvatar(name = contact.name, avatarColorHex = contact.avatarColor, size = 46.dp, isOnline = contact.isOnline)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(contact.name, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp)
                            Text(contact.about, color = colors.textSecondary, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = colors.topBar,
            title = { Text("إضافة جهة اتصال", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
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
                        value = newPhone,
                        onValueChange = { newPhone = it },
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
                        AvatarPalette.forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(hex))
                                    .border(if (selectedColor == hex) 2.5.dp else 0.dp, Color.White, CircleShape)
                                    .clickable { selectedColor = hex }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newName.isNotBlank()) {
                            onCreateLocalContact(newName, newPhone, selectedColor)
                            showAddDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                ) {
                    Text("بدء المحادثة", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("إلغاء", color = colors.textSecondary)
                }
            },
        )
    }
}

@Composable
private fun SearchSectionTitle(title: String) {
    val colors = LocalNasserColors.current
    Text(
        text = title,
        color = colors.accentLight,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
private fun RemoteUserRow(user: RemoteUser, onClick: () -> Unit) {
    val colors = LocalNasserColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChatAvatar(name = user.name, avatarColorHex = user.avatarColor, size = 46.dp, isOnline = user.online)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(user.name, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp)
            if (user.username.isNotBlank()) {
                Text("@${user.username}", color = colors.accentLight, fontSize = 13.sp)
            }
            if (user.phone.isNotBlank()) {
                Text(user.phone, color = colors.textSecondary, fontSize = 13.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewGroupScreen(
    contacts: List<ChatEntity>,
    onBack: () -> Unit,
    onCreateGroup: (String, List<String>, String) -> Unit,
) {
    val colors = LocalNasserColors.current
    var groupName by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedColor by remember { mutableStateOf("#7C3AED") }

    Box(modifier = Modifier.fillMaxSize()) {
        AuroraBackground()
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    modifier = Modifier.glassHeader(colors),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = colors.topBarContent,
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = colors.topBarContent)
                        }
                    },
                    title = { Text("مجموعة جديدة", fontWeight = FontWeight.Bold) },
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        if (groupName.isNotBlank()) {
                            onCreateGroup(groupName, selectedIds.toList(), selectedColor)
                        }
                    },
                    containerColor = colors.accent,
                    contentColor = Color.White,
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = "إنشاء")
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp),
            ) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = { Text("اسم المجموعة", color = colors.textSecondary) },
                    placeholder = { Text("مثال: أصدقاء الجامعة", color = colors.textMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accentLight,
                        unfocusedBorderColor = colors.divider,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("لون المجموعة:", color = colors.textSecondary, fontSize = 13.sp)
                    AvatarPalette.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(hex))
                                .border(if (selectedColor == hex) 2.5.dp else 0.dp, Color.White, CircleShape)
                                .clickable { selectedColor = hex }
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "اختر الأعضاء (${selectedIds.size})",
                    color = colors.accentLight,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(contacts.filter { !it.isGroup && !it.isLocked }, key = { it.id }) { contact ->
                        val checked = selectedIds.contains(contact.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedIds = if (checked) selectedIds - contact.id else selectedIds + contact.id
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ChatAvatar(name = contact.name, avatarColorHex = contact.avatarColor, size = 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(contact.name, color = colors.textPrimary, fontSize = 15.5.sp, modifier = Modifier.weight(1f))
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedIds = if (checked) selectedIds - contact.id else selectedIds + contact.id
                                },
                                colors = CheckboxDefaults.colors(checkedColor = colors.accent),
                            )
                        }
                    }
                }
            }
        }
    }
}
