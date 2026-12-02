@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.luma.player

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import java.util.Calendar
import java.util.Locale

val LocalAddFolder = staticCompositionLocalOf<() -> Unit> { {} }

fun fmt(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    val h = s / 3600; val m = s % 3600 / 60; val x = s % 60
    return if (h > 0) String.format(Locale.ENGLISH, "%d:%02d:%02d", h, m, x) else String.format(Locale.ENGLISH, "%d:%02d", m, x)
}
fun fmtLong(ms: Long): String { val m = ms / 60000; val h = m / 60; return if (h > 0) "$h س ${m % 60} د" else "$m د" }
fun fmtSize(b: Long): String = if (b >= 1L shl 30) String.format(Locale.ENGLISH, "%.2f GB", b / 1073741824.0) else String.format(Locale.ENGLISH, "%.1f MB", b / 1048576.0)
fun greeting(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when { h in 5..11 -> "صباح الخير"; h in 12..17 -> "طاب يومك"; h in 18..22 -> "مساء الخير"; else -> "ليلة هادئة" }
}
fun goTab(nav: NavController, route: String) {
    nav.navigate(route) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
}

@Composable
fun BackTop(nav: NavController, title: String = "", trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "رجوع") { nav.popBackStack() }
        HS(12)
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing()
    }
}

@Composable
fun Header(title: String, subtitle: String? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            if (subtitle != null) Text(subtitle, color = dim())
        }
        trailing()
    }
}

@Composable
fun CardItem(key: String?, title: String, sub: String, round: Boolean = false, onClick: () -> Unit) {
    Column(Modifier.width(140.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)) {
        ArtImage(key, Modifier.size(140.dp), if (round) CircleShape else RoundedCornerShape(20.dp))
        VS(8)
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium, fontSize = 14.sp, textAlign = if (round) TextAlign.Center else null, modifier = Modifier.fillMaxWidth())
        Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, color = dim(), fontSize = 12.sp, textAlign = if (round) TextAlign.Center else null, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun <T> Carousel(items: List<T>, content: @Composable (T, Int) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        itemsIndexed(items) { i, x -> content(x, i) }
    }
}

@Composable
fun ListRow(key: String?, title: String, sub: String, round: Boolean = false, onClick: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        ArtImage(key, Modifier.size(56.dp), if (round) CircleShape else RoundedCornerShape(14.dp))
        HS(14)
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, color = dim(), fontSize = 12.sp)
        }
        trailing?.invoke()
    }
}

@Composable
fun PlaylistArt(songs: List<Song>, modifier: Modifier, shape: Shape = RoundedCornerShape(20.dp)) {
    val keys = remember(songs) { songs.distinctBy { it.albumKey }.take(4).map { it.uri } }
    if (keys.size < 4) ArtImage(keys.firstOrNull(), modifier, shape)
    else Column(modifier.clip(shape)) {
        Row(Modifier.weight(1f)) {
            ArtImage(keys[0], Modifier.weight(1f).fillMaxHeight(), androidx.compose.ui.graphics.RectangleShape)
            ArtImage(keys[1], Modifier.weight(1f).fillMaxHeight(), androidx.compose.ui.graphics.RectangleShape)
        }
        Row(Modifier.weight(1f)) {
            ArtImage(keys[2], Modifier.weight(1f).fillMaxHeight(), androidx.compose.ui.graphics.RectangleShape)
            ArtImage(keys[3], Modifier.weight(1f).fillMaxHeight(), androidx.compose.ui.graphics.RectangleShape)
        }
    }
}

