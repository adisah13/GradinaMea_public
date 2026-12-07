package ro.gradinamea

import android.os.Bundle
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import android.annotation.SuppressLint
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.layout.*
import kotlin.math.min
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import ro.gradinamea.data.*
import ro.gradinamea.advisor.GardenAdvisor
import ro.gradinamea.advisor.TreatmentCalendar
import ro.gradinamea.calendar.OrthodoxCalendar
import ro.gradinamea.weather.WeatherService
import ro.gradinamea.location.LocationInfo
import ro.gradinamea.location.LocationPreferences
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import android.graphics.Paint as AndroidPaint
import android.graphics.Typeface
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.rotate

@SuppressLint("MissingPermission")
private fun showLocalNotification(context: Context, title: String, message: String) {
    try {
        val channelId = "garden_reminders_channel"
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                channelId,
                "Mementouri Grădina mea",
                android.app.NotificationManager.IMPORTANCE_DEFAULT
            )
            notificationManager.createNotificationChannel(channel)
        }

        val builder = androidx.core.app.NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentTitle(title)
            .setContentText(message)
            .setAutoCancel(true)
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_DEFAULT)

        notificationManager.notify(System.currentTimeMillis().toInt(), builder.build())
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = GardenDatabase.get(this)
        val dao = db.gardenDao()
        // Tranzacție: fie se inserează tot inventarul inițial, fie nimic (și fără dubluri la rotirea ecranului).
        lifecycleScope.launch(Dispatchers.IO) {
            db.withTransaction { seedGardenIfEmpty(dao) }
            db.withTransaction { seedPlantCategories(dao) }
            // Planul vechi nu se mai inserează automat; amplasarea culturilor pornește de la zero.
            db.withTransaction { seedPlantCatalog(dao) }
            db.withTransaction { linkPlantsToCatalog(dao) }
        }
        setContent { GardenApp(db, dao) }
    }
}

/** Acceptă și virgula zecimală ("1,5"), nu doar punctul. */
private fun parseDecimal(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()

/** 10.0 -> "10", 2.5 -> "2,5" */
private fun fmt(d: Double): String = if (d % 1.0 == 0.0) d.toLong().toString() else d.toString().replace('.', ',')


private data class PlantCoordinate(
    val rowIndex: Int,
    val plantIndex: Int,
    val xCm: Double,
    val yCm: Double,
    val isBorder: Boolean = false
)

private data class AreaRowPlacement(
    val plantId: Long,
    val rowNumber: Int,
    val slotIndex: Int
)

private data class AreaRowDraft(
    val id: Long,
    val areaId: Long,
    val rowNumber: String,
    val startXM: String,
    val startYM: String,
    val orientationDegrees: String,
    val lengthM: String,
    val spacingM: String,
    val slotCount: String
)

private data class OccupiedPlantPoint(
    val xCm: Double,
    val yCm: Double,
    val rowIndex: Int,
    val plantIndex: Int,
    val name: String,
    val variety: String,
    val catalogId: Long?,
    val category: String,
    val rowOrientation: String,
    val rowSpacingCm: Double,
    val plantSpacingCm: Double
)

private data class RowCapacityInfo(
    val rowIndex: Int,
    val rowNumber: Int,
    val initialCapacity: Int,
    val occupiedCount: Int,
    val freeCount: Int,
    val maxAddable: Int,
    val freeCoordinates: List<PlantCoordinate>
)

private data class PlantingCapacity(
    val totalPlants: Int,
    val maxRows: Int,
    val plantsPerRow: List<Int>,
    val availableCoordinates: List<PlantCoordinate>,
    val rowInfos: List<RowCapacityInfo> = emptyList()
)

private data class SeedlingTransferRequest(
    val batchId: Long,
    val areaId: Long,
    val quantity: Int,
    val plantingDate: String,
    val rowQuantities: List<Int>,
    val orientation: String,
    val pattern: String,
    val direction: String,
    val rowSpacingCm: Double,
    val plantSpacingCm: Double,
    val edgeMarginCm: Double
)

private fun calculatePlantingCapacity(
    lengthMeters: Double?,
    widthMeters: Double?,
    rowCount: Int,
    orientation: String,
    pattern: String,
    rowSpacingCm: Double,
    plantSpacingCm: Double,
    edgeMarginCm: Double,
    plantName: String,
    variety: String,
    catalogCategory: String,
    plantCatalogId: Long?,
    existingPlants: List<GardenPlant>,
    existingPositions: List<PlantPosition>,
    catalog: List<PlantCatalogItem>
): PlantingCapacity? {
    val lengthCm = lengthMeters?.takeIf { it > 0 }?.times(100) ?: return null
    val widthCm = widthMeters?.takeIf { it > 0 }?.times(100) ?: return null

    val isGazon = catalogCategory == "Iarbă și gazon" || plantName.contains("gazon", ignoreCase = true) || plantName.contains("iarbă", ignoreCase = true)

    if (!isGazon && (plantSpacingCm <= 0 || edgeMarginCm < 0 ||
        orientation !in listOf("LUNGIME", "LATIME")
    )) return null

    val effectivePlantSpacing = if (isGazon) 100.0 else plantSpacingCm
    val effectiveEdgeMargin = if (isGazon) 0.0 else edgeMarginCm
    val effectiveRowSpacing = if (isGazon) 100.0 else if (rowSpacingCm > 0) rowSpacingCm else plantSpacingCm

    val existingPoints = existingPlants.flatMap { plant ->
        val item = plant.catalogId?.let { id ->
            catalog.firstOrNull { it.id == id }
        } ?: catalog.firstOrNull {
            it.name == plant.name && it.variety == plant.variety
        }
        val spacing = plant.plantSpacingCm.takeIf { it > 0 }
            ?: item?.plantSpacingCm?.takeIf { it > 0 }
            ?: plantSpacingCm

        existingPositions
            .filter { it.plantId == plant.id && it.occupancy != "ELIBERAT" }
            .map { pos -> pos to spacing }
    }

    val rowsList = mutableListOf<List<PlantCoordinate>>()
    val rowInfos = mutableListOf<RowCapacityInfo>()
    val markedAvailable = mutableListOf<PlantCoordinate>()
    val freePerRow = mutableListOf<Int>()

    val runDimensionCm = if (orientation == "LUNGIME") lengthCm else widthCm
    val crossDimensionCm = if (orientation == "LUNGIME") widthCm else lengthCm

    val minRun = edgeMarginCm
    val maxRun = runDimensionCm - edgeMarginCm
    val minCross = edgeMarginCm
    val maxCross = crossDimensionCm - edgeMarginCm

    if (minRun > maxRun || minCross > maxCross) return null

    val crossStep = effectiveRowSpacing.coerceAtLeast(10.0)
    val runStep = plantSpacingCm.coerceAtLeast(10.0)

    var crossVal = minCross
    var geometricRowIndex = 0

    while (crossVal <= maxCross + 0.001 && geometricRowIndex < rowCount) {
        val initialRowCoords = mutableListOf<PlantCoordinate>()
        val freeRowCoords = mutableListOf<PlantCoordinate>()
        var occupiedInRow = 0

        val isZigZag = pattern.equals("ZIGZAG", ignoreCase = true)
        val rowOffset = if (isZigZag && (geometricRowIndex % 2 == 1)) (runStep / 2.0) else 0.0
        var runVal = minRun + rowOffset

        while (runVal <= maxRun + 0.001) {
            val x = if (orientation == "LUNGIME") runVal else crossVal
            val y = if (orientation == "LUNGIME") crossVal else runVal

            val clashesWithExisting = existingPoints.any { (exPos, exSpacing) ->
                val reqDist = (plantSpacingCm + exSpacing) / 2.0
                val dx = x - exPos.xCm
                val dy = y - exPos.yCm
                dx * dx + dy * dy < reqDist * reqDist - 0.001
            }

            val coord = PlantCoordinate(
                rowIndex = geometricRowIndex,
                plantIndex = initialRowCoords.size,
                xCm = x,
                yCm = y,
                isBorder = false
            )
            initialRowCoords.add(coord)

            if (clashesWithExisting) {
                occupiedInRow++
            } else {
                freeRowCoords.add(coord)
            }

            runVal += runStep
        }

        val initCap = initialRowCoords.size
        val freeCap = freeRowCoords.size
        val freeCalc = (initCap - occupiedInRow).coerceAtLeast(0)
        val finalFree = minOf(freeCap, freeCalc)

        rowInfos.add(
            RowCapacityInfo(
                rowIndex = geometricRowIndex,
                rowNumber = geometricRowIndex + 1,
                initialCapacity = initCap,
                occupiedCount = initCap - finalFree,
                freeCount = finalFree,
                maxAddable = finalFree,
                freeCoordinates = freeRowCoords
            )
        )

        freePerRow.add(finalFree)
        markedAvailable.addAll(freeRowCoords)
        geometricRowIndex++

        crossVal += crossStep
    }

    val maxRows = rowInfos.size.coerceAtLeast(1)

    return PlantingCapacity(
        totalPlants = markedAvailable.size,
        maxRows = maxRows,
        plantsPerRow = freePerRow,
        availableCoordinates = markedAvailable,
        rowInfos = rowInfos
    )
}

private fun generateSlotPlantingScheme(
    area: GardenArea,
    areaPlants: List<GardenPlant>,
    plantPositions: List<PlantPosition>,
    areaRows: List<AreaRow>
): List<String> {
    val result = mutableListOf<String>()
    
    val areaPlantIds = areaPlants.map { it.id }.toSet()
    val positions = plantPositions.filter { it.plantId in areaPlantIds && it.occupancy != "ELIBERAT" }
    val plantsById = areaPlants.associateBy { it.id }

    if (positions.isEmpty()) {
        areaPlants.forEach { plant ->
            val qty = if (plant.plannedCount > 0) plant.plannedCount else plant.plantedCount
            result.add("• ${plant.name}${plant.variety.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""} — $qty fire")
        }
        if (result.isEmpty()) {
            result.add("Nicio plantă înregistrată în această zonă.")
        }
        return result
    }

    val rowsMap = positions.groupBy { it.rowIndex }.toSortedMap()

    rowsMap.forEach { (rIdx, rowPosList) ->
        val rowNum = rIdx + 1
        val sortedPositions = rowPosList.sortedBy { it.xCm }
        
        result.add("--- Rândul $rowNum ---")
        sortedPositions.forEachIndexed { pIdx, pos ->
            val plant = plantsById[pos.plantId]
            val plantName = plant?.name ?: "Plantă"
            val varietyStr = plant?.variety?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
            val dist = pos.xCm.toInt()
            
            result.add("R${rowNum}L${pIdx + 1} $plantName$varietyStr ${dist}cm")
        }
    }

    return result.takeIf { it.isNotEmpty() } ?: listOf("Nicio poziție înregistrată.")
}

private fun selectPlantCoordinates(
    capacity: PlantingCapacity,
    rowQuantities: List<Int>
): List<PlantCoordinate>? {
    val rowInfos = capacity.rowInfos
    if (rowQuantities.size != rowInfos.size) return null

    val selected = mutableListOf<PlantCoordinate>()

    rowInfos.forEachIndexed { index, info ->
        val quantity = rowQuantities[index]
        if (quantity < 0 || quantity > info.maxAddable) return null

        if (quantity > 0) {
            val freeCoords = info.freeCoordinates.sortedBy { it.xCm }
            if (quantity > freeCoords.size) return null

            for (i in 0 until quantity) {
                selected.add(freeCoords[i])
            }
        }
    }

    return selected.distinctBy { Pair(it.xCm, it.yCm) }
}

private fun selectGroupedPlantCoordinates(
    capacity: PlantingCapacity,
    rowQuantities: List<Int>,
    orientation: String,
    direction: String,
    plantSpacingCm: Double
): List<PlantCoordinate>? {
    val rowInfos = capacity.rowInfos
    if (rowQuantities.size != rowInfos.size) return null
    if (plantSpacingCm <= 0.0) return null

    val runCoordinate: (PlantCoordinate) -> Double = {
        if (orientation == "LUNGIME") it.xCm else it.yCm
    }

    val selected = mutableListOf<PlantCoordinate>()

    rowInfos.forEachIndexed { index, info ->
        val quantity = rowQuantities[index]
        if (quantity < 0 || quantity > info.maxAddable) return null

        if (quantity > 0) {
            val freeCoords = info.freeCoordinates
            if (quantity > freeCoords.size) return null

            val orderedRow = if (direction == "STANGA_DREAPTA") {
                freeCoords.sortedBy(runCoordinate)
            } else {
                freeCoords.sortedByDescending(runCoordinate)
            }

            for (i in 0 until quantity) {
                selected.add(orderedRow[i])
            }
        }
    }

    return selected.distinctBy { Pair(it.xCm, it.yCm) }
}

private fun nextWorkingDay(from: LocalDate = LocalDate.now()): LocalDate {
    var candidate = from
    while (OrthodoxCalendar.isRestDay(candidate)) {
        candidate = candidate.plusDays(1)
    }
    return candidate
}

private fun today(): String = nextWorkingDay(LocalDate.now()).toString()

private val inputDateFormatter = DateTimeFormatter.ofPattern("dd-MM-uuuu")

private fun toDisplayDate(value: String): String =
    runCatching { LocalDate.parse(value).format(inputDateFormatter) }.getOrDefault(value)

private fun toStorageDate(value: String): String =
    runCatching { LocalDate.parse(value, inputDateFormatter).toString() }.getOrDefault(value)
private fun nowText(): String = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))

private suspend fun seedGardenIfEmpty(dao: GardenDao) {
    // Ramura 'distributie': versiune curată fără zone sau plante implicite.
    // Utilizatorul își va configura propriile zone și plante de la zero.
}

/** Adaugă categoriile generale de plante, fără să suprascrie datele utilizatorului. */
private suspend fun seedPlantCategories(dao: GardenDao) {
    val defaults = listOf(
        "Legume",
        "Pomi fructiferi",
        "Viță-de-vie",
        "Căpșuni",
        "Plante companion",
        "Arbuști fructiferi",
        "Plante aromatice"
    )

    defaults.forEachIndexed { index, name ->
        if (dao.plantCategoryNameCount(name) == 0) {
            dao.insertPlantCategory(PlantCategory(name = name, sortOrder = index))
        }
    }
}

/** Distanțe orientative recomandate, în cm, pentru culturile existente în catalog. */
private fun recommendedCatalogSpacing(item: PlantCatalogItem): Triple<Double, Double, Double> {
    val spacing = when (item.category) {
        "Legume" -> when (item.name) {
            "Tomate nedeterminate" -> Triple(80.0, 50.0, 25.0)
            "Tomate" -> if (item.variety == "Gigant") Triple(80.0, 60.0, 25.0) else Triple(80.0, 50.0, 25.0)
            "Vinete clasice" -> Triple(70.0, 50.0, 25.0)
            "Ardei gras", "Ardei kapia" -> Triple(60.0, 40.0, 20.0)
            "Gogoșari" -> Triple(70.0, 45.0, 25.0)
            "Castraveți Cornichon de Paris" -> Triple(100.0, 40.0, 25.0)
            "Fasole urcătoare cu păstăi late" -> Triple(60.0, 25.0, 20.0)
            "Ceapă" -> Triple(25.0, 10.0, 10.0)
            "Usturoi" -> Triple(25.0, 12.0, 10.0)
            "Morcov" -> Triple(25.0, 5.0, 10.0)
            "Pătrunjel de rădăcină" -> Triple(30.0, 8.0, 10.0)
            "Pătrunjel de frunze" -> Triple(25.0, 10.0, 10.0)
            "Țelină de rădăcină" -> Triple(40.0, 30.0, 15.0)
            "Țelină de frunze" -> Triple(30.0, 20.0, 15.0)
            "Salată" -> Triple(30.0, 25.0, 15.0)
            "Spanac" -> Triple(25.0, 10.0, 10.0)
            "Păstârnac" -> Triple(30.0, 8.0, 10.0)
            "Sfeclă roșie" -> Triple(30.0, 10.0, 10.0)
            "Ridiche de lună" -> Triple(20.0, 5.0, 10.0)
            "Ridiche neagră" -> Triple(30.0, 10.0, 10.0)
            "Praz" -> Triple(30.0, 15.0, 10.0)
            "Gulie" -> Triple(40.0, 30.0, 15.0)
            "Varză albă", "Varză roșie", "Conopidă", "Broccoli" -> Triple(60.0, 50.0, 20.0)
            "Dovlecel" -> Triple(100.0, 80.0, 30.0)
            "Dovleac" -> Triple(200.0, 100.0, 50.0)
            "Mazăre" -> Triple(40.0, 5.0, 10.0)
            "Fasole oloagă" -> Triple(40.0, 10.0, 10.0)
            "Porumb dulce" -> Triple(70.0, 25.0, 20.0)
            "Pepene verde", "Pepene galben" -> Triple(150.0, 80.0, 40.0)
            else -> Triple(0.0, 0.0, 0.0)
        }
        "Pomi fructiferi" -> when (item.name) {
            "Măr", "Prun", "Vișin", "Gutui" -> Triple(400.0, 350.0, 100.0)
            "Păr" -> Triple(500.0, 400.0, 100.0)
            "Nectarin", "Piersic", "Migdal" -> Triple(450.0, 400.0, 100.0)
            "Cais", "Cireș" -> Triple(500.0, 400.0, 100.0)
            "Smochin" -> Triple(400.0, 300.0, 100.0)
            "Nuc" -> Triple(1000.0, 1000.0, 150.0)
            "Dud" -> Triple(600.0, 500.0, 150.0)
            else -> Triple(0.0, 0.0, 0.0)
        }
        "Arbuști fructiferi" -> when (item.name) {
            "Alun" -> Triple(400.0, 300.0, 100.0)
            "Cătină", "Soc", "Corn", "Măceș" -> Triple(300.0, 200.0, 100.0)
            "Zmeur" -> Triple(200.0, 50.0, 50.0)
            "Mur" -> Triple(250.0, 100.0, 50.0)
            "Coacăz negru", "Coacăz roșu", "Coacăz alb", "Agriș", "Afin de cultură", "Aronia", "Goji", "Lonicera comestibilă", "Josta" -> Triple(200.0, 100.0, 50.0)
            else -> Triple(0.0, 0.0, 0.0)
        }
        "Plante aromatice" -> when (item.name) {
            "Leuștean" -> Triple(50.0, 50.0, 20.0)
            "Mentă" -> Triple(40.0, 30.0, 15.0)
            "Salvie", "Oregano", "Tarhon", "Coriandru" -> Triple(40.0, 25.0, 15.0)
            "Rozmarin", "Lavandă" -> Triple(60.0, 50.0, 20.0)
            else -> Triple(0.0, 0.0, 0.0)
        }
        "Viță-de-vie" -> Triple(250.0, 120.0, 50.0)
        "Căpșuni" -> Triple(60.0, 30.0, 20.0)
        "Plante companion" -> when (item.name) {
            "Busuioc" -> Triple(30.0, 25.0, 15.0)
            "Mărar" -> Triple(30.0, 20.0, 10.0)
            "Cimbru" -> Triple(40.0, 30.0, 15.0)
            "Crăițe", "Gălbenele" -> Triple(30.0, 25.0, 15.0)
            "Limba-mielului" -> Triple(50.0, 40.0, 20.0)
            "Facelia" -> Triple(20.0, 10.0, 10.0)
            "Alyssum" -> Triple(20.0, 15.0, 10.0)
            "Condurași", "Mușețel" -> Triple(30.0, 25.0, 15.0)
            else -> Triple(0.0, 0.0, 0.0)
        }
        else -> Triple(0.0, 0.0, 0.0)
    }
    return spacing
}

/** Catalog inițial construit exclusiv din culturile și soiurile deja existente în proiect. */
private suspend fun seedPlantCatalog(dao: GardenDao) {
    if (dao.allCatalogItemsOnce().isNotEmpty()) return
    val entries = listOf(
        // Legume din planul și inventarul existent
        PlantCatalogItem(category="Legume", name="Tomate nedeterminate"),
        PlantCatalogItem(category="Legume", name="Tomate", variety="Gigant"),
        PlantCatalogItem(category="Legume", name="Vinete clasice"),
        PlantCatalogItem(category="Legume", name="Ardei gras"),
        PlantCatalogItem(category="Legume", name="Ardei kapia"),
        PlantCatalogItem(category="Legume", name="Gogoșari"),
        PlantCatalogItem(category="Legume", name="Castraveți Cornichon de Paris"),
        PlantCatalogItem(category="Legume", name="Fasole urcătoare cu păstăi late"),
        PlantCatalogItem(category="Legume", name="Ceapă"),
        PlantCatalogItem(category="Legume", name="Usturoi"),
        PlantCatalogItem(category="Legume", name="Morcov"),
        PlantCatalogItem(category="Legume", name="Pătrunjel de rădăcină"),
        PlantCatalogItem(category="Legume", name="Pătrunjel de frunze"),
        PlantCatalogItem(category="Legume", name="Țelină de rădăcină"),
        PlantCatalogItem(category="Legume", name="Țelină de frunze"),
        PlantCatalogItem(category="Legume", name="Salată"),
        PlantCatalogItem(category="Legume", name="Spanac"),
        PlantCatalogItem(category="Legume", name="Păstârnac"),
        PlantCatalogItem(category="Legume", name="Sfeclă roșie"),
        PlantCatalogItem(category="Legume", name="Ridiche de lună"),
        PlantCatalogItem(category="Legume", name="Ridiche neagră"),
        PlantCatalogItem(category="Legume", name="Praz"),
        PlantCatalogItem(category="Altele", name="Gazon / Iarbă"),
        PlantCatalogItem(category="Legume", name="Gulie"),
        PlantCatalogItem(category="Legume", name="Varză albă"),
        PlantCatalogItem(category="Legume", name="Varză roșie"),
        PlantCatalogItem(category="Legume", name="Conopidă"),
        PlantCatalogItem(category="Legume", name="Broccoli"),
        PlantCatalogItem(category="Legume", name="Dovlecel"),
        PlantCatalogItem(category="Legume", name="Dovleac"),
        PlantCatalogItem(category="Legume", name="Mazăre"),
        PlantCatalogItem(category="Legume", name="Fasole oloagă"),
        PlantCatalogItem(category="Legume", name="Porumb dulce"),
        PlantCatalogItem(category="Legume", name="Pepene verde"),
        PlantCatalogItem(category="Legume", name="Pepene galben"),

        // Pomi fructiferi și soiurile deja menționate
        PlantCatalogItem(category="Pomi fructiferi", name="Măr"),
        PlantCatalogItem(category="Pomi fructiferi", name="Prun", variety="Anaspleth"),
        PlantCatalogItem(category="Pomi fructiferi", name="Prun", variety="Stanley"),
        PlantCatalogItem(category="Pomi fructiferi", name="Prun"),
        PlantCatalogItem(category="Pomi fructiferi", name="Păr"),
        PlantCatalogItem(category="Pomi fructiferi", name="Nectarin"),
        PlantCatalogItem(category="Pomi fructiferi", name="Vișin"),
        PlantCatalogItem(category="Pomi fructiferi", name="Cais"),
        PlantCatalogItem(category="Pomi fructiferi", name="Cireș"),
        PlantCatalogItem(category="Pomi fructiferi", name="Gutui"),
        PlantCatalogItem(category="Pomi fructiferi", name="Smochin"),
        PlantCatalogItem(category="Pomi fructiferi", name="Piersic"),
        PlantCatalogItem(category="Pomi fructiferi", name="Nuc"),
        PlantCatalogItem(category="Pomi fructiferi", name="Migdal"),
        PlantCatalogItem(category="Pomi fructiferi", name="Dud"),

        // Soiurile de viță-de-vie existente
        PlantCatalogItem(category="Viță-de-vie", name="Viță-de-vie", variety="Burgund"),
        PlantCatalogItem(category="Viță-de-vie", name="Viță-de-vie", variety="Muscat Ottonel"),

        // Căpșuni – soiul nu este încă precizat în inventar
        PlantCatalogItem(category="Căpșuni", name="Căpșuni"),

        // Arbuști fructiferi
        PlantCatalogItem(category="Arbuști fructiferi", name="Alun"),
        PlantCatalogItem(category="Arbuști fructiferi", name="Cătină"),
        PlantCatalogItem(category="Arbuști fructiferi", name="Soc"),
        PlantCatalogItem(category="Arbuști fructiferi", name="Corn"),
        PlantCatalogItem(category="Arbuști fructiferi", name="Măceș"),
        PlantCatalogItem(category="Arbuști fructiferi", name="Zmeur"),
        PlantCatalogItem(category="Arbuști fructiferi", name="Mur"),
        PlantCatalogItem(category="Arbuști fructiferi", name="Coacăz negru"),
        PlantCatalogItem(category="Arbuști fructiferi", name="Coacăz roșu"),
        PlantCatalogItem(category="Arbuști fructiferi", name="Coacăz alb"),
        PlantCatalogItem(category="Arbuști fructiferi", name="Agriș"),
        PlantCatalogItem(category="Arbuști fructiferi", name="Afin de cultură",
            notes="Necesită sol acid, cu pH redus; verificați pH-ul solului înainte de plantare."),
        PlantCatalogItem(category="Arbuști fructiferi", name="Aronia"),
        PlantCatalogItem(category="Arbuști fructiferi", name="Goji"),
        PlantCatalogItem(category="Arbuști fructiferi", name="Lonicera comestibilă"),
        PlantCatalogItem(category="Arbuști fructiferi", name="Josta"),

        // Plante aromatice
        PlantCatalogItem(category="Plante aromatice", name="Leuștean"),
        PlantCatalogItem(category="Plante aromatice", name="Mentă"),
        PlantCatalogItem(category="Plante aromatice", name="Salvie"),
        PlantCatalogItem(category="Plante aromatice", name="Oregano"),
        PlantCatalogItem(category="Plante aromatice", name="Tarhon"),
        PlantCatalogItem(category="Plante aromatice", name="Coriandru"),
        PlantCatalogItem(category="Plante aromatice", name="Rozmarin"),
        PlantCatalogItem(category="Plante aromatice", name="Lavandă"),

        // Catalog separat de plante companion deja acceptate
        PlantCatalogItem(category="Plante companion", name="Busuioc"),
        PlantCatalogItem(category="Plante companion", name="Mărar"),
        PlantCatalogItem(category="Plante companion", name="Cimbru"),
        PlantCatalogItem(category="Plante companion", name="Crăițe"),
        PlantCatalogItem(category="Plante companion", name="Gălbenele"),
        PlantCatalogItem(category="Plante companion", name="Limba-mielului"),
        PlantCatalogItem(category="Plante companion", name="Facelia"),
        PlantCatalogItem(category="Plante companion", name="Alyssum"),
        PlantCatalogItem(category="Plante companion", name="Condurași"),
        PlantCatalogItem(category="Plante companion", name="Mușețel")
    )

    for (item in entries) {
        val recommended = recommendedCatalogSpacing(item)
        dao.insertCatalogItem(
            item.copy(
                rowSpacingCm = recommended.first,
                plantSpacingCm = recommended.second,
                edgeMarginCm = recommended.third
            )
        )
    }
}

/**
 * Asociază numai plantele cu potrivire exactă în catalog.
 * Înregistrările fără corespondent rămân intacte și necatalogate.
 */
private suspend fun linkPlantsToCatalog(dao: GardenDao) {
    val catalog = dao.allCatalogItemsOnce()
    val plants = dao.allPlantsOnce()

    for (original in plants) {
        var plant = original

        // Normalizare explicit aprobată: „rosii – gigant” -> „Tomate – Gigant”.
        if (plant.catalogId == null &&
            plant.name.trim().equals("rosii", ignoreCase = true) &&
            plant.variety.trim().equals("gigant", ignoreCase = true)
        ) {
            plant = plant.copy(name = "Tomate", variety = "Gigant")
        }

        // Nu suprascriem asocierile deja existente.
        if (plant.catalogId != null) continue

        val matches = catalog.filter {
            it.name.trim().equals(plant.name.trim(), ignoreCase = true) &&
            it.variety.trim().equals(plant.variety.trim(), ignoreCase = true)
        }

        if (matches.size == 1) {
            val item = matches.single()
            plant = plant.copy(
                catalogId = item.id,
                role = if (item.category == "Plante companion") "Companion" else plant.role
            )
            dao.updatePlant(plant)
        } else if (plant != original) {
            // Păstrăm redenumirea aprobată chiar dacă asocierea nu poate fi făcută.
            dao.updatePlant(plant)
        }
    }
}

