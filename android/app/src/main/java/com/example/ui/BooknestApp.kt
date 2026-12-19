package com.example.ui

import android.net.Uri
import com.example.data.reader.Fb2ImportPosition
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.example.data.remote.BookstyApi
import com.example.data.model.PetCatalog
import org.json.JSONObject
import org.json.JSONArray
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.BookEditorDialog
import com.example.ui.components.SettingsDialog
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.Fb2ReaderDialog
import com.example.ui.components.DailyBookReading
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PetScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.StatsScreen
import com.example.ui.screens.SocialScreen
import com.example.ui.theme.BooknestTheme
import com.example.ui.viewmodel.BooknestViewModel

object BooknestRoutes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val STATS = "stats"
    const val FAVORITES = "favorites"
    const val PROFILE = "profile"
    const val ACCOUNT = "account"
    const val PET = "pet"
    const val SOCIAL = "social"
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val primaryTabs = listOf(
    BottomNavTab(
        route = BooknestRoutes.HOME,
        label = "Главная",
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home
    ),
    BottomNavTab(
        route = BooknestRoutes.STATS,
        label = "Статистика",
        selectedIcon = Icons.Filled.BarChart,
        unselectedIcon = Icons.Outlined.BarChart
    ),
    BottomNavTab(
        route = BooknestRoutes.FAVORITES,
        label = "Избранное",
        selectedIcon = Icons.Filled.Favorite,
        unselectedIcon = Icons.Outlined.FavoriteBorder
    ),
    BottomNavTab(
        route = BooknestRoutes.SOCIAL,
        label = "Друзья",
        selectedIcon = Icons.Filled.Group,
        unselectedIcon = Icons.Outlined.Group
    ),
    BottomNavTab(
        route = BooknestRoutes.PROFILE,
        label = "Профиль",
        selectedIcon = Icons.Filled.Person,
        unselectedIcon = Icons.Outlined.Person
    ),
    BottomNavTab(
        route = BooknestRoutes.PET,
        label = "Питомец",
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome
    )
)

