@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.luma.player

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import kotlinx.coroutines.launch

@Composable
fun Aurora(content: @Composable BoxScope.() -> Unit) {
    val a = LocalAccent.current
    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(a.copy(0.28f), MaterialTheme.colorScheme.background), radius = 1100f)), content = content)
}

@Composable
fun SplashScreen() {
    var go by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { go = true }
    val sc by animateFloatAsState(if (go) 1f else 0.7f, tween(800), label = "s")
    val al by animateFloatAsState(if (go) 1f else 0f, tween(800), label = "a")
    Aurora {
        Column(Modifier.align(Alignment.Center).scale(sc).alpha(al), horizontalAlignment = Alignment.CenterHorizontally) {
            GlassCard(Modifier.size(104.dp), CircleShape) { Icon(Icons.Rounded.GraphicEq, null, Modifier.align(Alignment.Center).size(52.dp), tint = LocalAccent.current) }
            VS(18)
            Text("LUMA", fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = 8.sp)
            Text("مشغّل موسيقى دون إنترنت", color = dim())
        }
    }
}

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val a = LocalAccent.current
    val pages = listOf(
        Triple(Icons.Rounded.LibraryMusic, "موسيقاك في مكان واحد", "LUMA ينظّم الألبومات والفنانين والقوائم من الملفات الموجودة على هاتفك."),
        Triple(Icons.Rounded.GraphicEq, "جودة صوت أصلية", "تُشغَّل ملفاتك كما هي دون تحويل، مع دعم FLAC وWAV وMP3 وAAC وOGG وOPUS وغيرها."),
        Triple(Icons.Rounded.Lock, "خصوصية كاملة", "بلا حسابات ولا إعلانات ولا اشتراكات ولا إنترنت. بياناتك تبقى على جهازك.")
    )
    val st = rememberPagerState { pages.size }
    val sc = rememberCoroutineScope()
    Aurora {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp)) {
            HorizontalPager(st, Modifier.weight(1f)) { i ->
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    GlassCard(Modifier.size(150.dp), CircleShape) { Icon(pages[i].first, null, Modifier.align(Alignment.Center).size(68.dp), tint = a) }
                    VS(32)
                    Text(pages[i].second, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    VS(10)
                    Text(pages[i].third, color = dim(), textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.Center) {
                pages.indices.forEach { i ->
                    Box(Modifier.padding(4.dp).size(if (i == st.currentPage) 22.dp else 8.dp, 8.dp).clip(CircleShape).background(if (i == st.currentPage) a else fg().copy(0.25f)))
                }
            }
            val last = st.currentPage == pages.lastIndex
            GlassButton(if (last) "ابدأ" else "التالي", { if (last) onDone() else sc.launch { st.animateScrollToPage(st.currentPage + 1) } }, Modifier.fillMaxWidth(), primary = true)
        }
    }
}

@Composable
fun PermissionScreen(denied: Boolean, onGrant: () -> Unit, onPickFolder: () -> Unit) {
    val ctx = LocalContext.current
    Aurora {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            GlassCard(Modifier.size(120.dp), CircleShape) { Icon(Icons.Rounded.FolderOpen, null, Modifier.align(Alignment.Center).size(56.dp), tint = LocalAccent.current) }
            VS(26)
            Text("نحتاج إذن الوصول إلى ملفاتك الصوتية", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            VS(10)
            Text("لا نقرأ أي ملف قبل موافقتك، ولا يغادر أي شيء جهازك. يمكنك أيضًا اختيار مجلد موسيقى يدويًا دون منح إذن الوسائط.", color = dim(), textAlign = TextAlign.Center)
            if (denied) {
                VS(14)
                GlassCard(Modifier.fillMaxWidth()) {
                    Text("تم رفض الإذن. امنحه من إعدادات التطبيق أو اختر مجلدًا يدويًا.", Modifier.padding(14.dp), fontSize = 13.sp, textAlign = TextAlign.Center)
                }
            }
            VS(26)
            GlassButton("منح الإذن", onGrant, Modifier.fillMaxWidth(), Icons.Rounded.Lock, primary = true)
            VS(10)
            GlassButton("اختيار مجلد يدويًا", onPickFolder, Modifier.fillMaxWidth(), Icons.Rounded.FolderOpen)
            if (denied) {
                VS(10)
                GlassButton("فتح إعدادات التطبيق", {
                    ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)))
                }, Modifier.fillMaxWidth(), Icons.Rounded.Settings)
            }
        }
    }
}

