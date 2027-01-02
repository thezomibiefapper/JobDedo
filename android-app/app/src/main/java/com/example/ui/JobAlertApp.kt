package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.data.cloud.attemptAutoSignIn
import com.example.data.cloud.confirmGoogleAccountForDeletion
import com.example.data.cloud.onGoogleSignInClicked
import com.example.data.cloud.signOutGoogle
import com.example.notify.IcsExporter
import com.example.ui.components.AiStrategistSheet
import com.example.ui.components.AskAiPickerSheet
import com.example.ui.components.BrandMarkDot
import com.example.ui.components.CommandSearchSheet
import com.example.ui.components.EligibilitySheet
import com.example.ui.components.ExamCycleForecastSheet
import com.example.ui.components.ExamPaperBackground
import com.example.ui.components.GoogleAccountBottomSheet
import com.example.ui.components.ReminderBottomSheet
import com.example.ui.components.SyllabusSheet
import com.example.ui.components.TopBarAccountPill
import com.example.ui.screens.BoardScreen
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.ExamHubScreen
import com.example.ui.screens.LoginPromptScreen
import com.example.ui.screens.NoticeDetailScreen
import com.example.ui.screens.OnboardingSetupScreen
import com.example.ui.screens.SourcesDeskScreen
import com.example.ui.screens.StudentToolsScreen
import com.example.ui.screens.WatchesScreen
import com.example.ui.theme.BodyFont
import com.example.ui.theme.BrandLogoFont
import com.example.ui.theme.ExamHallTheme
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont
import com.example.ui.viewmodel.JobAlertViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object BoardRoute
@Serializable data object CalendarRoute
@Serializable data object ToolsRoute
@Serializable data object WatchesRoute
@Serializable data class SourcesRoute(val initialTab: Int = 0)
@Serializable data class ExamHubRoute(val familyId: String)
@Serializable data class NoticeDetailRoute(val slug: String)

private data class TopLevelTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
    val route: Any
)

