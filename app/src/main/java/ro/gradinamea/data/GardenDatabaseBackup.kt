package ro.gradinamea.data

import android.content.Context
import android.net.Uri
import android.database.sqlite.SQLiteDatabase
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object GardenDatabaseBackup {

    private const val DATABASE_NAME = "gradina-mea.db"
    private const val DATABASE_VERSION = 10

    private val requiredTables = setOf(
        "garden_areas",
        "plants",
        "plant_positions",
        "plant_catalog",
        "plant_categories",
        "companion_rules",
        "plant_compatibility",
        "work_tasks",
        "harvests",
        "seed_lots",
        "seedling_batches",
        "seedling_transfers",
        "irrigation_events",
        "garden_notes",
        "area_rows",
        "area_row_assignments"
    )

    suspend fun export(
        context: Context,
        database: GardenDatabase,
        destination: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val snapshot = File(
            context.cacheDir,
            "gradina-mea-backup-${System.currentTimeMillis()}.db"
        )

        try {
            snapshot.delete()

            // VACUUM INTO este disponibil în SQLite începând cu versiunea 3.27.0.
            val sqliteVersion = database.openHelper.writableDatabase
                .query("SELECT sqlite_version()")
                .use { cursor ->
                    check(cursor.moveToFirst()) {
                        "Nu s-a putut identifica versiunea SQLite."
                    }
                    cursor.getString(0)
                }

            val versionParts = sqliteVersion
                .split(".")
                .map { it.toIntOrNull() ?: 0 }
                .let { it + List((3 - it.size).coerceAtLeast(0)) { 0 } }

            val supportsVacuumInto =
                versionParts[0] > 3 ||
                (versionParts[0] == 3 && versionParts[1] > 27) ||
                (versionParts[0] == 3 && versionParts[1] == 27 && versionParts[2] >= 0)

            check(supportsVacuumInto) {
                "Versiunea SQLite $sqliteVersion nu permite exportul sigur al bazei de date. Este necesară versiunea 3.27.0 sau mai nouă."
            }

            database.openHelper.writableDatabase.execSQL(
                "VACUUM INTO '${snapshot.absolutePath.replace("'", "''")}'"
            )

            validate(snapshot)

            val output = context.contentResolver.openOutputStream(destination, "wt")
                ?: error("Nu s-a putut deschide fișierul ales pentru salvare.")

            output.use { stream ->
                snapshot.inputStream().use { input ->
                    input.copyTo(stream)
                }
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            snapshot.delete()
        }
    }

    suspend fun restore(
        context: Context,
        database: GardenDatabase,
        source: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val databaseFile = context.getDatabasePath(DATABASE_NAME)
        val parent = databaseFile.parentFile
            ?: return@withContext Result.failure(
                IllegalStateException("Nu s-a putut identifica directorul bazei de date.")
            )

        val stamp = System.currentTimeMillis()
        val staged = File(parent, "$DATABASE_NAME.restore-new-$stamp")
        val previous = File(parent, "$DATABASE_NAME.restore-old-$stamp")
        val wal = File(databaseFile.absolutePath + "-wal")
        val shm = File(databaseFile.absolutePath + "-shm")
        val previousWal = File(previous.absolutePath + "-wal")
        val previousShm = File(previous.absolutePath + "-shm")

        var originalMoved = false
        var replacementInstalled = false
        var walMoved = false
        var shmMoved = false

        try {
            val input = context.contentResolver.openInputStream(source)
                ?: error("Nu s-a putut citi fișierul selectat.")

            input.use { stream ->
                staged.outputStream().use { output ->
                    stream.copyTo(output)
                }
            }

            // Nu atingem baza activă până când backupul nu trece toate verificările.
            validate(staged)

            // Așteptăm terminarea tranzacțiilor Room deja programate.
            database.withTransaction { }
            GardenDatabase.closeInstance()

            if (wal.exists()) {
                check(wal.renameTo(previousWal)) {
                    "Nu s-a putut păstra temporar fișierul WAL."
                }
                walMoved = true
            }

            if (shm.exists()) {
                check(shm.renameTo(previousShm)) {
                    "Nu s-a putut păstra temporar fișierul SHM."
                }
                shmMoved = true
            }

            check(databaseFile.renameTo(previous)) {
                "Nu s-a putut păstra baza de date existentă."
            }
            originalMoved = true

            check(staged.renameTo(databaseFile)) {
                "Nu s-a putut instala copia de siguranță."
            }
            replacementInstalled = true

            // Room trebuie să poată deschide noua bază fără erori.
            GardenDatabase.get(context).openHelper.writableDatabase
            validate(databaseFile)

            previous.delete()
            previousWal.delete()
            previousShm.delete()

            Result.success(Unit)
        } catch (e: Exception) {
            try {
                GardenDatabase.closeInstance()

                if (replacementInstalled) {
                    databaseFile.delete()
                }

                if (originalMoved) {
                    check(previous.renameTo(databaseFile)) {
                        "Nu s-a putut readuce baza de date inițială."
                    }
                }

                if (walMoved) {
                    check(previousWal.renameTo(wal)) {
                        "Nu s-a putut readuce fișierul WAL inițial."
                    }
                }

                if (shmMoved) {
                    check(previousShm.renameTo(shm)) {
                        "Nu s-a putut readuce fișierul SHM inițial."
                    }
                }

                GardenDatabase.get(context).openHelper.writableDatabase
            } catch (rollbackError: Exception) {
                e.addSuppressed(rollbackError)
            }

            Result.failure(e)
        } finally {
            staged.delete()
        }
    }

    private fun validate(file: File) {
        require(file.exists() && file.length() > 0) {
            "Fișierul de backup este gol sau nu a fost creat."
        }

        val checkDb = SQLiteDatabase.openDatabase(
            file.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        )

        checkDb.use { db ->
            val version = db.rawQuery("PRAGMA user_version", null).use {
                check(it.moveToFirst())
                it.getInt(0)
            }

            require(version <= DATABASE_VERSION && version >= 1) {
                "Versiune incompatibilă: $version. Este necesară o versiune până la $DATABASE_VERSION."
            }

            val hasMasterTable = db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='room_master_table'",
                null
            ).use { it.moveToFirst() }

            if (hasMasterTable) {
                runCatching {
                    db.rawQuery("SELECT identity_hash FROM room_master_table WHERE id = 42", null).use {
                        it.moveToFirst()
                    }
                }
            }

            val integrity = db.rawQuery("PRAGMA quick_check", null).use {
                check(it.moveToFirst())
                it.getString(0)
            }

            require(integrity == "ok") {
                "Verificarea integrității SQLite a eșuat: $integrity"
            }

            val tables = mutableSetOf<String>()
            db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table'",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    tables.add(cursor.getString(0))
                }
            }

            require(tables.containsAll(requiredTables)) {
                "Backup incomplet: lipsesc tabele necesare."
            }

            db.rawQuery("PRAGMA foreign_key_check", null).use {
                require(!it.moveToFirst()) {
                    "Backup-ul conține relații invalide între înregistrări."
                }
            }
        }
    }

    suspend fun verifyBackupFile(
        context: Context,
        source: Uri
    ): Result<BackupMetadata> = withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "verify-backup-${System.currentTimeMillis()}.tmp")
        try {
            val input = context.contentResolver.openInputStream(source)
                ?: error("Nu s-a putut citi fișierul selectat.")

            input.use { stream ->
                tempFile.outputStream().use { output ->
                    stream.copyTo(output)
                }
            }

            validate(tempFile)

            val meta = SQLiteDatabase.openDatabase(
                tempFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            ).use { db ->
                val version = db.rawQuery("PRAGMA user_version", null).use {
                    if (it.moveToFirst()) it.getInt(0) else 0
                }
                val tables = mutableSetOf<String>()
                db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        tables.add(cursor.getString(0))
                    }
                }
                val areasCount = runCatching {
                    db.rawQuery("SELECT COUNT(*) FROM garden_areas", null).use { if (it.moveToFirst()) it.getLong(0) else 0L }
                }.getOrDefault(0L)

                val plantsCount = runCatching {
                    db.rawQuery("SELECT COUNT(*) FROM plants", null).use { if (it.moveToFirst()) it.getLong(0) else 0L }
                }.getOrDefault(0L)

                val seedsCount = runCatching {
                    db.rawQuery("SELECT COUNT(*) FROM seed_lots", null).use { if (it.moveToFirst()) it.getLong(0) else 0L }
                }.getOrDefault(0L)

                BackupMetadata(
                    fileSize = tempFile.length(),
                    databaseVersion = version,
                    tableCount = tables.size,
                    areasCount = areasCount,
                    plantsCount = plantsCount,
                    seedsCount = seedsCount,
                    integrityOk = true
                )
            }

            Result.success(meta)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            tempFile.delete()
        }
    }
}

data class BackupMetadata(
    val fileSize: Long,
    val databaseVersion: Int,
    val tableCount: Int,
    val areasCount: Long,
    val plantsCount: Long,
    val seedsCount: Long,
    val integrityOk: Boolean
)

