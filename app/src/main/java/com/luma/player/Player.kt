@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.luma.player

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

// ---------------- Drag & drop reorder list ----------------
private class ReorderEntry<T>(val k: Int, val orig: Int, val v: T)

@Composable
fun <T> ReorderList(
    items: List<T>, itemHeight: Dp, modifier: Modifier = Modifier, state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(), onCommit: (Int, Int) -> Unit,
    content: @Composable (T, Int, Modifier, Boolean) -> Unit
) {
    val local = remember(items) { mutableStateListOf<ReorderEntry<T>>().apply { addAll(items.mapIndexed { i, v -> ReorderEntry(i, i, v) }) } }
    var drag by remember { mutableStateOf<Int?>(null) }
    var off by remember { mutableFloatStateOf(0f) }
    var from by remember { mutableIntStateOf(-1) }
    val hPx = with(LocalDensity.current) { itemHeight.toPx() }
    val commit by rememberUpdatedState(onCommit)
    LazyColumn(modifier, state, contentPadding) {
        items(local, key = { it.k }) { r ->
            val isDrag = drag == r.k
            val handle = Modifier.pointerInput(r.k) {
                detectDragGestures(
                    onDragStart = { drag = r.k; off = 0f; from = local.indexOfFirst { it.k == r.k } },
                    onDragEnd = {
                        val to = local.indexOfFirst { it.k == r.k }
                        if (from >= 0 && to != from) commit(from, to)
                        drag = null; off = 0f
                    },
                    onDragCancel = { drag = null; off = 0f }
                ) { ch, d ->
                    ch.consume()
                    off += d.y
                    val cur = local.indexOfFirst { it.k == r.k }
                    val tgt = (cur + (off / hPx).roundToInt()).coerceIn(0, local.lastIndex)
                    if (tgt != cur) { local.add(tgt, local.removeAt(cur)); off -= (tgt - cur) * hPx }
                }
            }
            Box(Modifier.fillMaxWidth().height(itemHeight).zIndex(if (isDrag) 1f else 0f).graphicsLayer { translationY = if (isDrag) off else 0f }) {
                content(r.v, r.orig, handle, isDrag)
            }
        }
    }
}

// ---------------- Queue ----------------
@Composable
fun QueuePanel(vm: Vm, onClose: () -> Unit) {
    val st by vm.player.state.collectAsState()
    val a = LocalAccent.current
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.Rounded.KeyboardArrowDown, "إغلاق") }
            Column(Modifier.weight(1f)) {
                Text("قائمة الانتظار", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                val upcoming = (st.queue.size - st.index - 1).coerceAtLeast(0)
                Text("${st.queue.size} مقطع · $upcoming قادم", color = dim(), fontSize = 13.sp)
            }
            IconButton({ vm.player.shuffleUpcoming() }) { Icon(Icons.Rounded.Shuffle, "خلط القادم") }
            IconButton({ confirm = true }) { Icon(Icons.Rounded.Delete, "مسح") }
        }
        if (st.queue.isEmpty()) EmptyState(Icons.Rounded.QueueMusic, "القائمة فارغة", "أضف أغاني من أي قائمة عبر «إضافة إلى قائمة الانتظار».")
        else ReorderList(
            st.queue, 64.dp, Modifier.weight(1f), rememberLazyListState(maxOf(0, st.index - 1)),
            onCommit = { f, t -> vm.player.move(f, t) }
        ) { q, orig, handle, dragging ->
            val now = orig == st.index
            Row(
                Modifier.fillMaxSize().background(if (dragging) a.copy(0.14f) else Color.Transparent)
                    .clickable { vm.player.jump(orig) }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtImage(q.id, Modifier.size(46.dp), RoundedCornerShape(10.dp))
                HS(12)
                Column(Modifier.weight(1f)) {
                    Text(q.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (now) a else fg(), fontWeight = FontWeight.Medium)
                    Text(q.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = dim(), fontSize = 12.sp)
                }
                IconButton({ vm.player.remove(orig) }) { Icon(Icons.Rounded.Close, "إزالة", tint = dim()) }
                Icon(Icons.Rounded.DragHandle, "اسحب للترتيب", handle.size(40.dp).padding(8.dp), tint = dim())
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false }, title = { Text("مسح قائمة الانتظار؟") },
        confirmButton = { TextButton({ vm.player.clear(); confirm = false; onClose() }) { Text("مسح") } },
        dismissButton = { TextButton({ confirm = false }) { Text("إلغاء") } }
    )
}

