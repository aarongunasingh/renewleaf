package io.github.aarongunasingh.renewleaf.data

import android.content.Context
import androidx.core.content.edit
import io.github.aarongunasingh.renewleaf.domain.CURRENCIES
import java.util.Currency
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Appearance(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

data class Settings(
    val appearance: Appearance = Appearance.SYSTEM,
    val currency: String = "USD",
    val weeklyRolling: Boolean = true,
    val monthlyRolling: Boolean = true,
    val reminders: Boolean = false,
    val appLock: Boolean = false,
    val sortByPrice: Boolean = false,
) {
    val symbol: String get() = CURRENCIES.getValue(currency)
}

class Prefs(context: Context) {
    private val store = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private fun read(): Settings {
        val local = runCatching { Currency.getInstance(Locale.getDefault()).currencyCode }.getOrNull()
        return Settings(
            appearance = Appearance.entries.firstOrNull { it.name == store.getString("appearance", null) } ?: Appearance.SYSTEM,
            currency = listOf(store.getString("currency", null), local, "USD").first { it in CURRENCIES }!!,
            weeklyRolling = store.getBoolean("weeklyRolling", true),
            monthlyRolling = store.getBoolean("monthlyRolling", true),
            reminders = store.getBoolean("reminders", false),
            appLock = store.getBoolean("appLock", false),
            sortByPrice = store.getBoolean("sortByPrice", false),
        )
    }

    fun update(change: (Settings) -> Settings) {
        val s = change(_settings.value)
        store.edit {
            putString("appearance", s.appearance.name)
            putString("currency", s.currency)
            putBoolean("weeklyRolling", s.weeklyRolling)
            putBoolean("monthlyRolling", s.monthlyRolling)
            putBoolean("reminders", s.reminders)
            putBoolean("appLock", s.appLock)
            putBoolean("sortByPrice", s.sortByPrice)
        }
        _settings.value = s
    }
}