@Composable
fun BooknestApp(viewModel: BooknestViewModel, openPet: Boolean = false, openProgressBookId: String? = null) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isEditorOpen by viewModel.isEditorOpen.collectAsStateWithLifecycle()
    val editingBook by viewModel.editingBook.collectAsStateWithLifecycle()
    val isSettingsOpen by viewModel.isSettingsOpen.collectAsStateWithLifecycle()

    val context = LocalContext.current
    var readerBookId by rememberSaveable { mutableStateOf<String?>(null) }
    var widgetBookId by rememberSaveable { mutableStateOf(openProgressBookId) }
    val api = remember { BookstyApi.get(context) }
    val counts by api.counts.collectAsStateWithLifecycle()
    LaunchedEffect(api) { while(true) { try { viewModel.grantAccessories(api.refreshNotifications()) } catch(e: CancellationException) { throw e } catch(_: Exception) {} ; delay(15000) } }
    val prefs = remember { context.getSharedPreferences("booksty_palette",0) }
    val childPrefs = remember { context.getSharedPreferences("booksty_child_mode",0) }
    var childMode by remember { mutableStateOf(childPrefs.getBoolean("enabled",false)) }
    androidx.compose.runtime.DisposableEffect(childPrefs) {
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener { _,key ->
            if(key=="enabled") childMode=childPrefs.getBoolean("enabled",false)
        }
        childPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { childPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    var palette by remember { mutableStateOf(prefs.getString("palette","lavender") ?: "lavender") }
    var paletteOpen by remember { mutableStateOf(false) }
    androidx.compose.runtime.DisposableEffect(prefs) {
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener { _,key -> if(key=="palette") palette=prefs.getString("palette","lavender") ?: "lavender" }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: BooknestRoutes.HOME
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    fun navigateTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun navigateToLibrary() {
        navController.navigate(BooknestRoutes.LIBRARY) {
            launchSingleTop = true
        }
    }

    BooknestTheme(darkTheme = uiState.isDarkTheme, palette = if(palette=="auto") uiState.pet.speciesId else palette) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                floatingActionButton = {
                    if (currentRoute == BooknestRoutes.HOME || currentRoute == BooknestRoutes.FAVORITES) {
                        FloatingActionButton(
                            onClick = viewModel::openNewBookEditor,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_add_book")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Добавить книгу"
                            )
                        }
                    }
                },
                bottomBar = {
                    if (!useNavigationRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            tonalElevation = 2.dp
                        ) {
                            primaryTabs.forEach { tab ->
                                val selected = currentRoute == tab.route ||
                                    (tab.route == BooknestRoutes.HOME && currentRoute == BooknestRoutes.LIBRARY)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTab(tab.route) },
                                    icon = {
                                        androidx.compose.material3.BadgedBox(badge = { if(tab.route == BooknestRoutes.SOCIAL && counts.sum()>0) androidx.compose.material3.Badge { Text(if(counts.sum()>99) "99+" else counts.sum().toString()) } }) { Icon(imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = tab.label) }
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("bottom_nav_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            primaryTabs.forEach { tab ->
                                val selected = currentRoute == tab.route ||
                                    (tab.route == BooknestRoutes.HOME && currentRoute == BooknestRoutes.LIBRARY)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTab(tab.route) },
                                    icon = {
                                        androidx.compose.material3.BadgedBox(badge = { if(tab.route == BooknestRoutes.SOCIAL && counts.sum()>0) androidx.compose.material3.Badge { Text(if(counts.sum()>99) "99+" else counts.sum().toString()) } }) { Icon(imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = tab.label) }
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("rail_nav_${tab.route}")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        NavHost(
                            navController = navController,
                            startDestination = if (openPet) BooknestRoutes.PET else BooknestRoutes.HOME
                        ) {
                            composable(BooknestRoutes.HOME) {
                                HomeScreen(
                                    uiState = uiState,
                                    resolveCoverFile = viewModel::resolveCoverFile,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onSearchSubmit = ::navigateToLibrary,
                                    onNavigateLibrary = ::navigateToLibrary,
                                    onNavigateStats = { navigateTab(BooknestRoutes.STATS) },
                                    onNavigateFavorites = { navigateTab(BooknestRoutes.FAVORITES) },
                                    onNavigateProfile = { navigateTab(BooknestRoutes.PROFILE) },
                                    onNavigatePet = { navigateTab(BooknestRoutes.PET) },
                                    onToggleTheme = viewModel::toggleTheme,
                                    onOpenSettings = viewModel::openSettings,
                                    onAddBook = viewModel::openNewBookEditor,
                                    onOpenBook = viewModel::openEditBookEditor,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onSetPosition = viewModel::setReadingPosition,
                                    onAddPages = viewModel::addPagesToBook,
                                    onReadFb2 = { readerBookId = it }
                                )
                            }

                            composable(BooknestRoutes.LIBRARY) {
                                LibraryScreen(
                                    uiState = uiState,
                                    resolveCoverFile = viewModel::resolveCoverFile,
                                    onBack = { navController.popBackStack() },
                                    onAddBook = viewModel::openNewBookEditor,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onStatusFilterChange = viewModel::updateStatusFilter,
                                    onOpenBook = viewModel::openEditBookEditor,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onSetPosition = viewModel::setReadingPosition,
                                    onAddPages = viewModel::addPagesToBook,
                                    onImportFb2 = { uri, existingId, startPosition, onReady -> viewModel.importFb2(uri, context, existingId, startPosition, onReady) },
                                    onOpenFb2 = { readerBookId = it }
                                )
                            }

                            composable(BooknestRoutes.STATS) {
                                StatsScreen(
                                    uiState = uiState,
                                    onBack = { navigateTab(BooknestRoutes.HOME) },
                                    onTimedReading = viewModel::recordTimedReading
                                )
                            }

                            composable(BooknestRoutes.FAVORITES) {
                                FavoritesScreen(
                                    uiState = uiState,
                                    resolveCoverFile = viewModel::resolveCoverFile,
                                    onBack = { navigateTab(BooknestRoutes.HOME) },
                                    onOpenBook = viewModel::openEditBookEditor,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onSetPosition = viewModel::setReadingPosition,
                                    onAddPages = viewModel::addPagesToBook
                                )
                            }

                            composable(BooknestRoutes.PROFILE) {
                                ProfileScreen(
                                    uiState = uiState,
                                    onBack = { navigateTab(BooknestRoutes.HOME) },
                                    onOpenSettings = viewModel::openSettings,
                                    onOpenPet = { navigateTab(BooknestRoutes.PET) },
                                    onOpenSocial = { navController.navigate(BooknestRoutes.ACCOUNT) },
                                    onSetDarkTheme = viewModel::setDarkTheme
                                )
                            }

                            composable(BooknestRoutes.SOCIAL) {
                                SocialScreen(uiState, onGiftSync = viewModel::grantAccessories, onBack = { navigateTab(BooknestRoutes.HOME) }, onProfile = { navigateTab(BooknestRoutes.PROFILE) }, onStealBook = { offer -> viewModel.openFriendBook(offer, api) })
                            }
                            composable(BooknestRoutes.ACCOUNT) {
                                SocialScreen(uiState, onGiftSync = viewModel::grantAccessories, onBack = { navController.popBackStack() }, profileOnly = true, onBackup = viewModel::cloudBackupDocument, onRestore = { bytes -> val r=viewModel.restoreCloud(bytes); "Восстановлено книг: ${r.added}" }, onResolve = { preferCloud -> viewModel.resolveCloudConflict(api,preferCloud) }, onSyncNow = viewModel::requestLiveSync)
                            }
                            composable(BooknestRoutes.PET) {
                                PetScreen(
                                    uiState = uiState,
                                    onSetPosition = viewModel::setReadingPosition,
                                    onAddPages = viewModel::addPagesToBook,
                                    onRenamePet = viewModel::renamePet,
                                    onChooseEgg = viewModel::chooseEgg,
                                    onToggleAccessory = viewModel::toggleAccessory
                                )
                            }
                        }
                    }
                }
            }

            // A widget book tap opens this same progress entry used on Home, without FB2.
            if (widgetBookId != null && uiState.loaded) {
                val widgetBook = uiState.allVisibleBooks.firstOrNull { it.id == widgetBookId }
                if (widgetBook != null) {
                    AlertDialog(
                        onDismissRequest = { widgetBookId = null },
                        title = { Text(widgetBook.title, maxLines = 2) },
                        text = {
                            Column(Modifier.fillMaxWidth().heightIn(max = 470.dp)
                                .verticalScroll(rememberScrollState())) {
                                DailyBookReading(widgetBook, viewModel::addPagesToBook,
                                    viewModel::setReadingPosition)
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { widgetBookId = null }) {
                                Text("\u0413\u043e\u0442\u043e\u0432\u043e")
                            }
                        }
                    )
                } else {
                    LaunchedEffect(widgetBookId) { widgetBookId = null; navigateToLibrary() }
                }
            }

            // Shared reader: available from both the library and "Продолжить чтение" on Home.
            // Its progress writes go through the regular book flow observed by HomeScreen.
            val readingBook = uiState.allVisibleBooks.firstOrNull { it.id == readerBookId }
            if (readingBook != null) {
                Fb2ReaderDialog(
                    bookId = readingBook.id,
                    appDark = uiState.isDarkTheme,
                    phoneEditionPages = readingBook.totalFor("phone").coerceAtLeast(1),
                    einkEditionPages = readingBook.totalFor("reader").coerceAtLeast(1),
                    onDismiss = { readerBookId = null },
                    onCreditedPosition = { device, position ->
                        viewModel.recordFb2Page(readingBook.id, device, position)
                    }
                )
            }

            if (isEditorOpen) {
                BookEditorDialog(
                    existingBook = editingBook,
                    resolveCoverFile = viewModel::resolveCoverFile,
                    onImportCover = viewModel::importCoverFromGallery,
                    onDiscardUnsavedCover = viewModel::discardUnsavedCover,
                    onSave = viewModel::saveBook,
                    onDelete = viewModel::deleteBook,
                    onDismiss = viewModel::closeBookEditor,
                    onImportOnlineCover = viewModel::importOnlineCover,
                    onOpenFb2 = { id ->
                        viewModel.closeBookEditor()
                        readerBookId = id
                    },
                    onImportFb2 = { uri, existingId, startPosition, onReady ->
                        viewModel.importFb2(uri, context, existingId, startPosition, onReady)
                    }
                )
            }

            if (paletteOpen) {
                AlertDialog(onDismissRequest={paletteOpen=false},title={Text("Цвет оформления")},text={Column(Modifier.verticalScroll(rememberScrollState())) { (listOf("auto" to "По текущему питомцу")+PetCatalog.species.map { it.id to it.name }).forEach { (id,label) -> Row { RadioButton(palette==id,{palette=id; prefs.edit().putString("palette",id).apply(); paletteOpen=false}); Text(label,Modifier.padding(top=12.dp)) } } }},confirmButton={TextButton(onClick={paletteOpen=false}){Text("Закрыть")}})
            }
            if (isSettingsOpen) {

                SettingsDialog(
                    isDarkTheme = uiState.isDarkTheme,
                    onSetDarkTheme = viewModel::setDarkTheme,
                    onExportZip = viewModel::exportZip,
                    onImportZip = viewModel::importZip,
                    onExportJson = viewModel::exportJson,
                    onDismiss = viewModel::closeSettings,
                    onPalette = { viewModel.closeSettings(); paletteOpen=true },
                    childMode = childMode,
                    onChildModeChange = { enabled -> childMode=enabled; childPrefs.edit().putBoolean("enabled",enabled).apply() }
                )
            }
        }
    }
}
