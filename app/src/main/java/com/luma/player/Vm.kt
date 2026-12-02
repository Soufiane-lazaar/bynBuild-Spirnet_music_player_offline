package com.luma.player

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

fun hasAudioPerm(c: Context) = ContextCompat.checkSelfPermission(
    c, if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
) == PackageManager.PERMISSION_GRANTED

data class Album(val key: String, val title: String, val artist: String, val year: Int, val songs: List<Song>) {
    val art get() = songs.first().uri
    val dur get() = songs.sumOf { it.durationMs }
    val id get() = key.hashCode()
}
data class Artist(val name: String, val songs: List<Song>, val albums: List<Album>) { val id get() = name.hashCode() }
data class Genre(val name: String, val songs: List<Song>) { val id get() = name.hashCode() }
data class FolderG(val path: String, val songs: List<Song>) {
    val id get() = path.hashCode()
    val name get() = path.substringAfterLast('/').ifEmpty { path }
}
data class Lib(
    val albums: List<Album> = emptyList(), val artists: List<Artist> = emptyList(),
    val genres: List<Genre> = emptyList(), val folders: List<FolderG> = emptyList()
)
data class PlInfo(val pl: Playlist, val songs: List<Song>)
data class PlDlg(val id: Long? = null, val name: String = "", val uris: List<String> = emptyList())

fun trackOrder() = compareBy<Song>({ if (it.disc == 0) 1 else it.disc }, { if (it.track == 0) Int.MAX_VALUE else it.track }, { it.title.lowercase() })

fun buildLib(l: List<Song>): Lib {
    val albums = l.groupBy { it.albumKey }.map { (k, v) ->
        val s = v.sortedWith(trackOrder())
        Album(k, s.first().album, s.first().albumArtist, s.maxOf { it.year }, s)
    }.sortedBy { it.title.lowercase() }
    val artists = l.groupBy { it.artist }.map { (n, v) ->
        Artist(n, v.sortedWith(compareBy<Song>({ it.album.lowercase() }, { it.disc }, { it.track })), albums.filter { a -> a.songs.any { it.artist == n } })
    }.sortedBy { it.name.lowercase() }
    val genres = l.groupBy { it.genre }.map { (n, v) -> Genre(n, v.sortedBy { it.title.lowercase() }) }.sortedBy { it.name.lowercase() }
    val folders = l.groupBy { it.folder }.map { (n, v) -> FolderG(n, v.sortedBy { it.title.lowercase() }) }.sortedBy { it.path.lowercase() }
    return Lib(albums, artists, genres, folders)
}

fun quickMix(songs: List<Song>, favs: Set<String>, stats: Map<String, Stat>, seed: Int): List<Song> {
    val r = java.util.Random(seed.toLong() * 7919 + songs.size)
    val top = songs.filter { stats[it.uri] != null }.sortedByDescending { stats[it.uri]!!.plays }.take(40).shuffled(r).take(10)
    val fv = songs.filter { it.uri in favs }.shuffled(r).take(10)
    val rest = songs.shuffled(r).take(30)
    return (top + fv + rest).distinctBy { it.uri }.take(30).shuffled(r)
}

class Vm(app: Application) : AndroidViewModel(app) {
    private val ctx = app.applicationContext
    val dao = Db.get(ctx).dao()
    val scanner = Scanner(ctx)
    val player = PlayerClient(ctx)
    val loaded = MutableStateFlow(false)