private data class Tab(val label: String, val icon: ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GardenApp(db: GardenDatabase, dao: GardenDao) {
    val tabs = listOf(Tab("Acasă", Icons.Default.Home), Tab("Hartă", Icons.Default.Map), Tab("Plan", Icons.Default.Spa), Tab("Calendar", Icons.Default.CalendarMonth), Tab("Jurnal", Icons.Default.MenuBook), Tab("Inventar", Icons.Default.Inventory2))
    var selected by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val activity = remember(context) {
        var current: Context? = context
        while (current != null && current !is Activity) {
            current = (current as? ContextWrapper)?.baseContext
        }
        current as? Activity
    }
    var backupMenuExpanded by remember { mutableStateOf(false) }
    var showRestoreConfirm by remember { mutableStateOf(false) }
    var showBackupStatus by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showGlobalSearch by remember { mutableStateOf(false) }
    var backupBusy by remember { mutableStateOf(false) }
    var backupMessage by remember { mutableStateOf("") }
    var restoreNeedsReload by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                backupBusy = true
                val result = GardenDatabaseBackup.export(
                    context.applicationContext, db, uri
                )
                backupMessage = result.fold(
                    onSuccess = { "Backupul a fost creat și verificat cu succes." },
                    onFailure = { "Exportul a eșuat: ${it.message ?: "eroare necunoscută"}" }
                )
                restoreNeedsReload = false
                backupBusy = false
                showBackupStatus = true
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                backupBusy = true
                val verifyRes = GardenDatabaseBackup.verifyBackupFile(context.applicationContext, uri)
                if (verifyRes.isFailure) {
                    backupMessage = "Verificarea pre-restaurare a eșuat: ${verifyRes.exceptionOrNull()?.message ?: "Fișier invalid sau corupt."}"
                    restoreNeedsReload = false
                    backupBusy = false
                    showBackupStatus = true
                } else {
                    val meta = verifyRes.getOrNull()
                    val result = GardenDatabaseBackup.restore(
                        context.applicationContext, db, uri
                    )
                    backupMessage = result.fold(
                        onSuccess = {
                            "Restaurarea a reușit! Fișierul a trecut verificarea de integritate SQLite OK (versiune v${meta?.databaseVersion ?: 10}, ${meta?.tableCount ?: 0} tabele, ${meta?.areasCount ?: 0} zone, ${meta?.plantsCount ?: 0} plante, ${meta?.seedsCount ?: 0} loturi semințe).\n\nReîncarcă aplicația pentru a utiliza datele restaurate."
                        },
                        onFailure = { "Restaurarea a eșuat: ${it.message ?: "eroare necunoscută"}. Baza inițială a fost păstrată intactă." }
                    )
                    restoreNeedsReload = result.isSuccess
                    backupBusy = false
                    showBackupStatus = true
                }
            }
        }
    }
    val areas by dao.areas().collectAsState(initial = emptyList())
    val plants by dao.plants().collectAsState(initial = emptyList())
    val plantPositions by dao.plantPositions().collectAsState(initial = emptyList())
    val areaRows by dao.areaRows().collectAsState(initial = emptyList())
    val areaRowAssignments by dao.areaRowAssignments().collectAsState(initial = emptyList())
    val catalog by dao.catalog().collectAsState(initial = emptyList())
    val categories by dao.plantCategories().collectAsState(initial = emptyList())
    val companionRules by dao.companionRules().collectAsState(initial = emptyList())
    val tasks by dao.tasks().collectAsState(initial = emptyList())
    val seeds by dao.seeds().collectAsState(initial = emptyList())
    val harvests by dao.harvests().collectAsState(initial = emptyList())
    val seedlingBatches by dao.seedlingBatches().collectAsState(initial = emptyList())
    val seedlingTransfers by dao.seedlingTransfers().collectAsState(initial = emptyList())
    val irrigation by dao.irrigationEvents().collectAsState(initial = emptyList())
    val notes by dao.notes().collectAsState(initial = emptyList())
    if (showRestoreConfirm) {
       AlertDialog(
           onDismissRequest = { showRestoreConfirm = false },
           title = { Text("Restaurare backup") },
           text = {
               Text("Restaurarea înlocuiește toate datele actuale ale grădinii cu cele din backup. Operația nu poate fi anulată. Alege un fișier de backup creat de aplicație.")
           },
           confirmButton = {
               TextButton(onClick = {
                   showRestoreConfirm = false
                   restoreLauncher.launch(arrayOf("*/*"))
               }) { Text("Continuă") }
           },
           dismissButton = {
               TextButton(onClick = { showRestoreConfirm = false }) {
                   Text("Anulează")
               }
           }
       )
   }

   if (showBackupStatus) {
       AlertDialog(
           onDismissRequest = {
               if (!restoreNeedsReload) showBackupStatus = false
           },
           title = { Text(if (restoreNeedsReload) "Rezultatul restaurării" else "Backup și restaurare") },
           text = { Text(backupMessage) },
           confirmButton = {
               TextButton(onClick = {
                   if (restoreNeedsReload) {
                       activity?.recreate()
                   } else {
                       showBackupStatus = false
                   }
               }) {
                   Text(if (restoreNeedsReload) "Reîncarcă aplicația" else "Închide")
               }
           }
       )
   }

   if (showAboutDialog) {
       AlertDialog(
           onDismissRequest = { showAboutDialog = false },
           title = { Text("Despre Grădina mea v0.3.1") },
           text = {
               Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                   Text("📱 Aplicație Android nativă (Kotlin + Compose + Room).", fontWeight = FontWeight.SemiBold)
                   Text("🔒 Stocare 100% Offline-First pe dispozitivul tău. Nicio dată nu părăsește telefonul.")
                   Text("📊 Stare Bază de Date: Integritate SQLite OK (Room Schema v10).")
                   HorizontalDivider()
                   Text("Inventar date actuale:", fontWeight = FontWeight.Bold)
                   Text("• ${areas.size} zone înregistrate")
                   Text("• ${plants.size} înregistrări plante / culturi")
                   Text("• ${seeds.size} loturi de semințe")
                   Text("• ${harvests.size} înregistrări recolte")
                   Text("• ${irrigation.size} sesiuni de udare")
               }
           },
           confirmButton = {
               TextButton(onClick = { showAboutDialog = false }) { Text("Închide") }
           }
       )
   }

   if (showGlobalSearch) {
       var query by remember { mutableStateOf("") }
       val q = query.trim().lowercase()

       val matchedAreas = if (q.length < 2) emptyList() else areas.filter { it.name.lowercase().contains(q) || it.type.lowercase().contains(q) || it.notes.lowercase().contains(q) }
       val matchedPlants = if (q.length < 2) emptyList() else plants.filter { it.name.lowercase().contains(q) || it.variety.lowercase().contains(q) || it.notes.lowercase().contains(q) }
       val matchedSeeds = if (q.length < 2) emptyList() else seeds.filter { it.crop.lowercase().contains(q) || it.variety.lowercase().contains(q) || it.notes.lowercase().contains(q) }
       val matchedNotes = if (q.length < 2) emptyList() else notes.filter { it.text.lowercase().contains(q) || it.category.lowercase().contains(q) }
       val matchedHarvests = if (q.length < 2) emptyList() else harvests.filter { it.crop.lowercase().contains(q) || it.areaName.lowercase().contains(q) }

       AlertDialog(
           onDismissRequest = { showGlobalSearch = false },
           title = { Text("🔍 Căutare Globală în Grădină") },
           text = {
               Column(
                   modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                   verticalArrangement = Arrangement.spacedBy(8.dp)
               ) {
                   OutlinedTextField(
                       value = query,
                       onValueChange = { query = it },
                       label = { Text("Introdu termenul de căutare (min. 2 caractere)") },
                       singleLine = true,
                       modifier = Modifier.fillMaxWidth()
                   )

                   if (q.length < 2) {
                       Text("Introduceți cel puțin 2 caractere pentru a căuta în zone, plante, semințe, note și recolte.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                   } else {
                       val totalResults = matchedAreas.size + matchedPlants.size + matchedSeeds.size + matchedNotes.size + matchedHarvests.size
                       Text("Rezultate găsite: $totalResults", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)

                       if (matchedAreas.isNotEmpty()) {
                           Text("📍 Zone (${matchedAreas.size})", fontWeight = FontWeight.Bold, color = Color(0xFF1769AA))
                           matchedAreas.forEach { a ->
                               Text("• ${a.name} (${a.type}): ${a.notes}", style = MaterialTheme.typography.bodySmall)
                           }
                       }
                       if (matchedPlants.isNotEmpty()) {
                           Text("🌱 Plante / Culturi (${matchedPlants.size})", fontWeight = FontWeight.Bold, color = Color(0xFF1769AA))
                           matchedPlants.forEach { p ->
                               Text("• ${p.name} ${p.variety} [Stare: ${p.status}]", style = MaterialTheme.typography.bodySmall)
                           }
                       }
                       if (matchedSeeds.isNotEmpty()) {
                           Text("📦 Semințe (${matchedSeeds.size})", fontWeight = FontWeight.Bold, color = Color(0xFF1769AA))
                           matchedSeeds.forEach { s ->
                               Text("• ${s.crop} ${s.variety} (Stoc: ${s.remainingQuantity})", style = MaterialTheme.typography.bodySmall)
                           }
                       }
                       if (matchedNotes.isNotEmpty()) {
                           Text("📝 Note Jurnal (${matchedNotes.size})", fontWeight = FontWeight.Bold, color = Color(0xFF1769AA))
                           matchedNotes.forEach { n ->
                               Text("• [${n.date}] ${n.category}: ${n.text}", style = MaterialTheme.typography.bodySmall)
                           }
                       }
                       if (matchedHarvests.isNotEmpty()) {
                           Text("🧺 Recolte (${matchedHarvests.size})", fontWeight = FontWeight.Bold, color = Color(0xFF1769AA))
                           matchedHarvests.forEach { h ->
                               Text("• ${h.crop} - ${fmt(h.quantity)} ${h.unit} (${h.date})", style = MaterialTheme.typography.bodySmall)
                           }
                       }
                       if (totalResults == 0) {
                           Text("Nu s-au găsit rezultate pentru \"$query\".", style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
                       }
                   }
               }
           },
           confirmButton = {
               TextButton(onClick = { showGlobalSearch = false }) { Text("Închide") }
           }
       )
   }

   if (backupBusy) {
       AlertDialog(
           onDismissRequest = {},
           title = { Text("Se procesează…") },
           text = {
               Row(verticalAlignment = Alignment.CenterVertically) {
                   CircularProgressIndicator(modifier = Modifier.size(24.dp))
                   Spacer(Modifier.width(16.dp))
                   Text("Te rugăm să aștepți.")
               }
           },
           confirmButton = {}
       )
   }

   MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Color(0xFF1769AA),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD5EAFE),
            onPrimaryContainer = Color(0xFF07345D),
            secondary = Color(0xFF278C9B),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFD2F1F0),
            onSecondaryContainer = Color(0xFF104B50),
            tertiary = Color(0xFF438B68),
            background = Color(0xFFF0F6FC),
            surface = Color(0xFFF9FCFF),
            surfaceVariant = Color(0xFFE2EDF7),
            onSurface = Color(0xFF18334D),
            onSurfaceVariant = Color(0xFF526B80)
        )
    ) {
        Scaffold(
            topBar = {
               TopAppBar(
                   title = {
                       Row(
                           verticalAlignment = Alignment.CenterVertically,
                           horizontalArrangement = Arrangement.spacedBy(8.dp)
                       ) {
                           Text("Grădina mea", fontWeight = FontWeight.Bold)
                           Surface(
                               color = Color(0xFFE2F7EE),
                               shape = MaterialTheme.shapes.small,
                               border = BorderStroke(1.dp, Color(0xFFA5D6A7))
                           ) {
                               Text(
                                   "v0.3.1",
                                   modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                   style = MaterialTheme.typography.labelSmall,
                                   fontWeight = FontWeight.Bold,
                                   color = Color(0xFF0F5132)
                               )
                           }
                       }
                   },
                   actions = {
                       IconButton(
                           onClick = { showGlobalSearch = true },
                           enabled = !backupBusy
                       ) {
                           Icon(Icons.Default.Search, contentDescription = "Căutare globală")
                       }
                       IconButton(
                           onClick = { backupMenuExpanded = true },
                           enabled = !backupBusy
                       ) {
                           Icon(Icons.Default.MoreVert, contentDescription = "Meniu opțiuni")
                       }
                       DropdownMenu(
                           expanded = backupMenuExpanded,
                           onDismissRequest = { backupMenuExpanded = false }
                       ) {
                           DropdownMenuItem(
                               text = { Text("Creează backup (.db)") },
                               onClick = {
                                   backupMenuExpanded = false
                                   exportLauncher.launch("gradina-mea-backup-${LocalDate.now()}.db")
                               },
                               leadingIcon = { Icon(Icons.Default.Backup, contentDescription = null) }
                           )
                           DropdownMenuItem(
                               text = { Text("Restaurează backup (.db)") },
                               onClick = {
                                   backupMenuExpanded = false
                                   showRestoreConfirm = true
                               },
                               leadingIcon = { Icon(Icons.Default.SettingsBackupRestore, contentDescription = null) }
                           )
                           HorizontalDivider()
                           DropdownMenuItem(
                               text = { Text("Despre aplicație & Stare") },
                               onClick = {
                                   backupMenuExpanded = false
                                   showAboutDialog = true
                               },
                               leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) }
                           )
                       }
                   }
               )
           },
                 bottomBar = {
                     NavigationBar(
                         containerColor = Color(0xFFEAF3FB),
                         tonalElevation = 4.dp,
                         windowInsets = WindowInsets(0, 0, 0, 0)
                     ) {
                         tabs.forEachIndexed { i, t ->
                             NavigationBarItem(
                                 selected = selected == i,
                                 onClick = { selected = i },
                                 icon = {
                                     Icon(
                                         imageVector = t.icon,
                                          contentDescription = t.label,
                                          modifier = Modifier.size(22.dp)
                                     )
                                 },
                                 label = {
                                     Text(
                                         text = t.label,
                                          maxLines = 1,
                                          softWrap = false,
                                          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.sp)
                                     )
                                 },
                                 alwaysShowLabel = true
                             )
                         }
                     }
                 }
        ) { padding ->
            when (selected) {
                0 -> HomeScreen(
                    Modifier.padding(padding), areas, plants, tasks, seeds, seedlingBatches, harvests, irrigation,
                    onAddTask = { title, date, area, priority ->
                        scope.launch {
                            dao.insertTask(
                                WorkTask(
                                    title = title,
                                    dueDate = date,
                                    areaName = area,
                                    priority = priority
                                )
                            )
                        }
                    }
                )
                1 -> MapScreen(
                    Modifier.padding(padding), areas, plants, plantPositions,
                    areaRows, areaRowAssignments, catalog, categories, companionRules, seeds,
                    onAddSownPlant = { plant ->
                        scope.launch {
                            db.withTransaction {
                                val catalogItem = dao.allCatalogItemsOnce().firstOrNull {
                                    it.name.trim().equals(plant.name.trim(), ignoreCase = true) &&
                                    it.variety.trim().equals(plant.variety.trim(), ignoreCase = true)
                                }
                                dao.insertPlant(
                                    plant.copy(catalogId = catalogItem?.id)
                                )
                            }
                        }
                    },
                    onAddSeedLot = { crop, variety, source, qty ->
                        scope.launch {
                            dao.insertSeed(
                                SeedLot(
                                    crop = crop,
                                    variety = variety,
                                    source = source,
                                    initialQuantity = qty,
                                    remainingQuantity = qty
                                )
                            )
                        }
                    },
                    onApplyCompanionSuggestion = { area, item ->
                        scope.launch {
                            db.withTransaction {
                                val catalogItem = catalog.firstOrNull { it.name.trim().equals(item.name.trim(), ignoreCase = true) }
                                val plantId = dao.insertPlant(
                                    GardenPlant(
                                        areaId = area.id,
                                        name = item.name,
                                        variety = "Companion",
                                        status = "Planificată",
                                        role = "Companion",
                                        catalogId = catalogItem?.id,
                                        plantedCount = item.quantity,
                                        sowingDate = today()
                                    )
                                )

                                val areaPlantsInDb = dao.plantsForArea(area.id)
                                val areaPositionsInDb = dao.allPlantPositionsOnce()
                                val catalogItems = dao.allCatalogItemsOnce()

                                val cap = calculatePlantingCapacity(
                                    lengthMeters = area.lengthMeters,
                                    widthMeters = area.widthMeters,
                                    rowCount = 10,
                                    orientation = "LUNGIME",
                                    pattern = "DREPT",
                                    rowSpacingCm = 40.0,
                                    plantSpacingCm = 30.0,
                                    edgeMarginCm = 7.0,
                                    plantName = item.name,
                                    variety = "Companion",
                                    catalogCategory = catalogItem?.category ?: "Plante companion",
                                    plantCatalogId = catalogItem?.id,
                                    existingPlants = areaPlantsInDb,
                                    existingPositions = areaPositionsInDb,
                                    catalog = catalogItems
                                )

                                val borderCoords = cap?.availableCoordinates?.filter { it.isBorder } ?: emptyList()
                                val count = item.quantity.coerceAtLeast(1)

                                if (borderCoords.isNotEmpty()) {
                                    for (i in 0 until count) {
                                        val coord = borderCoords[i % borderCoords.size]
                                        dao.insertPlantPosition(
                                            PlantPosition(
                                                plantId = plantId,
                                                rowIndex = coord.rowIndex,
                                                plantIndex = i % borderCoords.size,
                                                xCm = coord.xCm,
                                                yCm = coord.yCm,
                                                occupancy = "OCUPAT"
                                            )
                                        )
                                    }
                                } else {
                                    val lengthCm = (area.lengthMeters ?: 2.0) * 100.0
                                    val widthCm = (area.widthMeters ?: 2.0) * 100.0
                                    val perimeter = 2.0 * (lengthCm + widthCm)
                                    val step = perimeter / count

                                    var currentDist = 0.0
                                    for (i in 0 until count) {
                                        val (x, y) = when {
                                            currentDist <= lengthCm -> Pair(currentDist, 7.0)
                                            currentDist <= lengthCm + widthCm -> Pair(lengthCm - 7.0, currentDist - lengthCm)
                                            currentDist <= 2.0 * lengthCm + widthCm -> Pair(2.0 * lengthCm + widthCm - currentDist, widthCm - 7.0)
                                            else -> Pair(7.0, perimeter - currentDist)
                                        }
                                        dao.insertPlantPosition(
                                            PlantPosition(
                                                plantId = plantId,
                                                rowIndex = 0,
                                                plantIndex = i,
                                                xCm = x.coerceIn(5.0, lengthCm - 5.0),
                                                yCm = y.coerceIn(5.0, widthCm - 5.0),
                                                occupancy = "OCUPAT"
                                            )
                                        )
                                        currentDist += step
                                    }
                                }
                            }
                        }
                    },
                    onAddArea = { name, area, type, notes, length, width -> scope.launch { dao.insertArea(GardenArea(name = name, areaSquareMeters = area, type = type, notes = notes, lengthMeters = length, widthMeters = width)) } },
                    onAddPlant = { plant, coordinates, onResult ->
                        scope.launch {
                            val saveError = try {
                                db.withTransaction {
                                    val areaId = plant.areaId
                                        ?: error("Planta nu este asociată unei zone.")
                                    val currentArea = dao.areaById(areaId)
                                        ?: error("Zona selectată nu mai există.")
                                    val currentCatalog = dao.allCatalogItemsOnce()
                                    val catalogItem = currentCatalog.firstOrNull {
                                        it.id == plant.catalogId
                                    } ?: error("Cultura nu mai este disponibilă în catalog.")

                                    val currentPlants = dao.plantsForArea(areaId)
                                    val currentPlantIds = currentPlants.map { it.id }.toSet()
                                    val currentPositions = dao.allPlantPositionsOnce()
                                        .filter { it.plantId in currentPlantIds }

                                    val crossCm = (
                                        if (plant.rowOrientation == "LUNGIME") {
                                            currentArea.widthMeters
                                        } else {
                                            currentArea.lengthMeters
                                        }
                                    )?.times(100.0) ?: 0.0

                                    val maxRowsToCheck = if (
                                        crossCm > 0.0 &&
                                        plant.rowSpacingCm > 0.0 &&
                                        plant.edgeMarginCm >= 0.0
                                    ) {
                                        (((crossCm - 2.0 * plant.edgeMarginCm) /
                                            plant.rowSpacingCm).toInt() + 1).coerceAtLeast(1)
                                    } else {
                                        1
                                    }

                                    val freshCapacity = calculatePlantingCapacity(
                                        lengthMeters = currentArea.lengthMeters,
                                        widthMeters = currentArea.widthMeters,
                                        rowCount = maxRowsToCheck,
                                        orientation = plant.rowOrientation,
                                        pattern = plant.plantingPattern,
                                        rowSpacingCm = plant.rowSpacingCm,
                                        plantSpacingCm = plant.plantSpacingCm,
                                        edgeMarginCm = plant.edgeMarginCm,
                                        plantName = plant.name,
                                        variety = plant.variety,
                                        catalogCategory = catalogItem.category,
                                        plantCatalogId = catalogItem.id,
                                        existingPlants = currentPlants,
                                        existingPositions = currentPositions,
                                        catalog = currentCatalog
                                    ) ?: error("Nu s-a putut reverifica schema de plantare. Verifică dimensiunile și distanțele.")

                                    require(coordinates.isNotEmpty()) {
                                        "Selectează cel puțin o poziție pentru cultură."
                                    }
                                    require(plant.plannedCount == coordinates.size) {
                                        "Numărul de plante nu corespunde pozițiilor selectate."
                                    }
                                    require(
                                        coordinates.map { it.rowIndex to it.plantIndex }.distinct().size == coordinates.size
                                    ) {
                                        "Schema conține poziții duplicate."
                                    }
                                    require(
                                        coordinates.distinctBy {
                                            (it.xCm * 1000.0).toLong() to (it.yCm * 1000.0).toLong()
                                        }.size == coordinates.size
                                    ) {
                                        "Ai selectat de mai multe ori aceeași poziție."
                                    }

                                    coordinates.groupBy { it.rowIndex }.forEach { (rIdx, coordsInRow) ->
                                        val rowInfo = freshCapacity.rowInfos.firstOrNull { it.rowIndex == rIdx }
                                        if (rowInfo != null) {
                                            require(coordsInRow.size <= rowInfo.maxAddable) {
                                                "Nu poți adăuga mai mult de ${rowInfo.maxAddable} plante pe Rândul R${rowInfo.rowNumber} (${coordsInRow.size} solicitate, ${rowInfo.maxAddable} libere)."
                                            }
                                        }
                                    }
                                    val isManualPlacement = coordinates.none { selected ->
                                        freshCapacity.availableCoordinates.any { candidate ->
                                            kotlin.math.abs(candidate.xCm - selected.xCm) < 0.001 &&
                                                kotlin.math.abs(candidate.yCm - selected.yCm) < 0.001
                                        }
                                    }

                                    if (isManualPlacement) {
                                        val lengthCm = (currentArea.lengthMeters ?: 0.0) * 100.0
                                        val widthCm = (currentArea.widthMeters ?: 0.0) * 100.0
                                        require(coordinates.all { pos ->
                                            pos.xCm >= plant.edgeMarginCm - 0.001 &&
                                                pos.xCm <= lengthCm - plant.edgeMarginCm + 0.001 &&
                                                pos.yCm >= plant.edgeMarginCm - 0.001 &&
                                                pos.yCm <= widthCm - plant.edgeMarginCm + 0.001
                                        }) {
                                            "Una sau mai multe poziții manuale depășesc marginea de protecție a zonei."
                                        }

                                        val activeExisting = currentPlants.flatMap { p ->
                                            val item = p.catalogId?.let { id -> currentCatalog.firstOrNull { c -> c.id == id } }
                                                ?: currentCatalog.firstOrNull { c -> c.name == p.name && c.variety == p.variety }
                                            val spacing = p.plantSpacingCm.takeIf { it > 0 }
                                                ?: item?.plantSpacingCm?.takeIf { it > 0 }
                                                ?: plant.plantSpacingCm
                                            currentPositions.filter { it.plantId == p.id && it.occupancy != "ELIBERAT" }
                                                .map { pos -> pos to spacing }
                                        }

                                        for (pos in coordinates) {
                                            for ((exPos, exSpacing) in activeExisting) {
                                                val reqDist = (plant.plantSpacingCm + exSpacing) / 2.0
                                                val dx = pos.xCm - exPos.xCm
                                                val dy = pos.yCm - exPos.yCm
                                                require(dx * dx + dy * dy >= reqDist * reqDist - 0.001) {
                                                    "Poziția manuală (${fmt(pos.xCm)}, ${fmt(pos.yCm)}) cm este prea aproape de o plantă existentă."
                                                }
                                            }
                                        }

                                        for (i in coordinates.indices) {
                                            for (j in i + 1 until coordinates.size) {
                                                val p1 = coordinates[i]
                                                val p2 = coordinates[j]
                                                val dx = p1.xCm - p2.xCm
                                                val dy = p1.yCm - p2.yCm
                                                require(dx * dx + dy * dy >= plant.plantSpacingCm * plant.plantSpacingCm - 0.001) {
                                                    "Două poziții selectate manual sunt prea apropiate una de alta."
                                                }
                                            }
                                        }
                                    } else {
                                        require(coordinates.all { selected ->
                                            freshCapacity.availableCoordinates.any { candidate ->
                                                kotlin.math.abs(candidate.xCm - selected.xCm) < 0.001 &&
                                                    kotlin.math.abs(candidate.yCm - selected.yCm) < 0.001
                                            }
                                        }) {
                                            "Una sau mai multe poziții nu mai sunt disponibile sau nu respectă distanțele necesare. Verifică schema și încearcă din nou."
                                        }
                                    }

                                    val plantId = dao.insertPlant(plant)
                                    dao.insertPlantPositions(
                                        coordinates.map { position ->
                                            PlantPosition(
                                                plantId = plantId,
                                                rowIndex = position.rowIndex,
                                                plantIndex = position.plantIndex,
                                                xCm = position.xCm,
                                                yCm = position.yCm
                                            )
                                        }
                                    )
                                }
                                null
                            } catch (cancellation: kotlinx.coroutines.CancellationException) {
                                throw cancellation
                            } catch (exception: Exception) {
                                exception.message ?: "Nu s-a putut salva cultura. Încearcă din nou."
                            }
                            onResult(saveError)
                        }
                    },
                   onAddOrchardTree = { area, plant, rowId, slotIndex ->
                       scope.launch {
                           db.withTransaction {
                               require(area.type.equals("Pomi fructiferi", ignoreCase = true))
                               require(plant.role == "Sâmbure" || plant.role == "Puiet")
                               require(
                                   (plant.role == "Sâmbure" && plant.status in listOf("Planificată", "Semănată")) ||
                                   (plant.role == "Puiet" && plant.status in listOf("Planificată", "Plantată"))
                               )

                               val row = dao.areaRowById(rowId)
                                   ?: error("Rândul selectat nu mai există.")
                               require(row.areaId == area.id)
                               require(slotIndex in 0 until row.slotCount)
                               require(dao.assignmentForSlot(rowId, slotIndex) == null)

                               val plantId = dao.insertPlant(
                                   plant.copy(
                                       areaId = area.id,
                                       plannedCount = 1,
                                       plantedCount = if (plant.status == "Planificată") 0 else 1,
                                       rowCount = 1,
                                       plantSpacingCm = row.plantSpacingCm
                                   )
                               )
                               dao.insertAreaRowAssignment(
                                   AreaRowAssignment(
                                       rowId = rowId,
                                       slotIndex = slotIndex,
                                       plantId = plantId
                                   )
                               )
                           }
                       }
                   },
                   onUpdateArea = { a -> scope.launch { dao.updateArea(a) } },
                    onDeleteArea = { a -> scope.launch { db.withTransaction { dao.deletePlantsOfArea(a.id); dao.deleteArea(a) } } },
                    onDeletePlant = { plant ->
                        scope.launch { db.withTransaction { dao.deletePlant(plant) } }
                    },
                    onUpdatePlant = { plant ->
                        scope.launch { db.withTransaction { dao.updatePlant(plant) } }
                    },
                    onReleasePosition = { positionId ->
                        scope.launch { dao.releasePlantPosition(positionId) }
                    },
                    onReleaseRow = { plantId, rowIndex ->
                        scope.launch { dao.releasePlantRow(plantId, rowIndex) }
                    },
                    onReleaseAllPositions = { plantId ->
                        scope.launch { dao.releaseAllPlantPositions(plantId) }
                    },
                    onSaveAreaLayout = { area, requestedRows, placements ->
                        scope.launch {
                            db.withTransaction {
                                require(requestedRows.all { it.areaId == area.id })
                                require(requestedRows.all {
                                    it.rowNumber > 0 &&
                                    it.lengthCm > 0.0 &&
                                    it.plantSpacingCm > 0.0 &&
                                    it.slotCount > 0
                                })
                                require(requestedRows.map { it.rowNumber }.distinct().size == requestedRows.size)
                                require(placements.map { it.plantId }.distinct().size == placements.size)
                                require(placements.map { it.rowNumber to it.slotIndex }.distinct().size == placements.size)

                                val areaPlants = dao.plantsForArea(area.id).associateBy { it.id }
                                val rowsByNumber = requestedRows.associateBy { it.rowNumber }

                                require(placements.all { placement ->
                                    val row = rowsByNumber[placement.rowNumber]
                                    val plant = areaPlants[placement.plantId]
                                    row != null &&
                                    plant != null &&
                                    placement.slotIndex in 0 until row.slotCount
                                })

                                val oldRows = dao.areaRowsOnce(area.id)
                                val requestedExistingRowIds = requestedRows
                                    .map { it.id }
                                    .filter { it > 0L }
                                    .toSet()
                                val removedRows = oldRows.filter { it.id !in requestedExistingRowIds }
                                val removedRowIds = removedRows.map { it.id }.toSet()

                                val removedTreeIds = if (
                                    area.type.equals("Pomi fructiferi", ignoreCase = true) &&
                                    removedRowIds.isNotEmpty()
                                ) {
                                    dao.assignmentsForArea(area.id)
                                        .filter { it.rowId in removedRowIds }
                                        .map { it.plantId }
                                        .distinct()
                                        .filter { treeId ->
                                            areaPlants[treeId]?.role in listOf("Sâmbure", "Puiet")
                                        }
                                        .toSet()
                                } else {
                                    emptySet()
                                }

                                removedTreeIds.forEach { treeId ->
                                    areaPlants[treeId]?.let { dao.deletePlant(it) }
                                }

                                oldRows.forEach { dao.clearAssignmentsForRow(it.id) }

                                val oldById = oldRows.associateBy { it.id }
                                val savedRows = mutableMapOf<Int, Long>()

                                requestedRows.sortedBy { it.rowNumber }.forEach { requested ->
                                    val old = oldById[requested.id].takeIf { requested.id > 0L }
                                    val rowId = if (old != null) {
                                        dao.updateAreaRow(requested.copy(id = old.id))
                                        old.id
                                    } else {
                                        dao.insertAreaRow(requested.copy(id = 0))
                                    }
                                    savedRows[requested.rowNumber] = rowId
                                }

                                removedRows.forEach { dao.deleteAreaRow(it) }

                                placements.filterNot { it.plantId in removedTreeIds }.forEach { placement ->
                                    val rowId = savedRows.getValue(placement.rowNumber)
                                    dao.insertAreaRowAssignment(
                                        AreaRowAssignment(
                                            rowId = rowId,
                                            slotIndex = placement.slotIndex,
                                            plantId = placement.plantId
                                        )
                                    )
                                }
                            }
                        }
                    },
                    onAddCatalogItem = { item -> scope.launch { dao.insertCatalogItem(item) } },
                    onUpdateCatalogItem = { item -> scope.launch { dao.updateCatalogItem(item) } },
                    onDeleteCatalogItem = { item -> scope.launch { dao.deleteCatalogItem(item) } },
                    onCatalogPlant = { plant, item ->
                        scope.launch {
                            db.withTransaction {
                                val existing = dao.allCatalogItemsOnce().firstOrNull {
                                    it.category == item.category &&
                                    it.name.trim().equals(item.name.trim(), ignoreCase = true) &&
                                    it.variety.trim().equals(item.variety.trim(), ignoreCase = true)
                                }

                                val catalogId = if (existing != null) {
                                    dao.updateCatalogItem(existing.copy(
                                        botanicalFamily = item.botanicalFamily,
                                        rowSpacingCm = item.rowSpacingCm,
                                        plantSpacingCm = item.plantSpacingCm,
                                        edgeMarginCm = item.edgeMarginCm
                                    ))
                                    existing.id
                                } else {
                                    dao.insertCatalogItem(item)
                                }

                                if (catalogId > 0L) {
                                    dao.updatePlant(plant.copy(
                                        name = item.name,
                                        variety = item.variety,
                                        catalogId = catalogId,
                                        rowSpacingCm = item.rowSpacingCm,
                                        plantSpacingCm = item.plantSpacingCm,
                                        edgeMarginCm = item.edgeMarginCm,
                                        role = if (item.category == "Plante companion") "Companion" else plant.role
                                    ))
                                }
                            }
                        }
                    }
                    ,
                    onAddCategory = { rawName ->
                        scope.launch {
                            val name = rawName.trim()
                            if (name.isNotEmpty() && dao.plantCategoryNameCount(name) == 0) {
                                dao.insertPlantCategory(
                                    PlantCategory(name = name, sortOrder = categories.size)
                                )
                            }
                        }
                    },
                    onRenameCategory = { category, rawName ->
                        scope.launch {
                            val newName = rawName.trim()
                            val duplicateCount = dao.plantCategoryNameCount(newName)
                            val sameCategory = newName.equals(category.name, ignoreCase = true)

                            if (newName.isNotEmpty() &&
                                (duplicateCount == 0 || (duplicateCount == 1 && sameCategory))
                            ) {
                                db.withTransaction {
                                    dao.renameCatalogCategory(category.name, newName)
                                    dao.renameAreaCategory(category.name, newName)
                                    dao.updatePlantCategory(category.copy(name = newName))
                                }
                            }
                        }
                    },
                    onDeleteCategory = { category ->
                        scope.launch {
                            val catalogCount = dao.catalogCountForCategory(category.name)
                            val areaCount = dao.areaCountForCategory(category.name)

                            if (catalogCount == 0 && areaCount == 0) {
                                dao.deletePlantCategory(category)
                            }
                        }
                    },
                    seedlingBatches = seedlingBatches
                )
                2 -> PlanScreen(
                    Modifier.padding(padding), areas, plants, catalog, plantPositions,
                    seedlingBatches, seedlingTransfers,
                    onAddBatch = { batch ->
                        scope.launch { dao.insertSeedlingBatch(batch) }
                    },
                    onUpdateBatch = { batch ->
                        try {
                            db.withTransaction {
                                val fresh = dao.seedlingBatchById(batch.id)
                                    ?: error("Lotul de răsaduri nu mai există.")
                                val transferred = dao.transfersForBatch(batch.id).sumOf { it.quantity }
                                val baseQuantity = fresh.initialQuantity

                                if (transferred > baseQuantity) {
                                    error("Cantitatea transferată depășește cantitatea inițială a lotului.")
                                }
                                if (batch.lostQuantity !in 0..(baseQuantity - transferred)) {
                                    error("Pierderile depășesc cantitatea rămasă după transferuri.")
                                }
                                if (fresh.sourceType == "PROPRII" &&
                                    batch.emergedQuantity !in 0..baseQuantity
                                ) {
                                    error("Numărul răsadurilor răsărite nu poate depăși numărul semințelor semănate.")
                                }

                                dao.updateSeedlingBatch(
                                    fresh.copy(
                                        emergedQuantity = if (fresh.sourceType == "PROPRII")
                                            batch.emergedQuantity else fresh.emergedQuantity,
                                        lostQuantity = batch.lostQuantity,
                                        availableQuantity = baseQuantity - batch.lostQuantity - transferred
                                    )
                                )
                            }
                            Result.success(Unit)
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Result.failure(e)
                        }
                    },
                    onTransferBatch = { request ->
                        try {
                            db.withTransaction {
                                val fresh = dao.seedlingBatchById(request.batchId)
                                    ?: error("Lotul de răsaduri nu mai există.")
                                val transferred = dao.transfersForBatch(fresh.id).sumOf { it.quantity }
                                val available = fresh.initialQuantity - fresh.lostQuantity - transferred

                                val plantingDate = runCatching {
                                    LocalDate.parse(request.plantingDate)
                                }.getOrNull()

                                if (request.quantity !in 1..available) {
                                    error("Cantitatea solicitată depășește numărul de răsaduri disponibile.")
                                }
                                if (request.rowQuantities.isEmpty() ||
                                    request.rowQuantities.any { it < 0 } ||
                                    request.rowQuantities.sum() != request.quantity ||
                                    request.rowQuantities.none { it > 0 }
                                ) {
                                    error("Repartizarea pe rânduri nu corespunde cantității transferate.")
                                }
                                if (request.direction !in setOf(
                                    "STANGA_DREAPTA", "DREAPTA_STANGA"
                                )) {
                                    error("Direcția de plantare nu este validă.")
                                }
                                if (plantingDate == null) {
                                    error("Data replantării nu este validă.")
                                }
                                if (OrthodoxCalendar.isRestDay(plantingDate)) {
                                    error("Replantarea nu este permisă duminica sau în sărbătorile ortodoxe.")
                                }

                                val area = dao.areaById(request.areaId)
                                    ?: error("Zona de grădină selectată nu mai există.")
                                val catalogItems = dao.allCatalogItemsOnce()
                                val catalogItem = fresh.catalogId?.let { id ->
                                    catalogItems.firstOrNull { it.id == id }
                                } ?: error("Cultura lotului nu mai există în catalog.")

                                val allPlants = dao.allPlantsOnce()
                                val allPositions = dao.allPlantPositionsOnce()
                                val plantsInArea = allPlants.filter { it.areaId == area.id }
                                val areaPlantIds = plantsInArea.map { it.id }.toSet()
                                val positionsInArea = allPositions.filter { it.plantId in areaPlantIds }

                                val capacity = calculatePlantingCapacity(
                                    lengthMeters = area.lengthMeters,
                                    widthMeters = area.widthMeters,
                                    rowCount = request.rowQuantities.size,
                                    orientation = request.orientation,
                                    pattern = request.pattern,
                                    rowSpacingCm = request.rowSpacingCm,
                                    plantSpacingCm = request.plantSpacingCm,
                                    edgeMarginCm = request.edgeMarginCm,
                                    plantName = fresh.crop,
                                    variety = fresh.variety,
                                    catalogCategory = catalogItem.category,
                                    plantCatalogId = fresh.catalogId,
                                    existingPlants = plantsInArea,
                                    existingPositions = positionsInArea,
                                    catalog = catalogItems
                                ) ?: error("Nu există suficient spațiu liber în zona aleasă pentru această amplasare.")

                                val coordinates = selectGroupedPlantCoordinates(
                                    capacity = capacity,
                                    rowQuantities = request.rowQuantities,
                                    orientation = request.orientation,
                                    direction = request.direction,
                                    plantSpacingCm = request.plantSpacingCm
                                ) ?: error("Nu s-au putut calcula pozițiile grupate. Verifică spațiul și distanțele.")

                                if (coordinates.size != request.quantity) {
                                    error("Numărul pozițiilor calculate nu corespunde cantității solicitate.")
                                }

                                val plantId = dao.insertPlant(
                                    GardenPlant(
                                        areaId = area.id,
                                        name = fresh.crop,
                                        variety = fresh.variety,
                                        botanicalFamily = fresh.botanicalFamily,
                                        plantingDate = request.plantingDate,
                                        status = "Plantată",
                                        catalogId = fresh.catalogId,
                                        plannedCount = request.quantity,
                                        plantedCount = request.quantity,
                                        rowCount = request.rowQuantities.count { it > 0 },
                                        rowOrientation = request.orientation,
                                        plantingPattern = request.pattern,
                                        rowSpacingCm = request.rowSpacingCm,
                                        plantSpacingCm = request.plantSpacingCm,
                                        edgeMarginCm = request.edgeMarginCm
                                    )
                                )

                                dao.insertPlantPositions(
                                    coordinates.map { point ->
                                        PlantPosition(
                                            plantId = plantId,
                                            rowIndex = point.rowIndex,
                                            plantIndex = point.plantIndex,
                                            xCm = point.xCm,
                                            yCm = point.yCm
                                        )
                                    }
                                )

                                dao.insertSeedlingTransfer(
                                    SeedlingTransfer(
                                        batchId = fresh.id,
                                        plantId = plantId,
                                        areaId = area.id,
                                        crop = fresh.crop,
                                        variety = fresh.variety,
                                        areaName = area.name,
                                        quantity = request.quantity,
                                        plantingDate = request.plantingDate
                                    )
                                )

                                dao.updateSeedlingBatch(
                                    fresh.copy(availableQuantity = available - request.quantity)
                                )
                            }
                            Result.success(Unit)
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Result.failure(e)
                        }
                    }
                )
                3 -> TaskScreen(
                    Modifier.padding(padding), tasks, areas.map { it.name },
                    onAdd = { title, date, area, priority -> scope.launch { dao.insertTask(WorkTask(title = title, dueDate = date, areaName = area, priority = priority.ifBlank { "Normală" })) } },
                    onStatus = { task, status -> scope.launch { dao.updateTask(task.copy(status = status)) } },
                    onReschedule = { task, date ->
                        scope.launch {
                            dao.updateTask(task.copy(dueDate = date, status = "Planificată"))
                        }
                    },
                    onDelete = { t -> scope.launch { dao.deleteTask(t) } }
                )
                4 -> JournalScreen(
                    Modifier.padding(padding), notes, harvests, irrigation,
                    onNote = { category, text -> scope.launch { dao.insertNote(GardenNote(date = today(), category = category, text = text)) } },
                    onHarvest = { crop, date, qty, unit, area -> scope.launch { dao.insertHarvest(Harvest(crop = crop, date = date, quantity = qty, unit = unit, areaName = area)) } },
                    onWater = { zone, date, mins -> scope.launch { dao.insertIrrigation(IrrigationEvent(zone = zone, dateTime = date, durationMinutes = mins)) } },
                    onDeleteNote = { n -> scope.launch { dao.deleteNote(n) } },
                    onDeleteHarvest = { h -> scope.launch { dao.deleteHarvest(h) } },
                    onDeleteWater = { w -> scope.launch { dao.deleteIrrigation(w) } }
                )
                else -> InventoryScreen(
                    Modifier.padding(padding), seeds, plants,
                    onAddSeed = { crop, variety, source, qty -> scope.launch { dao.insertSeed(SeedLot(crop = crop, variety = variety, source = source, initialQuantity = qty, remainingQuantity = qty)) } },
                    onDeleteSeed = { s -> scope.launch { dao.deleteSeed(s) } },
                    onUpdateSeed = { s -> scope.launch { dao.updateSeed(s) } }
                )
            }
        }
    }
}

