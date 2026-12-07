package ro.gradinamea.advisor

import java.time.LocalDate
import java.time.Month

enum class CropActivity {
    INDOOR_SOWING,
    DIRECT_SOWING,
    TRANSPLANTING,
    SUCCESSION_SOWING,
    AUTUMN_PLANTING
}

data class CropCalendarEntry(
    val crop: String,
    val activity: CropActivity,
    val startMonth: Month,
    val startDay: Int,
    val endMonth: Month,
    val endDay: Int,
    val instructions: String,
    val conditions: String
) {
    fun contains(date: LocalDate): Boolean {
        val start = LocalDate.of(date.year, startMonth, startDay)
        val end = LocalDate.of(date.year, endMonth, endDay)
        return !date.isBefore(start) && !date.isAfter(end)
    }
}

object CropCalendar {

    val entries = listOf(

        // TOMATE
        CropCalendarEntry(
            "Tomate nedeterminate", CropActivity.INDOOR_SOWING,
            Month.MARCH, 1, Month.MARCH, 20,
            "Semănat în tăvi alveolare sau recipiente pentru răsaduri.",
            "Asigură lumină suficientă și temperatură constantă pentru germinare."
        ),
        CropCalendarEntry(
            "Tomate nedeterminate", CropActivity.TRANSPLANTING,
            Month.MAY, 5, Month.MAY, 20,
            "Plantare în patul înălțat, pe rândul destinat tomatelor.",
            "Numai după ce a trecut riscul de îngheț și solul s-a încălzit."
        ),

        // VINETE
        CropCalendarEntry(
            "Vinete clasice", CropActivity.INDOOR_SOWING,
            Month.FEBRUARY, 15, Month.MARCH, 5,
            "Semănat în spațiu protejat, pentru obținerea răsadurilor.",
            "Necesită temperatură ridicată și lumină bună."
        ),
        CropCalendarEntry(
            "Vinete clasice", CropActivity.TRANSPLANTING,
            Month.MAY, 15, Month.MAY, 31,
            "Transplantare în patul destinat vinetelor.",
            "Sol bine încălzit și nopți fără risc de îngheț."
        ),

        // ARDEI
        CropCalendarEntry(
            "Ardei gras", CropActivity.INDOOR_SOWING,
            Month.FEBRUARY, 10, Month.MARCH, 5,
            "Semănat în spațiu protejat pentru răsaduri.",
            "Germinarea necesită căldură constantă."
        ),
        CropCalendarEntry(
            "Ardei kapia", CropActivity.INDOOR_SOWING,
            Month.FEBRUARY, 10, Month.MARCH, 5,
            "Semănat în spațiu protejat pentru răsaduri.",
            "Germinarea necesită căldură constantă."
        ),
        CropCalendarEntry(
            "Gogoșari", CropActivity.INDOOR_SOWING,
            Month.FEBRUARY, 10, Month.MARCH, 5,
            "Semănat în spațiu protejat pentru răsaduri.",
            "Germinarea necesită căldură constantă."
        ),
        CropCalendarEntry(
            "Ardei gras", CropActivity.TRANSPLANTING,
            Month.MAY, 10, Month.MAY, 25,
            "Plantare în patul destinat ardeilor.",
            "După dispariția riscului de îngheț și încălzirea solului."
        ),
        CropCalendarEntry(
            "Ardei kapia", CropActivity.TRANSPLANTING,
            Month.MAY, 10, Month.MAY, 25,
            "Plantare în patul destinat ardeilor.",
            "După dispariția riscului de îngheț și încălzirea solului."
        ),
        CropCalendarEntry(
            "Gogoșari", CropActivity.TRANSPLANTING,
            Month.MAY, 10, Month.MAY, 25,
            "Plantare în patul destinat ardeilor.",
            "După dispariția riscului de îngheț și încălzirea solului."
        ),

        // BUSUIOC
        CropCalendarEntry(
            "Busuioc", CropActivity.INDOOR_SOWING,
            Month.MARCH, 15, Month.APRIL, 20,
            "Semănat în ghivece sau alveole.",
            "Necesită căldură și lumină."
        ),
        CropCalendarEntry(
            "Busuioc", CropActivity.TRANSPLANTING,
            Month.MAY, 15, Month.JUNE, 5,
            "Plantare lângă tomate.",
            "După trecerea riscului de îngheț."
        ),

        // MĂRAR
        CropCalendarEntry(
            "Mărar", CropActivity.DIRECT_SOWING,
            Month.MARCH, 1, Month.APRIL, 30,
            "Semănat direct în sol, în rânduri.",
            "Sol reavăn și mărunțit."
        ),
        CropCalendarEntry(
            "Mărar", CropActivity.SUCCESSION_SOWING,
            Month.AUGUST, 1, Month.SEPTEMBER, 15,
            "Semănări succesive pentru frunze proaspete.",
            "Menține solul umed până la răsărire."
        ),

        // CIMBRU
        CropCalendarEntry(
            "Cimbru", CropActivity.INDOOR_SOWING,
            Month.MARCH, 1, Month.APRIL, 15,
            "Semănat în alveole, la suprafața substratului.",
            "Semințele au nevoie de lumină pentru germinare."
        ),
        CropCalendarEntry(
            "Cimbru", CropActivity.TRANSPLANTING,
            Month.MAY, 1, Month.JUNE, 15,
            "Plantare în locul permanent.",
            "Sol bine drenat și expunere însorită."
        ),

        // GĂLBENELE
        CropCalendarEntry(
            "Gălbenele", CropActivity.DIRECT_SOWING,
            Month.MARCH, 15, Month.MAY, 15,
            "Semănat direct la marginea culturilor.",
            "Sol lucrabil, fără exces de apă."
        ),

        // CRĂIȚE
        CropCalendarEntry(
            "Crăițe", CropActivity.INDOOR_SOWING,
            Month.MARCH, 15, Month.APRIL, 15,
            "Semănat în alveole pentru răsaduri.",
            "Lumină suficientă și temperatură moderată."
        ),
        CropCalendarEntry(
            "Crăițe", CropActivity.TRANSPLANTING,
            Month.MAY, 10, Month.JUNE, 5,
            "Plantare pe marginea straturilor.",
            "După trecerea riscului de îngheț."
        ),

        // USTUROI
        CropCalendarEntry(
            "Usturoi", CropActivity.AUTUMN_PLANTING,
            Month.OCTOBER, 15, Month.NOVEMBER, 20,
            "Plantare pentru obținerea căpățânilor în sezonul următor.",
            "Solul trebuie să permită înrădăcinarea înainte de îngheț."
        ),
        CropCalendarEntry(
            "Usturoi", CropActivity.DIRECT_SOWING,
            Month.FEBRUARY, 15, Month.MARCH, 20,
            "Plantare de primăvară dacă nu s-a plantat în toamnă.",
            "Sol lucrabil; recolta poate fi mai mică decât la plantarea de toamnă."
        ),

        // CASTRAVEȚI
        CropCalendarEntry(
            "Castraveți Cornichon de Paris", CropActivity.DIRECT_SOWING,
            Month.MAY, 5, Month.JUNE, 15,
            "Semănat direct lângă cele două sârme alocate.",
            "Sol încălzit, preferabil peste 15°C, fără risc de îngheț."
        ),

        // FASOLE
        CropCalendarEntry(
            "Fasole urcătoare cu păstăi late", CropActivity.DIRECT_SOWING,
            Month.MAY, 5, Month.JUNE, 15,
            "Semănat direct la baza celor trei sârme alocate.",
            "Sol încălzit, preferabil peste 12–15°C."
        ),

        // CEAPĂ
        CropCalendarEntry(
            "Ceapă", CropActivity.DIRECT_SOWING,
            Month.MARCH, 1, Month.APRIL, 15,
            "Semănat sau plantat arpagic, în funcție de materialul disponibil.",
            "Sol lucrabil și bine drenat."
        ),

        // MORCOV
        CropCalendarEntry(
            "Morcov", CropActivity.DIRECT_SOWING,
            Month.MARCH, 1, Month.APRIL, 15,
            "Prima semănare pentru consumul de vară.",
            "Sol afânat, fără pietre, menținut umed până la răsărire."
        ),
        CropCalendarEntry(
            "Morcov", CropActivity.SUCCESSION_SOWING,
            Month.JULY, 1, Month.AUGUST, 10,
            "A doua semănare pentru recoltare de toamnă și păstrare.",
            "Udare atentă în perioada de germinare."
        ),

        // PĂTRUNJEL
        CropCalendarEntry(
            "Pătrunjel de rădăcină", CropActivity.DIRECT_SOWING,
            Month.FEBRUARY, 20, Month.APRIL, 15,
            "Semănat direct în rânduri.",
            "Germinare lentă; păstrează solul umed."
        ),
        CropCalendarEntry(
            "Pătrunjel de frunze", CropActivity.DIRECT_SOWING,
            Month.MARCH, 1, Month.APRIL, 30,
            "Semănat direct pentru frunze.",
            "Sol reavăn și afânat."
        ),

        // ȚELINĂ
        CropCalendarEntry(
            "Țelină de rădăcină", CropActivity.INDOOR_SOWING,
            Month.FEBRUARY, 1, Month.MARCH, 15,
            "Semănat în alveole sau tăvi pentru răsaduri.",
            "Semințele sunt foarte mici; nu le acoperi cu strat gros de substrat."
        ),
        CropCalendarEntry(
            "Țelină de frunze", CropActivity.INDOOR_SOWING,
            Month.FEBRUARY, 1, Month.MARCH, 15,
            "Semănat în alveole sau tăvi pentru răsaduri.",
            "Menține umiditatea constantă și asigură lumină."
        ),
        CropCalendarEntry(
            "Țelină de rădăcină", CropActivity.TRANSPLANTING,
            Month.MAY, 1, Month.MAY, 25,
            "Transplantare în parcela de legume.",
            "Răsad bine dezvoltat și sol reavăn."
        ),
        CropCalendarEntry(
            "Țelină de frunze", CropActivity.TRANSPLANTING,
            Month.MAY, 1, Month.MAY, 25,
            "Transplantare în parcela de legume.",
            "Răsad bine dezvoltat și sol reavăn."
        ),

        // SALATĂ
        CropCalendarEntry(
            "Salată", CropActivity.DIRECT_SOWING,
            Month.MARCH, 1, Month.APRIL, 30,
            "Semănări succesive pentru cultura de primăvară.",
            "Sol reavăn și temperaturi moderate."
        ),
        CropCalendarEntry(
            "Salată", CropActivity.SUCCESSION_SOWING,
            Month.AUGUST, 15, Month.SEPTEMBER, 30,
            "Semănări succesive pentru cultura de toamnă.",
            "Asigură apă suficientă pentru răsărire."
        ),

        // SPANAC
        CropCalendarEntry(
            "Spanac", CropActivity.DIRECT_SOWING,
            Month.FEBRUARY, 15, Month.MARCH, 31,
            "Semănat direct pentru cultura de primăvară.",
            "Preferă temperaturile răcoroase."
        ),
        CropCalendarEntry(
            "Spanac", CropActivity.SUCCESSION_SOWING,
            Month.SEPTEMBER, 1, Month.OCTOBER, 15,
            "Semănat pentru cultura de toamnă.",
            "Evită semănatul în perioadele foarte calde."
        ),

        // LIMBA-MIELULUI
        CropCalendarEntry(
            "Limba-mielului", CropActivity.DIRECT_SOWING,
            Month.APRIL, 1, Month.MAY, 31,
            "Semănat direct în locul definitiv.",
            "Alege o poziție însorită și lasă spațiu plantei."
        ),

        // FACELIA
        CropCalendarEntry(
            "Facelia", CropActivity.DIRECT_SOWING,
            Month.MARCH, 1, Month.SEPTEMBER, 30,
            "Semănat direct, inclusiv în spațiile eliberate după recoltare.",
            "Poate fi semănată succesiv în perioadele cu sol suficient de umed."
        ),

        // ALYSSUM
        CropCalendarEntry(
            "Alyssum", CropActivity.DIRECT_SOWING,
            Month.MARCH, 15, Month.MAY, 15,
            "Semănat direct pe marginea parcelei.",
            "Preferă solul bine drenat și expunerea însorită."
        )
    )