// ---------------- Songs list with menu + multi-select ----------------
@Composable
fun SongMenu(vm: Vm, s: Song, show: Boolean, onDismiss: () -> Unit, onRemove: (() -> Unit)?, favs: Set<String>) {
    DropdownMenu(show, onDismiss) {
        DropdownMenuItem({ Text("تشغيل بعد الحالي") }, { vm.playNext(listOf(s)); onDismiss() }, leadingIcon = { Icon(Icons.Rounded.SkipNext, null) })
        DropdownMenuItem({ Text("إضافة إلى قائمة الانتظار") }, { vm.enqueue(listOf(s)); onDismiss() }, leadingIcon = { Icon(Icons.Rounded.QueueMusic, null) })
        DropdownMenuItem({ Text(if (s.uri in favs) "إزالة من المفضلة" else "إضافة إلى المفضلة") }, { vm.toggleFav(listOf(s.uri)); onDismiss() },
            leadingIcon = { Icon(if (s.uri in favs) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null) })
        DropdownMenuItem({ Text("إضافة إلى قائمة تشغيل") }, { vm.addTo = listOf(s.uri); onDismiss() }, leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null) })
        DropdownMenuItem({ Text("معلومات الأغنية") }, { vm.info = s; onDismiss() }, leadingIcon = { Icon(Icons.Rounded.Info, null) })
        if (onRemove != null) DropdownMenuItem({ Text("إزالة من القائمة") }, { onRemove(); onDismiss() }, leadingIcon = { Icon(Icons.Rounded.Delete, null) })
    }
}

@Composable
fun SongRow(vm: Vm, s: Song, playing: Boolean, selected: Boolean, lead: String?, favs: Set<String>, onClick: () -> Unit, onLong: () -> Unit, onRemove: (() -> Unit)?) {
    val a = LocalAccent.current
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().background(if (selected) a.copy(0.16f) else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLong).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (lead != null) Text(lead, Modifier.width(34.dp), color = dim(), textAlign = TextAlign.Center)
        else ArtImage(s.uri, Modifier.size(50.dp), RoundedCornerShape(12.dp))
        HS(12)
        Column(Modifier.weight(1f)) {
            Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (playing) a else fg(), fontWeight = FontWeight.Medium)
            Text("${s.artist} · ${fmt(s.durationMs)}", maxLines = 1, overflow = TextOverflow.Ellipsis, color = dim(), fontSize = 12.sp)
        }
        if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = a)
        else if (s.uri in favs) Icon(Icons.Rounded.Favorite, null, Modifier.size(16.dp), tint = a)
        Box {
            IconButton({ menu = true }, Modifier.size(36.dp)) { Icon(Icons.Rounded.MoreVert, "المزيد", tint = dim()) }
            SongMenu(vm, s, menu, { menu = false }, onRemove, favs)
        }
    }
}

@Composable
fun BoxScope.SelectionBar(vm: Vm, songs: List<Song>, sel: Set<String>, onSel: (Set<String>) -> Unit) {
    val chosen = songs.filter { it.uri in sel }
    GlassCard(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), RoundedCornerShape(24.dp), frost = true) {
        Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ onSel(emptySet()) }) { Icon(Icons.Rounded.Close, "إلغاء") }
            Text("${sel.size} محدّد", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            IconButton({ onSel(songs.map { it.uri }.toSet()) }) { Icon(Icons.Rounded.Done, "تحديد الكل") }
            IconButton({ vm.addTo = sel.toList(); onSel(emptySet()) }) { Icon(Icons.Rounded.PlaylistAdd, "إلى قائمة") }
            IconButton({ vm.playNext(chosen); onSel(emptySet()) }) { Icon(Icons.Rounded.SkipNext, "التالي") }
            IconButton({ vm.enqueue(chosen); onSel(emptySet()) }) { Icon(Icons.Rounded.QueueMusic, "قائمة الانتظار") }
            IconButton({ vm.toggleFav(sel.toList()); onSel(emptySet()) }) { Icon(Icons.Rounded.Favorite, "مفضلة") }
        }
    }
}

@Composable
fun SongList(
    vm: Vm, songs: List<Song>, modifier: Modifier = Modifier, numbered: Boolean = false,
    onRemove: ((Song) -> Unit)? = null, header: (LazyListScope.() -> Unit)? = null, empty: (@Composable () -> Unit)? = null
) {
    val favs by vm.favs.collectAsState()
    val st by vm.player.state.collectAsState()
    val pad = LocalBottomPad.current
    var sel by remember { mutableStateOf(setOf<String>()) }
    Box(modifier) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = if (sel.isNotEmpty()) 72.dp else 0.dp, bottom = pad + 16.dp)) {
            header?.invoke(this)
            if (songs.isEmpty() && empty != null) item { empty() }
            itemsIndexed(songs, key = { _, s -> s.uri }) { i, s ->
                SongRow(
                    vm, s, s.uri == st.current?.id, s.uri in sel,
                    if (numbered) (if (s.track > 0) s.track.toString() else (i + 1).toString()) else null, favs,
                    onClick = { if (sel.isNotEmpty()) sel = if (s.uri in sel) sel - s.uri else sel + s.uri else vm.play(songs, i) },
                    onLong = { sel = if (s.uri in sel) sel - s.uri else sel + s.uri },
                    onRemove = if (onRemove != null) ({ onRemove(s) }) else null
                )
            }
        }
        if (sel.isNotEmpty()) SelectionBar(vm, songs, sel) { sel = it }
    }
}