@Composable private fun Page(
    modifier: Modifier,
    spacing: Int = 10,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
           verticalArrangement = Arrangement.spacedBy(spacing.dp),
           content = content
    )
}
@Composable private fun Heading(text: String) { Text(text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
@Composable private fun Metric(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier.height(94.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFE7F3FF)),
        border = BorderStroke(1.dp, Color(0xFFFFFFFF)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 8.dp),
               verticalArrangement = Arrangement.Center
        ) {
            Text(
                value,
                 style = MaterialTheme.typography.headlineSmall,
                 fontWeight = FontWeight.Bold,
                 maxLines = 1
            )
            Text(
                label,
                 style = MaterialTheme.typography.bodySmall,
                 maxLines = 2
            )
        }
    }
}

@Composable private fun DeleteButton(
    what: String,
    label: String = "Șterge",
    onConfirm: () -> Unit
) {
    var ask by remember { mutableStateOf(false) }
    TextButton(onClick = { ask = true }) { Text(label) }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text("Ștergi înregistrarea?") },
        text = { Text(what) },
        confirmButton = { TextButton(onClick = { ask = false; onConfirm() }) { Text("Șterge") } },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("Anulează") } }
    )
}

@Composable private fun InfoCard(
    title: String,
    body: String,
    onDelete: (() -> Unit)? = null,
    compact: Boolean = false,
    onEdit: (() -> Unit)? = null
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF5FF)),
        border = BorderStroke(1.dp, Color(0xFFFFFFFF)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            Modifier
            .fillMaxWidth()
            .padding(if (compact) 11.dp else 14.dp),
               verticalArrangement = Arrangement.spacedBy(
                   if (compact) 2.dp else 4.dp
               )
        ) {
            Text(
                title,
                 fontWeight = FontWeight.Bold,
                 style = if (compact) MaterialTheme.typography.titleSmall
                 else MaterialTheme.typography.bodyLarge
            )
            Text(
                body,
                 style = if (compact) MaterialTheme.typography.bodySmall
                 else MaterialTheme.typography.bodyMedium
            )
            if (onEdit != null || onDelete != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onEdit != null) {
                        TextButton(onClick = onEdit) {
                            Icon(Icons.Default.Edit, null)
                            Text("EDIT")
                        }
                    }
                    if (onDelete != null) {
                        DeleteButton(title, onConfirm = onDelete)
                    }
                }
            }
        }
    }
}


@Composable
private fun LocationSettingsDialog(
    currentLocation: LocationInfo,
    onDismiss: () -> Unit,
    onSave: (LocationInfo) -> Unit
) {
    val counties = remember { LocationPreferences.COUNTY_LOCALITIES.keys.sorted() }
    var county by remember { mutableStateOf(currentLocation.county.ifBlank { counties.firstOrNull().orEmpty() }) }

    val rawLocalities = remember(county) {
        LocationPreferences.COUNTY_LOCALITIES[county]?.sorted() ?: emptyList()
    }

    var searchQuery by remember { mutableStateOf("") }
    val filteredLocalities = remember(rawLocalities, searchQuery) {
        if (searchQuery.isBlank()) rawLocalities
        else rawLocalities.filter { it.contains(searchQuery.trim(), ignoreCase = true) }
    }

    var locality by remember {
        mutableStateOf(
            if (rawLocalities.contains(currentLocation.locality)) {
                currentLocation.locality
            } else {
                currentLocation.locality.ifBlank { rawLocalities.firstOrNull().orEmpty() }
            }
        )
    }

    var countyMenuExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configurare Locație Grădină") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Selectați județul și căutați sau alegeți localitatea (oraș, comună, sat în ordine alfabetică):", style = MaterialTheme.typography.bodySmall)

                // 1. Județ Dropdown
                Text("Județ", fontWeight = FontWeight.SemiBold)
                Box {
                    OutlinedButton(
                        onClick = { countyMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(county.ifBlank { "Alege județul..." }, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(
                        expanded = countyMenuExpanded,
                        onDismissRequest = { countyMenuExpanded = false }
                    ) {
                        counties.forEach { c ->
                            DropdownMenuItem(
                                text = { Text(c) },
                                onClick = {
                                    county = c
                                    countyMenuExpanded = false
                                    searchQuery = ""
                                    val firstLoc = LocationPreferences.COUNTY_LOCALITIES[c]?.sorted()?.firstOrNull().orEmpty()
                                    locality = firstLoc
                                }
                            )
                        }
                    }
                }

                // 2. Căutare rapidă localitate / sat
                Text("Caută localitate / sat în $county", fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        locality = it
                    },
                    label = { Text("Scrieți primele litere (ex: Silagiu, Petnic)...") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                // 3. Listă filtrată de localități în ordine alfabetică
                Text("Rezultate în ordine alfabetică:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)

                Card(
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    border = BorderStroke(1.dp, Color.LightGray),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF9FCFF))
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    ) {
                        if (filteredLocalities.isEmpty()) {
                            Text("Nicio localitate găsită. Puteți tasta numele dorit mai jos.", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                        } else {
                            filteredLocalities.forEach { loc ->
                                val isSelected = loc.equals(locality, ignoreCase = true)
                                TextButton(
                                    onClick = { locality = loc },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.textButtonColors(
                                        containerColor = if (isSelected) Color(0xFFD5EAFE) else Color.Transparent
                                    )
                                ) {
                                    Text(
                                        loc,
                                        modifier = Modifier.weight(1f),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) Color(0xFF07345D) else Color(0xFF18334D)
                                    )
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = Color(0xFFE2EDF7))
                            }
                        }
                    }
                }

                // Manual text entry / override
                Text("Localitate selectată / introdusă", fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = locality,
                    onValueChange = { locality = it },
                    label = { Text("Nume localitate / comună / sat") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            val scope = rememberCoroutineScope()
            val context = LocalContext.current
            var isResolving by remember { mutableStateOf(false) }

            TextButton(
                enabled = locality.isNotBlank() && county.isNotBlank() && !isResolving,
                onClick = {
                    scope.launch {
                        isResolving = true
                        val coords = LocationPreferences.resolveCoordinates(context, locality, county)
                        isResolving = false
                        onSave(LocationInfo(
                            locality = locality.trim(),
                            county = county.trim(),
                            latitude = coords.first,
                            longitude = coords.second
                        ))
                    }
                }
            ) {
                Text(if (isResolving) "Se localizează GPS..." else "Salvează")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Anulează") }
        }
    )
}

@Composable
private fun WeatherCard(
    onForecastLoaded: (List<ro.gradinamea.weather.DailyForecast>) -> Unit
) {
    val context = LocalContext.current
    var location by remember { mutableStateOf(LocationPreferences.getLocation(context)) }
    var locationSettingsOpen by remember { mutableStateOf(false) }

    var forecast by remember { mutableStateOf<ro.gradinamea.weather.WeatherForecast?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshKey, location) {
        loading = true
        error = null
        try {
            val result = WeatherService.getForecast(location.latitude, location.longitude)
            forecast = result
            onForecastLoaded(result.days)
        } catch (e: Exception) {
            error = "Prognoza nu este disponibilă momentan. Verifică internetul și încearcă din nou."
        } finally {
            loading = false
        }
    }

    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFE5F4FA)),
        border = BorderStroke(1.dp, Color(0xFFFFFFFF)),
        elevation = CardDefaults.cardElevation(defaultElevation = 5.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Prognoză meteo (Meteoradar)",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "${location.locality}, jud. ${location.county}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = { locationSettingsOpen = true }) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Modifică locația")
                }
            }

            when {
                loading -> {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("Se încarcă prognoza detaliată...")
                    }
                }

                error != null -> {
                    Text(error!!, style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { refreshKey++ }) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Text(" Reîncearcă")
                    }
                }

                forecast != null -> {
                    forecast!!.days.forEach { day ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                val dayName = day.date.dayOfWeek
                                    .getDisplayName(TextStyle.SHORT, Locale("ro"))
                                    .replaceFirstChar { it.uppercase(Locale("ro")) }
                                Text("$dayName ${day.date.dayOfMonth}.${day.date.monthValue}", fontWeight = FontWeight.SemiBold)
                                Text(
                                    WeatherService.description(day.weatherCode),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "${day.minTemperature.toInt()}° / ${day.maxTemperature.toInt()}°",
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "Ploaie: ${day.precipitationProbability}% · Vânt: ${day.windSpeedMax.toInt()} km/h",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        HorizontalDivider()
                    }
                    Text("Sursă: Meteoradar · Prognoză meteo detaliată",
                        style = MaterialTheme.typography.labelSmall)
                    TextButton(onClick = { refreshKey++ }) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Text(" Actualizează")
                    }
                }
            }
        }
    }

    if (locationSettingsOpen) {
        LocationSettingsDialog(
            currentLocation = location,
            onDismiss = { locationSettingsOpen = false },
            onSave = { newLoc ->
                LocationPreferences.saveLocation(context, newLoc)
                location = newLoc
                locationSettingsOpen = false
                refreshKey++
            }
        )
    }
}

@Composable private fun HomeScreen(modifier: Modifier, areas: List<GardenArea>, plants: List<GardenPlant>, tasks: List<WorkTask>, seeds: List<SeedLot>, seedlingBatches: List<SeedlingBatch>, harvests: List<Harvest>, irrigation: List<IrrigationEvent>, onAddTask: (String, String, String, String) -> Unit) {
    var forecastDays by remember {
        mutableStateOf<List<ro.gradinamea.weather.DailyForecast>>(emptyList())
    }

    val context = LocalContext.current
    val preferences = remember {
        context.getSharedPreferences("garden_ai_recommendations", 0)
    }
    var refusedKeys by remember {
        mutableStateOf(preferences.getStringSet("refused", emptySet())?.toSet() ?: emptySet())
    }
    var rescheduleRecommendation by remember {
        mutableStateOf<ro.gradinamea.advisor.GardenRecommendation?>(null)
    }
    var showBioCalendar by remember { mutableStateOf(false) }
    var showBioTreatmentsGuide by remember { mutableStateOf(false) }
    var showPruningGuide by remember { mutableStateOf(false) }
    var showTreatmentCalendarDialog by remember { mutableStateOf(false) }

    val recommendations = remember(areas, plants, tasks, seeds, seedlingBatches, forecastDays) {
        GardenAdvisor.generateRecommendations(
            areas = areas,
            plants = plants,
            tasks = tasks,
            seeds = seeds,
            seedlingBatches = seedlingBatches,
            forecast = forecastDays
        )
    }
    val visibleRecommendations = recommendations
        .filterNot { recommendation ->
            val key = "${recommendation.category}|${recommendation.title}|${recommendation.scheduledDate}"
            key in refusedKeys
        }
        .filterIndexed { index, recommendation ->
            index < 5 || recommendation.category.contains("Calendar ortodox")
        }

    Page(modifier, spacing = 7) {
        Heading("Bun venit în grădina ta")
        Text("Evidență locală pe telefon")
        WeatherCard(onForecastLoaded = { forecastDays = it })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Metric("Zone", areas.size.toString(), Modifier.weight(1f)); Metric("Înregistrări plante", plants.size.toString(), Modifier.weight(1f)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Metric("Lucrări", tasks.count { it.status != "Finalizată" }.toString(), Modifier.weight(1f)); Metric("Loturi semințe", seeds.size.toString(), Modifier.weight(1f)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Metric("Recolte", harvests.size.toString(), Modifier.weight(1f)); Metric("Udări", irrigation.size.toString(), Modifier.weight(1f)) }
        Heading("Grădinarul AI")
        Text("Recomandări generate local, pe baza sezonului și a datelor din grădină.")
        OutlinedButton(
            onClick = { showBioCalendar = true },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color(0xFFE2F7EE),
                contentColor = Color(0xFF0F5132)
            ),
            border = BorderStroke(1.dp, Color(0xFF7DB7EA))
        ) {
            Icon(Icons.Default.CalendarMonth, null)
            Spacer(Modifier.width(8.dp))
            Text("📅 Vezi Calendarul Viitor · Tratamente & Lucrări Bio")
        }
        OutlinedButton(
            onClick = { showBioTreatmentsGuide = true },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color(0xFFE2F7EE),
                contentColor = Color(0xFF0F5132)
            ),
            border = BorderStroke(1.dp, Color(0xFF7DB7EA))
        ) {
            Icon(Icons.Default.Eco, null)
            Spacer(Modifier.width(8.dp))
            Text("🌿 Centru Fitosanitar & Rețete Bio")
        }
        OutlinedButton(
            onClick = { showPruningGuide = true },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color(0xFFEAF5FF),
                contentColor = Color(0xFF1677E8)
            ),
            border = BorderStroke(1.dp, Color(0xFF7DB7EA))
        ) {
            Icon(Icons.Default.ContentCut, null)
            Spacer(Modifier.width(8.dp))
            Text("✂️ Ghid Tăieri · Pomi Fructiferi & Viță de Vie")
        }
        if (visibleRecommendations.isEmpty()) {
            InfoCard(
                "Nicio recomandare momentană",
                "Nu există recomandări noi. Sugestiile refuzate nu vor reveni automat.",
                compact = true
            )
        } else {
            visibleRecommendations.forEach { recommendation ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE7F3FF)),
                    border = BorderStroke(1.dp, Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(recommendation.title, fontWeight = FontWeight.Bold)
                        Text(recommendation.description)
                        Text(
                            "De ce: ${recommendation.reason}\nCategorie: ${recommendation.category}",
                            style = MaterialTheme.typography.bodySmall
                        )

                        if (recommendation.scheduledDate != null) {
                            Text(
                                "Data propusă: ${recommendation.scheduledDate.format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))}" +
                                    if (recommendation.areaName.isNotBlank()) "\nZonă: ${recommendation.areaName}" else "",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (!OrthodoxCalendar.isRestDay(recommendation.scheduledDate)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Button(
                                        onClick = {
                                            val priority = when {
                                                recommendation.priority <= 1 -> "Ridicată"
                                                recommendation.priority >= 3 -> "Scăzută"
                                                else -> "Normală"
                                            }
                                            onAddTask(
                                                recommendation.title,
                                                recommendation.scheduledDate.toString(),
                                                recommendation.areaName,
                                                priority
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF1677E8),
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Planifică") }

                                    OutlinedButton(
                                        onClick = {
                                            val key = "${recommendation.category}|${recommendation.title}|${recommendation.scheduledDate}"
                                            refusedKeys = refusedKeys + key
                                            preferences.edit().putStringSet("refused", refusedKeys).apply()
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = Color(0xFFEAF5FF),
                                            contentColor = Color(0xFF1769AA)
                                        ),
                                        border = BorderStroke(1.dp, Color(0xFF7DB7EA)),
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Refuză") }
                                }
                                OutlinedButton(
                                    onClick = { rescheduleRecommendation = recommendation },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = Color(0xFFEAF5FF),
                                        contentColor = Color(0xFF1769AA)
                                    ),
                                    border = BorderStroke(1.dp, Color(0xFF7DB7EA)),
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Reprogramează") }
                            }
                        }
                    }
                }
            }
        }
        InfoCard(
            "Astăzi în grădină",
            "Lucrările și recomandările tale vor apărea aici după ce le înregistrezi. Duminicile și sărbătorile ortodoxe sunt zile de repaus în planificarea viitoare.",
            compact = true
        )
        InfoCard(
            "Ce este deja introdus", "Structura cunoscută a grădinii: paturi, parcele, căpșuni, livadă, vie, curte, arbuști și zona de răsaduri.",
            compact = true
        )
        InfoCard(
            "Funcții planificate pentru extindere", "Alerte meteo · irigații automate · rotația culturilor · planificare răsaduri și semințe · diagnostic foto AI · fertilizare și mulcire · protecție la îngheț și caniculă.",
            compact = true
        )
        Text("Datele sunt păstrate pe dispozitiv. Nu se pornesc automat irigații și nu se fac cumpărături.", style = MaterialTheme.typography.bodySmall)
    }

    rescheduleRecommendation?.let { recommendation ->
        WorkDatePickerDialog(
            initialDate = recommendation.scheduledDate ?: LocalDate.now(),
            tasks = tasks,
            onCancel = { rescheduleRecommendation = null }
        ) { selected ->
            val priority = when {
                recommendation.priority <= 1 -> "Ridicată"
                recommendation.priority >= 3 -> "Scăzută"
                else -> "Normală"
            }
            onAddTask(
                recommendation.title,
                selected.toString(),
                recommendation.areaName,
                priority
            )
            rescheduleRecommendation = null
        }
    }
    if (showBioCalendar) {
        AiBioCalendarDialog(
            recommendations = recommendations,
            onAddTask = { title, date, area, priority ->
                onAddTask(title, date, area, priority)
            },
            onRefuse = { key ->
                refusedKeys = refusedKeys + key
                preferences.edit().putStringSet("refused", refusedKeys).apply()
            },
            onDismiss = { showBioCalendar = false }
        )
    }
    if (showBioTreatmentsGuide) {
        BioTreatmentsGuideDialog(
            onAddTask = { title, date, area, priority ->
                onAddTask(title, date, area, priority)
            },
            onDismiss = { showBioTreatmentsGuide = false }
        )
    }
    if (showPruningGuide) {
        PruningGuideDialog(
            onAddTask = { title, date, area, priority ->
                onAddTask(title, date, area, priority)
            },
            onDismiss = { showPruningGuide = false }
        )
    }
}

@Composable
private fun BioTreatmentsGuideDialog(
    onAddTask: (String, String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) }
    var showNotice by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("🌿 Centru Fitosanitar & Rețete Bio") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("📋 Calendar & Doze") }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("🧪 Rețete de Casă") }
                    )
                }

                if (showNotice != null) {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFE2F7EE))) {
                        Text(showNotice.orEmpty(), modifier = Modifier.padding(10.dp), color = Color(0xFF0F5132), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedTab == 0) {
                        Text(
                            "Calendar de tratamente pe fenofaze și doze verificate:",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )

                        TreatmentCalendar.entries.forEach { entry ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF5FF)),
                                border = BorderStroke(1.dp, Color.White),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${entry.period} · ${entry.culture}", fontWeight = FontWeight.Bold, color = Color(0xFF1677E8))
                                    Text("Fenofază: ${entry.phenophase}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    Text("Viză: ${entry.targetPestOrDisease}", style = MaterialTheme.typography.bodySmall)
                                    Text("Măsură: ${entry.preventiveMeasure}", style = MaterialTheme.typography.bodySmall)
                                    Text("Tratament: ${entry.treatmentName} (${entry.activeSubstance})", style = MaterialTheme.typography.bodySmall, color = Color(0xFF0F5132), fontWeight = FontWeight.SemiBold)
                                    Text("Doză: ${entry.dosage}", style = MaterialTheme.typography.bodySmall)
                                    Text("Condiții & Restricții: ${entry.applicationConditions} | ${entry.intervalsAndRestrictions}", style = MaterialTheme.typography.bodySmall)
                                    Text("Timp de pauză: ${entry.withholdingPeriod} · Sursă: ${entry.verificationSource}", style = MaterialTheme.typography.labelSmall, color = Color.Gray)

                                    Spacer(Modifier.height(4.dp))
                                    OutlinedButton(
                                        onClick = {
                                            val targetDate = nextWorkingDay(LocalDate.now().plusDays(1))
                                            onAddTask("Tratament: ${entry.treatmentName}", targetDate.toString(), entry.culture, "Ridicată")
                                            showNotice = "✅ S-a programat '${entry.treatmentName}' în Calendar pentru ${targetDate.format(inputDateFormatter)} (cu respectarea repausului ortodox)."
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.CalendarMonth, null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Programează în Calendar")
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            "Rețete de casă și ghid de preparare fără chimicale toxice:",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )

                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF5FF))) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("🍎 Pomii Fructiferi (Sâmburoase & Semințoase)", fontWeight = FontWeight.Bold, color = Color(0xFF1677E8))
                                Text("1. Repaus iarnă (Iebr-Martie): Zeamă Bordeleză (1.5-2%) + Ulei horticol (1.5%).", style = MaterialTheme.typography.bodySmall)
                                Text("2. Deznodare muguri: Piatra vânătă / Zeamă Bordeleză (1%).", style = MaterialTheme.typography.bodySmall)
                                Text("3. Pre-înflorire: Neemex (30ml/10L) + Macerat de coada-calului contra insectelor și ciupercilor.", style = MaterialTheme.typography.bodySmall)
                                Text("4. Înflorire: Fără chimicale! Drojdie de bere (100g/10L) ca biostimulator + fumigene anti-îngheț.", style = MaterialTheme.typography.bodySmall)
                                Text("5. Scuturare petale: Bicarbonat de sodiu (50g/10L) + Macerat de urzică + Săpun potasic.", style = MaterialTheme.typography.bodySmall)
                                Text("6. Creștere fructe: Lapte/Zer (1L/9L apă) + Bacillus thuringiensis (Dipel) contra viermelui fructelor.", style = MaterialTheme.typography.bodySmall)
                                Text("7. Căderea frunzelor (Toamnă): Zeamă Bordeleză (2-3%) pentru dezinfectat rănile.", style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFE2F7EE))) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("🍇 Vița de Vie (Struguri de masă & vin)", fontWeight = FontWeight.Bold, color = Color(0xFF0F5132))
                                Text("1. Repaus iarnă: Zeamă Bordeleză (2%) + Ulei horticol.", style = MaterialTheme.typography.bodySmall)
                                Text("2. Lăstari 5-10 cm: Sulf muiabil (40g/10L) contra acarienilor + Macerat de urzică.", style = MaterialTheme.typography.bodySmall)
                                Text("3. Înainte de înflorire: Zeamă Bordeleză (0.75%) + Bicarbonat de sodiu (50g/10L) + Neemex (30ml/10L).", style = MaterialTheme.typography.bodySmall)
                                Text("4. Formare boabe: Lapte/Zer (1.5L/10L) + Sulf muiabil (30g/10L) contra manei și făinării.", style = MaterialTheme.typography.bodySmall)
                                Text("5. Compactare ciorchini: Drojdie de bere (100g/10L) contra putregaiului cenușiu (Botrytis).", style = MaterialTheme.typography.bodySmall)
                                Text("6. Pârgență: Macerat de coada-calului (bogată în siliciu) + Bicarbonat de potasiu.", style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3CD))) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("🧪 Rețete Bio de Casă", fontWeight = FontWeight.Bold, color = Color(0xFF856404))
                                Text("• Macerat de Urzică: 1kg urzici proaspete / 10L apă, fermentat 7-10 zile. Diluat 1:10 la stropire.", style = MaterialTheme.typography.bodySmall)
                                Text("• Macerat de Coada-Calului: 100g uscată / 10L apă, fiartă 30 min. Diluată 1:5 contra ciupercilor.", style = MaterialTheme.typography.bodySmall)
                                Text("• Soluție Bicarbonat: 50g Bicarbonat + 20ml Ulei floarea-soarelui + 10L apă.", style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFCE8E6))) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("🐝 Combaterea Bio a Viespii Prunelor și Perilor", fontWeight = FontWeight.Bold, color = Color(0xFFC5221F))
                                Text("• Capcane adezive albe: Se montează câte 2-3 capcane ALBE în coroană în faza de buton alb / înflorire (atrag adulții fără a folosi otravă în timpul zborului albinelor).", style = MaterialTheme.typography.bodySmall)
                                Text("• Scuturarea pomilor: Dimineața devreme (pe răcoare sub 12°C), scutură crengile pe o folie pentru a colecta adulții.", style = MaterialTheme.typography.bodySmall)
                                Text("• Strângerea fructelor căzute (Mai-Iunie): Colectează periodic fructele căzute prematur de sub pruni și peri pentru a opri larvele să intre în sol.", style = MaterialTheme.typography.bodySmall)
                                Text("• Arătura/Săpatul toamna: Distruge formele hibernante din sol.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Închide") } }
    )
}

@Composable
private fun PruningGuideDialog(
    onAddTask: (String, String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var showScheduleNotice by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("✂️ Ghid Tăieri · Pomi Fructiferi & Viță de Vie") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Ghid agronomic pentru tăierile de uscat și în verde, adaptate pentru livadă și vie:",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )

                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF5FF))) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("🍎 Pomii Fructiferi (Livada)", fontWeight = FontWeight.Bold, color = Color(0xFF1677E8))
                        Text("1. Tăieri de Iarnă/Primăvară (Februarie - Martie): Când gerul a trecut (-5°C) dar mugurii nu s-au umflat. Se elimină uscăturile, lăstarii lacomi verticali și crengile suprapuse.", style = MaterialTheme.typography.bodySmall)
                        Text("2. Forme de coroană: Vas ameliorat (Piersic, Cais), Palmetă / Piramidă (Măr, Păr, Prun, Cireș).", style = MaterialTheme.typography.bodySmall)
                        Text("3. Tăieri în Verde (Iunie - Iulie): Ciupirea lăstarilor lacomi pentru a lăsa lumina la fructe.", style = MaterialTheme.typography.bodySmall)
                    }
                }

                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFE2F7EE))) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("🍇 Vița de Vie (Viticultură)", fontWeight = FontWeight.Bold, color = Color(0xFF0F5132))
                        Text("1. Tăierea în Uscat (Februarie - Martie): Înainte de plânsul viței. Tăiere Guyot (coardă de rod 8-10 ochi + cep de înlocuire 2 ochi).", style = MaterialTheme.typography.bodySmall)
                        Text("2. Lucrări în Verde (Mai - Iulie): Plivit lăstari nefertili, copilit, cârpit lăstari și desfrunzit parțial la ciorchini.", style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (showScheduleNotice) {
                    Text("✅ Lucrarea de tăiere a fost programată în Calendar pentru următoarea zi lucrătoare fără repaus ortodox!", color = Color(0xFF0F5132), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        val targetDate = nextWorkingDay(LocalDate.now().plusDays(2))
                        onAddTask("Tăieri de primăvară - Livadă și Vie", targetDate.toString(), "Livadă/Vie", "Ridicată")
                        showScheduleNotice = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CalendarMonth, null)
                    Spacer(Modifier.width(8.dp))
                    Text("✂️ Programează Tăierile în Calendar")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Închide") } }
    )
}

@Composable
private fun AiBioCalendarDialog(
    recommendations: List<ro.gradinamea.advisor.GardenRecommendation>,
    onAddTask: (String, String, String, String) -> Unit,
    onRefuse: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("📅 Calendarul Viitor · Lucrări & Tratamente Bio") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Calendar agronomico-bio anticipat pentru toate culturile active (livadă, căpșuni, zmeur, mur, smochin, vie, legume), incluzând îngrijirea solului, tăieri, altoiri, rărirea fructelor și tratamente bio strict ecologice (zeamă bordeleză, ulei horticol, macerat de urzică, sulf, lapte, neemex, bicarbonat, drojdie, coada-calului).",
                    style = MaterialTheme.typography.bodySmall
                )

                if (recommendations.isEmpty()) {
                    Text("Nu există recomandări viitoare în acest moment.")
                } else {
                    recommendations.sortedWith(
                        compareBy<ro.gradinamea.advisor.GardenRecommendation> { it.scheduledDate == null }
                            .thenBy { it.scheduledDate ?: LocalDate.MAX }
                    ).forEach { rec ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFE2F7EE)),
                            border = BorderStroke(1.dp, Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(rec.title, fontWeight = FontWeight.Bold, color = Color(0xFF0F5132))
                                Text(rec.description, style = MaterialTheme.typography.bodySmall, color = Color(0xFF145C38))
                                if (rec.scheduledDate != null) {
                                    Text("Dată propusă: ${rec.scheduledDate.format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                }
                                val isRestDay = rec.scheduledDate != null && OrthodoxCalendar.isRestDay(rec.scheduledDate)
                                val isCalendarNoticeOnly = rec.category.contains("Calendar ortodox") || isRestDay

                                if (isCalendarNoticeOnly) {
                                    Text(
                                        "⚠️ Zi de repaus (Duminică / Sărbătoare Ortodoxă) · Doar avertizare",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFC62828),
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                } else if (rec.scheduledDate != null) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                                        Button(
                                            onClick = {
                                                val priority = when {
                                                    rec.priority <= 1 -> "Ridicată"
                                                    rec.priority >= 3 -> "Scăzută"
                                                    else -> "Normală"
                                                }
                                                onAddTask(rec.title, rec.scheduledDate.toString(), rec.areaName, priority)
                                            },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1677E8), contentColor = Color.White)
                                        ) { Text("Planifică", style = MaterialTheme.typography.labelMedium) }

                                        OutlinedButton(
                                            onClick = { onRefuse("${rec.category}|${rec.title}|${rec.scheduledDate}") },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Refuză", style = MaterialTheme.typography.labelMedium) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Închidere") }
        }
    )
}

