package com.pokerlanka.mixflix.core.sync

import android.content.Context
import androidx.annotation.StringRes
import androidx.room.withTransaction
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.WriteBatch
import com.pokerlanka.mixflix.BuildConfig
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.account.GUEST_PROFILE_ID
import com.pokerlanka.mixflix.core.account.MAX_PROFILES
import com.pokerlanka.mixflix.core.database.AppDatabase
import com.pokerlanka.mixflix.core.database.ProfileEntity
import com.pokerlanka.mixflix.core.database.WatchHistoryEntity
import com.pokerlanka.mixflix.core.database.WatchedEntity
import com.pokerlanka.mixflix.core.database.WatchlistEntity
import com.pokerlanka.mixflix.core.util.AppLog
import com.pokerlanka.mixflix.core.util.suspendRunCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/** Whether this device syncs with a Google account. */
sealed interface SyncStatus {
    /** This build has no Firebase set-up (no google-services.json), so sync can't be used. */
    data object NotConfigured : SyncStatus

    data object Off : SyncStatus

    data object Connecting : SyncStatus

    data class On(val email: String) : SyncStatus

    /** Connected before, but the Google sign-in on this device has ended. */
    data class SignInAgain(val email: String) : SyncStatus
}

/** A sync failure with a message for the viewer. */
class SyncException(@StringRes val messageRes: Int, cause: Throwable? = null) : Exception(cause)

data class ConnectOutcome(
    /** False when this device was the first to connect to the Google account. */
    val accountExisted: Boolean,
    /** Each local profile id before the merge to its id after; a missing id was dropped. */
    val profileTarget: Map<String, String>
)

/**
 * Keeps the account, profiles, watchlists, Watched lists and Continue Watching the same on
 * every device signed in to the same Google account, through Cloud Firestore.
 *
 * The local database stays what the screens read. Local changes are written to the cloud as
 * they happen; Firestore queues them while offline. Changes from other devices arrive through
 * listeners while the app is in front, and the newest copy of each item wins.
 */
class SyncManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val db = AppDatabase.getInstance(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    val isConfigured: Boolean = BuildConfig.GOOGLE_SERVICES_CONFIGURED &&
        runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }.getOrDefault(false)

    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    private val _status = MutableStateFlow<SyncStatus>(if (isConfigured) SyncStatus.Off else SyncStatus.NotConfigured)
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    /** The Google account changes are written to; null while not syncing. */
    @Volatile
    private var activeUid: String? = null

    @Volatile
    private var inForeground = false

    private val registrations = mutableListOf<ListenerRegistration>()
    private var attachCount = 0

    /** Snapshot work, done one at a time in the order it arrived. */
    private val applyQueue = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    // State of the current set of listeners. Read and written only by work in [applyQueue].
    private var generation = 0
    private var listenStartedAt = 0L
    private val serverSeen = HashSet<String>()
    private var accountPassDone = false
    private var cloudWasEmpty = false
    private val deferredPasses = mutableListOf<suspend () -> Unit>()

    private val historyLastPush = ConcurrentHashMap<String, Long>()
    private val historyPending = ConcurrentHashMap<String, WatchHistoryEntity>()
    private val historyJobs = ConcurrentHashMap<String, Job>()

    @Volatile
    private var lastSyncNoted = 0L

    // ---- Lifecycle ---------------------------------------------------------------------

    /** The app came to the front: listen for changes from other devices. */
    fun resume() {
        inForeground = true
        scope.launch { lock.withLock { updateListeners() } }
    }

    /** The app went to the back: stop listening. Local changes are still written. */
    fun pause() {
        inForeground = false
        scope.launch { lock.withLock { updateListeners() } }
    }

    /** Signs in to Firebase with a Google ID token, merges this device's data with the account's, and starts syncing. */
    suspend fun connect(idToken: String): ConnectOutcome = lock.withLock {
        if (!isConfigured) throw SyncException(R.string.sync_error_not_configured)
        _status.value = SyncStatus.Connecting
        try {
            val user = try {
                auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await().user
            } catch (e: FirebaseNetworkException) {
                throw SyncException(R.string.sync_error_offline, e)
            } ?: throw SyncException(R.string.sync_error_sign_in)
            val outcome = try {
                reconcile(user.uid)
            } catch (e: Throwable) {
                auth.signOut()
                throw e
            }
            db.accountDao().get()?.let {
                db.accountDao().upsert(
                    it.copy(googleUid = user.uid, googleEmail = user.email, lastSyncedAt = System.currentTimeMillis())
                )
            }
            detach()
            updateListeners()
            AppLog.i("Sync connected; account existed: ${outcome.accountExisted}")
            outcome
        } catch (e: Throwable) {
            readyUid()
            throw when (e) {
                is SyncException -> e
                is FirebaseFirestoreException ->
                    if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE) SyncException(R.string.sync_error_offline, e)
                    else SyncException(R.string.sync_error_cloud, e)
                is FirebaseNetworkException -> SyncException(R.string.sync_error_offline, e)
                else -> e
            }
        }
    }

    /** Stops syncing and signs out of Google on this device. Everything saved here stays. */
    suspend fun disconnect() = lock.withLock {
        detach()
        activeUid = null
        historyJobs.values.forEach { it.cancel() }
        historyJobs.clear()
        historyPending.clear()
        if (isConfigured) runCatching { auth.signOut() }
        db.accountDao().get()?.let { db.accountDao().upsert(it.copy(googleUid = null, googleEmail = null)) }
        _status.value = if (isConfigured) SyncStatus.Off else SyncStatus.NotConfigured
    }

    /** Sends waiting changes and checks the cloud again. False when the cloud did not answer in time. */
    suspend fun syncNow(): Boolean = lock.withLock {
        if (readyUid() == null) return@withLock false
        flushHistory()
        val sent = withTimeoutOrNull(SYNC_NOW_TIMEOUT_MS) {
            suspendRunCatching { firestore.waitForPendingWrites().await() }.isSuccess
        } ?: false
        detach()
        updateListeners()
        sent
    }

    // ---- Writes from this device -------------------------------------------------------

    fun pushAccount(name: String, pinHash: String?, updatedAt: Long) = write { user ->
        user.set(SyncCodec.account(SyncedAccount(name, pinHash, updatedAt)))
    }

    fun pushProfile(profile: ProfileEntity) = write { user ->
        user.collection(PROFILES).document(profile.id).set(SyncCodec.profile(profile))
    }

    /** Removes a profile and everything in its lists from the cloud. */
    fun removeProfile(profileId: String) {
        val uid = activeUid ?: return
        historyPending.keys.filter { it.startsWith("${profileId}__") }.forEach { id ->
            historyPending.remove(id)
            historyJobs.remove(id)?.cancel()
        }
        scope.launch {
            suspendRunCatching {
                val user = userDoc(uid)
                val refs = mutableListOf(user.collection(PROFILES).document(profileId))
                for (name in ITEM_COLLECTIONS) {
                    refs += user.collection(name).whereEqualTo("profileId", profileId).get().await().documents.map { it.reference }
                }
                commitInBatches(refs.map { ref -> { b: WriteBatch -> b.delete(ref) } })
            }.onFailure { AppLog.w("Could not remove profile $profileId from the cloud", it) }
        }
    }

    fun pushWatchlist(item: WatchlistEntity) = write { user ->
        user.collection(WATCHLIST).document(SyncCodec.itemDocId(item.profileId, item.key)).set(SyncCodec.watchlist(item))
    }

    fun removeWatchlist(profileId: String, key: String) = write { user ->
        user.collection(WATCHLIST).document(SyncCodec.itemDocId(profileId, key)).delete()
    }

    fun pushWatched(item: WatchedEntity) = write { user ->
        user.collection(WATCHED).document(SyncCodec.itemDocId(item.profileId, item.key)).set(SyncCodec.watched(item))
    }

    fun removeWatched(profileId: String, key: String) = write { user ->
        user.collection(WATCHED).document(SyncCodec.itemDocId(profileId, key)).delete()
    }

    /**
     * Writes playback progress. The player saves every 10 seconds; the cloud gets it at most
     * once a minute per title, and at once when [immediate] (the player was closed).
     */
    fun pushHistory(item: WatchHistoryEntity, immediate: Boolean) {
        if (activeUid == null) return
        val id = SyncCodec.itemDocId(item.profileId, item.key)
        historyPending[id] = item
        if (immediate) {
            historyJobs.remove(id)?.cancel()
            sendHistory(id)
            return
        }
        if (historyJobs[id]?.isActive == true) return
        val wait = (historyLastPush[id] ?: 0L) + HISTORY_PUSH_INTERVAL_MS - System.currentTimeMillis()
        historyJobs[id] = scope.launch {
            if (wait > 0) delay(wait)
            sendHistory(id)
        }
    }

    fun removeHistory(profileId: String, key: String) {
        val id = SyncCodec.itemDocId(profileId, key)
        historyPending.remove(id)
        historyJobs.remove(id)?.cancel()
        write { user -> user.collection(HISTORY).document(id).delete() }
    }

    private fun sendHistory(id: String) {
        val item = historyPending.remove(id) ?: return
        historyLastPush[id] = System.currentTimeMillis()
        write { user -> user.collection(HISTORY).document(id).set(SyncCodec.history(item)) }
    }

    private fun flushHistory() {
        historyPending.keys.toList().forEach { id ->
            historyJobs.remove(id)?.cancel()
            sendHistory(id)
        }
    }

    private fun write(op: (DocumentReference) -> com.google.android.gms.tasks.Task<Void>) {
        val uid = activeUid ?: return
        runCatching {
            op(userDoc(uid))
                .addOnSuccessListener { noteSynced() }
                .addOnFailureListener { AppLog.w("A change could not be saved to the cloud", it) }
        }.onFailure { AppLog.w("A change could not be sent to the cloud", it) }
    }

    // ---- Listening ---------------------------------------------------------------------

    /** Checks the sign-in and sets [status]. Returns the Google account to sync with, if any. */
    private suspend fun readyUid(): String? {
        if (!isConfigured) {
            activeUid = null
            _status.value = SyncStatus.NotConfigured
            return null
        }
        val account = db.accountDao().get()
        val uid = account?.googleUid
        if (uid == null) {
            activeUid = null
            _status.value = SyncStatus.Off
            return null
        }
        val user = auth.currentUser
        if (user == null || user.uid != uid) {
            activeUid = null
            _status.value = SyncStatus.SignInAgain(account.googleEmail.orEmpty())
            return null
        }
        activeUid = uid
        _status.value = SyncStatus.On(account.googleEmail ?: user.email.orEmpty())
        return uid
    }

    private suspend fun updateListeners() {
        val uid = readyUid()
        if (uid != null && inForeground) {
            if (registrations.isEmpty()) attach(uid)
        } else {
            detach()
        }
    }

    private fun attach(uid: String) {
        val startedAt = System.currentTimeMillis()
        val gen = ++attachCount
        applyQueue.trySend {
            generation = gen
            listenStartedAt = startedAt
            serverSeen.clear()
            accountPassDone = false
            cloudWasEmpty = false
            deferredPasses.clear()
        }
        val user = userDoc(uid)
        registrations += user.addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
            when {
                error != null -> onListenError(error)
                snap != null -> enqueue(gen) { applyAccount(snap) }
            }
        }
        registrations += listen(user.collection(PROFILES), gen) { applyProfiles(it) }
        registrations += listen(user.collection(WATCHLIST), gen) { applyItems(watchlistSync, it) }
        registrations += listen(user.collection(WATCHED), gen) { applyItems(watchedSync, it) }
        registrations += listen(user.collection(HISTORY), gen) { applyItems(historySync, it) }
    }

    private fun listen(
        collection: CollectionReference,
        gen: Int,
        apply: suspend (QuerySnapshot) -> Unit
    ): ListenerRegistration =
        collection.addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
            when {
                error != null -> onListenError(error)
                snap != null -> enqueue(gen) { apply(snap) }
            }
        }

    private fun enqueue(gen: Int, work: suspend () -> Unit) {
        applyQueue.trySend { if (gen == generation) work() }
    }

    private fun detach() {
        registrations.forEach { it.remove() }
        registrations.clear()
    }

    private fun onListenError(error: FirebaseFirestoreException) {
        AppLog.w("Sync listener stopped (${error.code})", error)
        if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
            error.code == FirebaseFirestoreException.Code.UNAUTHENTICATED
        ) {
            scope.launch {
                lock.withLock {
                    detach()
                    readyUid()
                }
            }
        }
    }

    private suspend fun applyAccount(snap: DocumentSnapshot) {
        val remote = SyncCodec.accountFrom(snap.data)
        val local = db.accountDao().get()
        if (remote != null && local != null && SyncMerge.isNewer(remote.updatedAt, local.updatedAt)) {
            db.accountDao().upsert(local.copy(name = remote.name, pinHash = remote.pinHash, updatedAt = remote.updatedAt))
        }
        if (snap.metadata.isFromCache || accountPassDone) return
        if (!snap.exists()) {
            // Connecting always writes the account, so the cloud copy was cleared. Put this
            // device's back, and remove nothing here because the cloud lacks it.
            AppLog.w("The cloud account is gone; uploading this device's data again")
            cloudWasEmpty = true
            uploadEverything()
        }
        accountPassDone = true
        deferredPasses.forEach { it() }
        deferredPasses.clear()
        noteSynced()
    }

    private suspend fun applyProfiles(snap: QuerySnapshot) {
        val dao = db.profileDao()
        for (change in snap.documentChanges) {
            val id = change.document.id
            if (change.type == DocumentChange.Type.REMOVED) {
                removeProfileLocally(id)
                continue
            }
            val remote = SyncCodec.profileFrom(id, change.document.data) ?: continue
            val local = dao.get(id)
            if (SyncMerge.isNewer(remote.updatedAt, local?.updatedAt)) dao.upsert(remote)
        }
        if (snap.metadata.isFromCache || PROFILES in serverSeen) return
        serverSeen += PROFILES
        val remoteIds = snap.documents.mapTo(HashSet()) { it.id }
        val startedAt = listenStartedAt
        // Profiles gone from the cloud were deleted on another device while this one wasn't listening.
        val pass: suspend () -> Unit = {
            if (!cloudWasEmpty) {
                dao.getAll()
                    .filter { it.id !in remoteIds && it.updatedAt < startedAt }
                    .forEach { removeProfileLocally(it.id) }
            }
        }
        // Wait for the account: if the cloud turns out to be cleared, nothing here is removed.
        if (accountPassDone) pass() else deferredPasses += pass
    }

    private suspend fun removeProfileLocally(id: String) {
        db.withTransaction {
            db.watchlistDao().deleteAllFor(id)
            db.watchedDao().deleteAllFor(id)
            db.watchHistoryDao().deleteAllFor(id)
            db.profileDao().delete(id)
        }
    }

    /** How one list is read and written, so the three lists share the same sync code. */
    private class ItemSync<T>(
        val collection: String,
        val decode: (Map<String, Any?>?) -> T?,
        val encode: (T) -> Map<String, Any?>,
        val ids: (T) -> Pair<String, String>,
        val time: (T) -> Long,
        val get: suspend (String, String) -> T?,
        val put: suspend (T) -> Unit,
        val delete: suspend (String, String) -> Unit,
        val all: suspend () -> List<T>
    )

    private val watchlistSync = ItemSync(
        WATCHLIST, SyncCodec::watchlistFrom, SyncCodec::watchlist, { it.profileId to it.key }, { it.addedAt },
        db.watchlistDao()::get, db.watchlistDao()::insert, db.watchlistDao()::delete, db.watchlistDao()::getAll
    )
    private val watchedSync = ItemSync(
        WATCHED, SyncCodec::watchedFrom, SyncCodec::watched, { it.profileId to it.key }, { it.watchedAt },
        db.watchedDao()::get, db.watchedDao()::insert, db.watchedDao()::delete, db.watchedDao()::getAll
    )
    private val historySync = ItemSync(
        HISTORY, SyncCodec::historyFrom, SyncCodec::history, { it.profileId to it.key }, { it.updatedAt },
        db.watchHistoryDao()::get,
        // A copy without artwork (saved by a TV a phone cast to) keeps the poster this device has.
        { remote -> db.watchHistoryDao().run { upsert(remote.withArtworkFrom(get(remote.profileId, remote.key))) } },
        db.watchHistoryDao()::delete, db.watchHistoryDao()::getAll
    )

    private suspend fun <T> applyItems(sync: ItemSync<T>, snap: QuerySnapshot) {
        for (change in snap.documentChanges) {
            val doc = change.document
            if (change.type == DocumentChange.Type.REMOVED) {
                val (profileId, key) = SyncCodec.itemIds(doc.id, doc.data) ?: continue
                sync.delete(profileId, key)
                continue
            }
            val remote = sync.decode(doc.data) ?: continue
            val (profileId, key) = sync.ids(remote)
            // An item can arrive before its profile does; it is kept and shows once the profile arrives.
            val local = sync.get(profileId, key)
            if (SyncMerge.isNewer(sync.time(remote), local?.let(sync.time))) sync.put(remote)
        }
        if (snap.metadata.isFromCache || sync.collection in serverSeen) return
        serverSeen += sync.collection
        val remoteIds = snap.documents.mapTo(HashSet()) { it.id }
        val startedAt = listenStartedAt
        // Items gone from the cloud were removed on another device while this one wasn't listening.
        val pass: suspend () -> Unit = {
            if (!cloudWasEmpty) {
                sync.all()
                    .filter { item ->
                        val (profileId, key) = sync.ids(item)
                        SyncCodec.itemDocId(profileId, key) !in remoteIds && sync.time(item) < startedAt
                    }
                    .forEach { item ->
                        val (profileId, key) = sync.ids(item)
                        sync.delete(profileId, key)
                    }
            }
        }
        // Wait for the account: if the cloud turns out to be cleared, nothing here is removed.
        if (accountPassDone) pass() else deferredPasses += pass
    }

    private suspend fun uploadEverything() {
        val uid = activeUid ?: return
        val user = userDoc(uid)
        val ops = mutableListOf<(WriteBatch) -> Unit>()
        db.accountDao().get()?.let { a ->
            val data = SyncCodec.account(SyncedAccount(a.name, a.pinHash, a.updatedAt))
            ops += { b -> b.set(user, data) }
        }
        db.profileDao().getAll().forEach { p -> ops += { b -> b.set(user.collection(PROFILES).document(p.id), SyncCodec.profile(p)) } }
        ops += uploadOps(user, watchlistSync, watchlistSync.all())
        ops += uploadOps(user, watchedSync, watchedSync.all())
        ops += uploadOps(user, historySync, historySync.all())
        commitInBatches(ops)
    }

    private fun <T> uploadOps(user: DocumentReference, sync: ItemSync<T>, items: List<T>): List<(WriteBatch) -> Unit> =
        items.map { item ->
            val (profileId, key) = sync.ids(item)
            val ref = user.collection(sync.collection).document(SyncCodec.itemDocId(profileId, key))
            val data = sync.encode(item)
            val op: (WriteBatch) -> Unit = { b -> b.set(ref, data) }
            op
        }

    // ---- First connection ----------------------------------------------------------------

    /**
     * Merges this device with the Google account's data the first time it connects. The
     * cloud's account settings win when the account exists already; profiles are matched by
     * [SyncMerge.planProfiles]; for each list item the newest copy wins. Needs the internet.
     */
    private suspend fun reconcile(uid: String): ConnectOutcome {
        val user = userDoc(uid)
        val accountSnap = user.get(Source.SERVER).await()
        val profileDocs = user.collection(PROFILES).get(Source.SERVER).await().documents
        val itemDocs = ITEM_COLLECTIONS.associateWith { user.collection(it).get(Source.SERVER).await().documents }

        val cloudAccount = SyncCodec.accountFrom(accountSnap.data)
        val cloudProfiles = profileDocs.mapNotNull { SyncCodec.profileFrom(it.id, it.data) }
        val localAccount = db.accountDao().get() ?: throw SyncException(R.string.sync_error_sign_in)
        val localProfiles = db.profileDao().getAll()

        val plan = if (cloudAccount == null || cloudProfiles.isEmpty()) {
            ProfileMergePlan(localProfiles.associate { it.id to it.id }, emptySet())
        } else {
            val withData = buildSet {
                addAll(db.watchlistDao().getAll().map { it.profileId })
                addAll(db.watchedDao().getAll().map { it.profileId })
                addAll(db.watchHistoryDao().getAll().map { it.profileId })
            }
            SyncMerge.planProfiles(
                local = localProfiles.map { MergeProfile(it.id, it.name, it.createdAt, it.id in withData) },
                cloud = cloudProfiles.map { MergeProfile(it.id, it.name, it.createdAt, hasData = true) },
                maxProfiles = MAX_PROFILES
            )
        }

        db.withTransaction {
            if (cloudAccount != null) {
                db.accountDao().upsert(
                    localAccount.copy(name = cloudAccount.name, pinHash = cloudAccount.pinHash, updatedAt = cloudAccount.updatedAt)
                )
            }
            for (cloud in cloudProfiles) {
                val local = db.profileDao().get(cloud.id)
                if (SyncMerge.isNewer(cloud.updatedAt, local?.updatedAt)) db.profileDao().upsert(cloud)
            }
            for (local in localProfiles) {
                val target = plan.target[local.id]
                when {
                    target == null -> removeProfileLocally(local.id)
                    target != local.id -> {
                        moveProfileItems(local.id, target)
                        db.profileDao().delete(local.id)
                    }
                }
            }
            val profileIds = db.profileDao().getAll().mapTo(HashSet()) { it.id } + GUEST_PROFILE_ID
            downloadItems(watchlistSync, itemDocs.getValue(WATCHLIST), profileIds)
            downloadItems(watchedSync, itemDocs.getValue(WATCHED), profileIds)
            downloadItems(historySync, itemDocs.getValue(HISTORY), profileIds)
            keepOneListPerTitle()
        }

        // Upload what the cloud lacks or has an older copy of, and remove what is no longer kept.
        val ops = mutableListOf<(WriteBatch) -> Unit>()
        if (cloudAccount == null) {
            val a = db.accountDao().get() ?: localAccount
            val data = SyncCodec.account(SyncedAccount(a.name, a.pinHash, a.updatedAt))
            ops += { b -> b.set(user, data) }
        }
        val cloudProfileTimes = cloudProfiles.associate { it.id to it.updatedAt }
        for (p in db.profileDao().getAll()) {
            if (SyncMerge.isNewer(p.updatedAt, cloudProfileTimes[p.id])) {
                ops += { b -> b.set(user.collection(PROFILES).document(p.id), SyncCodec.profile(p)) }
            }
        }
        ops += reconcileOps(user, watchlistSync, itemDocs.getValue(WATCHLIST))
        ops += reconcileOps(user, watchedSync, itemDocs.getValue(WATCHED))
        ops += reconcileOps(user, historySync, itemDocs.getValue(HISTORY))
        commitInBatches(ops)

        return ConnectOutcome(accountExisted = cloudAccount != null, profileTarget = plan.target)
    }

    private suspend fun <T> downloadItems(sync: ItemSync<T>, docs: List<DocumentSnapshot>, profileIds: Set<String>) {
        for (doc in docs) {
            val remote = sync.decode(doc.data) ?: continue
            val (profileId, key) = sync.ids(remote)
            if (profileId !in profileIds) continue
            val local = sync.get(profileId, key)
            if (SyncMerge.isNewer(sync.time(remote), local?.let(sync.time))) sync.put(remote)
        }
    }

    private suspend fun <T> reconcileOps(
        user: DocumentReference,
        sync: ItemSync<T>,
        cloudDocs: List<DocumentSnapshot>
    ): List<(WriteBatch) -> Unit> {
        val cloudTimes = cloudDocs.associate { doc -> doc.id to sync.decode(doc.data)?.let(sync.time) }
        val local = sync.all()
        val localIds = HashSet<String>()
        val ops = mutableListOf<(WriteBatch) -> Unit>()
        for (item in local) {
            val (profileId, key) = sync.ids(item)
            val id = SyncCodec.itemDocId(profileId, key)
            localIds += id
            if (SyncMerge.isNewer(sync.time(item), cloudTimes[id])) {
                val ref = user.collection(sync.collection).document(id)
                val data = sync.encode(item)
                ops += { b -> b.set(ref, data) }
            }
        }
        // Cloud items kept nowhere: of a removed profile, or the older half of a title in both lists.
        for (doc in cloudDocs) {
            if (doc.id !in localIds) {
                val ref = doc.reference
                ops += { b -> b.delete(ref) }
            }
        }
        return ops
    }

    /** Moves a profile's lists into another profile; for a title in both, the newer copy stays. */
    private suspend fun moveProfileItems(from: String, to: String) {
        for (item in db.watchlistDao().getAllFor(from)) {
            if (SyncMerge.isNewer(item.addedAt, db.watchlistDao().get(to, item.key)?.addedAt)) {
                db.watchlistDao().insert(item.copy(profileId = to))
            }
        }
        for (item in db.watchedDao().getAllFor(from)) {
            if (SyncMerge.isNewer(item.watchedAt, db.watchedDao().get(to, item.key)?.watchedAt)) {
                db.watchedDao().insert(item.copy(profileId = to))
            }
        }
        for (item in db.watchHistoryDao().getAllFor(from)) {
            if (SyncMerge.isNewer(item.updatedAt, db.watchHistoryDao().get(to, item.key)?.updatedAt)) {
                db.watchHistoryDao().upsert(item.copy(profileId = to))
            }
        }
        db.watchlistDao().deleteAllFor(from)
        db.watchedDao().deleteAllFor(from)
        db.watchHistoryDao().deleteAllFor(from)
    }

    /** A title is on a profile's watchlist or its Watched list, not both: the newer mark stays. */
    private suspend fun keepOneListPerTitle() {
        val watched = db.watchedDao().getAll().associateBy { it.profileId to it.key }
        for (item in db.watchlistDao().getAll()) {
            val other = watched[item.profileId to item.key] ?: continue
            if (item.addedAt > other.watchedAt) db.watchedDao().delete(other.profileId, other.key)
            else db.watchlistDao().delete(item.profileId, item.key)
        }
    }

    private suspend fun commitInBatches(ops: List<(WriteBatch) -> Unit>) {
        for (chunk in ops.chunked(BATCH_LIMIT)) {
            val batch = firestore.batch()
            chunk.forEach { it(batch) }
            batch.commit().await()
        }
    }

    // ---- Helpers ---------------------------------------------------------------------------

    private fun userDoc(uid: String): DocumentReference = firestore.collection(USERS).document(uid)

    /** Shows "last synced" without a database write for every change. */
    private fun noteSynced() {
        val now = System.currentTimeMillis()
        if (now - lastSyncNoted < SYNC_NOTE_INTERVAL_MS) return
        lastSyncNoted = now
        scope.launch {
            suspendRunCatching {
                db.accountDao().get()?.takeIf { it.googleUid != null }?.let { db.accountDao().upsert(it.copy(lastSyncedAt = now)) }
            }
        }
    }

    // Last in the class: this starts work on other threads, which must see every field set.
    init {
        scope.launch {
            for (work in applyQueue) {
                suspendRunCatching { work() }.onFailure { AppLog.w("Could not apply a change from sync", it) }
            }
        }
        scope.launch { lock.withLock { updateListeners() } }
    }

    companion object {
        private const val USERS = "users"
        private const val PROFILES = "profiles"
        private const val WATCHLIST = "watchlist"
        private const val WATCHED = "watched"
        private const val HISTORY = "history"
        private val ITEM_COLLECTIONS = listOf(WATCHLIST, WATCHED, HISTORY)

        /** Firestore allows 500 writes in one batch. */
        private const val BATCH_LIMIT = 450
        private const val HISTORY_PUSH_INTERVAL_MS = 60_000L
        private const val SYNC_NOTE_INTERVAL_MS = 15_000L
        private const val SYNC_NOW_TIMEOUT_MS = 15_000L

        @Volatile
        private var instance: SyncManager? = null

        fun get(context: Context): SyncManager =
            instance ?: synchronized(this) {
                instance ?: SyncManager(context).also { instance = it }
            }
    }
}