// ---------------- Home ----------------
@Composable
fun ScanBanner(vm: Vm, s: Scan) {
    if (s.running) {
        GlassCard(Modifier.padding(horizontal = 20.dp, vertical = 10.dp).fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text("جارٍ فحص المكتبة… ${s.done}/${s.total}", fontSize = 14.sp)
                VS(8)
                if (s.total > 0) LinearProgressIndicator(progress = s.done / s.total.toFloat(), Modifier.fillMaxWidth(), color = LocalAccent.current, trackColor = fg().copy(0.1f))
                else LinearProgressIndicator(Modifier.fillMaxWidth(), color = LocalAccent.current, trackColor = fg().copy(0.1f))
            }
        }
    } else if (s.errors.isNotEmpty()) {
        GlassCard(Modifier.padding(horizontal = 20.dp, vertical = 10.dp).fillMaxWidth()) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.Warning, null, tint = LocalAccent.current)
                HS(10)
                Column(Modifier.weight(1f)) {
                    s.errors.forEach { Text(it, fontSize = 13.sp) }
                    Row {
                        TextButton({ vm.scan() }) { Text("إعادة المحاولة") }
                        TextButton({ vm.scanner.dismiss() }) { Text("إخفاء") }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyLibrary(vm: Vm) {
    val add = LocalAddFolder.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        EmptyState(Icons.Rounded.LibraryMusic, "لا توجد موسيقى بعد", "لم نجد ملفات صوتية على جهازك. أعد الفحص أو اختر مجلدًا يدويًا.", action = "إعادة الفحص", onAction = { vm.scan() })
        GlassButton("اختيار مجلد", add, icon = Icons.Rounded.FolderOpen)
    }
}

@Composable
fun StatItem(v: String, l: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(v, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = LocalAccent.current)
        Text(l, color = dim(), fontSize = 12.sp)
    }
}

fun LazyListScope.section(title: String, onMore: (() -> Unit)? = null, content: @Composable () -> Unit) {
    item { Column { SectionTitle(title, onMore); content() } }
}

