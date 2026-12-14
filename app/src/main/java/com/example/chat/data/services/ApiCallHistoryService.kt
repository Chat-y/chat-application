package com.example.chat.data.services

import com.example.chat.core.util.parseIsoToInstant
import com.example.chat.data.api.ApiAccountRoutingCanonicalizer
import com.example.chat.data.api.ApiAccountScope
import com.example.chat.data.api.ApiCallHistoryClient
import com.example.chat.domain.models.CallDirection
import com.example.chat.domain.models.CallOutcome
import com.example.chat.domain.models.CallRecord
import com.example.chat.domain.models.CallType
import com.example.chat.domain.models.callConnectionEvidence
import com.example.chat.domain.models.callOutcomeFromStatus
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Call history plane (research 5.4): the Calls tab reads GET /calls/history
 *  through this service instead of the dead Supabase call_sessions query.
 *  Entries are per-viewer; delete hides a row only for this user.
 *
 *  14 Dec 2026 (call-history audit): the service now owns the whole log state -
 *  first page, paged older pages, a loading/stale flag, change listeners, and a
 *  small local mirror of calls this device ended. The UI reads it and redraws on
 *  [addListener] instead of loading once per composition. */
class ApiCallHistoryService(
    private val currentScope: () -> ApiAccountScope,
    private val clientFor: (ApiAccountScope) -> ApiCallHistoryClient,
    private val withScope: (ApiAccountScope, () -> Unit) -> Boolean,
    private val notifyChanged: () -> Unit = {},
    /** 14 Dec 2026: durable local mirror of terminal call records. Null keeps the
     *  service server-only (the old behaviour) for callers that do not wire it. */
    private val localStore: LocalCallRecordStore? = null,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
) {
    private data class Snapshot(
        val owner: ApiAccountScope? = null,
        val records: List<CallRecord> = emptyList(),
        val server: List<CallRecord> = emptyList(),
        val local: List<CallRecord> = emptyList(),
        val error: Throwable? = null,
        val cursor: String? = null,
        val loading: Boolean = false,
        val loadingMore: Boolean = false,
        val loadedAtMillis: Long = 0L,
    ) {
        /** True when this row came from the server, so only it can be deleted there. */
        fun isServerBacked(id: String): Boolean = server.any { it.id == id }
    }
    @Volatile private var snapshot = Snapshot()
    private val stateLock = Any()
    private val epoch = java.util.concurrent.atomic.AtomicLong()
    private val operations = kotlinx.coroutines.sync.Mutex()
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    private fun visible(): Snapshot = snapshot.takeIf { it.owner === currentScope() } ?: Snapshot()
    val records: List<CallRecord> get() = visible().records
    val lastError: Throwable? get() = visible().error
    val nextCursor: String? get() = visible().cursor
    /** 14 Dec 2026: the cursor is now consumed - true while older pages remain. */
    val hasMore: Boolean get() = visible().cursor != null
    /** True while the first page is being (re)loaded; the list keeps the last rows. */
    val isLoading: Boolean get() = visible().loading
    val isLoadingMore: Boolean get() = visible().loadingMore
    val lastLoadedAtMillis: Long get() = visible().loadedAtMillis

    /** 14 Dec 2026: hosts redraw from these instead of bumping a local revision. */
    fun addListener(listener: () -> Unit) { listeners.add(listener) }
    fun removeListener(listener: () -> Unit) { listeners.remove(listener) }
    private fun fireChanged() {
        notifyChanged()
        for (listener in listeners) runCatching { listener() }
    }

    private fun publish(owner: ApiAccountScope, version: Long, value: Snapshot): Boolean {
        var applied = false
        withScope(owner) { synchronized(stateLock) { if (epoch.get() == version) { snapshot = value; applied = true } } }
        if (applied) fireChanged()
        return applied
    }
    suspend fun start() = refresh()
    suspend fun retry() = refresh()

    /** Skips a refresh that is already running or newer than [maxAgeMillis]. */
    suspend fun refreshIfStale(maxAgeMillis: Long = STALE_AFTER_MS) {
        if (isLoading) return
        if (nowMillis() - lastLoadedAtMillis < maxAgeMillis) return
        refresh()
    }

    suspend fun refresh() = operations.withLock {
        val owner = currentScope()
        val uid = owner.userId
        if (uid.isNullOrBlank() || owner.token.isNullOrBlank()) { stop(); return@withLock }
        val version = epoch.get()
        val previous = snapshot.takeIf { it.owner === owner }
            ?: build(owner, emptyList(), loadLocal(owner), null, null, false, false, 0L)
        // 14 Dec 2026: a first load now reports itself instead of looking empty.
        publish(owner, version, build(owner, previous.server, previous.local, previous.error, previous.cursor, true, false, previous.loadedAtMillis))
        try {
            val client = clientFor(owner)
            val page = withContext(Dispatchers.IO) { client.history(limit = PAGE_SIZE) }
            val server = page.entries.mapNotNull { mapEntry(it, uid) }
            val serverIds = server.mapTo(HashSet(server.size)) { it.id }
            // 14 Dec 2026 (review fix): a mirrored row is keyed by the client's call UUID, while the
            // server's row id is the CallLog uid and the call id travels in its own field
            // (`_log_view` returns "id": str(log.uid) and "call_id": log.call_cid). Matching on the row
            // id alone therefore never matched, and every call this device ended showed twice. Match the
            // call id as well; the mirror keeps its own id for the row it owns.
            val serverCallIds = page.entries.mapTo(HashSet(page.entries.size)) { it.callId }
            // Server wins: drop mirrored rows the server already knows about.
            val local = previous.local.filterNot { it.id in serverIds || it.id in serverCallIds }
            if (local.size != previous.local.size) saveLocal(owner, local)
            publish(owner, version, build(owner, server, local, null, page.nextCursor, false, false, nowMillis()))
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            // 14 Dec 2026: keep the last good rows and publish the failure, so the UI can
            // show a stale banner instead of silently pretending the list is current.
            publish(owner, version, build(owner, previous.server, previous.local, failure, previous.cursor, false, false, previous.loadedAtMillis))
        }
        Unit
    }

    /** 14 Dec 2026: older page for the cursor the server returned last time. */
    suspend fun loadMore() = operations.withLock {
        val owner = currentScope()
        val uid = owner.userId
        if (uid.isNullOrBlank() || owner.token.isNullOrBlank()) return@withLock
        val current = snapshot.takeIf { it.owner === owner } ?: return@withLock
        val cursor = current.cursor ?: return@withLock
        if (current.loadingMore) return@withLock
        val version = epoch.get()
        publish(owner, version, build(owner, current.server, current.local, current.error, cursor, current.loading, true, current.loadedAtMillis))
        try {
            val client = clientFor(owner)
            val page = withContext(Dispatchers.IO) { client.history(limit = PAGE_SIZE, before = cursor) }
            val known = current.server.mapTo(HashSet(current.server.size)) { it.id }
            val server = current.server + page.entries.mapNotNull { mapEntry(it, uid) }.filterNot { it.id in known }
            publish(owner, version, build(owner, server, current.local, null, page.nextCursor, false, false, current.loadedAtMillis))
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            publish(owner, version, build(owner, current.server, current.local, failure, cursor, false, false, current.loadedAtMillis))
        }
        Unit
    }

    suspend fun deleteEntry(record: CallRecord) = operations.withLock {
        val owner = currentScope()
        val version = epoch.get()
        val previous = snapshot
        check(previous.owner === owner) { "Account or call history changed. Refresh first." }
        if (previous.records.none { it.id == record.id }) return@withLock
        val serverBacked = previous.isServerBacked(record.id)
        val local = previous.local.filterNot { it.id == record.id }
        if (local.size != previous.local.size) saveLocal(owner, local)
        check(publish(owner, version, build(owner, previous.server.filterNot { it.id == record.id }, local, null, previous.cursor, previous.loading, previous.loadingMore, previous.loadedAtMillis))) { "Account changed." }
        // 14 Dec 2026: a row only this device recorded has nothing to delete on the server.
        if (!serverBacked) return@withLock
        try {
            val client = clientFor(owner)
            withContext(Dispatchers.IO) { client.deleteEntry(record.id) }
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            publish(owner, version, previous); throw cancel
        } catch (error: Exception) {
            publish(owner, version, previous.copy(error = error)); throw error
        }
    }
    suspend fun clearAll() = operations.withLock {
        val owner = currentScope()
        val version = epoch.get()
        val previous = snapshot
        check(previous.owner === owner) { "Account changed. Refresh first." }
        saveLocal(owner, emptyList())
        check(publish(owner, version, Snapshot(owner))) { "Account changed." }
        try {
            val client = clientFor(owner)
            withContext(Dispatchers.IO) { client.clear() }
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            saveLocal(owner, previous.local); publish(owner, version, previous); throw cancel
        } catch (error: Exception) {
            // 14 Dec 2026: a refused clear must not also wipe the local mirror.
            saveLocal(owner, previous.local)
            publish(owner, version, previous.copy(error = error)); throw error
        }
    }
    fun stop() {
        synchronized(stateLock) {
            epoch.incrementAndGet()
            snapshot = Snapshot()
        }
        fireChanged()
    }

    /**
     * 14 Dec 2026: the terminal-call sink. There is no client create endpoint on
     * [ApiCallHistoryClient] (only list/delete/clear), so this can only be a local
     * mirror: the row shows even when the history fetch or the server's own write
     * failed. A mirrored row is dropped as soon as the server returns the same id,
     * and it is capped by age and count so the store cannot grow without bound.
     */
    fun recordLocally(record: CallRecord) {
        val owner = currentScope()
        if (owner.userId.isNullOrBlank()) return
        val row = normalizeLocalOutcome(record)
        val local = (loadLocal(owner).filterNot { it.id == row.id } + row)
            .sortedByDescending { it.timestamp }
            .take(MAX_LOCAL_RECORDS)
        saveLocal(owner, local)
        synchronized(stateLock) {
            val current = snapshot.takeIf { it.owner === owner }
                ?: build(owner, emptyList(), emptyList(), null, null, false, false, 0L)
            snapshot = build(owner, current.server, local, current.error, current.cursor, current.loading, current.loadingMore, current.loadedAtMillis)
        }
        fireChanged()
    }

    private fun build(
        owner: ApiAccountScope,
        server: List<CallRecord>,
        local: List<CallRecord>,
        error: Throwable?,
        cursor: String?,
        loading: Boolean,
        loadingMore: Boolean,
        loadedAtMillis: Long,
    ): Snapshot {
        val serverIds = server.mapTo(HashSet(server.size)) { it.id }
        val merged = ArrayList<CallRecord>(server.size + local.size)
        merged.addAll(server)
        for (row in local) if (row.id !in serverIds) merged.add(row)
        merged.sortByDescending { it.timestamp }
        return Snapshot(owner, merged, server, local, error, cursor, loading, loadingMore, loadedAtMillis)
    }

    private fun accountKeyOf(owner: ApiAccountScope): String? =
        ApiAccountRoutingCanonicalizer.accountKey(owner.tenantId, owner.baseUrl, owner.userId.orEmpty())

    private fun loadLocal(owner: ApiAccountScope): List<CallRecord> {
        val store = localStore ?: return emptyList()
        val key = accountKeyOf(owner) ?: return emptyList()
        val cutoff = nowMillis() - LOCAL_MAX_AGE_MS
        return store.load(key)
            .filter { it.timestamp.toEpochMilli() >= cutoff }
            .sortedByDescending { it.timestamp }
            .take(MAX_LOCAL_RECORDS)
    }

    private fun saveLocal(owner: ApiAccountScope, rows: List<CallRecord>) {
        val store = localStore ?: return
        val key = accountKeyOf(owner) ?: return
        runCatching { store.save(key, rows.take(MAX_LOCAL_RECORDS)) }
    }

    companion object {
        /** Page size for both the first page and each older page. */
        const val PAGE_SIZE = 50
        /** A refresh closer together than this is skipped by [refreshIfStale]. */
        const val STALE_AFTER_MS = 15_000L
        /** Mirror bounds: newest N rows, nothing older than this. */
        const val MAX_LOCAL_RECORDS = 20
        const val LOCAL_MAX_AGE_MS = 24L * 60L * 60L * 1000L

        /**
         * 14 Dec 2026, settled product decision: a caller who hangs up before the
         * callee answers is Missed, not Cancelled. The server already records that
         * as missed; a record captured on this device can still arrive as cancelled,
         * so the mirrored row is normalized. An explicit decline is left alone -
         * declined and missed must stay two different things.
         */
        internal fun normalizeLocalOutcome(record: CallRecord): CallRecord =
            if (record.direction != CallDirection.outgoing &&
                record.outcome == CallOutcome.cancelled &&
                record.wasConnected != true
            ) record.copy(outcome = CallOutcome.missed) else record

        /** Server entry -> the app's existing CallRecord row model. The
         *  server derives direction per viewer; an incoming call that was not
         *  answered shows as missed (WhatsApp-faithful, matches the old
         *  mapper's missedInbound rule). The terminal outcome is kept as the
         *  server reported it: declined stays declined. */
        fun mapEntry(entry: ApiCallHistoryClient.CallEntry, currentUserId: String): CallRecord? {
            if (entry.otherUserId.isEmpty()) return null
            val outgoing = entry.direction == "outgoing"
            return CallRecord(
                id = entry.id,
                callerId = if (outgoing) currentUserId else entry.otherUserId,
                participantIds = listOf(currentUserId, entry.otherUserId),
                type = if (entry.kind == "video") CallType.video else CallType.voice,
                direction = when {
                    outgoing -> CallDirection.outgoing
                    entry.status == "answered" -> CallDirection.incoming
                    else -> CallDirection.missed
                },
                timestamp = parseIsoToInstant(entry.startedAt) ?: Instant.now(),
                durationSeconds = entry.durationSec.toLong().coerceIn(0, 86400),
                isEncrypted = true,
                remoteDisplayName = entry.otherDisplayName?.trim()?.takeIf { it.isNotEmpty() },
                remoteUsername = entry.otherUsername?.trim()?.takeIf { it.isNotEmpty() },
                outcome = callOutcomeFromStatus(entry.status),
                wasConnected = callConnectionEvidence(entry.status, entry.durationSec.toLong()),
            )
        }
    }
}