// ---------------- Equalizer ----------------
@Composable
fun EqualizerScreen(onBack: () -> Unit) {
    val a = LocalAccent.current
    val sc = SliderDefaults.colors(thumbColor = a, activeTrackColor = a, inactiveTrackColor = fg().copy(0.15f))
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.Rounded.KeyboardArrowDown, "إغلاق") }
            Text("المعادِل", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        if (!Fx.supported) {
            EmptyState(Icons.Rounded.Equalizer, "غير مدعوم", "لا يوفّر جهازك معادِلًا لمخرج الصوت الحالي. ابدأ تشغيل أغنية ثم أعد المحاولة.")
        } else {
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("تفعيل المعادِل", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Switch(Fx.enabled, { Fx.setOn(it) }, colors = SwitchDefaults.colors(checkedTrackColor = a, checkedThumbColor = Color.White))
                    }
                    VS(8)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        Chip("مسطّح", false) { Fx.preset { _, _ -> 0f } }
                        Chip("جهير أقوى", false) { Fx.preset { i, _ -> if (i == 0) 0.8f else if (i == 1) 0.5f else 0f } }
                        Chip("صوت بشري", false) { Fx.preset { i, n -> if (i in n / 3..(2 * n / 3)) 0.5f else 0f } }
                        Chip("ترددات عالية", false) { Fx.preset { i, n -> if (i >= n - 2) 0.7f else 0f } }
                    }
                    VS(8)
                    Ltr {
                        Fx.levels.forEachIndexed { i, l ->
                            val f = Fx.freqs.getOrElse(i) { 0 }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (f >= 1000) "${f / 1000} kHz" else "$f Hz", Modifier.width(64.dp), fontSize = 12.sp, color = dim())
                                Slider(l.toFloat(), { Fx.setLevel(i, it.roundToInt()) }, Modifier.weight(1f), valueRange = Fx.min.toFloat()..Fx.max.toFloat(), colors = sc)
                                Text(String.format(java.util.Locale.ENGLISH, "%.1f dB", l / 100f), Modifier.width(60.dp), fontSize = 12.sp, color = dim(), textAlign = TextAlign.End)
                            }
                        }
                    }
                }
            }
            VS(14)
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("تعزيز الجهير", fontWeight = FontWeight.SemiBold)
                    if (Fx.bassOk) Ltr {
                        Slider(Fx.bass.toFloat(), { Fx.setBassLevel(it.roundToInt()) }, valueRange = 0f..1000f, colors = sc)
                    } else Text("غير مدعوم على هذا الجهاز", color = dim(), fontSize = 13.sp)
                }
            }
            VS(10)
            Text("المعادِل خيار اختياري ومعطّل افتراضيًا؛ لا تُطبَّق أي مؤثرات على الصوت ما لم تفعّله.", color = dim(), fontSize = 12.sp)
        }
        VS(24)
    }
}

// ---------------- Sheets & dialogs ----------------
@Composable
fun SpeedSheet(vm: Vm, cur: Float, onDismiss: () -> Unit) {
    GlassModal(onDismiss) {
        Text("سرعة التشغيل", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        VS(14)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s -> Chip("${s}×", abs(cur - s) < 0.01f) { vm.setSpeed(s); onDismiss() } }
        }
    }
}