@Composable
fun HomeScreen(vm: Vm, nav: NavController) {
    val songs by vm.songs.collectAsState()
    val lib by vm.lib.collectAsState()
    val favs by vm.favs.collectAsState()
    val stats by vm.stats.collectAsState()
    val pls by vm.playlists.collectAsState()
    val map by vm.byUri.collectAsState()
    val scan by vm.scanner.state.collectAsState()
    val pad = LocalBottomPad.current
    var seed by remember { mutableIntStateOf(0) }
    val recent = remember(stats, map) { stats.values.sortedByDescending { it.last }.mapNotNull { map[it.uri] }.take(15) }
    val added = remember(songs) { songs.sortedByDescending { it.added }.take(15) }
    val fav = remember(favs, map) { favs.mapNotNull { map[it] }.take(20) }
    val mix = remember(songs.size, seed) { quickMix(songs, favs, stats, seed) }
    val hours = remember(songs) { songs.sumOf { it.durationMs } }
    val plays = remember(stats, map) { stats.values.sumOf { it.plays } }
    val listened = remember(stats, map) { stats.values.sumOf { (map[it.uri]?.durationMs ?: 0L) * it.plays } }
    fun more(tab: Int) { vm.libTab = tab; goTab(nav, "library") }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = pad + 16.dp)) {
        item {
            Header(greeting(), "استمتع بموسيقاك المحلية") {
                GlassIconButton(Icons.Rounded.Settings, "الإعدادات") { nav.navigate("settings") }
            }
        }
        item { GlassSearchBar("", {}, Modifier.padding(horizontal = 20.dp), onClick = { goTab(nav, "search") }) }
        item { ScanBanner(vm, scan) }
        if (songs.isEmpty()) {
            item { EmptyLibrary(vm) }
        } else {
            item {
                GlassCard(Modifier.padding(horizontal = 20.dp, vertical = 16.dp).fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            StatItem("${songs.size}", "أغنية"); StatItem("${lib.albums.size}", "ألبوم")
                            StatItem("${lib.artists.size}", "فنان"); StatItem(fmtLong(hours), "المدة")
                        }
                        VS(10)
                        Text("التشغيلات: $plays · وقت الاستماع: ${fmtLong(listened)}", color = dim(), fontSize = 12.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                }
            }
            item {
                GlassCard(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), RoundedCornerShape(28.dp)) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        PlaylistArt(mix, Modifier.size(88.dp), RoundedCornerShape(18.dp))
                        HS(14)
                        Column(Modifier.weight(1f)) {
                            Text("خلطة سريعة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("${mix.size} أغنية من مكتبتك", color = dim(), fontSize = 13.sp)
                            VS(8)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                GlassButton("تشغيل", { vm.play(mix, 0) }, icon = Icons.Rounded.PlayArrow, primary = true)
                                HS(8)
                                GlassIconButton(Icons.Rounded.Refresh, "خلطة جديدة") { seed++ }
                            }
                        }
                    }
                }
            }
            if (recent.isNotEmpty()) section("شُغّلت مؤخرًا", { more(8) }) {
                Carousel(recent) { s, i -> CardItem(s.uri, s.title, s.artist) { vm.play(recent, i) } }
            }
            if (added.isNotEmpty()) section("أضيفت حديثًا", { more(6) }) {
                Carousel(added) { s, i -> CardItem(s.uri, s.title, s.artist) { vm.play(added, i) } }
            }
            if (fav.isNotEmpty()) section("المفضلة", { more(5) }) {
                Carousel(fav) { s, i -> CardItem(s.uri, s.title, s.artist) { vm.play(fav, i) } }
            }
            if (lib.albums.isNotEmpty()) section("الألبومات", { more(1) }) {
                Carousel(lib.albums.take(15)) { a, _ -> CardItem(a.art, a.title, a.artist) { nav.navigate("album/${a.id}") } }
            }
            if (lib.artists.isNotEmpty()) section("الفنانون", { more(2) }) {
                Carousel(lib.artists.take(15)) { a, _ -> CardItem(a.songs.first().uri, a.name, "${a.songs.size} أغنية", round = true) { nav.navigate("artist/${a.id}") } }
            }
            if (pls.isNotEmpty()) section("قوائم التشغيل", { goTab(nav, "playlists") }) {
                Carousel(pls) { p, _ -> CardItem(p.songs.firstOrNull()?.uri, p.pl.name, "${p.songs.size} أغنية") { nav.navigate("playlist/${p.pl.id}") } }
            }
        }
    }
}

// ---------------- Library ----------------
@Composable
fun AlbumsView(nav: NavController, albums: List<Album>, grid: Boolean) {
    val pad = LocalBottomPad.current
    if (albums.isEmpty()) { EmptyState(Icons.Rounded.Album, "لا ألبومات", "ستظهر الألبومات هنا بعد فحص المكتبة."); return }
    if (grid) LazyVerticalGrid(
        GridCells.Adaptive(150.dp), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = pad + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        items(albums, key = { it.key }) { a ->
            Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable { nav.navigate("album/${a.id}") }) {
                ArtImage(a.art, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(20.dp))
                VS(8)
                Text(a.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                Text(a.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = dim(), fontSize = 12.sp)
            }
        }
    } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = pad + 16.dp)) {
        items(albums, key = { it.key }) { a -> ListRow(a.art, a.title, "${a.artist} · ${a.songs.size} أغنية · ${fmtLong(a.dur)}", onClick = { nav.navigate("album/${a.id}") }) }
    }
}

