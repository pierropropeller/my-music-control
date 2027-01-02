package io.molly.music

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import io.molly.music.data.Store
import io.molly.music.scene.SceneMonitorService
import io.molly.music.ui.*
import java.time.LocalDate

sealed class Screen {
    data object Search : Screen()
    data object RecordSettings : Screen()
    data object AppList : Screen()
    data class EditPlaylist(val id: String?) : Screen()
    data class EditScene(val id: String?) : Screen()
    data object MuteAll : Screen()
    data class MutePlace(val id: String) : Screen()
    data object NowPlaying : Screen()
    data object Account : Screen()
    data object Sync : Screen()
    data object Notifications : Screen()
    data object Appearance : Screen()
    data object About : Screen()
    data object GenreGroups : Screen()
    data object PlaylistTags : Screen()
}

class Nav {
    var tab by mutableStateOf(Tab.RECORDS)
    val stack = mutableStateListOf<Screen>()
    var calendarFor by mutableStateOf<LocalDate?>(null)
    var pickedDay by mutableStateOf<LocalDate?>(null)
    var notifPermRequest by mutableIntStateOf(0)
    fun push(s: Screen) { stack.add(s) }
    fun pop() { if (stack.isNotEmpty()) stack.removeAt(stack.size - 1) }
    fun popToRoot() { stack.clear() }
    fun requestNotifPermission() { notifPermRequest++ }
}

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        // A paused player is cached only while this app stays open. Recents / relaunch clears it.
        io.molly.music.capture.NowPlaying.onAppForeground()
        // Start or stop scene watching to match the scenes she has now.
        SceneMonitorService.startIfNeeded(this)
    }

    override fun onStop() {
        super.onStop()
        io.molly.music.capture.NowPlaying.onAppBackground()
        (application as MollyApp).store.flush()
        // Leaving the app while editing a scene must not leave the preview volume behind.
        io.molly.music.scene.VolumePreview.restore(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = (application as MollyApp).store
        SceneMonitorService.startIfNeeded(this)
        setContent {
            MollyTheme(store.appearance) {
                AppRoot(store)
            }
        }
    }
}

@Composable
fun AppRoot(store: Store) {
    val nav = remember { Nav() }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(nav.notifPermRequest) {
        if (nav.notifPermRequest > 0 && android.os.Build.VERSION.SDK_INT >= 33) perm.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    BackHandler(enabled = nav.stack.isNotEmpty()) { nav.pop() }
    val top = nav.stack.lastOrNull()
    val showNav = top == null || top == Screen.NowPlaying
    val hazeState = remember { HazeState() }
    Box(Modifier.fillMaxSize().background(P.bg)) {
        // Root lists draw to the physical bottom; their own end padding keeps the last row reachable.
        // Now Playing keeps its old centred region so its controls do not move behind the nav.
        Box(
            Modifier.fillMaxSize().hazeSource(hazeState)
                .then(if (top == Screen.NowPlaying) Modifier.navigationBarsPadding().padding(bottom = 88.dp) else Modifier)
        ) {
            if (top == null) {
                when (nav.tab) {
                    Tab.RECORDS -> RecordsScreen(store, nav)
                    Tab.PLAYLISTS -> PlaylistsScreen(store, nav)
                    Tab.SCENES -> ScenesScreen(store, nav)
                    Tab.SETTINGS -> SettingsScreen(store, nav)
                }
            } else when (top) {
                Screen.Search -> SearchScreen(store, nav)
                Screen.RecordSettings -> RecordSettingsScreen(store, nav)
                Screen.AppList -> AppListScreen(store, nav)
                is Screen.EditPlaylist -> EditPlaylistScreen(store, nav, top.id)
                is Screen.EditScene -> EditSceneScreen(store, nav, top.id)
                Screen.MuteAll -> MuteCombinedScreen(store, nav)
                is Screen.MutePlace -> MuteCombinedScreen(store, nav)
                Screen.NowPlaying -> NowPlayingScreen(store, nav)
                Screen.Account -> AccountScreen(store, nav)
                Screen.Sync -> SyncScreen(store, nav)
                Screen.Notifications -> NotificationsScreen(store, nav)
                Screen.Appearance -> AppearanceScreen(store, nav)
                Screen.About -> AboutScreen(store, nav)
                Screen.GenreGroups -> GenreGroupsScreen(store, nav)
                Screen.PlaylistTags -> PlaylistTagsScreen(store, nav)
            }
        }
        if (showNav) {
            // A real progressive backdrop blur, strongest at the bottom, plus a soft colour fade.
            // It starts above the floating nav instead of cutting every list off above it.
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(168.dp)
                    .hazeEffect(hazeState) {
                        progressive = HazeProgressive.verticalGradient(startIntensity = 0f, endIntensity = 1f)
                    }
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, P.bg.copy(alpha = 0.18f), P.bg.copy(alpha = 0.94f))
                        )
                    )
            )
            Box(Modifier.align(Alignment.BottomCenter)) {
                BottomNav(if (top == Screen.NowPlaying) Tab.RECORDS else nav.tab) { t ->
                    nav.popToRoot()
                    nav.tab = t
                }
            }
        }
    }
    nav.calendarFor?.let { d ->
        CalendarSheet(store, d, onPick = { picked -> nav.pickedDay = picked }, onDismiss = { nav.calendarFor = null })
    }
}
