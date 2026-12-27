package com.bignumbersclone.data

import android.content.Context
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

    @Query("DELETE FROM subscriptions WHERE id = :id") suspend fun deleteSubscription(id: Long)
    @Query("DELETE FROM transactions WHERE id = :id") suspend fun deleteTransaction(id: Long)
    @Query("DELETE FROM accounts WHERE id = :id") suspend fun deleteAccountRow(id: Long)
    @Query("DELETE FROM transactions WHERE accountId = :id") suspend fun deleteTransactionsOf(id: Long)

    @RoomTransaction suspend fun deleteAccount(id: Long) {
        deleteTransactionsOf(id)
        deleteAccountRow(id)
    }

    @Query("DELETE FROM subscriptions WHERE sample OR :all") suspend fun clearSubscriptions(all: Boolean)
    @Query("DELETE FROM accounts WHERE sample OR :all") suspend fun clearAccounts(all: Boolean)
    @Query("DELETE FROM transactions WHERE sample OR :all") suspend fun clearTransactions(all: Boolean)

    /** Removes the sample rows, or everything when [all] is true. */
    @RoomTransaction suspend fun clear(all: Boolean) {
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

@Database(entities = [Subscription::class, Account::class, Transaction::class], version = 1, exportSchema = true)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "bignumbers.db")
                .build().also { instance = it }
        }
    }
}