@Composable
fun ArtistsView(nav: NavController, artists: List<Artist>, grid: Boolean) {
    val pad = LocalBottomPad.current
    if (artists.isEmpty()) { EmptyState(Icons.Rounded.Person, "لا فنانون", "سيظهر الفنانون هنا بعد فحص المكتبة."); return }
    if (grid) LazyVerticalGrid(
        GridCells.Adaptive(130.dp), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = pad + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        items(artists, key = { it.name }) { a ->
            Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable { nav.navigate("artist/${a.id}") }, horizontalAlignment = Alignment.CenterHorizontally) {
                ArtImage(a.songs.first().uri, Modifier.fillMaxWidth().aspectRatio(1f), CircleShape)
                VS(8)
                Text(a.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                Text("${a.songs.size} أغنية", color = dim(), fontSize = 12.sp)
            }
        }
    } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = pad + 16.dp)) {
        items(artists, key = { it.name }) { a -> ListRow(a.songs.first().uri, a.name, "${a.albums.size} ألبوم · ${a.songs.size} أغنية", round = true, onClick = { nav.navigate("artist/${a.id}") }) }
    }
}

@Composable
fun LibraryScreen(vm: Vm, nav: NavController) {
    val tabs = listOf("الأغاني", "الألبومات", "الفنانون", "الأنواع", "المجلدات", "المفضلة", "أضيفت حديثًا", "الأكثر تشغيلًا", "شُغّلت مؤخرًا")
    val cfg by vm.cfg.collectAsState()
    val songs by vm.songs.collectAsState()
    val lib by vm.lib.collectAsState()
    val favs by vm.favs.collectAsState()
    val stats by vm.stats.collectAsState()
    val map by vm.byUri.collectAsState()
    val pad = LocalBottomPad.current
    val tab = vm.libTab
    var sortMenu by remember { mutableStateOf(false) }
    val sorted = remember(songs, cfg.sort, cfg.asc) {
        val c: Comparator<Song> = when (cfg.sort) {
            0 -> compareBy<Song> { it.title.lowercase() }
            1 -> compareBy<Song> { it.artist.lowercase() }
            2 -> compareBy<Song> { it.album.lowercase() }
            3 -> compareBy<Song> { it.added }
            else -> compareBy<Song> { it.durationMs }
        }
        songs.sortedWith(if (cfg.asc) c else c.reversed())
    }
    Column(Modifier.fillMaxSize()) {
        Header("المكتبة", "${songs.size} أغنية") {
            if (tab in 1..3) GlassIconButton(if (cfg.grid) Icons.Rounded.Menu else Icons.Rounded.Apps, "نمط العرض") { vm.set(K.grid, !cfg.grid) }
            if (tab == 0) Box {
                GlassIconButton(Icons.Rounded.Tune, "ترتيب") { sortMenu = true }
                DropdownMenu(sortMenu, { sortMenu = false }) {
                    listOf("العنوان", "الفنان", "الألبوم", "تاريخ الإضافة", "المدة").forEachIndexed { i, n ->
                        DropdownMenuItem({ Text(n, color = if (cfg.sort == i) LocalAccent.current else fg()) }, { vm.set(K.sort, i); sortMenu = false })
                    }
                    DropdownMenuItem({ Text(if (cfg.asc) "تصاعدي ↑" else "تنازلي ↓") }, { vm.set(K.asc, !cfg.asc); sortMenu = false })
                }
            }
            HS(8)
            GlassIconButton(Icons.Rounded.Settings, "الإعدادات") { nav.navigate("settings") }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(tabs) { i, t -> Chip(t, i == tab) { vm.libTab = i } }
        }
        VS(8)
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> SongList(vm, sorted, Modifier.fillMaxSize(), empty = { EmptyLibrary(vm) })
                1 -> AlbumsView(nav, lib.albums, cfg.grid)
                2 -> ArtistsView(nav, lib.artists, cfg.grid)
                3 -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = pad + 16.dp)) {
                    items(lib.genres, key = { it.name }) { g -> ListRow(g.songs.first().uri, g.name, "${g.songs.size} أغنية", onClick = { nav.navigate("genre/${g.id}") }) }
                }
                4 -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = pad + 16.dp)) {
                    items(lib.folders, key = { it.path }) { f ->
                        Row(Modifier.fillMaxWidth().clickable { nav.navigate("folder/${f.id}") }.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            GlassCard(Modifier.size(56.dp), RoundedCornerShape(14.dp)) { Icon(Icons.Rounded.Folder, null, Modifier.align(Alignment.Center), tint = LocalAccent.current) }
                            HS(14)
                            Column(Modifier.weight(1f)) {
                                Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                Text("${f.songs.size} أغنية · ${f.path}", maxLines = 1, overflow = TextOverflow.Ellipsis, color = dim(), fontSize = 12.sp)
                            }
                        }
                    }
                }
                5 -> {
                    val l = remember(favs, map) { favs.mapNotNull { map[it] }.sortedBy { it.title.lowercase() } }
                    SongList(vm, l, Modifier.fillMaxSize(), empty = { EmptyState(Icons.Rounded.FavoriteBorder, "لا مفضلة بعد", "اضغط على القلب بجانب أي أغنية لتظهر هنا.") })
                }
                6 -> {
                    val l = remember(songs) { songs.sortedByDescending { it.added }.take(100) }
                    SongList(vm, l, Modifier.fillMaxSize())
                }
                7 -> {
                    val l = remember(stats, map) { stats.values.sortedByDescending { it.plays }.mapNotNull { map[it.uri] }.take(100) }
                    SongList(vm, l, Modifier.fillMaxSize(), empty = { EmptyState(Icons.Rounded.Star, "لا بيانات بعد", "ستظهر أكثر أغانيك تشغيلًا هنا.") })
                }
                else -> {
                    val l = remember(stats, map) { stats.values.sortedByDescending { it.last }.mapNotNull { map[it.uri] }.take(100) }
                    SongList(vm, l, Modifier.fillMaxSize(), empty = { EmptyState(Icons.Rounded.History, "لا سجل بعد", "ابدأ بتشغيل أغنية وستظهر هنا.") })
                }
            }
        }
    }
}