@Composable
fun ScanScreen(s: Scan) {
    val a = LocalAccent.current
    Aurora {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(contentAlignment = Alignment.Center) {
                if (s.total > 0) CircularProgressIndicator(progress = s.done / s.total.toFloat(), Modifier.size(120.dp), color = a, trackColor = fg().copy(0.1f), strokeWidth = 5.dp)
                else CircularProgressIndicator(Modifier.size(120.dp), color = a, trackColor = fg().copy(0.1f), strokeWidth = 5.dp)
                Icon(Icons.Rounded.MusicNote, null, Modifier.size(44.dp), tint = a)
            }
            VS(26)
            Text("جارٍ فحص مكتبتك", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            VS(6)
            Text(if (s.total > 0) "${s.done} من ${s.total} ملف" else if (s.found > 0) "عُثر على ${s.found} ملف" else "جارٍ البحث عن الملفات…", color = dim())
            VS(6)
            Text(s.current, color = dim(), fontSize = 12.sp, maxLines = 1, textAlign = TextAlign.Center)
        }
    }
}

// ---------------- Settings ----------------
@Composable
fun SGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(title, color = LocalAccent.current, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp, start = 6.dp))
        GlassCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content) }
    }
}

@Composable
fun SwitchRow(title: String, sub: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title); if (sub != null) Text(sub, color = dim(), fontSize = 12.sp) }
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = LocalAccent.current, checkedThumbColor = Color.White))
    }
}

@Composable
fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0, shown: String, onDone: (Float) -> Unit) {
    var v by remember(value) { mutableFloatStateOf(value) }
    val a = LocalAccent.current
    Column {
        Row { Text(label, Modifier.weight(1f)); Text(shown.ifEmpty { String.format(java.util.Locale.ENGLISH, "%.2f", v) }, color = dim()) }
        Ltr {
            Slider(v, { v = it }, valueRange = range, steps = steps, onValueChangeFinished = { onDone(v) },
                colors = SliderDefaults.colors(thumbColor = a, activeTrackColor = a, inactiveTrackColor = fg().copy(0.15f)))
        }
    }
}

