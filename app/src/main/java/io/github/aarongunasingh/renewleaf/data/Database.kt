package io.github.aarongunasingh.renewleaf.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction as RoomTransaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

class Converters {
    @TypeConverter fun toDate(day: Long?): LocalDate? = day?.let(LocalDate::ofEpochDay)
    @TypeConverter fun fromDate(date: LocalDate?): Long? = date?.toEpochDay()
}

@Dao
interface AppDao {
    @Query("SELECT * FROM subscriptions ORDER BY name COLLATE NOCASE") fun subscriptions(): Flow<List<Subscription>>
    @Query("SELECT * FROM subscriptions") suspend fun subscriptionsNow(): List<Subscription>
    @Query("SELECT * FROM accounts ORDER BY id") fun accounts(): Flow<List<Account>>
    @Query("SELECT * FROM transactions ORDER BY date DESC, id") fun transactions(): Flow<List<Transaction>>
    @Query("SELECT * FROM transactions") suspend fun transactionsNow(): List<Transaction>

    @Upsert suspend fun save(item: Subscription): Long
    @Upsert suspend fun save(item: Account): Long
    @Upsert suspend fun save(item: Transaction): Long

    /** Rows whose importKey already exists are skipped and come back as -1. */
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(items: List<Transaction>): List<Long>
    @Query("SELECT importKey FROM deleted_imports") suspend fun deletedImports(): List<String>

    /** Adds the rows of a bank file that are not here yet and were not deleted by hand. Returns how many were added. */
    @RoomTransaction suspend fun addImported(items: List<Transaction>): Int {
        val gone = deletedImports().toSet()
        return insertAll(items.filter { it.importKey !in gone }).count { it >= 0 }
    }

    @Query("DELETE FROM subscriptions WHERE id = :id") suspend fun deleteSubscription(id: Long)
    @Query("DELETE FROM transactions WHERE id = :id") suspend fun deleteTransactionRow(id: Long)
    @Query("INSERT OR IGNORE INTO deleted_imports SELECT importKey FROM transactions WHERE id = :id AND importKey IS NOT NULL") suspend fun rememberDeleted(id: Long)
    @Query("DELETE FROM accounts WHERE id = :id") suspend fun deleteAccountRow(id: Long)
    @Query("DELETE FROM transactions WHERE accountId = :id") suspend fun deleteTransactionsOf(id: Long)

    @RoomTransaction suspend fun deleteTransaction(id: Long) {
        rememberDeleted(id)
        deleteTransactionRow(id)
    }

    @RoomTransaction suspend fun deleteAccount(id: Long) {
        deleteTransactionsOf(id)
        deleteAccountRow(id)
    }

    @Query("DELETE FROM subscriptions WHERE sample OR :all") suspend fun clearSubscriptions(all: Boolean)
    @Query("DELETE FROM accounts WHERE sample OR :all") suspend fun clearAccounts(all: Boolean)
    @Query("DELETE FROM transactions WHERE sample OR :all") suspend fun clearTransactions(all: Boolean)

    @Query("DELETE FROM deleted_imports") suspend fun forgetDeleted()
    @Query("UPDATE accounts SET sample = 0 WHERE id IN (SELECT accountId FROM transactions WHERE NOT sample)") suspend fun keepUsedAccounts()

    /** Removes the sample rows, or everything when [all] is true. A sample account holding the user's own rows becomes theirs. */
    @RoomTransaction suspend fun clear(all: Boolean) {
        if (all) forgetDeleted() else keepUsedAccounts()
        clearSubscriptions(all)
        clearTransactions(all)
        clearAccounts(all)
    }

    @RoomTransaction suspend fun loadSample(sample: SampleData) {
        clear(all = false)
        sample.subscriptions.forEach { save(it) }
        val ids = sample.accounts.map { save(it) }
        insertAll(sample.transactions.map { t -> t.copy(accountId = t.accountId?.let { ids[it.toInt()] }) })
    }
}

/** Version 2 added deleted_imports. */
@Database(entities = [Subscription::class, Account::class, Transaction::class, DeletedImport::class], version = 2, autoMigrations = [AutoMigration(1, 2)], exportSchema = true)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "renewleaf.db")
                .build().also { instance = it }
        }
    }
}