// ---------------- Album / Artist / Genre / Folder details ----------------
@Composable
fun DetailScreen(vm: Vm, nav: NavController, kind: String, id: Int) {
    val lib by vm.lib.collectAsState()
    val favs by vm.favs.collectAsState()
    val album = if (kind == "album") lib.albums.firstOrNull { it.id == id } else null
    val artist = if (kind == "artist") lib.artists.firstOrNull { it.id == id } else null
    val genre = if (kind == "genre") lib.genres.firstOrNull { it.id == id } else null
    val folder = if (kind == "folder") lib.folders.firstOrNull { it.id == id } else null
    val songs = album?.songs ?: artist?.songs ?: genre?.songs ?: folder?.songs
    if (songs == null || songs.isEmpty()) {
        Column { BackTop(nav); EmptyState(Icons.Rounded.Info, "غير موجود", "لم يعد هذا العنصر في المكتبة.") }
        return
    }
    val title = album?.title ?: artist?.name ?: genre?.name ?: folder?.name ?: ""
    val total = songs.sumOf { it.durationMs }
    val subtitle = (if (album != null) "${album.artist}${if (album.year > 0) " · ${album.year}" else ""} · " else if (folder != null) "${folder.path} · " else "") +
        "${songs.size} أغنية · ${fmtLong(total)}"
    val uris = songs.map { it.uri }
    val allFav = uris.all { it in favs }
    SongList(vm, songs, Modifier.fillMaxSize(), numbered = kind == "album", header = {
        item {
            Column(Modifier.fillMaxWidth()) {
                BackTop(nav)
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    ArtImage(songs.first().uri, Modifier.size(220.dp), if (kind == "artist") CircleShape else RoundedCornerShape(28.dp))
                    VS(14)
                    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(subtitle, color = dim(), fontSize = 13.sp, textAlign = TextAlign.Center)
                    VS(14)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton("تشغيل", { vm.play(songs, 0) }, Modifier.weight(1f), Icons.Rounded.PlayArrow, primary = true)
                        GlassButton("عشوائي", { vm.play(songs, 0, true) }, Modifier.weight(1f), Icons.Rounded.Shuffle)
                    }
                    VS(12)
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        GlassIconButton(Icons.Rounded.QueueMusic, "إضافة إلى قائمة الانتظار") { vm.enqueue(songs) }
                        GlassIconButton(if (allFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "مفضلة", tint = if (allFav) LocalAccent.current else fg()) { vm.toggleFav(uris) }
                        GlassIconButton(Icons.Rounded.PlaylistAdd, "إلى قائمة تشغيل") { vm.addTo = uris }
                    }
                    VS(12)
                }
            }
        }
        if (artist != null && artist.albums.isNotEmpty()) item {
            Column {
                SectionTitle("الألبومات")
                Carousel(artist.albums) { a, _ -> CardItem(a.art, a.title, if (a.year > 0) a.year.toString() else "${a.songs.size} أغنية") { nav.navigate("album/${a.id}") } }
                SectionTitle("الأغاني")
            }
        }
    })
}