@Composable
fun SettingsScreen(vm: Vm, nav: NavController) {
    val ctx = LocalContext.current
    val cfg by vm.cfg.collectAsState()
    val songs by vm.songs.collectAsState()
    val scan by vm.scanner.state.collectAsState()
    val add = LocalAddFolder.current
    var confirm by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    val artSize = remember(tick, songs.size) { Art.cacheSize(ctx) }
    val dbSize = remember(songs.size) { ctx.getDatabasePath("luma.db").length() }
    val ver = remember { try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (e: Exception) { "1.0" } }
    val a = LocalAccent.current

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBottomPad.current + 24.dp)) {
        item { BackTop(nav, "الإعدادات") }
        item {
            SGroup("المظهر") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("النظام", "داكن", "فاتح").forEachIndexed { i, n -> Chip(n, cfg.theme == i) { vm.set(K.theme, i) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("اللون", Modifier.weight(1f))
                    Accents.forEachIndexed { i, c ->
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(c).then(if (cfg.accent == i) Modifier.border(2.dp, fg(), CircleShape) else Modifier)
                                .clickable { vm.set(K.accent, i) }
                        )
                    }
                }
                SwitchRow("ألوان الغلاف الديناميكية", "خلفية المشغّل تتبع ألوان الغلاف", cfg.dyn) { vm.set(K.dyn, it) }
                SliderRow("شدّة الزجاج", cfg.glass, 0.1f..1f, shown = "${(cfg.glass * 100).toInt()}%") { vm.set(K.glass, it) }
                SwitchRow("حركات الانتقال", null, cfg.anim) { vm.set(K.anim, it) }
            }
        }
        item {
            SGroup("التشغيل") {
                SwitchRow("التشغيل العشوائي", "يُحفظ بين الجلسات", cfg.shuffle) { vm.set(K.shuffle, it); if (it) vm.player.shuffleUpcoming() }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("التكرار", Modifier.weight(1f))
                    listOf("إيقاف", "الكل", "واحدة").forEachIndexed { i, n ->
                        val mode = when (i) { 1 -> 2; 2 -> 1; else -> 0 }
                        Chip(n, cfg.repeat == mode) { vm.set(K.repeat, mode); vm.player.setRepeat(mode) }
                    }
                }
                SliderRow("تلاشي بين المقاطع (ثوانٍ)", cfg.crossfade.toFloat(), 0f..12f, 11, if (cfg.crossfade == 0) "متوقف" else "${cfg.crossfade} ث") { vm.set(K.crossfade, it.toInt()) }
                Text("التلاشي يخفض الصوت قرب نهاية المقطع ويرفعه عند بداية التالي، وليس تداخلًا حقيقيًا. التشغيل المتصل (Gapless) مفعّل دائمًا حين يدعمه الملف.", color = dim(), fontSize = 12.sp)
                SwitchRow("خفض الصوت قبل إيقاف المؤقّت", null, cfg.fadeSleep) { vm.set(K.fadeSleep, it) }
                SwitchRow("إيقاف مؤقت عند فصل السماعة", null, cfg.noisy) { vm.set(K.noisy, it) }
                SwitchRow("التعامل مع تركيز الصوت", "إيقاف مؤقت عند المكالمات والتطبيقات الأخرى", cfg.focus) { vm.set(K.focus, it) }
                GlassButton("المعادِل وتعزيز الجهير", { nav.navigate("eq") }, Modifier.fillMaxWidth(), Icons.Rounded.Equalizer)
            }
        }
        item {
            SGroup("المكتبة") {
                GlassButton(if (scan.running) "جارٍ الفحص… ${scan.done}/${scan.total}" else "إعادة فحص المكتبة", { if (!scan.running) vm.scan() }, Modifier.fillMaxWidth(), Icons.Rounded.Refresh, primary = true)
                Text("المجلدات المضافة يدويًا", fontWeight = FontWeight.SemiBold)
                if (cfg.folders.isEmpty()) Text("لا توجد مجلدات مضافة. يُفحص مخزن الوسائط تلقائيًا عند منح الإذن.", color = dim(), fontSize = 12.sp)
                cfg.folders.forEach { f ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Folder, null, tint = a)
                        HS(10)
                        Text(Uri.decode(f).substringAfterLast(':').ifEmpty { f }, Modifier.weight(1f), maxLines = 1)
                        IconButton({ vm.removeFolder(f) }) { Icon(Icons.Rounded.Close, "إزالة") }
                    }
                }
                GlassButton("إضافة مجلد", add, Modifier.fillMaxWidth(), Icons.Rounded.FolderOpen)
                Text("ترتيب الأغاني", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    listOf("العنوان", "الفنان", "الألبوم", "الإضافة", "المدة").forEachIndexed { i, n -> Chip(n, cfg.sort == i) { vm.set(K.sort, i) } }
                }
                SwitchRow("ترتيب تصاعدي", null, cfg.asc) { vm.set(K.asc, it) }
                SwitchRow("عرض الشبكة للألبومات والفنانين", null, cfg.grid) { vm.set(K.grid, it) }
            }
        }
        item {
            SGroup("التخزين") {
                Text("الأغاني: ${songs.size} · الحجم الكلي: ${fmtSize(songs.sumOf { it.size })}", fontSize = 13.sp)
                Text("قاعدة البيانات: ${fmtSize(dbSize)} · ذاكرة الأغلفة: ${fmtSize(artSize)}", fontSize = 13.sp, color = dim())
                GlassButton("مسح ذاكرة الأغلفة", { vm.clearArt(); tick++ }, Modifier.fillMaxWidth(), Icons.Rounded.Delete)
                GlassButton("إعادة ضبط المكتبة", { confirm = true }, Modifier.fillMaxWidth(), Icons.Rounded.Warning)
            }
        }
        item {
            SGroup("الخصوصية والإصدار") {
                Text("LUMA يعمل دون إنترنت بالكامل: لا حسابات، لا إعلانات، لا تتبّع، ولا يطلب صلاحية الإنترنت. المكتبة والقوائم والمفضلة والإحصاءات تُخزَّن على جهازك فقط.", fontSize = 13.sp, color = dim())
                Text("الإصدار $ver", fontSize = 13.sp)
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("إعادة ضبط المكتبة؟") },
        text = { Text("سيُمسح فهرس المكتبة والقوائم والمفضلة والسجل والمجلدات المضافة. ملفاتك الصوتية لن تُحذف.") },
        confirmButton = { TextButton({ vm.resetAll(); confirm = false }) { Text("إعادة ضبط") } },
        dismissButton = { TextButton({ confirm = false }) { Text("إلغاء") } }
    )
}
