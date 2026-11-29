package com.limelight.computers

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException

import com.limelight.LimeLog
import com.limelight.nvstream.http.ComputerDetails
import com.limelight.nvstream.http.NvHTTP
import com.limelight.nvstream.http.PairingManager
import com.limelight.utils.ConfigurationSyncManager

import org.json.JSONException
import org.json.JSONObject

import java.io.ByteArrayInputStream
import java.security.cert.CertificateEncodingException
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.LinkedList
import java.util.Locale

/**
 * Database manager for computer information.
 * Uses SQLiteOpenHelper for proper version management and migration handling.
 */
class ComputerDatabaseManager internal constructor(
    c: Context,
    private val recordPairingStateChanged: (Context) -> Unit
) : java.io.Closeable {
    constructor(c: Context) : this(c, { ConfigurationSyncManager.recordPairingStateChanged(it) })

    private val context: Context = c.applicationContext

    private interface AddressFields {
        companion object {
            const val LOCAL = "local"
            const val REMOTE = "remote"
            const val REMOTE_FROM_STUN = "remoteAddressFromStun"
            const val MANUAL = "manual"
            const val IPv6 = "ipv6"
            const val IPv6_DISABLED = "ipv6Disabled"
            const val ADDRESS = "address"
            const val PORT = "port"
            // 持久化最后一次成功探测到的 HTTPS 端口 + 对应的 active 地址。
            // 冷启动 first-poll 之前 details.state == UNKNOWN 且 activeAddress 为 null，
            // 原本会触发 NvHTTP 走"明文 serverinfo 拿端口 → 再 HTTPS"的两次往返。
            // 把上次成功值持久化到同一 JSON blob 里（无需 schema migration），让首次
            // poll 的端口守卫命中、直接走 HTTPS。
            const val HTTPS_PORT = "httpsPort"
            const val LAST_ACTIVE = "lastActive"
        }
    }

    private val dbHelper: ComputerDatabaseHelper = ComputerDatabaseHelper(c)
    private val computerDb: SQLiteDatabase = dbHelper.writableDatabase

    init {
        try {
            applyPendingMigrations()
        } catch (e: Exception) {
            // Construction failed, so no caller owns these handles to close them.
            dbHelper.close()
            throw e
        }
    }

    override fun close() {
        computerDb.close()
        dbHelper.close()
    }

    /**
     * Apply pending migrations from legacy database files using a transaction for better performance.
     */
    private fun applyPendingMigrations() {
        val pendingMigrations = dbHelper.getPendingMigrations()
        if (pendingMigrations.computers.isEmpty() && pendingMigrations.sourceDatabaseNames.isEmpty()) {
            return
        }

        LimeLog.info("Migrating ${pendingMigrations.computers.size} computers from legacy databases")

        var insertedAny = false
        computerDb.beginTransaction()
        try {
            val imported = ComputerMigrationImport.apply(pendingMigrations.computers, ::hasComputerUuid) { computer ->
                val inserted = storeComputer(computer, recordPairingChange = false)
                if (inserted) {
                    insertedAny = true
                }
                inserted
            }
            if (!imported) {
                throw SQLiteException("Failed to insert migrated computer")
            }
            computerDb.setTransactionSuccessful()
        } finally {
            computerDb.endTransaction()
        }

        // Deleting sources before the target transaction commits loses data on rollback. Only
        // acknowledge successfully parsed files after endTransaction() returns successfully.
        dbHelper.acknowledgeMigrationsCommitted(pendingMigrations)
        if (insertedAny) {
            recordPairingStateChanged(context)
        }
        LimeLog.info("Successfully migrated ${pendingMigrations.computers.size} computers")
    }

    private fun hasComputerUuid(uuid: String): Boolean {
        computerDb.query(
            COMPUTER_TABLE_NAME, arrayOf(COMPUTER_UUID_COLUMN_NAME),
            "$COMPUTER_UUID_COLUMN_NAME=?", arrayOf(uuid), null, null, null, "1"
        ).use { cursor ->
            return cursor.moveToFirst()
        }
    }

    fun deleteComputer(details: ComputerDetails) {
        val deleted = computerDb.delete(COMPUTER_TABLE_NAME, "$COMPUTER_UUID_COLUMN_NAME=?", arrayOf(details.uuid))
        if (deleted > 0) {
            recordPairingStateChanged(context)
        }
    }

    fun updateComputer(details: ComputerDetails): Boolean = storeComputer(details, recordPairingChange = true)

    private fun storeComputer(details: ComputerDetails, recordPairingChange: Boolean): Boolean {
        val previousDetails = if (recordPairingChange) details.uuid?.let { getComputerByUUID(it) } else null
        val values = ContentValues()
        values.put(COMPUTER_UUID_COLUMN_NAME, details.uuid)
        values.put(COMPUTER_NAME_COLUMN_NAME, details.name)

        try {
            val addresses = JSONObject()
            addresses.put(AddressFields.LOCAL, tupleToJson(details.localAddress))
            addresses.put(AddressFields.REMOTE, tupleToJson(details.remoteAddress))
            if (details.remoteAddress != null && details.remoteAddressFromStun) {
                addresses.put(AddressFields.REMOTE_FROM_STUN, true)
            }
            addresses.put(AddressFields.MANUAL, tupleToJson(details.manualAddress))
            addresses.put(AddressFields.IPv6, tupleToJson(details.ipv6Address))
            addresses.put(AddressFields.IPv6_DISABLED, details.ipv6Disabled)
            // 仅持久化非默认值，保持 JSON 紧凑；读取端会 fallback 到 0/null。
            if (details.httpsPort != 0) {
                addresses.put(AddressFields.HTTPS_PORT, details.httpsPort)
            }
            tupleToJson(details.activeAddress)?.let {
                addresses.put(AddressFields.LAST_ACTIVE, it)
            }
            values.put(ADDRESSES_COLUMN_NAME, addresses.toString())
        } catch (e: JSONException) {
            throw RuntimeException(e)
        }

        values.put(MAC_ADDRESS_COLUMN_NAME, details.macAddress)
        try {
            if (details.serverCert != null) {
                values.put(SERVER_CERT_COLUMN_NAME, details.serverCert!!.encoded)
            } else {
                values.put(SERVER_CERT_COLUMN_NAME, null as ByteArray?)
            }
        } catch (e: CertificateEncodingException) {
            values.put(SERVER_CERT_COLUMN_NAME, null as ByteArray?)
            e.printStackTrace()
        }
        val updated = -1L != computerDb.insertWithOnConflict(
            COMPUTER_TABLE_NAME, null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
        if (updated && recordPairingChange && hasPersistentComputerChanged(previousDetails, details)) {
            recordPairingStateChanged(context)
        }
        return updated
    }

    private fun hasPersistentComputerChanged(previous: ComputerDetails?, current: ComputerDetails): Boolean {
        if (previous == null) return true
        return previous.uuid != current.uuid ||
                previous.name != current.name ||
                previous.localAddress != current.localAddress ||
                previous.remoteAddress != current.remoteAddress ||
                previous.remoteAddressFromStun != current.remoteAddressFromStun ||
                previous.manualAddress != current.manualAddress ||
                previous.ipv6Address != current.ipv6Address ||
                previous.ipv6Disabled != current.ipv6Disabled ||
                previous.activeAddress != current.activeAddress ||
                previous.httpsPort != current.httpsPort ||
                previous.macAddress != current.macAddress ||
                !sameCertificate(previous, current)
    }

    private fun sameCertificate(left: ComputerDetails, right: ComputerDetails): Boolean {
        val leftBytes = encodedCertificate(left)
        val rightBytes = encodedCertificate(right)
        return when {
            leftBytes == null && rightBytes == null -> true
            leftBytes == null || rightBytes == null -> false
            else -> leftBytes.contentEquals(rightBytes)
        }
    }

    private fun encodedCertificate(details: ComputerDetails): ByteArray? {
        return try {
            details.serverCert?.encoded
        } catch (_: CertificateEncodingException) {
            null
        }
    }

    private fun getComputerFromCursor(c: android.database.Cursor): ComputerDetails {
        val details = ComputerDetails()

        details.uuid = c.getString(0)
        details.name = c.getString(1)
        try {
            val addresses = JSONObject(c.getString(2))
            details.localAddress = tupleFromJson(addresses, AddressFields.LOCAL)
            details.remoteAddress = tupleFromJson(addresses, AddressFields.REMOTE)
            details.remoteAddressFromStun = details.remoteAddress != null &&
                addresses.optBoolean(AddressFields.REMOTE_FROM_STUN, false)
            details.manualAddress = tupleFromJson(addresses, AddressFields.MANUAL)
            details.ipv6Address = tupleFromJson(addresses, AddressFields.IPv6)
            details.ipv6Disabled = addresses.optBoolean(AddressFields.IPv6_DISABLED, false)
            // 旧记录没有这两个字段，fallback 到 0 / null 让 first-poll 走原本的慢路径，
            // 然后 updateComputer 会把新值写回，下次冷启动起就能命中快路径。
            details.httpsPort = addresses.optInt(AddressFields.HTTPS_PORT, 0)
            details.activeAddress = tupleFromJson(addresses, AddressFields.LAST_ACTIVE)
        } catch (e: JSONException) {
            throw RuntimeException(e)
        }

        details.externalPort = details.remoteAddress?.port ?: NvHTTP.DEFAULT_HTTP_PORT
        details.macAddress = c.getString(3)

        try {
            val derCertData = c.getBlob(4)
            if (derCertData != null) {
                details.serverCert = CertificateFactory.getInstance("X.509")
                    .generateCertificate(ByteArrayInputStream(derCertData)) as X509Certificate
                details.pairState = PairingManager.PairState.PAIRED
            }
        } catch (_: CertificateException) {
        }

        details.state = ComputerDetails.State.UNKNOWN

        return details
    }

    fun getAllComputers(): List<ComputerDetails> {
        computerDb.rawQuery("SELECT * FROM $COMPUTER_TABLE_NAME", null).use { c ->
            val computerList = LinkedList<ComputerDetails>()
            while (c.moveToNext()) {
                computerList.add(getComputerFromCursor(c))
            }
            return computerList
        }
    }

    fun getComputerByName(name: String): ComputerDetails? {
        computerDb.query(
            COMPUTER_TABLE_NAME, null, "$COMPUTER_NAME_COLUMN_NAME=?",
            arrayOf(name), null, null, null
        ).use { c ->
            if (!c.moveToFirst()) {
                return null
            }
            return getComputerFromCursor(c)
        }
    }

    fun getComputerByUUID(uuid: String): ComputerDetails? {
        computerDb.query(
            COMPUTER_TABLE_NAME, null, "$COMPUTER_UUID_COLUMN_NAME=?",
            arrayOf(uuid), null, null, null
        ).use { c ->
            if (!c.moveToFirst()) {
                return null
            }
            return getComputerFromCursor(c)
        }
    }

    companion object {
        private const val COMPUTER_TABLE_NAME = "Computers"
        private const val COMPUTER_UUID_COLUMN_NAME = "UUID"
        private const val COMPUTER_NAME_COLUMN_NAME = "ComputerName"
        private const val ADDRESSES_COLUMN_NAME = "Addresses"
        private const val MAC_ADDRESS_COLUMN_NAME = "MacAddress"
        private const val SERVER_CERT_COLUMN_NAME = "ServerCert"

        @Throws(JSONException::class)
        fun tupleToJson(tuple: ComputerDetails.AddressTuple?): JSONObject? {
            if (tuple == null) {
                return null
            }
            val json = JSONObject()
            json.put(AddressFields.ADDRESS, tuple.address)
            json.put(AddressFields.PORT, tuple.port)
            return json
        }

        @Throws(JSONException::class)
        fun tupleFromJson(json: JSONObject, name: String): ComputerDetails.AddressTuple? {
            if (!json.has(name)) {
                return null
            }
            val address = json.getJSONObject(name)
            return ComputerDetails.AddressTuple(
                address.getString(AddressFields.ADDRESS), address.getInt(AddressFields.PORT)
            )
        }
    }
}

/** Selects import rows while the caller owns the target database transaction. */
internal object ComputerMigrationImport {
    fun apply(
        computers: List<ComputerDetails>,
        hasComputerUuid: (String) -> Boolean,
        insert: (ComputerDetails) -> Boolean
    ): Boolean {
        for (computer in computers) {
            val uuid = computer.uuid?.takeIf { it.isNotBlank() } ?: return false
            // Current rows and newer legacy rows already imported in this transaction win.
            if (!hasComputerUuid(uuid) && !insert(computer)) return false
        }
        return true
    }
}
