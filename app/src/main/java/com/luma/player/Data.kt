package com.luma.player

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Collections

const val UNK_ARTIST = "فنان غير معروف"
const val UNK_ALBUM = "ألبوم غير معروف"
const val UNK_GENRE = "غير مصنّف"

@Entity(tableName = "songs", indices = [Index("album"), Index("artist")])
data class Song(
    @PrimaryKey val uri: String, val title: String, val artist: String, val album: String,
    val albumArtist: String, val genre: String, val durationMs: Long, val track: Int, val disc: Int,
    val year: Int, val folder: String, val format: String, val bitrate: Int, val sampleRate: Int,
    val bitDepth: Int, val size: Long, val added: Long, val modified: Long, val src: String
) {
    val albumKey: String get() = "$albumArtist|$album"
}

@Entity(tableName = "favs") data class Fav(@PrimaryKey val uri: String)
@Entity(tableName = "stats") data class Stat(@PrimaryKey val uri: String, val plays: Int, val last: Long)
@Entity(tableName = "playlists") data class Playlist(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val created: Long)
@Entity(tableName = "pl_songs", indices = [Index("playlistId")])
data class PlSong(@PrimaryKey(autoGenerate = true) val id: Long = 0, val playlistId: Long, val uri: String, val pos: Int)
data class SongKey(val uri: String, val modified: Long, val size: Long, val src: String)

@Dao
abstract class LumaDao {
    @Query("SELECT * FROM songs") abstract fun songs(): Flow<List<Song>>
    @Query("SELECT uri, modified, size, src FROM songs") abstract suspend fun keys(): List<SongKey>
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun save(l: List<Song>)
    @Query("DELETE FROM songs WHERE uri IN (:l)") abstract suspend fun delSongs(l: List<String>)
    @Query("DELETE FROM songs WHERE src = :s") abstract suspend fun delSrc(s: String)
    @Query("DELETE FROM songs") abstract suspend fun clearSongs()

    @Query("SELECT uri FROM favs") abstract fun favs(): Flow<List<String>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun addFav(f: Fav)
    @Query("DELETE FROM favs WHERE uri IN (:l)") abstract suspend fun delFavs(l: List<String>)
    @Query("DELETE FROM favs") abstract suspend fun clearFavs()

    @Query("SELECT * FROM stats") abstract fun stats(): Flow<List<Stat>>
    @Query("SELECT * FROM stats WHERE uri = :u") abstract suspend fun stat(u: String): Stat?
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putStat(s: Stat)
    @Query("DELETE FROM stats") abstract suspend fun clearStats()

    @Query("SELECT * FROM playlists ORDER BY created DESC") abstract fun playlists(): Flow<List<Playlist>>
    @Query("SELECT * FROM pl_songs ORDER BY playlistId, pos") abstract fun plSongs(): Flow<List<PlSong>>
    @Query("SELECT * FROM pl_songs WHERE playlistId = :id ORDER BY pos") abstract suspend fun plList(id: Long): List<PlSong>
    @Insert abstract suspend fun addPlaylist(p: Playlist): Long
    @Insert abstract suspend fun addPlSongs(l: List<PlSong>)
    @Query("UPDATE playlists SET name = :n WHERE id = :id") abstract suspend fun rename(id: Long, n: String)
    @Query("DELETE FROM playlists WHERE id = :id") abstract suspend fun delPlaylist(id: Long)
    @Query("DELETE FROM pl_songs WHERE playlistId = :id") abstract suspend fun clearPl(id: Long)
    @Query("DELETE FROM pl_songs WHERE playlistId = :id AND uri IN (:uris)") abstract suspend fun delPlUris(id: Long, uris: List<String>)
    @Query("DELETE FROM playlists") abstract suspend fun clearPlaylists()
    @Query("DELETE FROM pl_songs") abstract suspend fun clearPlSongs()

    @Transaction open suspend fun recordPlay(u: String, t: Long) {
        putStat(Stat(u, (stat(u)?.plays ?: 0) + 1, t))
    }

    @Transaction open suspend fun addToPlaylist(id: Long, uris: List<String>) {
        val ex = plList(id)
        val have = ex.map { it.uri }.toSet()
        val add = uris.distinct().filter { it !in have }
        addPlSongs(add.mapIndexed { i, u -> PlSong(playlistId = id, uri = u, pos = ex.size + i) })
    }

    @Transaction open suspend fun setOrder(id: Long, uris: List<String>) {
        clearPl(id)
        addPlSongs(uris.mapIndexed { i, u -> PlSong(playlistId = id, uri = u, pos = i) })
    }

    @Transaction open suspend fun resetAll() {
        clearSongs(); clearStats(); clearFavs(); clearPlSongs(); clearPlaylists()
    }
}