    fun activitiesFor(cropName: String, date: LocalDate): List<CropCalendarEntry> =
        entries.filter {
            it.crop.equals(cropName, ignoreCase = true) && it.contains(date)
        }

    private fun entriesForCrop(cropName: String, variety: String): List<CropCalendarEntry> {
        val candidates = buildSet {
            add(cropName.trim())
            if (variety.isNotBlank()) {
                add(variety.trim())
                add("${cropName.trim()} ${variety.trim()}")
            }
        }.filter { it.isNotBlank() }

        return entries.filter { entry ->
            candidates.any { candidate -> entry.crop.equals(candidate, ignoreCase = true) }
        }
    }

    fun activitiesFor(cropName: String, variety: String, date: LocalDate): List<CropCalendarEntry> =
        entriesForCrop(cropName, variety).filter { it.contains(date) }

    fun upcomingActivities(
        cropName: String,
        from: LocalDate,
        days: Long = 90
    ): List<CropCalendarEntry> = upcomingActivities(cropName, "", from, days)

    fun upcomingActivities(
        cropName: String,
        variety: String,
        from: LocalDate,
        days: Long = 90
    ): List<CropCalendarEntry> {
        val until = from.plusDays(days)
        val matchingEntries = entriesForCrop(cropName, variety)

        return (from.year..until.year).flatMap { year ->
            matchingEntries.filter { entry ->
                val start = LocalDate.of(year, entry.startMonth, entry.startDay)
                val end = LocalDate.of(year, entry.endMonth, entry.endDay)
                !end.isBefore(from) && !start.isAfter(until)
            }
        }
    }
}