@Composable
fun SleepSheet(vm: Vm, fade: Boolean, onDismiss: () -> Unit) {
    val end by Hub.sleepEnd.collectAsState()
    val left by produceState(0L, end) { while (true) { value = ((end ?: 0L) - System.currentTimeMillis()).coerceAtLeast(0L); delay(1000) } }
    var custom by remember { mutableStateOf("") }
    GlassModal(onDismiss) {
        Text("مؤقّت النوم", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        VS(8)
        if (end != null) {
            Text("يتوقف التشغيل بعد ${fmt(left)}", color = LocalAccent.current)
            VS(8)
            GlassButton("إلغاء المؤقّت", { vm.cancelSleep() })
            VS(12)
        }
        listOf(5, 10, 15, 30, 45, 60).chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { m -> Chip("$m د", false) { vm.startSleep(m); onDismiss() } }
            }
        }
        VS(8)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                custom, { custom = it.filter { c -> c.isDigit() }.take(3) }, Modifier.weight(1f), singleLine = true,
                label = { Text("دقائق مخصّصة") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            HS(10)
            GlassButton("ابدأ", { custom.toIntOrNull()?.takeIf { it > 0 }?.let { vm.startSleep(it); onDismiss() } }, primary = true)
        }
        VS(8)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("خفض الصوت تدريجيًا قبل الإيقاف", Modifier.weight(1f))
            Switch(fade, { vm.set(K.fadeSleep, it) }, colors = SwitchDefaults.colors(checkedTrackColor = LocalAccent.current, checkedThumbColor = Color.White))
        }
    }
}

@Composable
fun SongInfoSheet(vm: Vm, s: Song) {
    val rows = listOf(
        "العنوان" to s.title, "الفنان" to s.artist, "الألبوم" to s.album, "فنان الألبوم" to s.albumArtist, "النوع" to s.genre,
        "السنة" to (if (s.year > 0) s.year.toString() else "—"),
        "المقطع / القرص" to "${if (s.track > 0) s.track else "—"} / ${if (s.disc > 0) s.disc else "—"}",
        "الصيغة" to s.format.ifEmpty { "—" },
        "معدل البت" to (if (s.bitrate > 0) "${s.bitrate} kbps" else "—"),
        "معدّل العيّنة" to (if (s.sampleRate > 0) "${s.sampleRate} Hz" else "—"),
        "عمق البت" to (if (s.bitDepth > 0) "${s.bitDepth} bit" else "—"),
        "المدة" to fmt(s.durationMs), "الحجم" to fmtSize(s.size), "المجلد" to s.folder
    )
    GlassModal({ vm.info = null }) {
        Text("معلومات الصوت", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        VS(10)
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            rows.forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Text(k, Modifier.width(110.dp), color = dim(), fontSize = 13.sp)
                    Text(v, Modifier.weight(1f), fontSize = 13.sp)
                }
            }
            VS(10)
            Text(
                "يُشغَّل الملف الأصلي دون تحويل أو تقليل جودة من جهة التطبيق. يمرّ الصوت بعدها عبر نظام أندرويد وقد يُعاد أخذ العيّنات بحسب الجهاز، لذلك لا نَعِد بتشغيل Bit-perfect.",
                color = dim(), fontSize = 12.sp
            )
        }
    }
}

