package org.sipster.platform

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import android.provider.ContactsContract
import android.util.Log
import com.russhwolf.settings.Settings
import com.russhwolf.settings.set
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.sipster.storage.CallDirection
import org.sipster.storage.ContactEntry
import org.sipster.storage.SipStorage
import java.util.Locale

/**
 * Synchronizes Android [ContactsContract] phone contacts and [CallLog] history into [SipStorage]
 * whenever the corresponding runtime permissions are granted.
 */
object AndroidContactsSync {

    private const val TAG = "AndroidContactsSync"
    private const val SOURCE_ANDROID = "android"
    private const val ACCOUNT_ANDROID_CALLLOG = "android_call_log"
    private const val KEY_LAST_CALLLOG_SYNC_MS = "android_last_calllog_sync_ms"

    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun syncAsync(context: Context, storage: SipStorage, settings: Settings) {
        val appContext = context.applicationContext
        syncScope.launch {
            syncContacts(appContext, storage)
            syncCallLog(appContext, storage, settings)
        }
    }

    fun syncContacts(context: Context, storage: SipStorage, limit: Int = 500): Int {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return 0
        }

        val contacts = ArrayList<ContactEntry>()
        val seen = HashSet<String>()
        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone._ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                ),
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE NOCASE ASC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone._ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && contacts.size < limit) {
                    val number = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                    if (number.isEmpty()) continue
                    val rawName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                    val displayName = rawName.ifEmpty { number }
                    val normalizedKey = "${displayName.lowercase(Locale.ROOT)}|${normalizeDigitsKey(number)}"
                    if (!seen.add(normalizedKey)) continue

                    val rowId = if (idIdx >= 0) cursor.getLong(idIdx) else contacts.size.toLong()
                    contacts.add(
                        ContactEntry(
                            id = "android_$rowId",
                            displayName = displayName,
                            number = number,
                            t9Digits = SipStorage.computeT9Digits(displayName),
                            source = SOURCE_ANDROID,
                        ),
                    )
                }
            }
            storage.replaceContactsForSource(SOURCE_ANDROID, contacts)
        }.onFailure { err ->
            Log.w(TAG, "ContactsContract sync failed: ${err.message}")
        }
        return contacts.size
    }

    fun syncCallLog(
        context: Context,
        storage: SipStorage,
        settings: Settings,
        limit: Int = 80,
    ): Int {
        if (context.checkSelfPermission(Manifest.permission.READ_CALL_LOG) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return 0
        }

        val lastSyncMs = settings.getLong(KEY_LAST_CALLLOG_SYNC_MS, 0L)
        val existingKeys = storage.getRecentCalls(200)
            .map { "${SipStorage.cleanSipNumber(it.number)}|${it.startedAt / 1_000L}" }
            .toHashSet()

        var imported = 0
        var newestTimestamp = lastSyncMs

        runCatching {
            val selection = if (lastSyncMs > 0L) "${CallLog.Calls.DATE} > ?" else null
            val selectionArgs = if (lastSyncMs > 0L) arrayOf(lastSyncMs.toString()) else null
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(
                    CallLog.Calls.NUMBER,
                    CallLog.Calls.CACHED_NAME,
                    CallLog.Calls.TYPE,
                    CallLog.Calls.DATE,
                    CallLog.Calls.DURATION,
                    CallLog.Calls.PHONE_ACCOUNT_COMPONENT_NAME,
                ),
                selection,
                selectionArgs,
                "${CallLog.Calls.DATE} DESC",
            )?.use { cursor ->
                val numIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)
                val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)
                val durIdx = cursor.getColumnIndex(CallLog.Calls.DURATION)
                val acctIdx = cursor.getColumnIndex(CallLog.Calls.PHONE_ACCOUNT_COMPONENT_NAME)

                var scanned = 0
                while (cursor.moveToNext() && scanned < limit) {
                    scanned++
                    val number = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                    if (number.isEmpty()) continue
                    val startedAt = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                    if (startedAt <= lastSyncMs) continue
                    if (startedAt > newestTimestamp) newestTimestamp = startedAt

                    // Skip entries already created by SIPster's own ConnectionService or SipRepository.
                    val accountComp = if (acctIdx >= 0) cursor.getString(acctIdx).orEmpty() else ""
                    if (accountComp.contains(context.packageName, ignoreCase = true)) continue

                    val dedupKey = "${SipStorage.cleanSipNumber(number)}|${startedAt / 1_000L}"
                    if (!existingKeys.add(dedupKey)) continue

                    val cachedName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                    val type = if (typeIdx >= 0) cursor.getInt(typeIdx) else CallLog.Calls.OUTGOING_TYPE
                    val durationSec = if (durIdx >= 0) cursor.getLong(durIdx).coerceAtLeast(0L) else 0L
                    val direction = when (type) {
                        CallLog.Calls.INCOMING_TYPE -> CallDirection.INCOMING
                        CallLog.Calls.MISSED_TYPE,
                        CallLog.Calls.REJECTED_TYPE,
                        -> CallDirection.MISSED
                        else -> CallDirection.OUTGOING
                    }

                    storage.recordCall(
                        number = number,
                        displayName = cachedName,
                        direction = direction,
                        startedAt = startedAt,
                        durationSec = durationSec,
                        accountId = ACCOUNT_ANDROID_CALLLOG,
                    )
                    imported++
                }
            }
            if (newestTimestamp > lastSyncMs) {
                settings[KEY_LAST_CALLLOG_SYNC_MS] = newestTimestamp
            }
        }.onFailure { err ->
            Log.w(TAG, "CallLog sync failed: ${err.message}")
        }
        return imported
    }

    private fun normalizeDigitsKey(number: String): String {
        val digits = number.filter { it.isDigit() }
        return if (digits.isNotEmpty()) digits else number.trim().lowercase(Locale.ROOT)
    }
}
