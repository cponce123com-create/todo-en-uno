package pe.todoenuno.alerts

import java.time.Instant
import java.time.ZoneId

enum class Repeat(val title: String) {
    NONE("Una vez"), DAILY("Cada día"), WEEKLY("Cada semana"), MONTHLY("Cada mes"), YEARLY("Cada año");

    /**
     * Próxima ocurrencia posterior a [now]. Conserva la hora local (y el día de mes original),
     * de modo que un recordatorio del 31 vuelve al 31 tras pasar por febrero.
     */
    fun next(first: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        if (first > now) return first
        if (this == NONE) return null
        val start = Instant.ofEpochMilli(first).atZone(zone)
        val elapsedDays = (now - first) / 86_400_000L
        var step = when (this) {
            DAILY -> elapsedDays
            WEEKLY -> elapsedDays / 7
            MONTHLY -> elapsedDays / 31
            else -> elapsedDays / 366
        }.coerceAtLeast(0L)
        while (true) {
            val candidate = when (this) {
                DAILY -> start.plusDays(step)
                WEEKLY -> start.plusWeeks(step)
                MONTHLY -> start.plusMonths(step)
                else -> start.plusYears(step)
            }.toInstant().toEpochMilli()
            if (candidate > now) return candidate
            step++
        }
    }
}

/** [first] es la fecha elegida; [at], la próxima vez que sonará. */
data class Alert(
    val id: Int,
    val title: String,
    val text: String,
    val first: Long,
    val at: Long = first,
    val repeat: Repeat = Repeat.NONE,
    val tool: String = "reminders",
    val enabled: Boolean = true,
)
