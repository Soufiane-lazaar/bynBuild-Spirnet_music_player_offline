@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.luma.player

import android.app.Activity
import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

val Accents = listOf(Color(0xFF8AB4F8), Color(0xFFB39DFF), Color(0xFFFF8FA3), Color(0xFF7EE0C3), Color(0xFFFFC27A))
val AccentNames = listOf("أزرق جليدي", "بنفسجي", "وردي", "نعناعي", "كهرماني")
val Ink = Color(0xFF050507)
val LocalAccent = compositionLocalOf { Accents[0] }
val LocalDark = compositionLocalOf { true }
val LocalGlassK = compositionLocalOf { 0.6f }
val LocalBottomPad = compositionLocalOf { 0.dp }

fun darkScheme(a: Color) = darkColorScheme(
    primary = a, onPrimary = Color(0xFF0A0A0F), secondary = a, background = Ink, onBackground = Color(0xFFF2F2F7),
    surface = Color(0xFF111116), onSurface = Color(0xFFF2F2F7), surfaceVariant = Color(0xFF1C1C22),
    onSurfaceVariant = Color(0xFFA9A9B5), outline = Color(0x33FFFFFF)
)

@Composable fun dim() = MaterialTheme.colorScheme.onSurfaceVariant
@Composable fun fg() = MaterialTheme.colorScheme.onBackground
@Composable fun HS(w: Int) = Spacer(Modifier.width(w.dp))
@Composable fun VS(h: Int) = Spacer(Modifier.height(h.dp))
@Composable fun Ltr(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)

@Composable
fun LumaTheme(cfg: Cfg, content: @Composable () -> Unit) {
    val dark = when (cfg.theme) { 1 -> true; 2 -> false; else -> isSystemInDarkTheme() }
    val accent = Accents[cfg.accent.coerceIn(0, Accents.lastIndex)]
    val acc = if (dark) accent else lerp(accent, Color.Black, 0.35f)
    val scheme = if (dark) darkScheme(acc) else lightColorScheme(
        primary = acc, onPrimary = Color.White, secondary = acc, background = Color(0xFFF4F4F8), onBackground = Color(0xFF111116),
        surface = Color.White, onSurface = Color(0xFF111116), surfaceVariant = Color(0xFFE8E8EE), onSurfaceVariant = Color(0xFF666672)
    )
    val view = LocalView.current
    SideEffect {
        val w = (view.context as? Activity)?.window
        if (w != null) WindowCompat.getInsetsController(w, view).apply {
            isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark
        }
    }
    CompositionLocalProvider(
        LocalAccent provides acc, LocalDark provides dark, LocalGlassK provides cfg.glass,
        LocalLayoutDirection provides LayoutDirection.Rtl
    ) { MaterialTheme(colorScheme = scheme, content = content) }
}

@Composable
fun Modifier.glass(shape: Shape = RoundedCornerShape(24.dp), frost: Boolean = false): Modifier {
    val k = LocalGlassK.current
    val base = if (LocalDark.current) Color.White else Color.Black
    val bg = MaterialTheme.colorScheme.background
    val top = base.copy(alpha = (0.05f + 0.16f * k).coerceAtMost(0.4f))
    val bot = base.copy(alpha = (0.02f + 0.08f * k).coerceAtMost(0.3f))
    val bTop = base.copy(alpha = (0.10f + 0.22f * k).coerceAtMost(0.5f))
    val bBot = base.copy(alpha = 0.04f)
    var m = this.clip(shape)
    if (frost) m = m.background(bg.copy(alpha = 0.84f))
    return m.background(Brush.verticalGradient(listOf(top, bot))).border(0.8.dp, Brush.verticalGradient(listOf(bTop, bBot)), shape)
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(24.dp), onClick: (() -> Unit)? = null,
    frost: Boolean = false, content: @Composable BoxScope.() -> Unit
) {
    Box(modifier.glass(shape, frost).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier), content = content)
}

