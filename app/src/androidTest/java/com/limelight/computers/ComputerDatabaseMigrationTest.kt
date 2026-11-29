package com.limelight.computers

import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.limelight.nvstream.http.ComputerDetails
import com.limelight.nvstream.http.NvHTTP
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ComputerDatabaseMigrationTest {
    private val prefix = "computer-migration-${System.nanoTime()}-"
    private val context = object : ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
        override fun getApplicationContext(): Context = this

        override fun getDatabasePath(name: String): File = baseContext.getDatabasePath(prefix + name)

        override fun openOrCreateDatabase(
            name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?
        ): SQLiteDatabase = baseContext.openOrCreateDatabase(prefix + name, mode, factory)

        override fun openOrCreateDatabase(
            name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?, errorHandler: DatabaseErrorHandler?
        ): SQLiteDatabase = baseContext.openOrCreateDatabase(prefix + name, mode, factory, errorHandler)

        override fun deleteDatabase(name: String): Boolean = baseContext.deleteDatabase(prefix + name)
    }

    @After
    fun cleanup() {
        listOf("computers.db", "computers2.db", "computers3.db", "computers4.db").forEach {
            context.deleteDatabase(it)
        }
    }

    @Test
    fun versionOneDatabaseIsConvertedInPlaceAndKeepsComputerData() {
        createV1Database(
            V1Row("Old host", "v1-uuid", byteArrayOf(192.toByte(), 0, 2, 10), byteArrayOf(203.toByte(), 0, 113, 4), "aa:bb:cc:dd:ee:ff")
        )

        newManager().use { manager ->
            val computer = manager.getComputerByUUID("v1-uuid")
            assertNotNull(computer)
            assertEquals("Old host", computer!!.name)
            assertEquals(
                ComputerDetails.AddressTuple("192.0.2.10", NvHTTP.DEFAULT_HTTP_PORT),
                computer.localAddress
            )
            assertEquals(
                ComputerDetails.AddressTuple("203.0.113.4", NvHTTP.DEFAULT_HTTP_PORT),
                computer.remoteAddress
            )
            assertEquals(computer.remoteAddress, computer.manualAddress)
            assertEquals("aa:bb:cc:dd:ee:ff", computer.macAddress)
        }

        openDatabase("computers.db").use { db ->
            assertEquals(4, db.version)
            val columns = tableColumns(db, "Computers")
            assertEquals(setOf("UUID", "ComputerName", "Addresses", "MacAddress", "ServerCert"), columns)
            assertFalse(tableExists(db, "Computers_v1_migration"))
        }

        newManager().use { manager ->
            assertEquals("Old host", manager.getComputerByUUID("v1-uuid")!!.name)
        }
    }

    @Test
    fun malformedV1RowRollsBackSchemaSwapAndPreservesSourceRowsAcrossVersions() {
        for (version in listOf(0, 1, 4)) {
            createV1Database(
                V1Row("Good host", "good-uuid"),
                V1Row(null, "bad-uuid")
            )
            openDatabase("computers.db").use { it.version = version }

            var failed = false
            try {
                newManager().close()
            } catch (_: SQLiteException) {
                failed = true
            }
            assertTrue("A partially parsed V1 database must fail as one migration", failed)

            openDatabase("computers.db").use { db ->
                assertEquals(version, db.version)
                assertEquals(setOf("ComputerName", "UUID", "LocalIp", "RemoteIp", "Mac"), tableColumns(db, "Computers"))
                assertEquals(2L, DatabaseUtilsCompat.longForQuery(db, "SELECT COUNT(*) FROM Computers"))
                assertFalse(tableExists(db, "Computers_v1_migration"))
            }
            cleanup()
        }
    }

    @Test
    fun alreadyAdvancedVersionAndUnversionedV1SchemasAreRepaired() {
        for (version in listOf(0, 4)) {
            createV1Database(V1Row("Saved host", "v1-uuid"))
            openDatabase("computers.db").use { it.version = version }

            newManager().use { manager ->
                assertEquals("Saved host", manager.getComputerByUUID("v1-uuid")!!.name)
            }
            openDatabase("computers.db").use { db ->
                assertEquals(4, db.version)
                assertTrue(tableColumns(db, "Computers").contains("Addresses"))
                assertFalse(tableExists(db, "Computers_v1_migration"))
            }
            cleanup()
        }
    }

    @Test
    fun failedTargetInsertKeepsLegacyFileAndRetryMigratesIt() {
        createCurrentDatabase()
        openDatabase("computers.db").use { db ->
            db.execSQL("CREATE TRIGGER reject_legacy_import BEFORE INSERT ON Computers WHEN NEW.UUID='legacy-uuid' BEGIN SELECT RAISE(IGNORE); END")
        }
        createV4Database(
            "computers4.db",
            V4Row("First host", "first-uuid", "{}"),
            V4Row("Legacy host", "legacy-uuid", "{\"local\":{\"address\":\"192.0.2.20\",\"port\":47989}}")
        )

        var failed = false
        try {
            newManager().close()
        } catch (_: SQLiteException) {
            failed = true
        }
        assertTrue("Manager must treat updateComputer=false as a failed transaction", failed)
        assertTrue(context.getDatabasePath("computers4.db").exists())
        openDatabase("computers.db").use { db ->
            assertEquals("Earlier successful inserts must roll back too", 0L, DatabaseUtilsCompat.longForQuery(db, "SELECT COUNT(*) FROM Computers"))
        }

        openDatabase("computers.db").use { db -> db.execSQL("DROP TRIGGER reject_legacy_import") }
        newManager().use { manager ->
            assertEquals("First host", manager.getComputerByUUID("first-uuid")!!.name)
            assertEquals("Legacy host", manager.getComputerByUUID("legacy-uuid")!!.name)
        }
        assertFalse("Source is removed only after a successful retry", context.getDatabasePath("computers4.db").exists())
    }

    @Test
    fun existingCurrentRecordWinsOverStaleLegacySnapshot() {
        createCurrentDatabase()
        openDatabase("computers.db").use { db ->
            db.insertOrThrow("Computers", null, ContentValues().apply {
                put("UUID", "shared-uuid")
                put("ComputerName", "Current host")
                put("Addresses", "{\"local\":{\"address\":\"192.0.2.30\",\"port\":47989}}")
                put("MacAddress", "current-mac")
            })
        }
        createV4Database("computers4.db", V4Row("Stale host", "shared-uuid", "{\"local\":{\"address\":\"198.51.100.40\",\"port\":47989}}"))

        newManager().use { manager ->
            val computer = manager.getComputerByUUID("shared-uuid")!!
            assertEquals("Current host", computer.name)
            assertEquals("192.0.2.30", computer.localAddress!!.address)
            assertEquals("current-mac", computer.macAddress)
        }
        assertFalse(context.getDatabasePath("computers4.db").exists())
    }

    @Test
    fun partialLegacyParseImportsNothingAndRetainsSourceForRecovery() {
        createCurrentDatabase()
        createV4Database(
            "computers4.db",
            V4Row("Good host", "good-uuid", "{}"),
            V4Row("Bad host", "bad-uuid", "not-json")
        )

        newManager().use { manager ->
            assertNull(manager.getComputerByUUID("good-uuid"))
            assertNull(manager.getComputerByUUID("bad-uuid"))
        }
        assertTrue(context.getDatabasePath("computers4.db").exists())
    }

    private fun createV1Database(vararg rows: V1Row) {
        context.openOrCreateDatabase("computers.db", Context.MODE_PRIVATE, null).use { db ->
            db.execSQL("CREATE TABLE Computers(ComputerName TEXT PRIMARY KEY, UUID TEXT NOT NULL, LocalIp TEXT NOT NULL, RemoteIp TEXT NOT NULL, Mac TEXT NOT NULL)")
            rows.forEach { row ->
                db.insertOrThrow("Computers", null, ContentValues().apply {
                    if (row.name == null) putNull("ComputerName") else put("ComputerName", row.name)
                    put("UUID", row.uuid)
                    put("LocalIp", row.localAddress)
                    put("RemoteIp", row.remoteAddress)
                    put("Mac", row.macAddress)
                })
            }
            db.version = 1
        }
    }

    private fun createCurrentDatabase() {
        context.openOrCreateDatabase("computers.db", Context.MODE_PRIVATE, null).use { db ->
            db.execSQL(currentSchemaSql())
            db.version = 4
        }
    }

    private fun createV4Database(name: String, vararg rows: V4Row) {
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            db.execSQL(currentSchemaSql())
            rows.forEach { row ->
                db.insertOrThrow("Computers", null, ContentValues().apply {
                    put("UUID", row.uuid)
                    put("ComputerName", row.name)
                    put("Addresses", row.addresses)
                    put("MacAddress", "legacy-mac")
                    putNull("ServerCert")
                })
            }
            db.version = 4
        }
    }

    private fun currentSchemaSql() =
        "CREATE TABLE Computers(UUID TEXT PRIMARY KEY, ComputerName TEXT NOT NULL, Addresses TEXT NOT NULL, MacAddress TEXT, ServerCert BLOB)"

    // Keep migration fixtures independent from real sync preferences, alarms, and observers.
    private fun newManager() = ComputerDatabaseManager(context) { }

    private fun openDatabase(name: String): SQLiteDatabase =
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE)

    private fun tableColumns(db: SQLiteDatabase, table: String): Set<String> =
        db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
            buildSet { while (cursor.moveToNext()) add(cursor.getString(1)) }
        }

    private fun tableExists(db: SQLiteDatabase, table: String): Boolean =
        db.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", arrayOf(table)).use {
            it.moveToFirst()
        }

    private data class V1Row(
        val name: String?,
        val uuid: String,
        val localAddress: ByteArray = byteArrayOf(192.toByte(), 0, 2, 10),
        val remoteAddress: ByteArray = byteArrayOf(203.toByte(), 0, 113, 4),
        val macAddress: String = "aa:bb:cc:dd:ee:ff"
    )

    private data class V4Row(val name: String, val uuid: String, val addresses: String)

    private object DatabaseUtilsCompat {
        fun longForQuery(db: SQLiteDatabase, query: String): Long =
            db.rawQuery(query, null).use { cursor ->
                check(cursor.moveToFirst())
                cursor.getLong(0)
            }
    }
}
