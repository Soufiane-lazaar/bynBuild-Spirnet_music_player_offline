@file:OptIn(UnstableApi::class)

package com.luma.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import androidx.media3.common.util.BitmapLoader
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

object Hub {
    val sleepEnd = MutableStateFlow<Long?>(null)
    val errors = MutableSharedFlow<String>(extraBufferCapacity = 8)
}

fun mediaItem(uri: String, title: String, artist: String, album: String): MediaItem =
    MediaItem.Builder().setMediaId(uri).setUri(uri).setMediaMetadata(
        MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(album).setArtworkUri(Uri.parse(uri)).build()
    ).build()

fun Song.toItem() = mediaItem(uri, title, artist, album)

// ---------- Artwork (embedded art only, memory + disk cache, nothing downloaded) ----------
object Art {
    private val mem = object : LruCache<String, Bitmap>(((Runtime.getRuntime().maxMemory() / 1024) / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }
    private val none = ConcurrentHashMap.newKeySet<String>()
    private val pool = Executors.newFixedThreadPool(3).asCoroutineDispatcher()

    fun peek(k: String): Bitmap? = mem.get(k)
    suspend fun get(ctx: Context, k: String): Bitmap? = mem.get(k) ?: withContext(pool) { blocking(ctx, k) }

    fun blocking(ctx: Context, k: String): Bitmap? {
        mem.get(k)?.let { return it }
        if (k in none) return null
        val dir = File(ctx.cacheDir, "art").apply { mkdirs() }
        val h = MessageDigest.getInstance("SHA-1").digest(k.toByteArray()).joinToString("") { "%02x".format(it) }
        val f = File(dir, "$h.jpg")
        val n = File(dir, "$h.n")
        if (f.exists()) BitmapFactory.decodeFile(f.path)?.let { mem.put(k, it); return it }
        if (n.exists()) { none += k; return null }
        val b = extract(ctx, k)
        if (b == null) {
            none += k
            try { n.createNewFile() } catch (e: Exception) { }
            return null
        }
        try { FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) } } catch (e: Exception) { }
        mem.put(k, b)
        return b
    }

    private fun extract(ctx: Context, k: String): Bitmap? {
        val uri = Uri.parse(k)
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, uri)
            r.embeddedPicture?.let { return decode(it) }
        } catch (e: Exception) {
        } finally {
            try { r.release() } catch (e: Exception) { }
        }
        if (Build.VERSION.SDK_INT >= 29) {
            try { return ctx.contentResolver.loadThumbnail(uri, Size(512, 512), null) } catch (e: Exception) { }
        }
        return null
    }

    private fun decode(d: ByteArray): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(d, 0, d.size, o)
        var s = 1
        while (o.outWidth / (s * 2) >= 512 && o.outHeight / (s * 2) >= 512) s *= 2
        return BitmapFactory.decodeByteArray(d, 0, d.size, BitmapFactory.Options().apply { inSampleSize = s })
    }

    fun cacheSize(ctx: Context): Long = File(ctx.cacheDir, "art").walkTopDown().filter { it.isFile }.sumOf { it.length() }
    fun clear(ctx: Context) { File(ctx.cacheDir, "art").deleteRecursively(); mem.evictAll(); none.clear() }
}

class ArtLoader(private val ctx: Context) : BitmapLoader {
    private val ex = MoreExecutors.listeningDecorator(Executors.newFixedThreadPool(2))
    override fun supportsMimeType(mimeType: String) = true
    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        ex.submit(Callable<Bitmap> { BitmapFactory.decodeByteArray(data, 0, data.size) ?: throw IllegalStateException("bad") })
    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        ex.submit(Callable<Bitmap> { Art.blocking(ctx, uri.toString()) ?: throw IllegalStateException("none") })
}

// ---------- Equalizer & bass (only when the device supports them) ----------
object Fx {
    private var eq: Equalizer? = null
    private var bb: BassBoost? = null
    private var sp: android.content.SharedPreferences? = null
    var supported by mutableStateOf(false)
    var bassOk by mutableStateOf(false)
    var enabled by mutableStateOf(false)
    var levels by mutableStateOf(listOf<Int>())
    var bass by mutableIntStateOf(0)
    var min = 0
    var max = 0
    var freqs = listOf<Int>()

