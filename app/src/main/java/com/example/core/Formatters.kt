package com.example.core

import com.google.firebase.Timestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private val PT_BR = Locale.forLanguageTag("pt-BR")

fun formatBrl(cents: Long): String {
    val formatter = NumberFormat.getCurrencyInstance(PT_BR)
    return formatter.format(cents / 100.0)
}

fun formatTimeShort(timestamp: Timestamp?): String {
    val date = (timestamp ?: Timestamp.now()).toDate()
    return SimpleDateFormat("HH:mm", PT_BR).format(date)
}

fun formatDateTime(timestamp: Timestamp?): String {
    val date = (timestamp ?: Timestamp.now()).toDate()
    return SimpleDateFormat("dd/MM/yyyy HH:mm", PT_BR).format(date)
}

fun generateStoreCode(storeName: String): String {
    val cleanPrefix = storeName.uppercase(PT_BR)
        .filter { it in 'A'..'Z' }
        .take(3)
        .padEnd(3, 'X')
    val digits = Random.nextInt(1000, 9999)
    return "$cleanPrefix-$digits"
}

fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
        sin(dLon / 2) * sin(dLon / 2)
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
    return r * c
}

fun formatDistanceKm(km: Double): String {
    return if (km < 1.0) "${(km * 1000).toInt()} m" else String.format(PT_BR, "%.1f km", km)
}

fun maskToken(token: String): String {
    if (token.isBlank()) return "Não configurado"
    return if (token.length <= 8) "••••••••" else "${token.take(4)}••••${token.takeLast(4)}"
}

fun currentYearMonth(): String {
    return SimpleDateFormat("yyyy-MM", PT_BR).format(Timestamp.now().toDate())
}

fun shiftYearMonth(yearMonth: String, offsetMonths: Int): String {
    val sdf = SimpleDateFormat("yyyy-MM", PT_BR)
    val parsed = runCatching { sdf.parse(yearMonth) }.getOrNull() ?: Timestamp.now().toDate()
    val cal = java.util.Calendar.getInstance(PT_BR).apply {
        time = parsed
        add(java.util.Calendar.MONTH, offsetMonths)
    }
    return sdf.format(cal.time)
}

fun formatYearMonthLabel(yearMonth: String): String {
    val parser = SimpleDateFormat("yyyy-MM", PT_BR)
    val parsed = runCatching { parser.parse(yearMonth) }.getOrNull() ?: return yearMonth
    val formatted = SimpleDateFormat("MMM/yyyy", PT_BR).format(parsed)
    return formatted.replaceFirstChar { if (it.isLowerCase()) it.titlecase(PT_BR) else it.toString() }
}

fun todayBr(): String {
    return SimpleDateFormat("dd/MM/yyyy", PT_BR).format(Timestamp.now().toDate())
}

fun formatWaitDuration(joinedAt: Timestamp?, nowMs: Long = System.currentTimeMillis()): String {
    if (joinedAt == null) return "agora"
    val diffMs = (nowMs - joinedAt.toDate().time).coerceAtLeast(0L)
    val totalMinutes = diffMs / 60_000L
    return when {
        totalMinutes < 1L -> "agora"
        totalMinutes < 60L -> "${totalMinutes} min"
        else -> {
            val hours = totalMinutes / 60L
            val mins = totalMinutes % 60L
            if (mins == 0L) "${hours}h" else "${hours}h ${mins}m"
        }
    }
}

const val SUPER_ADMIN_EMAIL = "claricemique06@gmail.com"
