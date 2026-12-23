package com.nasser.chat.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object TimeFormatters {
    private val arabicLocale = Locale("ar")

    fun formatChatListTime(timestamp: Long): String {
        val now = Calendar.getInstance()
        val msgCal = Calendar.getInstance().apply { timeInMillis = timestamp }

        return when {
            isSameDay(now, msgCal) -> SimpleDateFormat("h:mm a", arabicLocale).format(Date(timestamp))
            isYesterday(now, msgCal) -> "أمس"
            else -> SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).format(Date(timestamp))
        }
    }

    fun formatMessageTime(timestamp: Long): String {
        return SimpleDateFormat("h:mm a", arabicLocale).format(Date(timestamp))
    }

    fun formatDateDivider(timestamp: Long): String {
        val now = Calendar.getInstance()
        val msgCal = Calendar.getInstance().apply { timeInMillis = timestamp }
        return when {
            isSameDay(now, msgCal) -> "اليوم"
            isYesterday(now, msgCal) -> "أمس"
            else -> SimpleDateFormat("d MMMM yyyy", arabicLocale).format(Date(timestamp))
        }
    }

    fun formatLastSeen(lastSeen: Long, isOnline: Boolean, hidePrivacy: Boolean): String {
        if (hidePrivacy) return ""
        if (isOnline) return "متصل الآن"
        val now = Calendar.getInstance()
        val seenCal = Calendar.getInstance().apply { timeInMillis = lastSeen }
        val time = SimpleDateFormat("h:mm a", arabicLocale).format(Date(lastSeen))
        return when {
            isSameDay(now, seenCal) -> "آخر ظهور اليوم الساعة $time"
            isYesterday(now, seenCal) -> "آخر ظهور أمس الساعة $time"
            else -> {
                val date = SimpleDateFormat("dd/MM", Locale.ENGLISH).format(Date(lastSeen))
                "آخر ظهور $date الساعة $time"
            }
        }
    }

    fun formatDuration(seconds: Int): String {
        val mins = seconds / 60
        val secs = seconds % 60
        return String.format(Locale.ENGLISH, "%d:%02d", mins, secs)
    }

    fun formatDurationMs(ms: Long): String {
        val totalSec = (ms / 1000L).toInt().coerceAtLeast(0)
        return formatDuration(totalSec)
    }

    fun isSameDay(ts1: Long, ts2: Long): Boolean {
        val c1 = Calendar.getInstance().apply { timeInMillis = ts1 }
        val c2 = Calendar.getInstance().apply { timeInMillis = ts2 }
        return isSameDay(c1, c2)
    }

    private fun isSameDay(c1: Calendar, c2: Calendar): Boolean =
        c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
            c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)

    private fun isYesterday(now: Calendar, target: Calendar): Boolean {
        val y = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        return isSameDay(y, target)
    }
}