    fun attach(ctx: Context, session: Int) {
        release()
        val s = ctx.getSharedPreferences("fx", Context.MODE_PRIVATE)
        sp = s
        try {
            val e = Equalizer(0, session)
            val n = e.numberOfBands.toInt()
            val r = e.bandLevelRange
            min = r[0].toInt(); max = r[1].toInt()
            freqs = (0 until n).map { e.getCenterFreq(it.toShort()) / 1000 }
            val saved = (s.getString("lv", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }
            levels = List(n) { saved.getOrElse(it) { 0 }.coerceIn(min, max) }
            enabled = s.getBoolean("on", false)
            levels.forEachIndexed { i, l -> e.setBandLevel(i.toShort(), l.toShort()) }
            e.setEnabled(enabled)
            eq = e
            supported = true
        } catch (e: Exception) {
            supported = false; eq = null
        }
        try {
            val b = BassBoost(0, session)
            if (b.getStrengthSupported()) {
                bass = s.getInt("bass", 0)
                b.setStrength(bass.toShort())
                b.setEnabled(bass > 0)
                bb = b; bassOk = true
            } else { b.release(); bassOk = false }
        } catch (e: Exception) {
            bassOk = false; bb = null
        }
    }

    fun setOn(v: Boolean) { enabled = v; try { eq?.setEnabled(v) } catch (e: Exception) { }; sp?.edit()?.putBoolean("on", v)?.apply() }
    fun setLevel(i: Int, l: Int) {
        levels = levels.toMutableList().also { it[i] = l.coerceIn(min, max) }
        try { eq?.setBandLevel(i.toShort(), levels[i].toShort()) } catch (e: Exception) { }
        save()
    }
    fun setBassLevel(v: Int) {
        bass = v
        try { bb?.setStrength(v.toShort()); bb?.setEnabled(v > 0) } catch (e: Exception) { }
        sp?.edit()?.putInt("bass", v)?.apply()
    }
    fun preset(f: (Int, Int) -> Float) {
        val n = levels.size
        levels = List(n) { (f(it, n) * max).toInt().coerceIn(min, max) }
        levels.forEachIndexed { i, l -> try { eq?.setBandLevel(i.toShort(), l.toShort()) } catch (e: Exception) { } }
        save()
    }
    private fun save() { sp?.edit()?.putString("lv", levels.joinToString(","))?.apply() }
    fun release() {
        try { eq?.release() } catch (e: Exception) { }
        try { bb?.release() } catch (e: Exception) { }
        eq = null; bb = null
    }
}

// ---------- Persistent queue ----------
object QueueStore {
    class Saved(val items: List<MediaItem>, val index: Int, val pos: Long)
    private fun cl(s: CharSequence?) = (s ?: "").toString().replace('\t', ' ').replace('\n', ' ')

    fun saveQueue(ctx: Context, items: List<MediaItem>) {
        try {
            File(ctx.filesDir, "queue.txt").writeText(items.joinToString("\n") {
                listOf(it.mediaId, cl(it.mediaMetadata.title), cl(it.mediaMetadata.artist), cl(it.mediaMetadata.albumTitle)).joinToString("\t")
            })
        } catch (e: Exception) { }
    }

    fun savePos(ctx: Context, i: Int, p: Long) {
        try { File(ctx.filesDir, "pos.txt").writeText("$i,$p") } catch (e: Exception) { }
    }

