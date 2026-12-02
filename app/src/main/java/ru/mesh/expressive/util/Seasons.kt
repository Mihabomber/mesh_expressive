package ru.mesh.expressive.util

import java.time.LocalDate

/** Праздничное оформление: поздравление и пара цветов для картинки. */
object Seasons {
    data class Season(val greeting: String, val start: Int, val end: Int)

    private fun md(d: LocalDate) = d.monthValue * 100 + d.dayOfMonth

    fun current(date: LocalDate = LocalDate.now()): Season? {
        val v = md(date)
        return when {
            v >= 1220 || v <= 110 -> Season("🎄 С Новым годом!", 0xFF0B3D2E.toInt(), 0xFFB71C1C.toInt())
            v in 825..907 -> Season("📚 С Днём знаний!", 0xFF1565C0.toInt(), 0xFFFFA000.toInt())
            v in 220..223 -> Season("🎖️ С 23 февраля!", 0xFF1B3A57.toInt(), 0xFF5D7B3A.toInt())
            v in 305..308 -> Season("🌷 С 8 марта!", 0xFFAD1457.toInt(), 0xFFFF8A65.toInt())
            v in 505..509 -> Season("🎗️ С Днём Победы!", 0xFF212121.toInt(), 0xFFE65100.toInt())
            else -> null
        }
    }
}
