package io.github.aarongunasingh.renewleaf

import android.content.Intent
import io.github.aarongunasingh.renewleaf.data.Subscription
import java.time.LocalDate

/**
 * Debug builds only: `--es today 2026-12-24` pins the date and `--es seed video|store|empty` replaces the
 * data, so screenshots can be compared with the reference frames.
 */
internal fun debugLaunch(intent: Intent, model: MainViewModel) {
    intent.getStringExtra("today")?.let { model.pinToday(LocalDate.parse(it)) }
    when (intent.getStringExtra("seed")) {
        "empty" -> model.deleteEverything()
        "video" -> { model.deleteEverything(); model.loadSample() }
        "store" -> {
            model.deleteEverything()
            listOf(
                Triple("Notion", "notion", 2 to 1200L), Triple("Google One", "googleone", 6 to 199L), Triple("Gym", "gym", 16 to 2999L),
                Triple("Figma", "figma", 17 to 2000L), Triple("Spotify", "spotify", 26 to 1299L), Triple("Netflix", "netflix", 28 to 1799L), Triple("Dropbox", "dropbox", 30 to 1199L),
            ).forEach { (name, brand, x) -> model.save(Subscription(name = name, brand = brand, amountCents = x.second, anchor = LocalDate.of(2026, 9, x.first))) }
        }
    }
}