@Composable
fun GlassIconButton(
    icon: ImageVector, desc: String, modifier: Modifier = Modifier, size: Dp = 44.dp, primary: Boolean = false,
    tint: Color = fg(), onClick: () -> Unit
) {
    val a = LocalAccent.current
    Box(
        modifier.size(size).clip(CircleShape)
            .then(if (primary) Modifier.background(a) else Modifier.glass(CircleShape))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, desc, Modifier.size(size * 0.5f), tint = if (primary) Color(0xFF0A0A0F) else tint) }
}

@Composable
fun GlassButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, primary: Boolean = false) {
    val a = LocalAccent.current
    val shape = RoundedCornerShape(50)
    val c = if (primary) Color(0xFF0A0A0F) else fg()
    Row(
        modifier.clip(shape).then(if (primary) Modifier.background(a) else Modifier.glass(shape))
            .clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp), tint = c); HS(8) }
        Text(text, color = c, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun Chip(t: String, sel: Boolean, onClick: () -> Unit) {
    val a = LocalAccent.current
    val sh = RoundedCornerShape(50)
    Text(
        t,
        Modifier.clip(sh).then(if (sel) Modifier.background(a.copy(0.25f)).border(1.dp, a.copy(0.7f), sh) else Modifier.glass(sh))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp),
        color = if (sel) a else fg(), fontSize = 14.sp, fontWeight = FontWeight.Medium
    )
}

@Composable
fun GlassSearchBar(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, hint: String = "ابحث في مكتبتك…", onClick: (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().glass(RoundedCornerShape(50))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Search, null, tint = dim())
        HS(10)
        Box(Modifier.weight(1f)) {
            if (onClick != null || value.isEmpty()) Text(hint, color = dim())
            if (onClick == null) BasicTextField(
                value, onChange, singleLine = true, modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = fg(), fontSize = 16.sp), cursorBrush = SolidColor(LocalAccent.current)
            )
        }
        if (value.isNotEmpty() && onClick == null) Icon(Icons.Rounded.Close, "مسح", Modifier.clickable { onChange("") }, tint = dim())
    }
}

@Composable
fun GlassSlider(value: Float, onChange: (Float) -> Unit, onDone: (Float) -> Unit, modifier: Modifier = Modifier, tint: Color = Color.White) {
    var w by remember { mutableFloatStateOf(1f) }
    val ch by rememberUpdatedState(onChange)
    val dn by rememberUpdatedState(onDone)
    val density = LocalDensity.current
    Box(
        modifier.height(28.dp).onSizeChanged { w = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) { detectTapGestures { o -> val f = (o.x / w).coerceIn(0f, 1f); ch(f); dn(f) } }
            .pointerInput(Unit) {
                var cur = 0f
                detectHorizontalDragGestures(
                    onDragStart = { o: Offset -> cur = (o.x / w).coerceIn(0f, 1f); ch(cur) },
                    onDragEnd = { dn(cur) }, onDragCancel = { dn(cur) }
                ) { c, _ -> c.consume(); cur = (c.position.x / w).coerceIn(0f, 1f); ch(cur) }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(tint.copy(0.2f)))
        Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).height(4.dp).clip(RoundedCornerShape(2.dp)).background(tint))
        val r = with(density) { 7.dp.toPx() }
        Box(Modifier.offset { IntOffset((value.coerceIn(0f, 1f) * w - r).roundToInt(), 0) }.size(14.dp).clip(CircleShape).background(tint))
    }
}

