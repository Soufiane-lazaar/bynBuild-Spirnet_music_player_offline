@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.luma.player

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: Vm = viewModel()
            val cfg by vm.cfg.collectAsState()
            LumaTheme(cfg) { Root(vm) }
        }
    }
}

@Composable
fun Root(vm: Vm) {
    val ctx = LocalContext.current
    val cfg by vm.cfg.collectAsState()
    val songs by vm.songs.collectAsState()
    val scan by vm.scanner.state.collectAsState()
    val loaded by vm.loaded.collectAsState()
    var splash by remember { mutableStateOf(true) }
    var perm by remember { mutableStateOf(hasAudioPerm(ctx)) }
    var denied by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(1000); splash = false }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { perm = hasAudioPerm(ctx) }
    val permL = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        perm = hasAudioPerm(ctx); denied = !perm
    }
    val folderL = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            try { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: Exception) { }
            vm.addFolder(u.toString())
        }
    }
    val reqPerm: () -> Unit = {
        val l = mutableListOf(if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE)
        if (Build.VERSION.SDK_INT >= 33) l += Manifest.permission.POST_NOTIFICATIONS
        permL.launch(l.toTypedArray())
    }
    LaunchedEffect(cfg.loaded, cfg.onboarded, perm, cfg.folders) {
        if (cfg.loaded && cfg.onboarded && (perm || cfg.folders.isNotEmpty())) vm.scan()
    }
    val pickFolder: () -> Unit = { folderL.launch(null) }
    CompositionLocalProvider(LocalAddFolder provides pickFolder) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            when {
                !cfg.loaded || !loaded || splash -> SplashScreen()
                !cfg.onboarded -> OnboardingScreen { vm.set(K.onboarded, true) }
                !perm && cfg.folders.isEmpty() -> PermissionScreen(denied, reqPerm, pickFolder)
                scan.running && songs.isEmpty() -> ScanScreen(scan)
                else -> MainShell(vm)
            }
        }
    }
}

@Composable
fun PosTicker(vm: Vm) {
    val lo = LocalLifecycleOwner.current
    LaunchedEffect(lo) {
        lo.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            vm.player.state.map { it.playing }.distinctUntilChanged().collectLatest { playing ->
                vm.tick()
                while (playing) { delay(250); vm.tick() }
            }
        }
    }
}

fun tabOf(route: String?): String? = when {
    route == null -> null
    route.startsWith("album") || route.startsWith("artist") || route.startsWith("genre") || route.startsWith("folder") -> "library"
    route.startsWith("playlist/") -> "playlists"
    else -> route
}

@Composable
fun MainShell(vm: Vm) {
    val nav = rememberNavController()
    val back by nav.currentBackStackEntryAsState()
    val route = back?.destination?.route
    val cfg by vm.cfg.collectAsState()
    val tabs = listOf(
        Triple("home", Icons.Rounded.Home, "الرئيسية"), Triple("library", Icons.Rounded.LibraryMusic, "المكتبة"),
        Triple("search", Icons.Rounded.Search, "بحث"), Triple("playlists", Icons.Rounded.QueueMusic, "القوائم")
    )
    val showNav = route != "settings" && route != "eq"
    var barPx by remember { mutableIntStateOf(0) }
    val bottomPad = with(LocalDensity.current) { barPx.toDp() }
    val snack = remember { SnackbarHostState() }
    val st by vm.player.state.collectAsState()
    LaunchedEffect(Unit) { vm.msgs.collect { snack.showSnackbar(it) } }
    PosTicker(vm)
    val anim = cfg.anim
    fun intArg() = listOf(navArgument("id") { type = NavType.IntType })

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CompositionLocalProvider(LocalBottomPad provides bottomPad) {
            NavHost(
                nav, "home", Modifier.fillMaxSize(),
                enterTransition = { if (anim) fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 12 } else EnterTransition.None },
                exitTransition = { if (anim) fadeOut(tween(160)) else ExitTransition.None },
                popEnterTransition = { if (anim) fadeIn(tween(220)) else EnterTransition.None },
                popExitTransition = { if (anim) fadeOut(tween(160)) + slideOutHorizontally(tween(240)) { it / 12 } else ExitTransition.None }
            ) {
                composable("home") { HomeScreen(vm, nav) }
                composable("library") { LibraryScreen(vm, nav) }
                composable("search") { SearchScreen(vm, nav) }
                composable("playlists") { PlaylistsScreen(vm, nav) }
                composable("album/{id}", intArg()) { DetailScreen(vm, nav, "album", it.arguments?.getInt("id") ?: 0) }
                composable("artist/{id}", intArg()) { DetailScreen(vm, nav, "artist", it.arguments?.getInt("id") ?: 0) }
                composable("genre/{id}", intArg()) { DetailScreen(vm, nav, "genre", it.arguments?.getInt("id") ?: 0) }
                composable("folder/{id}", intArg()) { DetailScreen(vm, nav, "folder", it.arguments?.getInt("id") ?: 0) }
                composable("playlist/{id}", listOf(navArgument("id") { type = NavType.LongType })) { PlaylistScreen(vm, nav, it.arguments?.getLong("id") ?: 0L) }
                composable("settings") { SettingsScreen(vm, nav) }
                composable("eq") { EqualizerScreen { nav.popBackStack() } }
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).onSizeChanged { barPx = it.height }
                .padding(horizontal = 12.dp).navigationBarsPadding().padding(bottom = 8.dp)
        ) {
            if (st.current != null) {
                GlassMiniPlayer(vm, { vm.npOpen = true })
                VS(8)
            }
            if (showNav) GlassNavigationBar(tabs, tabOf(route), { goTab(nav, it) })
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomPad))
        AnimatedVisibility(
            vm.npOpen, Modifier.fillMaxSize(),
            enter = slideInVertically(tween(320)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(280)) { it } + fadeOut(tween(200))
        ) { NowPlaying(vm) }
    }
    vm.addTo?.let { AddToPlaylistSheet(vm, it) }
    vm.info?.let { SongInfoSheet(vm, it) }
    vm.plDlg?.let { PlaylistDialog(vm, it) }
}
