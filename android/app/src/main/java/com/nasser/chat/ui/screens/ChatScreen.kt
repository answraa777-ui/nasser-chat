package com.nasser.chat.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.nasser.chat.data.local.*
import com.nasser.chat.media.AudioPlaybackState
import com.nasser.chat.media.VoiceRecorder
import com.nasser.chat.ui.components.*
import com.nasser.chat.ui.theme.LocalNasserColors
import com.nasser.chat.ui.theme.WallpaperPreset
import com.nasser.chat.util.TimeFormatters
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

private val QuickReactions = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")

// Insert text at the caret, replacing any selected text.
private fun TextFieldValue.insertAtCursor(insert: String): TextFieldValue {
    val start = selection.min
    val end = selection.max
    val newText = text.substring(0, start) + insert + text.substring(end)
    return TextFieldValue(text = newText, selection = TextRange(start + insert.length))
}

// Delete the selected text, or the character (code point) before the caret.
private fun TextFieldValue.deleteBeforeCursor(): TextFieldValue {
    val start = selection.min
    val end = selection.max
    if (start != end) {
        return TextFieldValue(text = text.removeRange(start, end), selection = TextRange(start))
    }
    if (start == 0) return this
    val previous = Character.offsetByCodePoints(text, start, -1)
    return TextFieldValue(text = text.removeRange(previous, start), selection = TextRange(previous))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    chat: ChatEntity,
    allChats: List<ChatEntity>,
    messages: List<MessageEntity>,
    settings: AppSettings,
    typingText: String?,
    audioPlayback: AudioPlaybackState,
    voiceRecorder: VoiceRecorder,
    onBack: () -> Unit,
    onSendText: (String, MessageEntity?) -> Unit,
    onSendImage: (Uri, String, MessageEntity?) -> Unit,
    onSendVoice: (File, Long, MessageEntity?) -> Unit,
    onTypingChange: (Boolean) -> Unit,
    onToggleAudio: (String, String) -> Unit,
    onCycleAudioSpeed: () -> Unit,
    onReactMessage: (String, String) -> Unit,
    onToggleStar: (String) -> Unit,
    onDeleteMessage: (String, Boolean) -> Unit,
    onForwardMessage: (MessageEntity, String) -> Unit,
    onStartCall: (CallType) -> Unit,
    onToggleLockChat: () -> Unit,
    onToggleMuteChat: () -> Unit,
    onClearChat: () -> Unit,
    onChangeWallpaper: (String) -> Unit,
) {
    val colors = LocalNasserColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var inputValue by remember { mutableStateOf(TextFieldValue()) }
    var replyingTo by remember { mutableStateOf<MessageEntity?>(null) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showWallpaperDialog by remember { mutableStateOf(false) }
    var showContactInfoDialog by remember { mutableStateOf(false) }

    // Search inside chat
    var isSearching by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchMatchIdx by remember { mutableIntStateOf(0) }

    // Message action dialogs
    var selectedMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var forwardingMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var viewingImageMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var pendingCaptionUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCaptionText by remember { mutableStateOf("") }

    // Voice recording state
    var isRecording by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var recordingBars by remember { mutableStateOf<List<Float>>(emptyList()) }

    // Camera temp URI
    var cameraTempUri by remember { mutableStateOf<Uri?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingCaptionUri = uri
            pendingCaptionText = ""
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = cameraTempUri
        if (success && uri != null) {
            pendingCaptionUri = uri
            pendingCaptionText = ""
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val file = File(context.cacheDir, "cam_${UUID.randomUUID()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            cameraTempUri = uri
            cameraLauncher.launch(uri)
        } else {
            Toast.makeText(context, "يرجى السماح بصلاحية الكاميرا", Toast.LENGTH_SHORT).show()
        }
    }

    fun startRealVoiceRecording() {
        val started = voiceRecorder.startRecording()
        if (started != null) {
            isRecording = true
            recordingSeconds = 0
            recordingBars = emptyList()
        } else {
            Toast.makeText(context, "تعذر بدء التسجيل الصوتي", Toast.LENGTH_SHORT).show()
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startRealVoiceRecording()
        } else {
            Toast.makeText(context, "يرجى السماح بصلاحية الميكروفون للتسجيل", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            var tick = 0
            while (isRecording) {
                delay(200)
                tick++
                if (tick % 5 == 0) recordingSeconds++
                val amp = voiceRecorder.getMaxAmplitudeNormalized()
                recordingBars = (recordingBars + amp).takeLast(28)
            }
        }
    }

    // Auto scroll when messages count increases
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    // Typing indicator: announce typing while the text changes, and stop 2s after the last change.
    LaunchedEffect(inputValue.text) {
        if (inputValue.text.isNotEmpty()) {
            onTypingChange(true)
            delay(2000)
        }
        onTypingChange(false)
    }
    DisposableEffect(Unit) {
        onDispose { onTypingChange(false) }
    }

    // Keep the newest message in view when the keyboard opens.
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    LaunchedEffect(imeVisible) {
        if (imeVisible && messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val searchMatches = remember(messages, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else messages.mapIndexedNotNull { idx, m ->
            if (!m.isDeletedForEveryone && m.text.lowercase().contains(q)) idx else null
        }
    }

    fun openCamera() {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            val file = File(context.cacheDir, "cam_${UUID.randomUUID()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            cameraTempUri = uri
            cameraLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        // The bottom composer handles the keyboard and nav bar itself, so the
        // Scaffold must not add its own bottom inset.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (isSearching) {
                TopAppBar(
                    modifier = Modifier.glassHeader(colors),
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    navigationIcon = {
                        IconButton(onClick = {
                            isSearching = false
                            searchQuery = ""
                        }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = colors.topBarContent)
                        }
                    },
                    title = {
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                searchMatchIdx = 0
                            },
                            singleLine = true,
                            textStyle = TextStyle(color = colors.topBarContent, fontSize = 16.sp),
                            cursorBrush = SolidColor(colors.accentLight),
                            decorationBox = { inner ->
                                if (searchQuery.isEmpty()) {
                                    Text("ابحث في المحادثة...", color = colors.textMuted, fontSize = 15.sp)
                                }
                                inner()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    actions = {
                        if (searchMatches.isNotEmpty()) {
                            Text(
                                text = "${searchMatchIdx + 1}/${searchMatches.size}",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                            )
                            IconButton(onClick = {
                                searchMatchIdx = (searchMatchIdx + 1) % searchMatches.size
                                scope.launch { listState.animateScrollToItem(searchMatches[searchMatchIdx]) }
                            }) {
                                Icon(Icons.Rounded.KeyboardArrowUp, null, tint = colors.topBarContent)
                            }
                            IconButton(onClick = {
                                searchMatchIdx = if (searchMatchIdx == 0) searchMatches.lastIndex else searchMatchIdx - 1
                                scope.launch { listState.animateScrollToItem(searchMatches[searchMatchIdx]) }
                            }) {
                                Icon(Icons.Rounded.KeyboardArrowDown, null, tint = colors.topBarContent)
                            }
                        }
                    },
                )
            } else {
                TopAppBar(
                    modifier = Modifier.glassHeader(colors),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = colors.topBarContent,
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "رجوع",
                                tint = colors.topBarContent,
                            )
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showContactInfoDialog = true },
                        ) {
                            ChatAvatar(
                                name = chat.name,
                                avatarColorHex = chat.avatarColor,
                                size = 38.dp,
                                isGroup = chat.isGroup,
                                isOnline = chat.isOnline,
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = chat.name,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = colors.topBarContent,
                                )
                                val subtitle = when {
                                    typingText != null -> typingText
                                    chat.isGroup -> "${chat.participantCount} مشاركين"
                                    else -> TimeFormatters.formatLastSeen(
                                        lastSeen = chat.lastSeen,
                                        isOnline = chat.isOnline,
                                        hidePrivacy = settings.hideLastSeen == LastSeenVisibility.NOBODY.id,
                                    )
                                }
                                if (subtitle.isNotBlank()) {
                                    Text(
                                        text = subtitle,
                                        fontSize = 12.sp,
                                        color = if (typingText != null) colors.accentLight else colors.topBarContent.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { onStartCall(CallType.VIDEO) }) {
                            Icon(Icons.Rounded.Videocam, contentDescription = "مكالمة فيديو", tint = colors.topBarContent)
                        }
                        IconButton(onClick = { onStartCall(CallType.VOICE) }) {
                            Icon(Icons.Rounded.Call, contentDescription = "مكالمة صوتية", tint = colors.topBarContent)
                        }
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "المزيد", tint = colors.topBarContent)
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                                containerColor = colors.surfaceCard,
                            ) {
                                DropdownMenuItem(
                                    text = { Text("معلومات جهة الاتصال", color = colors.textPrimary) },
                                    onClick = {
                                        showMenu = false
                                        showContactInfoDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("البحث في المحادثة", color = colors.textPrimary) },
                                    onClick = {
                                        showMenu = false
                                        isSearching = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (chat.isLocked) "فتح قفل المحادثة" else "قفل المحادثة",
                                            color = colors.textPrimary,
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        onToggleLockChat()
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (chat.isMuted) "إلغاء كتم الإشعارات" else "كتم الإشعارات",
                                            color = colors.textPrimary,
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        onToggleMuteChat()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("تغيير خلفية الدردشة", color = colors.textPrimary) },
                                    onClick = {
                                        showMenu = false
                                        showWallpaperDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("مسح محتوى الدردشة", color = colors.missedCall) },
                                    onClick = {
                                        showMenu = false
                                        onClearChat()
                                    },
                                )
                            }
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            // The wallpaper fills the whole screen, behind the glass top bar.
            WhatsAppWallpaperBackground(presetId = settings.wallpaperPreset)

            // The column is padded by the top bar at the top, and at the bottom by
            // the keyboard (IME) or the navigation bar, whichever is taller. This
            // lifts the reply banner, composer and emoji panel above the keyboard.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
            ) {
                // Messages list
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(messages.size, key = { messages[it].id }) { index ->
                        val msg = messages[index]
                        val prev = messages.getOrNull(index - 1)
                        val showDateDivider = prev == null || !TimeFormatters.isSameDay(prev.timestamp, msg.timestamp)
                        val isFirstInBurst = prev == null || prev.isFromMe != msg.isFromMe || showDateDivider
                        val isSearchHighlighted = searchQuery.isNotBlank() &&
                            !msg.isDeletedForEveryone &&
                            msg.text.lowercase().contains(searchQuery.trim().lowercase())

                        if (showDateDivider) {
                            DateDividerPill(TimeFormatters.formatDateDivider(msg.timestamp))
                        }

                        if (msg.type == MessageType.SYSTEM.name) {
                            SystemMessagePill(msg.text)
                        } else {
                            WhatsAppMessageBubble(
                                message = msg,
                                isGroup = chat.isGroup,
                                isFirstInBurst = isFirstInBurst,
                                isHighlighted = isSearchHighlighted,
                                fontScale = settings.fontScale,
                                audioPlayback = audioPlayback,
                                onSwipeToReply = { replyingTo = msg },
                                onLongPress = { selectedMessage = msg },
                                onImageClick = { viewingImageMessage = msg },
                                onAudioPlayToggle = {
                                    msg.mediaUri?.let { uri -> onToggleAudio(msg.id, uri) }
                                },
                                onAudioSpeedCycle = onCycleAudioSpeed,
                                onReplyQuoteClick = { targetId ->
                                    val targetIdx = messages.indexOfFirst { it.id == targetId }
                                    if (targetIdx >= 0) {
                                        scope.launch { listState.animateScrollToItem(targetIdx) }
                                    }
                                },
                            )
                        }
                    }
                }

                // Reply preview banner
                AnimatedVisibility(visible = replyingTo != null) {
                    replyingTo?.let { reply ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .glassHeader(colors)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(colors.accentLight)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (reply.isFromMe) "أنت" else reply.senderName,
                                    color = colors.accentLight,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                )
                                Text(
                                    text = when (reply.type) {
                                        MessageType.IMAGE.name -> "📷 صورة"
                                        MessageType.AUDIO.name -> "🎤 رسالة صوتية"
                                        else -> reply.text
                                    },
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { replyingTo = null }) {
                                Icon(Icons.Rounded.Close, contentDescription = "إلغاء الرد", tint = colors.textMuted)
                            }
                        }
                    }
                }

                // Composer bar OR Active Voice Recording bar
                if (isRecording) {
                    VoiceRecordingBar(
                        seconds = recordingSeconds,
                        bars = recordingBars,
                        onCancel = {
                            voiceRecorder.cancelRecording()
                            isRecording = false
                        },
                        onSend = {
                            val result = voiceRecorder.stopRecording()
                            isRecording = false
                            if (result != null) {
                                onSendVoice(result.first, result.second, replyingTo)
                                replyingTo = null
                            }
                        },
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .glassSurface(isDark = colors.isDark, shape = RoundedCornerShape(26.dp))
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    if (showEmojiPicker) {
                                        // Back to typing: hide the panel and bring the keyboard up.
                                        showEmojiPicker = false
                                        focusRequester.requestFocus()
                                        keyboardController?.show()
                                    } else {
                                        // Show the panel: close the keyboard first.
                                        showEmojiPicker = true
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                    }
                                },
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    imageVector = if (showEmojiPicker) Icons.Rounded.Keyboard else Icons.Rounded.SentimentSatisfiedAlt,
                                    contentDescription = "الرموز التعبيرية",
                                    tint = colors.textSecondary,
                                )
                            }

                            BasicTextField(
                                value = inputValue,
                                onValueChange = { inputValue = it },
                                textStyle = TextStyle(
                                    color = colors.textPrimary,
                                    fontSize = 16.sp,
                                ),
                                cursorBrush = SolidColor(colors.accentLight),
                                maxLines = 5,
                                decorationBox = { inner ->
                                    Box(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (inputValue.text.isEmpty()) {
                                            Text(
                                                text = "مراسلة",
                                                color = colors.textMuted,
                                                fontSize = 16.sp,
                                            )
                                        }
                                        inner()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(focusRequester)
                                    .onFocusChanged { if (it.isFocused) showEmojiPicker = false },
                            )

                            IconButton(
                                onClick = { showAttachSheet = true },
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AttachFile,
                                    contentDescription = "إرفاق",
                                    tint = colors.textSecondary,
                                )
                            }

                            if (inputValue.text.isEmpty()) {
                                IconButton(
                                    onClick = { openCamera() },
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoCamera,
                                        contentDescription = "كاميرا",
                                        tint = colors.textSecondary,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.width(6.dp))

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(colors.accent)
                                .clickable {
                                    if (inputValue.text.isNotBlank()) {
                                        onSendText(inputValue.text, replyingTo)
                                        inputValue = TextFieldValue()
                                        replyingTo = null
                                        onTypingChange(false)
                                    } else {
                                        val hasAudio = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasAudio) {
                                            startRealVoiceRecording()
                                        } else {
                                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (inputValue.text.isNotBlank()) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.Mic,
                                contentDescription = if (inputValue.text.isNotBlank()) "إرسال" else "تسجيل صوتي",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = showEmojiPicker && !isRecording) {
                    WhatsAppEmojiPicker(
                        onEmojiClick = { emoji -> inputValue = inputValue.insertAtCursor(emoji) },
                        onBackspaceClick = { inputValue = inputValue.deleteBeforeCursor() },
                    )
                }
            }
        }
    }

    // Attachment sheet
    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            containerColor = colors.topBar,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                AttachmentOptionItem(
                    icon = Icons.Rounded.PhotoLibrary,
                    label = "المعرض",
                    circleColor = Color(0xFF9333EA),
                ) {
                    showAttachSheet = false
                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                AttachmentOptionItem(
                    icon = Icons.Rounded.PhotoCamera,
                    label = "الكاميرا",
                    circleColor = Color(0xFFEC4899),
                ) {
                    showAttachSheet = false
                    openCamera()
                }
                AttachmentOptionItem(
                    icon = Icons.Rounded.Mic,
                    label = "تسجيل صوتي",
                    circleColor = Color(0xFF0EA5E9),
                ) {
                    showAttachSheet = false
                    val hasAudio = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasAudio) startRealVoiceRecording()
                    else audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
                AttachmentOptionItem(
                    icon = Icons.Rounded.LocationOn,
                    label = "موقعي",
                    circleColor = Color(0xFF10B981),
                ) {
                    showAttachSheet = false
                    onSendText("📍 موقعي الحالي (مشاركة موقع عبر دردشة ناصر)", replyingTo)
                    replyingTo = null
                }
            }
        }
    }

    // Long press message actions sheet
    selectedMessage?.let { msg ->
        ModalBottomSheet(
            onDismissRequest = { selectedMessage = null },
            containerColor = colors.topBar,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    QuickReactions.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceCard)
                                .clickable {
                                    onReactMessage(msg.id, emoji)
                                    selectedMessage = null
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(emoji, fontSize = 22.sp)
                        }
                    }
                }
                HorizontalDivider(color = colors.divider)
                MessageActionRow(Icons.AutoMirrored.Rounded.Reply, "رد") {
                    replyingTo = msg
                    selectedMessage = null
                }
                if (msg.text.isNotBlank() && !msg.isDeletedForEveryone) {
                    MessageActionRow(Icons.Rounded.ContentCopy, "نسخ النص") {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("message", msg.text))
                        Toast.makeText(context, "تم النسخ", Toast.LENGTH_SHORT).show()
                        selectedMessage = null
                    }
                }
                MessageActionRow(
                    if (msg.isStarred) Icons.Rounded.StarOutline else Icons.Rounded.Star,
                    if (msg.isStarred) "إزالة النجمة" else "تمييز بنجمة",
                ) {
                    onToggleStar(msg.id)
                    selectedMessage = null
                }
                if (!msg.isDeletedForEveryone) {
                    MessageActionRow(Icons.AutoMirrored.Rounded.Forward, "إعادة توجيه") {
                        forwardingMessage = msg
                        selectedMessage = null
                    }
                }
                MessageActionRow(Icons.Rounded.DeleteOutline, "حذف لدي", colors.missedCall) {
                    onDeleteMessage(msg.id, false)
                    selectedMessage = null
                }
                if (msg.isFromMe && !msg.isDeletedForEveryone) {
                    MessageActionRow(Icons.Rounded.DeleteForever, "حذف لدى الجميع", colors.missedCall) {
                        onDeleteMessage(msg.id, true)
                        selectedMessage = null
                    }
                }
            }
        }
    }

    // Forward target chat chooser
    forwardingMessage?.let { msgToForward ->
        ModalBottomSheet(
            onDismissRequest = { forwardingMessage = null },
            containerColor = colors.topBar,
        ) {
            Text(
                text = "إعادة توجيه إلى...",
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                items(allChats.filter { !it.isLocked }, key = { it.id }) { target ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onForwardMessage(msgToForward, target.id)
                                forwardingMessage = null
                                Toast.makeText(context, "تمت إعادة التوجيه إلى ${target.name}", Toast.LENGTH_SHORT).show()
                            }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChatAvatar(name = target.name, avatarColorHex = target.avatarColor, size = 40.dp, isGroup = target.isGroup)
                        Spacer(Modifier.width(12.dp))
                        Text(target.name, color = colors.textPrimary, fontSize = 15.sp)
                    }
                }
            }
        }
    }

    // Pending image caption dialog
    pendingCaptionUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingCaptionUri = null },
            containerColor = colors.topBar,
            title = { Text("إرسال صورة", color = colors.textPrimary) },
            text = {
                Column {
                    AsyncImage(
                        model = uri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(14.dp)),
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = pendingCaptionText,
                        onValueChange = { pendingCaptionText = it },
                        placeholder = { Text("أضف تعليقاً (اختياري)...", color = colors.textMuted) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedBorderColor = colors.accentLight,
                            unfocusedBorderColor = colors.divider,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSendImage(uri, pendingCaptionText, replyingTo)
                        pendingCaptionUri = null
                        replyingTo = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                ) {
                    Text("إرسال", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCaptionUri = null }) {
                    Text("إلغاء", color = colors.textSecondary)
                }
            },
        )
    }

    // Full screen image viewer
    viewingImageMessage?.let { imgMsg ->
        imgMsg.mediaUri?.let { uri ->
            FullScreenImageDialog(
                imageUri = uri,
                senderName = if (imgMsg.isFromMe) "أنت" else imgMsg.senderName,
                caption = imgMsg.text,
                onDismiss = { viewingImageMessage = null },
            )
        }
    }

    // Wallpaper picker dialog
    if (showWallpaperDialog) {
        AlertDialog(
            onDismissRequest = { showWallpaperDialog = false },
            containerColor = colors.topBar,
            title = { Text("اختر خلفية المحادثة", color = colors.textPrimary) },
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
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(preset.darkBg)
                                    .border(2.dp, preset.darkPattern, CircleShape)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(preset.titleAr, color = colors.textPrimary, modifier = Modifier.weight(1f))
                            if (selected) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = colors.accentLight)
                            }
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

    // Contact info dialog
    if (showContactInfoDialog) {
        AlertDialog(
            onDismissRequest = { showContactInfoDialog = false },
            containerColor = colors.topBar,
            title = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ChatAvatar(name = chat.name, avatarColorHex = chat.avatarColor, size = 72.dp, isGroup = chat.isGroup)
                    Spacer(Modifier.height(10.dp))
                    Text(chat.name, color = colors.textPrimary, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (chat.phone.isNotBlank()) {
                        Text("الهاتف: ${chat.phone}", color = colors.textSecondary, fontSize = 14.sp)
                    }
                    Text("الخبر: ${chat.about}", color = colors.textSecondary, fontSize = 14.sp)
                    Text(
                        text = if (chat.isLocked) "حالة الخصوصية: محادثة مقفلة 🔒" else "حالة الخصوصية: محمية داخل دردشة ناصر",
                        color = colors.accentLight,
                        fontSize = 13.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showContactInfoDialog = false }) {
                    Text("حسناً", color = colors.accentLight)
                }
            },
        )
    }
}

