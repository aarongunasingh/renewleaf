package com.bignumbersclone

import android.app.Application
import com.bignumbersclone.data.AppDatabase
import com.bignumbersclone.data.Prefs
import com.bignumbersclone.ui.Brands

/** Holds the few objects shared by the whole process. */
class App : Application() {
    val dao by lazy { AppDatabase.get(this).dao() }
    val prefs by lazy { Prefs(this) }
    val brands by lazy { Brands.load(this) }
}