@Composable
fun GlassNavigationBar(items: List<Triple<String, ImageVector, String>>, current: String?, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val a = LocalAccent.current
    Row(modifier.fillMaxWidth().glass(RoundedCornerShape(32.dp), frost = true).padding(6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        items.forEach { (route, icon, label) ->
            val sel = route == current
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(if (sel) a.copy(0.18f) else Color.Transparent)
                    .clickable { onSelect(route) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(icon, label, tint = if (sel) a else dim())
                Text(label, fontSize = 11.sp, color = if (sel) a else dim())
            }
        }
    }
}

@Composable
fun MiniProgress(vm: Vm, modifier: Modifier = Modifier) {
    val (p, d) = vm.player.pos.collectAsState().value
    val f = if (d > 0) (p.toFloat() / d).coerceIn(0f, 1f) else 0f
    Ltr {
        Box(modifier.fillMaxWidth().height(2.dp).clip(RoundedCornerShape(1.dp)).background(fg().copy(0.12f))) {
            Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(LocalAccent.current))
        }
    }
}

@Composable
fun GlassMiniPlayer(vm: Vm, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val st by vm.player.state.collectAsState()
    val cur = st.current ?: return
    val favs by vm.favs.collectAsState()
    val a = LocalAccent.current
    val fav = cur.id in favs
    Box(modifier.fillMaxWidth().glass(RoundedCornerShape(28.dp), frost = true).clickable(onClick = onOpen)) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ArtImage(cur.id, Modifier.size(46.dp), RoundedCornerShape(14.dp))
            HS(10)
            Column(Modifier.weight(1f)) {
                Text(cur.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(cur.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = dim(), fontSize = 12.sp)
            }
            IconButton({ vm.toggleFav(listOf(cur.id)) }, Modifier.size(40.dp)) {
                Icon(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "مفضلة", tint = if (fav) a else dim())
            }
            IconButton({ vm.player.toggle() }, Modifier.size(40.dp)) {
                Icon(if (st.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "تشغيل/إيقاف", Modifier.size(28.dp))
            }
            IconButton({ vm.player.next() }, Modifier.size(40.dp)) { Icon(Icons.Rounded.SkipNext, "التالي") }
        }
        MiniProgress(vm, Modifier.align(Alignment.BottomCenter).padding(horizontal = 22.dp))
    }
}

@Composable
fun GlassModal(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(), content = content)
    }
}

@Composable
fun SectionTitle(t: String, onMore: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (onMore != null) Text(
            "عرض الكل", color = LocalAccent.current, fontSize = 13.sp,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onMore).padding(6.dp)
        )
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, msg: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        GlassCard(Modifier.size(88.dp), CircleShape) {
            Icon(icon, null, Modifier.align(Alignment.Center).size(40.dp), tint = LocalAccent.current)
        }
        VS(16)
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        VS(6)
        Text(msg, color = dim(), textAlign = TextAlign.Center)
        if (action != null && onAction != null) { VS(18); GlassButton(action, onAction, primary = true) }
    }
}

@Composable
fun Placeholder(key: String?) {
    val h = Math.floorMod(key?.hashCode() ?: 0, 360).toFloat()
    Box(
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color.hsv(h, 0.45f, 0.42f), Color.hsv((h + 40f) % 360f, 0.5f, 0.25f)))),
        contentAlignment = Alignment.Center
    ) { Icon(Icons.Rounded.MusicNote, null, Modifier.fillMaxSize(0.4f), tint = Color.White.copy(0.5f)) }
}

@Composable
fun ArtImage(key: String?, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(12.dp)) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(key?.let { Art.peek(it) }, key) {
        value = key?.let { Art.peek(it) }
        if (key != null && value == null) value = Art.get(ctx, key)
    }
    Box(modifier.clip(shape)) {
        val b = bmp
        if (b != null) {
            val ib = remember(b) { b.asImageBitmap() }
            Image(ib, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else Placeholder(key)
    }
}

suspend fun dominant(ctx: android.content.Context, key: String): Color? {
    val b = Art.get(ctx, key) ?: return null
    return withContext(Dispatchers.Default) {
        val p = Palette.from(b).maximumColorCount(12).generate()
        val s = p.vibrantSwatch ?: p.mutedSwatch ?: p.dominantSwatch
        s?.let { Color(it.rgb) }
    }
}
