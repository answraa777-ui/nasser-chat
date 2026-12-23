package com.nasser.chat.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nasser.chat.data.local.CallType
import com.nasser.chat.data.remote.ServerEvent
import com.nasser.chat.ui.components.ChatAvatar
import com.nasser.chat.ui.theme.LocalNasserColors
import com.nasser.chat.ui.viewmodel.ActiveCallSession

@Composable
fun ActiveCallOverlay(
    session: ActiveCallSession,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onEndCall: () -> Unit,
) {
    val colors = LocalNasserColors.current
    val pulse = rememberInfiniteTransition(label = "callPulse")
    val ringScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 1.16f,
        animationSpec = infiniteRepeatable(tween(950), RepeatMode.Reverse),
        label = "ringScale",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF1A0B3B),
                        Color(0xFF0A0716),
                        Color(0xFF05050A),
                    )
                )
            )
            .systemBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top encrypted label
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = colors.accentLight,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (session.callType == CallType.VIDEO) "مكالمة فيديو • دردشة ناصر" else "مكالمة صوتية • دردشة ناصر",
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                )
            }

            // Center Avatar / Video placeholder
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) {
                    if (!session.isConnected) {
                        Box(
                            modifier = Modifier
                                .size(138.dp)
                                .scale(ringScale)
                                .clip(CircleShape)
                                .background(colors.accent.copy(alpha = 0.25f))
                        )
                    }
                    ChatAvatar(
                        name = session.chat.name,
                        avatarColorHex = session.chat.avatarColor,
                        size = 114.dp,
                        isGroup = session.chat.isGroup,
                    )
                }
                Spacer(Modifier.height(22.dp))
                Text(
                    text = session.chat.name,
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = session.statusLabel,
                    color = colors.accentLight,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (session.callType == CallType.VIDEO) {
                    Spacer(Modifier.height(18.dp))
                    Surface(
                        color = colors.surfaceCard.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (session.isCameraOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                contentDescription = null,
                                tint = colors.accentLight,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (session.isCameraOn) "الكاميرا قيد التشغيل" else "الكاميرا متوقفة",
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }

            // Bottom WhatsApp-style call control bar
            Surface(
                color = colors.topBar.copy(alpha = 0.95f),
                shape = RoundedCornerShape(32.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CallControlButton(
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        active = session.isSpeakerOn,
                        label = "مكبر",
                        onClick = onToggleSpeaker,
                    )
                    if (session.callType == CallType.VIDEO) {
                        CallControlButton(
                            icon = if (session.isCameraOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                            active = session.isCameraOn,
                            label = "الكاميرا",
                            onClick = onToggleCamera,
                        )
                    }
                    CallControlButton(
                        icon = if (session.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        active = session.isMuted,
                        label = "كتم",
                        onClick = onToggleMute,
                    )
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444))
                            .clickable(onClick = onEndCall),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "إنهاء المكالمة",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControlButton(
    icon: ImageVector,
    active: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    val colors = LocalNasserColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(if (active) Color.White else colors.elevatedSurface)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color(0xFF1A0B3B) else Color.White,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(label, color = colors.textSecondary, fontSize = 11.sp)
    }
}

@Composable
fun IncomingCallOverlay(
    incoming: ServerEvent.IncomingCall,
    onAccept: () -> Unit,
    onReject: () -> Unit,
) {
    val colors = LocalNasserColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xEE0B0816))
            .systemBarsPadding()
            .padding(28.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (incoming.callType == "VIDEO") "مكالمة فيديو واردة..." else "مكالمة صوتية واردة...",
                color = colors.accentLight,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ChatAvatar(
                    name = incoming.callerName,
                    avatarColorHex = incoming.callerAvatarColor,
                    size = 110.dp,
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    text = incoming.callerName,
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "عبر خادم دردشة ناصر",
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444))
                            .clickable(onClick = onReject),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.CallEnd, null, tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("رفض", color = Color.White)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF22C55E))
                            .clickable(onClick = onAccept),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Call, null, tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("رد", color = Color.White)
                }
            }
        }
    }
}
