package io.github.aarongunasingh.renewleaf.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

enum class Cadence(val label: String, val per: String) {
    WEEKLY("Weekly", "week"),
    MONTHLY("Monthly", "month"),
    QUARTERLY("Quarterly", "quarter"),
    YEARLY("Yearly", "year"),
}

/** Money is always whole cents. Dates are stored as epoch days (see [Converters]). */
@Entity(tableName = "subscriptions")
data class Subscription(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Key into the bundled brand catalogue, or null for a lettered tile. */
    val brand: String? = null,
    val amountCents: Long,
    val cadence: Cadence = Cadence.MONTHLY,
    /** First known charge. Every other date is derived from it, so the 31st never drifts to the 28th. */
    val anchor: LocalDate,
    val hidden: Boolean = false,
    val sample: Boolean = false,
)

@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val institution: String = "",
    val last4: String = "",
    val color: Int = 0,
    val included: Boolean = true,
    val sample: Boolean = false,
)

@Entity(
    tableName = "transactions",
    indices = [Index("date"), Index("accountId"), Index(value = ["importKey"], unique = true)],
)
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val merchant: String,
    val amountCents: Long,
    val date: LocalDate,
    val accountId: Long? = null,
    val hidden: Boolean = false,
    /** Identifies a row from a bank export so importing the same file twice adds nothing. */
    val importKey: String? = null,
    val sample: Boolean = false,
)

/** A bank row the user deleted, remembered so the next import of the same dates does not bring it back. */
@Entity(tableName = "deleted_imports")
data class DeletedImport(@PrimaryKey val importKey: String)
