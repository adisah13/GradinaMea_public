package ro.gradinamea.calendar

import java.time.LocalDate
import java.time.Month

object OrthodoxCalendar {

    private val fixedFeasts = mapOf(
        Month.JANUARY to mapOf(
            1 to "Sfântul Vasile cel Mare",
            2 to "A doua zi de Anul Nou",
            6 to "Boboteaza",
            7 to "Soborul Sfântul Ioan Botezătorul",
            30 to "Sfinții Trei Ierarhi"
        ),
        Month.FEBRUARY to mapOf(
            2 to "Întâmpinarea Domnului"
        ),
        Month.MARCH to mapOf(
            25 to "Buna Vestire"
        ),
        Month.MAY to mapOf(
            21 to "Sfinții Împărați Constantin și Elena"
        ),
        Month.JUNE to mapOf(
            24 to "Nașterea Sfântului Ioan Botezătorul",
            29 to "Sfinții Apostoli Petru și Pavel"
        ),
        Month.JULY to mapOf(
            20 to "Sfântul Proroc Ilie"
        ),
        Month.AUGUST to mapOf(
            6 to "Schimbarea la Față",
            15 to "Adormirea Maicii Domnului"
        ),
        Month.SEPTEMBER to mapOf(
            8 to "Nașterea Maicii Domnului",
            14 to "Înălțarea Sfintei Cruci"
        ),
        Month.OCTOBER to mapOf(
            14 to "Sfânta Cuvioasă Parascheva"
        ),
        Month.NOVEMBER to mapOf(
            21 to "Intrarea în Biserică a Maicii Domnului",
            30 to "Sfântul Apostol Andrei"
        ),
        Month.DECEMBER to mapOf(
            6 to "Sfântul Nicolae",
            25 to "Nașterea Domnului",
            26 to "A doua zi de Crăciun",
            27 to "Sfântul Apostol Ștefan"
        )
    )

    fun orthodoxEaster(year: Int): LocalDate {
        val a = year % 4
        val b = year % 7
        val c = year % 19
        val d = (19 * c + 15) % 30
        val e = (2 * a + 4 * b - d + 34) % 7
        val month = (d + e + 114) / 31
        val day = ((d + e + 114) % 31) + 1

        // Calendarul iulian -> calendarul gregorian
        val correction = if (year <= 2099) 13L else 14L
        return LocalDate.of(year, month, day).plusDays(correction)
    }

    private fun movableFeasts(year: Int): Map<LocalDate, String> {
        val easter = orthodoxEaster(year)

        return mapOf(
            easter.minusDays(2) to "Vinerea Mare",
            easter to "Sfintele Paști",
            easter.plusDays(1) to "A doua zi de Paști",
            easter.plusDays(2) to "A treia zi de Paști",
            easter.minusDays(7) to "Duminica Floriilor",
            easter.plusDays(39) to "Înălțarea Domnului",
            easter.plusDays(49) to "Rusaliile",
            easter.plusDays(50) to "A doua zi de Rusalii"
        )
    }

    fun feastName(date: LocalDate): String? {
        return movableFeasts(date.year)[date]
            ?: fixedFeasts[date.month]?.get(date.dayOfMonth)
    }

    fun isSunday(date: LocalDate): Boolean =
        date.dayOfWeek.value == 7

    fun isRestDay(date: LocalDate): Boolean =
        isSunday(date) || feastName(date) != null

    fun restDayDescription(date: LocalDate): String? {
        val feast = feastName(date)
        val sunday = isSunday(date)

        return when {
            feast != null && sunday -> "Duminică și sărbătoare: $feast"
            feast != null -> "Sărbătoare ortodoxă: $feast"
            sunday -> "Duminică"
            else -> null
        }
    }
}
