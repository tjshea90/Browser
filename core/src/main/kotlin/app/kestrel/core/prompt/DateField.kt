package app.kestrel.core.prompt

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.util.Locale

/** AH3 F30: the texts of a page's date and time fields (`<input type=date | time | datetime-local | month>`), read and written. */
object DateField {
    enum class Kind { DATE, TIME, DATETIME, MONTH }

    /** The moment [s] stands for (a time: today at that time; a month: its first day); null when the page gave none or it cannot be read. Never throws. */
    fun parse(kind: Kind, s: String?): LocalDateTime? {
        val t = s?.trim().orEmpty()
        if (t.isEmpty()) return null
        return try {
            when (kind) {
                Kind.DATE -> LocalDate.parse(t).atStartOfDay()
                Kind.TIME -> LocalDate.now().atTime(LocalTime.parse(t))
                Kind.DATETIME -> LocalDateTime.parse(t.replace(' ', 'T'))
                Kind.MONTH -> YearMonth.parse(t).atDay(1).atStartOfDay()
            }
        } catch (e: java.time.DateTimeException) { null }
    }

    /** The last day a limit allows: a month as the upper limit means its last day. */
    fun lastDay(kind: Kind, d: LocalDate): LocalDate = if (kind == Kind.MONTH) YearMonth.from(d).atEndOfMonth() else d

    /** What the page expects as the value (always with plain digits, whatever the tablet's language). */
    fun text(kind: Kind, d: LocalDate, hour: Int, minute: Int): String = when (kind) {
        Kind.DATE -> String.format(Locale.US, "%04d-%02d-%02d", d.year, d.monthValue, d.dayOfMonth)
        Kind.TIME -> String.format(Locale.US, "%02d:%02d", hour, minute)
        Kind.DATETIME -> String.format(Locale.US, "%04d-%02d-%02dT%02d:%02d", d.year, d.monthValue, d.dayOfMonth, hour, minute)
        Kind.MONTH -> String.format(Locale.US, "%04d-%02d", d.year, d.monthValue)
    }
}
