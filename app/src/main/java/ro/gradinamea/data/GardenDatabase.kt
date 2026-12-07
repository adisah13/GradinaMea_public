package ro.gradinamea.data

import android.content.Context
import androidx.room.*
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "garden_areas")
data class GardenArea(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val areaSquareMeters: Double,
    val type: String,
    val notes: String = "",
    val lengthMeters: Double? = null,
    val widthMeters: Double? = null
)

@Entity(tableName = "plants")
data class GardenPlant(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val areaId: Long?,
    val name: String,
    val variety: String = "",
    val botanicalFamily: String = "",
    val sowingDate: String = "",
    val plantingDate: String = "",
    val status: String = "Planificată",
    val notes: String = "",
    val catalogId: Long? = null,
    val role: String = "Principală",
    @ColumnInfo(defaultValue = "0") val plannedCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val plantedCount: Int = 0,
    @ColumnInfo(defaultValue = "1") val rowCount: Int = 1,
    @ColumnInfo(defaultValue = "'LUNGIME'") val rowOrientation: String = "LUNGIME",
    @ColumnInfo(defaultValue = "'DREPT'") val plantingPattern: String = "DREPT",
    @ColumnInfo(defaultValue = "0.0") val rowSpacingCm: Double = 0.0,
    @ColumnInfo(defaultValue = "0.0") val plantSpacingCm: Double = 0.0,
    @ColumnInfo(defaultValue = "0.0") val edgeMarginCm: Double = 0.0
)

@Entity(
    tableName = "plant_positions",
    foreignKeys = [
        ForeignKey(
            entity = GardenPlant::class,
            parentColumns = ["id"],
            childColumns = ["plantId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["plantId", "rowIndex", "plantIndex"], unique = true)
    ]
)
data class PlantPosition(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val plantId: Long,
    val rowIndex: Int,
    val plantIndex: Int,
    val xCm: Double,
    val yCm: Double,
    val occupancy: String = "PLANIFICAT"
)

@Entity(tableName = "plant_catalog")
data class PlantCatalogItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val name: String,
    val variety: String = "",
    val botanicalFamily: String = "",
    val rowSpacingCm: Double = 0.0,
    val plantSpacingCm: Double = 0.0,
    val edgeMarginCm: Double = 0.0,
    val notes: String = "",
    val scientificName: String = "",
    val sowingWindow: String = "",
    val germinationTemp: String = "",
    val sowingDepthCm: Double = 0.0,
    val emergenceDays: String = "",
    val seedlingAgeDays: String = "",
    val outdoorPlantingWindow: String = "",
    val sunRequirement: String = "",
    val waterRequirement: String = "",
    val daysToHarvest: String = "",
    val companionPlants: String = "",
    val incompatiblePlants: String = "",
    val commonPests: String = "",
    val infoSource: String = "Manual Utilizator",
    val verificationStatus: String = "CONFIRMAT"
)

@Entity(tableName = "companion_rules")
data class CompanionRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mainPlantId: Long,
    val companionPlantId: Long,
    val notes: String = ""
)


@Entity(
    tableName = "plant_compatibility",
    indices = [Index(value = ["plantAId", "plantBId"], unique = true)]
)
data class PlantCompatibility(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val plantAId: Long,
    val plantBId: Long,
    val compatibility: String,
    val notes: String = ""
)

@Entity(tableName = "work_tasks")
data class WorkTask(@PrimaryKey(autoGenerate = true) val id: Long = 0, val title: String, val dueDate: String, val areaName: String = "", val status: String = "Planificată", val priority: String = "Normală", val notes: String = "")

@Entity(tableName = "harvests")
data class Harvest(@PrimaryKey(autoGenerate = true) val id: Long = 0, val crop: String, val variety: String = "", val date: String, val quantity: Double, val unit: String, val areaName: String = "", val notes: String = "")

@Entity(tableName = "seed_lots")
data class SeedLot(@PrimaryKey(autoGenerate = true) val id: Long = 0, val crop: String, val variety: String = "", val source: String = "", val purchaseOrCollectionDate: String = "", val expiryYear: Int? = null, val initialQuantity: String = "", val remainingQuantity: String = "", val notes: String = "")