@Database(entities = [Song::class, Fav::class, Stat::class, Playlist::class, PlSong::class], version = 1, exportSchema = false)
abstract class Db : RoomDatabase() {
    abstract fun dao(): LumaDao

    companion object {
        @Volatile private var inst: Db? = null
        fun get(c: Context): Db = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(c.applicationContext, Db::class.java, "luma.db")
                .fallbackToDestructiveMigration().build().also { inst = it }
        }
    }
}

val Context.ds: DataStore<Preferences> by preferencesDataStore(name = "luma")

object K {
    val onboarded = booleanPreferencesKey("onboarded")
    val theme = intPreferencesKey("theme")
    val accent = intPreferencesKey("accent")
    val dyn = booleanPreferencesKey("dyn")
    val glass = floatPreferencesKey("glass")
    val anim = booleanPreferencesKey("anim")
    val folders = stringSetPreferencesKey("folders")
    val shuffle = booleanPreferencesKey("shuffle")
    val repeat = intPreferencesKey("repeat")
    val speed = floatPreferencesKey("speed")
    val crossfade = intPreferencesKey("crossfade")
    val fadeSleep = booleanPreferencesKey("fadeSleep")
    val noisy = booleanPreferencesKey("noisy")
    val focus = booleanPreferencesKey("focus")
    val sort = intPreferencesKey("sort")
    val asc = booleanPreferencesKey("asc")
    val grid = booleanPreferencesKey("grid")
}

data class Cfg(
    val loaded: Boolean = false, val onboarded: Boolean = false, val theme: Int = 1, val accent: Int = 0,
    val dyn: Boolean = true, val glass: Float = 0.6f, val anim: Boolean = true, val folders: Set<String> = emptySet(),
    val shuffle: Boolean = false, val repeat: Int = 0, val speed: Float = 1f, val crossfade: Int = 0,
    val fadeSleep: Boolean = true, val noisy: Boolean = true, val focus: Boolean = true,
    val sort: Int = 0, val asc: Boolean = true, val grid: Boolean = true
)

fun Preferences.cfg() = Cfg(
    true, this[K.onboarded] ?: false, this[K.theme] ?: 1, this[K.accent] ?: 0, this[K.dyn] ?: true,
    this[K.glass] ?: 0.6f, this[K.anim] ?: true, this[K.folders] ?: emptySet(), this[K.shuffle] ?: false,
    this[K.repeat] ?: 0, this[K.speed] ?: 1f, this[K.crossfade] ?: 0, this[K.fadeSleep] ?: true,
    this[K.noisy] ?: true, this[K.focus] ?: true, this[K.sort] ?: 0, this[K.asc] ?: true, this[K.grid] ?: true
)

data class Scan(
    val running: Boolean = false, val found: Int = 0, val done: Int = 0, val total: Int = 0,
    val current: String = "", val errors: List<String> = emptyList(), val finished: Boolean = false
)

class Scanner(private val ctx: Context) {
    private val dao = Db.get(ctx).dao()
    val state = MutableStateFlow(Scan())
    @Volatile private var again = false
    private val exts = setOf("mp3", "flac", "wav", "aac", "m4a", "ogg", "opus", "oga", "wma", "amr", "mka", "3gp", "ape", "wv", "aif", "aiff", "mid")

    private class Cand(val uri: String, val name: String, val size: Long, val modified: Long, val folder: String, val added: Long, val src: String)

    fun dismiss() = state.update { it.copy(errors = emptyList()) }

