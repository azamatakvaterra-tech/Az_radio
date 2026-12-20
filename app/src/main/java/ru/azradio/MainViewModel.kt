package ru.azradio

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = RadioRepository(app)
    private val prefs = Prefs(app)

    var tab by mutableIntStateOf(FIRST_CATEGORY_TAB)
        private set
    var loaded by mutableStateOf<List<Station>>(emptyList())
        private set
    var searchResults by mutableStateOf<List<Station>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var offlineCache by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
        private set
    var russiaOnly by mutableStateOf(prefs.russiaOnly)
        private set
    var favorites by mutableStateOf(prefs.favorites())
        private set
    var recents by mutableStateOf(prefs.recents())
        private set
    var customs by mutableStateOf(prefs.customs())
        private set

    var current by mutableStateOf<Station?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var buffering by mutableStateOf(false)
        private set
    var nowPlaying by mutableStateOf<String?>(null)
        private set

    private var controller: MediaController? = null
    private var loadJob: Job? = null
    private var searchJob: Job? = null
    private var gen = 0

    val visible: List<Station>
        get() = when {
            query.isNotBlank() -> searchResults
            tab == 0 -> favorites
            tab == 1 -> recents
            tab == 2 -> customs
            else -> loaded
        }

    init {
        connect()
        load()
    }

    // ---------- каталог ----------

    fun selectTab(i: Int) {
        tab = i
        if (i >= FIRST_CATEGORY_TAB) load() else error = null
    }

    fun reload() {
        if (query.isNotBlank()) onQuery(query) else load()
    }

    private fun load() {
        loadJob?.cancel()
        if (tab < FIRST_CATEGORY_TAB) {
            loading = false
            return
        }
        val category = CATEGORIES[tab - FIRST_CATEGORY_TAB]
        loaded = repo.builtIn(category)
        offlineCache = false
        val g = ++gen
        loadJob = viewModelScope.launch {
            loading = true
            error = null
            try {
                val r = repo.stations(category, russiaOnly)
                loaded = r.stations
                offlineCache = r.fromCache
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loaded = emptyList()
                error = "Не удалось загрузить станции.\n${e.message ?: e.javaClass.simpleName}"
            } finally {
                if (g == gen) loading = false
            }
        }
    }

    fun onQuery(q: String) {
        query = q
        searchJob?.cancel()
        if (q.isBlank()) {
            searchResults = emptyList()
            error = null
            loading = loadJob?.isActive == true
            return
        }
        val g = ++gen
        searchJob = viewModelScope.launch {
            delay(400)
            loading = true
            error = null
            try {
                searchResults = repo.search(q.trim(), russiaOnly)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                searchResults = emptyList()
                error = "Поиск недоступен.\n${e.message ?: e.javaClass.simpleName}"
            } finally {
                if (g == gen) loading = false
            }
        }
    }

    fun onRussiaOnly(v: Boolean) {
        russiaOnly = v
        prefs.russiaOnly = v
        reload()
    }

    // ---------- свои станции ----------

    /** Добавляет станцию по прямой ссылке на поток. Возвращает false, если данные неверны. */
    fun addCustom(name: String, url: String): Boolean {
        val n = name.trim()
        val u = url.trim()
        if (n.isEmpty() || !(u.startsWith("http://") || u.startsWith("https://"))) return false
        val s = Station(id = "custom-${System.currentTimeMillis()}", name = n, url = u)
        customs = listOf(s) + customs
        prefs.saveCustoms(customs)
        query = ""
        searchResults = emptyList()
        tab = 2
        error = null
        return true
    }

    fun removeCustom(s: Station) {
        customs = customs.filterNot { it.id == s.id }
        prefs.saveCustoms(customs)
    }

    // ---------- избранное / недавние ----------

    fun isFavorite(s: Station) = favorites.any { it.id == s.id }

    fun toggleFavorite(s: Station) {
        favorites = if (isFavorite(s)) favorites.filterNot { it.id == s.id } else listOf(s) + favorites
        prefs.saveFavorites(favorites)
    }

    private fun addRecent(s: Station) {
        recents = (listOf(s) + recents.filterNot { it.id == s.id }).take(30)
        prefs.saveRecents(recents)
    }

    // ---------- плеер ----------

    private fun connect() {
        val ctx = getApplication<Application>()
        val token = SessionToken(ctx, ComponentName(ctx, PlaybackService::class.java))
        val future = MediaController.Builder(ctx, token).buildAsync()
        future.addListener({
            val c = try {
                future.get()
            } catch (e: Exception) {
                return@addListener
            }
            controller = c
            c.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = sync(player)
            })
            sync(c)
        }, ContextCompat.getMainExecutor(ctx))
    }

    private fun sync(p: Player) {
        val item = p.currentMediaItem
        if (item == null) {
            current = null
        } else if (current?.id != item.mediaId) {
            current = (recents + favorites).firstOrNull { it.id == item.mediaId }
                ?: Station(item.mediaId, p.mediaMetadata.artist?.toString() ?: "Радио", "")
        }
        isPlaying = p.playWhenReady && p.playbackState != Player.STATE_IDLE
        buffering = p.playWhenReady && p.playbackState == Player.STATE_BUFFERING
        val title = p.mediaMetadata.title?.toString()
        nowPlaying = title?.takeIf { it.isNotBlank() && it != LIVE_TITLE && it != current?.name }
    }

    fun play(s: Station) {
        val c = controller ?: return
        current = s
        val uri = Uri.parse(s.url)
        val meta = MediaMetadata.Builder()
            .setTitle(LIVE_TITLE)
            .setArtist(s.name)
            .apply { if (s.logo.startsWith("http")) setArtworkUri(Uri.parse(s.logo)) }
            .build()
        val item = MediaItem.Builder()
            .setMediaId(s.id)
            .setUri(uri)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
            .setMediaMetadata(meta)
            .build()
        c.setMediaItem(item)
        c.prepare()
        c.play()
        addRecent(s)
    }

    fun toggle() {
        val c = controller ?: return
        if (c.playWhenReady && c.playbackState != Player.STATE_IDLE) {
            c.pause()
        } else {
            // Для эфира безопаснее переподключиться, чем играть устаревший буфер.
            current?.let { play(it) }
        }
    }

    fun stop() {
        val c = controller ?: return
        c.stop()
        c.clearMediaItems()
        SleepTimer.cancel()
        current = null
    }

    override fun onCleared() {
        controller?.release()
        controller = null
        super.onCleared()
    }
}