@Composable
fun AddToPlaylistSheet(vm: Vm, uris: List<String>) {
    val pls by vm.playlists.collectAsState()
    GlassModal({ vm.addTo = null }) {
        Text("إضافة إلى قائمة تشغيل", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        VS(12)
        GlassButton("قائمة جديدة", { vm.plDlg = PlDlg(uris = uris); vm.addTo = null }, Modifier.fillMaxWidth(), Icons.Rounded.Add, primary = true)
        VS(8)
        LazyColumn(Modifier.heightIn(max = 360.dp)) {
            items(pls, key = { it.pl.id }) { p ->
                Row(Modifier.fillMaxWidth().clickable { vm.addToPlaylist(p.pl.id, uris); vm.addTo = null }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PlaylistArt(p.songs, Modifier.size(48.dp), RoundedCornerShape(10.dp))
                    HS(12)
                    Column {
                        Text(p.pl.name, fontWeight = FontWeight.Medium)
                        Text("${p.songs.size} أغنية", color = dim(), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistDialog(vm: Vm, d: PlDlg) {
    var name by remember { mutableStateOf(d.name) }
    AlertDialog(
        onDismissRequest = { vm.plDlg = null },
        title = { Text(if (d.id == null) "قائمة تشغيل جديدة" else "إعادة تسمية القائمة") },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("اسم القائمة") }) },
        confirmButton = {
            TextButton({
                if (name.isNotBlank()) {
                    val id = d.id
                    if (id == null) vm.createPlaylist(name, d.uris) else vm.renamePlaylist(id, name)
                    vm.plDlg = null
                }
            }) { Text("حفظ") }
        },
        dismissButton = { TextButton({ vm.plDlg = null }) { Text("إلغاء") } }
    )
}

@Composable
fun SongPickerSheet(vm: Vm, exclude: Set<String>, onDismiss: () -> Unit, onDone: (List<String>) -> Unit) {
    val songs by vm.songs.collectAsState()
    var q by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf(setOf<String>()) }
    val list = remember(q, songs) {
        songs.filter { it.uri !in exclude && (q.isBlank() || has(it.title, q) || has(it.artist, q)) }.take(300)
    }
    GlassModal(onDismiss) {
        Text("أضف أغاني", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        VS(10)
        GlassSearchBar(q, { q = it })
        VS(6)
        LazyColumn(Modifier.heightIn(max = 380.dp)) {
            items(list, key = { it.uri }) { s ->
                Row(
                    Modifier.fillMaxWidth().clickable { sel = if (s.uri in sel) sel - s.uri else sel + s.uri }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(s.uri in sel, null)
                    HS(8)
                    Column {
                        Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = dim(), fontSize = 12.sp)
                    }
                }
            }
        }
        VS(8)
        GlassButton("إضافة (${sel.size})", { if (sel.isNotEmpty()) onDone(sel.toList()) }, Modifier.fillMaxWidth(), primary = true)
    }
}

// ---------------- Now Playing ----------------
@Composable
fun PlayerProgress(vm: Vm) {
    val (p, d) = vm.player.pos.collectAsState().value
    var drag by remember { mutableStateOf<Float?>(null) }
    val frac = drag ?: if (d > 0) (p.toFloat() / d).coerceIn(0f, 1f) else 0f
    val shown = (frac * d).toLong()
    Column {
        Ltr { GlassSlider(frac, { drag = it }, { vm.seek((it * d).toLong()); drag = null }, Modifier.fillMaxWidth()) }
        Ltr {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(fmt(shown), fontSize = 12.sp, color = Color.White.copy(0.7f))
                Text("-" + fmt(d - shown), fontSize = 12.sp, color = Color.White.copy(0.7f))
            }
        }
    }
}

@Composable
fun NowPlaying(vm: Vm) {
    val st by vm.player.state.collectAsState()
    val cur = st.current
    LaunchedEffect(cur == null) { if (cur == null) vm.npOpen = false }
    if (cur == null) return
    val ctx = LocalContext.current
    val cfg by vm.cfg.collectAsState()
    val favs by vm.favs.collectAsState()
    val map by vm.byUri.collectAsState()
    val song = map[cur.id]
    val fav = cur.id in favs
    var panel by remember { mutableIntStateOf(0) }
    var sheet by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    val tint by produceState<Color?>(null, cur.id) { value = dominant(ctx, cur.id) }
    val bg by animateColorAsState((if (cfg.dyn) tint else null) ?: Color(0xFF15151B), tween(800), label = "bg")
    val sleeping by Hub.sleepEnd.collectAsState()
    val white = Color.White
    BackHandler { if (panel != 0) panel = 0 else vm.npOpen = false }

    MaterialTheme(colorScheme = darkScheme(LocalAccent.current)) {
        CompositionLocalProvider(LocalDark provides true) {
            Box(Modifier.fillMaxSize().background(Ink)) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(bg.copy(alpha = 0.9f), Ink))))
                ArtImage(
                    cur.id,
                    Modifier.fillMaxSize().alpha(if (Build.VERSION.SDK_INT >= 31) 0.3f else 0.12f).then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(60.dp) else Modifier),
                    RectangleShape
                )
                Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp)) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ vm.npOpen = false }) { Icon(Icons.Rounded.KeyboardArrowDown, "تصغير", tint = white) }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("قيد التشغيل", fontSize = 11.sp, color = white.copy(0.6f))
                            Text(cur.album.ifEmpty { "—" }, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = white, fontWeight = FontWeight.Medium)
                        }
                        Box {
                            IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, "المزيد", tint = white) }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem({ Text("معلومات الأغنية") }, { menu = false; song?.let { vm.info = it } }, leadingIcon = { Icon(Icons.Rounded.Info, null) })
                                DropdownMenuItem({ Text("إضافة إلى قائمة تشغيل") }, { menu = false; vm.addTo = listOf(cur.id) }, leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null) })
                                DropdownMenuItem({ Text("مؤقّت النوم") }, { menu = false; sheet = 2 }, leadingIcon = { Icon(Icons.Rounded.Timer, null) })
                            }
                        }
                    }
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val s = minOf(maxWidth, maxHeight)
                        Crossfade(cur.id, animationSpec = tween(450), label = "art") { k ->
                            ArtImage(
                                k,
                                Modifier.size(s).pointerInput(Unit) {
                                    var dx = 0f; var dy = 0f
                                    detectDragGestures(
                                        onDragStart = { dx = 0f; dy = 0f },
                                        onDragEnd = {
                                            if (dy > 200f && dy > abs(dx)) vm.npOpen = false
                                            else if (dx > 140f) vm.player.prev()
                                            else if (dx < -140f) vm.player.next()
                                        }
                                    ) { c, d -> c.consume(); dx += d.x; dy += d.y }
                                },
                                RoundedCornerShape(28.dp)
                            )
                        }
                    }
                    VS(18)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(cur.title, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = white)
                            Text(cur.artist, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = white.copy(0.7f))
                        }
                        GlassIconButton(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "مفضلة", tint = if (fav) LocalAccent.current else white) { vm.toggleFav(listOf(cur.id)) }
                    }
                    VS(10)
                    PlayerProgress(vm)
                    VS(6)
                    Ltr {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            IconButton({ vm.toggleShuffle() }) { Icon(Icons.Rounded.Shuffle, "عشوائي", tint = if (cfg.shuffle) LocalAccent.current else white.copy(0.7f)) }
                            IconButton({ vm.player.prev() }, Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipPrevious, "السابق", Modifier.size(38.dp), tint = white) }
                            Box(
                                Modifier.size(72.dp).clip(CircleShape).background(white).clickable { vm.player.toggle() },
                                contentAlignment = Alignment.Center
                            ) { Icon(if (st.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "تشغيل/إيقاف", Modifier.size(40.dp), tint = Color(0xFF0A0A0F)) }
                            IconButton({ vm.player.next() }, Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipNext, "التالي", Modifier.size(38.dp), tint = white) }
                            IconButton({ vm.cycleRepeat() }) {
                                Icon(
                                    if (st.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, "تكرار",
                                    tint = if (st.repeat != Player.REPEAT_MODE_OFF) LocalAccent.current else white.copy(0.7f)
                                )
                            }
                        }
                    }
                    VS(14)
                    GlassCard(Modifier.fillMaxWidth().padding(bottom = 12.dp), RoundedCornerShape(28.dp)) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                            IconButton({ panel = 1 }) { Icon(Icons.Rounded.QueueMusic, "قائمة الانتظار", tint = white) }
                            IconButton({ sheet = 1 }) { Icon(Icons.Rounded.Speed, "السرعة", tint = if (abs(st.speed - 1f) > 0.01f) LocalAccent.current else white) }
                            IconButton({ sheet = 2 }) { Icon(Icons.Rounded.Timer, "مؤقّت النوم", tint = if (sleeping != null) LocalAccent.current else white) }
                            IconButton({ vm.addTo = listOf(cur.id) }) { Icon(Icons.Rounded.PlaylistAdd, "إلى قائمة", tint = white) }
                            IconButton({ panel = 2 }) { Icon(Icons.Rounded.Equalizer, "المعادِل", tint = white) }
                            IconButton({ song?.let { vm.info = it } }) { Icon(Icons.Rounded.Info, "معلومات", tint = white) }
                        }
                    }
                }
                AnimatedVisibility(panel != 0, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                    Box(Modifier.fillMaxSize().background(Ink.copy(alpha = 0.97f))) {
                        if (panel == 2) EqualizerScreen { panel = 0 } else QueuePanel(vm) { panel = 0 }
                    }
                }
            }
        }
    }
    if (sheet == 1) SpeedSheet(vm, st.speed) { sheet = 0 }
    if (sheet == 2) SleepSheet(vm, cfg.fadeSleep) { sheet = 0 }
}