    fun load(ctx: Context): Saved {
        return try {
            val q = File(ctx.filesDir, "queue.txt")
            if (!q.exists()) return Saved(emptyList(), 0, 0L)
            val items = q.readLines().filter { it.isNotBlank() }.map {
                val p = it.split('\t')
                mediaItem(p[0], p.getOrElse(1) { "" }, p.getOrElse(2) { "" }, p.getOrElse(3) { "" })
            }
            val pf = File(ctx.filesDir, "pos.txt")
            val ps = if (pf.exists()) pf.readText().split(",") else emptyList()
            val i = (ps.getOrNull(0)?.toIntOrNull() ?: 0).coerceIn(0, (items.size - 1).coerceAtLeast(0))
            Saved(items, i, ps.getOrNull(1)?.toLongOrNull() ?: 0L)
        } catch (e: Exception) {
            Saved(emptyList(), 0, 0L)
        }
    }
}

// ---------- Playback service (MediaSession, notification, lock-screen, Bluetooth) ----------
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private lateinit var player: ExoPlayer
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var playJob: Job? = null
    private var saveJob: Job? = null
    private var crossfade = 0
    private var fadeSleep = true
    private var focus = true
    private var errs = 0
    private var n = 0
    private val attrs = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()

    private inner class Cb : MediaSession.Callback {
        override fun onPlaybackResumption(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val s = QueueStore.load(this@PlaybackService)
            return if (s.items.isEmpty()) Futures.immediateFailedFuture(UnsupportedOperationException())
            else Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(s.items, s.index, s.pos))
        }
    }

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this).setAudioAttributes(attrs, true)
            .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_LOCAL).build()
        val s = QueueStore.load(this)
        if (s.items.isNotEmpty()) { player.setMediaItems(s.items, s.index, s.pos); player.prepare() }
        Fx.attach(this, player.audioSessionId)
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) errs = 0; track(); savePos() }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { track(); savePos() }
            override fun onTimelineChanged(timeline: Timeline, reason: Int) { scheduleSave() }
            override fun onAudioSessionIdChanged(audioSessionId: Int) { Fx.attach(this@PlaybackService, audioSessionId) }
            override fun onPlayerError(error: PlaybackException) {
                val t = player.currentMediaItem?.mediaMetadata?.title ?: ""
                Hub.errors.tryEmit("تعذّر تشغيل «$t» — تم تخطّيه")
                if (++errs < 6 && player.hasNextMediaItem()) {
                    player.seekToNextMediaItem(); player.prepare(); player.play()
                }
            }
        })
        session = MediaSession.Builder(this, player).setBitmapLoader(ArtLoader(this)).setCallback(Cb()).build()
        scope.launch {
            applicationContext.ds.data.collect { p ->
                crossfade = p[K.crossfade] ?: 0
                fadeSleep = p[K.fadeSleep] ?: true
                player.setHandleAudioBecomingNoisy(p[K.noisy] ?: true)
                val f = p[K.focus] ?: true
                if (f != focus) { focus = f; player.setAudioAttributes(attrs, f) }
            }
        }
        scope.launch { while (true) { delay(100); tick() } }
    }

    private fun tick() {
        var v = 1f
        val end = Hub.sleepEnd.value
        if (end != null) {
            val left = end - System.currentTimeMillis()
            if (left <= 0) { Hub.sleepEnd.value = null; player.pause() }
            else if (fadeSleep && left < 15_000 && player.isPlaying) v = left / 15_000f
        }
        if (crossfade > 0 && player.isPlaying) {
            val d = player.duration
            val p = player.currentPosition
            val ms = crossfade * 1000L
            if (d > ms * 2) {
                if (d - p < ms) v = minOf(v, ((d - p) / ms.toFloat()).coerceIn(0f, 1f))
                if (p < ms) v = minOf(v, (p / ms.toFloat()).coerceIn(0f, 1f))
            }
        }
        if (kotlin.math.abs(player.volume - v) > 0.01f) player.volume = v
        if (player.isPlaying && ++n % 50 == 0) savePos()
    }

    private fun track() {
        playJob?.cancel()
        val id = player.currentMediaItem?.mediaId
        if (player.isPlaying && id != null) playJob = scope.launch {
            delay(10_000)
            Db.get(this@PlaybackService).dao().recordPlay(id, System.currentTimeMillis())
        }
    }

    private fun savePos() {
        if (player.mediaItemCount > 0) QueueStore.savePos(this, player.currentMediaItemIndex, player.currentPosition)
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(1000)
            val items = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) }
            withContext(Dispatchers.IO) { QueueStore.saveQueue(this@PlaybackService, items) }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        savePos()
        scope.cancel()
        Fx.release()
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}

