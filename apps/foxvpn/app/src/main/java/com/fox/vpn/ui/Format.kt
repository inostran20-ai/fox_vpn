package com.fox.vpn.ui

object Format {
    fun bytes(value: Long): String {
        if (value < 1024) return "$value Б"
        val kb = value / 1024.0
        if (kb < 1024) return String.format("%.1f КБ", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format("%.1f МБ", mb)
        val gb = mb / 1024.0
        return String.format("%.2f ГБ", gb)
    }

    fun ping(ms: Int): String = when {
        ms < 0 -> "—"
        ms < 1000 -> "$ms мс"
        else -> String.format("%.1f с", ms / 1000.0)
    }

    fun ago(timestamp: Long): String {
        if (timestamp <= 0) return "никогда"
        val diff = System.currentTimeMillis() - timestamp
        val minutes = diff / 60000
        return when {
            minutes < 1 -> "только что"
            minutes < 60 -> "$minutes мин назад"
            minutes < 1440 -> "${minutes / 60} ч назад"
            else -> "${minutes / 1440} дн назад"
        }
    }
}
