package com.pokerlanka.mixflix.core.account

import android.content.Context
import androidx.room.withTransaction
import com.pokerlanka.mixflix.core.database.AccountEntity
import com.pokerlanka.mixflix.core.database.AppDatabase
import com.pokerlanka.mixflix.core.database.ProfileEntity
import com.pokerlanka.mixflix.core.sync.SyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

/** The household account and its profiles. Every change is also sent to sync, when it is on. Guest has no row. */
class AccountRepository(context: Context) {

    private val db = AppDatabase.getInstance(context)
    private val sync = SyncManager.get(context)
    private val pinGuards = ConcurrentHashMap<String, AttemptGuard>()
    private val accountPinGuard = AttemptGuard()

    val account: Flow<AccountEntity?> = db.accountDao().observe()
    val profiles: Flow<List<ProfileEntity>> = db.profileDao().observeAll()

    suspend fun getAccount(): AccountEntity? = db.accountDao().get()

    suspend fun getProfile(id: String): ProfileEntity? = db.profileDao().get(id)

    /**
     * Creates the household account, or renames it if it exists, with an optional 4-digit
     * account PIN. Profiles and Guest work without an account; the account adds the account
     * PIN and Google sync.
     */
    suspend fun createAccount(name: String, pin: String?): AccountEntity {
        val clean = cleanName(name)
        require(clean.isNotEmpty())
        val pinHash = pin?.let { hashPin(it) }
        val now = System.currentTimeMillis()
        val account = db.withTransaction {
            val existing = db.accountDao().get()
            (existing ?: AccountEntity(name = clean, createdAt = now)).copy(
                name = clean,
                pinHash = pinHash ?: existing?.pinHash,
                updatedAt = now
            ).also { db.accountDao().upsert(it) }
        }
        pushAccount(account)
        return account
    }

    suspend fun createProfile(name: String, avatar: Int, pin: String?): ProfileEntity {
        val clean = cleanName(name)
        require(clean.isNotEmpty())
        val pinHash = pin?.let { hashPin(it) }
        val now = System.currentTimeMillis()
        val profile = ProfileEntity(
            id = UUID.randomUUID().toString(),
            name = clean,
            avatar = avatar,
            pinHash = pinHash,
            createdAt = now,
            updatedAt = now
        )
        db.withTransaction {
            check(db.profileDao().count() < MAX_PROFILES) { "An account can have $MAX_PROFILES profiles" }
            db.profileDao().upsert(profile)
        }
        sync.pushProfile(profile)
        return profile
    }

    suspend fun updateProfile(id: String, name: String, avatar: Int) {
        val clean = cleanName(name)
        require(clean.isNotEmpty())
        val current = db.profileDao().get(id) ?: return
        if (current.name == clean && current.avatar == avatar) return
        val updated = current.copy(name = clean, avatar = avatar, updatedAt = System.currentTimeMillis())
        db.profileDao().upsert(updated)
        sync.pushProfile(updated)
    }

    /** Sets the profile's PIN, or removes it when [pin] is null. */
    suspend fun setProfilePin(id: String, pin: String?) {
        require(pin == null || isValidPin(pin))
        val current = db.profileDao().get(id) ?: return
        val updated = current.copy(pinHash = pin?.let { hashPin(it) }, updatedAt = System.currentTimeMillis())
        db.profileDao().upsert(updated)
        pinGuards.remove(id)
        sync.pushProfile(updated)
    }

    /** Deletes a profile and its lists. Guest always stays. Returns false when there was no such profile. */
    suspend fun deleteProfile(id: String): Boolean {
        val deleted = db.withTransaction {
            if (db.profileDao().get(id) == null) return@withTransaction false
            db.watchlistDao().deleteAllFor(id)
            db.watchedDao().deleteAllFor(id)
            db.watchHistoryDao().deleteAllFor(id)
            db.profileDao().delete(id)
            true
        }
        if (deleted) {
            pinGuards.remove(id)
            sync.removeProfile(id)
        }
        return deleted
    }

    suspend fun renameAccount(name: String) {
        val clean = cleanName(name)
        require(clean.isNotEmpty())
        updateAccount { it.copy(name = clean) }
    }

    /** Sets the account PIN, or removes it when [pin] is null. */
    suspend fun setAccountPin(pin: String?) {
        val hash = pin?.let { hashPin(it) }
        updateAccount { it.copy(pinHash = hash) }
        accountPinGuard.recordSuccess()
    }

    private suspend fun updateAccount(change: (AccountEntity) -> AccountEntity) {
        val current = db.accountDao().get() ?: return
        val updated = change(current).copy(updatedAt = System.currentTimeMillis())
        db.accountDao().upsert(updated)
        pushAccount(updated)
    }

    private fun pushAccount(a: AccountEntity) = sync.pushAccount(a.name, a.pinHash, a.updatedAt)

    /** Checks a profile's PIN, with a pause after too many wrong tries. A profile without a PIN always opens. */
    suspend fun checkPin(profileId: String, pin: String): SecretCheck {
        val profile = db.profileDao().get(profileId) ?: return SecretCheck.Wrong
        if (profile.pinHash == null) return SecretCheck.Ok
        val guard = pinGuards.getOrPut(profileId) { AttemptGuard() }
        return check(guard) { SecretHasher.verify(pin, profile.pinHash) }
    }

    /** Checks the account PIN. Without an account, or an account PIN, it always passes. */
    suspend fun checkAccountPin(pin: String): SecretCheck {
        val hash = db.accountDao().get()?.pinHash ?: return SecretCheck.Ok
        return check(accountPinGuard) { SecretHasher.verify(pin, hash) }
    }

    private suspend fun check(guard: AttemptGuard, verify: () -> Boolean): SecretCheck {
        guard.remainingLockMs().takeIf { it > 0 }?.let { return SecretCheck.Locked(ceil(it / 1000.0).toInt()) }
        val ok = withContext(Dispatchers.Default) { verify() }
        return if (ok) {
            guard.recordSuccess()
            SecretCheck.Ok
        } else {
            guard.recordFailure()
            guard.remainingLockMs().takeIf { it > 0 }?.let { SecretCheck.Locked(ceil(it / 1000.0).toInt()) }
                ?: SecretCheck.Wrong
        }
    }

    private suspend fun hashPin(pin: String): String {
        require(isValidPin(pin))
        return withContext(Dispatchers.Default) { SecretHasher.hash(pin, SecretHasher.PIN_ITERATIONS) }
    }
}
