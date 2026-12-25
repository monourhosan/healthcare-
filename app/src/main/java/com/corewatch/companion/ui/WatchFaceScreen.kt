package com.corewatch.companion.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.corewatch.companion.AppViewModel
import com.corewatch.companion.ble.ConnState
import com.corewatch.companion.face.FaceColour
import com.corewatch.companion.face.FaceLists
import com.corewatch.companion.face.FaceStyle
import com.corewatch.companion.face.FaceStyles
import com.corewatch.companion.face.MarketFaces

/** One list of the gallery: everything, the newest, the starred, the installed ones or one style. */
private data class Group(val id: String, val label: String, val faces: List<MarketFaces.Face>)

private const val ALL = "all"
private const val NEW = "new"
private const val RECENT = "recent"
private const val FAVORITES = "fav"

/** Faces in one row of the front page; the rest is behind "See all". */
private const val SHELF = 10

/**
 * The Face Gallery tab. The front page has the face installed last, the colours and one row for each group of faces;
 * "See all", a colour or the search leads to a grid. A tap on a face opens [FaceSheet], where one can swipe through
 * the same list and install. [onConnect] looks for the watch (and asks for Bluetooth if needed).
 */
@Composable
fun WatchFaceScreen(
    vm: AppViewModel,
    modifier: Modifier = Modifier,
    onConnect: () -> Unit,
    goHome: Boolean = false,
    onHome: () -> Unit = {},
) {
    val front = rememberLazyListState()
    val grid = rememberLazyGridState()
    val faces by vm.marketFaces.collectAsStateWithLifecycle()
    val favorites by vm.favoriteFaces.collectAsStateWithLifecycle()
    val installed by vm.myFaces.collectAsStateWithLifecycle()
    val colours by vm.faceColours.collectAsStateWithLifecycle()
    /** The open list, or null on the front page. */
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    var colour by rememberSaveable { mutableStateOf<FaceColour?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var opened by remember { mutableStateOf<OpenFace?>(null) }
    var showHelp by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.refreshMarketFaces() }

    fun show(id: String?, tint: FaceColour? = null) { page = id; colour = tint; grid.requestScrollToItem(0) }
    fun closeSearch() { searching = false; query = ""; grid.requestScrollToItem(0) }
    GoHome(goHome, onHome) {
        val wasFront = page == null && !searching
        closeSearch(); show(null)
        if (wasFront) front.animateScrollToItem(0)
    }
    BackHandler(enabled = page != null) { show(null) }
    BackHandler(enabled = searching) { closeSearch() }

    // Worked out again only when something in it changed, not on every redraw.
    val groups = remember(faces, favorites, installed) {
        buildList {
            add(Group(ALL, "All", faces))
            add(Group(NEW, "New", faces.filter { MarketFaces.isNew(it.name) }))
            add(Group(RECENT, "Recently installed", installed.mapNotNull { n -> faces.firstOrNull { it.name == n } }))
            add(Group(FAVORITES, "Favorites", faces.filter { it.name in favorites }))
            (FaceStyle.entries - FaceStyle.ALL).forEach { s -> add(Group(s.name, s.label, faces.filter { s in FaceStyles.of(it.name) })) }
        }.filter { it.faces.isNotEmpty() || it.id == ALL || it.id == FAVORITES }
    }
    val current = groups.firstOrNull { it.id == page } ?: groups.first()
    // Each face with the number of colours it stands for. A search looks through all faces, whatever list is open.
    val shown = remember(groups, current, query, colour, colours) {
        val tint = colour
        when {
            query.isNotBlank() -> faces.filter { FaceLists.matches(it, query, colours[it].orEmpty()) }.map { it to 1 }
            tint != null -> current.faces.filter { tint in colours[it].orEmpty() }.map { it to 1 }
            current.id == NEW || current.id == RECENT || current.id == FAVORITES -> current.faces.map { it to 1 }
            else -> FaceLists.designs(current.faces)
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> vm.importMarketFaces(uris) }

    Column(modifier.fillMaxSize()) {
        if (searching) {
            SearchBar(query, onChange = { query = it; grid.requestScrollToItem(0) }, onClose = ::closeSearch)
        } else {
            TitleBar(
                title = when {
                    page == null -> "Face Gallery"
                    current.id == ALL -> colour?.let { "${it.label} faces" } ?: "All faces"
                    else -> current.label
                },
                onBack = if (page == null) null else ({ show(null) }),
                onSearch = { searching = true },
                onImport = { pick.launch(arrayOf("*/*")) },
                onHelp = { showHelp = true },
            )
        }
        InstallBanner(vm)
        when {
            faces.isEmpty() -> EmptyNote("Loading faces…", "This takes a moment the first time.")
            searching && query.isBlank() -> SearchIdeas { query = it }
            page == null && !searching -> FrontPage(
                vm, front, groups, installed.firstOrNull(),
                onSeeAll = { show(it) },
                onColour = { show(ALL, it) },
                onOpen = { opened = it },
                onConnect = onConnect,
            )
            else -> {
                if (!searching) {
                    GroupChips(groups, current.id) { show(it, colour) }
                    ColourDots(colour, Modifier.padding(horizontal = 10.dp)) { show(current.id, it.takeIf { c -> c != colour }) }
                }
                when {
                    shown.isNotEmpty() -> FaceGrid(
                        shown, grid, favorites, installed.firstOrNull(),
                        onOpen = { i -> opened = OpenFace(shown.map { it.first }, i) },
                        onFavorite = vm::toggleFavoriteFace,
                    )
                    query.isNotBlank() -> EmptyNote("No face matches \"${query.trim()}\"", "Try a colour, a name or a style, for example \"red\" or \"neon analog\".")
                    current.faces.isEmpty() -> EmptyNote("No favorites yet", "Tap the star under a face to keep it here.")
                    faces.any { it !in colours } -> EmptyNote("Looking at the colours…", "This takes a moment the first time.")
                    else -> EmptyNote("Nothing in ${colour?.label?.lowercase()} here", "Tap the colour again to see every colour, or choose another group.")
                }
            }
        }
    }

    opened?.let { o ->
        FaceSheet(vm, o, allFaces = faces, onConnect = onConnect, onOpen = { opened = it }, onDismiss = { opened = null })
    }
    if (showHelp) HelpDialog { showHelp = false }
}

private val StarYellow = Color(0xFFFFB300)

// ---------------------------------------------------------------- front page

@Composable
private fun FrontPage(
    vm: AppViewModel,
    state: LazyListState,
    groups: List<Group>,
    last: String?,
    onSeeAll: (String) -> Unit,
    onColour: (FaceColour) -> Unit,
    onOpen: (OpenFace) -> Unit,
    onConnect: () -> Unit,
) {
    val all = groups.first().faces
    // New, installed and starred faces always show; the style rows add designs that aren't on the page yet.
    val shelves = remember(groups) {
        val taken = mutableSetOf<String>()
        groups.drop(1).filter { it.faces.isNotEmpty() }.map { g ->
            val own = g.id == NEW || g.id == RECENT || g.id == FAVORITES
            val row = if (own) g.faces.take(SHELF) else FaceLists.shelf(g.faces, taken, SHELF)
            taken += row.map { it.name }
            g to row
        }.filter { it.second.isNotEmpty() }
    }
    LazyColumn(Modifier.fillMaxSize(), state, contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "last") {
            LastInstalled(
                vm, all.firstOrNull { it.name == last }, Modifier.padding(horizontal = 16.dp),
                onOpen = { f -> onOpen(OpenFace(all, all.indexOf(f))) },
                onConnect = onConnect,
            )
        }
        item(key = "colours") {
            Column {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Pick a colour", Modifier.weight(1f).semantics { heading() }, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { onOpen(OpenFace(all.shuffled(), 0)) }) { Text("Surprise me", fontSize = 15.sp) }
                }
                ColourDots(null, Modifier.padding(horizontal = 10.dp), onColour)
            }
        }
        items(shelves, key = { it.first.id }, contentType = { "shelf" }) { (g, row) ->
            Column {
                Row(
                    Modifier.fillMaxWidth().clickable(onClickLabel = "See all") { onSeeAll(g.id) }.heightIn(min = 48.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(g.label, Modifier.weight(1f).semantics { heading() }, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text("See all ${g.faces.size}", fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                }
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(row, key = { _, f -> f.file.name }) { i, f ->
                        Column(Modifier.width(116.dp).clip(FaceFrame).clickable(onClickLabel = "Preview") { onOpen(OpenFace(row, i)) }) {
                            FaceThumb(f, Modifier.fillMaxWidth())
                            Text(f.name, Modifier.fillMaxWidth().padding(vertical = 6.dp), fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        item(key = "all") {
            FilledTonalButton(onClick = { onSeeAll(ALL) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(50.dp)) {
                Text("See all ${all.size} faces", fontSize = 16.sp)
            }
        }
    }
}

/**
 * The face this app installed last and the state of the link. The watch doesn't say which face it shows, and it can be
 * changed on the watch, so the card doesn't claim to know.
 */
@Composable
private fun LastInstalled(
    vm: AppViewModel,
    face: MarketFaces.Face?,
    modifier: Modifier,
    onOpen: (MarketFaces.Face) -> Unit,
    onConnect: () -> Unit,
) {
    val link by vm.ble.state.collectAsStateWithLifecycle()
    val connected = link == ConnState.CONNECTED
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (face != null) {
                FaceThumb(face, Modifier.width(100.dp).clip(FaceFrame).clickable(onClickLabel = "Preview") { onOpen(face) })
                Spacer(Modifier.width(16.dp))
            }
            Column(Modifier.weight(1f)) {
                Dim(if (face != null) "Last installed" else "Nothing installed from here yet")
                Text(face?.name ?: "Pick your first face", fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 2.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (connected) { StatusDot(LinkGreen, size = 7.dp); Spacer(Modifier.width(6.dp)) }
                    Dim(if (connected) "Watch connected" else link.label)
                }
                if (!connected && link != ConnState.SCANNING && link != ConnState.CONNECTING) Button(onClick = onConnect) { Text("Connect watch") }
            }
        }
    }
}

/** The colours in one row. A tap on the [selected] one is passed on too, so it can be switched off. */
@Composable
private fun ColourDots(selected: FaceColour?, modifier: Modifier = Modifier, onPick: (FaceColour) -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        FaceColour.entries.forEach { c ->
            val on = c == selected
            Box(
                Modifier.weight(1f).height(48.dp).clip(CircleShape)
                    .selectable(on, role = Role.Button) { onPick(c) }
                    .semantics { contentDescription = "${c.label} faces" },
                contentAlignment = Alignment.Center,
            ) {
                val ring = if (on) MaterialTheme.colorScheme.onSurface else Color.Transparent
                Box(Modifier.size(38.dp).border(2.dp, ring, CircleShape).padding(5.dp)) {
                    val dot = Modifier.fillMaxSize().clip(CircleShape)
                    if (c == FaceColour.MONO) {
                        Box(dot.background(Brush.horizontalGradient(0.5f to Color.Black, 0.5f to Color.White)).border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape))
                    } else Box(dot.background(Color(c.dot)))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- lists

@Composable
private fun GroupChips(groups: List<Group>, selected: String, onPick: (String) -> Unit) {
    // The chip of the open list is in view, also when it was opened from the bottom of the front page.
    val row = rememberLazyListState(initialFirstVisibleItemIndex = groups.indexOfFirst { it.id == selected }.coerceAtLeast(0))
    LazyRow(Modifier.fillMaxWidth(), row, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(groups, key = { it.id }) { g ->
            FilterChip(
                selected = g.id == selected,
                onClick = { onPick(g.id) },
                label = { Text("${g.label}  ${g.faces.size}") },
                leadingIcon = if (g.id == FAVORITES) {
                    { Icon(Icons.Filled.Star, null, Modifier.size(FilterChipDefaults.IconSize), tint = StarYellow) }
                } else null,
                shape = CircleShape,
            )
        }
    }
}

@Composable
private fun ColumnScope.FaceGrid(
    shown: List<Pair<MarketFaces.Face, Int>>,
    grid: LazyGridState,
    favorites: Set<String>,
    last: String?,
    onOpen: (Int) -> Unit,
    onFavorite: (String) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(104.dp),
        state = grid,
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(shown, key = { _, s -> s.first.file.name }, contentType = { _, _ -> "face" }) { i, (f, count) ->
            FaceTile(
                face = f,
                note = if (count > 1) "$count colours" else if (f.name == last) "Installed" else null,
                favorite = f.name in favorites,
                onOpen = { onOpen(i) },
                onFavorite = { onFavorite(f.name) },
            )
        }
    }
}

/** Shown before anything is typed: a tap is quicker than the keyboard. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchIdeas(onPick: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(
            "Styles" to (FaceStyle.entries - FaceStyle.ALL).map { it.label },
            "Colours" to FaceColour.entries.map { it.label },
        ).forEach { (title, ideas) ->
            Title(title)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ideas.forEach { SuggestionChip(onClick = { onPick(it) }, label = { Text(it) }, shape = CircleShape) }
            }
        }
    }
}

@Composable
private fun TitleBar(title: String, onBack: (() -> Unit)?, onSearch: () -> Unit, onImport: () -> Unit, onHelp: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(60.dp).padding(start = if (onBack == null) 16.dp else 4.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to the gallery") }
        Text(title, Modifier.weight(1f), fontSize = if (onBack == null) 28.sp else 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        IconButton(onClick = onSearch) { Icon(Icons.Filled.Search, "Search faces") }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Import face files") },
                    leadingIcon = { Icon(Icons.Filled.Add, null) },
                    onClick = { menu = false; onImport() },
                )
                DropdownMenuItem(
                    text = { Text("How to get more faces") },
                    leadingIcon = { Icon(Icons.Filled.Info, null) },
                    onClick = { menu = false; onHelp() },
                )
            }
        }
    }
}
@Composable
private fun SearchBar(query: String, onChange: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalFocusManager.current
    // The keyboard opens by itself for a new search, but not when coming back to old results.
    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
    TextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text("Name, colour or style") },
        leadingIcon = { Icon(Icons.Filled.Search, null) },
        trailingIcon = { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Close search") } },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard.clearFocus() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp).focusRequester(focus),
    )
}

/** Shown under the title while a face is being sent. Reads the progress itself, so the grid isn't redrawn with it. */
@Composable
private fun InstallBanner(vm: AppViewModel) {
    val progress by vm.faceUploadProgress.collectAsStateWithLifecycle()
    val p = progress ?: return
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "Installing ${vm.hub.pendingFaceName ?: "face"}…  $p%",
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        LinearProgressIndicator(progress = { p / 100f }, modifier = Modifier.fillMaxWidth())
    }
}

/** One face in the grid. The name, a [note] and the star are below the picture, so nothing of the face is covered. */
@Composable
private fun FaceTile(face: MarketFaces.Face, note: String?, favorite: Boolean, onOpen: () -> Unit, onFavorite: () -> Unit) {
    Column {
        FaceThumb(face, Modifier.fillMaxWidth().clip(FaceFrame).clickable(onClickLabel = "Preview", onClick = onOpen))
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(face.name, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (note != null) Text(note, fontSize = 11.sp, lineHeight = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Box(
                Modifier.width(40.dp).fillMaxHeight().clip(CircleShape).clickable(onClick = onFavorite),
                contentAlignment = Alignment.Center,
            ) { FavoriteStar(favorite, 22) }
        }
    }
}
@Composable
internal fun FavoriteStar(on: Boolean, size: Int) = Icon(
    if (on) Icons.Filled.Star else Icons.Filled.StarBorder,
    if (on) "Remove from favorites" else "Add to favorites",
    tint = if (on) StarYellow else MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.size(size.dp),
)

@Composable
private fun EmptyNote(title: String, text: String) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun HelpDialog(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Adding faces") },
        text = {
            Text(
                "The app comes with its own faces plus faces from the watch maker's face market. " +
                    "To add a market face from OnWear Pro:\n\n" +
                    "1. In OnWear Pro, open the face market and sync a face to the watch. OnWear saves it as \"ota.bin\" in " +
                    "Android/data/com.linwear.top/files/Download/ (it overwrites it with each new face).\n" +
                    "2. Copy that file somewhere you can reach, for example with your phone's file manager or a computer " +
                    "(USB), and rename it after the face.\n" +
                    "3. Close OnWear Pro so this app can reconnect, then tap ⋮ and Import face files.",
            )
        },
        confirmButton = { TextButton(onClick = onClose) { Text("OK") } },
    )
}