@Composable
fun JobAlertApp(
    viewModel: JobAlertViewModel,
    initialFamilyId: String? = null
) {
    val isNightMode by viewModel.isNightMode.collectAsStateWithLifecycle()
    val deadlines by viewModel.deadlines.collectAsStateWithLifecycle()
    val recentNotices by viewModel.recentNotices.collectAsStateWithLifecycle()
    val families by viewModel.families.collectAsStateWithLifecycle()
    val sources by viewModel.sources.collectAsStateWithLifecycle()
    val watches by viewModel.watches.collectAsStateWithLifecycle()
    val reviewQueue by viewModel.reviewQueue.collectAsStateWithLifecycle()
    val tickerItems by viewModel.tickerItems.collectAsStateWithLifecycle()
    val lastScanLabel by viewModel.lastScanLabel.collectAsStateWithLifecycle()
    val remoteCatalogUrl by viewModel.remoteCatalogUrl.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedSector by viewModel.selectedSector.collectAsStateWithLifecycle()
    val selectedStateCode by viewModel.selectedStateCode.collectAsStateWithLifecycle()
    val selectedQualification by viewModel.selectedQualification.collectAsStateWithLifecycle()
    val selectedApplicationMode by viewModel.selectedApplicationMode.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val scanProgressMessage by viewModel.scanProgressMessage.collectAsStateWithLifecycle()
    val reminderRequest by viewModel.reminderRequest.collectAsStateWithLifecycle()
    val isSearchOpen by viewModel.isSearchOpen.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()

    val studentProfile by viewModel.studentProfile.collectAsStateWithLifecycle()
    val completedSyllabusUnits by viewModel.completedSyllabusUnits.collectAsStateWithLifecycle()
    val isOperatorMode by viewModel.isOperatorMode.collectAsStateWithLifecycle()
    val hasCompletedOnboarding by viewModel.hasCompletedOnboarding.collectAsStateWithLifecycle()
    val hasSkippedLoginPrompt by viewModel.hasSkippedLoginPrompt.collectAsStateWithLifecycle()
    val primaryTargetFamilyId by viewModel.primaryTargetFamilyId.collectAsStateWithLifecycle()
    val studiedDomains by viewModel.studiedDomains.collectAsStateWithLifecycle()
    val aiBriefState by viewModel.aiBriefState.collectAsStateWithLifecycle()
    val cycleForecastState by viewModel.cycleForecastState.collectAsStateWithLifecycle()
    val eligibleOnly by viewModel.eligibleOnly.collectAsStateWithLifecycle()
    val eligibilitySheetTarget by viewModel.eligibilitySheetTarget.collectAsStateWithLifecycle()
    val syllabusSheetTarget by viewModel.syllabusSheetTarget.collectAsStateWithLifecycle()
    val isAccountSheetOpen by viewModel.isAccountSheetOpen.collectAsStateWithLifecycle()
    val pendingBookmarkRequest by viewModel.pendingBookmarkRequest.collectAsStateWithLifecycle()
    val isSigningIn by viewModel.isSigningIn.collectAsStateWithLifecycle()
    val ownerWebhookUrl by viewModel.ownerWebhookUrl.collectAsStateWithLifecycle()
    val ownerSheetEnabled by viewModel.ownerSheetEnabled.collectAsStateWithLifecycle()
    val registeredUsers by viewModel.registeredUsers.collectAsStateWithLifecycle()
    val isLoadingOwnerUsers by viewModel.isLoadingOwnerUsers.collectAsStateWithLifecycle()
    val isTestingSheet by viewModel.isTestingSheet.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Firebase Auth state observer (strictly optional - app runs local-first when signed out)
    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }
    var loginPromptError by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    // Silent sign-in only for returning previously-authorized accounts (never blocks local browsing)
    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            onUnauthenticated = { /* stay cleanly in local-only mode */ },
            scope = scope
        )
    }

    // Gate Firestore sync strictly on signed-in Google user UID
    LaunchedEffect(currentUser?.uid) {
        val user = currentUser
        if (user != null) {
            viewModel.onUserSignedIn(
                uid = user.uid,
                email = user.email,
                displayName = user.displayName,
                photoUrl = user.photoUrl?.toString()
            )
        } else {
            viewModel.onUserSignedOut()
        }
    }

    fun launchGoogleSignIn() {
        loginPromptError = null
        viewModel.setAuthError(null)
        viewModel.setSigningIn(true)
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                viewModel.setSigningIn(false)
                loginPromptError = null
                viewModel.setAuthError(null)
                currentUser = Firebase.auth.currentUser
                viewModel.showToast("Signed in with Google · Cloud Sync active")
            },
            onAuthError = { err ->
                viewModel.setSigningIn(false)
                loginPromptError = err
                viewModel.setAuthError(err)
                viewModel.showToast(err)
            },
            onAuthCancelled = {
                viewModel.setSigningIn(false)
            },
            scope = scope
        )
    }

    fun launchGoogleSignOut() {
        signOutGoogle(
            credentialManager = credentialManager,
            scope = scope,
            onSignOutComplete = {
                currentUser = null
                viewModel.showToast("Signed out · local reminders remain active")
            }
        )
    }

    // Show transient toast messages
    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeToast()
        }
    }

    val navController = rememberNavController()
    var askAiPickerOpen by remember { mutableStateOf(false) }

    // Deep-link from notification tap to Exam Hub
    LaunchedEffect(initialFamilyId) {
        if (!initialFamilyId.isNullOrBlank()) {
            navController.navigate(ExamHubRoute(initialFamilyId))
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val tabs = remember {
        listOf(
            TopLevelTab("Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_tab_board", BoardRoute),
            TopLevelTab("News", Icons.Filled.RssFeed, Icons.Outlined.RssFeed, "nav_tab_news", SourcesRoute(initialTab = 0)),
            TopLevelTab("Calendar", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth, "nav_tab_calendar", CalendarRoute),
            TopLevelTab("Tools", Icons.Filled.Balance, Icons.Outlined.Balance, "nav_tab_tools", ToolsRoute),
            TopLevelTab("Saved", Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder, "nav_tab_watches", WatchesRoute)
        )
    }

    val activeWatchCount = remember(watches) { watches.count { it.active } }
    val savedNoticeIds = remember(watches) {
        watches.filter { it.active && !it.noticeId.isNullOrBlank() }.mapNotNull { it.noticeId }.toSet()
    }
    val savedFamilyIds = remember(watches) {
        watches.filter { it.active }.map { it.familyId }.toSet()
    }

    fun navigateTopTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    ExamHallTheme(nightMode = isNightMode) {
        val colors = LocalExamHallColors.current

        if (hasSkippedLoginPrompt == null || hasCompletedOnboarding == null) {
            // Brief DataStore resolution frame on matching Exam Hall canvas (zero flicker)
            Box(modifier = Modifier.fillMaxSize().background(colors.paper))
            return@ExamHallTheme
        }

        if (currentUser == null && hasSkippedLoginPrompt == false) {
            LoginPromptScreen(
                isSigningIn = isSigningIn,
                authError = loginPromptError,
                onSignInWithGoogle = ::launchGoogleSignIn,
                onSkip = {
                    loginPromptError = null
                    viewModel.skipLoginPrompt()
                }
            )
            return@ExamHallTheme
        }

        if (hasCompletedOnboarding == false) {
            OnboardingSetupScreen(
                deadlines = deadlines,
                families = families,
                onComplete = { profile -> viewModel.completeOnboarding(profile) },
                onSkip = { viewModel.skipOnboarding() }
            )
            return@ExamHallTheme
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = colors.paper,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    ExamHallTopBar(
                        isNightMode = isNightMode,
                        cloudSyncState = cloudSyncState,
                        onBrandClick = { navigateTopTab(BoardRoute) },
                        onAccountClick = { viewModel.openAccountSheet() },
                        onSearchClick = { viewModel.openSearch() },
                        onToggleNightMode = { viewModel.toggleNightMode() }
                    )
                },
                bottomBar = {
                    if (!useNavRail) {
                        Surface(
                            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                            color = colors.paperElevated,
                            shadowElevation = if (colors.isNight) 0.dp else 10.dp,
                            tonalElevation = 0.dp,
                            border = BorderStroke(1.dp, colors.rule),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceAround,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                tabs.forEach { tab ->
                                    val selected = when (tab.route) {
                                        is BoardRoute -> currentDestination?.hasRoute<BoardRoute>() == true
                                        is SourcesRoute -> currentDestination?.hasRoute<SourcesRoute>() == true
                                        is CalendarRoute -> currentDestination?.hasRoute<CalendarRoute>() == true
                                        is ToolsRoute -> currentDestination?.hasRoute<ToolsRoute>() == true
                                        is WatchesRoute -> currentDestination?.hasRoute<WatchesRoute>() == true
                                        else -> false
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 52.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { navigateTopTab(tab.route) }
                                            .testTag(tab.testTag)
                                            .padding(vertical = 4.dp)
                                    ) {
                                        if (tab.route is WatchesRoute && activeWatchCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(
                                                        containerColor = colors.omr,
                                                        contentColor = Color.White
                                                    ) {
                                                        Text("$activeWatchCount", fontFamily = MonoFont, fontSize = 9.5.sp)
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label,
                                                    tint = if (selected) colors.omr else colors.inkSoft,
                                                    modifier = Modifier.size(23.dp)
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                                tint = if (selected) colors.omr else colors.inkSoft,
                                                modifier = Modifier.size(23.dp)
                                            )
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            text = tab.label,
                                            fontFamily = BodyFont,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) colors.omr else colors.inkSoft
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Box(
                                            modifier = Modifier
                                                .width(34.dp)
                                                .height(2.5.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(if (selected) colors.omr else Color.Transparent)
                                        )
                                    }
                                }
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
                    if (useNavRail) {
                        NavigationRail(
                            containerColor = colors.paperElevated,
                            contentColor = colors.ink,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Spacer(Modifier.height(12.dp))
                            tabs.forEach { tab ->
                                val selected = when (tab.route) {
                                    is BoardRoute -> currentDestination?.hasRoute<BoardRoute>() == true
                                    is SourcesRoute -> currentDestination?.hasRoute<SourcesRoute>() == true
                                    is CalendarRoute -> currentDestination?.hasRoute<CalendarRoute>() == true
                                    is ToolsRoute -> currentDestination?.hasRoute<ToolsRoute>() == true
                                    is WatchesRoute -> currentDestination?.hasRoute<WatchesRoute>() == true
                                    else -> false
                                }
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopTab(tab.route) },
                                    modifier = Modifier.testTag(tab.testTag),
                                    icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = tab.label) },
                                    label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = colors.omr,
                                        selectedTextColor = colors.omr,
                                        indicatorColor = colors.omr.copy(alpha = 0.12f),
                                        unselectedIconColor = colors.inkSoft,
                                        unselectedTextColor = colors.inkSoft
                                    )
                                )
                            }
                        }
                        VerticalDivider(
                            thickness = 1.5.dp,
                            color = if (colors.isNight) colors.ruleStrong else colors.ink
                        )
                    }

                    ExamPaperBackground(modifier = Modifier.weight(1f)) {
                        NavHost(
                            navController = navController,
                            startDestination = BoardRoute,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable<BoardRoute> {
                                BoardScreen(
                                    deadlines = deadlines,
                                    recentNotices = recentNotices,
                                    families = families,
                                    tickerItems = tickerItems,
                                    selectedCategory = selectedCategory,
                                    selectedSector = selectedSector,
                                    selectedStateCode = selectedStateCode,
                                    selectedQualification = selectedQualification,
                                    selectedApplicationMode = selectedApplicationMode,
                                    studentProfile = studentProfile,
                                    primaryTargetFamilyId = primaryTargetFamilyId,
                                    savedNoticeIds = savedNoticeIds,
                                    savedFamilyIds = savedFamilyIds,
                                    eligibleOnly = eligibleOnly,
                                    isScanning = isScanning,
                                    scanProgressMessage = scanProgressMessage,
                                    onSelectCategory = { viewModel.setCategory(it) },
                                    onSelectSector = { viewModel.setSector(it) },
                                    onSelectStateCode = { viewModel.setStateCode(it) },
                                    onSelectQualification = { viewModel.setQualification(it) },
                                    onSelectApplicationMode = { viewModel.setApplicationMode(it) },
                                    onResetFilters = { viewModel.resetBoardFilters() },
                                    onToggleEligibleOnly = { viewModel.toggleEligibleOnly() },
                                    onToggleBookmark = { row -> viewModel.toggleBookmark(row) },
                                    onOpenTools = { navigateTopTab(ToolsRoute) },
                                    onOpenAskAi = { askAiPickerOpen = true },
                                    onOpenNewsFeed = { navigateTopTab(SourcesRoute(initialTab = 0)) },
                                    onRunLiveScan = { viewModel.runLiveFeedScan() },
                                    onOpenSearch = { viewModel.openSearch() },
                                    onOpenFamily = { famId -> navController.navigate(ExamHubRoute(famId)) },
                                    onOpenNotice = { slug -> navController.navigate(NoticeDetailRoute(slug)) },
                                    onOpenReminderSheet = { req -> viewModel.openReminderSheet(req) },
                                    onOpenEligibilitySheet = { target -> viewModel.openEligibilitySheet(target) },
                                    onOpenSyllabusSheet = { target -> viewModel.openSyllabusSheet(target) }
                                )
                            }

                            composable<CalendarRoute> {
                                CalendarScreen(
                                    deadlines = deadlines,
                                    watches = watches,
                                    studentProfile = studentProfile,
                                    isSignedIn = cloudSyncState.isSignedIn,
                                    isSigningIn = isSigningIn,
                                    onSignInWithGoogle = ::launchGoogleSignIn,
                                    onToggleBookmark = { row -> viewModel.toggleBookmark(row) },
                                    onOpenNotice = { slug -> navController.navigate(NoticeDetailRoute(slug)) },
                                    onOpenReminderSheet = { req -> viewModel.openReminderSheet(req) },
                                    onOpenEligibilityTab = { navigateTopTab(ToolsRoute) },
                                    onToast = { viewModel.showToast(it) }
                                )
                            }

                            composable<ToolsRoute> {
                                StudentToolsScreen(
                                    profile = studentProfile,
                                    deadlines = deadlines,
                                    families = families,
                                    primaryTargetFamilyId = primaryTargetFamilyId,
                                    studiedDomains = studiedDomains,
                                    savedFamilyIds = savedFamilyIds,
                                    onToggleStudiedDomain = { viewModel.toggleStudiedDomain(it) },
                                    onApplyExamPreset = { viewModel.applyExamPresetToStudied(it) },
                                    onClearStudied = { viewModel.clearStudiedDomains() },
                                    onSelectTargetFamily = { viewModel.setPrimaryTargetFamilyId(it) },
                                    onOpenFamily = { famId -> navController.navigate(ExamHubRoute(famId)) },
                                    onOpenNotice = { slug -> navController.navigate(NoticeDetailRoute(slug)) },
                                    onToggleBookmark = { req -> viewModel.toggleBookmark(req) },
                                    onOpenReminderSheet = { req -> viewModel.openReminderSheet(req) },
                                    onSaveProfile = { viewModel.saveStudentProfile(it) },
                                    onOpenAskAi = { askAiPickerOpen = true }
                                )
                            }

                            composable<WatchesRoute> {
                                WatchesScreen(
                                    watches = watches,
                                    cloudSyncState = cloudSyncState,
                                    isSigningIn = isSigningIn,
                                    onSignInWithGoogle = ::launchGoogleSignIn,
                                    onSignOutGoogle = ::launchGoogleSignOut,
                                    onOpenAccountSheet = { viewModel.openAccountSheet() },
                                    onSyncCloudNow = { viewModel.syncCloudNow() },
                                    onToggleWatchActive = { viewModel.toggleWatchActive(it) },
                                    onDeleteWatch = { viewModel.deleteWatch(it) },
                                    onPreviewNotification = { viewModel.sendPreviewNotification(it) },
                                    onOpenFamily = { famId ->
                                        if (famId.startsWith("custom:")) {
                                            val label = watches.firstOrNull { it.familyId == famId }?.noticeTitle
                                                ?.substringBefore(" (Expected Release)")
                                                ?: famId.removePrefix("custom:").replace("-", " ").uppercase()
                                            viewModel.openCycleForecastForFamily(famId, label, "India Exam", false)
                                        } else {
                                            navController.navigate(ExamHubRoute(famId))
                                        }
                                    },
                                    onOpenCalendar = { navigateTopTab(CalendarRoute) },
                                    onOpenBoard = { navigateTopTab(BoardRoute) }
                                )
                            }

                            composable<SourcesRoute> { backEntry ->
                                val args = backEntry.toRoute<SourcesRoute>()
                                SourcesDeskScreen(
                                    initialTab = args.initialTab,
                                    isOperatorMode = isOperatorMode,
                                    sources = sources,
                                    reviewQueue = reviewQueue,
                                    recentNotices = recentNotices,
                                    families = families,
                                    isScanning = isScanning,
                                    scanProgressMessage = scanProgressMessage,
                                    lastScanLabel = lastScanLabel,
                                    remoteCatalogUrl = remoteCatalogUrl,
                                    onSaveRemoteCatalogUrl = { viewModel.saveRemoteCatalogUrl(it) },
                                    onRunLiveScan = { viewModel.runLiveFeedScan() },
                                    onOpenNotice = { slug -> navController.navigate(NoticeDetailRoute(slug)) },
                                    onApproveNotice = { id, fam, url -> viewModel.approveNotice(id, fam, url) },
                                    onEditNoticeDate = { id, dt, st, cf -> viewModel.editNoticeDate(id, dt, st, cf) },
                                    onCancelNotice = { viewModel.cancelNotice(it) },
                                    onRejectNotice = { viewModel.rejectNotice(it) },
                                    onMergeDuplicate = { dup, tgt -> viewModel.mergeDuplicate(dup, tgt) },
                                    onAddManualNotice = { fam, title, kind, url, sum, st, dt ->
                                        viewModel.addManualOfficialNotice(fam, title, kind, url, sum, st, dt)
                                    }
                                )
                            }

                            composable<ExamHubRoute> { backEntry ->
                                val args = backEntry.toRoute<ExamHubRoute>()
                                val hubFlow = remember(args.familyId) { viewModel.observeExamHub(args.familyId) }
                                val hub by hubFlow.collectAsStateWithLifecycle(initialValue = null)
                                ExamHubScreen(
                                    hub = hub,
                                    deadlines = deadlines,
                                    families = families,
                                    studentProfile = studentProfile,
                                    studiedDomains = studiedDomains,
                                    onBack = { navController.popBackStack() },
                                    onOpenNotice = { slug -> navController.navigate(NoticeDetailRoute(slug)) },
                                    onOpenRelatedFamily = { famId -> navController.navigate(ExamHubRoute(famId)) },
                                    onOpenReminderSheet = { req -> viewModel.openReminderSheet(req) },
                                    onOpenEligibilitySheet = { target -> viewModel.openEligibilitySheet(target) },
                                    onOpenSyllabusSheet = { target -> viewModel.openSyllabusSheet(target) },
                                    onOpenAiStrategist = { req -> viewModel.openAiStrategist(req) },
                                    onOpenCycleForecast = { req -> viewModel.openCycleForecast(req) },
                                    onToast = { viewModel.showToast(it) }
                                )
                            }

                            composable<NoticeDetailRoute> { backEntry ->
                                val args = backEntry.toRoute<NoticeDetailRoute>()
                                val detailFlow = remember(args.slug) { viewModel.observeNoticeDetail(args.slug) }
                                val detail by detailFlow.collectAsStateWithLifecycle(initialValue = null)
                                NoticeDetailScreen(
                                    detail = detail,
                                    deadlines = deadlines,
                                    families = families,
                                    studentProfile = studentProfile,
                                    studiedDomains = studiedDomains,
                                    onBack = { navController.popBackStack() },
                                    onOpenFamily = { famId -> navController.navigate(ExamHubRoute(famId)) },
                                    onToggleBookmark = { req -> viewModel.toggleBookmark(req) },
                                    onOpenReminderSheet = { req -> viewModel.openReminderSheet(req) },
                                    onOpenEligibilitySheet = { target -> viewModel.openEligibilitySheet(target) },
                                    onOpenSyllabusSheet = { target -> viewModel.openSyllabusSheet(target) },
                                    onOpenAiStrategist = { req -> viewModel.openAiStrategist(req) },
                                    onToast = { viewModel.showToast(it) }
                                )
                            }
                        }
                    }
                }
            }

            // Global OMR Reminder Bottom Sheet
            reminderRequest?.let { req ->
                ReminderBottomSheet(
                    request = req,
                    isSignedIn = cloudSyncState.isSignedIn,
                    onDismiss = { viewModel.dismissReminderSheet() },
                    onConfirm = { daysBefore, notifyNew, onSaved ->
                        viewModel.saveReminderWatch(req, daysBefore, notifyNew, onSaved)
                    }
                )
            }

            // Global Eligibility Checker Bottom Sheet
            eligibilitySheetTarget?.let { target ->
                EligibilitySheet(
                    target = target,
                    profile = studentProfile,
                    onSaveProfile = { viewModel.saveStudentProfile(it) },
                    onOpenSyllabus = {
                        viewModel.dismissEligibilitySheet()
                        viewModel.openSyllabusSheet(target)
                    },
                    onDismiss = { viewModel.dismissEligibilitySheet() }
                )
            }

            // Global Interactive Syllabus Progress Bottom Sheet
            syllabusSheetTarget?.let { target ->
                SyllabusSheet(
                    target = target,
                    completedUnits = completedSyllabusUnits,
                    onToggleUnit = { viewModel.toggleSyllabusUnit(it) },
                    onOpenEligibility = {
                        viewModel.dismissSyllabusSheet()
                        viewModel.openEligibilitySheet(target)
                    },
                    onDismiss = { viewModel.dismissSyllabusSheet() }
                )
            }

            // Global Ask AI Exam Picker Sheet (1-tap Gemini Strategist & Cycle Forecast)
            if (askAiPickerOpen) {
                AskAiPickerSheet(
                    families = families,
                    deadlines = deadlines,
                    onRunStrategist = { req -> viewModel.openAiStrategist(req) },
                    onRunCycleForecast = { req -> viewModel.openCycleForecast(req) },
                    onDismiss = { askAiPickerOpen = false }
                )
            }

            // Global Free Spark-Plan Gemini AI Exam Strategist Sheet
            AiStrategistSheet(
                state = aiBriefState,
                onRetry = { req, force -> viewModel.openAiStrategist(req, forceRefresh = force) },
                onDismiss = { viewModel.dismissAiStrategist() }
            )

            // Global AI Notification Cycle Forecast & 1-Month Pre-Release Alert Sheet
            ExamCycleForecastSheet(
                state = cycleForecastState,
                onRetry = { req, force -> viewModel.openCycleForecast(req, forceRefresh = force) },
                onSchedulePreAlert = { forecast, daysBefore, onSaved ->
                    viewModel.saveCycleForecastAlert(forecast, daysBefore, onSaved)
                },
                onOpenExamHub = { famId -> navController.navigate(ExamHubRoute(famId)) },
                onDismiss = { viewModel.dismissCycleForecast() }
            )

            // Global ⌘K Command Search Sheet
            if (isSearchOpen) {
                CommandSearchSheet(
                    families = families,
                    notices = recentNotices,
                    deadlines = deadlines,
                    sources = sources,
                    isNightMode = isNightMode,
                    onDismiss = { viewModel.closeSearch() },
                    onOpenFamily = { famId -> navController.navigate(ExamHubRoute(famId)) },
                    onOpenNotice = { slug -> navController.navigate(NoticeDetailRoute(slug)) },
                    onOpenCycleForecast = { famId, examName, orgAbbr, hasLive ->
                        viewModel.openCycleForecastForFamily(famId, examName, orgAbbr, hasLive)
                    },
                    onRunLiveScan = { viewModel.runLiveFeedScan() },
                    onOpenVerificationDesk = { navController.navigate(SourcesRoute(initialTab = 1)) },
                    onExportCalendarIcs = {
                        val ok = IcsExporter.shareIcsFile(
                            context = context,
                            fileName = "jobdedo_all_deadlines.ics",
                            calendarName = "JobDedo India Exam Deadlines",
                            deadlines = deadlines
                        )
                        if (!ok) viewModel.showToast("Could not export .ics calendar")
                    },
                    onToggleNightMode = { viewModel.toggleNightMode() }
                )
            }

            // Global Upgraded Google Account & Owner Google Sheet Sync Sheet
            if (isAccountSheetOpen) {
                GoogleAccountBottomSheet(
                    cloudSyncState = cloudSyncState,
                    isSigningIn = isSigningIn,
                    savedExamCount = activeWatchCount,
                    pendingBookmarkTitle = pendingBookmarkRequest?.title,
                    ownerWebhookUrl = ownerWebhookUrl,
                    ownerSheetEnabled = ownerSheetEnabled,
                    registeredUsers = registeredUsers,
                    isLoadingOwnerUsers = isLoadingOwnerUsers,
                    isTestingSheet = isTestingSheet,
                    onSignInWithGoogle = ::launchGoogleSignIn,
                    onContinueGuestBookmark = if (pendingBookmarkRequest != null) {
                        { viewModel.completePendingBookmarkAsGuest() }
                    } else {
                        null
                    },
                    onSignOutGoogle = ::launchGoogleSignOut,
                    onDeleteAccount = {
                        confirmGoogleAccountForDeletion(
                            context = context,
                            credentialManager = credentialManager,
                            scope = scope,
                            onError = { msg -> viewModel.showToast(msg) },
                            onConfirmed = {
                                viewModel.deleteCloudAccountAndData { deleted ->
                                    if (deleted) {
                                        scope.launch {
                                            runCatching {
                                                credentialManager.clearCredentialState(
                                                    androidx.credentials.ClearCredentialStateRequest()
                                                )
                                            }
                                            currentUser = null
                                        }
                                    }
                                }
                            }
                        )
                    },
                    onSyncWatchesNow = { viewModel.syncCloudNow() },
                    onRefreshOwnerUsers = { viewModel.refreshOwnerUsersAndSheetConfig() },
                    onSaveAndTestSheetWebhook = { url -> viewModel.saveAndTestSheetWebhook(url) },
                    onBackfillAllUsersToSheet = { viewModel.backfillAllUsersToSheet() },
                    onToast = { viewModel.showToast(it) },
                    onDismiss = { viewModel.closeAccountSheet() }
                )
            }
        }
    }
}