/**
 * 14 Dec 2026: small durable mirror of the calls this device ended, keyed per
 * account. Backed by SharedPreferences so it needs no schema, no migration and no
 * new dependency. The server stays authoritative: a mirrored row disappears the
 * moment the history page returns the same id, and the whole store is bounded.
 */
class LocalCallRecordStore(private val prefs: () -> android.content.SharedPreferences?) {

    fun load(accountKey: String): List<CallRecord> = decode(prefs()?.getString(key(accountKey), null))

    fun save(accountKey: String, records: List<CallRecord>) {
        val store = prefs() ?: return
        store.edit().putString(key(accountKey), encode(records)).apply()
    }

    private fun key(accountKey: String): String = PREFIX + accountKey

    private fun encode(records: List<CallRecord>): String {
        val array = JSONArray()
        for (row in records) {
            array.put(JSONObject().apply {
                put("id", row.id)
                put("callerId", row.callerId)
                put("participants", JSONArray(row.participantIds))
                put("type", row.type.name)
                put("direction", row.direction.name)
                put("timestamp", row.timestamp.toString())
                put("duration", row.durationSeconds)
                put("encrypted", row.isEncrypted)
                put("displayName", row.remoteDisplayName ?: JSONObject.NULL)
                put("username", row.remoteUsername ?: JSONObject.NULL)
                put("outcome", row.outcome?.name ?: JSONObject.NULL)
                put("connected", row.wasConnected ?: JSONObject.NULL)
            })
        }
        return array.toString()
    }