    val cfg = ctx.ds.data.map { it.cfg() }.stateIn(viewModelScope, SharingStarted.Eagerly, Cfg())
    val songs = dao.songs().onEach { loaded.value = true }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val byUri = songs.map { l -> l.associateBy { it.uri } }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val favs = dao.favs().map { it.toSet() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val stats = dao.stats().map { l -> l.associateBy { it.uri } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val lib = songs.map { buildLib(it) }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, Lib())
    val playlists = combine(dao.playlists(), dao.plSongs(), byUri) { p, e, m ->
        val g = e.groupBy { it.playlistId }
        p.map { pl -> PlInfo(pl, g[pl.id].orEmpty().sortedBy { it.pos }.mapNotNull { x -> m[x.uri] }) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    var npOpen by mutableStateOf(false)
    var libTab by mutableIntStateOf(0)
    var addTo by mutableStateOf<List<String>?>(null)
    var info by mutableStateOf<Song?>(null)
    var plDlg by mutableStateOf<PlDlg?>(null)
    val msgs = MutableSharedFlow<String>(extraBufferCapacity = 8)

    init {
        viewModelScope.launch { Hub.errors.collect { msgs.emit(it) } }
        viewModelScope.launch {
            val c = ctx.ds.data.first().cfg()
            player.exec { it.repeatMode = c.repeat; it.setPlaybackSpeed(c.speed) }
        }
    }

    fun <T> set(k: Preferences.Key<T>, v: T) { viewModelScope.launch { ctx.ds.edit { it[k] = v } } }
    fun scan() { viewModelScope.launch { scanner.scan(cfg.value.folders, hasAudioPerm(ctx)) } }
    fun addFolder(u: String) { viewModelScope.launch { ctx.ds.edit { it[K.folders] = (it[K.folders] ?: emptySet()) + u } } }
    fun removeFolder(u: String) {
        viewModelScope.launch {
            ctx.ds.edit { it[K.folders] = (it[K.folders] ?: emptySet()) - u }
            try { ctx.contentResolver.releasePersistableUriPermission(Uri.parse(u), Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: Exception) { }
            dao.delSrc(u)
        }
    }
    fun resetAll() {
        viewModelScope.launch {
            player.clear()
            dao.resetAll()
            ctx.ds.edit { it[K.folders] = emptySet() }
            Art.clear(ctx)
            msgs.emit("تمت إعادة ضبط المكتبة (ملفاتك الصوتية لم تُمَسّ)")
        }
    }
    fun clearArt() { Art.clear(ctx); viewModelScope.launch { msgs.emit("تم مسح ذاكرة الأغلفة") } }

    fun toggleFav(uris: List<String>) {
        viewModelScope.launch {
            val f = favs.value
            if (uris.all { it in f }) dao.delFavs(uris) else uris.filter { it !in f }.forEach { dao.addFav(Fav(it)) }
        }
    }

    fun play(list: List<Song>, idx: Int = 0, shuffle: Boolean = false) {
        if (list.isEmpty()) return
        val sh = shuffle || cfg.value.shuffle
        val ordered = when {
            !sh -> list
            shuffle -> list.shuffled()
            else -> listOf(list[idx]) + list.filterIndexed { i, _ -> i != idx }.shuffled()
        }
        if (shuffle) set(K.shuffle, true)
        player.play(ordered.map { it.toItem() }, if (sh) 0 else idx)
    }
    fun playNext(l: List<Song>) { player.playNext(l.map { it.toItem() }); toast("ستُشغَّل بعد المقطع الحالي") }
    fun enqueue(l: List<Song>) { player.enqueue(l.map { it.toItem() }); toast("أُضيفت إلى قائمة الانتظار") }
    fun toast(s: String) { viewModelScope.launch { msgs.emit(s) } }
    fun toggleShuffle() {
        val v = !cfg.value.shuffle
        set(K.shuffle, v)
        if (v) player.shuffleUpcoming()
    }
    fun cycleRepeat() {
        val n = when (player.state.value.repeat) { Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL; Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }
        player.setRepeat(n); set(K.repeat, n)
    }
    fun setSpeed(f: Float) { player.setSpeed(f); set(K.speed, f) }
    fun seek(ms: Long) = player.seek(ms)
    fun tick() = player.tickPos()
    fun startSleep(min: Int) { Hub.sleepEnd.value = System.currentTimeMillis() + min * 60_000L; toast("سيتوقف التشغيل بعد $min دقيقة") }
    fun cancelSleep() { Hub.sleepEnd.value = null }

    fun createPlaylist(name: String, uris: List<String> = emptyList()) {
        viewModelScope.launch {
            val id = dao.addPlaylist(Playlist(name = name.trim(), created = System.currentTimeMillis()))
            if (uris.isNotEmpty()) dao.addToPlaylist(id, uris)
            msgs.emit("تم إنشاء «${name.trim()}»")
        }
    }
    fun addToPlaylist(id: Long, uris: List<String>) { viewModelScope.launch { dao.addToPlaylist(id, uris); msgs.emit("تمت الإضافة إلى القائمة") } }
    fun removeFromPlaylist(id: Long, uris: List<String>) { viewModelScope.launch { dao.delPlUris(id, uris) } }
    fun renamePlaylist(id: Long, name: String) { viewModelScope.launch { dao.rename(id, name.trim()) } }
    fun deletePlaylist(id: Long) { viewModelScope.launch { dao.clearPl(id); dao.delPlaylist(id) } }
    fun reorderPlaylist(id: Long, from: Int, to: Int) {
        val l = playlists.value.firstOrNull { it.pl.id == id }?.songs?.map { it.uri }?.toMutableList() ?: return
        l.add(to, l.removeAt(from))
        viewModelScope.launch { dao.setOrder(id, l) }
    }
}
