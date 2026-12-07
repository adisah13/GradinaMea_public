package ro.gradinamea.advisor

data class ExtendedPlantKnowledge(
    val crop: String,
    val scientificName: String,
    val botanicalFamily: String,
    val sowingWindow: String,
    val germinationTemp: String,
    val sowingDepthCm: Double,
    val emergenceDays: String,
    val seedlingAgeDays: String,
    val outdoorPlantingWindow: String,
    val sunRequirement: String,
    val waterRequirement: String,
    val daysToHarvest: String,
    val companionPlants: String,
    val incompatiblePlants: String,
    val commonPests: String,
    val infoSource: String = "Bază Agronomică Națională",
    val verificationStatus: String = "CONFIRMAT"
)

object PlantKnowledgeBase {

    val knowledge = listOf(
        ExtendedPlantKnowledge(
            crop = "Tomate",
            scientificName = "Solanum lycopersicum",
            botanicalFamily = "Solanaceae",
            sowingWindow = "1 Februarie – 15 Martie (Spațiu protejat / Răsadniță)",
            germinationTemp = "20 – 25 °C",
            sowingDepthCm = 0.5,
            emergenceDays = "6 – 10 zile",
            seedlingAgeDays = "50 – 60 zile (cu 7 zile de călire)",
            outdoorPlantingWindow = "10 Mai – 25 Mai (După ultimul îngheț)",
            sunRequirement = "Soare plin (min. 6-8 ore/zi)",
            waterRequirement = "Mediu spre ridicat (udare la sol/picurare)",
            daysToHarvest = "70 – 90 zile de la transplantare",
            companionPlants = "Busuioc, Crăițe, Gălbenele, Pătrunjel, Morcov",
            incompatiblePlants = "Cartof, Mărar, Fenicul, Nuc",
            commonPests = "Mana tomatelor, Omida fructelor, Afide, Musketa albă"
        ),
        ExtendedPlantKnowledge(
            crop = "Ardei",
            scientificName = "Capsicum annuum",
            botanicalFamily = "Solanaceae",
            sowingWindow = "1 Februarie – 1 Martie (Răsadniță încălzită)",
            germinationTemp = "22 – 28 °C",
            sowingDepthCm = 0.5,
            emergenceDays = "8 – 14 zile",
            seedlingAgeDays = "60 – 70 zile",
            outdoorPlantingWindow = "15 Mai – 30 Mai (Sol cald > 15°C)",
            sunRequirement = "Soare plin",
            waterRequirement = "Umiditate constantă la sol",
            daysToHarvest = "75 – 95 zile de la transplantare",
            companionPlants = "Busuioc, Ceapă, Morcov, Cimbru",
            incompatiblePlants = "Fasole urcătoare, Fenicul",
            commonPests = "Afide, păianjenul roșu, putregaiul cenusiu"
        ),
        ExtendedPlantKnowledge(
            crop = "Vinete",
            scientificName = "Solanum melongena",
            botanicalFamily = "Solanaceae",
            sowingWindow = "1 Februarie – 20 Februarie (Răsadniță încălzită)",
            germinationTemp = "24 – 28 °C",
            sowingDepthCm = 0.5,
            emergenceDays = "10 – 15 zile",
            seedlingAgeDays = "65 – 75 zile",
            outdoorPlantingWindow = "15 Mai – 30 Mai (Foarte sensibilă la frig)",
            sunRequirement = "Soare plin și adăpost de vânt",
            waterRequirement = "Ridicat (fără stres hidric)",
            daysToHarvest = "80 – 100 zile de la transplantare",
            companionPlants = "Fasole pitică, Galbenele, Cimbru",
            incompatiblePlants = "Cartof, Tomate",
            commonPests = "Gândacul de Colorado, Afide, Musketa albă"
        ),
        ExtendedPlantKnowledge(
            crop = "Morcov",
            scientificName = "Daucus carota",
            botanicalFamily = "Apiaceae",
            sowingWindow = "1 Martie – 15 Aprilie (Semănat direct afară)",
            germinationTemp = "10 – 20 °C",
            sowingDepthCm = 1.0,
            emergenceDays = "12 – 21 zile",
            seedlingAgeDays = "Fără răsad (Semănat direct în sol)",
            outdoorPlantingWindow = "1 Martie – 15 Mai (Semănat direct)",
            sunRequirement = "Soare plin spre semiumbră",
            waterRequirement = "Umiditate moderată în sol afânat",
            daysToHarvest = "70 – 110 zile de la semănat",
            companionPlants = "Ceapă, Praz, Salată, Rozmarin, Mazăre",
            incompatiblePlants = "Mărar, Pătrunjel, Păstârnac",
            commonPests = "Musca morcovului, Nematozi"
        ),
        ExtendedPlantKnowledge(
            crop = "Mazăre",
            scientificName = "Pisum sativum",
            botanicalFamily = "Fabaceae",
            sowingWindow = "20 Februarie – 10 Aprilie (Semănat direct afară)",
            germinationTemp = "8 – 18 °C",
            sowingDepthCm = 3.0,
            emergenceDays = "7 – 12 zile",
            seedlingAgeDays = "Fără răsad (Semănat direct)",
            outdoorPlantingWindow = "1 Martie – 15 Aprilie (Tolerează frigul ușor)",
            sunRequirement = "Soare plin sau umbră parțială",
            waterRequirement = "Mediu (important la înflorire)",
            daysToHarvest = "60 – 75 zile de la semănat",
            companionPlants = "Morcov, Ridichi, Castraveți, Porumb",
            incompatiblePlants = "Ceapă, Usturoi, Praz",
            commonPests = "Gărgărița mazărei, Făinarea mazărei"
        ),
        ExtendedPlantKnowledge(
            crop = "Căpșuni",
            scientificName = "Fragaria × ananassa",
            botanicalFamily = "Rosaceae",
            sowingWindow = "August – Septembrie (sau Martie-Aprilie stoloni)",
            germinationTemp = "15 – 20 °C",
            sowingDepthCm = 0.2,
            emergenceDays = "14 – 25 zile",
            seedlingAgeDays = "Stoloni înrădăcinați",
            outdoorPlantingWindow = "15 Martie – 30 Aprilie sau 15 August – 15 Septembrie",
            sunRequirement = "Soare plin (min. 6 ore/zi)",
            waterRequirement = "Moderat la picurare, mulcit",
            daysToHarvest = "Anual în Mai – Iunie (sau remontante până în Octombrie)",
            companionPlants = "Cimbru, Ceapă, Usturoi, Spanac, Salată",
            incompatiblePlants = "Varză, Tomate, Cartof",
            commonPests = "Putregaiul cenușiu, Gărgărița neagră a căpșunului"
        ),
        ExtendedPlantKnowledge(
            crop = "Viță-de-vie",
            scientificName = "Vitis vinifera",
            botanicalFamily = "Vitaceae",
            sowingWindow = "Martie – Aprilie (Plantat vițe altoite)",
            germinationTemp = "12 – 25 °C",
            sowingDepthCm = 30.0,
            emergenceDays = "Lăstărire în Aprilie–Mai",
            seedlingAgeDays = "Vițe altoite de 1 an",
            outdoorPlantingWindow = "15 Martie – 30 Aprilie",
            sunRequirement = "Soare plin, expunere sudică",
            waterRequirement = "Scăzut spre moderat",
            daysToHarvest = "August – Octombrie în funcție de soi",
            companionPlants = "Trandafiri (indicator făinare), Cimbru, Trifoi",
            incompatiblePlants = "Pomi înalți (umbra directă)",
            commonPests = "Mana viței, Făinarea, Putregaiul cenușiu, Molia ciorchinilor"
        )
    )

    fun findForCrop(cropName: String): ExtendedPlantKnowledge? {
        val clean = cropName.trim().lowercase()
        return knowledge.firstOrNull { it.crop.lowercase() == clean || clean.contains(it.crop.lowercase()) }
    }
}