    private fun decode(raw: String?): List<CallRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val row = array.optJSONObject(index) ?: return@mapNotNull null
                val id = row.optString("id").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                CallRecord(
                    id = id,
                    callerId = row.optString("callerId"),
                    participantIds = row.optJSONArray("participants")?.let { list ->
                        (0 until list.length()).map { list.optString(it) }
                    } ?: emptyList(),
                    type = runCatching { CallType.valueOf(row.optString("type")) }.getOrDefault(CallType.voice),
                    direction = runCatching { CallDirection.valueOf(row.optString("direction")) }
                        .getOrDefault(CallDirection.outgoing),
                    timestamp = parseIsoToInstant(row.optString("timestamp")) ?: Instant.EPOCH,
                    durationSeconds = row.optLong("duration", 0L),
                    isEncrypted = row.optBoolean("encrypted", true),
                    remoteDisplayName = if (row.isNull("displayName")) null else row.optString("displayName"),
                    remoteUsername = if (row.isNull("username")) null else row.optString("username"),
                    outcome = if (row.isNull("outcome")) null else runCatching {
                        CallOutcome.valueOf(row.optString("outcome"))
                    }.getOrNull(),
                    wasConnected = if (row.isNull("connected")) null else row.optBoolean("connected"),
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private companion object {
        const val PREFIX = "call_log_local:"
    }
}
