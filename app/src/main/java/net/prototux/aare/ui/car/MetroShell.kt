package net.prototux.aare.ui.car

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import net.prototux.aare.R
import net.prototux.aare.ui.theme.LocalCarDimens

private object Metro {
    val bg = Color(0xFF090B0F)
    val dock = Color(0xFF12151C)
    val card = Color(0xFF151922)
    val tile = Color.White.copy(alpha = 0.08f)
    val glassLine = Color.White.copy(alpha = 0.12f)
    val text = Color.White
    val muted = Color.White.copy(alpha = 0.72f)
    val accent = Color(0xFF5EA1FF)
    val tiles = listOf(
        Color(0xFF008299),
        Color(0xFF0072C6),
        Color(0xFF008A00),
        Color(0xFFAC193D),
        Color(0xFF5133AB),
        Color(0xFFD24726),
        Color(0xFF2E4DA7),
        Color(0xFF2B3440),
    )
}

@Composable
internal fun MetroShell(
    state: CarUiState,
    actions: CarActions,
    appContent: @Composable (CarAppEntry, Modifier) -> Unit,
    navMap: @Composable (CarAppEntry, Modifier) -> Unit,
    overlay: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    MaterialTheme(colorScheme = colorSchemeFor(paletteFor(net.prototux.aare.Settings.STYLE_MIDNIGHT))) {
        CompositionLocalProvider(
            LocalCarDimens provides LocalCarDimens.current.copy(cardRadius = 20.dp, gutter = 8.dp),
            LocalContentColor provides MaterialTheme.colorScheme.onBackground,
        ) {
            Box(Modifier.fillMaxSize().background(Metro.bg).padding(8.dp).then(modifier)) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!state.railOnRight) MetroDock(state, actions)

                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        when (val screen = state.screen) {
                            CarScreen.Dashboard -> MetroDashboard(state, actions, navMap, Modifier.fillMaxSize())
                            CarScreen.Launcher -> MetroLauncher(state, actions, Modifier.fillMaxSize())
                            is CarScreen.App -> {
                                val app = state.app(screen.appId)
                                if (app != null) appContent(app, Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)))
                                else MetroDashboard(state, actions, navMap, Modifier.fillMaxSize())
                            }
                        }
                        overlay(Modifier.align(Alignment.BottomCenter))
                        NoticeOverlay(state, actions, Modifier.align(Alignment.TopCenter))
                        CallOverlay(state, actions, Modifier.align(Alignment.TopCenter))
                    }

                    if (state.railOnRight) MetroDock(state, actions)
                }
            }
        }
    }
}

@Composable
private fun MetroDock(state: CarUiState, actions: CarActions) {
    val activeAppId = (state.screen as? CarScreen.App)?.appId
    val recentApps = buildList<CarAppEntry> {
        for (id in state.recentAppIds) {
            state.app(id)?.let { app -> if (app.kind != CarAppKind.EXIT && none { e -> e.id == app.id }) add(app) }
            if (size >= 3) break
        }
        val fallbacks = listOfNotNull(
            state.navApp(),
            state.app(state.activeMediaAppId),
            state.apps.firstOrNull { it.kind == CarAppKind.PHONE },
            state.apps.firstOrNull { it.kind == CarAppKind.MEDIA },
        )
        for (fb in fallbacks) {
            if (size >= 3) break
            if (none { it.id == fb.id }) add(fb)
        }
    }

    Column(
        Modifier.fillMaxHeight().width(76.dp).clip(RoundedCornerShape(18.dp))
            .background(Metro.dock).border(1.dp, Metro.glassLine, RoundedCornerShape(18.dp))
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .clickable {
                    state.apps.firstOrNull { it.kind == CarAppKind.NOTIFICATIONS }?.let { actions.openApp(it) }
                }
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                MetroClock()
                if (state.unseen > 0) {
                    Spacer(Modifier.height(3.dp))
                    Box(Modifier.size(6.dp).clip(CircleShape).background(Metro.accent))
                }
            }
        }

        Spacer(Modifier.weight(1f))

        recentApps.forEach { app ->
            val isActive = activeAppId == app.id
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (isActive) Metro.accent.copy(alpha = 0.28f) else Metro.tile)
                    .border(
                        width = if (isActive) 2.dp else 1.dp,
                        color = if (isActive) Metro.accent else Metro.glassLine,
                        shape = RoundedCornerShape(14.dp),
                    )
                    .clickable { actions.openApp(app) },
                contentAlignment = Alignment.Center,
            ) { AppIcon(app, 36) }
        }

        Spacer(Modifier.weight(1f))

        MetroDockButton(Icons.Rounded.Mic, "Voice", sizeDp = 44, active = state.listening) {
            actions.assistant()
        }

        when (state.screen) {
            CarScreen.Dashboard -> {
                MetroDockButton(Icons.Rounded.Apps, stringResource(R.string.dash_menu_apps), sizeDp = 48, active = false) {
                    actions.openLauncher()
                }
            }
            CarScreen.Launcher -> {
                MetroDockButton(Icons.Rounded.GridView, stringResource(R.string.dash_menu_home), sizeDp = 48, active = true) {
                    actions.goHome()
                }
            }
            is CarScreen.App -> {
                MetroDockButton(Icons.Rounded.GridView, stringResource(R.string.dash_menu_home), sizeDp = 42, active = false) {
                    actions.goHome()
                }
                MetroDockButton(Icons.Rounded.Apps, stringResource(R.string.dash_menu_apps), sizeDp = 44, active = false) {
                    actions.openLauncher()
                }
            }
        }
    }
}

