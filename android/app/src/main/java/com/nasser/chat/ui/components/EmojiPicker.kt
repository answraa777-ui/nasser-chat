package com.nasser.chat.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nasser.chat.ui.theme.LocalNasserColors

private val EmojiCategories = listOf(
    "الأكثر" to listOf(
        "😀", "😂", "🥰", "😍", "😘", "😊", "🤗", "😎",
        "🥳", "🤩", "🤔", "😴", "😭", "😡", "🙏", "👍",
        "👏", "🔥", "✨", "💜", "❤️", "💯", "🌹", "🎉",
    ),
    "وجوه" to listOf(
        "😄", "😁", "😆", "😅", "🤣", "🙂", "😉", "😌",
        "😋", "😛", "😜", "🤪", "🤨", "🧐", "🤓", "😕",
        "😟", "🙁", "😮", "😯", "😲", "😳", "🥺", "😢",
    ),
    "إيماءات" to listOf(
        "👋", "🤚", "🖐️", "✋", "👌", "🤌", "✌️", "🤞",
        "🤙", "👉", "👈", "👆", "👇", "☝️", "👍", "👎",
        "✊", "👊", "🤝", "🙏", "💪", "🫶", "🤲", "🫡",
    ),
    "رموز" to listOf(
        "💜", "❤️", "🧡", "💛", "💚", "💙", "🖤", "🤍",
        "💔", "❤️‍🔥", "💕", "✨", "⭐", "🌟", "🌙", "☀️",
        "🔥", "🎉", "🎁", "🎈", "🌹", "☕", "🎧", "🔒",
    ),
)

@Composable
fun WhatsAppEmojiPicker(
    onEmojiClick: (String) -> Unit,
    onBackspaceClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNasserColors.current
    var selectedTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(250.dp)
            .background(colors.topBar)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.bottomBar)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                EmojiCategories.forEachIndexed { idx, (label, _) ->
                    val selected = idx == selectedTab
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) colors.accentSoft else colors.bottomBar)
                            .clickable { selectedTab = idx }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = label,
                            color = if (selected) colors.accentLight else colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
            IconButton(onClick = onBackspaceClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                    contentDescription = "مسح",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(8),
            contentPadding = PaddingValues(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(EmojiCategories[selectedTab].second) { emoji ->
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onEmojiClick(emoji) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = emoji, fontSize = 24.sp)
                }
            }
        }
    }
}