// ---------------- Playlists ----------------
@Composable
fun PlaylistsScreen(vm: Vm, nav: NavController) {
    val pls by vm.playlists.collectAsState()
    val favs by vm.favs.collectAsState()
    val stats by vm.stats.collectAsState()
    val pad = LocalBottomPad.current
    fun smart(tab: Int) { vm.libTab = tab; goTab(nav, "library") }
    Column(Modifier.fillMaxSize()) {
        Header("القوائم", "${pls.size} قائمة") { GlassIconButton(Icons.Rounded.Add, "قائمة جديدة") { vm.plDlg = PlDlg() } }
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp), Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = pad + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(Triple(Icons.Rounded.Favorite, "المفضلة", favs.size) to 5, Triple(Icons.Rounded.History, "مؤخرًا", stats.size) to 8, Triple(Icons.Rounded.Star, "الأكثر", stats.size) to 7).forEach { (t, tab) ->
                        GlassCard(Modifier.weight(1f), RoundedCornerShape(20.dp), onClick = { smart(tab) }) {
                            Column(Modifier.padding(14.dp)) {
                                Icon(t.first, null, tint = LocalAccent.current)
                                VS(18)
                                Text(t.second, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text("${t.third} أغنية", color = dim(), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            if (pls.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(Icons.Rounded.QueueMusic, "لا قوائم بعد", "أنشئ قائمتك الأولى وأضف إليها أغانيك المفضلة.", action = "إنشاء قائمة", onAction = { vm.plDlg = PlDlg() })
            }
            items(pls, key = { it.pl.id }) { p ->
                Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable { nav.navigate("playlist/${p.pl.id}") }) {
                    PlaylistArt(p.songs, Modifier.fillMaxWidth().aspectRatio(1f))
                    VS(8)
                    Text(p.pl.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                    Text("${p.songs.size} أغنية", color = dim(), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun PlaylistScreen(vm: Vm, nav: NavController, id: Long) {
    val pls by vm.playlists.collectAsState()
    val p = pls.firstOrNull { it.pl.id == id }
    var edit by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val pad = LocalBottomPad.current
    if (p == null) { Column { BackTop(nav); EmptyState(Icons.Rounded.Info, "غير موجودة", "تم حذف هذه القائمة.") }; return }
    val songs = p.songs
    val head: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            BackTop(nav)
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                PlaylistArt(songs, Modifier.size(200.dp), RoundedCornerShape(28.dp))
                VS(14)
                Text(p.pl.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("${songs.size} أغنية · ${fmtLong(songs.sumOf { it.durationMs })}", color = dim(), fontSize = 13.sp)
                VS(14)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton("تشغيل", { vm.play(songs, 0) }, Modifier.weight(1f), Icons.Rounded.PlayArrow, primary = true)
                    GlassButton("عشوائي", { vm.play(songs, 0, true) }, Modifier.weight(1f), Icons.Rounded.Shuffle)
                }
                VS(12)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassIconButton(Icons.Rounded.Add, "إضافة أغانٍ") { picker = true }
                    GlassIconButton(if (edit) Icons.Rounded.Done else Icons.Rounded.DragHandle, "ترتيب") { edit = !edit }
                    GlassIconButton(Icons.Rounded.Edit, "إعادة تسمية") { vm.plDlg = PlDlg(p.pl.id, p.pl.name) }
                    GlassIconButton(Icons.Rounded.QueueMusic, "قائمة الانتظار") { vm.enqueue(songs) }
                    GlassIconButton(Icons.Rounded.Delete, "حذف") { confirm = true }
                }
                VS(12)
            }
        }
    }
    if (edit && songs.isNotEmpty()) Column(Modifier.fillMaxSize()) {
        head()
        ReorderList(songs, 64.dp, Modifier.weight(1f), contentPadding = PaddingValues(bottom = pad + 16.dp), onCommit = { f, t -> vm.reorderPlaylist(id, f, t) }) { s, _, handle, dragging ->
            Row(Modifier.fillMaxSize().background(if (dragging) LocalAccent.current.copy(0.14f) else Color.Transparent).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                ArtImage(s.uri, Modifier.size(44.dp), RoundedCornerShape(10.dp))
                HS(12)
                Column(Modifier.weight(1f)) {
                    Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                    Text(s.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = dim(), fontSize = 12.sp)
                }
                IconButton({ vm.removeFromPlaylist(id, listOf(s.uri)) }) { Icon(Icons.Rounded.Close, "إزالة", tint = dim()) }
                Icon(Icons.Rounded.DragHandle, "اسحب للترتيب", handle.size(40.dp).padding(8.dp), tint = dim())
            }
        }
    } else SongList(
        vm, songs, Modifier.fillMaxSize(), onRemove = { vm.removeFromPlaylist(id, listOf(it.uri)) },
        header = { item { head() } },
        empty = { EmptyState(Icons.Rounded.QueueMusic, "القائمة فارغة", "أضف أغاني بزر + أو من قائمة أي أغنية.", action = "إضافة أغانٍ", onAction = { picker = true }) }
    )
    if (picker) SongPickerSheet(vm, songs.map { it.uri }.toSet(), { picker = false }) { l -> vm.addToPlaylist(id, l); picker = false }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("حذف القائمة؟") },
        text = { Text("سيتم حذف «${p.pl.name}» فقط. ملفات الصوت لن تُحذف.") },
        confirmButton = { TextButton({ vm.deletePlaylist(id); confirm = false; nav.popBackStack() }) { Text("حذف") } },
        dismissButton = { TextButton({ confirm = false }) { Text("إلغاء") } }
    )
}

// ---------------- Search ----------------
fun has(text: String, q: String): Boolean = text.indexOf(q, 0, true) >= 0

@Composable
fun SearchScreen(vm: Vm, nav: NavController) {
    val songs by vm.songs.collectAsState()
    val lib by vm.lib.collectAsState()
    val pls by vm.playlists.collectAsState()
    var q by rememberSaveable { mutableStateOf("") }
    val qq: String = q.trim()
    val rs: List<Song> = remember(qq, songs) {
        if (qq.isEmpty()) listOf<Song>() else songs.filter { has(it.title, qq) || has(it.artist, qq) || has(it.album, qq) }.take(100)
    }
    val ra: List<Album> = remember(qq, lib) { if (qq.isEmpty()) listOf<Album>() else lib.albums.filter { has(it.title, qq) || has(it.artist, qq) }.take(20) }
    val rr: List<Artist> = remember(qq, lib) { if (qq.isEmpty()) listOf<Artist>() else lib.artists.filter { has(it.name, qq) }.take(20) }
    val rp: List<PlInfo> = remember(qq, pls) { if (qq.isEmpty()) listOf<PlInfo>() else pls.filter { has(it.pl.name, qq) } }
    Column(Modifier.fillMaxSize()) {
        Header("بحث")
        GlassSearchBar(q, { q = it }, Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        VS(8)
        SongList(vm, rs, Modifier.weight(1f), header = {
            if (ra.isNotEmpty()) item { Column { SectionTitle("الألبومات"); Carousel(ra) { a, _ -> CardItem(a.art, a.title, a.artist) { nav.navigate("album/${a.id}") } } } }
            if (rr.isNotEmpty()) item { Column { SectionTitle("الفنانون"); Carousel(rr) { a, _ -> CardItem(a.songs.first().uri, a.name, "${a.songs.size} أغنية", true) { nav.navigate("artist/${a.id}") } } } }
            if (rp.isNotEmpty()) item { Column { SectionTitle("القوائم"); Carousel(rp) { p, _ -> CardItem(p.songs.firstOrNull()?.uri, p.pl.name, "${p.songs.size} أغنية") { nav.navigate("playlist/${p.pl.id}") } } } }
            if (rs.isNotEmpty()) item { SectionTitle("الأغاني") }
        }, empty = {
            if (qq.isEmpty()) EmptyState(Icons.Rounded.Search, "ابحث في موسيقاك", "اكتب اسم أغنية أو فنان أو ألبوم.")
            else if (ra.isEmpty() && rr.isEmpty() && rp.isEmpty()) EmptyState(Icons.Rounded.Search, "لا نتائج", "جرّب كلمات أخرى.")
        })
    }
}