    suspend fun scan(folders: Set<String>, media: Boolean) {
        if (state.value.running) { again = true; return }
        do {
            again = false
            state.value = Scan(running = true, current = "جارٍ البحث عن الملفات…")
            val errs = mutableListOf<String>()
            try {
                withContext(Dispatchers.IO) { run(folders, media, errs) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errs += "خطأ أثناء الفحص: ${e.message}"
            }
            state.update { it.copy(running = false, finished = true, errors = errs.take(20), current = "") }
        } while (again)
    }

    private suspend fun run(folders: Set<String>, media: Boolean, errs: MutableList<String>) {
        val cands = LinkedHashMap<String, Cand>()
        val seen = HashSet<String>()
        if (media) queryMs(cands, seen, errs)
        val ok = HashSet<String>()
        for (f in folders) if (queryTree(f, cands, seen, errs)) ok += f
        state.update { it.copy(found = cands.size) }
        val existing = dao.keys().associateBy { it.uri }
        val scanned = ok + (if (media) setOf("ms") else emptySet())
        existing.values.filter { it.src in scanned && it.uri !in cands }.map { it.uri }.chunked(500).forEach { dao.delSongs(it) }
        val todo = cands.values.filter { val e = existing[it.uri]; e == null || e.modified != it.modified || e.size != it.size }
        state.update { it.copy(total = todo.size) }
        val bad = Collections.synchronizedList(ArrayList<String>())
        val sem = Semaphore(4)
        var done = 0
        for (chunk in todo.chunked(100)) {
            val res = coroutineScope { chunk.map { c -> async { sem.withPermit { read(c, bad) } } }.awaitAll() }
            dao.save(res.filterNotNull())
            done += chunk.size
            state.update { it.copy(done = done, current = chunk.last().name) }
        }
        if (bad.isNotEmpty()) errs += "تعذّرت قراءة ${bad.size} ملف (تالف أو غير مدعوم): " + bad.take(3).joinToString("، ")
    }

    private fun queryMs(out: MutableMap<String, Cand>, seen: MutableSet<String>, errs: MutableList<String>) {
        try {
            val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            val proj = arrayOf(
                MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.SIZE,
                MediaStore.Audio.Media.DATE_MODIFIED, MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.DATA
            )
            ctx.contentResolver.query(base, proj, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, null)?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: ""
                    val size = c.getLong(2)
                    val path = c.getString(5) ?: ""
                    val uri = ContentUris.withAppendedId(base, c.getLong(0)).toString()
                    out[uri] = Cand(uri, name, size, c.getLong(3) * 1000, path.substringBeforeLast('/', ""), c.getLong(4) * 1000, "ms")
                    seen += "$name|$size"
                }
            }
        } catch (e: Exception) {
            errs += "تعذّرت قراءة مكتبة الوسائط: ${e.message}"
        }
    }

    private fun queryTree(root: String, out: MutableMap<String, Cand>, seen: MutableSet<String>, errs: MutableList<String>): Boolean {
        val label = Uri.decode(root).substringAfterLast(':').ifEmpty { "مجلد" }
        return try {
            val tree = Uri.parse(root)
            val rootId = DocumentsContract.getTreeDocumentId(tree)
            val stack = ArrayDeque<Pair<String, String>>()
            stack.add(rootId to rootId.substringAfter(':', rootId))
            val proj = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            )
            while (stack.isNotEmpty()) {
                val (id, path) = stack.removeLast()
                val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
                ctx.contentResolver.query(kids, proj, null, null, null)?.use { c ->
                    while (c.moveToNext()) {
                        val did = c.getString(0) ?: continue
                        val name = c.getString(1) ?: ""
                        val mime = c.getString(2) ?: ""
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            stack.add(did to "$path/$name")
                        } else if (mime.startsWith("audio/") || name.substringAfterLast('.', "").lowercase() in exts) {
                            val size = c.getLong(3)
                            if ("$name|$size" in seen) continue
                            val u = DocumentsContract.buildDocumentUriUsingTree(tree, did).toString()
                            val mod = c.getLong(4)
                            out[u] = Cand(u, name, size, mod, path, if (mod > 0) mod else System.currentTimeMillis(), root)
                            seen += "$name|$size"
                        }
                    }
                }
            }
            true
        } catch (e: SecurityException) {
            errs += "تم إلغاء صلاحية الوصول إلى المجلد «$label». أعد اختياره من الإعدادات."
            false
        } catch (e: Exception) {
            errs += "تعذّر فحص المجلد «$label»: ${e.message}"
            false
        }
    }

    private fun read(c: Cand, bad: MutableList<String>): Song? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, Uri.parse(c.uri))
            fun s(k: Int) = r.extractMetadata(k)?.trim()?.takeIf { it.isNotEmpty() }
            val dur = s(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (dur <= 0) { bad += c.name; return null }
            val artist = s(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            val ext = c.name.substringAfterLast('.', "").uppercase()
            val api31 = Build.VERSION.SDK_INT >= 31
            Song(
                uri = c.uri,
                title = s(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: c.name.substringBeforeLast('.'),
                artist = artist ?: UNK_ARTIST,
                album = s(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: UNK_ALBUM,
                albumArtist = s(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST) ?: artist ?: UNK_ARTIST,
                genre = s(MediaMetadataRetriever.METADATA_KEY_GENRE) ?: UNK_GENRE,
                durationMs = dur,
                track = s(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)?.substringBefore('/')?.toIntOrNull() ?: 0,
                disc = s(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)?.substringBefore('/')?.toIntOrNull() ?: 0,
                year = (s(MediaMetadataRetriever.METADATA_KEY_YEAR) ?: s(MediaMetadataRetriever.METADATA_KEY_DATE))?.take(4)?.toIntOrNull() ?: 0,
                folder = c.folder,
                format = ext,
                bitrate = (s(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L).div(1000).toInt(),
                sampleRate = if (api31) s(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 0 else 0,
                bitDepth = if (api31) s(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)?.toIntOrNull() ?: 0 else 0,
                size = c.size, added = c.added, modified = c.modified, src = c.src
            )
        } catch (e: Exception) {
            bad += c.name
            null
        } finally {
            try { r.release() } catch (e: Exception) { }
        }
    }
}
