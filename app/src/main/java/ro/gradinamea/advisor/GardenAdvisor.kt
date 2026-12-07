package ro.gradinamea.advisor

import ro.gradinamea.data.GardenArea
import ro.gradinamea.data.GardenPlant
import ro.gradinamea.data.WorkTask
import ro.gradinamea.data.SeedLot
import ro.gradinamea.data.SeedlingBatch
import ro.gradinamea.weather.DailyForecast
import ro.gradinamea.calendar.OrthodoxCalendar
import java.time.LocalDate
import java.time.Month

data class GardenRecommendation(
    val title: String,
    val description: String,
    val category: String,
    val priority: Int,
    val reason: String,
    val scheduledDate: LocalDate? = null,
    val areaName: String = ""
)

object GardenAdvisor {

    fun generateRecommendations(
        areas: List<GardenArea>,
        plants: List<GardenPlant>,
        tasks: List<WorkTask>,
        seeds: List<SeedLot> = emptyList(),
        seedlingBatches: List<SeedlingBatch> = emptyList(),
        date: LocalDate = LocalDate.now(),
        forecast: List<DailyForecast> = emptyList()
    ): List<GardenRecommendation> {

        val recommendations = mutableListOf<GardenRecommendation>()
        val month = date.month

        val activeTasks = tasks.filter {
            it.status != "Finalizată"
        }

        // Verificarea conflictelor meteo (ploaie/furtună) pentru lucrările deja planificate
        activeTasks.forEach { task ->
            val taskDate = runCatching { LocalDate.parse(task.dueDate) }.getOrNull() ?: return@forEach
            val dayForecast = forecast.firstOrNull { it.date == taskDate }
            if (dayForecast != null && (dayForecast.precipitationProbability >= 70 || dayForecast.weatherCode in listOf(95, 96, 99))) {
                recommendations.add(
                    GardenRecommendation(
                        title = "Reprogramează din cauza vremii · ${task.title}",
                        description = "Lucrarea programată pentru ${taskDate.dayOfMonth}.${taskDate.monthValue} este afectată de ploaie probabilă (${dayForecast.precipitationProbability}%) sau furtună. Se recomandă amânarea în următoarea zi uscată.",
                        category = "Avertizare meteo",
                        priority = 1,
                        reason = "Prognoza meteo indică vreme nefavorabilă (ploaie/furtună) în ziua planificată.",
                        scheduledDate = taskDate
                    )
                )
            }
        }

        // Avertizări fitosanitare preventive corelate cu prognoza meteo (umiditate ridicată + temp > 20°C)
        if (month in listOf(Month.MAY, Month.JUNE, Month.JULY, Month.AUGUST, Month.SEPTEMBER)) {
            val highRiskDays = forecast.filter { it.maxTemperature > 20.0 && it.humidityMean > 70 }
            if (highRiskDays.isNotEmpty()) {
                val sampleDate = highRiskDays.first().date
                recommendations.add(
                    GardenRecommendation(
                        title = "⚠️ Alertă Fitosanitară Preventivă · Risc Mană & Făinare",
                        description = "Prognoza meteo indică temperaturi de peste 20°C și umiditate ridicată (>70%). Aceste condiții favorizează apariția manei și făinării la tomate, castraveți și vița-de-vie. Se recomandă aplicarea preventivă de tratamente ecologice (bicarbonat de sodiu, zeamă de coada-calului sau macerat de urzică).",
                        category = "Protecție Bio & Meteo",
                        priority = 1,
                        reason = "Corelarea temperaturii și a umidității din prognoză semnalează risc crescut de infecții fungice.",
                        scheduledDate = sampleDate
                    )
                )
            }
        }


        // Duminici și sărbători ortodoxe: zile de repaus
        (listOf(date) + forecast.map { it.date })
            .distinct()
            .forEach { restDate ->
                val restDescription = OrthodoxCalendar.restDayDescription(restDate)

                if (restDescription != null) {
                    val scheduledTasks = activeTasks.filter { task ->
                        runCatching {
                            LocalDate.parse(task.dueDate) == restDate
                        }.getOrDefault(false)
                    }

                    val taskMessage = if (scheduledTasks.isEmpty()) {
                        "Nu se pot programa lucrări în această zi."
                    } else {
                        "Lucrări deja programate: " +
                            scheduledTasks.joinToString { it.title } +
                            ". Acestea trebuie mutate într-o zi disponibilă."
                    }

                    recommendations.add(
                        GardenRecommendation(
                            "Zi de repaus · ${restDate.dayOfMonth}.${restDate.monthValue}",
                            "$restDescription. $taskMessage",
                            "Calendar ortodox",
                            2,
                            "Calendarul agricol ține cont de duminici și sărbătorile ortodoxe.",
                            scheduledDate = restDate
                        )
                    )
                }
            }

        // Lucrări deja planificate pentru ziua curentă
        activeTasks.filter {
            it.dueDate == date.toString()
        }.forEach {
            recommendations.add(
                GardenRecommendation(
                    title = "Lucrare planificată: ${it.title}",
                    description = "Lucrarea este programată pentru astăzi, în zona ${it.areaName.ifBlank { "nespecificată" }}.",
                    category = "Calendar",
                    priority = 1,
                    reason = "Există deja o lucrare în calendar pentru această dată.",
                    scheduledDate = date
                )
            )
        }

        // Lucrări restante
        activeTasks.filter {
            runCatching { LocalDate.parse(it.dueDate).isBefore(date) }.getOrDefault(false)
        }.forEach {
            recommendations.add(
                GardenRecommendation(
                    title = "Lucrare restantă: ${it.title}",
                    description = "Lucrarea programată pentru ${it.dueDate} nu este marcată ca finalizată.",
                    category = "Atenție",
                    priority = 1,
                    reason = "Data planificată a trecut.",
                    scheduledDate = runCatching { LocalDate.parse(it.dueDate) }.getOrNull()
                )
            )
        }

        // Recomandări dinamice din TreatmentCalendar
        TreatmentCalendar.entries.forEach { entry ->
            val matchPeriod = when (month) {
                Month.DECEMBER, Month.JANUARY -> entry.period.contains("Decembrie") || entry.period.contains("Ianuarie")
                Month.FEBRUARY -> entry.period.contains("Februarie")
                Month.MARCH -> entry.period.contains("Martie")
                Month.APRIL -> entry.period.contains("Aprilie")
                Month.MAY -> entry.period.contains("Mai")
                Month.JUNE, Month.JULY, Month.AUGUST -> entry.period.contains("Iunie") || entry.period.contains("August")
                Month.NOVEMBER -> entry.period.contains("Noiembrie")
                else -> false
            }
            if (matchPeriod) {
                recommendations.add(
                    GardenRecommendation(
                        title = "🌿 ${entry.treatmentName}",
                        description = "${entry.culture} (${entry.phenophase}): ${entry.preventiveMeasure}. Doză: ${entry.dosage}.",
                        category = "Tratamente Bio",
                        priority = 1,
                        reason = "Măsură fitosanitară bio recomandată pentru faza de ${entry.phenophase}."
                    )
                )
            }
        }

        // Recomandări sezoniere generale
        when (month) {
            Month.JANUARY, Month.FEBRUARY -> {
                recommendations.add(
                    GardenRecommendation(
                        "✂️ Începe sezonul tăierilor la pomii fructiferi (Livadă)",
                        "Este perioada optimă pentru tăierile de iarnă/primăvară la pomii din livadă (măr, păr, prun, cireș, vișin, cais, piersic), înainte de umflarea mugurilor. Utilizați foarfeci dezinfectate, eliminați ramurile uscate sau bolnave și aplicați mastic ori zeamă bordeleză pe tăieturile mai mari.",
                        "Tăieri Livadă", 1,
                        "Iarna târzie este intervalul ideal pentru tăierile de fructificare și curățare la pomi."
                    )
                )
                recommendations.add(
                    GardenRecommendation(
                        "🧪 Tratament bio de repaus vegetativ: Ulei horticol ecologic",
                        "Aplică tratamentul cu ulei horticol ecologic (1.5-2%) pe scoarța pomilor și a viței-de-vie în zile fără ger (temperaturi > 5°C) pentru eliminarea ouălor de afide și a dăunătorilor iernați.",
                        "Tratamente Bio", 1,
                        "Tratament bio preventiv esențial în repausul vegetativ."
                    )
                )
                recommendations.add(
                    GardenRecommendation(
                        "Planificarea sezonului",
                        "Verifică semințele, inventarul și planul culturilor pentru primăvară.",
                        "Planificare", 2,
                        "Iarna este potrivită pentru pregătirea sezonului agricol."
                    )
                )
            }

            Month.MARCH -> {
                recommendations.add(
                    GardenRecommendation(
                        "⚪ Capcane adezive albe pentru Viespea Prunilor și Perilor",
                        "În faza de buton alb și înflorire (martie-aprilie), montează câte 2-3 capcane adezive ALBE în coroana prunilor și perilor. Adulții sunt atrași de culoare înainte de a depune ouă în flori.",
                        "Protecție Bio Livadă", 1,
                        "Metodă ecologică esențială împotriva viespii prunelor, evitând insecticidele toxice în timpul zborului albinelor."
                    )
                )
                recommendations.add(
                    GardenRecommendation(
                        "🔥 Pregătire fumigene anti-îngheț pentru Livadă (Înflorire pomi)",
                        "În perioada de înflorire a pomilor din livadă (martie - mai), urmăriți zilnic prognoza temperaturilor minime. Aveți pregătite la marginea livezii materialele pentru fumigene (paie umede, frunze, brichete fumigene) pentru a le aprinde rapid în nopțile în care se anunță îngheț sub 0°C.",
                        "Avertizare Livadă", 1,
                        "Florile pomilor sunt extrem de vulnerabile la înghețurile târzii de primăvară. Fumigenele pot salva recolta."
                    )
                )
            }

            Month.APRIL -> {
                recommendations.add(
                    GardenRecommendation(
                        "⚪ Capcane adezive albe & Scuturarea pomilor",
                        "Verifică capcanele albe din pruni și peri. Dimineața pe răcoare (sub 12°C), poți scutura ușor pomii pe o folie pentru a colecta adulții de viespe.",
                        "Protecție Bio Livadă", 1,
                        "Metode fizice de reducere a atacului de viespe fără chimicale."
                    )
                )
                recommendations.add(
                    GardenRecommendation(
                        "🔥 Pregătire fumigene anti-îngheț pentru Livadă (Înflorire pomi)",
                        "În perioada de înflorire a pomilor din livadă (martie - mai), urmăriți zilnic prognoza temperaturilor minime. Aveți pregătite la marginea livezii materialele pentru fumigene (paie umede, frunze, brichete fumigene) pentru a le aprinde rapid în nopțile în care se anunță îngheț sub 0°C.",
                        "Avertizare Livadă", 1,
                        "Florile pomilor sunt extrem de vulnerabile la înghețurile târzii de primăvară. Fumigenele pot salva recolta."
                    )
                )
            }

            Month.MAY, Month.JUNE -> {
                recommendations.add(
                    GardenRecommendation(
                        "🧹 Strângerea fructelor căzute (Mai - Iunie)",
                        "Adună periodic fructele tinere căzute prematur de sub pruni și peri. Larvele de viespe din interior nu trebuie lăsate să intre în sol pentru a ierna.",
                        "Igienizare Livadă", 1,
                        "Întrerupe ciclul dăunătorilor fără nicio substanță chimică."
                    )
                )
            }

            Month.MAY -> {
                recommendations.add(
                    GardenRecommendation(
                        "🔥 Pregătire fumigene anti-îngheț pentru Livadă (Înflorire pomi)",
                        "În perioada de înflorire a pomilor din livadă (martie - mai), urmăriți zilnic prognoza temperaturilor minime. Aveți pregătite la marginea livezii materialele pentru fumigene (paie umede, frunze, brichete fumigene) pentru a le aprinde rapid în nopțile în care se anunță îngheț sub 0°C.",
                        "Avertizare Livadă", 1,
                        "Florile pomilor sunt extrem de vulnerabile la înghețurile târzii de primăvară. Fumigenele pot salva recolta."
                    )
                )
                recommendations.add(
                    GardenRecommendation(
                        "Pregătirea culturilor de vară",
                        "Verifică răsadurile de tomate, ardei și vinete înainte de plantarea în grădină.",
                        "Răsaduri", 2,
                        "Plantarea în exterior depinde de riscul de îngheț și de temperatura solului."
                    )
                )
            }

            Month.JUNE, Month.JULY -> {
                recommendations.add(
                    GardenRecommendation(
                        "🚰 Irigare prin bandă (Martie – Octombrie)",
                        "Verifică necesarul de irigare prin bandă pentru paturile de legume și culturile de vară. Asigură udarea optimă la rădăcină în perioadele fără precipitații.",
                        "Irigare", 2,
                        "Irigarea prin bandă asigură aportul optim de apă la rădăcină în perioada caldă (Martie – Octombrie; noiembrie – februarie fiind oprite)."
                    )
                )
                recommendations.add(
                    GardenRecommendation(
                        "✂️ Tăieri în verde la Vița de Vie & Pomii Fructiferi",
                        "Efectuează lucrările în verde: plivit lăstari nefertili la vie, copilit, cârpitul lăstarilor și desfrunzit parțial în zona ciorchinilor. La pomi, ciupește lăstarii lacomi verticali pentru a permite luminii să pătrundă la fructe.",
                        "Tăieri în Verde", 1,
                        "Lucrările în verde aerisesc coroana/butucul și previn focarele de făinare și putregai."
                    )
                )
                recommendations.add(
                    GardenRecommendation(
                        "🌿 Tratament Bio Fitosanitar: Bicarbonat, Drojdie & Macerat de Urzică",
                        "În perioadele calde și cu umiditate, aplică preventiv tratamentul cu Bicarbonat de sodiu (50g/10L) + Săpun potasic/ulei alternativ cu Lapte/Zer (1L/9L apă) contra manei și făinării la vie și legume, respectiv Drojdie de bere (100g/10L) contra putregaiului cenușiu.",
                        "Tratamente Bio", 1,
                        "Protecție antifungică ecologică fără timp de pauză toxic."
                    )
                )
                recommendations.add(
                    GardenRecommendation(
                        "🌱 Planificator Culturi Succesive (Iulie - August)",
                        "Pe măsură ce eliberezi parcele sau paturi înălțate în iulie-august (recoltarea cepei, usturoiului, mazării sau cartofilor timpurii), pregătește solul și seamănă culturi succesive de toamnă: ridichi de toamnă, spanac, salată verde de toamnă, fasole pitică tardivă sau ceapă verde.",
                        "Culturi Succesive", 2,
                        "Utilizarea eficientă a spațiului liber după recolta timpurie pentru producție continuă în sezonul răcoros."
                    )
                )
            }

            Month.AUGUST -> {
                recommendations.add(
                    GardenRecommendation(
                        "Planificarea culturilor de toamnă",
                        "Verifică spațiile eliberate și posibilitatea înființării culturilor succesive.",
                        "Legume", 2,
                        "Unele culturi pot continua producția în sezonul răcoros."
                    )
                )
                recommendations.add(
                    GardenRecommendation(
                        "🌱 Planificator Culturi Succesive (Toamnă)",
                        "În august este momentul ideal pentru semănarea directă a culturilor de toamnă-iarnă (spanac, ridichi de lună/toamnă, salată de iarnă).",
                        "Culturi Succesive", 2,
                        "Asigură producție proaspătă în sezonul răcoros."
                    )
                )
            }

            Month.SEPTEMBER, Month.OCTOBER -> {
                recommendations.add(
                    GardenRecommendation(
                        "Pregătirea sezonului rece",
                        "Verifică pomii, vița-de-vie și culturile care necesită protecție la frig.",
                        "Livada", 2,
                        "Pregătirea din timp reduce riscurile sezonului rece."
                    )
                )
            }

            Month.NOVEMBER, Month.DECEMBER -> {
                recommendations.add(
                    GardenRecommendation(
                        "Protecția plantelor",
                        "Verifică protecția plantelor tinere și a culturilor sensibile la îngheț.",
                        "Protecție", 2,
                        "Temperaturile scăzute pot afecta plantele insuficient adaptate."
                    )
                )
                recommendations.add(
                    GardenRecommendation(
                        "Evaluarea sezonului",
                        "Notează rezultatele culturilor și observațiile pentru planul anului viitor.",
                        "Jurnal", 3,
                        "Istoricul ajută la îmbunătățirea planificării."
                    )
                )
            }
        }

        // Culturile declarate plantate: Existentă și Înființată sunt valori istorice echivalente.
        val establishedPlants = plants.filter {
            it.status in listOf("Existentă", "Plantată", "Înființată")
        }

        establishedPlants.forEach { plant ->
            val areaName = areas.firstOrNull { it.id == plant.areaId }?.name
                ?: "zonă nespecificată"
            val cropLabel = buildString {
                append(plant.name)
                if (plant.variety.isNotBlank()) append(" · ${plant.variety}")
                append(" · $areaName")
            }
            val varietyText = plant.variety.takeIf { it.isNotBlank() }
                ?.let { " Soi: $it." }.orEmpty()
            val plantingText = plant.plantingDate.takeIf { it.isNotBlank() }
                ?.let { " Data plantării înregistrată: $it." }.orEmpty()
            val sowingText = plant.sowingDate.takeIf { it.isNotBlank() }
                ?.let { " Data semănatului înregistrată: $it." }.orEmpty()
            val quantityText = if (plant.plantedCount > 0 || plant.plannedCount > 0) {
                " Cantitate plantată înregistrată: ${plant.plantedCount}; cantitate planificată: ${plant.plannedCount}."
            } else {
                " Cantitatea plantată nu este precizată."
            }

            val cropDescription = when {
                plant.name.contains("Tomate", ignoreCase = true) ||
                    plant.variety.contains("Tomate", ignoreCase = true) ->
                    "Urmărește umiditatea solului, aerisirea foliajului și apariția petelor pe frunze."
                plant.name.contains("Castraveți", ignoreCase = true) ||
                    plant.variety.contains("Castraveți", ignoreCase = true) ->
                    "Urmărește dezvoltarea vrejilor, susținerea lor și menține umiditatea solului cât mai constantă."
                plant.name.contains("Căpșun", ignoreCase = true) ||
                    plant.variety.contains("Căpșun", ignoreCase = true) ->
                    "Patul de căpșuni este amplasat afară în grădină (neacoperit). Urmărește umiditatea solului, plivește buruienile, curăță frunzele vechi uscate, controlează stolonii și aplică un strat de mulci/paie între rânduri pentru protecția fructelor."
                else ->
                    "Verifică periodic vigoarea plantei, culoarea frunzelor, umiditatea solului și eventualele semne de boli sau dăunători."
            }

            val visibleStatus = when (plant.status) {
                "Existentă", "Înființată" -> "Plantată"
                else -> plant.status
            }
            recommendations.add(
                GardenRecommendation(
                    title = "Monitorizarea culturii · $cropLabel",
                    description = "$cropDescription Zona: $areaName.$varietyText$plantingText$sowingText$quantityText",
                    category = "Cultură plantată",
                    priority = 2,
                    reason = "Cultura este înregistrată cu stadiul $visibleStatus; recomandarea folosește datele salvate pentru această cultură.",
                    areaName = areaName
                )
            )
        }

        // Culturile semănate sunt urmărite separat; nu li se recomandă repetarea semănatului.
        plants.filter { it.status == "Semănată" }.forEach { plant ->
            val areaName = areas.firstOrNull { it.id == plant.areaId }?.name
                ?: "zonă nespecificată"
            val varietyText = plant.variety.takeIf { it.isNotBlank() }
                ?.let { " Soi: $it." }.orEmpty()
            val sowingText = plant.sowingDate.takeIf { it.isNotBlank() }
                ?.let { " Data semănatului înregistrată: $it." }
                ?: " Data semănatului nu este înregistrată."

            recommendations.add(
                GardenRecommendation(
                    title = "Urmărește cultura semănată · ${plant.name} · $areaName" +
                        plant.variety.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
                    description = "Verifică răsărirea și evoluția plantelor, menține umiditatea potrivită și urmărește eventualele goluri în rând. Zona: $areaName.$varietyText$sowingText",
                    category = "Cultură semănată",
                    priority = 2,
                    reason = "Cultura este deja înregistrată ca semănată; nu propunem o nouă semănare doar pe baza calendarului.",
                    areaName = areaName
                )
            )
        }


        // Recomandări adaptate prognozei meteo
        forecast.forEach { day ->
            val dayLabel = "${day.date.dayOfMonth}.${day.date.monthValue}"

            // Avertizare îngheț în Livadă în perioada înfloririi (Martie - Mai)
            if (day.date.monthValue in 3..5 && day.minTemperature <= 2.0) {
                recommendations.add(
                    GardenRecommendation(
                        title = "🚨 PERICOL ÎNGHEȚ la Înflorire în Livadă! Pregătiți fumigenele! · $dayLabel",
                        description = "ALERTĂ LIVADĂ: Temperatura minimă prognozată pe $dayLabel scade la ${day.minTemperature}°C! Pomii fructiferi sunt în perioada sensibilă de înflorire/legare a rodului, iar gerul poate distruge florile. Pregătiți și aprindeți grămezile de fumigene / sobă de fum la marginea livezii în a doua jumătate a nopții pentru a proteja pomii.",
                        category = "Avertizare Îngheț Livadă",
                        priority = 1,
                        reason = "Pericol de îngheț târziu în perioada înfloririi pomilor. Se recomandă aprinderea fumigenelor pentru protecția florilor.",
                        scheduledDate = day.date,
                        areaName = "Livada"
                    )
                )
            } else if (day.minTemperature <= 0.0) {
                recommendations.add(
                    GardenRecommendation(
                        "Risc de îngheț · $dayLabel",
                        "Temperatura minimă prognozată este ${day.minTemperature.toInt()}°C. Verifică plantele sensibile și protejează răsadurile și culturile aflate efectiv în stadii sensibile la îngheț.",
                        "Avertizare meteo", 1,
                        "Prognoza indică temperaturi de îngheț.",
                        scheduledDate = day.date
                    )
                )
            }

            // Avertizări irigare prin bandă DOAR în perioada Martie - Octombrie (noiembrie - februarie oprite)
            if (day.date.monthValue in 3..10) {
                if (day.precipitationProbability >= 60 || day.weatherCode in listOf(51, 53, 55, 61, 63, 65, 66, 67, 80, 81, 82, 95, 96, 99)) {
                    recommendations.add(
                        GardenRecommendation(
                            title = "💧 NU irigați! Opriți banda de irigare · $dayLabel",
                            description = "Prognoza meteo indică o probabilitate de precipitații de ${day.precipitationProbability}% (ploaie). Opriți irigarea prin bandă pentru a evita excesul de apă la rădăcini și risipirea resursei.",
                            category = "Irigare",
                            priority = 1,
                            reason = "Ploaia prognozată suplinește udarea prin bandă.",
                            scheduledDate = day.date
                        )
                    )
                } else if (day.maxTemperature >= 28.0 && day.precipitationProbability < 40) {
                    recommendations.add(
                        GardenRecommendation(
                            title = "🚰 Irigare necesară prin bandă · $dayLabel",
                            description = "Temperatura maximă prognozată este ${day.maxTemperature.toInt()}°C fără ploaie semnificativă. Porniți irigarea prin bandă dimineața devreme sau seara.",
                            category = "Irigare",
                            priority = 1,
                            reason = "Condițiile calde și uscate cer pornirea irigării prin bandă.",
                            scheduledDate = day.date
                        )
                    )
                }
            }

            if (day.maxTemperature >= 32.0) {
                recommendations.add(
                    GardenRecommendation(
                        "Caniculă · $dayLabel",
                        "Maxima prognozată este ${day.maxTemperature.toInt()}°C. Verifică umiditatea solului, aerisește serele și protejează culturile sensibile de arșiță.",
                        "Avertizare meteo", 1,
                        "Temperaturile ridicate pot provoca stres termic plantelor.",
                        scheduledDate = day.date
                    )
                )
            }

            if (day.weatherCode in listOf(95, 96, 99)) {
                recommendations.add(
                    GardenRecommendation(
                        "Furtună posibilă · $dayLabel",
                        "Verifică susținerea plantelor înalte, spalierelor și structurilor expuse. Asigură obiectele ușoare din grădină.",
                        "Avertizare meteo", 1,
                        "Prognoza indică furtună, posibil cu grindină.",
                        scheduledDate = day.date
                    )
                )
            }
        }

        // Calendar agricol personalizat pentru culturile planificate
        val plannedPlants = plants.filter { it.status == "Planificată" }

        plannedPlants.forEach { plant ->
            val areaName = areas.firstOrNull { it.id == plant.areaId }?.name ?: "zonă nespecificată"
            CropCalendar.upcomingActivities(plant.name, plant.variety, date, 365)
                .forEach { activity ->
                    val activityName = when (activity.activity) {
                        CropActivity.INDOOR_SOWING -> "Semănat în răsadniță (alveole)"
                        CropActivity.DIRECT_SOWING -> "Semănat direct"
                        CropActivity.TRANSPLANTING -> "Transplantare"
                        CropActivity.SUCCESSION_SOWING -> "Semănat succesiv"
                        CropActivity.AUTUMN_PLANTING -> "Plantare de toamnă"
                    }

                    val until = date.plusDays(365)
                    val occurrenceYear = (date.year..until.year).firstOrNull { year ->
                        val candidateStart = LocalDate.of(
                            year, activity.startMonth, activity.startDay
                        )
                        val candidateEnd = LocalDate.of(
                            year, activity.endMonth, activity.endDay
                        )
                        !candidateEnd.isBefore(date) && !candidateStart.isAfter(until)
                    } ?: return@forEach

                    val start = LocalDate.of(
                        occurrenceYear, activity.startMonth, activity.startDay
                    )
                    val end = LocalDate.of(
                        occurrenceYear, activity.endMonth, activity.endDay
                    )

                    val dateLabel = if (start.year == end.year) {
                        "${start.dayOfMonth}.${start.monthValue} – ${end.dayOfMonth}.${end.monthValue}.${end.year}"
                    } else {
                        "${start.dayOfMonth}.${start.monthValue}.${start.year} – ${end.dayOfMonth}.${end.monthValue}.${end.year}"
                    }

                    // Prima zi permisă din interval sau, dacă este necesar,
                    // prima zi permisă după încheierea intervalului.
                    val firstCandidate = if (start.isBefore(date)) date else start

                    val suggestedDate = generateSequence(firstCandidate) {
                        it.plusDays(1)
                    }.first { candidate ->
                        !OrthodoxCalendar.isRestDay(candidate) &&
                        forecast.none { it.date == candidate && (it.precipitationProbability >= 70 || it.weatherCode in listOf(95, 96, 99)) }
                    }

                    val suggestedDateLabel =
                        "${suggestedDate.dayOfMonth}.${suggestedDate.monthValue}.${suggestedDate.year}"

                    val schedulingNote = if (suggestedDate.isAfter(end)) {
                        " Intervalul agronomic inițial s-a încheiat; data propusă este următoarea zi disponibilă."
                    } else {
                        ""
                    }

                    val isIndoorSowing = activity.activity == CropActivity.INDOOR_SOWING
                    val advanceNoticeDate = start.minusDays(14)
                    val isInsideAdvanceWindow = isIndoorSowing && !date.isBefore(advanceNoticeDate) && !date.isAfter(start)

                    val titlePrefix = if (isInsideAdvanceWindow) "Semănat în răsadniță / alveole (în 2 săptămâni)" else activityName
                    val varietyLabel = plant.variety.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""

                    recommendations.add(
                        GardenRecommendation(
                            title = "$titlePrefix · ${plant.name}$varietyLabel · $areaName",
                            description = "Perioadă recomandată: $dateLabel. " +
                                if (isInsideAdvanceWindow) "Se apropie perioada de semănat în răsadniță în zona $areaName (începând cu ${start.dayOfMonth}.${start.monthValue}). Pregătește alveolele, pământul și semințele."
                                else "Zi propusă: $suggestedDateLabel.$schedulingNote ${activity.instructions} ${activity.conditions}",
                            category = if (isInsideAdvanceWindow) "Răsadniță (Alveole)" else "Calendar agricol $occurrenceYear",
                            priority = if (isInsideAdvanceWindow) 1 else 2,
                            reason = if (isInsideAdvanceWindow) "Atenționare cu 2 săptămâni înainte pentru semănatul în răsadniță / alveole pentru cultura planificată în $areaName."
                                else "Recomandare pentru cultura planificată în zona $areaName, adaptată calendarului agricol local.",
                            scheduledDate = suggestedDate,
                            areaName = areaName
                        )
                    )
                }
        }

        // Calendar anual pentru întreținerea grădinii, livezii și viței-de-vie
        val maintenanceActivities =
            GardenMaintenanceCalendar.upcomingActivities(date, 365)

        maintenanceActivities.forEach { scheduled ->
            val firstCandidate = if (scheduled.start.isBefore(date)) {
                date
            } else {
                scheduled.start
            }

            val requiresDryWeather = scheduled.entry.requiresDryWeather

            val candidates = generateSequence(firstCandidate) {
                it.plusDays(1)
            }.takeWhile { !it.isAfter(scheduled.end) }

            val availableDates = candidates.filter { candidate ->
                !OrthodoxCalendar.isRestDay(candidate) &&
                (!requiresDryWeather || forecast.none {
                    it.date == candidate && it.precipitationProbability >= 70
                })
            }

            val suggestedDate = availableDates.firstOrNull()

            if (suggestedDate == null) {
                recommendations.add(
                    GardenRecommendation(
                        title = "Reevaluează: ${scheduled.entry.title}",
                        description =
                            "Perioada recomandată este " +
                            "${scheduled.start.dayOfMonth}.${scheduled.start.monthValue} – " +
                            "${scheduled.end.dayOfMonth}.${scheduled.end.monthValue}." +
                            " Nu a fost identificată o zi disponibilă potrivită în interval. " +
                            "Verifică vremea și condițiile înainte de programare.",
                        category = "Întreținere anuală",
                        priority = scheduled.entry.priority,
                        reason = "Nu propunem o dată în afara intervalului agronomic " +
                            "sau într-o zi de repaus."
                    )
                )
            } else {
                val periodLabel =
                    "${scheduled.start.dayOfMonth}.${scheduled.start.monthValue}.${scheduled.start.year}" +
                    " – ${scheduled.end.dayOfMonth}.${scheduled.end.monthValue}.${scheduled.end.year}"

                val suggestedDateLabel =
                    "${suggestedDate.dayOfMonth}.${suggestedDate.monthValue}.${suggestedDate.year}"

                recommendations.add(
                    GardenRecommendation(
                        title = "${scheduled.entry.area} · ${scheduled.entry.title}",
                        description =
                            "Perioadă recomandată: $periodLabel. " +
                            "Zi propusă: $suggestedDateLabel. " +
                            "${scheduled.entry.instructions} ${scheduled.entry.conditions}",
                        category = "Întreținere anuală",
                        priority = scheduled.entry.priority,
                        reason = "Data respectă intervalul recomandat și exclude duminicile și sărbătorile ortodoxe" +
                            if (requiresDryWeather) " și ține cont de zilele ploioase prognozate." else ".",
                        scheduledDate = suggestedDate,
                        areaName = scheduled.entry.area
                    )
                )
            }
        }

        // Avertizări individuale pentru semănat în alveole și replantare în grădină pentru fiecare plantă
        val allCropsAndVarieties = buildSet {
            seeds.forEach { add(it.crop to it.variety) }
            seedlingBatches.forEach { add(it.crop to it.variety) }
            plants.forEach { add(it.name to it.variety) }
            plannedPlants.forEach { add(it.name to it.variety) }
            CropCalendar.entries.forEach { add(it.crop to "") }
        }

        allCropsAndVarieties.forEach { (crop, variety) ->
            val upcomingActivities = CropCalendar.upcomingActivities(crop, variety, date, 365)

            // 1. Semănat în alveole / răsadniță
            upcomingActivities.filter { it.activity == CropActivity.INDOOR_SOWING }.forEach { activity ->
                val start = LocalDate.of(date.year, activity.startMonth, activity.startDay)
                val advanceNoticeDate = start.minusDays(14)

                if (!date.isBefore(advanceNoticeDate) && !date.isAfter(start.plusDays(15))) {
                    val suggestedDate = generateSequence(maxOf(date, start)) { it.plusDays(1) }
                        .first { candidate ->
                            !OrthodoxCalendar.isRestDay(candidate) &&
                            forecast.none { it.date == candidate && (it.precipitationProbability >= 70 || it.weatherCode in listOf(95, 96, 99)) }
                        }

                    val varietyLabel = variety.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""

                    recommendations.add(
                        GardenRecommendation(
                            title = "🌱 Pregătire semănat în alveole · $crop$varietyLabel",
                            description = "Se apropie perioada de semănat în tăvițe alveolare sau pahare de plastic (în casă) pentru $crop${variety.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""}.\n\n${getIndoorSowingInstructions(crop)}\n\n📅 Perioada optimă de semănat în casă începe din ${start.dayOfMonth}.${start.monthValue}.${start.year}.",
                            category = "Răsaduri (Alveole)",
                            priority = 1,
                            reason = "Avertizare individuală pentru semănatul în alveole / pahare de plastic în casă la $crop, incluzând condițiile detaliate de udare, temperatură și lumină.",
                            scheduledDate = suggestedDate
                        )
                    )
                }
            }

            // 2. Replantare în grădină
            upcomingActivities.filter { it.activity in listOf(CropActivity.TRANSPLANTING, CropActivity.AUTUMN_PLANTING) }.forEach { activity ->
                val start = LocalDate.of(date.year, activity.startMonth, activity.startDay)
                val advanceNoticeDate = start.minusDays(14)

                if (!date.isBefore(advanceNoticeDate) && !date.isAfter(start.plusDays(15))) {
                    val suggestedDate = generateSequence(maxOf(date, start)) { it.plusDays(1) }
                        .first { candidate ->
                            !OrthodoxCalendar.isRestDay(candidate) &&
                            forecast.none { it.date == candidate && (it.precipitationProbability >= 70 || it.weatherCode in listOf(95, 96, 99)) }
                        }

                    val varietyLabel = variety.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""

                    recommendations.add(
                        GardenRecommendation(
                            title = "🌿 Pregătire replantare în grădină · $crop$varietyLabel",
                            description = "Răsadurile de $crop${variety.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""} vor putea fi replantate în grădină începând cu data de ${start.dayOfMonth}.${start.monthValue}.${start.year}. Aclimatizați treptat răsadurile (scose afară ziua) și pregătiți solul și spalierele/tutorii.",
                            category = "Replantare Grădină",
                            priority = 1,
                            reason = "Avertizare individuală pentru transplantarea în grădină la $crop după trecerea riscului de îngheț.",
                            scheduledDate = suggestedDate
                        )
                    )
                }
            }
        }

        // Recomandări de tratamente bio preventive și fertilizare ecologică (cu 2 săptămâni înainte de sezoanele cheie)
        val bioTreatments = listOf(
            Triple(
                Month.MARCH to 1,
                "Tratament preventiv bio: Ulei horticol (Pomi și Vie)",
                "Se aplică în repaus vegetativ (primăvara timpurie, înainte de mugurire, la temperaturi > 5°C) pentru combaterea dăunătorilor iernați (păduchi lânoși, acarieni, ouă de afide).\n\n🧪 Rețetă bio: Diluează 15-20 ml de ulei horticol ecologic la 1 litru de apă (1.5-2%). Pulverizează fin pe toată scoarța pomilor și a butucilor de vie în zi uscată, fără îngheț."
            ),
            Triple(
                Month.APRIL to 1,
                "Tratament bio vie și pomi: Zeamă bordeleză (Prevenire Mană)",
                "Tratament ecologic clasic cu cupru pentru protecția foliară a viței-de-vie și a pomilor împotriva manei și a altor boli fungice.\n\n🧪 Rețetă bio (1%): Dizolvă 100g de sulfat de cupru (piatră vânătă) în 5 litri de apă călduță (în recipient non-metalic) și 100g de var stins în alți 5 litri de apă. Toarnă lapte de var peste soluția de cupru amestecând continuu. Pulverizează fin pe vie și pomi în repaus sau preventiv."
            ),
            Triple(
                Month.APRIL to 15,
                "Fertilizare foliară bio: Macerat de urzică (Creștere și Azot)",
                "Excelent stimulator de creștere și îngrășământ natural bogat în azot și minerale pentru legume, fructe și arbuști.\n\n🧪 Rețetă bio: Pune 1 kg de urzică proaspătă (sau 200g uscată) în 10 litri de apă neclorinată. Lasă la fermentat 7-10 zile, amestecând zilnic (până nu mai face spumă). Diluează 1 litru de macerat strecurat în 10 litri de apă și pulverizează foliar sau udă la rădăcină."
            ),
            Triple(
                Month.MAY to 1,
                "Tratament bio vie: Sulf muiabil (Prevenire Oidium / Făinare)",
                "Tratament ecologic pe bază de sulf pentru combaterea făinării la vița-de-vie.\n\n🧪 Rețetă bio: Dizolvă 30-40g de sulf muiabil ecologic în 10 litri de apă. Aplică preventiv pe lăstarii tineri de vie în zile cu temperaturi sub 25°C."
            ),
            Triple(
                Month.MAY to 10,
                "Tratament preventiv bio: Lapte și apă (Prevenire Făinare / Mană)",
                "Recomandat preventiv pentru tomate, castraveți și curcubacee împotriva bolilor fungice.\n\n🧪 Rețetă bio: Amestecă 1 parte lapte crud (nepasteurizat) cu 9 părți apă (raport 1:9). Pulverizează preventiv pe frunze dimineața, o dată pe săptămână, în zile însorite (proteinele din lapte acționează ca barieră naturală antifungică)."
            ),
            Triple(
                Month.MAY to 20,
                "Tratament bio fortifiant: Macerat de Coada-calului (Siliciu)",
                "Decoct sau macerat natural bogat în siliciu care întărește pereții celulari ai viței-de-vie și legumelor împotriva bolilor.\n\n🧪 Rețetă bio: Fierbe 1 kg de plantă proaspătă (sau 150g uscată) în 10 litri de apă timp de 30 minute, apoi lasă la infuzat 24 ore. Diluează 1 litru din acest decoct în 5 litri de apă și pulverizează pe frunze."
            ),
            Triple(
                Month.JUNE to 1,
                "Tratament bio insecticid: Neemex (Protecție dăunători și afide)",
                "Extract vegetal pur din semințe de Neem pentru combaterea ecologică a afidelor, muștelor albe și acarienilor.\n\n🧪 Rețetă bio: Adaugă 3-5 ml de Neemex și câteva picături de săpun ecologic lichid (ca adeziv) la 1 litru de apă călduță. Omogenizează bine și pulverizează seara pe ambele fețe ale frunzelor."
            ),
            Triple(
                Month.JUNE to 20,
                "Tratament bio antifungic: Bicarbonat de sodiu cu săpun",
                "Efect preventiv ridicat împotriva manei, făinării și a petelor negre pe frunze.\n\n🧪 Rețetă bio: Dizolvă 1 linguriță de bicarbonat de sodiu și 1 linguriță de săpun negru sau ecologic (adherent) în 1 litru de apă. Pulverizează fin pe culturile sensibile în perioadele cu umiditate ridicată."
            ),
            Triple(
                Month.JULY to 1,
                "Stimulare sol și rădăcini bio: Extract de Drojdie de bere",
                "Stimulează activitatea microbiană din sol și oferă un aport puternic de vitamine din complexul B și nutrienți pentru legumele active.\n\n🧪 Rețetă bio: Dizolvă 100g de drojdie proaspătă și 2 linguri de zahăr în 10 litri de apă călduță. Lăsă la așezat 24 de ore la soare, apoi diluează 1 litru din acest amestec în 5 litri de apă și udă la rădăcina plantelor."
            )
        )

        bioTreatments.forEach { (target, title, description) ->
            val start = LocalDate.of(date.year, target.first, target.second)
            val advanceNoticeDate = start.minusDays(14)

            if (!date.isBefore(advanceNoticeDate) && !date.isAfter(start.plusDays(7))) {
                val suggestedDate = generateSequence(maxOf(date, start)) { it.plusDays(1) }
                    .first { candidate ->
                        !OrthodoxCalendar.isRestDay(candidate) &&
                        forecast.none { it.date == candidate && (it.precipitationProbability >= 70 || it.weatherCode in listOf(95, 96, 99)) }
                    }

                recommendations.add(
                    GardenRecommendation(
                        title = title,
                        description = description,
                        category = "Tratamente & Nutriție Bio",
                        priority = 2,
                        reason = "Recomandare agronomică ecologică programată în perioada optimă de prevenție și nutriție pentru culturile active.",
                        scheduledDate = suggestedDate
                    )
                )
            }
        }

        // Anticipare cu 2 săptămâni înainte pentru tăieri la pomi/arbuști și copilit
        val pruningAndSuckeringAlerts = listOf(
            Triple(
                Month.FEBRUARY to 15,
                "Pregătește tăierile de iarnă/primăvară la pomi și arbuști (în 2 săptămâni)",
                "Perioada optimă pentru tăierile de fructificare și igienizare la pomii fructiferi și arbuști începe în curând. Îndepărtează ramurile uscate, bolnave sau care se intersectează.\n\n✂️ Sfat: Evită tăierile pe ger puternic; aplică mastic de rănire sau zeamă bordeleză pe tăieturile mai mari."
            ),
            Triple(
                Month.JUNE to 1,
                "Pregătește copilitul și palisarea (în 2 săptămâni)",
                "Culturile de tomate și alte legume vrejioase vor intra în perioada de creștere intensă a lăstarilor laterali. Pregătește-te pentru copilit și legarea de tutori.\n\n✂️ Sfat: Copilește dimineața pe vreme uscată pentru ca rănile să se cicatrizeze rapid."
            )
        )

        pruningAndSuckeringAlerts.forEach { (target, title, description) ->
            val start = LocalDate.of(date.year, target.first, target.second)
            val advanceNoticeDate = start.minusDays(14)

            if (!date.isBefore(advanceNoticeDate) && !date.isAfter(start.plusDays(7))) {
                val suggestedDate = generateSequence(maxOf(date, start)) { it.plusDays(1) }
                    .first { candidate ->
                        !OrthodoxCalendar.isRestDay(candidate) &&
                        forecast.none { it.date == candidate && (it.precipitationProbability >= 70 || it.weatherCode in listOf(95, 96, 99)) }
                    }

                recommendations.add(
                    GardenRecommendation(
                        title = title,
                        description = description,
                        category = "Tăieri & Întreținere",
                        priority = 1,
                        reason = "Calendarul agricol indică începerea lucrărilor de tăiere sau copilit în 2 săptămâni.",
                        scheduledDate = suggestedDate
                    )
                )
            }
        }

        // Recomandări pentru culturi succesive (succesiunea pe aceeași parcelă după recoltare)
        val successionAlerts = listOf(
            Triple(
                Month.JUNE to 1,
                "Cultură succesivă după culturile de primăvară (Salată / Spanac / Ridichi)",
                "Spațiile eliberate după recoltarea culturilor de primăvară pot fi refolosite imediat. Poți semăna sau planta în succesiune: fasole oloagă, castraveți, ridichi de toamnă sau varză târzie."
            ),
            Triple(
                Month.AUGUST to 1,
                "Cultură succesivă de toamnă după culturile de vară",
                "După recoltarea primului rând de legume de vară, poți înființa culturi succesive pentru toamnă: spanac de toamnă, salată, ridichi negre sau facelia ca îngrășământ verde."
            )
        )

        successionAlerts.forEach { (target, title, description) ->
            val start = LocalDate.of(date.year, target.first, target.second)
            val advanceNoticeDate = start.minusDays(14)

            if (!date.isBefore(advanceNoticeDate) && !date.isAfter(start.plusDays(10))) {
                val suggestedDate = generateSequence(maxOf(date, start)) { it.plusDays(1) }
                    .first { candidate ->
                        !OrthodoxCalendar.isRestDay(candidate) &&
                        forecast.none { it.date == candidate && (it.precipitationProbability >= 70 || it.weatherCode in listOf(95, 96, 99)) }
                    }

                recommendations.add(
                    GardenRecommendation(
                        title = title,
                        description = description,
                        category = "Succesiunea culturilor",
                        priority = 2,
                        reason = "Calendarul agricol și principiile de rotație recomandă utilizarea eficientă a parcelelor eliberate prin culturi succesive.",
                        scheduledDate = suggestedDate
                    )
                )
            }
        }

        // Avertizări pentru rărirea fructelor / normarea rodului la pomi fructiferi
        val fruitThinningAlerts = listOf(
            Triple(
                Month.MAY to 20,
                "Rărirea fructelor / Normarea rodului (Pomi fructiferi)",
                "După legarea rodului (în perioada mai-iunie), pomii fructiferi (măr, păr, piersic, prun etc.) au adesea un surplus de fructe micuțe.\n\n🍏 Sfat agronom: Rărirea fructelor (lăsând de obicei 1 singur fruct pe buchet sau la o distanță de 10-15 cm pe lăstar) previne epuizarea pomului, ruperi de ramuri sub greutate și asigură fructe mari, uniform dezvoltate, sănătoase și dulci."
            )
        )

        fruitThinningAlerts.forEach { (target, title, description) ->
            val start = LocalDate.of(date.year, target.first, target.second)
            val advanceNoticeDate = start.minusDays(14)

            if (!date.isBefore(advanceNoticeDate) && !date.isAfter(start.plusDays(10))) {
                val suggestedDate = generateSequence(maxOf(date, start)) { it.plusDays(1) }
                    .first { candidate ->
                        !OrthodoxCalendar.isRestDay(candidate) &&
                        forecast.none { it.date == candidate && (it.precipitationProbability >= 70 || it.weatherCode in listOf(95, 96, 99)) }
                    }

                recommendations.add(
                    GardenRecommendation(
                        title = title,
                        description = description,
                        category = "Normarea rodului",
                        priority = 1,
                        reason = "Perioada optimă pentru rărirea fructelor la pomi (normarea rodului) începe în curând; această lucrare îmbunătățește calitatea recoltei.",
                        scheduledDate = suggestedDate
                    )
                )
            }
        }

        // Avertizări pentru altoiri la pomi și viță-de-vie
        val graftingAlerts = listOf(
            Triple(
                Month.MARCH to 20,
                "Perioada de altoire în primăvară (Pomi fructiferi și Viță-de-vie)",
                "Perioada ideală pentru altoirea în despicătură sau sub scoarță la pomi și viță-de-vie, înainte sau în timpul pornirii în vegetație.\n\n🌱 Sfat bio: Folosește ramuri altoi păstrate în beci/nisip și aplică mastic de altoit pentru etanșarea rănilor."
            )
        )

        graftingAlerts.forEach { (target, title, description) ->
            val start = LocalDate.of(date.year, target.first, target.second)
            val advanceNoticeDate = start.minusDays(14)

            if (!date.isBefore(advanceNoticeDate) && !date.isAfter(start.plusDays(10))) {
                val suggestedDate = generateSequence(maxOf(date, start)) { it.plusDays(1) }
                    .first { candidate ->
                        !OrthodoxCalendar.isRestDay(candidate) &&
                        forecast.none { it.date == candidate && (it.precipitationProbability >= 70 || it.weatherCode in listOf(95, 96, 99)) }
                    }

                recommendations.add(
                    GardenRecommendation(
                        title = title,
                        description = description,
                        category = "Altoiri & Întreținere",
                        priority = 1,
                        reason = "Calendarul agricol indică fereastra optimă pentru lucrările de altoire în primăvară.",
                        scheduledDate = suggestedDate
                    )
                )
            }
        }

        // Verificarea inventarului de semințe
        if (seeds.isEmpty()) {
            recommendations.add(
                GardenRecommendation(
                    "Completează inventarul de semințe",
                    "Nu ai înregistrat încă loturi de semințe. Adaugă culturile, soiurile și cantitățile disponibile.",
                    "Inventar semințe", 3,
                    "Inventarul permite verificarea semințelor disponibile pentru calendarul agricol."
                )
            )
        }

        seeds.filter { it.expiryYear != null && it.expiryYear < date.year }
            .forEach { seed ->
                recommendations.add(
                    GardenRecommendation(
                        "Semințe cu termen depășit: ${seed.crop}",
                        "Lotul ${seed.variety.ifBlank { "fără soi precizat" }} are anul de expirare ${seed.expiryYear}. Verifică germinația înainte de semănat.",
                        "Inventar semințe", 2,
                        "Anul de expirare înregistrat este anterior anului curent."
                    )
                )
            }

        seeds.filter { it.expiryYear == date.year }
            .forEach { seed ->
                recommendations.add(
                    GardenRecommendation(
                        "Verifică semințele: ${seed.crop}",
                        "Lotul ${seed.variety.ifBlank { "fără soi precizat" }} ajunge la termenul de expirare în ${date.year}. Verifică germinația și planifică folosirea lui.",
                        "Inventar semințe", 3,
                        "Anul de expirare înregistrat este anul curent."
                    )
                )
            }

        if (areas.none { it.type == "Legume" }) {
            recommendations.add(
                GardenRecommendation(
                    "Inventarul zonelor",
                    "Nu există zone de legume înregistrate.",
                    "Inventar", 3,
                    "Asistentul folosește zonele existente pentru recomandări."
                )
            )
        }

        // Păstrează recomandările individuale și elimină doar duplicatele exacte.
        return recommendations
            .filterNot { recommendation ->
                recommendation.scheduledDate != null &&
                    activeTasks.any {
                        it.title == recommendation.title &&
                            it.dueDate == recommendation.scheduledDate.toString()
                    }
            }
            .distinctBy { Triple(it.scheduledDate, it.category, it.title) }
            .sortedWith(
                compareBy<GardenRecommendation> { it.scheduledDate == null }
                    .thenBy { it.scheduledDate ?: LocalDate.MAX }
                    .thenBy { it.priority }
                    .thenBy { it.title }
            )
    }

