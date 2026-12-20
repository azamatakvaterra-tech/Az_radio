package ru.azradio

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("az_radio", Context.MODE_PRIVATE)

    fun favorites(): List<Station> = parseStations(sp.getString("fav", "") ?: "")
    fun saveFavorites(list: List<Station>) = sp.edit().putString("fav", list.toJsonString()).apply()

    fun recents(): List<Station> = parseStations(sp.getString("recent", "") ?: "")
    fun saveRecents(list: List<Station>) = sp.edit().putString("recent", list.toJsonString()).apply()

    fun customs(): List<Station> = parseStations(sp.getString("custom", "") ?: "")
    fun saveCustoms(list: List<Station>) = sp.edit().putString("custom", list.toJsonString()).apply()

    var russiaOnly: Boolean
        get() = sp.getBoolean("ru_only", true)
        set(v) = sp.edit().putBoolean("ru_only", v).apply()
}