@Composable
private fun ExamHallTopBar(
    isNightMode: Boolean,
    cloudSyncState: com.example.ui.viewmodel.CloudSyncUiState,
    onBrandClick: () -> Unit,
    onAccountClick: () -> Unit,
    onSearchClick: () -> Unit,
    onToggleNightMode: () -> Unit
) {
    val colors = LocalExamHallColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.paperElevated)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clickable(onClick = onBrandClick)
                    .padding(vertical = 2.dp, horizontal = 2.dp)
            ) {
                BrandMarkDot(size = 34.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = colors.ink)) {
                            append("Job")
                        }
                        withStyle(SpanStyle(color = colors.omr)) {
                            append("Dedo")
                        }
                    },
                    fontFamily = BrandLogoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 26.sp,
                    letterSpacing = (-0.1).sp,
                    maxLines = 1
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = onSearchClick,
                    modifier = Modifier.testTag("topbar_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = stringResource(R.string.cd_search),
                        tint = colors.ink
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(18.dp)
                        .background(colors.rule)
                )

                IconButton(
                    onClick = onToggleNightMode,
                    modifier = Modifier.testTag("topbar_theme_toggle")
                ) {
                    Icon(
                        imageVector = if (isNightMode) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                        contentDescription = stringResource(R.string.cd_theme_toggle),
                        tint = if (isNightMode) colors.highlighter else colors.ink
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(18.dp)
                        .background(colors.rule)
                )

                TopBarAccountPill(
                    cloudSyncState = cloudSyncState,
                    onClick = onAccountClick,
                    modifier = Modifier.testTag("topbar_account_pill")
                )
            }
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = colors.rule
        )
    }
}
