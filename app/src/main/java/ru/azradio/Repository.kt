package ru.azradio

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class LoadResult(val stations: List<Station>, val fromCache: Boolean)

/**
 * Каталог станций — открытая база Radio Browser (radio-browser.info).
 * Списки кэшируются на диск, при отсутствии сети показывается последний сохранённый.
 */
class RadioRepository(context: Context) {

    private val appContext = context.applicationContext

    /** Список, скачанный при сборке приложения (assets/stations.json): название категории -> станции. */
    private val bundled: Map<String, List<Station>> by lazy {
        try {
            val text = appContext.assets.open("stations.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val o = JSONObject(text)
            o.keys().asSequence().associateWith { k ->
                val arr = o.getJSONArray(k)
                (0 until arr.length()).map { Station.fromJson(arr.getJSONObject(it)) }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    private val cacheDir = File(context.filesDir, "stations").apply { mkdirs() }

    @Volatile private var hosts: List<String> = FALLBACK_HOSTS
    @Volatile private var hostsCheckedAt = 0L

    suspend fun stations(category: Category, russiaOnly: Boolean): LoadResult =
        withContext(Dispatchers.IO) {
            val key = (if (russiaOnly) "ru" else "world") + "_" +
                category.tags.joinToString("-").ifEmpty { "all" }.replace(' ', '_')
            val file = File(cacheDir, "$key.json")
            try {
                ensureHosts()
                val tags = category.tags.ifEmpty { listOf("") }
                val limit = 60
                val lists = coroutineScope {
                    tags.map { t -> async(Dispatchers.IO) { query(t, null, russiaOnly, limit) } }.awaitAll()
                }
                val merged = dedupe(builtIn(category) + lists.flatten().sortedByDescending { it.clicks })
                if (merged.isNotEmpty()) writeCache(file, merged)
                LoadResult(merged, false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val cached = readCache(file)
                val builtin = builtIn(category)
                when {
                    cached.isNotEmpty() -> LoadResult(cached, true)
                    builtin.isNotEmpty() -> LoadResult(builtin, true)
                    else -> throw e
                }
            }
        }

    /** Станции без сети: сначала скачанные при сборке, если их нет — встроенные вручную. */
    fun builtIn(category: Category): List<Station> {
        val b = bundled[category.title].orEmpty()
        return if (b.isNotEmpty()) b else builtinFor(category)
    }

    private fun allLocal(): List<Station> = bundled.values.flatten() + BUILTIN

    suspend fun search(text: String, russiaOnly: Boolean): List<Station> =
        withContext(Dispatchers.IO) {
            val local = allLocal().filter { it.name.contains(text, ignoreCase = true) }.distinctBy { it.id }.take(50)
            try {
                ensureHosts()
                dedupe(local + query("", text, russiaOnly, 60))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (local.isEmpty()) throw e
                local
            }
        }

    private fun dedupe(list: List<Station>): List<Station> =
        list.distinctBy { it.id }.distinctBy { it.name.lowercase() }

    /** Блокирующий запрос: опрашивает несколько зеркал параллельно, берёт первый успешный ответ. */
    private fun query(tag: String, name: String?, russiaOnly: Boolean, limit: Int): List<Station> {
        val candidates = hosts.take(3)
        val pool = Executors.newFixedThreadPool(candidates.size)
        try {
            val tasks = candidates.map { host ->
                Callable { fetch(host, tag, name, russiaOnly, limit) }
            }
            return pool.invokeAny(tasks)
        } catch (e: ExecutionException) {
            val c = e.cause
            throw IOException(c?.message ?: c?.javaClass?.simpleName ?: "ошибка сети")
        } finally {
            pool.shutdownNow()
        }
    }

    private fun fetch(host: String, tag: String, name: String?, russiaOnly: Boolean, limit: Int): List<Station> {
        try {
            val url = HttpUrl.Builder()
                .scheme("https").host(host)
                .addPathSegments("json/stations/search")
                .addQueryParameter("hidebroken", "true")
                .addQueryParameter("order", "clickcount")
                .addQueryParameter("reverse", "true")
                .addQueryParameter("limit", limit.toString())
                .apply {
                    if (russiaOnly) addQueryParameter("countrycode", "RU")
                    if (tag.isNotEmpty()) addQueryParameter("tag", tag)
                    if (!name.isNullOrBlank()) addQueryParameter("name", name)
                }
                .build()
            val req = Request.Builder().url(url).header("User-Agent", UA).build()
            val body = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                resp.body!!.string()
            }
            return parse(body)
        } catch (e: Exception) {
            throw IOException("$host: ${e.javaClass.simpleName} ${e.message ?: ""}".trim())
        }
    }

    private fun parse(text: String): List<Station> {
        val arr = JSONArray(text)
        val out = ArrayList<Station>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val url = o.optString("url_resolved").ifBlank { o.optString("url") }
            val name = o.optString("name").trim().replace(Regex("\\s+"), " ")
            if (url.isBlank() || name.isBlank()) continue
            out.add(
                Station(
                    id = o.optString("stationuuid"),
                    name = name,
                    url = url,
                    logo = o.optString("favicon"),
                    tags = o.optString("tags"),
                    country = o.optString("countrycode"),
                    bitrate = o.optInt("bitrate"),
                    codec = o.optString("codec"),
                    clicks = o.optInt("clickcount"),
                )
            )
        }
        return out
    }

    private fun ensureHosts() {
        val now = System.currentTimeMillis()
        if (now - hostsCheckedAt < 10 * 60_000L) return
        hostsCheckedAt = now
        try {
            val req = Request.Builder()
                .url("https://all.api.radio-browser.info/json/servers")
                .header("User-Agent", UA).build()
            client.newBuilder().callTimeout(4, TimeUnit.SECONDS).build().newCall(req).execute().use { r ->
                if (!r.isSuccessful) return
                val arr = JSONArray(r.body!!.string())
                val names = (0 until arr.length())
                    .map { arr.getJSONObject(it).optString("name") }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .shuffled()
                if (names.isNotEmpty()) hosts = names + FALLBACK_HOSTS.filterNot { it in names }
            }
        } catch (_: Exception) {
        }
    }

    private fun writeCache(f: File, list: List<Station>) {
        try { f.writeText(list.toJsonString()) } catch (_: Exception) { }
    }

    private fun readCache(f: File): List<Station> =
        try { if (f.exists()) parseStations(f.readText()) else emptyList() } catch (_: Exception) { emptyList() }

    companion object {
        private const val UA = "Az_radio/1.0"
        private val FALLBACK_HOSTS = listOf(
            "de1.api.radio-browser.info",
            "de2.api.radio-browser.info",
            "fi1.api.radio-browser.info",
        )
    }
}