@Composable
private fun AttachmentOptionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    circleColor: Color,
    onClick: () -> Unit,
) {
    val colors = LocalNasserColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(circleColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = colors.textPrimary, fontSize = 12.sp)
    }
}

@Composable
private fun MessageActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    val colors = LocalNasserColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint ?: colors.accentLight)
        Spacer(Modifier.width(16.dp))
        Text(label, color = tint ?: colors.textPrimary, fontSize = 15.sp)
    }
}

@Composable
private fun VoiceRecordingBar(
    seconds: Int,
    bars: List<Float>,
    onCancel: () -> Unit,
    onSend: () -> Unit,
) {
    val colors = LocalNasserColors.current
    val pulse = rememberInfiniteTransition(label = "recPulse")
    val alpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
        label = "dotAlpha",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glassHeader(colors)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onCancel) {
            Icon(Icons.Rounded.Delete, contentDescription = "إلغاء", tint = colors.missedCall)
        }
        Box(
            modifier = Modifier
                .size(10.dp)
                .alpha(alpha)
                .clip(CircleShape)
                .background(colors.missedCall)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = TimeFormatters.formatDuration(seconds),
            color = colors.textPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
        )
        Spacer(Modifier.width(12.dp))
        Row(
            modifier = Modifier
                .weight(1f)
                .height(28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val displayBars = if (bars.isEmpty()) List(16) { 0.2f } else bars
            displayBars.forEach { h ->
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height((6 + h * 20).dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.accentLight)
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(colors.accent)
                .clickable(onClick = onSend),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "إرسال الصوت", tint = Color.White)
        }
    }
}

