package ro.gradinamea.advisor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import ro.gradinamea.data.PlantCatalogItem
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object PlantInfoService {

    suspend fun fetchAndEnrichCatalogItem(item: PlantCatalogItem): PlantCatalogItem = withContext(Dispatchers.IO) {
        // Căutăm mai întâi în baza de cunoștințe agronomică locală
        val localKnowledge = PlantKnowledgeBase.findForCrop(item.name)

        var scientificName = item.scientificName.ifBlank { localKnowledge?.scientificName.orEmpty() }
        var family = item.botanicalFamily.ifBlank { localKnowledge?.botanicalFamily.orEmpty() }
        var sowingWindow = item.sowingWindow.ifBlank { localKnowledge?.sowingWindow.orEmpty() }
        var germinationTemp = item.germinationTemp.ifBlank { localKnowledge?.germinationTemp.orEmpty() }
        var sowingDepth = if (item.sowingDepthCm > 0) item.sowingDepthCm else localKnowledge?.sowingDepthCm ?: 0.0
        var emergenceDays = item.emergenceDays.ifBlank { localKnowledge?.emergenceDays.orEmpty() }
        var seedlingAge = item.seedlingAgeDays.ifBlank { localKnowledge?.seedlingAgeDays.orEmpty() }
        var outdoorPlanting = item.outdoorPlantingWindow.ifBlank { localKnowledge?.outdoorPlantingWindow.orEmpty() }
        var sunReq = item.sunRequirement.ifBlank { localKnowledge?.sunRequirement.orEmpty() }
        var waterReq = item.waterRequirement.ifBlank { localKnowledge?.waterRequirement.orEmpty() }
        var daysToHarvest = item.daysToHarvest.ifBlank { localKnowledge?.daysToHarvest.orEmpty() }
        var companions = item.companionPlants.ifBlank { localKnowledge?.companionPlants.orEmpty() }
        var incompatibles = item.incompatiblePlants.ifBlank { localKnowledge?.incompatiblePlants.orEmpty() }
        var pests = item.commonPests.ifBlank { localKnowledge?.commonPests.orEmpty() }
        var source = item.infoSource.ifBlank { localKnowledge?.infoSource ?: "Manual Utilizator" }
        var status = item.verificationStatus.ifBlank { localKnowledge?.verificationStatus ?: "CONFIRMAT" }

        // Încercăm interogarea online gratuită (Wikidata SPARQL / Wikipedia) dacă este disponibilă rețeaua
        try {
            if (scientificName.isBlank()) {
                val wikidataScientific = fetchWikidataScientificName(item.name)
                if (!wikidataScientific.isNullOfBlank()) {
                    scientificName = wikidataScientific.orEmpty()
                    source = "Wikidata / Wikipedia"
                    status = "CONFIRMAT"
                }
            }
        } catch (_: Exception) {
            // Rețeaua nu este disponibilă sau sursa nu a răspuns - se folosesc datele locale existente
        }

        item.copy(
            scientificName = scientificName,
            botanicalFamily = family,
            sowingWindow = sowingWindow,
            germinationTemp = germinationTemp,
            sowingDepthCm = sowingDepth,
            emergenceDays = emergenceDays,
            seedlingAgeDays = seedlingAge,
            outdoorPlantingWindow = outdoorPlanting,
            sunRequirement = sunReq,
            waterRequirement = waterReq,
            daysToHarvest = daysToHarvest,
            companionPlants = companions,
            incompatiblePlants = incompatibles,
            commonPests = pests,
            infoSource = source,
            verificationStatus = status
        )
    }

    private fun String?.isNullOfBlank(): Boolean = this == null || this.isBlank()

    private fun fetchWikidataScientificName(cropName: String): String? {
        return runCatching {
            val encodedName = URLEncoder.encode(cropName, "UTF-8")
            val urlString = "https://www.wikidata.org/w/api.php?action=wbsearchentities&search=$encodedName&language=ro&format=json"
            val conn = URL(urlString).openConnection() as HttpURLConnection
            conn.connectTimeout = 5000
            conn.readTimeout = 5000
            conn.requestMethod = "GET"
            if (conn.responseCode == 200) {
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val searchList = JSONObject(text).optJSONArray("search")
                if (searchList != null && searchList.length() > 0) {
                    val firstItem = searchList.getJSONObject(0)
                    firstItem.optString("description")
                } else null
            } else null
        }.getOrNull()
    }
}