    private fun getIndoorSowingInstructions(cropName: String): String {
        val lower = cropName.lowercase()
        return when {
            lower.contains("tomate") -> 
                "🌱 Metodă: Semănat în tăvițe alveolare sau pahare de plastic în casă la 0.5-1 cm adâncime în substrat fin și umed.\n💧 Udare: Moderată, prin pulverizare fină (evitați excesul de umezeală).\n🌡️ Temperatură: 20–24°C constant până la răsărire, apoi 16–18°C ziua / 14°C noaptea.\n💡 Lumină: Puternică (12–14 ore/zi pe pervaz însorit sau sub lampă fitosanitară)."

            lower.contains("ardei") || lower.contains("gogoşar") || lower.contains("gogoșari") || lower.contains("kapia") ->
                "🌱 Metodă: Semănat în alveole sau pahare de plastic în casă la 1 cm adâncime, în substrat cald și afânat.\n💧 Udare: Cu apă călduță, menținând solul reavăn.\n🌡️ Temperatură: 24–28°C pentru germinare (căldură constantă), apoi 20–22°C.\n💡 Lumină: Lumină directă, plină, ferit de curenți de aer reci."

            lower.contains("vinete") ->
                "🌱 Metodă: Semănat în alveole sau pahare de plastic în casă, la 1 cm adâncime.\n💧 Udare: Fină cu apă călduță.\n🌡️ Temperatură: 25–28°C până la răsărire, apoi 21–23°C.\n💡 Lumină: Expunere maximă la lumină, minimum 12 ore/zi."

            lower.contains("castravete") || lower.contains("castraveţi") || lower.contains("castraveți") ->
                "🌱 Metodă: Semănat în pahare de plastic individuale sau alveole mari (câte 1-2 semințe la 1.5 cm adâncime în casă).\n💧 Udare: Constantă, cu apă călduță.\n🌡️ Temperatură: 22–25°C până la răsărire, apoi 18–20°C.\n💡 Lumină: Lumină vie, direct pe pervaz."

            lower.contains("ţelină") || lower.contains("țelină") ->
                "🌱 Metodă: Semănat la suprafața substratului în tăvițe alveolare în casă (semințele mici au nevoie de lumină pentru germinare, nu se acoperă cu pământ greu).\n💧 Udare: Prin pulverizare foarte fină, umiditate constantă.\n🌡️ Temperatură: 18–22°C.\n💡 Lumină: Abundentă."

            lower.contains("busuioc") || lower.contains("cimbru") ->
                "🌱 Metodă: Semănat în alveole sau pahare în casă, presărat fin la suprafață și presat ușor.\n💧 Udare: Fină prin pulverizare.\n🌡️ Temperatură: 20–22°C.\n💡 Lumină: Directă pe pervaz."

            else ->
                "🌱 Metodă: Semănat în tăvițe alveolare sau pahare de plastic în casă, în substrat nutritiv ușor și afânat.\n💧 Udare: Moderată, menținând solul constant reavăn prin pulverizare.\n🌡️ Temperatură: 20–22°C pentru germinare.\n💡 Lumină naturală puternică."
        }
    }
}
