package ro.gradinamea.advisor

import java.time.LocalDate
import java.time.Month

data class GardenMaintenanceEntry(
    val area: String,
    val title: String,
    val startMonth: Month,
    val startDay: Int,
    val endMonth: Month,
    val endDay: Int,
    val instructions: String,
    val conditions: String,
    val priority: Int = 2,
    val requiresDryWeather: Boolean = false
)

data class ScheduledMaintenance(
    val entry: GardenMaintenanceEntry,
    val start: LocalDate,
    val end: LocalDate
)

object GardenMaintenanceCalendar {

    val entries = listOf(

        // IANUARIE
        GardenMaintenanceEntry(
            "Livada", "Inspectarea pomilor fructiferi",
            Month.JANUARY, 10, Month.JANUARY, 31,
            "Verifică trunchiurile, scoarța, ramurile rupte și protecțiile împotriva rozătoarelor.",
            "Inspecția se face în zile fără precipitații și când accesul în livadă este sigur.",
            requiresDryWeather = true
        ),
        GardenMaintenanceEntry(
            "Grădină", "Verificarea semințelor și planul culturilor",
            Month.JANUARY, 5, Month.FEBRUARY, 10,
            "Verifică soiurile, cantitățile, termenele de valabilitate și rotația culturilor.",
            "Compară necesarul cu inventarul de semințe disponibil."
        ),

        // FEBRUARIE
        GardenMaintenanceEntry(
            "Grădină", "Verificarea și pregătirea uneltelor",
            Month.FEBRUARY, 1, Month.FEBRUARY, 28,
            "Curăță, dezinfectează și verifică uneltele, sistemele de susținere și materialele de palisare.",
            "Nu lucra pe sol înghețat sau excesiv de umed."
        ),
        GardenMaintenanceEntry(
            "Livada", "Inspecția protecției pomilor",
            Month.FEBRUARY, 10, Month.MARCH, 10,
            "Verifică protecțiile trunchiurilor și eventualele leziuni produse de ger.",
            "Intervențiile asupra ramurilor se adaptează speciei și vremii; evită tăierile pe ger sau umezeală."
        ),

        // MARTIE
        GardenMaintenanceEntry(
            "Sol", "Pregătirea paturilor și parcelelor",
            Month.MARCH, 1, Month.MARCH, 31,
            "Îndepărtează resturile vegetale, afânează superficial și încorporează compost matur unde este necesar.",
            "Intră pe sol numai când acesta nu este îmbibat cu apă și nu se lipește de unelte.",
            requiresDryWeather = true
        ),
        GardenMaintenanceEntry(
            "Căpșuni", "Curățarea căpșunilor",
            Month.MARCH, 1, Month.MARCH, 31,
            "Îndepărtează frunzele uscate sau bolnave și resturile vegetale dintre rânduri.",
            "Păstrează plantele sănătoase și evită rănirea coroanei."
        ),
        GardenMaintenanceEntry(
            "Viță-de-vie", "Verificarea spalierului și a legăturilor",
            Month.MARCH, 1, Month.MARCH, 31,
            "Verifică sârmele, stâlpii și sistemul de susținere înaintea creșterii intense.",
            "Alege o zi uscată și fără temperaturi negative.",
            requiresDryWeather = true
        ),

        // APRILIE
        GardenMaintenanceEntry(
            "Legume", "Rărirea și îngrijirea răsadurilor",
            Month.APRIL, 1, Month.APRIL, 30,
            "Verifică răsadurile, elimină exemplarele slabe și asigură lumină și aerisire.",
            "Evită excesul de apă și alungirea răsadurilor."
        ),
        GardenMaintenanceEntry(
            "Livada", "Monitorizarea înfloririi pomilor",
            Month.APRIL, 1, Month.MAY, 10,
            "Urmărește înflorirea, activitatea polenizatorilor și eventualele semne de boli.",
            "Protejează insectele polenizatoare și nu aplica tratamente în timpul zborului albinelor."
        ),
        GardenMaintenanceEntry(
            "Grădină", "Pregătirea sistemelor de susținere",
            Month.APRIL, 1, Month.APRIL, 30,
            "Verifică sârmele și cadrele paturilor înălțate și ale parcelei cu plante cățărătoare.",
            "Asigură stabilitatea înainte de plantarea culturilor."
        ),

        // MAI
        GardenMaintenanceEntry(
            "Legume", "Plantarea și aclimatizarea culturilor de vară",
            Month.MAY, 1, Month.MAY, 31,
            "Aclimatizează treptat răsadurile și pregătește plantarea tomatelor, ardeilor și vinetelor.",
            "Plantarea în exterior se face după riscul local de îngheț și în sol suficient de cald."
        ),
        GardenMaintenanceEntry(
            "Legume", "Montarea și verificarea palisajelor",
            Month.MAY, 10, Month.JUNE, 15,
            "Pregătește susținerea tomatelor, castraveților și fasolei urcătoare pe sârmele existente.",
            "Legăturile trebuie să susțină plantele fără să stranguleze tulpinile."
        ),
        GardenMaintenanceEntry(
            "Căpșuni", "Monitorizarea înfloririi și fructificării",
            Month.MAY, 1, Month.JUNE, 15,
            "Verifică umiditatea, buruienile și starea florilor și fructelor.",
            "Udă la sol, evitând umezirea excesivă a fructelor."
        ),

        // IUNIE
        GardenMaintenanceEntry(
            "Tomate", "Legarea și conducerea tomatelor",
            Month.JUNE, 1, Month.AUGUST, 31,
            "Leagă periodic tulpinile de suport și verifică stabilitatea plantelor.",
            "Nu strânge legăturile și adaptează conducerea la soi și sistemul de cultură."
        ),
        GardenMaintenanceEntry(
            "Tomate", "Copilirea tomatelor nedeterminate",
            Month.JUNE, 1, Month.AUGUST, 31,
            "Verifică lăstarii laterali și îndepărtează-i selectiv dacă plantele sunt conduse pe o singură tulpină.",
            "Nu aplica automat aceeași schemă tuturor soiurilor și evită rănirea plantelor."
        ),
        GardenMaintenanceEntry(
            "Legume", "Controlul bolilor și dăunătorilor",
            Month.JUNE, 1, Month.SEPTEMBER, 15,
            "Inspectează frunzele, tulpinile și dosul frunzelor la tomate, ardei și castraveți.",
            "Intervențiile se aleg după identificarea problemei și respectarea etichetei produselor."
        ),
        GardenMaintenanceEntry(
            "Căpșuni", "Recoltarea căpșunilor",
            Month.JUNE, 1, Month.JUNE, 30,
            "Recoltează fructele coapte și îndepărtează fructele deteriorate.",
            "Recoltează regulat, preferabil pe vreme uscată.",
            requiresDryWeather = true
        ),

        // IULIE
        GardenMaintenanceEntry(
            "Legume", "Verificarea udării în perioadele calde",
            Month.JULY, 1, Month.AUGUST, 31,
            "Controlează umiditatea solului în paturile înălțate și parcele. Udă profund, în funcție de necesar.",
            "Ține cont de precipitații, temperatură și stadiul culturilor."
        ),
        GardenMaintenanceEntry(
            "Legume", "Recoltarea culturilor de vară",
            Month.JULY, 1, Month.SEPTEMBER, 30,
            "Recoltează regulat castraveții, fasolea și legumele ajunse la maturitate.",
            "Recoltarea regulată stimulează continuarea producției la culturile respective.",
            requiresDryWeather = true
        ),
        GardenMaintenanceEntry(
            "Viță-de-vie", "Dirijarea lăstarilor",
            Month.JULY, 1, Month.AUGUST, 15,
            "Leagă și distribuie lăstarii pe spalier pentru aerisirea coronamentului.",
            "Păstrează frunze suficiente pentru hrănirea ciorchinilor."
        ),

        // AUGUST
        GardenMaintenanceEntry(
            "Legume", "Eliberarea spațiilor după recoltare",
            Month.AUGUST, 1, Month.SEPTEMBER, 15,
            "Îndepărtează culturile epuizate și pregătește terenul pentru semănări succesive.",
            "Resturile bolnave se îndepărtează separat; cele sănătoase pot fi compostate."
        ),
        GardenMaintenanceEntry(
            "Căpșuni", "Gestionarea stolonilor",
            Month.AUGUST, 1, Month.AUGUST, 31,
            "Selectează stolonii sănătoși pentru înmulțire și elimină surplusul.",
            "Păstrează numai plantele-fiice viguroase și bine înrădăcinate."
        ),
        GardenMaintenanceEntry(
            "Viță-de-vie", "Monitorizarea maturării strugurilor",
            Month.AUGUST, 1, Month.SEPTEMBER, 30,
            "Urmărește starea ciorchinilor, maturarea și eventualele semne de putregai.",
            "Asigură aerisirea și evită rănirea boabelor."
        ),

        // SEPTEMBRIE
        GardenMaintenanceEntry(
            "Legume", "Recoltarea și sortarea culturilor",
            Month.SEPTEMBER, 1, Month.OCTOBER, 31,
            "Recoltează culturile ajunse la maturitate și sortează producția pentru consum sau depozitare.",
            "Păstrează separat exemplarele sănătoase de cele deteriorate.",
            requiresDryWeather = true
        ),
        GardenMaintenanceEntry(
            "Sol", "Pregătirea spațiilor eliberate",
            Month.SEPTEMBER, 1, Month.OCTOBER, 31,
            "Îndepărtează buruienile și resturile, apoi planifică acoperirea solului sau culturile verzi.",
            "Nu lăsa solul neprotejat inutil peste iarnă."
        ),
        GardenMaintenanceEntry(
            "Livada", "Monitorizarea maturării fructelor",
            Month.SEPTEMBER, 1, Month.OCTOBER, 31,
            "Verifică maturitatea fructelor, starea ramurilor și fructele căzute.",
            "Recoltează în funcție de specie și maturitatea reală."
        ),

        // OCTOMBRIE
        GardenMaintenanceEntry(
            "Livada", "Igiena de toamnă a livezii",
            Month.OCTOBER, 1, Month.NOVEMBER, 15,
            "Adună fructele mumificate și resturile bolnave și verifică starea pomilor.",
            "Nu lăsa surse evidente de infecție în jurul pomilor."
        ),
        GardenMaintenanceEntry(
            "Viță-de-vie", "Evaluarea viței-de-vie după recoltare",
            Month.OCTOBER, 1, Month.NOVEMBER, 15,
            "Verifică spalierul, starea coardelor și sănătatea butucilor.",
            "Lucrările de tăiere se adaptează soiului și sistemului de conducere."
        ),
        GardenMaintenanceEntry(
            "Grădină", "Pregătirea culturilor pentru sezonul rece",
            Month.OCTOBER, 15, Month.NOVEMBER, 30,
            "Îndepărtează culturile epuizate și protejează plantele sensibile și culturile perene.",
            "Folosește protecții potrivite speciei și evită acoperirea plantelor cu materiale care rețin excesiv umezeala."
        ),

        // NOIEMBRIE
        GardenMaintenanceEntry(
            "Sol", "Compostarea resturilor vegetale",
            Month.NOVEMBER, 1, Month.NOVEMBER, 30,
            "Sortează resturile sănătoase și adaugă-le în compost, alternând materialele umede și uscate.",
            "Nu introduce resturi evident bolnave în compostul obișnuit."
        ),
        GardenMaintenanceEntry(
            "Livada", "Protejarea trunchiurilor tinere",
            Month.NOVEMBER, 1, Month.DECEMBER, 15,
            "Verifică protecțiile împotriva rozătoarelor și a deteriorărilor produse de iarnă.",
            "Protecțiile trebuie să permită aerisirea și să nu rănească scoarța."
        ),
        GardenMaintenanceEntry(
            "Grădină", "Evaluarea sezonului agricol",
            Month.NOVEMBER, 1, Month.DECEMBER, 15,
            "Notează producția, soiurile reușite, problemele și observațiile pentru anul următor.",
            "Folosește datele din jurnal, recoltări și lucrări."
        ),

        // DECEMBRIE
        GardenMaintenanceEntry(
            "Grădină", "Verificarea protecțiilor de iarnă",
            Month.DECEMBER, 1, Month.DECEMBER, 31,
            "Controlează protecțiile plantelor tinere, căpșunilor și speciilor sensibile.",
            "Verifică după vânt puternic, ninsori sau alternanțe de îngheț și dezgheț."
        ),
        GardenMaintenanceEntry(
            "Planificare", "Planul grădinii pentru anul următor",
            Month.DECEMBER, 1, Month.DECEMBER, 31,
            "Revizuiește rotația culturilor, inventarul de semințe și amplasarea plantelor.",
            "Ține cont de familiile botanice și de culturile cultivate în anii anteriori."
        )
    )

    fun upcomingActivities(
        from: LocalDate,
        days: Long = 365
    ): List<ScheduledMaintenance> {
        val until = from.plusDays(days)

        return (from.year..until.year).flatMap { year ->
            entries.mapNotNull { entry ->
                val start = LocalDate.of(year, entry.startMonth, entry.startDay)
                val end = LocalDate.of(year, entry.endMonth, entry.endDay)

                if (!end.isBefore(from) && !start.isAfter(until)) {
                    ScheduledMaintenance(entry, start, end)
                } else {
                    null
                }
            }
        }.sortedWith(compareBy<ScheduledMaintenance> { it.start }.thenBy { it.entry.priority })
    }
}
