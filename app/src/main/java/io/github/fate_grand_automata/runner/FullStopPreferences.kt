package io.github.fate_grand_automata.runner

import android.content.Context

/** Local opt-in only. No payment-app detection or changes to system security settings. */
object FullStopPreferences {
    private const val FILE = "fga_full_stop_v1"
    private const val KEY = "after_battle"

    fun enabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY, enabled).apply()
    }
}