// ---------- UI-side connection to the service ----------
data class QItem(val id: String, val title: String, val artist: String, val album: String)
data class PState(
    val current: QItem? = null, val index: Int = 0, val playing: Boolean = false, val repeat: Int = 0,
    val speed: Float = 1f, val queue: List<QItem> = emptyList()
)

class PlayerClient(private val ctx: Context) {
    val state = MutableStateFlow(PState())
    val pos = MutableStateFlow(0L to 0L)
    private var c: MediaController? = null
    private val pending = ArrayList<(MediaController) -> Unit>()

    init {
        val f = MediaController.Builder(ctx, SessionToken(ctx, ComponentName(ctx, PlaybackService::class.java))).buildAsync()
        f.addListener({
            try {
                val mc = f.get()
                c = mc
                mc.addListener(object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) {
                        sync(events.contains(Player.EVENT_TIMELINE_CHANGED) || events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION))
                    }
                })
                sync(true)
                pending.forEach { it(mc) }
                pending.clear()
            } catch (e: Exception) { }
        }, ContextCompat.getMainExecutor(ctx))
    }

    private fun MediaItem.toQ() = QItem(
        mediaId, mediaMetadata.title?.toString() ?: "", mediaMetadata.artist?.toString() ?: "",
        mediaMetadata.albumTitle?.toString() ?: ""
    )

    private fun sync(rebuild: Boolean) {
        val mc = c ?: return
        val q = if (rebuild || state.value.queue.size != mc.mediaItemCount)
            (0 until mc.mediaItemCount).map { mc.getMediaItemAt(it).toQ() } else state.value.queue
        state.value = PState(
            mc.currentMediaItem?.toQ(), mc.currentMediaItemIndex,
            mc.isPlaying || (mc.playWhenReady && mc.playbackState == Player.STATE_BUFFERING),
            mc.repeatMode, mc.playbackParameters.speed, q
        )
        tickPos()
    }

    fun tickPos() {
        val mc = c ?: return
        pos.value = mc.currentPosition to mc.duration.coerceAtLeast(0L)
    }

    fun exec(b: (MediaController) -> Unit) { val mc = c; if (mc != null) b(mc) else pending += b }

    fun play(items: List<MediaItem>, start: Int = 0) = exec { it.setMediaItems(items, start, 0L); it.prepare(); it.play() }
    fun playNext(items: List<MediaItem>) = exec {
        if (it.mediaItemCount == 0) { it.setMediaItems(items); it.prepare(); it.play() }
        else it.addMediaItems(it.currentMediaItemIndex + 1, items)
    }
    fun enqueue(items: List<MediaItem>) = exec {
        if (it.mediaItemCount == 0) { it.setMediaItems(items); it.prepare(); it.play() } else it.addMediaItems(items)
    }
    fun toggle() = exec {
        if (it.isPlaying) it.pause() else {
            if (it.playbackState == Player.STATE_IDLE) it.prepare()
            if (it.playbackState == Player.STATE_ENDED) it.seekTo(0)
            it.play()
        }
    }
    fun next() = exec { it.seekToNextMediaItem() }
    fun prev() = exec { it.seekToPrevious() }
    fun seek(ms: Long) = exec { it.seekTo(ms); pos.value = ms to pos.value.second }
    fun jump(i: Int) = exec { it.seekTo(i, 0L); it.prepare(); it.play() }
    fun remove(i: Int) = exec { it.removeMediaItem(i) }
    fun move(from: Int, to: Int) = exec { it.moveMediaItem(from, to) }
    fun clear() = exec { it.clearMediaItems() }
    fun setRepeat(m: Int) = exec { it.repeatMode = m }
    fun setSpeed(f: Float) = exec { it.setPlaybackSpeed(f) }
    fun shuffleUpcoming() = exec {
        val cur = it.currentMediaItemIndex
        val n = it.mediaItemCount
        if (n - cur - 1 > 1) {
            val rest = (cur + 1 until n).map { i -> it.getMediaItemAt(i) }.shuffled()
            it.replaceMediaItems(cur + 1, n, rest)
        }
    }
}