@Composable private fun PlanScreen(
    modifier: Modifier,
    areas: List<GardenArea>,
    plants: List<GardenPlant>,
    catalog: List<PlantCatalogItem>,
    plantPositions: List<PlantPosition>,
    seedlingBatches: List<SeedlingBatch>,
    seedlingTransfers: List<SeedlingTransfer>,
    onAddBatch: (SeedlingBatch) -> Unit,
    onUpdateBatch: suspend (SeedlingBatch) -> Result<Unit>,
    onTransferBatch: suspend (SeedlingTransferRequest) -> Result<Unit>
) {
    val unassignedPlants = plants.filter { plant ->
        plant.areaId == null || areas.none { it.id == plant.areaId }
    }

    Page(modifier) {
        Heading("Planul culturilor · 2027")
        Text("Culturile înregistrate în Hartă, grupate automat după zona în care se află.")
        InfoCard("Suprafață disponibilă", "Zonele și suprafețele sunt preluate din grădina configurată în aplicație.")
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFFE2F7EE)),
            border = BorderStroke(1.dp, Color(0xFFA5D6A7)),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("🔄 Recomandare Rotația Culturilor", fontWeight = FontWeight.Bold, color = Color(0xFF0F5132))
                Text("Pentru a menține fertilitatea solului și a preveni bolile specifice (cum ar fi fuzarioza sau mana la Solanacee), se recomandă să nu repeți aceeași familie botanică în aceeași zonă mai des de 3-4 ani.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF145C38))
            }
        }

        areas.forEach { area ->
            val items = plants.filter { it.areaId == area.id }
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF5FF)),
                border = BorderStroke(1.dp, Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(area.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    val dimensions = if (area.widthMeters != null && area.lengthMeters != null) {
                        "Dimensiuni: ${area.widthMeters} × ${area.lengthMeters} m"
                    } else {
                        "Suprafață: ${area.areaSquareMeters} m²"
                    }
                    Text(dimensions, style = MaterialTheme.typography.bodySmall)
                    if (items.isEmpty()) {
                        Text("Nu sunt culturi înregistrate în această zonă.")
                    }
                    items.forEach { p ->
                        HorizontalDivider()
                        Text(
                            p.name + p.variety.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
                            fontWeight = FontWeight.SemiBold
                        )
                        val visibleStatus = when (p.status) {
                            "Existentă", "Înființată" -> "Plantată"
                            else -> p.status
                        }
                        Text("Stadiu: $visibleStatus", style = MaterialTheme.typography.bodySmall)
                        if (p.role != "Principală") {
                            Text("Rol: ${p.role}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (p.plannedCount > 0 || p.plantedCount > 0) {
                            Text(
                                if (p.status == "Semănată") {
                                "Semănate: ${p.plannedCount} · Plantate: ${p.plantedCount}"
                            } else {
                                "Planificate: ${p.plannedCount} · Plantate: ${p.plantedCount}"
                            },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (p.sowingDate.isNotBlank()) {
                            Text("Semănat: ${p.sowingDate}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (p.plantingDate.isNotBlank()) {
                            Text("Plantat: ${p.plantingDate}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (p.notes.isNotBlank()) {
                            Text(p.notes, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        if (unassignedPlants.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF5FF)),
                border = BorderStroke(1.dp, Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Culturi fără zonă asociată", fontWeight = FontWeight.Bold)
                    unassignedPlants.forEach { p ->
                        val visibleStatus = when (p.status) {
                            "Existentă", "Înființată" -> "Plantată"
                            else -> p.status
                        }
                        Text("• ${p.name}${p.variety.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()} — $visibleStatus")
                    }
                }
            }
        }
        InfoCard("Plante companion acceptate", "Pentru tomate: busuioc, mărar, cimbru și gălbenele comestibile. Pentru ardei: crăițe, gălbenele și usturoi pe margine. În parcela cu semiumbră: crăițe, gălbenele, limba-mielului, facelia și alyssum.")
        InfoCard("Culturi acceptate, amplasare încă nestabilită", "Fasole galbenă pitică, fasole oloagă verde, varză albă și câteva plante de varză roșie, conopidă și sfeclă. Cartofii sunt acceptați, dar soiurile și destinația (consum de vară sau și păstrare) nu sunt încă stabilite.")
        InfoCard("Principiu", "Aplicația nu inventează numărul de plante și nu presupune că toate culturile acceptate au fost deja plantate.")
    }
}

@Composable
private fun SeedlingTransferDialog(
    batch: SeedlingBatch,
    available: Int,
    areas: List<GardenArea>,
    existingPlants: List<GardenPlant>,
    existingPositions: List<PlantPosition>,
    catalog: List<PlantCatalogItem>,
    isSaving: Boolean,
    errorMessage: String?,
    onCancel: () -> Unit,
    onSave: (SeedlingTransferRequest) -> Unit
) {
    val catalogItem = catalog.firstOrNull { it.id == batch.catalogId }
        ?: catalog.firstOrNull {
            it.name == batch.crop && it.variety == batch.variety
        }

    var selectedAreaId by remember(areas) {
        mutableStateOf(areas.firstOrNull()?.id)
    }
    val selectedArea = areas.firstOrNull { it.id == selectedAreaId }

    var areaMenuExpanded by remember { mutableStateOf(false) }
    var orientationMenuExpanded by remember { mutableStateOf(false) }
    var patternMenuExpanded by remember { mutableStateOf(false) }
    var directionMenuExpanded by remember { mutableStateOf(false) }
    var datePickerOpen by remember { mutableStateOf(false) }

    var date by remember { mutableStateOf(nextWorkingDay(LocalDate.now())) }
    var quantityText by remember { mutableStateOf("") }
    var orientation by remember { mutableStateOf("LUNGIME") }
    var pattern by remember { mutableStateOf("DREPT") }
    var direction by remember { mutableStateOf("STANGA_DREAPTA") }

    var rowSpacingText by remember {
        mutableStateOf(fmt(catalogItem?.rowSpacingCm ?: 0.0))
    }
    var plantSpacingText by remember {
        mutableStateOf(fmt(catalogItem?.plantSpacingCm ?: 0.0))
    }
    var edgeMarginText by remember {
        mutableStateOf(fmt(catalogItem?.edgeMarginCm ?: 0.0))
    }

    val rowPlantCounts = remember(
        selectedAreaId, orientation, pattern,
        rowSpacingText, plantSpacingText, edgeMarginText
    ) {
        mutableStateMapOf<Int, String>()
    }

    val requestedQuantity = quantityText.toIntOrNull() ?: 0
    val rowSpacing = parseDecimal(rowSpacingText) ?: -1.0
    val plantSpacing = parseDecimal(plantSpacingText) ?: -1.0
    val edgeMargin = parseDecimal(edgeMarginText) ?: -1.0

    val plantsInArea = selectedArea?.let { area ->
        existingPlants.filter { it.areaId == area.id }
    }.orEmpty()
    val plantIdsInArea = plantsInArea.map { it.id }.toSet()
    val positionsInArea = existingPositions.filter {
        it.plantId in plantIdsInArea
    }

    val crossCm = selectedArea?.let { area ->
        (if (orientation == "LUNGIME") area.widthMeters else area.lengthMeters)
            ?.times(100.0)
    } ?: 0.0

    val maxRowsToCheck =
        if (crossCm > 0 && rowSpacing > 0 && edgeMargin >= 0) {
            (((crossCm - 2 * edgeMargin) / rowSpacing).toInt() + 1)
                .coerceAtLeast(1)
        } else 1

    val capacity = if (selectedArea != null && catalogItem != null) {
        calculatePlantingCapacity(
            lengthMeters = selectedArea.lengthMeters,
            widthMeters = selectedArea.widthMeters,
            rowCount = maxRowsToCheck,
            orientation = orientation,
            pattern = pattern,
            rowSpacingCm = rowSpacing,
            plantSpacingCm = plantSpacing,
            edgeMarginCm = edgeMargin,
            plantName = batch.crop,
            variety = batch.variety,
            catalogCategory = catalogItem.category,
            plantCatalogId = batch.catalogId,
            existingPlants = plantsInArea,
            existingPositions = positionsInArea,
            catalog = catalog
        )
    } else null

    val rowQuantities = capacity?.plantsPerRow?.indices?.map { index ->
        rowPlantCounts[index]?.toIntOrNull() ?: 0
    }.orEmpty()

    val selectedRowCount = rowQuantities.count { it > 0 }
    val coordinates = capacity?.let {
        selectGroupedPlantCoordinates(
            capacity = it,
            rowQuantities = rowQuantities,
            orientation = orientation,
            direction = direction,
            plantSpacingCm = plantSpacing
        )
    }

    val validLayout = capacity != null &&
        requestedQuantity in 1..available &&
        rowQuantities.sum() == requestedQuantity &&
        selectedRowCount > 0 &&
        rowQuantities.indices.all {
            rowQuantities[it] in 0..capacity.plantsPerRow[it]
        } &&
        coordinates != null &&
        coordinates.size == requestedQuantity

    val validDate = !OrthodoxCalendar.isRestDay(date)

    AlertDialog(
        onDismissRequest = { if (!isSaving) onCancel() },
        title = { Text("Replantare răsaduri") },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                if (errorMessage != null) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.error)
                }
                Text(
                    "${batch.crop}${batch.variety.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""}",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )
                Text("Disponibile în lot: $available")

                HorizontalDivider()
                Text("Zona de plantare", fontWeight = FontWeight.SemiBold)

                Box {
                    OutlinedButton(
                        onClick = { areaMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = areas.isNotEmpty()
                    ) {
                        Text(
                            selectedArea?.name ?: "Alege zona",
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(
                        expanded = areaMenuExpanded,
                        onDismissRequest = { areaMenuExpanded = false }
                    ) {
                        areas.forEach { area ->
                            DropdownMenuItem(
                                text = { Text(area.name) },
                                onClick = {
                                    selectedAreaId = area.id
                                    areaMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                if (areas.isEmpty()) {
                    Text(
                        "Nu există zone de grădină înregistrate.",
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Text("Data plantării", fontWeight = FontWeight.SemiBold)
                OutlinedButton(
                    onClick = { datePickerOpen = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        toDisplayDate(date.toString()),
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Default.CalendarMonth, contentDescription = null)
                }
                if (!validDate) {
                    Text(
                        "Duminicile și sărbătorile ortodoxe sunt zile de repaus. Alege altă dată.",
                        color = MaterialTheme.colorScheme.error
                    )
                }

                OutlinedTextField(
                    value = quantityText,
                    onValueChange = { quantityText = it.filter(Char::isDigit) },
                    label = { Text("Cantitate de transferat") },
                    supportingText = {
                        Text("Maximum disponibil: $available răsaduri")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = requestedQuantity > available
                )

                HorizontalDivider()
                Text("Schema de plantare", fontWeight = FontWeight.SemiBold)

                Text("Orientarea rândurilor")
                Box {
                    OutlinedButton(
                        onClick = { orientationMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (orientation == "LUNGIME")
                                "De-a lungul lungimii"
                            else "De-a lungul lățimii",
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(
                        expanded = orientationMenuExpanded,
                        onDismissRequest = { orientationMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("De-a lungul lungimii") },
                            onClick = {
                                orientation = "LUNGIME"
                                orientationMenuExpanded = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("De-a lungul lățimii") },
                            onClick = {
                                orientation = "LATIME"
                                orientationMenuExpanded = false
                            }
                        )
                    }
                }

                Text("Dispunerea plantelor")
                Box {
                    OutlinedButton(
                        onClick = { patternMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (pattern == "DREPT") "Rânduri drepte" else "Zig-zag",
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(
                        expanded = patternMenuExpanded,
                        onDismissRequest = { patternMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Rânduri drepte") },
                            onClick = {
                                pattern = "DREPT"
                                patternMenuExpanded = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Zig-zag") },
                            onClick = {
                                pattern = "ZIGZAG"
                                patternMenuExpanded = false
                            }
                        )
                    }
                }


                Text("Sensul de amplasare")

                Box {
                    OutlinedButton(
                        onClick = { directionMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (direction == "STANGA_DREAPTA")
                                "Stânga → dreapta"
                            else "Dreapta → stânga",
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Default.ArrowDropDown, null)
                    }

                    DropdownMenu(
                        expanded = directionMenuExpanded,
                        onDismissRequest = { directionMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Stânga → dreapta") },
                            onClick = {
                                direction = "STANGA_DREAPTA"
                                directionMenuExpanded = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Dreapta → stânga") },
                            onClick = {
                                direction = "DREAPTA_STANGA"
                                directionMenuExpanded = false
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = rowSpacingText,
                    onValueChange = { rowSpacingText = it },
                    label = { Text("Distanță între rânduri (cm)") },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = plantSpacingText,
                    onValueChange = { plantSpacingText = it },
                    label = { Text("Distanță între plante (cm)") },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = edgeMarginText,
                    onValueChange = { edgeMarginText = it },
                    label = { Text("Distanță față de margini (cm)") },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )

                HorizontalDivider()
                Text("Distribuția răsadurilor pe rânduri", fontWeight = FontWeight.SemiBold)

                if (catalogItem == null) {
                    Text(
                        "Cultura nu mai este identificată în catalog. Transferul nu poate continua.",
                        color = MaterialTheme.colorScheme.error
                    )
                } else if (capacity == null) {
                    Text(
                        "Nu se poate calcula capacitatea zonei. Verifică dimensiunile și distanțele.",
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text("Capacitate maximă disponibilă: ${capacity.totalPlants} plante")
                    capacity.plantsPerRow.forEachIndexed { index, maximum ->
                        OutlinedTextField(
                            value = rowPlantCounts[index].orEmpty(),
                            onValueChange = {
                                rowPlantCounts[index] = it.filter(Char::isDigit)
                            },
                            label = {
                                Text("Rândul ${index + 1} · maximum $maximum plante")
                            },
                            supportingText = {
                                Text("Lasă gol sau introdu 0 pentru rândurile nefolosite.")
                            },
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            isError = (rowPlantCounts[index]?.toIntOrNull() ?: 0) > maximum
                        )
                    }
                    Text("Total repartizat: ${rowQuantities.sum()} plante")
                    Text("Previzualizarea amplasării", fontWeight = FontWeight.SemiBold)

                    Text(
                        "Punctele evidențiate sunt răsadurile selectate. Spațiile dintre puncte reprezintă poziții ocupate sau indisponibile.",
                        style = MaterialTheme.typography.bodySmall
                    )

                    val selectedCoordinateKeys = coordinates.orEmpty().map {
                        it.xCm to it.yCm
                    }.toSet()

                    val selectedColor = MaterialTheme.colorScheme.primary
                    val availableColor = MaterialTheme.colorScheme.outlineVariant

                    val previewRunCoordinates = capacity.availableCoordinates.map {
                        if (orientation == "LUNGIME") it.xCm else it.yCm
                    }
                    val previewMinRun = previewRunCoordinates.minOrNull() ?: 0.0
                    val previewMaxRun = previewRunCoordinates.maxOrNull() ?: previewMinRun

                    capacity.availableCoordinates
                        .groupBy { it.rowIndex }
                        .toSortedMap()
                        .forEach { (rowIndex, rowCoordinates) ->
                            val orderedCoordinates = rowCoordinates.sortedBy {
                                if (orientation == "LUNGIME") it.xCm else it.yCm
                            }

                            Text("Rând " + (rowIndex + 1), fontWeight = FontWeight.Medium)

                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(24.dp)
                            ) {
                                val radius = 4.dp.toPx()
                                val usableWidth = (size.width - 2f * radius).coerceAtLeast(0f)
                                val runSpan = previewMaxRun - previewMinRun

                                orderedCoordinates.forEach { point ->
                                    val run = if (orientation == "LUNGIME") {
                                        point.xCm
                                    } else {
                                        point.yCm
                                    }

                                    val x = if (runSpan > 0.001) {
                                        radius +
                                            ((run - previewMinRun) / runSpan).toFloat() * usableWidth
                                    } else {
                                        size.width / 2f
                                    }

                                    val selected = (point.xCm to point.yCm) in selectedCoordinateKeys

                                    drawCircle(
                                        color = if (selected) selectedColor else availableColor,
                                        radius = radius,
                                        center = Offset(x, size.height / 2f)
                                    )
                                }
                            }
                        }


                    if (requestedQuantity > 0 && rowQuantities.sum() != requestedQuantity) {
                        Text(
                            "Repartizează exact cele $requestedQuantity răsaduri pe rânduri.",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        SeedlingTransferRequest(
                            batchId = batch.id,
                            areaId = selectedArea!!.id,
                            quantity = requestedQuantity,
                            plantingDate = date.toString(),
                            rowQuantities = rowQuantities,
                            orientation = orientation,
                            pattern = pattern,
                            direction = direction,
                            rowSpacingCm = rowSpacing,
                            plantSpacingCm = plantSpacing,
                            edgeMarginCm = edgeMargin
                        )
                    )
                },
                enabled = !isSaving && selectedArea != null &&
                    catalogItem != null &&
                    validDate &&
                    validLayout
            ) {
                Text(if (isSaving) "Se salvează..." else "Confirmă replantarea")
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, enabled = !isSaving) { Text("Anulează") }
        }
    )

    if (datePickerOpen) {
        CalendarDatePickerDialog(
            initialDate = date,
            blockRestDays = true,
            onCancel = { datePickerOpen = false }
        ) { selected ->
            date = selected
            datePickerOpen = false
        }
    }
}

@Composable
private fun SeedlingBatchDialog(
    catalog: List<PlantCatalogItem>,
    onCancel: () -> Unit,
    onSave: (SeedlingBatch) -> Unit
) {
    var sourceType by remember { mutableStateOf("PROPRII") }
    val categories = catalog.map { it.category }.distinct().sorted()
    var category by remember { mutableStateOf(categories.firstOrNull().orEmpty()) }
    val crops = catalog.filter { it.category == category }.map { it.name }.distinct().sorted()
    var crop by remember(category, crops) { mutableStateOf(crops.firstOrNull().orEmpty()) }
    val varieties = catalog.filter { it.category == category && it.name == crop }
        .map { it.variety }.distinct().sorted()
    var variety by remember(category, crop, varieties) {
        mutableStateOf(varieties.firstOrNull().orEmpty())
    }
    val catalogItem = catalog.firstOrNull {
        it.category == category && it.name == crop && it.variety == variety
    }
    var quantityText by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(nextWorkingDay(LocalDate.now())) }
    var datePickerOpen by remember { mutableStateOf(false) }
    var categoryMenu by remember { mutableStateOf(false) }
    var cropMenu by remember { mutableStateOf(false) }
    var varietyMenu by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Lot nou de răsaduri") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Text("Sursa lotului", fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        modifier = Modifier.weight(1f).heightIn(min = 58.dp),
                        selected = sourceType == "PROPRII",
                        onClick = { sourceType = "PROPRII" },
                        label = {
                            Text(
                                "Produse de\nmine",
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                maxLines = 2
                            )
                        }
                    )
                    FilterChip(
                        modifier = Modifier.weight(1f).heightIn(min = 58.dp),
                        selected = sourceType == "ACHIZITIONATE",
                        onClick = { sourceType = "ACHIZITIONATE" },
                        label = {
                            Text(
                                "Cumpărate",
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                maxLines = 1
                            )
                        }
                    )
                }

                Text("Categoria", fontWeight = FontWeight.SemiBold)
                Box {
                    OutlinedButton(
                        onClick = { categoryMenu = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(category.ifBlank { "Alege categoria" }, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(
                        expanded = categoryMenu,
                        onDismissRequest = { categoryMenu = false }
                    ) {
                        categories.forEach {
                            DropdownMenuItem(
                                text = { Text(it) },
                                onClick = { category = it; categoryMenu = false }
                            )
                        }
                    }
                }

                Text("Plantă", fontWeight = FontWeight.SemiBold)
                Box {
                    OutlinedButton(
                        onClick = { cropMenu = true },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = crops.isNotEmpty()
                    ) {
                        Text(crop.ifBlank { "Alege planta" }, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(expanded = cropMenu, onDismissRequest = { cropMenu = false }) {
                        crops.forEach {
                            DropdownMenuItem(
                                text = { Text(it) },
                                onClick = { crop = it; cropMenu = false }
                            )
                        }
                    }
                }

                Text("Soi", fontWeight = FontWeight.SemiBold)
                Box {
                    OutlinedButton(
                        onClick = { varietyMenu = true },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = varieties.isNotEmpty()
                    ) {
                        Text(variety.ifBlank { "Fără soi specificat" }, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(expanded = varietyMenu, onDismissRequest = { varietyMenu = false }) {
                        varieties.forEach {
                            DropdownMenuItem(
                                text = { Text(it.ifBlank { "Fără soi specificat" }) },
                                onClick = { variety = it; varietyMenu = false }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = quantityText,
                    onValueChange = { quantityText = it.filter(Char::isDigit) },
                    label = {
                        Text(if (sourceType == "PROPRII") "Număr de semințe semănate" else "Număr de răsaduri cumpărate")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedButton(
                    onClick = { datePickerOpen = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        (if (sourceType == "PROPRII") "Data semănării: " else "Data achiziției: ") +
                            date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = catalogItem != null && (quantityText.toIntOrNull() ?: 0) > 0,
                onClick = {
                    val quantity = quantityText.toIntOrNull() ?: return@TextButton
                    onSave(
                        SeedlingBatch(
                            catalogId = catalogItem?.id,
                            crop = catalogItem?.name.orEmpty(),
                            variety = catalogItem?.variety.orEmpty(),
                            botanicalFamily = catalogItem?.botanicalFamily.orEmpty(),
                            sourceType = sourceType,
                            sowingDate = if (sourceType == "PROPRII") date.toString() else "",
                            purchaseDate = if (sourceType == "ACHIZITIONATE") date.toString() else "",
                            initialQuantity = quantity,
                            emergedQuantity = 0,
                            lostQuantity = 0,
                            availableQuantity = quantity,
                            notes = ""
                        )
                    )
                }
            ) { Text("Salvează lotul") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Renunță") } }
    )

    if (datePickerOpen) {
        WorkDatePickerDialog(
            initialDate = date,
            tasks = emptyList(),
            onCancel = { datePickerOpen = false },
            onConfirm = {
                date = it
                datePickerOpen = false
            }
        )
    }
}

@Composable
private fun SeedlingQuantityDialog(
    batch: SeedlingBatch,
    transferred: Int,
    isSaving: Boolean,
    errorMessage: String?,
    onCancel: () -> Unit,
    onSave: (SeedlingBatch) -> Unit
) {
    var emergedText by remember(batch.id) { mutableStateOf(batch.emergedQuantity.toString()) }
    var lossesText by remember(batch.id) { mutableStateOf(batch.lostQuantity.toString()) }
    val availableAfterUpdate = lossesText.toIntOrNull()?.takeIf {
        transferred <= batch.initialQuantity &&
            it in 0..(batch.initialQuantity - transferred)
    }?.let { batch.initialQuantity - transferred - it }
    AlertDialog(
        onDismissRequest = { if (!isSaving) onCancel() },
        title = { Text("Actualizare lot · ${batch.crop}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (batch.sourceType == "PROPRII") {
                    OutlinedTextField(
                        value = emergedText,
                        onValueChange = { emergedText = it.filter(Char::isDigit) },
                        label = { Text("Răsărite din semințele semănate") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                }
                OutlinedTextField(
                    value = lossesText,
                    onValueChange = { lossesText = it.filter(Char::isDigit) },
                    label = { Text("Pierderi totale") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Text(
                    "Disponibile = cantitatea semănată sau cumpărată − transferate − pierderi. Transferate deja: $transferred.",
                    style = MaterialTheme.typography.bodySmall
                )
                if (availableAfterUpdate != null) {
                    Text(
                        "Răsaduri disponibile după actualizare: $availableAfterUpdate",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (errorMessage != null) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isSaving && transferred <= batch.initialQuantity &&
                    (lossesText.toIntOrNull() ?: -1) in 0..(batch.initialQuantity - transferred) &&
                    (batch.sourceType != "PROPRII" ||
                        (emergedText.toIntOrNull() ?: -1) in 0..batch.initialQuantity),
                onClick = {
                    onSave(batch.copy(
                        emergedQuantity = if (batch.sourceType == "PROPRII")
                            emergedText.toIntOrNull() ?: 0 else batch.emergedQuantity,
                        lostQuantity = lossesText.toIntOrNull() ?: 0
                    ))
                }
            ) { Text(if (isSaving) "Se salvează..." else "Actualizează") }
        },
        dismissButton = { TextButton(onClick = onCancel, enabled = !isSaving) { Text("Renunță") } }
    )
}

private fun stripDiacritics(input: String): String {
    val normalized = java.text.Normalizer.normalize(input, java.text.Normalizer.Form.NFD)
    return "\\p{InCombiningDiacriticalMarks}+".toRegex().replace(normalized, "")
}

private fun plantMapEmoji(plant: GardenPlant, catalog: List<PlantCatalogItem>): String {
    val item = plant.catalogId?.let { id -> catalog.firstOrNull { it.id == id } }
        ?: catalog.firstOrNull {
            stripDiacritics(it.name).equals(stripDiacritics(plant.name), true) &&
            stripDiacritics(it.variety).equals(stripDiacritics(plant.variety), true)
        }
    val rawName = item?.name ?: plant.name
    val rawCategory = item?.category ?: ""
    val n = stripDiacritics(rawName).lowercase()
    val c = stripDiacritics(rawCategory).lowercase()

    return when {
        c.contains("vita") -> "🍇"
        c.contains("caps") || n.contains("caps") -> "🍓"
        n.contains("busuioc") || n.contains("marar") ||
            n.contains("cimbru") || n.contains("leustean") ||
            n.contains("ment") || n.contains("salvi") ||
            n.contains("oregano") || n.contains("tarhon") || n.contains("coriandru") ||
            n.contains("rozmarin") -> "🌿"
        n.contains("lavand") -> "🪻"
        n.contains("crait") || n.contains("galbene") || n.contains("muset") ||
            n.contains("alyssum") -> "🌼"
        n.contains("conduras") -> "🌺"
        n.contains("facelia") || n.contains("limba-mielului") -> "🌸"
        n.contains("tomat") || n.contains("rosie") -> "🍅"
        n.contains("vanat") || n.contains("vinet") -> "🍆"
        n.contains("ardei") || n.contains("gogos") -> "🫑"
        n.contains("castrav") -> "🥒"
        n.contains("fasole") -> "🫘"
        n.contains("mazar") -> "🫛"
        n.contains("ceap") -> "🧅"
        n.contains("usturoi") -> "🧄"
        n.contains("morcov") || n.contains("pastarnac") -> "🥕"
        n.contains("ridiche") -> "🔴"
        n.contains("sfecl") -> "🟣"
        n.contains("praz") || n.contains("patrunjel") ||
            n.contains("telin") -> "🌿"
        n.contains("salat") || n.contains("spanac") || n.contains("varz") ||
            n.contains("gulie") -> "🥬"
        n.contains("broccoli") || n.contains("conopid") -> "🥦"
        n.contains("dovle") -> "🎃"
        n.contains("porumb") -> "🌽"
        n.contains("pepene") -> "🍈"
        n.contains("mar") -> "🍎"
        n.contains("par") || n.contains("gutui") -> "🍐"
        n.contains("cires") || n.contains("visin") -> "🍒"
        n.contains("piersic") || n.contains("nectarin") || n.contains("cais") -> "🍑"
        n.contains("prun") -> "PRUNA"
        n.contains("smochin") -> "🫒"
        n.contains("nuc") || n.contains("alun") || n.contains("migd") -> "🌰"
        n.contains("dud") -> "🍇"
        n.contains("catin") || n.contains("soc") -> "🟠"
        n.contains("maces") -> "🌹"
        n.contains("afin") || n.contains("aronia") || n.contains("coacaz") ||
            n.contains("agris") || n.contains("goji") || n.contains("josta") ||
            n.contains("lonicera") -> "🫐"
        n.contains("zmeur") || n.contains("mur") -> "🍇"
        c.contains("pomi") -> "🌳"
        c.contains("arbust") -> "🫐"
        c.contains("aromat") || c.contains("companion") -> "🌿"
        else -> "🌱"
    }
}

@Composable
private fun getCompanionSuggestionsForPlants(plants: List<GardenPlant>): List<String> {
    val suggestions = mutableSetOf<String>()
    plants.forEach { plant ->
        val name = plant.name.lowercase()
        when {
            name.contains("tomat") -> {
                suggestions.add("Busuioc")
                suggestions.add("Mărar")
                suggestions.add("Cimbru")
                suggestions.add("Gălbenele")
                suggestions.add("Crăițe")
                suggestions.add("Salată")
                suggestions.add("Morcov")
            }
            name.contains("ardei") || name.contains("gogos") || name.contains("vinet") -> {
                suggestions.add("Crăițe")
                suggestions.add("Gălbenele")
                suggestions.add("Busuioc")
                suggestions.add("Ceapă")
                suggestions.add("Usturoi")
                suggestions.add("Spanac")
            }
            name.contains("castrav") -> {
                suggestions.add("Mărar")
                suggestions.add("Salată")
                suggestions.add("Fasole")
                suggestions.add("Mazăre")
                suggestions.add("Crăițe")
            }
            name.contains("morcov") -> {
                suggestions.add("Ceapă")
                suggestions.add("Usturoi")
                suggestions.add("Salată")
                suggestions.add("Ridichi")
                suggestions.add("Rozmarin")
            }
            name.contains("ceap") || name.contains("usturoi") -> {
                suggestions.add("Morcov")
                suggestions.add("Sfeclă")
                suggestions.add("Salată")
                suggestions.add("Roșii")
                suggestions.add("Căpșuni")
            }
            name.contains("capsun") -> {
                suggestions.add("Usturoi")
                suggestions.add("Ceapă")
                suggestions.add("Salată")
                suggestions.add("Spanac")
                suggestions.add("Gălbenele")
            }
            name.contains("varz") || name.contains("conopid") || name.contains("broccoli") || name.contains("gulie") -> {
                suggestions.add("Cimbru")
                suggestions.add("Mărar")
                suggestions.add("Crăițe")
                suggestions.add("Gălbenele")
                suggestions.add("Salată")
            }
            name.contains("fasole") || name.contains("mazar") -> {
                suggestions.add("Castraveți")
                suggestions.add("Porumb")
                suggestions.add("Morcov")
                suggestions.add("Salată")
            }
            else -> {
                suggestions.add("Crăițe")
                suggestions.add("Gălbenele")
                suggestions.add("Busuioc")
                suggestions.add("Mărar")
            }
        }
    }
    val existingNames = plants.map { it.name.lowercase() }.toSet()
    return suggestions.filter { sug -> existingNames.none { it.contains(sug.lowercase()) } }
}

@Composable
private fun AreaGeometryPreview(
    area: GardenArea,
    plants: List<GardenPlant>,
    plantPositions: List<PlantPosition>,
    areaRows: List<AreaRow>,
    areaRowAssignments: List<AreaRowAssignment>,
    catalog: List<PlantCatalogItem>
) {
    val length = area.lengthMeters?.takeIf { it > 0 }?.times(100)
    val width = area.widthMeters?.takeIf { it > 0 }?.times(100)

    if (length == null || width == null) {
        Text("Completează lungimea și lățimea zonei pentru a afișa harta la scară.",
            style = MaterialTheme.typography.bodySmall)
        return
    }

    val isOrchard = area.type.equals("Pomi fructiferi", ignoreCase = true)
    val rows = areaRows.filter { it.areaId == area.id }.sortedBy { it.rowNumber }
    val rowIds = rows.map { it.id }.toSet()
    val assignmentsBySlot = areaRowAssignments
        .filter { it.rowId in rowIds }
        .associateBy { it.rowId to it.slotIndex }
    val plantsById = plants.associateBy { it.id }

    val borderColor = MaterialTheme.colorScheme.primary
    val rowColor = MaterialTheme.colorScheme.primary
    val freeSlotColor = MaterialTheme.colorScheme.secondary

    val markers = plants.flatMap { plant ->
        plantPositions
            .filter { it.plantId == plant.id && it.occupancy != "ELIBERAT" }
            .map { Triple(it.xCm, it.yCm, plantMapEmoji(plant, catalog)) }
    }

    Canvas(Modifier.fillMaxWidth().height(220.dp)) {
        val scale = min(size.width / length.toFloat(), size.height / width.toFloat())
        val rectWidth = length.toFloat() * scale
        val rectHeight = width.toFloat() * scale
        val left = (size.width - rectWidth) / 2f
        val top = (size.height - rectHeight) / 2f
        val right = left + rectWidth
        val bottom = top + rectHeight
        val step = 25f * scale

        if (step > 0f) {
            var x = left
            while (x <= right + 0.1f) {
                drawLine(Color.LightGray, Offset(x, top), Offset(x, bottom),
                    strokeWidth = 1.dp.toPx())
                x += step
            }
            var y = top
            while (y <= bottom + 0.1f) {
                drawLine(Color.LightGray, Offset(left, y), Offset(right, y),
                    strokeWidth = 1.dp.toPx())
                y += step
            }
        }

        drawRect(borderColor, Offset(left, top), Size(rectWidth, rectHeight),
            style = Stroke(width = 2.dp.toPx()))

        val isGazon = area.name.contains("Gazon", ignoreCase = true) || area.type.contains("Gazon", ignoreCase = true)
        if (isGazon) {
            drawRect(
                color = Color(0xFFC8E6C9),
                topLeft = Offset(left, top),
                size = Size(rectWidth, rectHeight)
            )
        }

        val emojiPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            textAlign = AndroidPaint.Align.CENTER
            textSize = 16.dp.toPx()
            typeface = Typeface.DEFAULT
        }

        fun drawPlum(center: Offset) {
            rotate(-10f, pivot = center) {
                // Codiță
                drawLine(
                    color = Color(0xFF79502B),
                    start = Offset(center.x + 1.dp.toPx(), center.y - 6.dp.toPx()),
                    end = Offset(center.x + 2.dp.toPx(), center.y - 10.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx()
                )

                // Frunzuliță verde
                drawOval(
                    color = Color(0xFF4F8B35),
                    topLeft = Offset(center.x - 4.dp.toPx(), center.y - 10.dp.toPx()),
                    size = Size(5.dp.toPx(), 2.8.dp.toPx())
                )

                // Prună ovală, violetă
                drawOval(
                    color = Color(0xFF542078),
                    topLeft = Offset(center.x - 5.5.dp.toPx(), center.y - 7.dp.toPx()),
                    size = Size(11.dp.toPx(), 15.dp.toPx())
                )
                // Luciu discret
                drawOval(
                    color = Color(0x887F42B5),
                    topLeft = Offset(center.x - 3.5.dp.toPx(), center.y - 5.dp.toPx()),
                    size = Size(3.dp.toPx(), 7.dp.toPx())
                )
            }
        }

        fun drawPlantEmoji(emoji: String, center: Offset) {
            if (emoji == "PRUNA") {
                drawPlum(center)
            } else {
                val metrics = emojiPaint.fontMetrics
                val baseline = center.y - (metrics.ascent + metrics.descent) / 2f
                drawContext.canvas.nativeCanvas.drawText(emoji, center.x, baseline, emojiPaint)
            }
        }

        if (isOrchard) {
            rows.forEach { row ->
                val angle = row.orientationDegrees * Math.PI / 180.0
                val startX = left + row.startXCm.toFloat() * scale
                val startY = top + row.startYCm.toFloat() * scale
                val endX = startX + (kotlin.math.cos(angle) * row.lengthCm * scale).toFloat()
                val endY = startY + (kotlin.math.sin(angle) * row.lengthCm * scale).toFloat()

                drawLine(rowColor, Offset(startX, startY), Offset(endX, endY),
                    strokeWidth = 2.dp.toPx())

                repeat(row.slotCount) { slot ->
                    val distance = slot * row.plantSpacingCm * scale
                    val center = Offset(
                        startX + (kotlin.math.cos(angle) * distance).toFloat(),
                        startY + (kotlin.math.sin(angle) * distance).toFloat()
                    )
                    val assignment = assignmentsBySlot[row.id to slot]
                    val plant = assignment?.let { plantsById[it.plantId] }

                    if (plant != null) {
                        drawPlantEmoji(plantMapEmoji(plant, catalog), center)
                    } else {
                        drawCircle(freeSlotColor, 4.dp.toPx(), center)
                        drawCircle(Color.White, 4.dp.toPx(), center,
                            style = Stroke(width = 1.dp.toPx()))
                    }
                }
            }
        } else {
            markers.forEach { (xCm, yCm, emoji) ->
                val center = Offset(left + xCm.toFloat() * scale,
                    top + yCm.toFloat() * scale)
                drawPlantEmoji(emoji, center)
            }
        }
    }

    Text("${fmt(length / 100)} m × ${fmt(width / 100)} m · grilă de 25 cm",
        style = MaterialTheme.typography.labelMedium)

    if (isOrchard) {
        Text("Punct mic: loc liber · Pictogramă: pom existent",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun AddSeedLotQuickDialog(
    onDismiss: () -> Unit,
    onSave: (crop: String, variety: String, source: String, qty: String) -> Unit
) {
    var crop by remember { mutableStateOf("") }
    var variety by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("") }
    var qty by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("＋ Lot nou de semințe") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = crop,
                    onValueChange = { crop = it },
                    label = { Text("Cultură / Plantă (ex: Tomate, Ardei)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = variety,
                    onValueChange = { variety = it },
                    label = { Text("Soi (ex: Siriana, Kapia)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = source,
                    onValueChange = { source = it },
                    label = { Text("Sursă / Producător (opțional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = qty,
                    onValueChange = { qty = it },
                    label = { Text("Cantitate semințe (opțional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = crop.isNotBlank(),
                onClick = {
                    onSave(crop.trim(), variety.trim(), source.trim(), qty.trim())
                    onDismiss()
                }
            ) { Text("Adaugă în inventar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Anulează") }
        }
    )
}

@Composable
private fun SowAlveolaDialog(
    cellIndex: Int,
    catalog: List<PlantCatalogItem>,
    seeds: List<SeedLot>,
    onAddSeedLot: (crop: String, variety: String, source: String, qty: String) -> Unit,
    onDismiss: () -> Unit,
    onSow: (crop: String, variety: String) -> Unit
) {
    var showAddSeedQuick by remember { mutableStateOf(false) }
    var seedLotMenu by remember { mutableStateOf(false) }
    var selectedSeedLot by remember { mutableStateOf<SeedLot?>(seeds.firstOrNull()) }

    if (showAddSeedQuick) {
        AddSeedLotQuickDialog(
            onDismiss = { showAddSeedQuick = false },
            onSave = { c, v, src, q ->
                onAddSeedLot(c, v, src, q)
                showAddSeedQuick = false
            }
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Plantă nouă Răsadniță legume (Alveola #$cellIndex)") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Selectați din loturile de semințe înregistrate în inventar pentru această alveolă:", style = MaterialTheme.typography.bodySmall)

                    Text("Lot de semințe", fontWeight = FontWeight.SemiBold)
                    Box {
                        OutlinedButton(
                            onClick = { seedLotMenu = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                selectedSeedLot?.let { "${it.crop} · ${it.variety.ifBlank { "soi general" }} (${it.source.ifBlank { "sursă nesc." }})" }
                                    ?: "Selectează un lot de semințe...",
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                        DropdownMenu(expanded = seedLotMenu, onDismissRequest = { seedLotMenu = false }) {
                            if (seeds.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Nu există loturi de semințe înregistrate.") },
                                    onClick = { seedLotMenu = false }
                                )
                            } else {
                                seeds.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text("${s.crop} · ${s.variety.ifBlank { "soi general" }} (${s.source.ifBlank { "sursă nesc." }})") },
                                        onClick = {
                                            selectedSeedLot = s
                                            seedLotMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { showAddSeedQuick = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, null)
                        Spacer(Modifier.width(6.dp))
                        Text("＋ Adaugă lot de semințe nou")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = selectedSeedLot != null,
                    onClick = {
                        selectedSeedLot?.let { s ->
                            onSow(s.crop, s.variety)
                        }
                    }
                ) { Text("Însămânțează") }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("Anulează") }
            }
        )
    }
}

@Composable
private fun AlveolaActionDialog(
    cellIndex: Int,
    plant: GardenPlant,
    catalog: List<PlantCatalogItem>,
    seeds: List<SeedLot>,
    onAddSeedLot: (crop: String, variety: String, source: String, qty: String) -> Unit,
    onDismiss: () -> Unit,
    onUpdateStatus: (String) -> Unit,
    onReplace: (newCrop: String, newVariety: String) -> Unit,
    onClear: () -> Unit
) {
    var showReplaceDialog by remember { mutableStateOf(false) }

    if (showReplaceDialog) {
        SowAlveolaDialog(
            cellIndex = cellIndex,
            catalog = catalog,
            seeds = seeds,
            onAddSeedLot = onAddSeedLot,
            onDismiss = { showReplaceDialog = false },
            onSow = { crop, variety ->
                onReplace(crop, variety)
                showReplaceDialog = false
            }
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Alveola #$cellIndex · ${plant.name} ${plant.variety}") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Stadiu curent: ${plant.status}")
                    Text("Puteți schimba stadiul, înlocui semințele neieșite sau goli alveola:")

                    Button(
                        onClick = { onUpdateStatus("Răsărită") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                    ) { Text("Marchează ca Răsărit 🌱") }

                    Button(
                        onClick = { onUpdateStatus("Eșuată") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828))
                    ) { Text("Marchează ca Neieșit / Eșuat ❌") }

                    OutlinedButton(
                        onClick = { showReplaceDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Înlocuiește / Reînsămânțează 🔄") }

                    OutlinedButton(
                        onClick = onClear,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) { Text("Golește alveola 🗑️") }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = onDismiss) { Text("Închidere") } }
        )
    }
}

@Composable
private fun RasadnitaTrayView(
    area: GardenArea,
    areaPlants: List<GardenPlant>,
    catalog: List<PlantCatalogItem>,
    seeds: List<SeedLot>,
    onAddSeedLot: (crop: String, variety: String, source: String, qty: String) -> Unit,
    onSowCell: (cellIndex: Int, crop: String, variety: String) -> Unit,
    onUpdateStatus: (plant: GardenPlant, status: String) -> Unit,
    onReplaceCell: (plant: GardenPlant, newCrop: String, newVariety: String) -> Unit,
    onClearCell: (plant: GardenPlant) -> Unit
) {
    var selectedTraySize by remember { mutableIntStateOf(24) }
    var selectedCellIndex by remember { mutableStateOf<Int?>(null) }
    var showCellActionDialog by remember { mutableStateOf(false) }
    var showSowDialog by remember { mutableStateOf<Int?>(null) }

    val cols = when (selectedTraySize) {
        24 -> 4
        48 -> 6
        72 -> 6
        104 -> 8
        128 -> 8
        else -> 6
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFE2F7EE)),
        border = BorderStroke(1.dp, Color(0xFF7DB7EA)),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "🏡 Reprezentare Grafică Tăviță Alveolară / Ghivece",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFF0F5132)
            )
            Text(
                "Semănați semințe în orice alveolă doriți, în orice ordine (fără distanțe pe teren). Dacă vreo alveolă nu iese (eșuează), o puteți înlocui sau reînsămânța.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF145C38)
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(24, 48, 72, 104, 128).forEach { size ->
                    FilterChip(
                        selected = selectedTraySize == size,
                        onClick = { selectedTraySize = size },
                        label = { Text("$size alveole", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            val totalCells = selectedTraySize
            val rowsCount = (totalCells + cols - 1) / cols

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (r in 0 until rowsCount) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (c in 0 until cols) {
                            val cellIdx = r * cols + c + 1
                            if (cellIdx <= totalCells) {
                                val cellPlant = areaPlants.firstOrNull { it.plannedCount == cellIdx }

                                val cellColor = when (cellPlant?.status) {
                                    "Răsărită" -> Color(0xFFC8E6C9)
                                    "Eșuată" -> Color(0xFFFFCDD2)
                                    "Semănată" -> Color(0xFFFFF9C4)
                                    else -> Color(0xFFF1F8E9)
                                }

                                Card(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(56.dp)
                                        .clickable {
                                            if (cellPlant == null) {
                                                showSowDialog = cellIdx
                                            } else {
                                                selectedCellIndex = cellIdx
                                                showCellActionDialog = true
                                            }
                                        },
                                    colors = CardDefaults.cardColors(containerColor = cellColor),
                                    border = BorderStroke(1.dp, Color(0xFFA5D6A7))
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(2.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            "#$cellIdx",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.Gray
                                        )
                                        if (cellPlant != null) {
                                            Text(
                                                cellPlant.name,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                            val tag = when (cellPlant.status) {
                                                "Răsărită" -> "🌱 Răsărit"
                                                "Eșuată" -> "❌ Neieșit"
                                                else -> "🟡 Semănat"
                                            }
                                            Text(tag, style = MaterialTheme.typography.labelSmall, fontSize = 9.sp)
                                        } else {
                                            Text("＋ Gol", style = MaterialTheme.typography.labelSmall, color = Color.DarkGray)
                                        }
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }

    showSowDialog?.let { cellIdx ->
        SowAlveolaDialog(
            cellIndex = cellIdx,
            catalog = catalog,
            seeds = seeds,
            onAddSeedLot = onAddSeedLot,
            onDismiss = { showSowDialog = null },
            onSow = { crop, variety ->
                onSowCell(cellIdx, crop, variety)
                showSowDialog = null
            }
        )
    }

    if (showCellActionDialog && selectedCellIndex != null) {
        val plant = areaPlants.firstOrNull { it.plannedCount == selectedCellIndex }
        if (plant != null) {
            AlveolaActionDialog(
                cellIndex = selectedCellIndex!!,
                plant = plant,
                catalog = catalog,
                seeds = seeds,
                onAddSeedLot = onAddSeedLot,
                onDismiss = {
                    showCellActionDialog = false
                    selectedCellIndex = null
                },
                onUpdateStatus = { status ->
                    onUpdateStatus(plant, status)
                    showCellActionDialog = false
                    selectedCellIndex = null
                },
                onReplace = { newCrop, newVariety ->
                    onReplaceCell(plant, newCrop, newVariety)
                    showCellActionDialog = false
                    selectedCellIndex = null
                },
                onClear = {
                    onClearCell(plant)
                    showCellActionDialog = false
                    selectedCellIndex = null
                }
            )
        }
    }
}

data class CompanionSuggestionItem(
    val name: String,
    val quantity: Int,
    val placement: String
)

data class PlantingInstructionRow(
    val rowNumber: Int,
    val species: String,
    val role: String,
    val count: Int,
    val plantSpacingCm: Double,
    val rowSpacingCm: Double,
    val positionDesc: String,
    val edgeMarginCm: Double
)

@Composable
private fun SmartCompanionPlannerDialog(
    area: GardenArea,
    areaPlants: List<GardenPlant>,
    catalog: List<PlantCatalogItem>,
    onDismiss: () -> Unit,
    onApplyCompanion: (CompanionSuggestionItem) -> Unit
) {
    val suggestions = getCompanionSuggestionsForPlants(areaPlants)
    val areaSqM = area.areaSquareMeters.coerceAtLeast(1.0)
    val lengthM = area.lengthMeters ?: kotlin.math.sqrt(areaSqM)
    val widthM = area.widthMeters ?: kotlin.math.sqrt(areaSqM)
    val perimeterM = 2.0 * (lengthM + widthM)

    val initialList = suggestions.map { compName ->
        val isBorderFlower = compName.contains("Crăițe") || compName.contains("Gălbenele") || compName.contains("Condurași") || compName.contains("Mușețel")
        val qty = if (isBorderFlower) {
            (perimeterM * 2.0).toInt().coerceIn(4, 30)
        } else {
            (areaSqM * 4.0).toInt().coerceIn(3, 20)
        }
        val placement = if (isBorderFlower) "La marginea parcelei (barieră naturală împotriva dăunătorilor și atragere polenizatori)" else "Printre culturile principale (stimulează creșterea, aroma și alungă dăunătorii)"
        CompanionSuggestionItem(name = compName, quantity = qty, placement = placement)
    }

    val recommendedList = remember { mutableStateListOf<CompanionSuggestionItem>().apply { addAll(initialList) } }

    val dominantPlants = areaPlants.filter { it.role != "Companion" }
    val dominantTotalCount = dominantPlants.sumOf { if (it.plannedCount > 0) it.plannedCount else 1 }
    val companionTotalCount = recommendedList.sumOf { it.quantity }
    val grandTotal = dominantTotalCount + companionTotalCount

    val instructionRows = mutableListOf<PlantingInstructionRow>()
    var currentRow = 1

    val borderCompanions = recommendedList.filter { comp ->
        comp.placement.contains("margine", ignoreCase = true) ||
        comp.name.contains("Crăițe", ignoreCase = true) ||
        comp.name.contains("Gălbenele", ignoreCase = true) ||
        comp.name.contains("Condurași", ignoreCase = true) ||
        comp.name.contains("Mușețel", ignoreCase = true)
    }

    val intercalatedCompanions = recommendedList.filter { comp ->
        !borderCompanions.contains(comp)
    }

    borderCompanions.forEach { comp ->
        instructionRows.add(
            PlantingInstructionRow(
                rowNumber = currentRow++,
                species = comp.name,
                role = "Companion",
                count = comp.quantity,
                plantSpacingCm = 25.0,
                rowSpacingCm = 40.0,
                positionDesc = "Barieră perimetrală / primul rând la marginea interioară a parcelei (marjă 7 cm)",
                edgeMarginCm = 7.0
            )
        )
    }

    dominantPlants.forEach { plant ->
        val catItem = catalog.firstOrNull { it.name == plant.name && it.variety == plant.variety }
            ?: catalog.firstOrNull { it.name == plant.name }
        val pSpacing = plant.plantSpacingCm.takeIf { it > 0 } ?: catItem?.plantSpacingCm?.takeIf { it > 0 } ?: 40.0
        val rSpacing = catItem?.rowSpacingCm?.takeIf { it > 0 } ?: 60.0
        val edgeM = catItem?.edgeMarginCm?.takeIf { it > 0 } ?: 20.0
        val qty = if (plant.plannedCount > 0) plant.plannedCount else 5

        instructionRows.add(
            PlantingInstructionRow(
                rowNumber = currentRow++,
                species = "${plant.name}${plant.variety.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""}",
                role = "Dominantă",
                count = qty,
                plantSpacingCm = pSpacing,
                rowSpacingCm = rSpacing,
                positionDesc = "Rând principal în interiorul parcelei",
                edgeMarginCm = edgeM
            )
        )
    }

    intercalatedCompanions.forEach { comp ->
        instructionRows.add(
            PlantingInstructionRow(
                rowNumber = currentRow++,
                species = comp.name,
                role = "Companion",
                count = comp.quantity,
                plantSpacingCm = 25.0,
                rowSpacingCm = 50.0,
                positionDesc = "Intercalat între rândurile dominante",
                edgeMarginCm = 15.0
            )
        )
    }

    val minRequiredWidthM = (borderCompanions.size * 0.4) + (dominantPlants.size * 0.5)
    val hasSpatialWarning = widthM > 0 && widthM < minRequiredWidthM

    var activeTab by remember { mutableStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("🤖 Planificator & Instrucțiuni · ${area.name}") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().height(450.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OutlinedButton(
                        onClick = { activeTab = 0 },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (activeTab == 0) Color(0xFF1677E8) else Color.Transparent,
                            contentColor = if (activeTab == 0) Color.White else Color(0xFF1677E8)
                        )
                    ) { Text("1. Selectare Companioni") }

                    OutlinedButton(
                        onClick = { activeTab = 1 },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (activeTab == 1) Color(0xFF1677E8) else Color.Transparent,
                            contentColor = if (activeTab == 1) Color.White else Color(0xFF1677E8)
                        )
                    ) { Text("2. Tabel & Instrucțiuni") }
                }

                HorizontalDivider()

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (activeTab == 0) {
                        Column(
                            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Elimină companionii pe care nu îi ai în stoc (❌). Apoi apasă Aplică:", style = MaterialTheme.typography.bodySmall)
                            if (recommendedList.isEmpty()) {
                                Text("Niciun companion selectat.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            } else {
                                recommendedList.forEach { item ->
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFFE2F7EE)),
                                        border = BorderStroke(1.dp, Color(0xFFA5D6A7)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text("🌿 ${item.name} · Necesar: ${item.quantity} fire", fontWeight = FontWeight.Bold, color = Color(0xFF0F5132))
                                                Text("Amplasare: ${item.placement}", style = MaterialTheme.typography.bodySmall)
                                            }
                                            IconButton(onClick = { recommendedList.remove(item) }) {
                                                Icon(Icons.Default.Close, contentDescription = "Elimină", tint = Color(0xFFC62828))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (hasSpatialWarning) {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE)),
                                    border = BorderStroke(1.dp, Color(0xFFE57373))
                                ) {
                                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("⚠️ Incompatibilitate Spațială / Spațiu Restrâns", fontWeight = FontWeight.Bold, color = Color(0xFFC62828))
                                        Text("Lățimea zonei (${fmt(widthM)}m) este restrânsă pentru a separa complet rândul perimetral de rândurile dominante. \n\n**Alternativă propusă:** Se recomandă intercalarea companionilor direct pe rândul dominant.", style = MaterialTheme.typography.bodySmall, color = Color(0xFFB71C1C))
                                    }
                                }
                            }

                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFE7F3FF)),
                                border = BorderStroke(1.dp, Color(0xFF7DB7EA))
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("📊 Sumar Cantități", fontWeight = FontWeight.Bold)
                                    Text("• Plante dominante: $dominantTotalCount fire", style = MaterialTheme.typography.bodySmall)
                                    Text("• Plante companion: $companionTotalCount fire", style = MaterialTheme.typography.bodySmall)
                                    Text("• Total general plante în schemă: $grandTotal fire", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Color(0xFF1677E8))
                                    Text("• Suprafață zonă: ${fmt(areaSqM)} m² (${fmt(lengthM)}m × ${fmt(widthM)}m)", style = MaterialTheme.typography.bodySmall)
                                }
                            }

                            Text("📋 Tabel Instrucțiuni de Plantare pe Rânduri", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)

                            instructionRows.forEach { row ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = if (row.role == "Dominantă") Color(0xFFF0F7FF) else Color(0xFFE2F7EE)),
                                    border = BorderStroke(1.dp, Color.LightGray),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Rândul #${row.rowNumber} · ${row.species}", fontWeight = FontWeight.Bold)
                                            Surface(
                                                color = if (row.role == "Dominantă") Color(0xFF1677E8) else Color(0xFF0F5132),
                                                shape = MaterialTheme.shapes.small
                                            ) {
                                                Text(row.role, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                        Text("• Număr exemplare: ${row.count} fire", style = MaterialTheme.typography.bodySmall)
                                        Text("• Distanța între plante: ${fmt(row.plantSpacingCm)} cm", style = MaterialTheme.typography.bodySmall)
                                        Text("• Distanța între rânduri: ${fmt(row.rowSpacingCm)} cm", style = MaterialTheme.typography.bodySmall)
                                        Text("• Poziție / Plasare: ${row.positionDesc} (Margine: ${fmt(row.edgeMarginCm)} cm)", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                            Text("🛠️ Pași de Execuție în Teren", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            Text("1. **Pregătirea terenului:** Curăță solul de buruieni, nivelează suprafața și asigură umiditatea optimă.\n2. **Marcarea rândurilor:** Folosește țăruși și sfoară pentru a delimita rândurile conform distanțelor dintre ele și față de marginile zonei (${fmt(lengthM)}m × ${fmt(widthM)}m).\n3. **Plantarea culturilor principale:** Așază plantele dominante pe rândurile notate, respectând distanțele între plante pe rând.\n4. **Amplasarea companionilor:** Inserează plantele companion conform indicațiilor (pe rândul perimetral pentru flori barieră sau intercalat între rânduri).\n5. **Udare și mulcire:** Udă din abundență la rădăcină și aplică mulci pentru menținerea umidității.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (recommendedList.isNotEmpty()) {
                TextButton(
                    onClick = {
                        recommendedList.forEach { item ->
                            onApplyCompanion(item)
                        }
                        onDismiss()
                    }
                ) { Text("Aplică companionii selectați ✨") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Închidere") }
        }
    )
}

@Composable
private fun MapScreen(
    modifier: Modifier,
    areas: List<GardenArea>,
    plants: List<GardenPlant>,
    plantPositions: List<PlantPosition>,
    areaRows: List<AreaRow>,
    areaRowAssignments: List<AreaRowAssignment>,
    catalog: List<PlantCatalogItem>,
    categories: List<PlantCategory>,
    companionRules: List<CompanionRule>,
    seeds: List<SeedLot> = emptyList(),
    onAddSownPlant: (GardenPlant) -> Unit = {},
    onAddSeedLot: (crop: String, variety: String, source: String, qty: String) -> Unit = { _, _, _, _ -> },
    onApplyCompanionSuggestion: (GardenArea, CompanionSuggestionItem) -> Unit = { _, _ -> },
    onAddArea: (String, Double, String, String, Double?, Double?) -> Unit,
    onUpdateArea: (GardenArea) -> Unit,
    onAddPlant: (GardenPlant, List<PlantCoordinate>, (String?) -> Unit) -> Unit,
    onAddOrchardTree: (GardenArea, GardenPlant, Long, Int) -> Unit,
    onDeleteArea: (GardenArea) -> Unit,
    onDeletePlant: (GardenPlant) -> Unit,
    onUpdatePlant: (GardenPlant) -> Unit,
    onReleasePosition: (Long) -> Unit,
    onReleaseRow: (Long, Int) -> Unit,
    onReleaseAllPositions: (Long) -> Unit,
    onSaveAreaLayout: (GardenArea, List<AreaRow>, List<AreaRowPlacement>) -> Unit,
    onAddCatalogItem: (PlantCatalogItem) -> Unit,
    onUpdateCatalogItem: (PlantCatalogItem) -> Unit,
    onDeleteCatalogItem: (PlantCatalogItem) -> Unit,
    onCatalogPlant: (GardenPlant, PlantCatalogItem) -> Unit,
    onAddCategory: (String) -> Unit,
    onRenameCategory: (PlantCategory, String) -> Unit,
    onDeleteCategory: (PlantCategory) -> Unit,
    seedlingBatches: List<SeedlingBatch> = emptyList()
) {
    var addArea by remember { mutableStateOf(false) }
    var addingPlantFor by remember { mutableStateOf<GardenArea?>(null) }
    var editingArea by remember { mutableStateOf<GardenArea?>(null) }
    var deletingArea by remember { mutableStateOf<GardenArea?>(null) }
    var deletingPlant by remember { mutableStateOf<GardenPlant?>(null) }
    var editingPlant by remember { mutableStateOf<GardenPlant?>(null) }
    var editingPlantStatus by remember { mutableStateOf("Planificată") }
    var managingPlantSpace by remember { mutableStateOf<GardenPlant?>(null) }
    var selectedAreaForCompanion by remember { mutableStateOf<GardenArea?>(null) }
    var editingAreaRows by remember { mutableStateOf<GardenArea?>(null) }
    var manageCatalog by remember { mutableStateOf(false) }
    var navigateToLast by remember { mutableStateOf(false) }

    val pagerState = rememberPagerState(pageCount = { areas.size })

    LaunchedEffect(areas.size) {
        if (navigateToLast && areas.isNotEmpty()) {
            pagerState.animateScrollToPage(areas.lastIndex)
            navigateToLast = false
        }
    }

    Page(modifier) {
        Heading("Harta grădinii")
        Text("Glisează orizontal pentru a schimba zona. Poți adăuga, edita sau elimina zone.")

        Button(onClick = { addArea = true }) {
            Icon(Icons.Default.Add, null)
            Text("Adaugă zonă")
        }

        OutlinedButton(onClick = { manageCatalog = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.MenuBook, null)
            Text("Administrează catalogul (${catalog.size})")
        }

        if (areas.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE7F3FF)),
                border = BorderStroke(1.dp, Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Text("Nu există încă zone. Adaugă prima zonă a grădinii.", Modifier.padding(16.dp))
            }
        } else {
            Text(
                "Zona ${pagerState.currentPage + 1} din ${areas.size}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().height(520.dp),
                pageSpacing = 12.dp
            ) { page ->
                val area = areas[page]
                val areaPlants = plants.filter { it.areaId == area.id }

                Card(
                    modifier = Modifier.fillMaxSize(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE7F3FF)),
                    border = BorderStroke(1.dp, Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 5.dp)
                ) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Zona ${page + 1}", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary)
                        Text(area.name, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (area.areaSquareMeters > 0) "${fmt(area.areaSquareMeters)} m² · ${area.type}"
                            else area.type,
                            style = MaterialTheme.typography.labelLarge
                        )
                        if (area.notes.isNotBlank()) Text(area.notes)
                        HorizontalDivider()
                        if (area.type.equals("Răsadniță", ignoreCase = true) || area.type.equals("Răsaduri", ignoreCase = true) || area.name.contains("Răsadniță", ignoreCase = true)) {
                            RasadnitaTrayView(
                                area = area,
                                areaPlants = areaPlants,
                                catalog = catalog,
                                seeds = seeds,
                                onAddSeedLot = { c, v, src, q -> onAddSeedLot(c, v, src, q) },
                                onSowCell = { cellIdx, crop, variety ->
                                    onAddSownPlant(
                                        GardenPlant(
                                            areaId = area.id,
                                            name = crop,
                                            variety = variety,
                                            status = "Semănată",
                                            plannedCount = cellIdx,
                                            plantedCount = 1,
                                            sowingDate = today()
                                        )
                                    )
                                },
                                onUpdateStatus = { plant, status ->
                                    onUpdatePlant(plant.copy(status = status))
                                },
                                onReplaceCell = { plant, newCrop, newVariety ->
                                    onUpdatePlant(plant.copy(name = newCrop, variety = newVariety, status = "Semănată", sowingDate = today()))
                                },
                                onClearCell = { plant ->
                                    onDeletePlant(plant)
                                }
                            )
                        } else {
                            Text("Planul geometric al zonei", fontWeight = FontWeight.SemiBold)
                            AreaGeometryPreview(area, areaPlants, plantPositions, areaRows, areaRowAssignments, catalog)

                            val slotScheme = remember(area.id, areaPlants, plantPositions, areaRows) {
                                generateSlotPlantingScheme(area, areaPlants, plantPositions, areaRows)
                            }

                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFF0F7FF)),
                                border = BorderStroke(1.dp, Color(0xFF7DB7EA)),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("📐 Schematizare Detaliată Slot-cu-Slot (R1L1, R1L2...)", fontWeight = FontWeight.Bold, color = Color(0xFF1677E8))
                                    Text("Ghid detaliat de plantare cu distanțe exacte pe rând și loc:", style = MaterialTheme.typography.bodySmall)
                                    Spacer(Modifier.height(2.dp))
                                    slotScheme.forEach { slotText ->
                                        Text("• $slotText", style = MaterialTheme.typography.bodySmall, color = Color(0xFF0F5132), fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }

                        val companionSuggestions = getCompanionSuggestionsForPlants(areaPlants)
                        if (companionSuggestions.isNotEmpty()) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFE2F7EE)),
                                border = BorderStroke(1.dp, Color.White),
                                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        "🌱 Sugestii de plante companion & vecini buni:",
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color(0xFF0F5132)
                                    )
                                    Text(
                                        "Alături de culturile existente se potrivesc excelent: ${companionSuggestions.joinToString(", ")}. Acestea îmbunătățesc solul, atrag polenizatorii sau protejează împotriva dăunătorilor.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF145C38)
                                    )
                                }
                            }
                        }



                        if (area.type.equals("Pomi fructiferi", ignoreCase = true)) {
                            OutlinedButton(
                                onClick = { editingAreaRows = area },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.GridView, null)
                                Text("Organizează livada")
                            }
                        } else if (area.type.equals("Vie", ignoreCase = true) || area.type.equals("Viță-de-vie", ignoreCase = true)) {
                            OutlinedButton(
                                onClick = { editingAreaRows = area },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.GridView, null)
                                Text("Organizează via")
                            }
                        }

                        val isNursery = area.type.equals("Răsadniță", ignoreCase = true) ||
                            area.type.equals("Răsaduri", ignoreCase = true) ||
                            area.name.contains("Răsadniță", ignoreCase = true)

                        if (!isNursery) {
                            OutlinedButton(
                                onClick = { addingPlantFor = area },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Add, null)
                                Text("Adaugă plantă")
                            }
                        }
                        OutlinedButton(
                            onClick = { editingArea = area },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Edit, null)
                            Text("Editează zona")
                        }
                        OutlinedButton(
                            onClick = { deletingArea = area },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Icon(Icons.Default.Delete, null)
                            Text("Șterge zona")
                        }

                        HorizontalDivider()
                        Text(if (isNursery) "Semințe înregistrate în alveole: ${areaPlants.size}" else "Plante înregistrate: ${areaPlants.size}", fontWeight = FontWeight.SemiBold)

                        if (areaPlants.isEmpty()) {
                            Text(if (isNursery) "Nu sunt încă semințe semănate în alveole. Apăsați pe o alveolă de mai sus pentru a semăna." else "Nu sunt încă plante înregistrate în această zonă.",
                                style = MaterialTheme.typography.bodySmall)
                        }

                       if (isNursery) {
                           val groupedNursery = areaPlants.groupBy { it.name to it.variety }
                           groupedNursery.forEach { (key, groupPlants) ->
                               val (cropName, varietyName) = key
                               val count = groupPlants.size
                               val statuses = groupPlants.groupBy { it.status }.map { "${it.key}: ${it.value.size}" }.joinToString(" · ")
                               val alveolaNumbers = groupPlants.sortedBy { it.plannedCount }.map { "#${it.plannedCount}" }.joinToString(", ")

                               Card(
                                   colors = CardDefaults.cardColors(containerColor = Color(0xFFE2F7EE)),
                                   border = BorderStroke(1.dp, Color(0xFFA5D6A7)),
                                   elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                   modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                               ) {
                                   Column(
                                       Modifier.fillMaxWidth().padding(10.dp),
                                       verticalArrangement = Arrangement.spacedBy(3.dp)
                                   ) {
                                       Text(
                                           "$cropName${varietyName.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""}",
                                           fontWeight = FontWeight.Bold,
                                           color = Color(0xFF0F5132)
                                       )
                                       Text("Număr total alveole ocupate: $count", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                       Text("Stadiu: $statuses", style = MaterialTheme.typography.bodySmall)
                                       Text("Alveole: $alveolaNumbers", style = MaterialTheme.typography.bodySmall, color = Color.DarkGray)
                                   }
                               }
                           }
                       } else {
                           val isOrchard = area.type.equals("Pomi fructiferi", ignoreCase = true)

                           areaPlants.forEach { plant ->
                               val positions = plantPositions.filter { it.plantId == plant.id }
                               val occupiedCount = positions.count { it.occupancy != "ELIBERAT" }

                               val orchardAssignment = if (isOrchard) {
                                   areaRowAssignments.firstOrNull { it.plantId == plant.id }
                               } else null
                               val orchardRow = orchardAssignment?.let { assignment ->
                                   areaRows.firstOrNull { it.id == assignment.rowId }
                               }

                               Column(
                                   Modifier.fillMaxWidth(),
                                   verticalArrangement = Arrangement.spacedBy(3.dp)
                               ) {
                                   Text(plant.name, fontWeight = FontWeight.SemiBold)

                                   if (plant.variety.isNotBlank() && plant.variety != "Companion") {
                                       Text("Soi: ${plant.variety}", style = MaterialTheme.typography.bodySmall)
                                   }

                                   if (plant.plantedCount > 0) {
                                       Text("Cantitate: ${plant.plantedCount} fire", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Color(0xFF0F5132))
                                   }
                                   if (plant.role == "Companion") {
                                       Text("Rol: Plantă companion / polenizator", style = MaterialTheme.typography.bodySmall, color = Color(0xFF4F8B35))
                                   }

                                   if (isOrchard) {
                                       Text("Material: ${plant.role}", style = MaterialTheme.typography.bodySmall)
                                       Text(
                                           orchardRow?.let { "Poziție: R${it.rowNumber}L${orchardAssignment!!.slotIndex + 1}" }
                                               ?: "Poziție: nealocată",
                                           style = MaterialTheme.typography.bodySmall
                                       )
                                       val visibleStatus = when (plant.status) {
                                           "Existentă", "Înființată" -> "Plantată"
                                           else -> plant.status
                                       }
                                       Text("Stadiu: $visibleStatus", style = MaterialTheme.typography.bodySmall)

                                       val treeDate = if (plant.role == "Sâmbure") plant.sowingDate else plant.plantingDate
                                       if (treeDate.isNotBlank()) {
                                           Text(
                                               (if (plant.role == "Sâmbure") "Data semănării: " else "Data plantării: ") +
                                                   toDisplayDate(treeDate),
                                               style = MaterialTheme.typography.bodySmall
                                           )
                                       }
                                   } else if (plant.role != "Companion") {
                                       Text(
                                           "Poziții ocupate: $occupiedCount · eliberate: ${positions.size - occupiedCount}",
                                           style = MaterialTheme.typography.bodySmall
                                       )
                                       TextButton(onClick = { managingPlantSpace = plant }) {
                                           Text("Gestionează spațiul")
                                       }
                                   }

                                   TextButton(
                                       onClick = {
                                           editingPlant = plant
                                           editingPlantStatus = when (plant.status) {
                                               "Existentă", "Înființată" -> "Plantată"
                                               else -> plant.status
                                           }
                                       }
                                   ) {
                                       Text("Editează cultura")
                                   }

                                   TextButton(
                                       onClick = { deletingPlant = plant },
                                       colors = ButtonDefaults.textButtonColors(
                                           contentColor = MaterialTheme.colorScheme.error
                                       )
                                   ) {
                                       Text("Șterge cultura")
                                   }
                                   HorizontalDivider()
                               }
                           }
                       }
                    }
                }
            }

            Text("Glisează spre stânga sau spre dreapta pentru a naviga între zone.",
                style = MaterialTheme.typography.bodySmall)
        }
    }

    if (addArea) {
        ZoneEditorDialog(
            title = "Zonă nouă",
            categories = categories,
            onCancel = { addArea = false }
        ) { name, type, length, width, notes ->
            val area = if (length != null && width != null) length * width else 0.0
            onAddArea(name, area, type, notes, length, width)
            navigateToLast = true
            addArea = false
        }
    }

    editingArea?.let { area ->
        ZoneEditorDialog(
            title = "Editează zona",
            categories = categories,
            initialName = area.name,
            initialType = area.type,
            initialLength = area.lengthMeters?.let { fmt(it) } ?: "",
            initialWidth = area.widthMeters?.let { fmt(it) } ?: "",
            initialNotes = area.notes,
            onCancel = { editingArea = null }
        ) { name, type, length, width, notes ->
            val calculatedArea = if (length != null && width != null)
                length * width
            else area.areaSquareMeters

            onUpdateArea(area.copy(
                name = name,
                type = type,
                lengthMeters = length,
                widthMeters = width,
                areaSquareMeters = calculatedArea,
                notes = notes
            ))
            editingArea = null
        }
    }

    addingPlantFor?.let { area ->
       if (area.type.equals("Răsadniță", ignoreCase = true) ||
           area.type.equals("Răsaduri", ignoreCase = true) ||
           area.name.contains("Răsadniță", ignoreCase = true)
       ) {
           val areaPlantsForNursery = plants.filter { it.areaId == area.id }
           val occupiedCells = areaPlantsForNursery.map { it.plannedCount }.toSet()
           val firstEmptyCell = (1..128).firstOrNull { it !in occupiedCells } ?: 1

           SowAlveolaDialog(
               cellIndex = firstEmptyCell,
               catalog = catalog,
               seeds = seeds,
               onAddSeedLot = { c, v, src, q -> onAddSeedLot(c, v, src, q) },
               onDismiss = { addingPlantFor = null },
               onSow = { crop, variety ->
                   onAddSownPlant(
                       GardenPlant(
                           areaId = area.id,
                           name = crop,
                           variety = variety,
                           status = "Semănată",
                           plannedCount = firstEmptyCell,
                           plantedCount = 1,
                           sowingDate = today()
                       )
                   )
                   addingPlantFor = null
               }
           )
       } else if (area.type.equals("Pomi fructiferi", ignoreCase = true)) {
           OrchardTreeDialog(
               area = area,
               rows = areaRows.filter { it.areaId == area.id },
               assignments = areaRowAssignments,
               catalog = catalog,
               onCancel = { addingPlantFor = null },
               onSave = { plant, rowId, slotIndex ->
                   onAddOrchardTree(area, plant, rowId, slotIndex)
                   addingPlantFor = null
               }
           )
       } else {
           AddGardenPlantDialog(
               area = area,
               catalog = catalog,
               existingPlants = plants.filter { it.areaId == area.id },
               existingPositions = plantPositions.filter { position ->
                   plants.any { it.id == position.plantId && it.areaId == area.id }
               },
               onCancel = { addingPlantFor = null },
               onSave = { plant, coordinates, onResult ->
                   onAddPlant(plant, coordinates, onResult)
               }
           )
       }
   }

    selectedAreaForCompanion?.let { area ->
        val areaPlants = plants.filter { it.areaId == area.id }
        SmartCompanionPlannerDialog(
            area = area,
            areaPlants = areaPlants,
            catalog = catalog,
            onDismiss = { selectedAreaForCompanion = null },
            onApplyCompanion = { item ->
                onApplyCompanionSuggestion(area, item)
            }
        )
    }

   if (manageCatalog) {
        CatalogManagerDialog(
            catalog = catalog,
            plants = plants,
            areas = areas,
            categories = categories,
            seedlingBatches = seedlingBatches,
            onDismiss = { manageCatalog = false },
            onAdd = onAddCatalogItem,
            onUpdate = onUpdateCatalogItem,
            onDelete = onDeleteCatalogItem,
            onCatalogPlant = onCatalogPlant,
            onAddCategory = onAddCategory,
            onRenameCategory = onRenameCategory,
            onDeleteCategory = onDeleteCategory
        )
    }

    managingPlantSpace?.let { plant ->
        PlantSpaceManagerDialog(
            plant = plant,
            positions = plantPositions.filter { it.plantId == plant.id },
            onReleasePosition = onReleasePosition,
            onReleaseRow = onReleaseRow,
            onReleaseAll = onReleaseAllPositions,
            onDismiss = { managingPlantSpace = null }
        )
    }

    editingAreaRows?.let { area ->
        AreaRowLayoutDialog(
            area = area,
            rows = areaRows.filter { it.areaId == area.id },
            assignments = areaRowAssignments,
            plants = plants.filter { it.areaId == area.id },
            onDismiss = { editingAreaRows = null },
            onSave = { rows, placements ->
                onSaveAreaLayout(area, rows, placements)
                editingAreaRows = null
            }
        )
    }

    editingPlant?.let { plant ->
        val isOrchardPlant = areas.any {
            it.id == plant.areaId && it.type.equals("Pomi fructiferi", ignoreCase = true)
        }
        val allowedStatuses = when {
            isOrchardPlant && plant.role == "Sâmbure" -> listOf("Planificată", "Semănată")
            isOrchardPlant && plant.role == "Puiet" -> listOf("Planificată", "Plantată")
            else -> listOf("Planificată", "Semănată", "Plantată")
        }
        val editLabels = when {
            isOrchardPlant && plant.role == "Sâmbure" ->
                listOf("Data semănării (ZZ-LL-AAAA)")
            isOrchardPlant && plant.role == "Puiet" ->
                listOf("Data plantării (ZZ-LL-AAAA)")
            else -> listOf(
                "Data semănatului (ZZ-LL-AAAA)",
                "Data plantării (ZZ-LL-AAAA)"
            )
        }
        val editInitial = when {
            isOrchardPlant && plant.role == "Sâmbure" -> listOf(plant.sowingDate)
            isOrchardPlant && plant.role == "Puiet" -> listOf(plant.plantingDate)
            else -> listOf(plant.sowingDate, plant.plantingDate)
        }

        EditDialog(
            title = "Editează cultura",
            labels = editLabels,
            initial = editInitial,
            dates = if (isOrchardPlant) setOf(0) else setOf(0, 1),
            blockOrthodoxFeasts = true,
            onCancel = { editingPlant = null },
            extra = {
                var expanded by remember(plant.id) { mutableStateOf(false) }
                Text("Stadiul culturii", fontWeight = FontWeight.SemiBold)
                Box {
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(editingPlantStatus)
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        allowedStatuses.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    editingPlantStatus = option
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            }
        ) { values ->
            if (isOrchardPlant) {
                val updatedDate = when (plant.role) {
                    "Sâmbure" -> plant.copy(sowingDate = values[0])
                    "Puiet" -> plant.copy(plantingDate = values[0])
                    else -> plant
                }
                onUpdatePlant(
                    updatedDate.copy(
                        status = editingPlantStatus,
                        plantedCount = if (editingPlantStatus == "Planificată") 0 else 1
                    )
                )
            } else {
                onUpdatePlant(
                    plant.copy(
                        sowingDate = values[0],
                        plantingDate = values[1],
                        status = editingPlantStatus
                    )
                )
            }
            editingPlant = null
        }
    }

    deletingPlant?.let { plant ->
        val positionCount = plantPositions.count { it.plantId == plant.id }
        val varietyText = if (plant.variety.isNotBlank()) " (${plant.variety})" else ""
        AlertDialog(
            onDismissRequest = { deletingPlant = null },
            title = { Text("Ștergi cultura?") },
            text = {
                Text(
                    "Cultura „${plant.name}$varietyText” și toate cele $positionCount poziții asociate vor fi șterse definitiv din zonă. " +
                        "Catalogul plantelor și celelalte culturi nu vor fi afectate. Acțiunea nu poate fi anulată."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { onDeletePlant(plant); deletingPlant = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Șterge cultura") }
            },
            dismissButton = {
                TextButton(onClick = { deletingPlant = null }) { Text("Anulează") }
            }
        )
    }

    deletingArea?.let { area ->
        val plantCount = plants.count { it.areaId == area.id }
        AlertDialog(
            onDismissRequest = { deletingArea = null },
            title = { Text("Ștergi zona?") },
            text = {
                Text(if (plantCount > 0)
                    "Zona „${area.name}” conține $plantCount plante. Ștergerea va elimina și plantele asociate. Acțiunea nu poate fi anulată."
                else "Vrei să ștergi zona „${area.name}”? Acțiunea nu poate fi anulată.")
            },
            confirmButton = {
                TextButton(
                    onClick = { onDeleteArea(area); deletingArea = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Șterge") }
            },
            dismissButton = {
                TextButton(onClick = { deletingArea = null }) { Text("Anulează") }
            }
        )
    }
}





@Composable
private fun PlantSpaceManagerDialog(
    plant: GardenPlant,
    positions: List<PlantPosition>,
    onReleasePosition: (Long) -> Unit,
    onReleaseRow: (Long, Int) -> Unit,
    onReleaseAll: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var confirmReleaseAll by remember(plant.id) { mutableStateOf(false) }
    val rows = positions.groupBy { it.rowIndex }.toSortedMap()
    val occupiedCount = positions.count { it.occupancy != "ELIBERAT" }
    val releasedCount = positions.size - occupiedCount

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Spațiul ocupat de ${plant.name}") },
        text = {
            Column(
                Modifier.fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Poziții ocupate: $occupiedCount")
                Text("Poziții eliberate: $releasedCount")

                if (positions.isEmpty()) {
                    Text("Cultura nu are încă poziții geometrice înregistrate.")
                }

                rows.forEach { (rowIndex, rowPositions) ->
                    val activeInRow = rowPositions.filter { it.occupancy != "ELIBERAT" }
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            "Rândul ${rowIndex + 1} · ${activeInRow.size} ocupate din ${rowPositions.size}",
                            fontWeight = FontWeight.SemiBold
                        )
                        activeInRow.forEach { position ->
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Planta ${position.plantIndex + 1} · (${fmt(position.xCm)}, ${fmt(position.yCm)}) cm",
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                TextButton(onClick = { onReleasePosition(position.id) }) {
                                    Text("Elimină")
                                }
                            }
                        }
                        rowPositions.filter { it.occupancy == "ELIBERAT" }.forEach { position ->
                            Text(
                                "Planta ${position.plantIndex + 1} · poziție eliberată",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (activeInRow.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { onReleaseRow(plant.id, rowIndex) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Eliberează întregul rând")
                            }
                        }
                    }
                    HorizontalDivider()
                }

                if (occupiedCount > 0) {
                    OutlinedButton(
                        onClick = { confirmReleaseAll = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Eliberează toate pozițiile culturii")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Închide") }
        }
    )

    if (confirmReleaseAll) {
        AlertDialog(
            onDismissRequest = { confirmReleaseAll = false },
            title = { Text("Eliberezi toată cultura?") },
            text = {
                Text("Toate cele $occupiedCount poziții ocupate vor deveni disponibile. Înregistrarea culturii și istoricul ei vor fi păstrate.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onReleaseAll(plant.id)
                        confirmReleaseAll = false
                        onDismiss()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) { Text("Eliberează") }
            },
            dismissButton = {
                TextButton(onClick = { confirmReleaseAll = false }) {
                    Text("Anulează")
                }
            }
        )
    }
}

@Composable
private fun AreaRowLayoutDialog(
    area: GardenArea,
    rows: List<AreaRow>,
    assignments: List<AreaRowAssignment>,
    plants: List<GardenPlant>,
    onDismiss: () -> Unit,
    onSave: (List<AreaRow>, List<AreaRowPlacement>) -> Unit
) {
    fun defaultDrafts(): List<AreaRowDraft> {
        val vineyard = area.name.contains("6 rânduri", ignoreCase = true)
        val orchard = area.type.equals("Pomi fructiferi", ignoreCase = true)

        return when {
            vineyard -> (1..6).map { number ->
                AreaRowDraft(
                    0, area.id, number.toString(), "0",
                    fmt((number - 1) * 1.25), "0",
                    "30", "1,25", "24"
                )
            }
            orchard -> {
               val length = area.lengthMeters?.takeIf { it > 2.0 } ?: return emptyList()
               val width = area.widthMeters?.takeIf { it > 2.0 } ?: return emptyList()
               val spacing = 4.0
               val edge = 1.0
               val slots = (((length - 2 * edge) / spacing).toInt() + 1).coerceAtLeast(1)
               val rowCount = (((width - 2 * edge) / spacing).toInt() + 1).coerceAtLeast(1)
               val startX = (length - (slots - 1) * spacing) / 2.0
               val startY = (width - (rowCount - 1) * spacing) / 2.0
               val rowLength = ((slots - 1) * spacing).coerceAtLeast(0.1)

               (1..rowCount).map { number ->
                   AreaRowDraft(
                       0, area.id, number.toString(), fmt(startX),
                       fmt(startY + (number - 1) * spacing), "0",
                       fmt(rowLength), "4", slots.toString()
                   )
               }
           }
           else -> emptyList()
        }
    }

    val drafts = remember(area.id, area.lengthMeters, area.widthMeters, rows) {
        mutableStateListOf<AreaRowDraft>().apply {
            if (rows.isEmpty()) {
                addAll(defaultDrafts())
            } else {
                addAll(rows.sortedBy { it.rowNumber }.map { row ->
                    AreaRowDraft(
                        row.id, row.areaId, row.rowNumber.toString(),
                        fmt(row.startXCm / 100.0),
                        fmt(row.startYCm / 100.0),
                        fmt(row.orientationDegrees),
                        fmt(row.lengthCm / 100.0),
                        fmt(row.plantSpacingCm / 100.0),
                        row.slotCount.toString()
                    )
                })
            }
        }
    }

    val rowNumberById = rows.associate { it.id to it.rowNumber }
    val areaAssignments = assignments.filter { it.rowId in rowNumberById.keys }
    val selectedPlacements = remember(area.id, rows, areaAssignments, plants) {
        mutableStateMapOf<Long, AreaRowPlacement>().apply {
            areaAssignments.forEach { assignment ->
                val rowNumber = rowNumberById[assignment.rowId]
                if (rowNumber != null && plants.any { it.id == assignment.plantId }) {
                    put(
                        assignment.plantId,
                        AreaRowPlacement(assignment.plantId, rowNumber, assignment.slotIndex)
                    )
                }
            }
        }
    }

    var expandedPlantId by remember(area.id) { mutableStateOf<Long?>(null) }
    var pendingRemoveDraft by remember { mutableStateOf<AreaRowDraft?>(null) }

    fun toEntity(draft: AreaRowDraft): AreaRow? {
        val rowNumber = draft.rowNumber.toIntOrNull() ?: return null
        val x = parseDecimal(draft.startXM) ?: return null
        val y = parseDecimal(draft.startYM) ?: return null
        val angle = parseDecimal(draft.orientationDegrees) ?: return null
        val length = parseDecimal(draft.lengthM) ?: return null
        val spacing = parseDecimal(draft.spacingM) ?: return null
        val count = draft.slotCount.toIntOrNull() ?: return null

        val occupiedLength = (count - 1) * spacing

        if (rowNumber <= 0 || x < 0 || y < 0 || length <= 0 ||
            spacing <= 0 || count <= 0 ||
            occupiedLength > length + 0.000001 ||
            angle !in 0.0..360.0
        ) return null

        return AreaRow(
            id = draft.id,
            areaId = area.id,
            rowNumber = rowNumber,
            startXCm = x * 100,
            startYCm = y * 100,
            orientationDegrees = angle,
            lengthCm = length * 100,
            plantSpacingCm = spacing * 100,
            slotCount = count
        )
    }

    val parsedRows = drafts.mapNotNull(::toEntity)
    val rowsValid = parsedRows.size == drafts.size &&
        parsedRows.map { it.rowNumber }.distinct().size == parsedRows.size

    val placements = selectedPlacements.values.toList()
    val placementsValid = placements.all { placement ->
        val row = parsedRows.firstOrNull { it.rowNumber == placement.rowNumber }
        row != null && placement.slotIndex in 0 until row.slotCount &&
            plants.any { it.id == placement.plantId }
    } && placements.map { it.plantId }.distinct().size == placements.size &&
        placements.map { it.rowNumber to it.slotIndex }.distinct().size == placements.size

    val canSave = drafts.isNotEmpty() && rowsValid && placementsValid

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (area.type.equals("Pomi fructiferi", true)) "Organizează livada" else "Organizează via")
        },
        text = {
            Column(
                Modifier.fillMaxWidth()
                    .heightIn(max = 620.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(area.name, fontWeight = FontWeight.SemiBold)
                Text(
                    "Coordonatele sunt exprimate în metri. Poți configura separat poziția, orientarea, lungimea și distanța fiecărui rând.",
                    style = MaterialTheme.typography.bodySmall
                )

                if (drafts.isEmpty()) {
                    Text("Nu există încă rânduri configurate. Adaugă primul rând.")
                }

                drafts.forEachIndexed { index, draft ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Rândul ${draft.rowNumber}",
                                    Modifier.weight(1f),
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(onClick = {
                                    pendingRemoveDraft = draft
                                }) {
                                    Text("Elimină rândul")
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = draft.startXM,
                                    onValueChange = { drafts[index] = draft.copy(startXM = it) },
                                    label = { Text("X (m)") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                )
                                OutlinedTextField(
                                    value = draft.startYM,
                                    onValueChange = { drafts[index] = draft.copy(startYM = it) },
                                    label = { Text("Y (m)") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = draft.lengthM,
                                    onValueChange = { value ->
                                       val length = parseDecimal(value)
                                       val spacing = parseDecimal(draft.spacingM)
                                       val slots = if (length != null && spacing != null &&
                                           length > 0 && spacing > 0
                                       ) {
                                           (length / spacing).toInt() + 1
                                       } else draft.slotCount.toIntOrNull() ?: 1
                                       drafts[index] = draft.copy(
                                           lengthM = value,
                                           slotCount = slots.coerceAtLeast(1).toString()
                                       )
                                   },
                                    label = { Text("Lungime (m)") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                )
                                OutlinedTextField(
                                    value = draft.orientationDegrees,
                                    onValueChange = { drafts[index] = draft.copy(orientationDegrees = it) },
                                    label = { Text("Unghi (°)") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = draft.spacingM,
                                    onValueChange = { value ->
                                       val length = parseDecimal(draft.lengthM)
                                       val spacing = parseDecimal(value)
                                       val slots = if (length != null && spacing != null &&
                                           length > 0 && spacing > 0
                                       ) {
                                           (length / spacing).toInt() + 1
                                       } else draft.slotCount.toIntOrNull() ?: 1
                                       drafts[index] = draft.copy(
                                           spacingM = value,
                                           slotCount = slots.coerceAtLeast(1).toString()
                                       )
                                   },
                                    label = { Text("Distanță plante (m)") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                )
                                OutlinedTextField(
                                    value = draft.slotCount,
                                    onValueChange = { drafts[index] = draft.copy(slotCount = it) },
                                    label = { Text("Locuri") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        val nextNumber = (drafts.mapNotNull { it.rowNumber.toIntOrNull() }.maxOrNull() ?: 0) + 1
                        val spacing = if (area.name.contains("6 rânduri", true)) "1,25" else "4"
                        val y = drafts.mapNotNull { parseDecimal(it.startYM) }.maxOrNull()
                            ?.plus(parseDecimal(spacing) ?: 4.0) ?: 0.0
                        val length = area.lengthMeters?.let(::fmt) ?: "10"
                        val spacingValue = parseDecimal(spacing) ?: 4.0
                        val slots = ((parseDecimal(length) ?: 10.0) / spacingValue)
                            .toInt().coerceAtLeast(1)

                        drafts.add(
                            AreaRowDraft(
                                0, area.id, nextNumber.toString(),
                                "0", fmt(y), "0", length, spacing, slots.toString()
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, null)
                    Text("Adaugă rând")
                }

                Text("Vedere de sus", fontWeight = FontWeight.SemiBold)
                if (rowsValid && parsedRows.isNotEmpty()) {
                    val maxX = maxOf(
                        area.lengthMeters ?: 0.0,
                        parsedRows.maxOf { row ->
                            row.startXCm / 100.0 +
                                kotlin.math.abs(kotlin.math.cos(row.orientationDegrees * Math.PI / 180.0)) *
                                row.lengthCm / 100.0
                        }
                    ).coerceAtLeast(1.0)
                    val maxY = maxOf(
                        area.widthMeters ?: 0.0,
                        parsedRows.maxOf {
                            it.startYCm / 100.0 +
                                kotlin.math.abs(kotlin.math.sin(it.orientationDegrees * Math.PI / 180.0)) *
                                (it.lengthCm / 100.0)
                        }
                    ).coerceAtLeast(1.0)

                    val rowColor = MaterialTheme.colorScheme.primary
                    val slotColor = MaterialTheme.colorScheme.secondary
                    val occupiedSlotColor = MaterialTheme.colorScheme.tertiary
                    val occupiedSlots = selectedPlacements.values
                        .map { it.rowNumber to it.slotIndex }
                        .toSet()

                    Canvas(
                        Modifier.fillMaxWidth().height(190.dp)
                    ) {
                        val margin = 14.dp.toPx()
                        val scale = min(
                            (size.width - margin * 2) / (maxX.toFloat() * 1.08f),
                            (size.height - margin * 2) / (maxY.toFloat() * 1.08f)
                        )
                        parsedRows.forEach { row ->
                            val angle = row.orientationDegrees * Math.PI / 180.0
                            val x1 = margin + row.startXCm.toFloat() / 100f * scale
                            val y1 = margin + row.startYCm.toFloat() / 100f * scale
                            val x2 = x1 + (kotlin.math.cos(angle) * row.lengthCm / 100.0 * scale).toFloat()
                            val y2 = y1 + (kotlin.math.sin(angle) * row.lengthCm / 100.0 * scale).toFloat()

                            drawLine(
                                rowColor,
                                Offset(x1, y1),
                                Offset(x2, y2),
                                strokeWidth = 2.dp.toPx()
                            )

                            repeat(row.slotCount) { slot ->
                                val distance = slot * row.plantSpacingCm / 100.0 * scale
                                val px = x1 + (kotlin.math.cos(angle) * distance).toFloat()
                                val py = y1 + (kotlin.math.sin(angle) * distance).toFloat()
                                val occupied = (row.rowNumber to slot) in occupiedSlots
                                drawCircle(
                                    color = if (occupied) occupiedSlotColor else slotColor,
                                    radius = (if (occupied) 5.dp else 3.dp).toPx(),
                                    center = Offset(px, py)
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        "Verifică valorile numerice și numerele distincte ale rândurilor.",
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Text(
                   "Punct mic: loc liber · Punct mare: pom existent",
                   style = MaterialTheme.typography.bodySmall
               )

               Text("Repartizarea plantelor", fontWeight = FontWeight.SemiBold)
                if (plants.isEmpty()) {
                    Text("Nu există încă plante înregistrate individual în această zonă.")
                }

                plants.forEach { plant ->
                    val selected = selectedPlacements[plant.id]
                    val selectedLabel = selected?.let {
                        "R${it.rowNumber}L${it.slotIndex + 1}"
                    } ?: "Nealocată"

                    Column {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(plant.name, fontWeight = FontWeight.Medium)
                                if (plant.variety.isNotBlank()) {
                                    Text(plant.variety, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Box {
                                OutlinedButton(onClick = {
                                    expandedPlantId = if (expandedPlantId == plant.id) null else plant.id
                                }) {
                                    Text(selectedLabel)
                                    Icon(Icons.Default.ArrowDropDown, null)
                                }
                                DropdownMenu(
                                    expanded = expandedPlantId == plant.id,
                                    onDismissRequest = { expandedPlantId = null }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Nealocată") },
                                        onClick = {
                                            selectedPlacements.remove(plant.id)
                                            expandedPlantId = null
                                        }
                                    )
                                    parsedRows.forEach { row ->
                                        repeat(row.slotCount) { slot ->
                                            val occupiedByOther = selectedPlacements.values.any {
                                                it.plantId != plant.id &&
                                                    it.rowNumber == row.rowNumber &&
                                                    it.slotIndex == slot
                                            }
                                            if (!occupiedByOther) {
                                                DropdownMenuItem(
                                                    text = { Text("R${row.rowNumber}L${slot + 1}") },
                                                    onClick = {
                                                        selectedPlacements[plant.id] =
                                                            AreaRowPlacement(plant.id, row.rowNumber, slot)
                                                        expandedPlantId = null
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                }

                Text(
                    "Locurile ocupate nu pot fi atribuite altor plante. O poziție eliberată poate fi reutilizată.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    onSave(parsedRows, placements)
                }
            ) {
                Text("Salvează configurația")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Anulează") }
        }
    )

    pendingRemoveDraft?.let { pending ->
        val rowNumber = pending.rowNumber.toIntOrNull()
        val assignedCount = rowNumber?.let { number ->
            selectedPlacements.values.count { it.rowNumber == number }
        } ?: 0

        AlertDialog(
            onDismissRequest = { pendingRemoveDraft = null },
            title = { Text("Elimină rândul?") },
            text = {
                Text(
                    if (assignedCount > 0) {
                        "Pe rândul ${pending.rowNumber} sunt repartizate $assignedCount plante. " +
                            "Dacă elimini rândul, plantele vor rămâne înregistrate, dar vor deveni nealocate."
                    } else {
                        "Confirmi eliminarea rândului ${pending.rowNumber}? Plantele înregistrate nu vor fi șterse."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val index = drafts.indexOf(pending)
                    if (index >= 0) drafts.removeAt(index)
                    if (rowNumber != null) {
                        selectedPlacements.entries
                            .filter { it.value.rowNumber == rowNumber }
                            .map { it.key }
                            .forEach { selectedPlacements.remove(it) }
                    }
                    pendingRemoveDraft = null
                }) {
                    Text("Elimină rândul")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoveDraft = null }) {
                    Text("Păstrează rândul")
                }
            }
        )
    }
}
@Composable
private fun ZoneEditorDialog(
    title: String,
    categories: List<PlantCategory>,
    initialName: String = "",
    initialType: String = "Legume",
    initialLength: String = "",
    initialWidth: String = "",
    initialNotes: String = "",
    onCancel: () -> Unit,
    onSave: (String, String, Double?, Double?, String) -> Unit
) {
    val categoryNames = categories.map { it.name }
    val defaultTypes = listOf("Răsadniță", "Legume", "Pomi fructiferi", "Vie", "Căpșuni", "Curte")
    val options = (defaultTypes + categoryNames + initialType).distinct()

    var name by remember(title, initialName) { mutableStateOf(initialName) }
    var type by remember(title, initialType) { mutableStateOf(initialType) }
    var lengthText by remember(title, initialLength) { mutableStateOf(initialLength) }
    var widthText by remember(title, initialWidth) { mutableStateOf(initialWidth) }
    var notes by remember(title, initialNotes) { mutableStateOf(initialNotes) }
    var expanded by remember { mutableStateOf(false) }

    val length = lengthText.trim().takeIf { it.isNotEmpty() }?.let { parseDecimal(it) }
    val width = widthText.trim().takeIf { it.isNotEmpty() }?.let { parseDecimal(it) }
    val dimensionsValid =
        (lengthText.isBlank() && widthText.isBlank()) ||
        (length != null && width != null && length > 0 && width > 0)
    val calculatedArea = if (dimensionsValid && length != null && width != null)
        length * width else null

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Denumire zonă") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Tip zonă / catalog", fontWeight = FontWeight.SemiBold)
                Box {
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(type)
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        options.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    type = option
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                HorizontalDivider()
                if (type.equals("Răsadniță", ignoreCase = true)) {
                    Text("Alegere tăvițe alveolare / recipiente (în casă)", fontWeight = FontWeight.SemiBold)
                    Text("Selectați dimensiunea tăviței (număr de alveole):", style = MaterialTheme.typography.bodySmall)

                    var selectedTraySize by remember { mutableIntStateOf(24) }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(24, 48, 72, 104, 128).forEach { size ->
                            FilterChip(
                                selected = selectedTraySize == size,
                                onClick = {
                                    selectedTraySize = size
                                    notes = "Tăviță cu $size alveole"
                                },
                                label = { Text("$size alveole", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Text("Răsadnița interioară se configurează în casă în tăvițe alveolare sau pahare de plastic, fără a necesita lungime și lățime de sol pe teren.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF0F5132))
                } else {
                    Text("Dimensiunile zonei", fontWeight = FontWeight.SemiBold)

                    OutlinedTextField(
                        value = lengthText,
                        onValueChange = { lengthText = it },
                        label = { Text("Lungime (m)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                        isError = lengthText.isNotBlank() && length == null
                    )

                    OutlinedTextField(
                        value = widthText,
                        onValueChange = { widthText = it },
                        label = { Text("Lățime (m)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                        isError = widthText.isNotBlank() && width == null
                    )

                    if (calculatedArea != null) {
                        Text(
                            "Suprafață calculată: ${fmt(calculatedArea)} m²",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else if (lengthText.isNotBlank() || widthText.isNotBlank()) {
                        Text(
                            "Completează ambele dimensiuni cu valori mai mari decât zero.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Text(
                            "Dimensiunile pot rămâne necompletate dacă nu sunt cunoscute.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Detalii") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && dimensionsValid,
                onClick = { onSave(name.trim(), type, length, width, notes.trim()) }
            ) { Text("Salvează") }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Anulează") }
        }
    )
}

@Composable
private fun OrchardTreeDialog(
    area: GardenArea,
    rows: List<AreaRow>,
    assignments: List<AreaRowAssignment>,
    catalog: List<PlantCatalogItem>,
    onCancel: () -> Unit,
    onSave: (GardenPlant, Long, Int) -> Unit
) {
    var material by remember(area.id) { mutableStateOf("Sâmbure") }
    val orchardCatalog = catalog.filter { it.category == "Pomi fructiferi" }
    val speciesOptions = orchardCatalog.map { it.name }.filter { it.isNotBlank() }.distinct().sorted()
    var species by remember(area.id, speciesOptions) { mutableStateOf(speciesOptions.firstOrNull().orEmpty()) }
    val varietyOptions = orchardCatalog.filter { it.name == species }.map { it.variety }.distinct().sorted()
    var variety by remember(area.id, species, varietyOptions) { mutableStateOf(varietyOptions.firstOrNull().orEmpty()) }
    val selectedCatalogItem = orchardCatalog.firstOrNull { it.name == species && it.variety == variety }
    var dateText by remember(area.id) { mutableStateOf(toDisplayDate(today())) }
    var status by remember(area.id) { mutableStateOf("Planificată") }
    var notes by remember(area.id) { mutableStateOf("") }

    var speciesMenuExpanded by remember { mutableStateOf(false) }
var varietyMenuExpanded by remember { mutableStateOf(false) }
var datePickerOpen by remember { mutableStateOf(false) }
var materialExpanded by remember { mutableStateOf(false) }
    var statusExpanded by remember { mutableStateOf(false) }
    var rowExpanded by remember { mutableStateOf(false) }
    var slotExpanded by remember { mutableStateOf(false) }

    val occupiedByRow = assignments
        .filter { assignment -> rows.any { it.id == assignment.rowId } }
        .groupBy { it.rowId }
        .mapValues { entry -> entry.value.map { it.slotIndex }.toSet() }

    val rowsWithFreeSlots = rows.sortedBy { it.rowNumber }.filter { row ->
        (0 until row.slotCount).any { it !in occupiedByRow[row.id].orEmpty() }
    }

    var selectedRowId by remember(area.id, rows, assignments) {
        mutableStateOf(rowsWithFreeSlots.firstOrNull()?.id)
    }
    val selectedRow = rowsWithFreeSlots.firstOrNull { it.id == selectedRowId }
    val freeSlots = selectedRow?.let { row ->
        (0 until row.slotCount).filter { it !in occupiedByRow[row.id].orEmpty() }
    }.orEmpty()

    var selectedSlot by remember(selectedRowId, freeSlots) {
        mutableStateOf(freeSlots.firstOrNull())
    }

    val statusOptions = if (material == "Sâmbure") {
        listOf("Planificată", "Semănată")
    } else {
        listOf("Planificată", "Plantată")
    }

    val parsedDate = runCatching {
        LocalDate.parse(dateText.trim(), inputDateFormatter)
    }.getOrNull()

    val restDayDescription = parsedDate?.let { date ->
        if (OrthodoxCalendar.isRestDay(date)) {
            OrthodoxCalendar.restDayDescription(date)
        } else {
            null
        }
    }

    val valid = selectedCatalogItem != null &&
        parsedDate != null &&
        !OrthodoxCalendar.isRestDay(parsedDate) &&
        selectedRow != null &&
        selectedSlot != null &&
        selectedSlot in freeSlots &&
        status in statusOptions

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Adaugă pom în livadă") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Tip material", fontWeight = FontWeight.SemiBold)
                Box {
                    OutlinedButton(
                        onClick = { materialExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(material)
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(
                        expanded = materialExpanded,
                        onDismissRequest = { materialExpanded = false }
                    ) {
                        listOf("Sâmbure", "Puiet").forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    material = option
                                    status = "Planificată"
                                    materialExpanded = false
                                }
                            )
                        }
                    }
                }

                Text("Specie", fontWeight = FontWeight.SemiBold)
               Box {
                   OutlinedButton(
                       onClick = { speciesMenuExpanded = true },
                       enabled = speciesOptions.isNotEmpty(),
                       modifier = Modifier.fillMaxWidth()
                   ) {
                       Text(species.ifBlank { "Alege specia" }, modifier = Modifier.weight(1f))
                       Icon(Icons.Default.ArrowDropDown, null)
                   }
                   DropdownMenu(
                       expanded = speciesMenuExpanded,
                       onDismissRequest = { speciesMenuExpanded = false }
                   ) {
                       speciesOptions.forEach { option ->
                           DropdownMenuItem(
                               text = { Text(option) },
                               onClick = {
                                   species = option
                                   speciesMenuExpanded = false
                               }
                           )
                       }
                   }
               }

               Text("Soi", fontWeight = FontWeight.SemiBold)
               Box {
                   OutlinedButton(
                       onClick = { varietyMenuExpanded = true },
                       enabled = varietyOptions.isNotEmpty(),
                       modifier = Modifier.fillMaxWidth()
                   ) {
                       Text(variety.ifBlank { "Fără soi specificat" }, modifier = Modifier.weight(1f))
                       Icon(Icons.Default.ArrowDropDown, null)
                   }
                   DropdownMenu(
                       expanded = varietyMenuExpanded,
                       onDismissRequest = { varietyMenuExpanded = false }
                   ) {
                       varietyOptions.forEach { option ->
                           DropdownMenuItem(
                               text = { Text(option.ifBlank { "Fără soi specificat" }) },
                               onClick = {
                                   variety = option
                                   varietyMenuExpanded = false
                               }
                           )
                       }
                   }
               }

               if (selectedCatalogItem == null) {
                   Text(
                       "Alege o specie și un soi din categoria «Pomi fructiferi» a catalogului.",
                       color = MaterialTheme.colorScheme.error,
                       style = MaterialTheme.typography.bodySmall
                   )
               }

               OutlinedTextField(
                   value = dateText,
                   onValueChange = {},
                   label = {
                       Text(if (material == "Sâmbure") "Data semănării" else "Data plantării")
                   },
                   readOnly = true,
                   singleLine = true,
                   isError = dateText.isNotBlank() &&
                       (parsedDate == null || restDayDescription != null),
                   trailingIcon = {
                       IconButton(onClick = { datePickerOpen = true }) {
                           Icon(Icons.Default.DateRange, contentDescription = "Alege data")
                       }
                   },
                   modifier = Modifier.fillMaxWidth()
               )

               if (restDayDescription != null) {
                    Text(
                        "Data nu este permisă: $restDayDescription. Semănarea și plantarea sunt interzise duminica și în sărbătorile ortodoxe.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Text("Stadiu", fontWeight = FontWeight.SemiBold)
                Box {
                    OutlinedButton(
                        onClick = { statusExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(status)
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(
                        expanded = statusExpanded,
                        onDismissRequest = { statusExpanded = false }
                    ) {
                        statusOptions.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    status = option
                                    statusExpanded = false
                                }
                            )
                        }
                    }
                }

                Text("Poziție în livadă", fontWeight = FontWeight.SemiBold)

                if (rowsWithFreeSlots.isEmpty()) {
                    Text(
                        "Nu există poziții libere. Configurează rândurile sau eliberează o poziție.",
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Box {
                        OutlinedButton(
                            onClick = { rowExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(selectedRow?.let { "Rândul ${it.rowNumber}" } ?: "Alege rândul")
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                        DropdownMenu(
                            expanded = rowExpanded,
                            onDismissRequest = { rowExpanded = false }
                        ) {
                            rowsWithFreeSlots.forEach { row ->
                                DropdownMenuItem(
                                    text = { Text("Rândul ${row.rowNumber}") },
                                    onClick = {
                                        selectedRowId = row.id
                                        rowExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Box {
                        OutlinedButton(
                            onClick = { slotExpanded = true },
                            enabled = freeSlots.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (selectedRow != null && selectedSlot != null)
                                    "R${selectedRow.rowNumber}L${selectedSlot!! + 1}"
                                else "Alege poziția"
                            )
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                        DropdownMenu(
                            expanded = slotExpanded,
                            onDismissRequest = { slotExpanded = false }
                        ) {
                            freeSlots.forEach { slot ->
                                DropdownMenuItem(
                                    text = { Text("R${selectedRow?.rowNumber}L${slot + 1}") },
                                    onClick = {
                                        selectedSlot = slot
                                        slotExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observații") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    val isoDate = parsedDate!!.toString()
                    val tree = GardenPlant(
                        areaId = area.id,
                        catalogId = selectedCatalogItem?.id,
                        botanicalFamily = selectedCatalogItem?.botanicalFamily.orEmpty(),
                        name = species.trim(),
                        variety = variety.trim(),
                        sowingDate = if (material == "Sâmbure") isoDate else "",
                        plantingDate = if (material == "Puiet") isoDate else "",
                        status = status,
                        notes = notes.trim(),
                        role = material,
                        plannedCount = 1,
                        plantedCount = if (status == "Planificată") 0 else 1,
                        rowCount = 1,
                        rowOrientation = "LUNGIME",
                        plantingPattern = "DREPT",
                        rowSpacingCm = 400.0,
                        plantSpacingCm = selectedRow!!.plantSpacingCm,
                        edgeMarginCm = 0.0
                    )
                    onSave(tree, selectedRow.id, selectedSlot!!)
                }
            ) { Text("Salvează pomul") }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Anulează") }
        }
    )
    if (datePickerOpen) {
        CalendarDatePickerDialog(
            initialDate = parsedDate,
            blockRestDays = true,
            onCancel = { datePickerOpen = false },
            onSelect = { selected ->
                dateText = selected.format(inputDateFormatter)
                datePickerOpen = false
            }
        )
    }

}

@Composable
private fun AddGardenPlantDialog(
    area: GardenArea,
    catalog: List<PlantCatalogItem>,
    existingPlants: List<GardenPlant>,
    existingPositions: List<PlantPosition>,
    onCancel: () -> Unit,
    onSave: (GardenPlant, List<PlantCoordinate>, (String?) -> Unit) -> Unit
) {
    val categoryOptions = catalog.map { it.category }.distinct().sorted()
    val preferredCategory = when (area.type) {
        "Fructe" -> "Căpșuni"
        "Vie" -> "Viță-de-vie"
        "Pomi și viță", "Pomi și arbuști" -> "Pomi fructiferi"
        "Răsaduri" -> "Legume"
        else -> area.type
    }
    var selectedCategory by remember(area.id, categoryOptions) {
        mutableStateOf(categoryOptions.firstOrNull { it == preferredCategory }
            ?: categoryOptions.firstOrNull().orEmpty())
    }
    val plantOptions = catalog
        .filter { it.category == selectedCategory }
        .map { it.name }
        .filter { it.isNotBlank() }
        .distinct()
        .sorted()

    var selectedPlant by remember(area.id, selectedCategory, plantOptions) {
        mutableStateOf(plantOptions.firstOrNull().orEmpty())
    }

    val varietyOptions = catalog
        .filter { it.category == selectedCategory && it.name == selectedPlant }
        .map { it.variety }
        .distinct()
        .sorted()

    var selectedVariety by remember(area.id, selectedCategory, selectedPlant, varietyOptions) {
        mutableStateOf(varietyOptions.firstOrNull().orEmpty())
    }

    val selectedCatalogItem = catalog.firstOrNull {
        it.category == selectedCategory &&
        it.name == selectedPlant &&
        it.variety == selectedVariety
    }

    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var plantMenuExpanded by remember { mutableStateOf(false) }
    var varietyMenuExpanded by remember { mutableStateOf(false) }
    var orientationMenuExpanded by remember { mutableStateOf(false) }
    var patternMenuExpanded by remember { mutableStateOf(false) }

    var orientation by remember(area.id) { mutableStateOf("LUNGIME") }
    var pattern by remember(area.id) { mutableStateOf("DREPT") }
    var placementMode by remember(area.id) { mutableStateOf("GRUPAT") }
    var direction by remember(area.id) { mutableStateOf("STANGA_DREAPTA") }
    var directionMenuExpanded by remember { mutableStateOf(false) }

    var rowSpacingText by remember(area.id, selectedCategory, selectedPlant, selectedVariety) {
        mutableStateOf(fmt(selectedCatalogItem?.rowSpacingCm ?: 0.0))
    }
    var plantSpacingText by remember(area.id, selectedCategory, selectedPlant, selectedVariety) {
        mutableStateOf(fmt(selectedCatalogItem?.plantSpacingCm ?: 0.0))
    }
    var edgeMarginText by remember(area.id, selectedCategory, selectedPlant, selectedVariety) {
        mutableStateOf(fmt(selectedCatalogItem?.edgeMarginCm ?: 0.0))
    }

    val rowPlantCounts = remember(
        area.id, selectedCategory, selectedPlant, selectedVariety,
        orientation, rowSpacingText, plantSpacingText, edgeMarginText
    ) { mutableStateMapOf<Int, String>() }

    var notes by remember(area.id) { mutableStateOf("") }
    var isSaving by remember(area.id) { mutableStateOf(false) }
    var saveError by remember(area.id) { mutableStateOf<String?>(null) }
    var directSowing by remember(area.id) { mutableStateOf(false) }
    var sowingDate by remember(area.id) { mutableStateOf(nextWorkingDay(LocalDate.now())) }
    var sowingDatePickerOpen by remember { mutableStateOf(false) }
    var manualQuantityText by remember(
        area.id, selectedCategory, selectedPlant, selectedVariety,
        orientation, pattern, rowSpacingText, plantSpacingText, edgeMarginText
    ) { mutableStateOf("") }
    var manualSelectedCoordinates by remember(
        area.id, selectedCategory, selectedPlant, selectedVariety,
        orientation, pattern, rowSpacingText, plantSpacingText, edgeMarginText
    ) { mutableStateOf<List<PlantCoordinate>>(emptyList()) }
    var manualFeedbackMessage by remember(area.id) { mutableStateOf<String?>(null) }
    var rejectedTapPoint by remember(area.id) { mutableStateOf<Pair<Double, Double>?>(null) }

    val rowSpacing = parseDecimal(rowSpacingText) ?: -1.0
    val plantSpacing = parseDecimal(plantSpacingText) ?: -1.0
    val edgeMargin = parseDecimal(edgeMarginText) ?: -1.0

    val crossCm = (
        if (orientation == "LUNGIME") area.widthMeters else area.lengthMeters
    )?.times(100.0) ?: 0.0

    val maxRowsPossible = if (crossCm > 0 && rowSpacing > 0 && edgeMargin >= 0) {
        (((crossCm - 2 * edgeMargin) / rowSpacing).toInt() + 1).coerceAtLeast(1)
    } else 1

    var selectedRowCountInput by remember(area.id, orientation, rowSpacingText, edgeMarginText) {
        mutableStateOf("2")
    }
    val desiredRows = selectedRowCountInput.toIntOrNull()?.coerceIn(1, maxRowsPossible) ?: 2

    val rawCapacity = calculatePlantingCapacity(
        lengthMeters = area.lengthMeters,
        widthMeters = area.widthMeters,
        rowCount = desiredRows,
        orientation = orientation,
        pattern = pattern,
        rowSpacingCm = rowSpacing,
        plantSpacingCm = plantSpacing,
        edgeMarginCm = edgeMargin,
        plantName = selectedPlant,
        variety = selectedVariety,
        catalogCategory = selectedCategory,
        plantCatalogId = selectedCatalogItem?.id,
        existingPlants = existingPlants,
        existingPositions = existingPositions,
        catalog = catalog
    )

    val capacity = rawCapacity

    var groupedQuantityText by remember(
        area.id, selectedCategory, selectedPlant, selectedVariety,
        orientation, pattern, rowSpacingText, plantSpacingText, edgeMarginText
    ) { mutableStateOf("") }

    val rowQuantities = capacity?.rowInfos?.indices?.map { index ->
        rowPlantCounts[index]?.toIntOrNull() ?: 0
    }.orEmpty()

    val hasExceededRow = capacity?.rowInfos?.indices?.any { index ->
        val typed = rowPlantCounts[index]?.toIntOrNull() ?: 0
        val maxAdd = capacity.rowInfos[index].maxAddable
        typed > maxAdd
    } ?: false

    val groupedQuantity = groupedQuantityText.toIntOrNull() ?: 0
    val groupedCoordinates = capacity?.let { cap ->
        if (rowQuantities.any { it > 0 }) {
            selectPlantCoordinates(
                capacity = cap,
                rowQuantities = rowQuantities
            ) ?: selectGroupedPlantCoordinates(
                capacity = cap,
                rowQuantities = rowQuantities,
                orientation = orientation,
                direction = direction,
                plantSpacingCm = plantSpacing
            )
        } else if (groupedQuantity > 0) {
            val rowsCount = cap.availableCoordinates.map { it.rowIndex }.distinct().size
            if (rowsCount > 0) {
                val perRow = groupedQuantity / rowsCount
                val remainder = groupedQuantity % rowsCount
                val generatedRowQtys = List(rowsCount) { idx ->
                    perRow + if (idx < remainder) 1 else 0
                }
                selectPlantCoordinates(cap, generatedRowQtys) ?: cap.availableCoordinates.take(groupedQuantity)
            } else {
                cap.availableCoordinates.take(groupedQuantity)
            }
        } else {
            null
        }
    }

    val manualQuantity = manualQuantityText.toIntOrNull() ?: manualSelectedCoordinates.size
    val manualCoordinates = manualSelectedCoordinates

    val plannedCount = if (placementMode == "GRUPAT") {
        if (groupedQuantityText.isNotBlank()) groupedQuantity else rowQuantities.sum()
    } else {
        if (manualQuantityText.isNotBlank()) manualQuantity else manualSelectedCoordinates.size
    }

    val plantCoordinates = when (placementMode) {
        "GRUPAT" -> groupedCoordinates?.takeIf { it.isNotEmpty() }
        else -> manualSelectedCoordinates.takeIf {
            it.isNotEmpty() && (manualQuantityText.isBlank() || it.size == manualQuantity)
        }
    }

    val activeCoordinates = if (placementMode == "GRUPAT") {
        groupedCoordinates.orEmpty()
    } else {
        manualSelectedCoordinates
    }

    val selectedRowCount = activeCoordinates
        .map { it.rowIndex }
        .distinct()
        .size

    val validLayout = capacity != null && !hasExceededRow && plantCoordinates != null &&
        when (placementMode) {
            "GRUPAT" ->
                plantCoordinates.isNotEmpty() &&
                    plantCoordinates.size <= capacity.totalPlants &&
                    (groupedQuantityText.isBlank() || groupedQuantity in 1..capacity.totalPlants)
            else ->
                manualSelectedCoordinates.isNotEmpty() &&
                    (manualQuantityText.isBlank() || manualSelectedCoordinates.size == manualQuantity)
        }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onCancel() },
        title = { Text("Plantă nouă · ${area.name}") },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Catalogul plantei", fontWeight = FontWeight.SemiBold)
                Box {
                    OutlinedButton(
                        onClick = { categoryMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(selectedCategory, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(
                        expanded = categoryMenuExpanded,
                        onDismissRequest = { categoryMenuExpanded = false }
                    ) {
                        categoryOptions.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    selectedCategory = option
                                    categoryMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                if (plantOptions.isEmpty()) {
                    Text(
                        "Nu există plante în catalogul „${selectedCategory}”. Adaugă mai întâi plante în catalog.",
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text("Plantă", fontWeight = FontWeight.SemiBold)
                    Box {
                        OutlinedButton(
                            onClick = { plantMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(selectedPlant, modifier = Modifier.weight(1f))
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                        DropdownMenu(
                            expanded = plantMenuExpanded,
                            onDismissRequest = { plantMenuExpanded = false }
                        ) {
                            plantOptions.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option) },
                                    onClick = {
                                        selectedPlant = option
                                        plantMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Text("Soi", fontWeight = FontWeight.SemiBold)
                    Box {
                        OutlinedButton(
                            onClick = { varietyMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                selectedVariety.ifBlank { "Fără soi specificat" },
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                        DropdownMenu(
                            expanded = varietyMenuExpanded,
                            onDismissRequest = { varietyMenuExpanded = false }
                        ) {
                            varietyOptions.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.ifBlank { "Fără soi specificat" }) },
                                    onClick = {
                                        selectedVariety = option
                                        varietyMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = directSowing,
                            onCheckedChange = { directSowing = it }
                        )
                        Text(
                            "Semănat direct în sol",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (directSowing) {
                        OutlinedButton(
                            onClick = { sowingDatePickerOpen = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Data semănării: ${sowingDate.format(inputDateFormatter)}")
                        }
                    }

                    HorizontalDivider()
                    Text("Schema de plantare", fontWeight = FontWeight.SemiBold)

                    Text("Rânduri orientate:", style = MaterialTheme.typography.bodyMedium)
                    Box {
                        OutlinedButton(
                            onClick = { orientationMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (orientation == "LUNGIME") "De-a lungul lungimii"
                                else "De-a lungul lățimii",
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                        DropdownMenu(
                            expanded = orientationMenuExpanded,
                            onDismissRequest = { orientationMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("De-a lungul lungimii") },
                                onClick = {
                                    orientation = "LUNGIME"
                                    orientationMenuExpanded = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("De-a lungul lățimii") },
                                onClick = {
                                    orientation = "LATIME"
                                    orientationMenuExpanded = false
                                }
                            )
                        }
                    }

                    Text("Dispunerea plantelor:", style = MaterialTheme.typography.bodyMedium)
                    Box {
                        OutlinedButton(
                            onClick = { patternMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (pattern == "DREPT") "Rânduri drepte" else "Zig-zag",
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                        DropdownMenu(
                            expanded = patternMenuExpanded,
                            onDismissRequest = { patternMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Rânduri drepte") },
                                onClick = {
                                    pattern = "DREPT"
                                    patternMenuExpanded = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Zig-zag") },
                                onClick = {
                                    pattern = "ZIGZAG"
                                    patternMenuExpanded = false
                                }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = rowSpacingText,
                        onValueChange = { rowSpacingText = it },
                        label = { Text("Distanță între rânduri (cm)") },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = plantSpacingText,
                        onValueChange = { plantSpacingText = it },
                        label = { Text("Distanță între plante (cm)") },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = edgeMarginText,
                        onValueChange = { edgeMarginText = it },
                        label = { Text("Distanță față de margini (cm)") },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = selectedRowCountInput,
                        onValueChange = { selectedRowCountInput = it.filter(Char::isDigit) },
                        label = { Text("Număr de rânduri dorite (max. $maxRowsPossible)") },
                        placeholder = { Text("2") },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )

                    HorizontalDivider()
                    Text("Mod de amplasare", fontWeight = FontWeight.SemiBold)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = placementMode == "GRUPAT",
                            onClick = { placementMode = "GRUPAT" },
                            label = { Text("Grupat") }
                        )
                        FilterChip(
                            selected = placementMode == "MANUAL",
                            onClick = { placementMode = "MANUAL" },
                            label = { Text("Manual") }
                        )
                    }

                    if (capacity == null && selectedPlant != "Gazon") {
                        Text(
                            "Nu se poate calcula capacitatea. Verifică dimensiunile zonei și distanțele introduse.",
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (selectedPlant == "Gazon") {
                        // Gazonul nu necesită calcul de capacitate
                    } else if (placementMode == "GRUPAT") {
                        Text("Sensul de amplasare:", style = MaterialTheme.typography.bodyMedium)

                        Box {
                            OutlinedButton(
                                onClick = { directionMenuExpanded = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    when {
                                        orientation == "LUNGIME" && direction == "STANGA_DREAPTA" ->
                                            "Stânga → dreapta"
                                        orientation == "LUNGIME" ->
                                            "Dreapta → stânga"
                                        direction == "STANGA_DREAPTA" ->
                                            "Sus → jos"
                                        else -> "Jos → sus"
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.Default.ArrowDropDown, null)
                            }

                            DropdownMenu(
                                expanded = directionMenuExpanded,
                                onDismissRequest = { directionMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(if (orientation == "LUNGIME") "Stânga → dreapta" else "Sus → jos")
                                    },
                                    onClick = {
                                        direction = "STANGA_DREAPTA"
                                        directionMenuExpanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(if (orientation == "LUNGIME") "Dreapta → stânga" else "Jos → sus")
                                    },
                                    onClick = {
                                        direction = "DREAPTA_STANGA"
                                        directionMenuExpanded = false
                                    }
                                )
                            }
                        }

                        Text("Calcul automat (Grupat)", fontWeight = FontWeight.SemiBold)
                        val occupiedCount = existingPositions.filter { it.occupancy != "ELIBERAT" }.size
                        Text("Plante existente în zonă: $occupiedCount · Capacitate maximă liberă: ${capacity?.totalPlants ?: 0} plante")

                        OutlinedTextField(
                            value = groupedQuantityText,
                            onValueChange = { groupedQuantityText = it.filter(Char::isDigit) },
                            label = { Text("Număr total de plante dorit (opțional)") },
                            placeholder = { Text("Ex: 5") },
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            isError = groupedQuantityText.isNotBlank() && groupedQuantity !in 1..(capacity?.totalPlants ?: 1)
                        )

                        Text("Repartizare plante pe rânduri (situația rândurilor zonei):", fontWeight = FontWeight.SemiBold)

                        capacity?.rowInfos?.forEachIndexed { index, info ->
                            val typedQty = rowPlantCounts[index]?.toIntOrNull() ?: 0
                            val isExceeded = typedQty > info.maxAddable
                            val isFull = info.freeCount == 0

                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isFull) Color(0xFFF5F5F5) else Color(0xFFEAF5FF)
                                ),
                                border = BorderStroke(1.dp, if (isExceeded) MaterialTheme.colorScheme.error else Color(0xFFB0BEC5)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "R${info.rowNumber}",
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (isFull) Color.Gray else Color(0xFF1677E8)
                                        )
                                        Text(
                                            "${info.occupiedCount}/${info.initialCapacity} plantate",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    Text(
                                        "Capacitate inițială: ${info.initialCapacity} · Ocupate: ${info.occupiedCount} · Libere: ${info.freeCount}",
                                        style = MaterialTheme.typography.bodySmall
                                    )

                                    if (isFull) {
                                        Text(
                                            "Rând complet ocupat (0 locuri libere)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.Gray,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    } else {
                                        OutlinedTextField(
                                            value = rowPlantCounts[index].orEmpty(),
                                            onValueChange = { input ->
                                                rowPlantCounts[index] = input.filter(Char::isDigit)
                                            },
                                            label = { Text("Plante de adăugat pe R${info.rowNumber} (max. ${info.maxAddable})") },
                                            placeholder = { Text("0 - ${info.maxAddable}") },
                                            supportingText = {
                                                if (isExceeded) {
                                                    Text(
                                                        "⚠️ Depășește numărul maxim de ${info.maxAddable} locuri libere!",
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                } else {
                                                    Text("Lasă gol sau introdu 0 dacă nu folosești rândul. (Max adăugabil: ${info.maxAddable})")
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            isError = isExceeded,
                                            enabled = !isSaving
                                        )
                                    }
                                }
                            }
                        }

                        Text("Total repartizat: $plannedCount plante", fontWeight = FontWeight.Bold)
                    } else {
                        Text(
                            "Atinge oriunde pe schemă pentru a alege direct o poziție liberă reală.",
                            style = MaterialTheme.typography.bodySmall
                        )

                        Text("Capacitate estimată: ${capacity?.totalPlants ?: 0} plante")

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = manualQuantityText,
                                onValueChange = {
                                    manualQuantityText = it.filter(Char::isDigit)
                                },
                                label = { Text("Număr dorit (opțional)") },
                                placeholder = { Text(manualSelectedCoordinates.size.toString()) },
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true
                            )
                            if (manualSelectedCoordinates.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = {
                                        manualSelectedCoordinates = emptyList()
                                        manualFeedbackMessage = "Toate pozițiile au fost resetate."
                                        rejectedTapPoint = null
                                    }
                                ) {
                                    Text("Șterge tot")
                                }
                            }
                        }

                        Text("Schema zonei · atinge pentru amplasare liberă")

                        val selectedColor = MaterialTheme.colorScheme.primary
                        val availableColor = MaterialTheme.colorScheme.outlineVariant
                        val occupiedColor = MaterialTheme.colorScheme.error
                        val borderColor = MaterialTheme.colorScheme.outline

                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .pointerInput(
                                    manualSelectedCoordinates,
                                    area.lengthMeters,
                                    area.widthMeters,
                                    plantSpacing,
                                    edgeMargin
                                ) {
                                    detectTapGestures { tap ->
                                        val lengthCm = (area.lengthMeters ?: 0.0) * 100.0
                                        val widthCm = (area.widthMeters ?: 0.0) * 100.0

                                        if (lengthCm > 0.0 && widthCm > 0.0 &&
                                            size.width > 0 && size.height > 0
                                        ) {
                                            val scale = min(
                                                size.width.toFloat() / lengthCm.toFloat(),
                                                size.height.toFloat() / widthCm.toFloat()
                                            )

                                            val plotWidth = lengthCm.toFloat() * scale
                                            val plotHeight = widthCm.toFloat() * scale
                                            val left = (size.width - plotWidth) / 2f
                                            val top = (size.height - plotHeight) / 2f

                                            if (tap.x in left..(left + plotWidth) &&
                                                tap.y in top..(top + plotHeight)
                                            ) {
                                                val tapXCm = ((tap.x - left) / scale).toDouble()
                                                val tapYCm = ((tap.y - top) / scale).toDouble()

                                                val hitRadiusCm = (20.dp.toPx() / scale).toDouble()
                                                val hitIndex = manualSelectedCoordinates.indexOfFirst { pt ->
                                                    val dx = tapXCm - pt.xCm
                                                    val dy = tapYCm - pt.yCm
                                                    (dx * dx + dy * dy) <= (hitRadiusCm * hitRadiusCm)
                                                }

                                                if (hitIndex >= 0) {
                                                    manualSelectedCoordinates = manualSelectedCoordinates.toMutableList().apply {
                                                        removeAt(hitIndex)
                                                    }
                                                    manualFeedbackMessage = "Poziție eliminată."
                                                    rejectedTapPoint = null
                                                } else {
                                                    if (tapXCm < edgeMargin - 0.001 || tapXCm > lengthCm - edgeMargin + 0.001 ||
                                                        tapYCm < edgeMargin - 0.001 || tapYCm > widthCm - edgeMargin + 0.001
                                                    ) {
                                                        manualFeedbackMessage = "Poziția (${fmt(tapXCm)}, ${fmt(tapYCm)}) cm depășește marginea de protecție (${fmt(edgeMargin)} cm)."
                                                        rejectedTapPoint = tapXCm to tapYCm
                                                    } else {
                                                        val activeExisting = existingPlants.filter { it.areaId == area.id }.flatMap { p ->
                                                            val item = p.catalogId?.let { id -> catalog.firstOrNull { c -> c.id == id } }
                                                                ?: catalog.firstOrNull { c -> c.name == p.name && c.variety == p.variety }
                                                            val spacing = p.plantSpacingCm.takeIf { it > 0 }
                                                                ?: item?.plantSpacingCm?.takeIf { it > 0 }
                                                                ?: plantSpacing
                                                            existingPositions.filter { it.plantId == p.id && it.occupancy != "ELIBERAT" }
                                                                .map { pos -> pos to spacing to p.name }
                                                        }

                                                        var conflictMessage: String? = null
                                                        for ((posAndSpacing, plantName) in activeExisting) {
                                                            val (pos, exSpacing) = posAndSpacing
                                                            val reqDist = (plantSpacing + exSpacing) / 2.0
                                                            val dx = tapXCm - pos.xCm
                                                            val dy = tapYCm - pos.yCm
                                                            val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                                                            if (dist < reqDist - 0.001) {
                                                                conflictMessage = "Prea aproape de $plantName (${fmt(pos.xCm)}, ${fmt(pos.yCm)}) cm. Distanță: ${fmt(dist)} cm < minim: ${fmt(reqDist)} cm."
                                                                break
                                                            }
                                                        }

                                                        if (conflictMessage == null) {
                                                            for (sel in manualSelectedCoordinates) {
                                                                val dx = tapXCm - sel.xCm
                                                                val dy = tapYCm - sel.yCm
                                                                val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                                                                if (dist < plantSpacing - 0.001) {
                                                                    conflictMessage = "Prea aproape de o altă poziție selectată (${fmt(sel.xCm)}, ${fmt(sel.yCm)}) cm. Distanță: ${fmt(dist)} cm < minim: ${fmt(plantSpacing)} cm."
                                                                    break
                                                                }
                                                            }
                                                        }

                                                        if (conflictMessage != null) {
                                                            manualFeedbackMessage = conflictMessage
                                                            rejectedTapPoint = tapXCm to tapYCm
                                                        } else {
                                                            val newPt = PlantCoordinate(
                                                                rowIndex = 0,
                                                                plantIndex = manualSelectedCoordinates.size,
                                                                xCm = tapXCm,
                                                                yCm = tapYCm
                                                            )
                                                            manualSelectedCoordinates = manualSelectedCoordinates + newPt
                                                            manualFeedbackMessage = "Poziție adăugată: (${fmt(tapXCm)}, ${fmt(tapYCm)}) cm."
                                                            rejectedTapPoint = null
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                        ) {
                            val lengthCm = (area.lengthMeters ?: 0.0) * 100.0
                            val widthCm = (area.widthMeters ?: 0.0) * 100.0

                            if (lengthCm > 0.0 && widthCm > 0.0) {
                                val scale = min(
                                    size.width / lengthCm.toFloat(),
                                    size.height / widthCm.toFloat()
                                )

                                val plotWidth = lengthCm.toFloat() * scale
                                val plotHeight = widthCm.toFloat() * scale
                                val left = (size.width - plotWidth) / 2f
                                val top = (size.height - plotHeight) / 2f

                                drawRect(
                                    color = borderColor,
                                    topLeft = Offset(left, top),
                                    size = Size(plotWidth, plotHeight),
                                    style = Stroke(width = 2.dp.toPx())
                                )

                                val isGazon = area.name.contains("Gazon", ignoreCase = true) || area.type.contains("Gazon", ignoreCase = true)
                                if (isGazon) {
                                    drawRect(
                                        color = Color(0xFFC8E6C9), // Verde pal deschis
                                        topLeft = Offset(left, top),
                                        size = Size(plotWidth, plotHeight)
                                    )
                                }

                                existingPositions
                                    .filter { it.occupancy != "ELIBERAT" }
                                    .forEach { position ->
                                        drawCircle(
                                            color = occupiedColor,
                                            radius = 6.dp.toPx(),
                                            center = Offset(
                                                left + position.xCm.toFloat() * scale,
                                                top + position.yCm.toFloat() * scale
                                            )
                                        )
                                    }

                                rejectedTapPoint?.let { (rx, ry) ->
                                    drawCircle(
                                        color = occupiedColor,
                                        radius = 10.dp.toPx(),
                                        center = Offset(
                                            left + rx.toFloat() * scale,
                                            top + ry.toFloat() * scale
                                        ),
                                        style = Stroke(width = 2.dp.toPx())
                                    )
                                }

                                manualSelectedCoordinates.forEachIndexed { index, point ->
                                    val px = left + point.xCm.toFloat() * scale
                                    val py = top + point.yCm.toFloat() * scale

                                    drawCircle(
                                        color = selectedColor,
                                        radius = 8.dp.toPx(),
                                        center = Offset(px, py)
                                    )
                                }
                            }
                        }

                        Text(
                            "Roșu: poziție ocupată · Albastru/Verde: poziție manuală selectată",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "Poziții manuale selectate: ${manualSelectedCoordinates.size}" +
                                if (manualQuantityText.isNotBlank()) " / $manualQuantity" else "",
                            fontWeight = FontWeight.SemiBold
                        )

                        manualFeedbackMessage?.let { msg ->
                            Text(
                                msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (rejectedTapPoint != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        }

                        if (manualQuantityText.isNotBlank() && manualQuantity > 0 && manualSelectedCoordinates.size != manualQuantity) {
                            Text(
                                "Atinge pe schemă pentru a selecta exact $manualQuantity poziții.",
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    OutlinedTextField(
                        value = activeCoordinates.size.toString(),
                        onValueChange = {},
                        label = { Text("Poziții selectate") },
                        modifier = Modifier.fillMaxWidth(),
                        readOnly = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )

                                        if (capacity != null && plannedCount > capacity.totalPlants) {
                        Text(
                            "Ai introdus mai multe plante decât permite schema calculată.",
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Detalii") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    saveError?.let { message ->
                        Text(
                            message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    isSaving = true
                    saveError = null
                    onSave(
                        GardenPlant(
                            areaId = area.id,
                            catalogId = selectedCatalogItem?.id,
                            name = selectedPlant,
                            variety = selectedVariety,
                            sowingDate = if (directSowing) sowingDate.toString() else "",
                            status = if (directSowing) "Semănată" else "Planificată",
                            notes = notes.trim(),
                            plannedCount = plannedCount,
                            plantedCount = 0,
                            rowCount = selectedRowCount,
                            rowOrientation = orientation,
                            plantingPattern = pattern,
                            rowSpacingCm = rowSpacing,
                            plantSpacingCm = plantSpacing,
                            edgeMarginCm = edgeMargin
                        ),
                        plantCoordinates.orEmpty()
                    ) { errorMessage ->
                        isSaving = false
                        saveError = errorMessage
                        if (errorMessage == null) onCancel()
                    }
                },
                enabled = !isSaving &&
                    plantOptions.isNotEmpty() &&
                    selectedPlant.isNotBlank() &&
                    validLayout
            ) {
                Text(if (isSaving) "Se salvează..." else "Adaugă")
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, enabled = !isSaving) { Text("Anulează") }
        }
    )
    if (sowingDatePickerOpen) {
        CalendarDatePickerDialog(
            initialDate = sowingDate,
            blockRestDays = false,
            onCancel = { sowingDatePickerOpen = false },
            onSelect = { selected ->
                sowingDate = selected
                sowingDatePickerOpen = false
            }
        )
    }

}

@Composable
private fun CatalogManagerDialog(
    catalog: List<PlantCatalogItem>,
    plants: List<GardenPlant>,
    areas: List<GardenArea>,
    categories: List<PlantCategory>,
    seedlingBatches: List<SeedlingBatch>,
    onDismiss: () -> Unit,
    onAdd: (PlantCatalogItem) -> Unit,
    onUpdate: (PlantCatalogItem) -> Unit,
    onDelete: (PlantCatalogItem) -> Unit,
    onCatalogPlant: (GardenPlant, PlantCatalogItem) -> Unit,
    onAddCategory: (String) -> Unit,
    onRenameCategory: (PlantCategory, String) -> Unit,
    onDeleteCategory: (PlantCategory) -> Unit
) {
    val categoryNames = categories.map { it.name }
    var selectedCategory by remember { mutableStateOf(categoryNames.firstOrNull() ?: "Legume") }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PlantCatalogItem?>(null) }
    var deleting by remember { mutableStateOf<PlantCatalogItem?>(null) }
    var cataloging by remember { mutableStateOf<GardenPlant?>(null) }
    var catalogingCategory by remember { mutableStateOf(categoryNames.firstOrNull() ?: "Legume") }
    var addingCategory by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<PlantCategory?>(null) }
    var deletingCategory by remember { mutableStateOf<PlantCategory?>(null) }
    val uncataloguedPlants = plants.filter { it.catalogId == null }
    val visibleItems = catalog.filter { it.category == selectedCategory }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catalogul plantelor") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Plante necatalogate (${uncataloguedPlants.size})", fontWeight = FontWeight.SemiBold)
                Text(
                    "Aceste plante există deja în zone. Catalogarea le asociază unui element din catalog fără să creeze plante duplicate.",
                    style = MaterialTheme.typography.bodySmall
                )
                if (uncataloguedPlants.isEmpty()) {
                    Text("Toate plantele existente sunt catalogate.")
                } else {
                    uncataloguedPlants.forEach { plant ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF5FF)),
                            border = BorderStroke(1.dp, Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(plant.name, fontWeight = FontWeight.SemiBold)
                                    if (plant.variety.isNotBlank()) Text("Soi: ${plant.variety}")
                                }
                                TextButton(onClick = {
                                    catalogingCategory = when (plant.name.trim()) {
                                        "Viță-de-vie" -> "Viță-de-vie"
                                        "Căpșuni" -> "Căpșuni"
                                        else -> categories.firstOrNull()?.name ?: "Legume"
                                    }
                                    cataloging = plant
                                }) {
                                    Text("Cataloghează")
                                }
                            }
                        }
                    }
                }
                HorizontalDivider()
                Text("Alege categoria catalogului:", fontWeight = FontWeight.SemiBold)
                categoryNames.forEach { category ->
                    if (category == selectedCategory) {
                        Button(onClick = { selectedCategory = category }, modifier = Modifier.fillMaxWidth()) {
                            Text(category)
                        }
                    } else {
                        OutlinedButton(onClick = { selectedCategory = category }, modifier = Modifier.fillMaxWidth()) {
                            Text(category)
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { addingCategory = true },
                        modifier = Modifier.weight(1f)
                    ) { Text("+ Categorie") }

                    val selectedCategoryItem = categories.firstOrNull { it.name == selectedCategory }
                    OutlinedButton(
                        onClick = { selectedCategoryItem?.let { editingCategory = it } },
                        enabled = selectedCategoryItem != null,
                        modifier = Modifier.weight(1f)
                    ) { Text("Redenumește") }
                }

                val selectedCategoryItem = categories.firstOrNull { it.name == selectedCategory }
                val categoryInUse = selectedCategoryItem?.let { selected ->
                    catalog.any { it.category == selected.name } ||
                    areas.any { it.type == selected.name }
                } ?: true

                OutlinedButton(
                    onClick = { selectedCategoryItem?.let { deletingCategory = it } },
                    enabled = selectedCategoryItem != null && !categoryInUse,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) { Text("Șterge categoria selectată") }

                if (categoryInUse) {
                    Text(
                        "Categoria nu poate fi ștearsă cât timp conține plante în catalog sau este folosită de o zonă.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                HorizontalDivider()
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("${visibleItems.size} elemente în $selectedCategory", fontWeight = FontWeight.SemiBold)
                    val scope = rememberCoroutineScope()
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                visibleItems.forEach { itm ->
                                    val enriched = ro.gradinamea.advisor.PlantInfoService.fetchAndEnrichCatalogItem(itm)
                                    onUpdate(enriched)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF1769AA)),
                        border = BorderStroke(1.dp, Color(0xFF7DB7EA))
                    ) {
                        Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Actualizează tot online", style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (visibleItems.isEmpty()) Text("Nu există elemente în această categorie.")
                visibleItems.forEach { item ->
                    val scope = rememberCoroutineScope()
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF5FF)),
                        border = BorderStroke(1.dp, Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(item.name + item.variety.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            if (item.scientificName.isNotBlank()) Text("Denumire științifică: ${item.scientificName}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            if (item.botanicalFamily.isNotBlank()) Text("Familie botanică: ${item.botanicalFamily}", style = MaterialTheme.typography.bodySmall)
                            if (item.sowingWindow.isNotBlank()) Text("Semănat / Răsadniță: ${item.sowingWindow}", style = MaterialTheme.typography.bodySmall)
                            if (item.germinationTemp.isNotBlank()) Text("Temp. germinare: ${item.germinationTemp} · Adâncime: ${item.sowingDepthCm} cm · Răsărire: ${item.emergenceDays}", style = MaterialTheme.typography.bodySmall)
                            if (item.outdoorPlantingWindow.isNotBlank()) Text("Plantare în teren: ${item.outdoorPlantingWindow} (Vârstă răsad: ${item.seedlingAgeDays})", style = MaterialTheme.typography.bodySmall)
                            if (item.sunRequirement.isNotBlank() || item.waterRequirement.isNotBlank()) Text("Cerințe: Soare (${item.sunRequirement}) · Apă (${item.waterRequirement})", style = MaterialTheme.typography.bodySmall)
                            if (item.companionPlants.isNotBlank()) Text("Plante compatibile: ${item.companionPlants}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF0F5132))
                            if (item.incompatiblePlants.isNotBlank()) Text("Incompatibile: ${item.incompatiblePlants}", style = MaterialTheme.typography.bodySmall, color = Color(0xFFC5221F))
                            if (item.commonPests.isNotBlank()) Text("Dăunători frecvenți: ${item.commonPests}", style = MaterialTheme.typography.bodySmall)

                            Text("Sursă: ${item.infoSource} [${item.verificationStatus}]", style = MaterialTheme.typography.labelSmall, color = Color.Gray)

                            Column(
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            val enriched = ro.gradinamea.advisor.PlantInfoService.fetchAndEnrichCatalogItem(item)
                                            onUpdate(enriched)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Actualizează Online", style = MaterialTheme.typography.labelSmall)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { editing = item },
                                        modifier = Modifier.weight(1f).height(36.dp)
                                    ) {
                                        Text("Editează", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = { deleting = item },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                        modifier = Modifier.weight(1f).height(36.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Șterge", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
                Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Add, null)
                    Text("Adaugă în categoria selectată")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Închide") } }
    )

    if (addingCategory) {
        EditDialog(
            title = "Categorie nouă",
            labels = listOf("Denumire categorie"),
            required = setOf(0),
            onCancel = { addingCategory = false }
        ) { values ->
            val name = values[0].trim()
            if (name.isNotEmpty()) {
                onAddCategory(name)
                selectedCategory = name
            }
            addingCategory = false
        }
    }

    editingCategory?.let { category ->
        EditDialog(
            title = "Redenumește categoria",
            labels = listOf("Denumire categorie"),
            initial = listOf(category.name),
            required = setOf(0),
            onCancel = { editingCategory = null }
        ) { values ->
            val name = values[0].trim()
            if (name.isNotEmpty()) {
                onRenameCategory(category, name)
                selectedCategory = name
            }
            editingCategory = null
        }
    }

    deletingCategory?.let { category ->
        AlertDialog(
            onDismissRequest = { deletingCategory = null },
            title = { Text("Ștergi categoria?") },
            text = {
                Text("Confirmi ștergerea categoriei „${category.name}”? Nu vor fi șterse plante sau înregistrări.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCategory(category)
                        if (selectedCategory == category.name) {
                            selectedCategory = categoryNames.firstOrNull { it != category.name } ?: ""
                        }
                        deletingCategory = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) { Text("Șterge") }
            },
            dismissButton = {
                TextButton(onClick = { deletingCategory = null }) { Text("Anulează") }
            }
        )
    }

    cataloging?.let { plant ->
        EditDialog(
            title = "Cataloghează planta existentă",
            labels = listOf(
                "Denumire", "Soi", "Familie botanică",
                "Distanță între rânduri (cm)",
                "Distanță între plante (cm)",
                "Margine (cm)"
            ),
            initial = listOf(
                plant.name, plant.variety, "",
                fmt(plant.rowSpacingCm), fmt(plant.plantSpacingCm),
                fmt(plant.edgeMarginCm)
            ),
            required = setOf(0, 3, 4, 5),
            numbers = setOf(3, 4, 5),
            positiveNumbers = setOf(3, 4),
            nonNegativeNumbers = setOf(5),
            canSave = catalogingCategory in categoryNames,
            extra = {
                Text("Alege categoria:", fontWeight = FontWeight.SemiBold)
                categoryNames.forEach { category ->
                    if (category == catalogingCategory) {
                        Button(
                            onClick = { catalogingCategory = category },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(category) }
                    } else {
                        OutlinedButton(
                            onClick = { catalogingCategory = category },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(category) }
                    }
                }
            },
            onCancel = { cataloging = null }
        ) { v ->
            onCatalogPlant(
                plant,
                PlantCatalogItem(
                    category = catalogingCategory,
                    name = v[0].trim(),
                    variety = v[1].trim(),
                    botanicalFamily = v[2].trim(),
                    rowSpacingCm = parseDecimal(v[3]) ?: 0.0,
                    plantSpacingCm = parseDecimal(v[4]) ?: 0.0,
                    edgeMarginCm = parseDecimal(v[5]) ?: 0.0
                )
            )
            cataloging = null
        }
    }

    if (adding) {
        EditDialog(
            title = "Element nou · $selectedCategory",
            labels = listOf("Denumire", "Soi", "Familie botanică", "Distanță între rânduri (cm)", "Distanță între plante (cm)", "Margine (cm)", "Detalii"),
            initial = listOf("", "", "", "", "", "", ""),
            required = setOf(0, 3, 4, 5),
            numbers = setOf(3, 4, 5),
            positiveNumbers = setOf(3, 4),
            nonNegativeNumbers = setOf(5),
            onCancel = { adding = false }
        ) { v ->
            onAdd(PlantCatalogItem(
                category = selectedCategory, name = v[0], variety = v[1],
                botanicalFamily = v[2],
                rowSpacingCm = parseDecimal(v[3]) ?: 0.0,
                plantSpacingCm = parseDecimal(v[4]) ?: 0.0,
                edgeMarginCm = parseDecimal(v[5]) ?: 0.0,
                notes = v[6]
            ))
            adding = false
        }
    }

    editing?.let { item ->
        EditDialog(
            title = "Editează elementul",
            labels = listOf("Denumire", "Soi", "Familie botanică", "Distanță între rânduri (cm)", "Distanță între plante (cm)", "Margine (cm)", "Detalii"),
            initial = listOf(item.name, item.variety, item.botanicalFamily, fmt(item.rowSpacingCm), fmt(item.plantSpacingCm), fmt(item.edgeMarginCm), item.notes),
            required = setOf(0, 3, 4, 5),
            numbers = setOf(3, 4, 5),
            positiveNumbers = setOf(3, 4),
            nonNegativeNumbers = setOf(5),
            onCancel = { editing = null }
        ) { v ->
            onUpdate(item.copy(
                name = v[0], variety = v[1], botanicalFamily = v[2],
                rowSpacingCm = parseDecimal(v[3]) ?: 0.0,
                plantSpacingCm = parseDecimal(v[4]) ?: 0.0,
                edgeMarginCm = parseDecimal(v[5]) ?: 0.0,
                notes = v[6]
            ))
            editing = null
        }
    }

    deleting?.let { item ->
        val isInUse = plants.any { p ->
            p.catalogId == item.id || (p.name.trim().equals(item.name.trim(), ignoreCase = true) && p.variety.trim().equals(item.variety.trim(), ignoreCase = true))
        } || seedlingBatches.any { b ->
            b.catalogId == item.id || (b.crop.trim().equals(item.name.trim(), ignoreCase = true) && b.variety.trim().equals(item.variety.trim(), ignoreCase = true))
        }

        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Ștergi elementul din catalog?") },
            text = { Text("Vrei să ștergi „${item.name}${if (item.variety.isNotBlank()) " – ${item.variety}" else ""}” din categoria ${item.category}?") },
            confirmButton = {
                if (!isInUse) {
                    TextButton(
                        onClick = { onDelete(item); deleting = null },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) { Text("Șterge") }
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(if (isInUse) "Închide" else "Anulează") } }
        )
    }
}


@Composable
private fun WorkDatePickerDialog(
    initialDate: LocalDate,
    tasks: List<WorkTask>,
    onCancel: () -> Unit,
    onConfirm: (LocalDate) -> Unit
) {
    var selectedDate by remember { mutableStateOf(initialDate) }
    var displayedMonth by remember { mutableStateOf(YearMonth.from(initialDate)) }

    val locale = Locale("ro", "RO")
    val weekdays = listOf("Lu", "Ma", "Mi", "Jo", "Vi", "Sâ", "Du")
    val firstDay = displayedMonth.atDay(1).dayOfWeek.value
    val calendarDays: List<LocalDate?> =
        List(firstDay - 1) { null } +
        (1..displayedMonth.lengthOfMonth()).map { displayedMonth.atDay(it) }

    fun available(date: LocalDate): Boolean =
        !OrthodoxCalendar.isRestDay(date)

    val monthName = displayedMonth.month.getDisplayName(TextStyle.FULL, locale)
        .replaceFirstChar { it.uppercase(locale) }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Alege data lucrării") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { displayedMonth = displayedMonth.minusMonths(1) }) {
                        Icon(Icons.Default.ChevronLeft, "Luna precedentă")
                    }
                    Text("$monthName ${displayedMonth.year}", fontWeight = FontWeight.Bold)
                    IconButton(onClick = { displayedMonth = displayedMonth.plusMonths(1) }) {
                        Icon(Icons.Default.ChevronRight, "Luna următoare")
                    }
                }

                Row(Modifier.fillMaxWidth()) {
                    weekdays.forEach { day ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text(day, style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold)
                        }
                    }
                }

                calendarDays.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        week.forEach { date ->
                            Box(
                                Modifier.weight(1f).height(44.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (date != null) {
                                    val enabled = available(date)
                                    Button(
                                        onClick = { selectedDate = date },
                                        enabled = enabled,
                                        modifier = Modifier.size(38.dp),
                                        contentPadding = PaddingValues(0.dp),
                                        colors = if (date == selectedDate)
                                            ButtonDefaults.buttonColors()
                                        else
                                            ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.surface,
                                                contentColor = MaterialTheme.colorScheme.onSurface
                                            )
                                    ) {
                                        Text(date.dayOfMonth.toString())
                                    }
                                }
                            }
                        }
                        repeat(7 - week.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }

                Text(
                    "Data selectată: ${selectedDate.format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))}",
                    fontWeight = FontWeight.Bold
                )

                val warning = OrthodoxCalendar.restDayDescription(selectedDate)
                if (warning != null) {
                    Text(
                        warning,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Text(
                    "Poți programa mai multe lucrări în aceeași zi. Duminicile și sărbătorile ortodoxe sunt indisponibile.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedDate) },
                enabled = available(selectedDate)
            ) {
                Text("Salvează")
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Anulează") }
        }
    )
}

@Composable
private fun TaskScreen(
    modifier: Modifier,
    tasks: List<WorkTask>,
    areaNames: List<String>,
    onAdd: (String, String, String, String) -> Unit,
    onStatus: (WorkTask, String) -> Unit,
    onReschedule: (WorkTask, String) -> Unit,
    onDelete: (WorkTask) -> Unit
) {
    var adding by remember { mutableStateOf(false) }
    var reschedulingTask by remember { mutableStateOf<WorkTask?>(null) }
    var displayedMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf(nextWorkingDay(LocalDate.now())) }

    val locale = Locale("ro", "RO")
    val weekdays = listOf("Lu", "Ma", "Mi", "Jo", "Vi", "Sâ", "Du")
    val firstDay = displayedMonth.atDay(1).dayOfWeek.value
    val calendarDays: List<LocalDate?> =
        List(firstDay - 1) { null } +
        (1..displayedMonth.lengthOfMonth()).map { displayedMonth.atDay(it) }

    val selectedTasks = tasks.filter { it.dueDate == selectedDate.toString() }
    val monthName = displayedMonth.month.getDisplayName(TextStyle.FULL, locale)
        .replaceFirstChar { it.uppercase(locale) }

    Page(modifier) {
        Heading("Calendarul lucrărilor")

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                displayedMonth = displayedMonth.minusMonths(1)
            }) {
                Icon(Icons.Default.ChevronLeft, "Luna precedentă")
            }

            Text(
                "$monthName ${displayedMonth.year}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            IconButton(onClick = {
                displayedMonth = displayedMonth.plusMonths(1)
            }) {
                Icon(Icons.Default.ChevronRight, "Luna următoare")
            }
        }

        TextButton(onClick = {
            displayedMonth = YearMonth.now()
            selectedDate = nextWorkingDay(LocalDate.now())
        }) {
            Text("Astăzi")
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFFE7F3FF)),
            border = BorderStroke(1.dp, Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 5.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(Modifier.fillMaxWidth()) {
                    weekdays.forEach { day ->
                        Box(
                            Modifier.weight(1f).height(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                day,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                calendarDays.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        week.forEach { date ->
                            Box(
                                Modifier.weight(1f).height(58.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (date != null) {
                                    val isSelected = date == selectedDate
                                    val isToday = date == LocalDate.now()
                                    val isFeastDay = OrthodoxCalendar.isRestDay(date)
                                    val hasTasks = tasks.any {
                                        it.dueDate == date.toString()
                                    }

                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        if (isFeastDay) {
                                            TextButton(
                                                onClick = {},
                                                enabled = false,
                                                modifier = Modifier.size(38.dp),
                                                contentPadding = PaddingValues(0.dp)
                                            ) {
                                                Text(
                                                    date.dayOfMonth.toString(),
                                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                                                )
                                            }
                                        } else if (isSelected) {
                                            Button(
                                                onClick = { selectedDate = date },
                                                modifier = Modifier.size(38.dp),
                                                contentPadding = PaddingValues(0.dp)
                                            ) {
                                                Text(date.dayOfMonth.toString())
                                            }
                                        } else {
                                            TextButton(
                                                onClick = { selectedDate = date },
                                                modifier = Modifier.size(38.dp),
                                                contentPadding = PaddingValues(0.dp)
                                            ) {
                                                Text(
                                                    date.dayOfMonth.toString(),
                                                    fontWeight = if (isToday) FontWeight.Bold
                                                        else FontWeight.Normal,
                                                    color = if (isToday)
                                                        MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }

                                        if (hasTasks) {
                                            Text(
                                                "●",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        repeat(7 - week.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        Text(
            selectedDate.format(
                DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", locale)
            ).replaceFirstChar { it.uppercase(locale) },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        OrthodoxCalendar.restDayDescription(selectedDate)?.let { warning ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                border = BorderStroke(1.dp, Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Atenție: $warning. Verifică dacă dorești să programezi o lucrare în această zi.",
                    modifier = Modifier.padding(12.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Button(
            onClick = { adding = true },
            enabled = !OrthodoxCalendar.isRestDay(selectedDate),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Add, null)
            Spacer(Modifier.width(8.dp))
            Text("Adaugă lucrare în această zi")
        }

        if (selectedTasks.isEmpty()) {
            Text("Nu ai lucrări programate pentru această zi.")
        } else {
            selectedTasks.forEach { t ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF5FF)),
                    border = BorderStroke(1.dp, Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(t.title, fontWeight = FontWeight.Bold)
                        Text("${t.areaName} · ${t.priority}")
                        Text("Stare: ${t.status}")
                        if (t.status != "Finalizată") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(onClick = {
                                    reschedulingTask = t
                                }) {
                                    Text("Reprogramează")
                                }

                                TextButton(onClick = {
                                    onStatus(t, "Finalizată")
                                }) {
                                    Text("Finalizează")
                                }
                            }
                        }

                        DeleteButton(
                            t.title,
                            label = "Elimină"
                        ) {
                            onDelete(t)
                        }
                    }
                }
            }
        }
    }

    reschedulingTask?.let { task ->
        WorkDatePickerDialog(
            initialDate = runCatching { LocalDate.parse(task.dueDate) }
                .getOrDefault(LocalDate.now()),
            tasks = tasks,
            onCancel = { reschedulingTask = null }
        ) { selected ->
            onReschedule(task, selected.toString())
            reschedulingTask = null
        }
    }

    if (adding) {
        EditDialog(
            "Lucrare nouă",
            listOf(
                "Lucrare",
                "Data (ZZ-LL-AAAA)",
                "Zonă",
                "Prioritate (Ridicată/Normală/Scăzută)"
            ),
            initial = listOf("", selectedDate.toString(), "", "Normală"),
            required = setOf(0, 1),
            dates = setOf(1),
            blockOrthodoxFeasts = true,
            onCancel = { adding = false }
        ) { v ->
            onAdd(v[0], v[1], v[2], v[3])
            adding = false
        }
    }
}
@Composable private fun JournalScreen(
    modifier: Modifier, notes: List<GardenNote>, harvests: List<Harvest>, irrigation: List<IrrigationEvent>,
    onNote: (String, String) -> Unit, onHarvest: (String, String, Double, String, String) -> Unit, onWater: (String, String, Int) -> Unit,
    onDeleteNote: (GardenNote) -> Unit, onDeleteHarvest: (Harvest) -> Unit, onDeleteWater: (IrrigationEvent) -> Unit
) {
    var dialog by remember { mutableStateOf("") }
    var selectedZoneFilter by remember { mutableStateOf("Toate zonele") }
    var filterMonthOnly by remember { mutableStateOf(false) }

    val currentMonthStr = remember {
        LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"))
    }

    val availableZones = remember(notes, harvests, irrigation) {
        val set = mutableSetOf<String>()
        notes.forEach { if (it.category.isNotBlank() && !it.category.equals("General", ignoreCase = true)) set.add(it.category) }
        harvests.forEach { if (it.areaName.isNotBlank()) set.add(it.areaName) }
        irrigation.forEach { if (it.zone.isNotBlank()) set.add(it.zone) }
        listOf("Toate zonele") + set.sorted()
    }

    val filteredNotes = remember(notes, selectedZoneFilter, filterMonthOnly) {
        notes.filter { note ->
            val zoneOk = selectedZoneFilter == "Toate zonele" || note.category.equals(selectedZoneFilter, ignoreCase = true)
            val monthOk = !filterMonthOnly || note.date.startsWith(currentMonthStr)
            zoneOk && monthOk
        }
    }

    val filteredHarvests = remember(harvests, selectedZoneFilter, filterMonthOnly) {
        harvests.filter { h ->
            val zoneOk = selectedZoneFilter == "Toate zonele" || h.areaName.equals(selectedZoneFilter, ignoreCase = true)
            val monthOk = !filterMonthOnly || h.date.startsWith(currentMonthStr)
            zoneOk && monthOk
        }
    }

    val filteredIrrigation = remember(irrigation, selectedZoneFilter, filterMonthOnly) {
        irrigation.filter { i ->
            val zoneOk = selectedZoneFilter == "Toate zonele" || i.zone.equals(selectedZoneFilter, ignoreCase = true)
            val monthOk = !filterMonthOnly || i.dateTime.startsWith(currentMonthStr)
            zoneOk && monthOk
        }
    }

    Page(modifier) {
        Heading("Jurnalul grădinii")
        Text("Înregistrează lucrări, observații, udări și recolte.")

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
                onClick = { dialog = "Notă" },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1677E8),
                    contentColor = Color.White
                )
            ) { Text("Notă") }
            OutlinedButton(
                onClick = { dialog = "Recoltă" },
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color(0xFFEAF5FF),
                    contentColor = Color(0xFF1769AA)
                ),
                border = BorderStroke(1.dp, Color(0xFF7DB7EA))
            ) { Text("Recoltă") }
            OutlinedButton(
                onClick = { dialog = "Udare" },
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color(0xFFEAF5FF),
                    contentColor = Color(0xFF1769AA)
                ),
                border = BorderStroke(1.dp, Color(0xFF7DB7EA))
            ) { Text("Udare") }
        }

        val context = LocalContext.current
        OutlinedButton(
            onClick = {
                showLocalNotification(
                    context,
                    "🔔 Memento Grădină",
                    "Este momentul să verifici udarea și starea culturilor în grădină!"
                )
                Toast.makeText(context, "Notificare locală trimisă cu succes!", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFFEAF5FF), contentColor = Color(0xFF1769AA)),
            border = BorderStroke(1.dp, Color(0xFF7DB7EA))
        ) {
            Icon(Icons.Default.Notifications, null)
            Spacer(Modifier.width(8.dp))
            Text("Trimite memento notificare locală")
        }

        // --- BARA DE FILTRARE ---
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFFF5F7FA)),
            border = BorderStroke(1.dp, Color(0xFFD0D7DE)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("🔍 Filtrează jurnalul", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = filterMonthOnly,
                        onClick = { filterMonthOnly = !filterMonthOnly },
                        label = { Text("Luna curentă") }
                    )
                    availableZones.forEach { zone ->
                        FilterChip(
                            selected = selectedZoneFilter == zone,
                            onClick = { selectedZoneFilter = zone },
                            label = { Text(zone) }
                        )
                    }
                }
            }
        }

        // --- STATISTICI RECOLTĂ ---
        if (filteredHarvests.isNotEmpty()) {
            val summary = remember(filteredHarvests) {
                filteredHarvests.groupBy { it.crop to it.unit }
                    .mapValues { entry -> entry.value.sumOf { it.quantity } }
            }
            val maxQtyPerUnit = remember(summary) {
                summary.entries.groupBy { it.key.second }
                    .mapValues { entry -> entry.value.maxOfOrNull { it.value } ?: 1.0 }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE7F3FF)),
                border = BorderStroke(1.dp, Color(0xFF7DB7EA)),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("📊 Sumar & Statistici Recoltă", fontWeight = FontWeight.Bold, color = Color(0xFF1769AA), style = MaterialTheme.typography.titleMedium)
                    Text("Total recolte înregistrate: ${filteredHarvests.size} (pe ${summary.size} culturi)", style = MaterialTheme.typography.bodySmall, color = Color(0xFF0F4C81))
                    
                    summary.forEach { (key, totalQty) ->
                        val (crop, unit) = key
                        val maxForUnit = maxQtyPerUnit[unit] ?: 1.0
                        val progress = (totalQty / maxForUnit).toFloat().coerceIn(0.05f, 1f)

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(crop, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                Text("${fmt(totalQty)} $unit", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF1769AA))
                            }
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth().height(8.dp),
                                color = Color(0xFF1976D2),
                                trackColor = Color(0xFFBBDEFB)
                            )
                        }
                    }
                }
            }
        }

        // --- STATISTICI UDARE ---
        if (filteredIrrigation.isNotEmpty()) {
            val totalMinutes = remember(filteredIrrigation) { filteredIrrigation.sumOf { it.durationMinutes } }
            val zoneBreakdown = remember(filteredIrrigation) {
                filteredIrrigation.groupBy { it.zone.ifBlank { "Nespecificată" } }
                    .mapValues { entry -> entry.value.sumOf { it.durationMinutes } }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9)),
                border = BorderStroke(1.dp, Color(0xFFA5D6A7)),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("💧 Statistici Udare", fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32), style = MaterialTheme.typography.titleMedium)
                    val hoursStr = if (totalMinutes >= 60) " (${fmt(totalMinutes / 60.0)} ore)" else ""
                    Text("• Durată totală de udare: $totalMinutes minute$hoursStr în ${filteredIrrigation.size} sesiuni", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    
                    Text("Defalcare pe zone:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, color = Color(0xFF1B5E20))
                    zoneBreakdown.forEach { (zone, mins) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("• $zone", style = MaterialTheme.typography.bodySmall)
                            Text("$mins min", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                        }
                    }
                }
            }
        }

        // --- OBSERVAȚII ---
        Text("Observații", fontWeight = FontWeight.Bold)
        if (filteredNotes.isEmpty()) {
            Text("Nu există observații ${if (selectedZoneFilter != "Toate zonele" || filterMonthOnly) "pentru filtrul selectat." else "."}", style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
        } else {
            filteredNotes.forEach { n -> InfoCard("${n.date} · ${n.category}", n.text, { onDeleteNote(n) }) }
        }

        // --- RECOLTE ---
        Text("Recolte", fontWeight = FontWeight.Bold)
        if (filteredHarvests.isEmpty()) {
            Text("Nu există recolte înregistrate ${if (selectedZoneFilter != "Toate zonele" || filterMonthOnly) "pentru filtrul selectat." else "."}", style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
        } else {
            filteredHarvests.forEach { h -> InfoCard("${h.crop} · ${h.date}", "${fmt(h.quantity)} ${h.unit} · ${h.areaName.ifBlank { "Zonă nespecificată" }}", { onDeleteHarvest(h) }) }
        }

        // --- UDĂRI ---
        Text("Udări", fontWeight = FontWeight.Bold)
        if (filteredIrrigation.isEmpty()) {
            Text("Nu există udări înregistrate ${if (selectedZoneFilter != "Toate zonele" || filterMonthOnly) "pentru filtrul selectat." else "."}", style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
        } else {
            filteredIrrigation.forEach { w -> InfoCard("${w.zone.ifBlank { "Zonă nespecificată" }} · ${w.dateTime}", "${w.durationMinutes} minute · ${w.source.ifBlank { "Irigare" }}", { onDeleteWater(w) }) }
        }
    }
    when (dialog) {
        "Notă" -> EditDialog("Notă în jurnal", listOf("Categorie", "Observație"), required = setOf(1), onCancel = { dialog = "" }) { onNote(it[0].ifBlank { "General" }, it[1]); dialog = "" }
        "Recoltă" -> EditDialog("Recoltă", listOf("Cultură", "Data (ZZ-LL-AAAA)", "Cantitate", "Unitate (kg/buc)", "Zonă"),
            initial = listOf("", today(), "", "kg", ""), required = setOf(0, 1, 2), dates = setOf(1), numbers = setOf(2), blockOrthodoxFeasts = true, onCancel = { dialog = "" }) {
            onHarvest(it[0], it[1], parseDecimal(it[2]) ?: 0.0, it[3], it[4]); dialog = ""
        }
        "Udare" -> EditDialog(
            "Udare",
            listOf("Zonă", "Data (ZZ-LL-AAAA)", "Ora (HH:MM)", "Durată minute"),
            initial = listOf("", today(), LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm")), ""),
            required = setOf(0, 1, 2, 3),
            dates = setOf(1),
            numbers = setOf(3),
            onCancel = { dialog = "" }
        ) {
            onWater(
                it[0],
                "${toStorageDate(it[1])} ${it[2]}",
                parseDecimal(it[3])?.toInt() ?: 0
            )
            dialog = ""
        }
    }
}

@Composable private fun InventoryScreen(
    modifier: Modifier,
    seeds: List<SeedLot>,
    plants: List<GardenPlant>,
    onAddSeed: (String, String, String, String) -> Unit,
    onDeleteSeed: (SeedLot) -> Unit,
    onUpdateSeed: (SeedLot) -> Unit
) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SeedLot?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("Toate") }

    val currentYear = remember { LocalDate.now().year }

    val expiredOrNearExpiryCount = remember(seeds, currentYear) {
        seeds.count { it.expiryYear != null && it.expiryYear <= currentYear }
    }
    val outOfStockCount = remember(seeds) {
        seeds.count { it.remainingQuantity.isBlank() || it.remainingQuantity.trim().startsWith("0") }
    }

    val filteredSeeds = remember(seeds, searchQuery, selectedFilter, currentYear) {
        seeds.filter { seed ->
            val matchesQuery = searchQuery.isBlank() ||
                seed.crop.contains(searchQuery, ignoreCase = true) ||
                seed.variety.contains(searchQuery, ignoreCase = true)

            val matchesFilter = when (selectedFilter) {
                "⚠️ Expiră/Expirat" -> seed.expiryYear != null && seed.expiryYear <= currentYear
                "⚠️ Fără Stoc" -> seed.remainingQuantity.isBlank() || seed.remainingQuantity.trim().startsWith("0")
                "Cumpărate" -> seed.source.contains("cumpăr", ignoreCase = true)
                "Proprii" -> seed.source.contains("propr", ignoreCase = true)
                else -> true
            }

            matchesQuery && matchesFilter
        }
    }

    Page(modifier) {
        Heading("Inventar & Stocuri")
        Text("Gestionarea loturilor de semințe, materialelor și consumabilelor de grădinărit.")

        // --- CARD ALERTE INVENTAR ---
        if (expiredOrNearExpiryCount > 0 || outOfStockCount > 0) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3CD)),
                border = BorderStroke(1.dp, Color(0xFFFFEEBA)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("⚠️ Atenție: Alerte Inventar Semințe", fontWeight = FontWeight.Bold, color = Color(0xFF856404))
                    if (expiredOrNearExpiryCount > 0) {
                        Text("• $expiredOrNearExpiryCount lot(uri) de semințe expiră sau au expirat (anul $currentYear).", style = MaterialTheme.typography.bodySmall, color = Color(0xFF856404))
                    }
                    if (outOfStockCount > 0) {
                        Text("• $outOfStockCount lot(uri) de semințe nu mai au stoc disponibil (0 bucăți/plicuri).", style = MaterialTheme.typography.bodySmall, color = Color(0xFF856404))
                    }
                }
            }
        }

        // --- NECESAR PLANIFICAT VS STOC ---
        if (plants.isNotEmpty()) {
            val plannedCrops = remember(plants) {
                plants.filter { it.role != "Companion" }
                    .groupBy { it.name }
                    .mapValues { entry -> entry.value.sumOf { if (it.plannedCount > 0) it.plannedCount else 1 } }
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE2F7EE)),
                border = BorderStroke(1.dp, Color(0xFFA5D6A7)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("🌱 Necesar Planificat vs. Semințe în Inventar", fontWeight = FontWeight.Bold, color = Color(0xFF0F5132))
                    plannedCrops.forEach { (crop, plannedCount) ->
                        val matchingSeed = seeds.firstOrNull { it.crop.trim().equals(crop.trim(), ignoreCase = true) }
                        val hasStock = matchingSeed != null && !matchingSeed.remainingQuantity.trim().startsWith("0")
                        val stockText = if (matchingSeed != null) {
                            "Stoc disponibil: ${matchingSeed.remainingQuantity}"
                        } else {
                            "⚠️ Fără lot de semințe în inventar"
                        }
                        val statusEmoji = if (hasStock) "✅" else "⚠️"
                        Text("$statusEmoji • $crop: Necesar ~ $plannedCount plante · $stockText", style = MaterialTheme.typography.bodySmall, color = Color(0xFF145C38))
                    }
                }
            }
        }

        // --- SECTIUNEA SEMINTE ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Semințe (${seeds.size} loturi)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Button(
                onClick = { adding = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1677E8),
                    contentColor = Color.White
                )
            ) {
                Icon(Icons.Default.Add, null)
                Text("Adaugă Lot")
            }
        }

        // --- BARA DE CĂUTARE ȘI FILTRARE SEMINȚE ---
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFFF5F7FA)),
            border = BorderStroke(1.dp, Color(0xFFD0D7DE)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("🔍 Caută cultură sau soi...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("Toate", "⚠️ Expiră/Expirat", "⚠️ Fără Stoc", "Cumpărate", "Proprii").forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter) }
                        )
                    }
                }
            }
        }

        if (filteredSeeds.isEmpty()) {
            Text("Nu s-au găsit loturi de semințe ${if (searchQuery.isNotBlank() || selectedFilter != "Toate") "pentru filtrarea selectată." else "înregistrate."}", color = Color.Gray)
        } else {
            filteredSeeds.forEach { seed ->
                val isExpired = seed.expiryYear != null && seed.expiryYear <= currentYear
                val isOutOfStock = seed.remainingQuantity.isBlank() || seed.remainingQuantity.trim().startsWith("0")

                val cardColor = when {
                    isExpired -> Color(0xFFFFEBEE)
                    isOutOfStock -> Color(0xFFFFF8E1)
                    else -> Color(0xFFF8F9FA)
                }

                val borderColor = when {
                    isExpired -> Color(0xFFEF9A9A)
                    isOutOfStock -> Color(0xFFFFE082)
                    else -> Color(0xFFE0E0E0)
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = cardColor),
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${seed.crop} ${seed.variety}".trim(),
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(onClick = { editing = seed }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Edit, contentDescription = "Editează", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteSeed(seed) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "Șterge", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        if (isExpired) {
                            Text("⚠️ EXPIRAT / EXPIRĂ ÎN $currentYear (An expirare: ${seed.expiryYear})", color = Color(0xFFC62828), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                        }
                        if (isOutOfStock) {
                            Text("⚠️ STOC EPUIZAT (0 rămas)", color = Color(0xFFE65100), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                        }

                        Text("• Sursă: ${seed.source.ifBlank { "Nespecificată" }}", style = MaterialTheme.typography.bodySmall)
                        Text("• Cantitate: inițial ${seed.initialQuantity.ifBlank { "-" }} · rămasă ${seed.remainingQuantity.ifBlank { "-" }}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        if (seed.purchaseOrCollectionDate.isNotBlank()) {
                            Text("• Data achiziției/colectării: ${toDisplayDate(seed.purchaseOrCollectionDate)}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (seed.notes.isNotBlank()) {
                            Text("• Observații: ${seed.notes}", style = MaterialTheme.typography.bodySmall, color = Color.DarkGray)
                        }
                    }
                }
            }
        }

        // --- SECTIUNE MATERIALE & CONSUMABILE ---
        Text("Materiale & Consumabile Grădinarit", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFFF0F4F8)),
            border = BorderStroke(1.dp, Color(0xFFD9E2EC)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("📦 Evidență materiale uzuale", fontWeight = FontWeight.Bold, color = Color(0xFF102A43))
                val materialsList = listOf(
                    "Tăvițe alveolare & Ghivece" to "Tăvițe (24, 48, 72, 104, 128 celule) și pahare plastic",
                    "Substrat & Pământ semănat" to "Substrat fin pentru germinare și repicare",
                    "Etichete & Marcaje" to "Etichete din plastic pentru identificare soiuri",
                    "Sistem Irigare & Picurare" to "Bande picurare, robineți, conectori și filtru",
                    "Plasă umbrire & Sârmă" to "Plase de protecție solară și sârmă de palisare",
                    "Compost & Fertilizant Bio" to "Îngrășământ organic, macerat de urzică"
                )
                materialsList.forEach { (category, desc) ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("• $category", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall, color = Color(0xFF243B53))
                        Text(desc, style = MaterialTheme.typography.labelSmall, color = Color(0xFF486581))
                    }
                }
            }
        }
    }

    if (adding) {
        EditDialog(
            "Lot de semințe",
            listOf("Cultură", "Soi", "Sursă (cumpărate/proprii)", "Cantitate"),
            required = setOf(0),
            onCancel = { adding = false }
        ) {
            onAddSeed(it[0], it[1], it[2], it[3])
            adding = false
        }
    }

    editing?.let { seed ->
        EditDialog(
            title = "Editează lotul de semințe",
            labels = listOf(
                "Cultură",
                "Soi",
                "Sursă (cumpărate/proprii)",
                "Data achiziției/colectării (AAAA-LL-ZZ)",
                "Anul expirării",
                "Cantitate inițială",
                "Cantitate rămasă",
                "Observații"
            ),
            initial = listOf(
                seed.crop,
                seed.variety,
                seed.source,
                seed.purchaseOrCollectionDate,
                seed.expiryYear?.toString() ?: "",
                seed.initialQuantity,
                seed.remainingQuantity,
                seed.notes
            ),
            required = setOf(0),
            numbers = setOf(4),
            integerNumbers = setOf(4),
            onCancel = { editing = null },
            onSave = { values ->
                onUpdateSeed(
                    seed.copy(
                        crop = values[0].trim(),
                        variety = values[1].trim(),
                        source = values[2].trim(),
                        purchaseOrCollectionDate = toStorageDate(values[3].trim()),
                        expiryYear = values[4].trim().toIntOrNull(),
                        initialQuantity = values[5].trim(),
                        remainingQuantity = values[6].trim(),
                        notes = values[7].trim()
                    )
                )
                editing = null
            }
        )
    }
}

@Composable private fun EditDialog(
    title: String, labels: List<String>,
    initial: List<String> = emptyList(), required: Set<Int> = emptySet(),
    dates: Set<Int> = emptySet(), numbers: Set<Int> = emptySet(),
    positiveNumbers: Set<Int> = emptySet(),
    nonNegativeNumbers: Set<Int> = emptySet(),
    integerNumbers: Set<Int> = emptySet(),
    canSave: Boolean = true,
    blockOrthodoxFeasts: Boolean = false,
    extra: @Composable ColumnScope.() -> Unit = {},
    onCancel: () -> Unit = {},
    onSave: (List<String>) -> Unit
) {
    val values = remember(title, initial) {
        mutableStateListOf<String>().apply {
            labels.indices.forEach { i ->
                val value = initial.getOrElse(i) { "" }
                add(if (i in dates) toDisplayDate(value) else value)
            }
        }
    }
    var datePickerIndex by remember(title, initial) {
        mutableStateOf(dates.firstOrNull())
    }

    fun fieldOk(i: Int): Boolean {
        val v = values[i].trim()
        return when {
            v.isEmpty() -> i !in required
            i in dates -> runCatching {
                val parsedDate = LocalDate.parse(v, inputDateFormatter)
                !blockOrthodoxFeasts || !OrthodoxCalendar.isRestDay(parsedDate)
            }.getOrDefault(false)
            i in numbers -> {
                val number = parseDecimal(v)
                number != null &&
                    (i !in integerNumbers || number % 1.0 == 0.0) &&
                    when {
                    i in positiveNumbers -> number > 0
                    i in nonNegativeNumbers -> number >= 0
                    else -> true
                }
            }
            else -> true
        }
    }

    val allOk = canSave && labels.indices.all { fieldOk(it) }

    AlertDialog(
        onDismissRequest = {},
        title = { Text(title) },
        text = {
            Column(
                Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                labels.forEachIndexed { i, label ->
                    if (i in dates) {
                        Text(
                            "$label: ${values[i].ifBlank { "Neselectată" }}",
                            modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    } else {
                        OutlinedTextField(
                            value = values[i],
                            onValueChange = { values[i] = it },
                            label = { Text(label) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            isError = values[i].isNotBlank() && !fieldOk(i),
                            keyboardOptions = if (i in numbers)
                                KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            else KeyboardOptions.Default
                        )
                    }
                    if (i in dates && blockOrthodoxFeasts && values[i].isNotBlank()) {
                        val warning = runCatching {
                            OrthodoxCalendar.restDayDescription(
                                LocalDate.parse(values[i].trim(), inputDateFormatter)
                            )
                        }.getOrNull()
                        if (warning != null) {
                            Text(
                                "Data nu este disponibilă: $warning.",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                extra()
            }
        },
        confirmButton = {
            TextButton(
                enabled = allOk,
                onClick = {
                    onSave(values.mapIndexed { i, value ->
                        if (i in dates) toStorageDate(value.trim()) else value.trim()
                    })
                }
            ) { Text("Salvează") }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Anulează") }
        }
    )

    datePickerIndex?.let { index ->
        val initialDate = runCatching {
            LocalDate.parse(values[index], inputDateFormatter)
        }.getOrNull()

        CalendarDatePickerDialog(
            initialDate = initialDate,
            blockRestDays = blockOrthodoxFeasts,
            onCancel = { datePickerIndex = null },
            onSelect = { date ->
                values[index] = date.format(inputDateFormatter)
                datePickerIndex = null
            }
        )
    }
}

@Composable
private fun CalendarDatePickerDialog(
    initialDate: LocalDate?,
    blockRestDays: Boolean,
    onCancel: () -> Unit,
    onSelect: (LocalDate) -> Unit
) {
    val locale = Locale("ro", "RO")
    var displayedMonth by remember(initialDate) {
        mutableStateOf(YearMonth.from(initialDate ?: LocalDate.now()))
    }
    var selectedDate by remember(initialDate, blockRestDays) {
        mutableStateOf(
            initialDate?.takeUnless {
                blockRestDays && OrthodoxCalendar.isRestDay(it)
            }
        )
    }

    val firstDay = displayedMonth.atDay(1).dayOfWeek.value
    val days = List(firstDay - 1) { null } +
        (1..displayedMonth.lengthOfMonth()).map { displayedMonth.atDay(it) }
    val weeks = days.chunked(7).map { week ->
        week + List(7 - week.size) { null }
    }
    val restDaysInDisplayedMonth = remember(displayedMonth, blockRestDays) {
        if (!blockRestDays) {
            emptyList()
        } else {
            (1..displayedMonth.lengthOfMonth()).mapNotNull { day ->
                val date = displayedMonth.atDay(day)
                if (OrthodoxCalendar.isRestDay(date)) {
                    date to (OrthodoxCalendar.restDayDescription(date) ?: "Zi de repaus")
                } else {
                    null
                }
            }
        }
    }


    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Alege data") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { displayedMonth = displayedMonth.minusMonths(1) }) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Luna precedentă")
                    }
                    Text(
                        displayedMonth.format(
                            DateTimeFormatter.ofPattern("MMMM yyyy", locale)
                        ).replaceFirstChar { it.titlecase(locale) },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = { displayedMonth = displayedMonth.plusMonths(1) }) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Luna următoare")
                    }
                }

                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("Lu", "Ma", "Mi", "Jo", "Vi", "Sâ", "Du").forEach { day ->
                        Box(
                            Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(day, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                weeks.forEach { week ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        week.forEach { date ->
                            Box(
                                Modifier.weight(1f).height(42.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (date != null) {
                                    val disabled = blockRestDays &&
                                        OrthodoxCalendar.isRestDay(date)
                                    val selected = date == selectedDate

                                    if (selected) {
                                        Button(
                                            onClick = { selectedDate = date },
                                            enabled = !disabled,
                                            modifier = Modifier.size(38.dp),
                                            contentPadding = PaddingValues(0.dp)
                                        ) {
                                            Text(date.dayOfMonth.toString())
                                        }
                                    } else {
                                        TextButton(
                                            onClick = { selectedDate = date },
                                            enabled = !disabled,
                                            modifier = Modifier.size(38.dp),
                                            contentPadding = PaddingValues(0.dp)
                                        ) {
                                            Text(date.dayOfMonth.toString())
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (blockRestDays) {
                    Text(
                        "Duminicile și sărbătorile ortodoxe sunt indisponibile.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    if (restDaysInDisplayedMonth.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "Zile de repaus în luna afișată:",
                                fontWeight = FontWeight.SemiBold
                            )
                            restDaysInDisplayedMonth.forEach { (date, description) ->
                                Text(
                                    "${date.format(inputDateFormatter)} · $description",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selectedDate != null,
                onClick = { selectedDate?.let(onSelect) }
            ) { Text("Salvează") }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Anulează") }
        }
    )
}
