package io.github.aarongunasingh.renewleaf

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.aarongunasingh.renewleaf.data.Account
import io.github.aarongunasingh.renewleaf.data.Settings
import io.github.aarongunasingh.renewleaf.data.Subscription
import io.github.aarongunasingh.renewleaf.data.Transaction
import io.github.aarongunasingh.renewleaf.data.sampleData
import io.github.aarongunasingh.renewleaf.domain.CsvException
import io.github.aarongunasingh.renewleaf.domain.CsvResult
import io.github.aarongunasingh.renewleaf.domain.decodeText
import io.github.aarongunasingh.renewleaf.domain.importCsv
import io.github.aarongunasingh.renewleaf.notify.Reminders
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Data {
    data object Loading : Data
    data object Failed : Data
    data class Ready(
        val subscriptions: List<Subscription>, val accounts: List<Account>, val transactions: List<Transaction>, val today: LocalDate,
    ) : Data {
        val hasSample get() = subscriptions.any { it.sample } || transactions.any { it.sample } || accounts.any { it.sample }
        val isEmpty get() = subscriptions.isEmpty() && transactions.isEmpty() && accounts.isEmpty()
    }
}

private const val MAX_CSV_BYTES = 10 * 1024 * 1024
private const val TOO_LARGE = "That file is over 10 MB. Export a shorter date range."

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = (app as App).dao
    private val prefs = (app as App).prefs
    private val attempt = MutableStateFlow(0)
    private val today = MutableStateFlow(LocalDate.now())
    private val _messages = Channel<String>(Channel.BUFFERED)

    val settings: StateFlow<Settings> = prefs.settings
    val messages = _messages.receiveAsFlow()

    val data: StateFlow<Data> = attempt.flatMapLatest {
        combine<_, _, _, _, Data>(dao.subscriptions(), dao.accounts(), dao.transactions(), today) { s, a, t, day -> Data.Ready(s, a, t, day) }
            .catch { emit(Data.Failed) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Data.Loading)

    /** Debug builds can pin the date to compare screens with the reference. */
    private var pinned: LocalDate? = null
    fun pinToday(date: LocalDate) { pinned = date; today.value = date }
    fun refreshToday() { today.value = pinned ?: LocalDate.now() }
    fun retry() { attempt.value++ }

    fun update(change: (Settings) -> Settings) = prefs.update(change)

    fun notify(message: String) { _messages.trySend(message) }

    private fun write(failure: String = "Couldn't save. Please try again.", block: suspend () -> Unit) {
        viewModelScope.launch {
            try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) { _messages.send(failure) }
        }
    }

    fun save(item: Subscription) = write { dao.save(item.copy(sample = false)) }
    fun save(item: Transaction) = write { dao.save(item.copy(sample = false)) }
    fun save(item: Account) = write { dao.save(item.copy(sample = false)) }
    fun setIncluded(item: Account, included: Boolean) = write { dao.save(item.copy(included = included)) }
    fun setHidden(item: Transaction, hidden: Boolean) = write { dao.save(item.copy(hidden = hidden)) }
    fun setHidden(item: Subscription, hidden: Boolean) = write { dao.save(item.copy(hidden = hidden)) }
    fun delete(item: Subscription) = write("Couldn't delete. Please try again.") { dao.deleteSubscription(item.id) }
    fun delete(item: Transaction) = write("Couldn't delete. Please try again.") { dao.deleteTransaction(item.id) }
    fun delete(item: Account) = write("Couldn't delete. Please try again.") { dao.deleteAccount(item.id) }
    fun loadSample() = write { dao.loadSample(sampleData(today.value)) }
    fun removeSample() = write { dao.clear(all = false) }
    fun deleteEverything() = write("Couldn't delete. Please try again.") { dao.clear(all = true) }

    fun setReminders(on: Boolean) {
        prefs.update { it.copy(reminders = on) }
        Reminders.schedule(getApplication(), on)
    }

    /** A bank file that has been read and waits for the user's go-ahead. */
    val found = MutableStateFlow<CsvResult?>(null)

    fun read(uri: Uri, accountId: Long?) = write("Couldn't read that file.") {
        try {
            found.value = withContext(Dispatchers.IO) { importCsv(readText(uri), accountId) }
        } catch (e: CsvException) { notify(e.message!!) } catch (_: SecurityException) { notify("Couldn't open that file.") }
    }

    fun import(result: CsvResult) = write {
        val added = dao.addImported(result.transactions)
        val repeats = result.transactions.size - added
        notify(
            when {
                added == 0 -> "Already imported. Nothing new in this file."
                repeats > 0 -> "Added $added new, skipped $repeats seen before."
                else -> "Added $added ${if (added == 1) "transaction" else "transactions"}."
            },
        )
    }

    private fun readText(uri: Uri): String {
        val resolver = getApplication<App>().contentResolver
        val size = resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }
        if (size != null && size > MAX_CSV_BYTES) throw CsvException(TOO_LARGE)
        val stream = resolver.openInputStream(uri) ?: throw IOException()
        val text = java.io.ByteArrayOutputStream()
        stream.use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                text.write(buffer, 0, n)
                // The size a provider reports can be wrong or missing, so count what actually arrives.
                if (text.size() > MAX_CSV_BYTES) throw CsvException(TOO_LARGE)
            }
        }
        return decodeText(text.toByteArray())
    }
}