@Composable
private fun DateDividerPill(label: String) {
    val colors = LocalNasserColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceCard.copy(alpha = 0.88f))
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Text(text = label, color = colors.textSecondary, fontSize = 12.sp)
        }
    }
}

@Composable
private fun SystemMessagePill(text: String) {
    val colors = LocalNasserColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(colors.accentSoft.copy(alpha = 0.72f))
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Text(text = text, color = colors.accentLight, fontSize = 12.5.sp)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WhatsAppMessageBubble(
    message: MessageEntity,
    isGroup: Boolean,
    isFirstInBurst: Boolean,
    isHighlighted: Boolean,
    fontScale: Float,
    audioPlayback: AudioPlaybackState,
    onSwipeToReply: () -> Unit,
    onLongPress: () -> Unit,
    onImageClick: () -> Unit,
    onAudioPlayToggle: () -> Unit,
    onAudioSpeedCycle: () -> Unit,
    onReplyQuoteClick: (String) -> Unit,
) {
    val colors = LocalNasserColors.current
    val haptic = LocalHapticFeedback.current
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var triggeredSwipe by remember { mutableStateOf(false) }

    val bubbleBg = when {
        isHighlighted -> colors.accent
        message.isFromMe -> colors.outgoingBubble
        else -> colors.incomingBubble
    }
    val bubbleText = if (message.isFromMe) colors.outgoingBubbleText else colors.incomingBubbleText
    val bubbleShape = if (message.isFromMe) {
        RoundedCornerShape(
            topStart = if (isFirstInBurst) 4.dp else 16.dp,
            topEnd = 16.dp,
            bottomStart = 16.dp,
            bottomEnd = 16.dp,
        )
    } else {
        RoundedCornerShape(
            topStart = 16.dp,
            topEnd = if (isFirstInBurst) 4.dp else 16.dp,
            bottomStart = 16.dp,
            bottomEnd = 16.dp,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (isFirstInBurst) 4.dp else 1.dp)
            .pointerInput(message.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        dragOffset = 0f
                        triggeredSwipe = false
                    },
                    onDragCancel = {
                        dragOffset = 0f
                        triggeredSwipe = false
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        val next = (dragOffset + dragAmount).coerceIn(-120f, 120f)
                        dragOffset = next
                        if (!triggeredSwipe && kotlin.math.abs(next) > 72f) {
                            triggeredSwipe = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSwipeToReply()
                        }
                    },
                )
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(dragOffset.roundToInt(), 0) },
            horizontalArrangement = if (message.isFromMe) Arrangement.Start else Arrangement.End,
        ) {
            Column(
                horizontalAlignment = if (message.isFromMe) Alignment.Start else Alignment.End,
            ) {
                Surface(
                    shape = bubbleShape,
                    color = bubbleBg,
                    border = BorderStroke(
                        0.6.dp,
                        if (message.isFromMe) colors.outgoingBubbleBorder else colors.incomingBubbleBorder
                    ),
                    modifier = Modifier
                        .widthIn(min = 90.dp, max = 295.dp)
                        .combinedClickable(
                            onClick = {
                                if (message.type == MessageType.IMAGE.name && !message.isDeletedForEveryone) {
                                    onImageClick()
                                }
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPress()
                            },
                        ),
                ) {
                    Column(
                        modifier = Modifier.padding(
                            horizontal = if (message.type == MessageType.IMAGE.name) 6.dp else 11.dp,
                            vertical = if (message.type == MessageType.IMAGE.name) 6.dp else 7.dp,
                        )
                    ) {
                        if (isGroup && !message.isFromMe) {
                            Text(
                                text = message.senderName,
                                color = colors.accentLight,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                modifier = Modifier.padding(bottom = 2.dp),
                            )
                        }

                        // Quoted reply box
                        if (!message.isDeletedForEveryone && message.replyToText != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black.copy(alpha = 0.22f))
                                    .clickable {
                                        message.replyToMessageId?.let(onReplyQuoteClick)
                                    }
                                    .padding(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(30.dp)
                                        .background(colors.accentLight, RoundedCornerShape(2.dp))
                                )
                                Spacer(Modifier.width(7.dp))
                                Column {
                                    Text(
                                        text = message.replyToSenderName ?: "رسالة",
                                        color = colors.accentLight,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = message.replyToText,
                                        color = bubbleText.copy(alpha = 0.78f),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        if (message.isDeletedForEveryone) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Block,
                                    contentDescription = null,
                                    tint = bubbleText.copy(alpha = 0.6f),
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "تم حذف هذه الرسالة",
                                    color = bubbleText.copy(alpha = 0.65f),
                                    fontStyle = FontStyle.Italic,
                                    fontSize = (14.5f * fontScale).sp,
                                )
                            }
                        } else {
                            when (message.type) {
                                MessageType.IMAGE.name -> {
                                    message.mediaUri?.let { uri ->
                                        AsyncImage(
                                            model = uri,
                                            contentDescription = message.text,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 160.dp, max = 240.dp)
                                                .clip(RoundedCornerShape(12.dp)),
                                        )
                                    }
                                    if (message.text.isNotBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = message.text,
                                            color = bubbleText,
                                            fontSize = (15f * fontScale).sp,
                                            modifier = Modifier.padding(horizontal = 4.dp),
                                        )
                                    }
                                }
                                MessageType.AUDIO.name -> {
                                    val isThisActive = audioPlayback.activeMessageId == message.id
                                    val isPlaying = isThisActive && audioPlayback.isPlaying
                                    val progress = if (isThisActive) audioPlayback.progress else 0f
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .width(235.dp)
                                            .padding(vertical = 2.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(colors.accent)
                                                .clickable(onClick = onAudioPlayToggle),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = "تشغيل",
                                                tint = Color.White,
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(22.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                val sampleWave = remember(message.id) {
                                                    List(22) { idx -> 0.25f + ((idx * 17 + message.id.hashCode().and(0xFF)) % 75) / 100f }
                                                }
                                                sampleWave.forEachIndexed { idx, amp ->
                                                    val barProgress = idx.toFloat() / sampleWave.size
                                                    val activeBar = barProgress <= progress
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height((4 + amp * 16).dp)
                                                            .clip(RoundedCornerShape(2.dp))
                                                            .background(
                                                                if (activeBar) colors.readTick
                                                                else bubbleText.copy(alpha = 0.35f)
                                                            )
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.height(3.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = TimeFormatters.formatDurationMs(
                                                        if (isThisActive && audioPlayback.currentPositionMs > 0)
                                                            audioPlayback.currentPositionMs
                                                        else message.audioDurationMs
                                                    ),
                                                    color = bubbleText.copy(alpha = 0.72f),
                                                    fontSize = 11.sp,
                                                )
                                                if (isThisActive) {
                                                    Text(
                                                        text = "${audioPlayback.speed}x",
                                                        color = colors.accentLight,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.sp,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(Color.Black.copy(alpha = 0.25f))
                                                            .clickable(onClick = onAudioSpeedCycle)
                                                            .padding(horizontal = 6.dp, vertical = 1.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                else -> {
                                    Text(
                                        text = message.text,
                                        color = bubbleText,
                                        fontSize = (15.5f * fontScale).sp,
                                        lineHeight = (21f * fontScale).sp,
                                    )
                                }
                            }
                        }

                        // Timestamp & status ticks
                        Row(
                            modifier = Modifier
                                .align(Alignment.End)
                                .padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (message.isStarred) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = null,
                                    tint = colors.accentLight,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                            Text(
                                text = TimeFormatters.formatMessageTime(message.timestamp),
                                color = bubbleText.copy(alpha = 0.65f),
                                fontSize = 10.5.sp,
                            )
                            if (message.isFromMe) {
                                MessageStatusTicks(status = message.status, size = 15.dp)
                            }
                        }
                    }
                }

                if (message.reactionsSummary.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .offset(y = (-6).dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.elevatedSurface)
                            .border(1.dp, colors.divider, RoundedCornerShape(12.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = message.reactionsSummary,
                            fontSize = 12.sp,
                            color = colors.textPrimary,
                        )
                    }
                }
            }
        }
    }
}