@Composable
private fun MetroClock() {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000 - now % 1_000 + 5)
        }
    }
    val ctx = LocalContext.current
    val text = android.text.format.DateFormat.format(
        if (android.text.format.DateFormat.is24HourFormat(ctx)) "H:mm" else "h:mm",
        now,
    ).toString()
    Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Metro.text, maxLines = 1, softWrap = false)
}

@Composable
private fun MetroDockButton(icon: ImageVector, label: String, sizeDp: Int, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(sizeDp.dp).clip(CircleShape)
            .background(if (active) Metro.accent else Metro.tile)
            .border(1.dp, if (active) Color.Transparent else Metro.glassLine, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (active) Color(0xFF090B0F) else Metro.text, modifier = Modifier.size((sizeDp * 0.5f).dp))
    }
}

@Composable
private fun MetroDashboard(
    state: CarUiState,
    actions: CarActions,
    navMap: @Composable (CarAppEntry, Modifier) -> Unit,
    modifier: Modifier,
) {
    val nav = state.navApp()
    val guidance = state.phoneGuidance
    val hosted = nav != null && (nav.kind == CarAppKind.NAVIGATION || nav.kind == CarAppKind.PROJECTED || nav.kind == CarAppKind.OFFLINE_MAP)
    val shape = RoundedCornerShape(20.dp)

    Box(modifier) {
        Box(Modifier.fillMaxSize().clip(shape).background(Metro.card).border(1.dp, Metro.glassLine, shape)) {
            if (nav != null && (hosted || guidance == null)) navMap(nav, Modifier.fillMaxSize())
            else NavCard(state, actions, navMap, Modifier.fillMaxSize())
        }

        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(0.65f).fillMaxHeight()) {
                if (nav != null) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(10.dp).size(36.dp).clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)).border(1.dp, Metro.glassLine, CircleShape)
                            .clickable { actions.openApp(nav) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.OpenInFull, nav.label, tint = Metro.text, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Box(Modifier.weight(0.35f).fillMaxHeight().background(Metro.bg).padding(start = 8.dp)) {
                MetroMediaCard(state, actions, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun MetroMediaCard(state: CarUiState, actions: CarActions, modifier: Modifier) {
    val np = state.nowPlaying
    val media = state.app(np?.appId ?: state.activeMediaAppId)
    val shape = RoundedCornerShape(20.dp)

    Box(modifier.clip(shape).background(Metro.card).border(1.dp, Metro.glassLine, shape)) {
        if (np?.art != null) {
            Image(np.art.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.72f), Color.Black.copy(alpha = 0.90f)),
                    ),
                ),
            )
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(Color(0xFF1A2234), Color(0xFF10131C))),
                ),
            )
        }

        Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(
                Modifier.fillMaxWidth().clickable { media?.let { actions.openApp(it) } ?: actions.openLauncher() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (media != null) AppIcon(media, 28)
                else Icon(Icons.Rounded.MusicNote, null, tint = Metro.muted, modifier = Modifier.size(24.dp))
                Text(
                    media?.label ?: stringResource(R.string.dash_media),
                    style = MaterialTheme.typography.labelLarge,
                    color = Metro.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(
                Modifier.fillMaxWidth().clickable { media?.let { actions.openApp(it) } ?: actions.openLauncher() },
            ) {
                Text(
                    np?.title ?: stringResource(R.string.media_nothing_playing),
                    style = MaterialTheme.typography.titleLarge,
                    color = Metro.text,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!np?.subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        np?.subtitle ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Metro.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (np != null && np.durationMs > 0) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { (np.positionMs.toFloat() / np.durationMs).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                        color = Metro.accent,
                        trackColor = Color.White.copy(alpha = 0.22f),
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetroMediaButton(Icons.Rounded.SkipPrevious, stringResource(R.string.media_action_previous), 48, filled = false) {
                    actions.mediaPrevious()
                }
                Box(
                    Modifier.width(64.dp).height(52.dp).clip(RoundedCornerShape(26.dp))
                        .background(Metro.text).clickable { actions.mediaPlayPause() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (np?.playing == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        stringResource(R.string.media_action_play_pause),
                        tint = Color(0xFF090B0F),
                        modifier = Modifier.size(30.dp),
                    )
                }
                MetroMediaButton(Icons.Rounded.SkipNext, stringResource(R.string.media_action_next), 48, filled = false) {
                    actions.mediaNext()
                }
            }
        }
    }
}

@Composable
private fun MetroMediaButton(icon: ImageVector, label: String, sizeDp: Int, filled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(sizeDp.dp).clip(CircleShape)
            .background(if (filled) Metro.text else Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (filled) Color(0xFF090B0F) else Metro.text, modifier = Modifier.size((sizeDp * 0.52f).dp))
    }
}

@Composable
private fun MetroLauncher(state: CarUiState, actions: CarActions, modifier: Modifier) {
    LazyHorizontalGrid(
        rows = GridCells.Fixed(3),
        modifier = modifier,
        contentPadding = PaddingValues(4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(state.apps, key = { it.id }) { app ->
            val tileColor = Metro.tiles[((app.packageName.hashCode() and 0x7fffffff) % Metro.tiles.size)]
            val shape = RoundedCornerShape(6.dp)
            Box(
                Modifier.width(168.dp).fillMaxHeight().clip(shape)
                    .background(Brush.linearGradient(listOf(tileColor, tileColor.copy(alpha = 0.82f))))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
                    .clickable { actions.openApp(app) }
                    .padding(12.dp),
            ) {
                Box(Modifier.align(Alignment.Center)) { AppIcon(app, 52) }
                Text(
                    app.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            }
        }
    }
}
