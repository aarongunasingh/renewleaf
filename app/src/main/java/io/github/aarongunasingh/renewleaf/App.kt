package io.github.aarongunasingh.renewleaf

import android.app.Application
import io.github.aarongunasingh.renewleaf.data.AppDatabase
import io.github.aarongunasingh.renewleaf.data.Prefs
import io.github.aarongunasingh.renewleaf.ui.Brands

/** Holds the few objects shared by the whole process. */
class App : Application() {
    val dao by lazy { AppDatabase.get(this).dao() }
    val prefs by lazy { Prefs(this) }
    val brands by lazy { Brands.load(this) }
}