@Entity(
    tableName = "seedling_batches",
    indices = [Index(value = ["catalogId"])]
)
data class SeedlingBatch(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val catalogId: Long?,
    val crop: String,
    val variety: String,
    val botanicalFamily: String,
    val sourceType: String,
    val sowingDate: String,
    val purchaseDate: String,
    val initialQuantity: Int,
    val emergedQuantity: Int,
    val lostQuantity: Int,
    val availableQuantity: Int,
    val notes: String
)

@Entity(
    tableName = "seedling_transfers",
    foreignKeys = [
        ForeignKey(
            entity = SeedlingBatch::class,
            parentColumns = ["id"],
            childColumns = ["batchId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["batchId"]), Index(value = ["plantId"])]
)
data class SeedlingTransfer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val batchId: Long,
    val plantId: Long,
    val areaId: Long,
    val crop: String,
    val variety: String,
    val areaName: String,
    val quantity: Int,
    val plantingDate: String
)

@Entity(tableName = "irrigation_events")
data class IrrigationEvent(@PrimaryKey(autoGenerate = true) val id: Long = 0, val zone: String, val dateTime: String, val durationMinutes: Int, val source: String = "Manuală", val notes: String = "")

@Entity(tableName = "garden_notes")
data class GardenNote(@PrimaryKey(autoGenerate = true) val id: Long = 0, val date: String, val category: String, val text: String)

@Entity(tableName = "plant_categories")
data class PlantCategory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sortOrder: Int = 0
)


@Entity(
    tableName = "area_rows",
    foreignKeys = [
        ForeignKey(
            entity = GardenArea::class,
            parentColumns = ["id"],
            childColumns = ["areaId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["areaId", "rowNumber"], unique = true)
    ]
)
data class AreaRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val areaId: Long,
    val rowNumber: Int,
    val startXCm: Double,
    val startYCm: Double,
    val orientationDegrees: Double,
    val lengthCm: Double,
    val plantSpacingCm: Double,
    val slotCount: Int
)

@Entity(
    tableName = "area_row_assignments",
    foreignKeys = [
        ForeignKey(
            entity = AreaRow::class,
            parentColumns = ["id"],
            childColumns = ["rowId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = GardenPlant::class,
            parentColumns = ["id"],
            childColumns = ["plantId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["rowId", "slotIndex"], unique = true),
        Index(value = ["plantId"], unique = true)
    ]
)
data class AreaRowAssignment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rowId: Long,
    val slotIndex: Int,
    val plantId: Long
)

@Dao
interface GardenDao {
    @Query("SELECT * FROM garden_areas ORDER BY id") fun areas(): Flow<List<GardenArea>>
    @Query("SELECT * FROM plants ORDER BY name") fun plants(): Flow<List<GardenPlant>>
    @Query("SELECT * FROM plants") suspend fun allPlantsOnce(): List<GardenPlant>
    @Query("SELECT * FROM area_rows ORDER BY areaId, rowNumber")
    fun areaRows(): Flow<List<AreaRow>>

    @Query("SELECT * FROM area_row_assignments ORDER BY rowId, slotIndex")
    fun areaRowAssignments(): Flow<List<AreaRowAssignment>>

    @Insert suspend fun insertAreaRow(item: AreaRow): Long
    @Insert suspend fun insertAreaRows(items: List<AreaRow>)
    @Update suspend fun updateAreaRow(item: AreaRow)
    @Delete suspend fun deleteAreaRow(item: AreaRow)

    @Insert suspend fun insertAreaRowAssignment(item: AreaRowAssignment): Long
    @Query("DELETE FROM area_row_assignments WHERE plantId = :plantId")
    suspend fun clearAreaRowAssignmentForPlant(plantId: Long)

    @Query("SELECT * FROM area_rows WHERE id = :rowId LIMIT 1")
    suspend fun areaRowById(rowId: Long): AreaRow?

    @Query("SELECT * FROM area_rows WHERE areaId = :areaId ORDER BY rowNumber")
    suspend fun areaRowsOnce(areaId: Long): List<AreaRow>

    @Query("SELECT * FROM area_row_assignments WHERE plantId = :plantId LIMIT 1")
    suspend fun assignmentForPlant(plantId: Long): AreaRowAssignment?

    @Query("SELECT * FROM area_row_assignments WHERE rowId = :rowId AND slotIndex = :slotIndex LIMIT 1")
    suspend fun assignmentForSlot(rowId: Long, slotIndex: Int): AreaRowAssignment?

    @Query("SELECT * FROM area_row_assignments WHERE rowId IN (SELECT id FROM area_rows WHERE areaId = :areaId)")
    suspend fun assignmentsForArea(areaId: Long): List<AreaRowAssignment>

    @Query("SELECT * FROM plants WHERE areaId = :areaId ORDER BY name, variety, id")
    suspend fun plantsForArea(areaId: Long): List<GardenPlant>

    @Query("DELETE FROM area_row_assignments WHERE rowId = :rowId")
    suspend fun clearAssignmentsForRow(rowId: Long)

    @Query("DELETE FROM area_rows WHERE areaId = :areaId")
    suspend fun deleteRowsForArea(areaId: Long)

    @Query("SELECT * FROM plant_positions ORDER BY plantId, rowIndex, plantIndex")
    fun plantPositions(): Flow<List<PlantPosition>>
    @Query("SELECT * FROM plant_positions")
    suspend fun allPlantPositionsOnce(): List<PlantPosition>
    @Query("SELECT * FROM plant_positions WHERE plantId = :plantId ORDER BY rowIndex, plantIndex")
    suspend fun positionsForPlant(plantId: Long): List<PlantPosition>
    @Insert suspend fun insertPlantPosition(item: PlantPosition): Long
    @Insert suspend fun insertPlantPositions(items: List<PlantPosition>)
    @Update suspend fun updatePlantPosition(item: PlantPosition)
    @Query("UPDATE plant_positions SET occupancy = 'ELIBERAT' WHERE id = :positionId")
    suspend fun releasePlantPosition(positionId: Long)
    @Query("UPDATE plant_positions SET occupancy = 'ELIBERAT' WHERE plantId = :plantId AND rowIndex = :rowIndex")
    suspend fun releasePlantRow(plantId: Long, rowIndex: Int)

    @Query("UPDATE plant_positions SET occupancy = 'ELIBERAT' WHERE plantId = :plantId")
    suspend fun releaseAllPlantPositions(plantId: Long)

    @Query("SELECT * FROM plant_categories ORDER BY sortOrder, name") fun plantCategories(): Flow<List<PlantCategory>>
    @Query("SELECT COUNT(*) FROM plant_categories") suspend fun plantCategoryCount(): Int
    @Query("SELECT COUNT(*) FROM plant_catalog WHERE category = :name") suspend fun catalogCountForCategory(name: String): Int
    @Query("SELECT COUNT(*) FROM garden_areas WHERE type = :name") suspend fun areaCountForCategory(name: String): Int
    @Query("SELECT COUNT(*) FROM plant_categories WHERE name = :name COLLATE NOCASE") suspend fun plantCategoryNameCount(name: String): Int
    @Query("UPDATE plant_catalog SET category = :newName WHERE category = :oldName") suspend fun renameCatalogCategory(oldName: String, newName: String)
    @Query("UPDATE garden_areas SET type = :newName WHERE type = :oldName") suspend fun renameAreaCategory(oldName: String, newName: String)
    @Query("SELECT * FROM plant_catalog ORDER BY category, name, variety") fun catalog(): Flow<List<PlantCatalogItem>>
    @Query("SELECT * FROM plant_catalog") suspend fun allCatalogItemsOnce(): List<PlantCatalogItem>
    @Query("SELECT COUNT(*) FROM plant_catalog WHERE category = :category AND name = :name AND variety = :variety") suspend fun catalogItemCount(category: String, name: String, variety: String): Int
    @Query("SELECT * FROM companion_rules ORDER BY mainPlantId") fun companionRules(): Flow<List<CompanionRule>>
    @Query("SELECT * FROM plant_compatibility ORDER BY plantAId, plantBId") fun plantCompatibilities(): Flow<List<PlantCompatibility>>
    @Query("SELECT * FROM work_tasks ORDER BY dueDate") fun tasks(): Flow<List<WorkTask>>
    @Query("SELECT * FROM harvests ORDER BY date DESC") fun harvests(): Flow<List<Harvest>>
    @Query("SELECT * FROM seed_lots ORDER BY crop") fun seeds(): Flow<List<SeedLot>>
    @Query("SELECT * FROM seedling_batches ORDER BY crop, variety")
    fun seedlingBatches(): Flow<List<SeedlingBatch>>
    @Query("SELECT * FROM seedling_batches WHERE id = :batchId LIMIT 1")
    suspend fun seedlingBatchById(batchId: Long): SeedlingBatch?
    @Query("SELECT * FROM seedling_transfers ORDER BY plantingDate DESC, id DESC")
    fun seedlingTransfers(): Flow<List<SeedlingTransfer>>
    @Query("SELECT * FROM seedling_transfers WHERE batchId = :batchId ORDER BY plantingDate, id")
    suspend fun transfersForBatch(batchId: Long): List<SeedlingTransfer>
    @Query("SELECT * FROM irrigation_events ORDER BY dateTime DESC") fun irrigationEvents(): Flow<List<IrrigationEvent>>
    @Query("SELECT * FROM garden_notes ORDER BY id DESC") fun notes(): Flow<List<GardenNote>>

    @Query("SELECT COUNT(*) FROM garden_areas") suspend fun areaCount(): Int
    @Query("SELECT * FROM garden_areas WHERE name = :name LIMIT 1") suspend fun areaByName(name: String): GardenArea?
    @Query("SELECT * FROM garden_areas WHERE id = :areaId LIMIT 1")
    suspend fun areaById(areaId: Long): GardenArea?
    @Query("SELECT COUNT(*) FROM plants WHERE areaId = :areaId AND name = :name") suspend fun plantCountInArea(areaId: Long, name: String): Int

    @Insert suspend fun insertArea(item: GardenArea): Long
    @Insert suspend fun insertPlant(item: GardenPlant): Long
    @Insert suspend fun insertPlantCategory(item: PlantCategory): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertCatalogItem(item: PlantCatalogItem): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertCompanionRule(item: CompanionRule): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertPlantCompatibility(item: PlantCompatibility): Long
    @Insert suspend fun insertTask(item: WorkTask): Long
    @Insert suspend fun insertHarvest(item: Harvest): Long
    @Insert suspend fun insertSeed(item: SeedLot): Long
    @Update suspend fun updateSeed(item: SeedLot)
    @Insert suspend fun insertSeedlingBatch(item: SeedlingBatch): Long
    @Update suspend fun updateSeedlingBatch(item: SeedlingBatch)
    @Insert suspend fun insertSeedlingTransfer(item: SeedlingTransfer): Long
    @Insert suspend fun insertIrrigation(item: IrrigationEvent): Long
    @Insert suspend fun insertNote(item: GardenNote): Long

    @Update suspend fun updateArea(item: GardenArea)
    @Update suspend fun updatePlant(item: GardenPlant)
    @Update suspend fun updatePlantCategory(item: PlantCategory)
    @Update suspend fun updateCatalogItem(item: PlantCatalogItem)
    @Update suspend fun updateCompanionRule(item: CompanionRule)
    @Update suspend fun updatePlantCompatibility(item: PlantCompatibility)
    @Update suspend fun updateTask(item: WorkTask)

    @Delete suspend fun deleteArea(item: GardenArea)
    @Delete suspend fun deletePlant(item: GardenPlant)
    @Delete suspend fun deletePlantCategory(item: PlantCategory)
    @Delete suspend fun deleteCatalogItem(item: PlantCatalogItem)
    @Delete suspend fun deleteCompanionRule(item: CompanionRule)
    @Delete suspend fun deletePlantCompatibility(item: PlantCompatibility)
    @Delete suspend fun deleteTask(item: WorkTask)
    @Delete suspend fun deleteHarvest(item: Harvest)
    @Delete suspend fun deleteSeed(item: SeedLot)
    @Delete suspend fun deleteIrrigation(item: IrrigationEvent)
    @Delete suspend fun deleteNote(item: GardenNote)

    @Query("DELETE FROM plants WHERE areaId = :areaId") suspend fun deletePlantsOfArea(areaId: Long)
}

@Database(
    entities = [
        GardenArea::class,
        GardenPlant::class,
        PlantPosition::class,
        PlantCatalogItem::class,
        PlantCategory::class,
        CompanionRule::class,
        PlantCompatibility::class,
        WorkTask::class,
        Harvest::class,
        SeedLot::class,
        IrrigationEvent::class,
        GardenNote::class,
        SeedlingBatch::class,
        SeedlingTransfer::class,
        AreaRow::class,
        AreaRowAssignment::class
    ],
    version = 10,
    exportSchema = false
)
abstract class GardenDatabase : RoomDatabase() {
    abstract fun gardenDao(): GardenDao

    companion object {
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE garden_areas ADD COLUMN lengthMeters REAL")
                db.execSQL("ALTER TABLE garden_areas ADD COLUMN widthMeters REAL")

                db.execSQL("ALTER TABLE plants ADD COLUMN catalogId INTEGER")
                db.execSQL("ALTER TABLE plants ADD COLUMN role TEXT NOT NULL DEFAULT 'Principală'")
                db.execSQL("ALTER TABLE plants ADD COLUMN plannedCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE plants ADD COLUMN plantedCount INTEGER NOT NULL DEFAULT 0")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS plant_catalog (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        category TEXT NOT NULL,
                        name TEXT NOT NULL,
                        variety TEXT NOT NULL,
                        botanicalFamily TEXT NOT NULL,
                        rowSpacingCm REAL NOT NULL,
                        plantSpacingCm REAL NOT NULL,
                        edgeMarginCm REAL NOT NULL,
                        notes TEXT NOT NULL
                    )
                """.trimIndent())

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS companion_rules (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        mainPlantId INTEGER NOT NULL,
                        companionPlantId INTEGER NOT NULL,
                        notes TEXT NOT NULL
                    )
                """.trimIndent())
            }
        }


        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS plant_compatibility (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        plantAId INTEGER NOT NULL,
                        plantBId INTEGER NOT NULL,
                        compatibility TEXT NOT NULL,
                        notes TEXT NOT NULL
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE UNIQUE INDEX IF NOT EXISTS
                    index_plant_compatibility_plantAId_plantBId
                    ON plant_compatibility (plantAId, plantBId)
                """.trimIndent())
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS plant_categories (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        sortOrder INTEGER NOT NULL
                    )
                """.trimIndent())

                val categories = listOf(
                    "Legume",
                    "Pomi fructiferi",
                    "Viță-de-vie",
                    "Căpșuni",
                    "Plante companion"
                )
                categories.forEachIndexed { index, name ->
                    db.execSQL(
                        "INSERT INTO plant_categories (name, sortOrder) VALUES (?, ?)",
                        arrayOf(name, index)
                    )
                }
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plants ADD COLUMN rowCount INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE plants ADD COLUMN rowOrientation TEXT NOT NULL DEFAULT 'LUNGIME'")
                db.execSQL("ALTER TABLE plants ADD COLUMN plantingPattern TEXT NOT NULL DEFAULT 'DREPT'")
                db.execSQL("ALTER TABLE plants ADD COLUMN rowSpacingCm REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE plants ADD COLUMN plantSpacingCm REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE plants ADD COLUMN edgeMarginCm REAL NOT NULL DEFAULT 0.0")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DELETE FROM plants")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS plant_positions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        plantId INTEGER NOT NULL,
                        rowIndex INTEGER NOT NULL,
                        plantIndex INTEGER NOT NULL,
                        xCm REAL NOT NULL,
                        yCm REAL NOT NULL,
                        occupancy TEXT NOT NULL DEFAULT 'PLANIFICAT',
                        FOREIGN KEY(plantId) REFERENCES plants(id)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE UNIQUE INDEX IF NOT EXISTS
                    index_plant_positions_plantId_rowIndex_plantIndex
                    ON plant_positions (plantId, rowIndex, plantIndex)
                """.trimIndent())
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS seedling_batches (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        catalogId INTEGER,
                        crop TEXT NOT NULL,
                        variety TEXT NOT NULL,
                        botanicalFamily TEXT NOT NULL,
                        sourceType TEXT NOT NULL,
                        sowingDate TEXT NOT NULL,
                        purchaseDate TEXT NOT NULL,
                        initialQuantity INTEGER NOT NULL,
                        emergedQuantity INTEGER NOT NULL,
                        lostQuantity INTEGER NOT NULL,
                        availableQuantity INTEGER NOT NULL,
                        notes TEXT NOT NULL
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE INDEX IF NOT EXISTS index_seedling_batches_catalogId
                    ON seedling_batches (catalogId)
                """.trimIndent())
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS seedling_transfers (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        batchId INTEGER NOT NULL,
                        plantId INTEGER NOT NULL,
                        areaId INTEGER NOT NULL,
                        crop TEXT NOT NULL,
                        variety TEXT NOT NULL,
                        areaName TEXT NOT NULL,
                        quantity INTEGER NOT NULL,
                        plantingDate TEXT NOT NULL,
                        FOREIGN KEY(batchId) REFERENCES seedling_batches(id)
                            ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_seedling_transfers_batchId ON seedling_transfers (batchId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_seedling_transfers_plantId ON seedling_transfers (plantId)")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS area_rows (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        areaId INTEGER NOT NULL,
                        rowNumber INTEGER NOT NULL,
                        startXCm REAL NOT NULL,
                        startYCm REAL NOT NULL,
                        orientationDegrees REAL NOT NULL,
                        lengthCm REAL NOT NULL,
                        plantSpacingCm REAL NOT NULL,
                        slotCount INTEGER NOT NULL,
                        FOREIGN KEY(areaId) REFERENCES garden_areas(id)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE UNIQUE INDEX IF NOT EXISTS
                    index_area_rows_areaId_rowNumber
                    ON area_rows (areaId, rowNumber)
                """.trimIndent())

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS area_row_assignments (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        rowId INTEGER NOT NULL,
                        slotIndex INTEGER NOT NULL,
                        plantId INTEGER NOT NULL,
                        FOREIGN KEY(rowId) REFERENCES area_rows(id)
                            ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(plantId) REFERENCES plants(id)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE UNIQUE INDEX IF NOT EXISTS
                    index_area_row_assignments_rowId_slotIndex
                    ON area_row_assignments (rowId, slotIndex)
                """.trimIndent())
                db.execSQL("""
                    CREATE UNIQUE INDEX IF NOT EXISTS
                    index_area_row_assignments_plantId
                    ON area_row_assignments (plantId)
                """.trimIndent())
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plant_catalog ADD COLUMN scientificName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE plant_catalog ADD COLUMN sowingWindow TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE plant_catalog ADD COLUMN germinationTemp TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE plant_catalog ADD COLUMN sowingDepthCm REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE plant_catalog ADD COLUMN emergenceDays TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE plant_catalog ADD COLUMN seedlingAgeDays TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE plant_catalog ADD COLUMN outdoorPlantingWindow TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE plant_catalog ADD COLUMN sunRequirement TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE plant_catalog ADD COLUMN waterRequirement TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE plant_catalog ADD COLUMN daysToHarvest TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE plant_catalog ADD COLUMN companionPlants TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE plant_catalog ADD COLUMN incompatiblePlants TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE plant_catalog ADD COLUMN commonPests TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE plant_catalog ADD COLUMN infoSource TEXT NOT NULL DEFAULT 'Manual Utilizator'")
                db.execSQL("ALTER TABLE plant_catalog ADD COLUMN verificationStatus TEXT NOT NULL DEFAULT 'CONFIRMAT'")
            }
        }

        @Volatile private var INSTANCE: GardenDatabase? = null

        fun closeInstance() = synchronized(this) {
            INSTANCE?.close()
            INSTANCE = null
        }

        fun get(context: Context): GardenDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                GardenDatabase::class.java,
                "gradina-mea.db"
            )
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10)
                .fallbackToDestructiveMigrationFrom(1)
                .build()
                .also { INSTANCE = it }
        }
    }
}
