package com.limelight.computers

import android.content.Context
import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper

import com.limelight.LimeLog
import com.limelight.nvstream.http.ComputerDetails
import com.limelight.nvstream.http.NvHTTP

import org.json.JSONException
import org.json.JSONObject

import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.net.UnknownHostException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.LinkedList
import java.util.Locale
import java.util.regex.Pattern

/**
 * SQLiteOpenHelper implementation for managing computer database with proper version management.
 * This class consolidates all legacy database migrations into a single upgrade path.
 *
 * Database Version History:
 * - Version 1 (computers.db): Original schema with byte blob addresses
 * - Version 2 (computers2.db): Added serverCert, separate address fields
 * - Version 3 (computers3.db): Combined addresses with delimiters, added IPv6
 * - Version 4 (computers4.db): JSON format for addresses (current)
 */
class ComputerDatabaseHelper(private val context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    private var pendingMigrations: PendingComputerMigrations? = null
    private var migrationCollected = false

    override fun onCreate(db: SQLiteDatabase) {
        // The original raw-SQLite database can have user_version=0 while containing V1 rows.
        if (hasLegacyV1Schema(db)) migrateV1SchemaInPlace(db) else createCurrentSchema(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        LimeLog.info("Upgrading database from version $oldVersion to $newVersion")

        // Version 1 used the same filename as the current database, so it must be migrated
        // in-place. SQLiteOpenHelper invokes onUpgrade inside its schema transaction; keeping
        // rename, row conversion, and drop in that transaction makes the schema swap atomic.
        when {
            hasLegacyV1Schema(db) -> migrateV1SchemaInPlace(db)
            hasCurrentSchema(db) -> Unit // A previous interrupted/manual upgrade already left the current schema.
            else -> throw SQLiteException("Unrecognized computers.db schema while upgrading from $oldVersion")
        }
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        if (!hasLegacyV1Schema(db)) return

        // Older helpers only advanced user_version during onUpgrade. Repair those databases
        // too, even though SQLiteOpenHelper no longer calls onUpgrade for them.
        db.beginTransaction()
        try {
            migrateV1SchemaInPlace(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Lazily collect and return pending migrations from legacy databases.
     * This is called once and then cleared.
     */
    @Synchronized
    internal fun getPendingMigrations(): PendingComputerMigrations {
        if (!migrationCollected) {
            pendingMigrations = collectAllLegacyData()
            migrationCollected = true
        }

        val result = pendingMigrations
        pendingMigrations = null
        return result ?: PendingComputerMigrations(emptyList(), emptyList())
    }

    /** Delete external legacy files only after the manager commits every imported row. */
    internal fun acknowledgeMigrationsCommitted(migrations: PendingComputerMigrations) {
        for (dbName in migrations.sourceDatabaseNames) {
            if (context.deleteDatabase(dbName)) {
                LimeLog.info("Deleted migrated legacy database: $dbName")
            } else {
                LimeLog.warning("Could not delete migrated legacy database: $dbName")
            }
        }
    }

    /**
     * Check if there are any legacy databases to migrate.
     * This is a fast check that doesn't read any data.
     */
    fun hasLegacyDatabases(): Boolean {
        val v1File = context.getDatabasePath(DATABASE_NAME)
        if (v1File.exists() && isLegacyV1Schema(v1File)) {
            return true
        }

        for (legacyDb in LEGACY_DB_FILES) {
            if (context.getDatabasePath(legacyDb).exists()) {
                return true
            }
        }
        return false
    }

    // ======================== Migration Collection ========================

    private fun collectAllLegacyData(): PendingComputerMigrations {
        val computers = LinkedList<ComputerDetails>()
        val sources = LinkedList<String>()

        // Read newest separate snapshots first. The manager preserves the first record for each
        // UUID, so an older duplicate cannot overwrite a newer legacy snapshot.
        val legacyDatabases = listOf(
            "computers4.db" to ::parseV4Cursor,
            "computers3.db" to ::parseV3Cursor,
            "computers2.db" to ::parseV2Cursor
        )
        for ((dbName, parser) in legacyDatabases) {
            val migration = readLegacyDatabase(dbName, parser) ?: continue
            computers.addAll(migration.computers)
            sources.add(migration.databaseName)
        }

        if (computers.isNotEmpty()) {
            LimeLog.info("Collected ${computers.size} computers from legacy databases")
        }

        return PendingComputerMigrations(computers, sources)
    }

    private data class LegacyDatabaseRead(val databaseName: String, val computers: List<ComputerDetails>)

    private fun readLegacyDatabase(
        dbName: String,
        parser: (Cursor) -> ComputerDetails?
    ): LegacyDatabaseRead? {
        val dbFile = context.getDatabasePath(dbName)
        if (!dbFile.exists()) {
            return null
        }

        val computers = LinkedList<ComputerDetails>()

        try {
            SQLiteDatabase.openDatabase(
                dbFile.path, null, SQLiteDatabase.OPEN_READONLY
            ).use { db ->
                db.rawQuery("SELECT * FROM $TABLE_NAME", null).use { c ->
                    while (c.moveToNext()) {
                        val details = parser(c) ?: throw SQLiteException("Could not parse a row in $dbName")
                        if (details.uuid.isNullOrBlank() || details.name.isNullOrBlank()) {
                            throw SQLiteException("Row in $dbName has no computer name or UUID")
                        }
                        computers.add(details)
                    }
                }
            }
        } catch (e: Exception) {
            LimeLog.warning("Failed to migrate $dbName: ${e.message}")
            // Do not import a prefix of the file or delete it. A later launch can retry after
            // the malformed/incomplete source has been repaired.
            return null
        }

        return LegacyDatabaseRead(dbName, computers)
    }

    // ======================== Schema Checker ========================

    private fun isLegacyV1Schema(dbFile: java.io.File): Boolean {
        try {
            SQLiteDatabase.openDatabase(
                dbFile.path, null, SQLiteDatabase.OPEN_READONLY
            ).use { db ->
                return hasLegacyV1Schema(db)
            }
        } catch (_: Exception) {
            return false
        }
    }

    private fun hasLegacyV1Schema(db: SQLiteDatabase): Boolean {
        val columns = tableColumns(db)
        // Real V1 databases use ComputerName; keep accepting name-based variants too.
        return columns.any {
            it.equals(COL_NAME, ignoreCase = true) || it.equals("name", ignoreCase = true)
        } &&
            !columns.any { it.equals(COL_ADDRESSES, ignoreCase = true) }
    }

    private fun hasCurrentSchema(db: SQLiteDatabase): Boolean {
        val columns = tableColumns(db)
        return listOf(COL_UUID, COL_NAME, COL_ADDRESSES, COL_MAC, COL_CERT)
            .all { expected -> columns.any { it.equals(expected, ignoreCase = true) } }
    }

    private fun tableColumns(db: SQLiteDatabase): Set<String> {
        val columns = linkedSetOf<String>()
        db.rawQuery("PRAGMA table_info($TABLE_NAME)", null).use { cursor ->
            while (cursor.moveToNext()) {
                columns.add(cursor.getString(1))
            }
        }
        return columns
    }

    private fun createCurrentSchema(db: SQLiteDatabase) {
        db.execSQL(String.format(null as Locale?,
            "CREATE TABLE IF NOT EXISTS %s(%s TEXT PRIMARY KEY, %s TEXT NOT NULL, %s TEXT NOT NULL, %s TEXT, %s BLOB)",
            TABLE_NAME, COL_UUID, COL_NAME, COL_ADDRESSES, COL_MAC, COL_CERT))
    }

    private fun migrateV1SchemaInPlace(db: SQLiteDatabase) {
        val oldTable = "${TABLE_NAME}_v1_migration"
        if (tableExists(db, oldTable)) {
            throw SQLiteException("Temporary V1 migration table already exists")
        }

        db.execSQL("ALTER TABLE $TABLE_NAME RENAME TO $oldTable")
        createCurrentSchema(db)

        db.rawQuery("SELECT * FROM $oldTable", null).use { cursor ->
            while (cursor.moveToNext()) {
                val details = parseV1Cursor(cursor)
                    ?: throw SQLiteException("Could not parse a V1 computer row")
                if (details.uuid.isNullOrBlank() || details.name.isNullOrBlank()) {
                    throw SQLiteException("V1 row has no computer name or UUID")
                }

                val addresses = JSONObject()
                addresses.put(AddressFields.LOCAL, tupleToJson(details.localAddress))
                addresses.put(AddressFields.REMOTE, tupleToJson(details.remoteAddress))
                addresses.put(AddressFields.MANUAL, tupleToJson(details.manualAddress))
                addresses.put(AddressFields.IPv6, tupleToJson(details.ipv6Address))
                val values = ContentValues().apply {
                    put(COL_UUID, details.uuid)
                    put(COL_NAME, details.name)
                    put(COL_ADDRESSES, addresses.toString())
                    put(COL_MAC, details.macAddress)
                    putNull(COL_CERT)
                }
                if (db.insertWithOnConflict(TABLE_NAME, null, values, SQLiteDatabase.CONFLICT_ABORT) == -1L) {
                    throw SQLiteException("Could not insert a V1 computer row")
                }
            }
        }

        db.execSQL("DROP TABLE $oldTable")
    }

    private fun tableExists(db: SQLiteDatabase, tableName: String): Boolean {
        db.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", arrayOf(tableName)).use { cursor ->
            return cursor.moveToFirst()
        }
    }

    private fun tupleToJson(tuple: ComputerDetails.AddressTuple?): JSONObject? {
        if (tuple == null) return null
        return JSONObject().put(AddressFields.ADDRESS, tuple.address).put(AddressFields.PORT, tuple.port)
    }

    // ======================== Cursor Parsers ========================

    private fun parseV1Cursor(c: Cursor): ComputerDetails? {
        return try {
            val computerName = c.getString(0) ?: return null
            val computerUuid = c.getString(1) ?: return null
            ComputerDetails().apply {
                name = computerName
                uuid = computerUuid
                localAddress = parseV1Address(c, 2, computerName, "local")
                remoteAddress = parseV1Address(c, 3, computerName, "remote")
                manualAddress = remoteAddress
                macAddress = c.getString(4)
                state = ComputerDetails.State.UNKNOWN
            }
        } catch (e: Exception) {
            LimeLog.severe("Failed to parse V1 computer: ${e.message}")
            null
        }
    }

    private fun parseV1Address(c: Cursor, col: Int, name: String, type: String): ComputerDetails.AddressTuple? {
        if (c.isNull(col)) return null
        try {
            val blob = c.getBlob(col)
            if (blob != null) {
                val addr = InetAddress.getByAddress(blob).hostAddress ?: return null
                LimeLog.warning("DB: Legacy $type address (blob) for $name")
                return ComputerDetails.AddressTuple(addr, NvHTTP.DEFAULT_HTTP_PORT)
            }
        } catch (_: UnknownHostException) {
        } catch (_: IllegalStateException) {
        }

        val str = c.getString(col)
        if (str != null && str.startsWith(V1_ADDRESS_PREFIX)) {
            return ComputerDetails.AddressTuple(
                str.substring(V1_ADDRESS_PREFIX.length),
                NvHTTP.DEFAULT_HTTP_PORT
            )
        }
        throw IllegalArgumentException("Unrecognized legacy $type address for $name")
    }

    private fun parseV2Cursor(c: Cursor): ComputerDetails? {
        return try {
            ComputerDetails().apply {
                uuid = c.getString(0)
                name = c.getString(1)
                localAddress = tupleFromString(c.getString(2))
                remoteAddress = tupleFromString(c.getString(3))
                manualAddress = tupleFromString(c.getString(4))
                macAddress = c.getString(5)
                serverCert = parseCertificate(c, 6)
                state = ComputerDetails.State.UNKNOWN
            }
        } catch (e: Exception) {
            LimeLog.severe("Failed to parse V2 computer: ${e.message}")
            null
        }
    }

    private fun parseV3Cursor(c: Cursor): ComputerDetails? {
        return try {
            val details = ComputerDetails()
            details.uuid = c.getString(0)
            details.name = c.getString(1)

            val addresses = LegacyComputerAddressParser.parseV3(c.getString(2))
            details.localAddress = addresses.getOrNull(0)
            details.remoteAddress = addresses.getOrNull(1)
            details.manualAddress = addresses.getOrNull(2)
            details.ipv6Address = addresses.getOrNull(3)

            details.externalPort = details.remoteAddress?.port ?: NvHTTP.DEFAULT_HTTP_PORT
            details.macAddress = c.getString(3)
            details.serverCert = parseCertificate(c, 4)
            details.state = ComputerDetails.State.UNKNOWN
            details
        } catch (e: Exception) {
            LimeLog.severe("Failed to parse V3 computer: ${e.message}")
            null
        }
    }

    private fun parseV4Cursor(c: Cursor): ComputerDetails? {
        return try {
            val details = ComputerDetails()
            details.uuid = c.getString(0)
            details.name = c.getString(1)

            val addrs = JSONObject(c.getString(2))
            details.localAddress = tupleFromJson(addrs, AddressFields.LOCAL)
            details.remoteAddress = tupleFromJson(addrs, AddressFields.REMOTE)
            details.manualAddress = tupleFromJson(addrs, AddressFields.MANUAL)
            details.ipv6Address = tupleFromJson(addrs, AddressFields.IPv6)
            details.remoteAddressFromStun = details.remoteAddress != null &&
                addrs.optBoolean("remoteAddressFromStun", false)
            details.ipv6Disabled = addrs.optBoolean("ipv6Disabled", false)
            details.httpsPort = addrs.optInt("httpsPort", 0)
            details.activeAddress = tupleFromJson(addrs, "lastActive")

            details.externalPort = details.remoteAddress?.port ?: NvHTTP.DEFAULT_HTTP_PORT
            details.macAddress = c.getString(3)
            details.serverCert = parseCertificate(c, 4)
            details.state = ComputerDetails.State.UNKNOWN
            details
        } catch (e: Exception) {
            LimeLog.severe("Failed to parse V4 computer: ${e.message}")
            null
        }
    }

    // ======================== Common Utilities ========================

    private fun tupleFromString(addr: String?): ComputerDetails.AddressTuple? {
        return if (addr.isNullOrEmpty()) null
        else ComputerDetails.AddressTuple(addr, NvHTTP.DEFAULT_HTTP_PORT)
    }

    private fun parseCertificate(c: Cursor, col: Int): X509Certificate? {
        if (c.columnCount <= col) return null
        val certData = c.getBlob(col) ?: return null
        return try {
            CertificateFactory.getInstance("X.509")
                .generateCertificate(ByteArrayInputStream(certData)) as X509Certificate
        } catch (e: Exception) {
            LimeLog.warning("Failed to parse certificate: ${e.message}")
            throw IllegalArgumentException("Invalid legacy server certificate", e)
        }
    }

    companion object {
        private const val DATABASE_NAME = "computers.db"
        private const val DATABASE_VERSION = 4

        private const val TABLE_NAME = "Computers"
        private const val COL_UUID = "UUID"
        private const val COL_NAME = "ComputerName"
        private const val COL_ADDRESSES = "Addresses"
        private const val COL_MAC = "MacAddress"
        private const val COL_CERT = "ServerCert"

        private val LEGACY_DB_FILES = arrayOf("computers2.db", "computers3.db", "computers4.db")

        private const val V1_ADDRESS_PREFIX = "ADDRESS_PREFIX__"
        interface AddressFields {
            companion object {
                const val LOCAL = "local"
                const val REMOTE = "remote"
                const val MANUAL = "manual"
                const val IPv6 = "ipv6"
                const val ADDRESS = "address"
                const val PORT = "port"
            }
        }

        @Throws(JSONException::class)
        fun tupleFromJson(json: JSONObject, name: String): ComputerDetails.AddressTuple? {
            if (!json.has(name) || json.isNull(name)) return null
            val addr = json.getJSONObject(name)
            return ComputerDetails.AddressTuple(
                addr.getString(AddressFields.ADDRESS),
                addr.getInt(AddressFields.PORT)
            )
        }
    }
}

internal data class PendingComputerMigrations(
    val computers: List<ComputerDetails>,
    val sourceDatabaseNames: List<String>
)

/** Parses the delimiter-encoded address field used by the V3 computer database. */
internal object LegacyComputerAddressParser {
    private val addressDelimiter = Pattern.compile(";")
    private val portDelimiter = Pattern.compile("_")

    /** Pattern.split(..., -1) matches Java legacy split behavior, including trailing empty fields. */
    fun parseV3(encodedAddresses: String): List<ComputerDetails.AddressTuple?> =
        addressDelimiter.split(encodedAddresses, -1).take(4).map(::parseV3Address)

    private fun parseV3Address(encodedAddress: String): ComputerDetails.AddressTuple? {
        if (encodedAddress.isEmpty()) return null
        val parts = portDelimiter.split(encodedAddress, -1)
        val port = if (parts.size > 1) parts[1].toInt() else NvHTTP.DEFAULT_HTTP_PORT
        return ComputerDetails.AddressTuple(parts[0], port)
    }
}
