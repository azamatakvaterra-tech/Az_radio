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

/** Вкладки: 0 — избранное, 1 — недавние, 2 — мои станции, дальше категории. */
const val FIRST_CATEGORY_TAB = 3

val TABS: List<String> = listOf("★ Избранное", "Недавние", "Мои") + CATEGORIES.map { it.title }

private val TAG_RU = mapOf(
    "pop" to "Поп", "rock" to "Рок", "chanson" to "Шансон", "russian" to "Русская",
    "music" to "Музыка", "news" to "Новости", "talk" to "Разговорное",
    "dance" to "Танцы", "electronic" to "Электроника", "house" to "Хаус",
    "hip hop" to "Хип-хоп", "hiphop" to "Хип-хоп", "rap" to "Рэп",
    "jazz" to "Джаз", "blues" to "Блюз", "classical" to "Классика",
    "retro" to "Ретро", "oldies" to "Ретро", "80s" to "80-е", "90s" to "90-е",
    "chillout" to "Чилаут", "lounge" to "Лаунж", "ambient" to "Эмбиент",
    "folk" to "Фолк", "ethnic" to "Этно", "kids" to "Детские", "children" to "Детские",
    "hits" to "Хиты", "top 40" to "Топ-40", "love" to "О любви", "culture" to "Культура",
    "eclectic" to "Разное", "downtempo" to "Даунтемпо",
)


private fun b(slug: String, name: String, url: String, tags: String, kbps: Int, country: String = "RU") =
    Station(
        id = "builtin-$slug", name = name, url = url, tags = tags,
        country = country, bitrate = kbps, clicks = 1_000_000
    )

/** Встроенные станции: работают без внешнего каталога (адреса российских серверов + несколько международных). */
val BUILTIN: List<Station> = listOf(
    b("europaplus", "Европа Плюс", "https://ep128.hostingradio.ru:8030/ep128", "pop,hits", 128),
    b("rusradio", "Русское радио", "https://rusradio.hostingradio.ru/rusradio128.mp3", "pop,russian", 128),
    b("hitfm", "Хит FM", "https://hitfm.hostingradio.ru/hitfm96.aacp", "pop,hits", 96),
    b("dfm", "DFM", "https://dfm.hostingradio.ru/dfm96.aacp", "dance,electronic", 96),
    b("record", "Радио Рекорд", "https://radiorecord.hostingradio.ru/rr_main96.aacp", "dance,electronic", 96),
    b("nashe", "Наше Радио", "https://nashe1.hostingradio.ru/nashe-128.mp3", "rock,russian", 128),
    b("retrofm", "Ретро FM", "https://retroserver.streamr.ru:8043/retro128", "retro,oldies", 128),
    b("chanson", "Радио Шансон", "https://chanson.hostingradio.ru:8041/chanson128.mp3", "chanson,russian", 128),
    b("vestifm", "Вести FM", "https://icecast.vgtrk.cdnvideo.ru/vestifm_mp3_192kbps", "news,talk", 192),
    b("rr", "Радио России", "https://icecast.vgtrk.cdnvideo.ru/rr_mp3_192kbps", "news,talk", 192),
    b("mayak", "Маяк", "https://icecast.vgtrk.cdnvideo.ru/mayak_mp3_192kbps", "news,talk", 192),
    b("kultura", "Радио Культура", "https://icecast.vgtrk.cdnvideo.ru/kultura_mp3_192kbps", "culture,classical", 192),
    b("orfey", "Орфей", "https://orfeyfm.hostingradio.ru:8033/orfeyfm128.mp3", "classical", 128),
    b("groovesalad", "SomaFM Groove Salad", "https://ice1.somafm.com/groovesalad-128-mp3", "chillout,ambient", 128, "US"),
    b("secretagent", "SomaFM Secret Agent", "https://ice1.somafm.com/secretagent-128-mp3", "lounge,chillout", 128, "US"),
    b("sonicuniverse", "SomaFM Sonic Universe", "https://ice1.somafm.com/sonicuniverse-128-mp3", "jazz", 128, "US"),
    b("beatblender", "SomaFM Beat Blender", "https://ice1.somafm.com/beatblender-128-mp3", "electronic,dance", 128, "US"),
    b("paradise", "Radio Paradise", "https://stream.radioparadise.com/mp3-128", "rock,eclectic", 128, "US"),
)

fun builtinFor(category: Category): List<Station> =
    if (category.tags.isEmpty()) BUILTIN
    else BUILTIN.filter { s ->
        val t = s.tags.split(',').map { it.trim() }
        category.tags.any { it in t }
    }
