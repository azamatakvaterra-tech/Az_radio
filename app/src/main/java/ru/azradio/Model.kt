package ru.azradio

import org.json.JSONArray
import org.json.JSONObject

const val LIVE_TITLE = "Прямой эфир"

data class Station(
    val id: String,
    val name: String,
    val url: String,
    val logo: String = "",
    val tags: String = "",
    val country: String = "",
    val bitrate: Int = 0,
    val codec: String = "",
    val clicks: Int = 0,
) {
    val subtitle: String
        get() {
            val parts = tags.split(',')
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }
                .map { TAG_RU[it] ?: it }
                .distinct()
                .take(2)
                .toMutableList()
            if (bitrate > 0) parts.add("$bitrate кбит/с")
            return parts.joinToString(" · ")
        }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("url", url).put("logo", logo)
        .put("tags", tags).put("country", country).put("bitrate", bitrate)
        .put("codec", codec).put("clicks", clicks)

    companion object {
        fun fromJson(o: JSONObject) = Station(
            id = o.optString("id"),
            name = o.optString("name"),
            url = o.optString("url"),
            logo = o.optString("logo"),
            tags = o.optString("tags"),
            country = o.optString("country"),
            bitrate = o.optInt("bitrate"),
            codec = o.optString("codec"),
            clicks = o.optInt("clicks"),
        )
    }
}

fun List<Station>.toJsonString(): String =
    JSONArray().also { arr -> forEach { arr.put(it.toJson()) } }.toString()

fun parseStations(text: String): List<Station> = try {
    val arr = JSONArray(text)
    (0 until arr.length()).map { Station.fromJson(arr.getJSONObject(it)) }
} catch (_: Exception) {
    emptyList()
}

/** Категория = название на русском + теги каталога Radio Browser. */
data class Category(val title: String, val tags: List<String>)

val CATEGORIES = listOf(
    Category("Все", emptyList()),
    Category("Поп", listOf("pop")),
    Category("Рок", listOf("rock")),
    Category("Шансон", listOf("chanson")),
    Category("Ретро", listOf("retro", "oldies", "80s", "90s")),
    Category("Танцы", listOf("dance", "electronic", "house")),
    Category("Хип-хоп", listOf("hip hop", "rap")),
    Category("Джаз и блюз", listOf("jazz", "blues")),
    Category("Классика", listOf("classical")),
    Category("Релакс", listOf("chillout", "lounge", "ambient")),
    Category("Новости", listOf("news", "talk")),
    Category("Дети", listOf("kids", "children")),
    Category("Народная", listOf("folk", "ethnic")),
)

/** Вкладки: 0 — избранное, 1 — недавние, дальше категории. */
val TABS: List<String> = listOf("★ Избранное", "Недавние") + CATEGORIES.map { it.title }

private val TAG_RU = mapOf(
    "pop" to "Поп", "rock" to "Рок", "chanson" to "Шансон", "russian" to "Русская",
    "music" to "Музыка", "news" to "Новости", "talk" to "Разговорное",
    "dance" to "Танцы", "electronic" to "Электроника", "house" to "Хаус",
    "hip hop" to "Хип-хоп", "hiphop" to "Хип-хоп", "rap" to "Рэп",
    "jazz" to "Джаз", "blues" to "Блюз", "classical" to "Классика",
    "retro" to "Ретро", "oldies" to "Ретро", "80s" to "80-е", "90s" to "90-е",
    "chillout" to "Чилаут", "lounge" to "Лаунж", "ambient" to "Эмбиент",
    "folk" to "Фолк", "ethnic" to "Этно", "kids" to "Детские", "children" to "Детские",
    "hits" to "Хиты", "top 40" to "Топ-40", "love" to "О любви",
)
