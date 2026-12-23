package com.nasser.chat.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.nasser.chat.data.local.StatusEntity
import com.nasser.chat.ui.theme.LocalNasserColors
import com.nasser.chat.ui.theme.parseHexColor
import com.nasser.chat.util.TimeFormatters
import kotlinx.coroutines.delay

@Composable
fun FullScreenImageDialog(
    imageUri: String,
    senderName: String,
    caption: String,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AsyncImage(
                model = imageUri,
                contentDescription = caption,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "إغلاق",
                        tint = Color.White,
                    )
                }
                Text(
                    text = senderName,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                )
            }
            if (caption.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.65f))
                        .navigationBarsPadding()
                        .padding(16.dp),
                ) {
                    Text(
                        text = caption,
                        color = Color.White,
                        fontSize = 15.sp,
                    )
                }
            }
        }
    }
}

@Composable
fun StatusViewerDialog(
    statuses: List<StatusEntity>,
    startIndex: Int,
    onViewed: (String) -> Unit,
    onReply: (StatusEntity, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNasserColors.current
    var currentIndex by remember { mutableIntStateOf(startIndex.coerceIn(0, (statuses.size - 1).coerceAtLeast(0))) }
    var progress by remember { mutableFloatStateOf(0f) }
    var isPaused by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }

    val currentStatus = statuses.getOrNull(currentIndex) ?: run {
        onDismiss()
        return
    }

    LaunchedEffect(currentIndex) {
        progress = 0f
        onViewed(currentStatus.id)
        while (progress < 1f) {
            if (!isPaused && replyText.isEmpty()) {
                progress += 0.015f
            }
            delay(75)
        }
        if (currentIndex < statuses.lastIndex) {
            currentIndex++
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val bg = parseHexColor(currentStatus.backgroundColor, Color(0xFF4C1D95))
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (currentStatus.type == "IMAGE") Color.Black else bg)
                .pointerInput(currentIndex) {
                    detectTapGestures(
                        onLongPress = { isPaused = true },
                        onPress = {
                            tryAwaitRelease()
                            isPaused = false
                        },
                        onTap = { offset ->
                            if (offset.x < size.width / 3f) {
                                // In RTL, left tap advances forward
                                if (currentIndex < statuses.lastIndex) currentIndex++ else onDismiss()
                            } else if (offset.x > size.width * 2f / 3f) {
                                if (currentIndex > 0) currentIndex--
                            }
                        }
                    )
                }
        ) {
            if (currentStatus.type == "IMAGE" && currentStatus.mediaUri != null) {
                AsyncImage(
                    model = currentStatus.mediaUri,
                    contentDescription = currentStatus.text,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                if (currentStatus.text.isNotBlank()) {
                    Text(
                        text = currentStatus.text,
                        color = Color.White,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 96.dp, start = 24.dp, end = 24.dp)
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = currentStatus.text,
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        lineHeight = 36.sp,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                // Progress indicators
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    statuses.forEachIndexed { idx, _ ->
                        val p = when {
                            idx < currentIndex -> 1f
                            idx == currentIndex -> progress
                            else -> 0f
                        }
                        LinearProgressIndicator(
                            progress = { p },
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.35f),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "رجوع",
                            tint = Color.White,
                        )
                    }
                    ChatAvatar(
                        name = currentStatus.ownerName,
                        avatarColorHex = currentStatus.avatarColor,
                        size = 40.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = currentStatus.ownerName,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        )
                        Text(
                            text = TimeFormatters.formatMessageTime(currentStatus.createdAt),
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 12.sp,
                        )
                    }
                }
            }

            if (!currentStatus.isMine) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        placeholder = { Text("رد على الحالة...", color = Color.White.copy(alpha = 0.7f)) },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedContainerColor = Color.Black.copy(alpha = 0.5f),
                            unfocusedContainerColor = Color.Black.copy(alpha = 0.5f),
                            focusedBorderColor = colors.accentLight,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.4f),
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(colors.accent)
                            .let {
                                if (replyText.isNotBlank()) {
                                    it
                                } else it
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        IconButton(
                            onClick = {
                                if (replyText.isNotBlank()) {
                                    onReply(currentStatus, replyText.trim())
                                    replyText = ""
                                    onDismiss()
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "إرسال",
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}
