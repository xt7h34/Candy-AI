package com.candyai

import android.content.Context
import android.graphics.Color as AndroidColor
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    // a conversation the ask panel handed over ("open the full chat")
    private var pendingConv by mutableStateOf<String?>(null)
    // the home-screen widget asks for SugarNote: "list" or "new"
    private var pendingSugar by mutableStateOf<String?>(null)
    // an artifact card was tapped (in the edge panel, say): open it
    private var pendingArtifact by mutableStateOf<String?>(null)
    private var pendingJar by mutableStateOf<String?>(null)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Lang.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Store.init(applicationContext)
        Seen.init()
        ThemeMode.load()
        Favs.load()
        // not after a restart (language change): the intent still carries the old request
        if (savedInstanceState == null) pendingConv = intent?.getStringExtra("open_conv")
        if (savedInstanceState == null) ShareInbox.fromIntent(intent)
        if (savedInstanceState == null) Incoming.fromIntent(intent)
        if (savedInstanceState == null) Quick.fromIntent(this, intent)
        if (savedInstanceState == null) FriendInbox.fromIntent(intent)
        if (savedInstanceState == null) OAuthInbox.fromIntent(this, intent)
        if (savedInstanceState == null) pendingSugar = intent?.getStringExtra("open_sugar")
        if (savedInstanceState == null) pendingArtifact = intent?.getStringExtra("open_artifact")
        if (savedInstanceState == null) pendingJar = intent?.getStringExtra("open_jar")
        if (savedInstanceState == null) Deeplink.target = intent?.getStringExtra("open_target")
        setContent {
            val dark = rememberDark()
            // the bars' icons follow the app's theme, which can differ from the phone's
            SideEffect {
                val bars = if (dark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            CandyTheme(dark) {
                // right-to-left for Arabic, left-to-right for English
                CompositionLocalProvider(LocalLayoutDirection provides Lang.direction(this@MainActivity)) {
                    // asks GitHub for a newer release (about once a day) and offers to install it
                    UpdatePrompt()
                    var loggedIn by remember { mutableStateOf(Store.loginDone) }
                    // signed out, or the server ended the session: back to the login screen
                    LaunchedEffect(Session.ended) {
                        if (Session.ended) {
                            loggedIn = false
                            Session.ended = false
                        }
                    }
                    if (loggedIn) {
                        CandyApp(pendingConv, { pendingConv = null }, pendingSugar, { pendingSugar = null }, pendingArtifact, { pendingArtifact = null }, pendingJar) { pendingJar = null }
                        ProfileGate()
                        ShareReceiver(onOpenChat = { pendingConv = it }, onOpenWork = { kind, id -> if (kind == "jar") pendingJar = id else pendingArtifact = id })
                        FriendReceiver()
                    } else {
                        val scope = rememberCoroutineScope()
                        var googleBusy by remember { mutableStateOf(false) }
                        var googleError by remember { mutableStateOf<String?>(null) }
                        LoginScreen(
                            onGuest = {
                                Store.loginDone = true
                                loggedIn = true
                            },
                            onGoogle = {
                                googleBusy = true
                                googleError = null
                                scope.launch {
                                    try {
                                        Api.googleLogin(GoogleAuth.idToken(this@MainActivity))
                                        Store.loginDone = true
                                        loggedIn = true
                                    } catch (e: GoogleCancelled) {
                                        // closed the sheet: nothing to say
                                    } catch (e: Exception) {
                                        googleError = if (e is ApiException || e is java.io.IOException) errorMessage(this@MainActivity, e)
                                        else getString(R.string.login_google_fail)
                                    } finally {
                                        googleBusy = false
                                    }
                                }
                            },
                            googleBusy = googleBusy,
                            googleError = googleError,
                        )
                    }
                }
            }
        }
    }

    // every touch counts: Candy gets bored when nobody touches the screen
    override fun onStart() {
        super.onStart()
        WakeService.ensure(this)
        CandyOverlay.activityStarted()
        CandyOverlay.ensure(this)   // she comes back after the permission screen, or after the phone restarted the app
    }

    override fun onStop() {
        CandyOverlay.activityStopped()
        super.onStop()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        CandyIdle.touched()
        return super.dispatchTouchEvent(ev)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra("open_conv")?.let { pendingConv = it }
        ShareInbox.fromIntent(intent)
        Incoming.fromIntent(intent)
        Quick.fromIntent(this, intent)
        FriendInbox.fromIntent(intent)
        OAuthInbox.fromIntent(this, intent)
        intent.getStringExtra("open_sugar")?.let { pendingSugar = it }
        intent.getStringExtra("open_artifact")?.let { pendingArtifact = it }
        intent.getStringExtra("open_jar")?.let { pendingJar = it }
        intent.getStringExtra("open_target")?.let { Deeplink.target = it }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CandyApp(pendingConv: String? = null, onPendingHandled: () -> Unit = {}, pendingSugar: String? = null, onSugarHandled: () -> Unit = {}, pendingArtifact: String? = null, onArtifactHandled: () -> Unit = {}, pendingJar: String? = null, onJarHandled: () -> Unit = {}) {
    val c = LocalCandy.current
    val scope = rememberCoroutineScope()
    val appDir = LocalLayoutDirection.current
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    // the chat always starts on a fresh conversation; picking one in the drawer re-creates the chat screen with it
    // saved across a restart, so changing the language in the settings brings you back to the same chat and the same page
    var startId by rememberSaveable { mutableStateOf<String?>(null) }
    var startProject by rememberSaveable { mutableStateOf<String?>(null) }
    var projectsOpen by rememberSaveable { mutableStateOf(false) }
    var startNotebook by rememberSaveable { mutableStateOf<String?>(null) }
    var notellaOpen by rememberSaveable { mutableStateOf(false) }
    var sugarOpen by rememberSaveable { mutableStateOf(false) }
    var libraryOpen by rememberSaveable { mutableStateOf(false) }
    var tasksOpen by rememberSaveable { mutableStateOf(false) }
    var skillsOpen by rememberSaveable { mutableStateOf(false) }
    var sugarNew by remember { mutableStateOf(false) }
    var artifactsOpen by rememberSaveable { mutableStateOf(false) }
    var viewArtifact by rememberSaveable { mutableStateOf<String?>(null) }
    // a capsule card asked to open a tool
    LaunchedEffect(WorkOpen.request) { WorkOpen.request?.let { viewArtifact = it; artifactsOpen = false; WorkOpen.request = null } }
    var artifactsKey by remember { mutableIntStateOf(0) }
    var jarsOpen by rememberSaveable { mutableStateOf(false) }
    var viewJar by rememberSaveable { mutableStateOf<String?>(null) }
    var jarsKey by remember { mutableIntStateOf(0) }
    var activeId by rememberSaveable { mutableStateOf<String?>(null) }
    var chatKey by remember { mutableIntStateOf(0) }
    var listKey by remember { mutableIntStateOf(0) }
    var memoryOpen by remember { mutableStateOf(false) }
    var outfitOpen by remember { mutableStateOf(false) }
    var accountOpen by remember { mutableStateOf(false) }
    var friendsOpen by remember { mutableStateOf(false) }
    var statusOpen by remember { mutableStateOf(false) }
    var rulesOpen by remember { mutableStateOf(false) }
    var favsOpen by remember { mutableStateOf(false) }
    var tourOpen by remember { mutableStateOf(false) }
    // a new person learns by doing, on the real screens
    LaunchedEffect(Unit) { if (!Store.tourDone) Coach.start() }
    // the exam maker: which notebook to start from (null = its home)
    var studyOpen by remember { mutableStateOf(false) }
    var studyNotebook by remember { mutableStateOf<String?>(null) }
    var studyModule by remember { mutableStateOf<String?>(null) }
    var weekOpen by remember { mutableStateOf(false) }
    var goalsTick by remember { mutableStateOf(0) }
    // the long guide: which chapter to start in (null = the index)
    var guideOpen by remember { mutableStateOf(false) }
    var guideStart by remember { mutableStateOf<String?>(null) }
    // the first launch shows the short tour; the settings show all of it
    var tourFull by remember { mutableStateOf(false) }
    // a page of the settings to open straight away (from a "try it" button of the tour)
    var settingsStart by remember { mutableStateOf("") }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var side by remember { mutableStateOf(Store.drawerSide) }
    var sendSide by remember { mutableStateOf(Store.sendSide) }

    fun openChat(id: String?, project: String? = null, notebook: String? = null, unlocked: Boolean = false) {
        if (id != null && !unlocked && ChatLock.locked(id)) {
            ChatLock.ask { openChat(id, project, notebook, true) }
            return
        }
        startProject = project
        startNotebook = notebook
        projectsOpen = false
        notellaOpen = false
        sugarOpen = false
        libraryOpen = false
        tasksOpen = false
        skillsOpen = false
        artifactsOpen = false
        viewArtifact = null
        jarsOpen = false
        viewJar = null
        favsOpen = false
        startId = id
        activeId = id
        chatKey++
        scope.launch { drawerState.close() }
    }

    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    LaunchedEffect(Unit) {
        try { TaskAlerts.sync(appContext, Api.tasks()) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { }
    }

    LaunchedEffect(pendingConv) {
        if (pendingConv != null) {
            openChat(pendingConv)
            onPendingHandled()
        }
    }

    LaunchedEffect(pendingSugar) {
        if (pendingSugar != null) {
            sugarNew = pendingSugar == "new"
            sugarOpen = true
            onSugarHandled()
        }
    }

    LaunchedEffect(pendingArtifact) {
        if (pendingArtifact != null) {
            viewArtifact = pendingArtifact
            onArtifactHandled()
        }
    }

    LaunchedEffect(pendingJar) {
        if (pendingJar != null) {
            viewJar = pendingJar
            onJarHandled()
        }
    }

    // back closes the drawer first; with nothing open it leaves the app
    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }

    // where a "try it" button of the tour or the guide leads
    val openTarget: (String) -> Unit = { k ->
        when (k) {
            "memory" -> memoryOpen = true
            "friends" -> friendsOpen = true
            "projects" -> projectsOpen = true
            "notella" -> notellaOpen = true
            "study" -> { studyNotebook = null; studyModule = null; studyOpen = true }
            "plan" -> { studyNotebook = null; studyModule = "plan"; studyOpen = true }
            "week" -> weekOpen = true
            "sugar" -> { sugarNew = false; sugarOpen = true }
            "account", "look", "candy", "chat", "voice", "capsule", "phone", "app" -> { settingsStart = k; settingsOpen = true }
        }
    }
    // a tap from outside the app (the study widget): open where it asked
    LaunchedEffect(Deeplink.target) {
        Deeplink.target?.let { openTarget(it); Deeplink.target = null }
    }
    val rootBackdrop = rememberGlassBackdrop()
    // dialogs are drawn here, over the whole screen, as glass looking at a recording of everything behind them
    val dialogBackdrop = rememberGlassBackdrop()
    val dialogPortal = remember { DialogPortal() }
    val recordForDialogs = dialogPortal.entries.isNotEmpty() && CandyGlass.current != GlassStyle.Solid && Build.VERSION.SDK_INT >= 31
    CompositionLocalProvider(LocalOpenArtifact provides { aid: String -> viewArtifact = aid }, LocalOpenJar provides { jid: String -> viewJar = jid }, LocalGlassBackdrop provides rootBackdrop, LocalDialogPortal provides dialogPortal) {
    Box(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().then(if (recordForDialogs) Modifier.recordBackdrop(dialogBackdrop) else Modifier).screenBg()) {
        // what the glass of every screen looks through: the soft background
        Box(Modifier.fillMaxSize().glassSource(rootBackdrop, withBg = false).screenBg())
        // the drawer docks to the start edge of the layout direction around it, so that direction picks the side;
        // everything inside is put back to the app's own direction
        CompositionLocalProvider(LocalLayoutDirection provides if (side == "left") LayoutDirection.Ltr else LayoutDirection.Rtl) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    CompositionLocalProvider(LocalLayoutDirection provides appDir) {
                        ConversationsDrawer(
                            side = side,
                            activeId = activeId,
                            isOpen = drawerState.targetValue == DrawerValue.Open,
                            reloadKey = listKey,
                            onOpen = { openChat(it) },
                            onNew = {
                                // already on an empty chat: just close the drawer
                                if (activeId == null) scope.launch { drawerState.close() } else openChat(null)
                            },
                            onSugar = {
                                sugarNew = false
                                sugarOpen = true
                                scope.launch { drawerState.close() }
                            },
                            onArtifacts = {
                                artifactsOpen = true
                                scope.launch { drawerState.close() }
                            },
                            onJars = {
                                jarsOpen = true
                                scope.launch { drawerState.close() }
                            },
                            onSkills = {
                                skillsOpen = true
                                scope.launch { drawerState.close() }
                            },
                            onTasks = {
                                tasksOpen = true
                                scope.launch { drawerState.close() }
                            },
                            onLibrary = {
                                libraryOpen = true
                                scope.launch { drawerState.close() }
                            },
                            onNotella = {
                                notellaOpen = true
                                scope.launch { drawerState.close() }
                            },
                            onProjects = {
                                projectsOpen = true
                                scope.launch { drawerState.close() }
                            },
                            onSettings = {
                                settingsOpen = true
                                scope.launch { drawerState.close() }
                            },
                            onFavorites = {
                                favsOpen = true
                                scope.launch { drawerState.close() }
                            },
                            onDeleted = { id -> if (id == activeId) openChat(null) },
                        )
                    }
                },
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides appDir) {
                    // while Settings covers the whole screen the chat underneath is not drawn at all (its glass would be blurred every frame for nothing);
                    // it stays alive, so a reply being written is not lost
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (settingsOpen) 0f else 1f }.screenBg()) {
                        key(chatKey) {
                            ChatScreen(
                                startId = startId,
                                projectId = startProject,
                                notebookId = startNotebook,
                                menuOnLeft = side == "left",
                                sendOnLeft = sendSide == "left",
                                onMenu = { scope.launch { drawerState.open() } },
                                onConversation = { activeId = it },
                                onOpenMemory = { memoryOpen = true },
                                onOpenNotes = { sugarNew = false; sugarOpen = true },
                                onNewChat = { openChat(null) },
                                onOpenPlanner = { studyNotebook = null; studyModule = "plan"; studyOpen = true },
                                onOpenWeek = { weekOpen = true },
                                onOpenChat = { openChat(it) },
                            )
                        }
                    }
                }
            }
        }

        // on top of everything, so the chat underneath (and a reply being written) is not lost
        if (settingsOpen) {
            BackHandler { settingsOpen = false; settingsStart = "" }
            SettingsScreen(
                initialPage = settingsStart,
                onOpenGuide = { id -> guideStart = id; guideOpen = true },
                onOpenWeek = { weekOpen = true },
                side = side,
                onSide = {
                    side = it
                    Store.drawerSide = it
                },
                sendSide = sendSide,
                onSendSide = {
                    sendSide = it
                    Store.sendSide = it
                },
                onClose = { settingsOpen = false; settingsStart = "" },
                onOpenMemory = { memoryOpen = true },
                onOpenOutfits = { outfitOpen = true },
                onOpenTour = { settingsOpen = false; Coach.start() },
                onOpenAccount = { accountOpen = true },
                onOpenFriends = { friendsOpen = true },
                onServerChanged = {
                    // another server means another account: start clean
                    listKey++
                    openChat(null)
                },
            )
        }
        if (projectsOpen) {
            ProjectsScreen(
                onBack = { projectsOpen = false },
                onOpenChat = { openChat(it) },
                onNewChat = { openChat(null, it) },
            )
        }
        if (sugarOpen) {
            SugarNoteScreen(onBack = { sugarOpen = false }, startNew = sugarNew)
        }
        if (skillsOpen) {
            SkillsScreen(onBack = { skillsOpen = false })
        }
        if (tasksOpen) {
            TasksScreen(onBack = { tasksOpen = false }, onOpenChat = { openChat(it) })
        }
        if (libraryOpen) {
            LibraryScreen(onBack = { libraryOpen = false }, onOpenChat = { openChat(it) })
        }
        if (notellaOpen) {
            NotellaScreen(
                onBack = { notellaOpen = false },
                onOpenChat = { openChat(it) },
                onNewChat = { openChat(null, null, it) },
                onStudy = { studyNotebook = it; studyOpen = true },
            )
        }
        if (artifactsOpen) {
            ArtifactsScreen(onBack = { artifactsOpen = false }, onOpen = { viewArtifact = it }, reloadKey = artifactsKey, onStartChat = { text -> ChatHandoff.set(null, text); openChat(null) })
        }
        if (jarsOpen) {
            JarsScreen(onBack = { jarsOpen = false }, onOpen = { viewJar = it }, reloadKey = jarsKey, onStartChat = { text -> ChatHandoff.set(null, text); openChat(null) })
        }
        viewJar?.let { jid ->
            Box(Modifier.fillMaxSize().screenBg()) {
                JarViewer(jid, onBack = { viewJar = null }, onChanged = { jarsKey++ }, onContinue = { conv, text -> ChatHandoff.set(conv, text); openChat(conv) })
            }
        }
        viewArtifact?.let { aid ->
            Box(Modifier.fillMaxSize().screenBg()) {
                ArtifactViewer(aid, onBack = { viewArtifact = null }, onChanged = { artifactsKey++ }, onContinue = { conv, text -> ChatHandoff.set(conv, text); openChat(conv) })
            }
        }
        if (memoryOpen) {
            BackHandler { memoryOpen = false }
            Box(Modifier.fillMaxSize().screenBg()) {
                MemoryScreen(onBack = { memoryOpen = false })
            }
        }
        if (outfitOpen) {
            BackHandler { outfitOpen = false }
            Box(Modifier.fillMaxSize().screenBg()) {
                OutfitScreen(onBack = { outfitOpen = false })
            }
        }
        if (friendsOpen) {
            BackHandler { friendsOpen = false }
            Box(Modifier.fillMaxSize().screenBg()) {
                FriendsScreen(onBack = { friendsOpen = false }, onStatus = { statusOpen = true }, onAccount = { accountOpen = true })
            }
        }
        if (statusOpen) {
            BackHandler { statusOpen = false }
            Box(Modifier.fillMaxSize().screenBg()) {
                StatusScreen(onBack = { statusOpen = false }, onRules = { rulesOpen = true })
            }
        }
        if (rulesOpen) {
            BackHandler { rulesOpen = false }
            Box(Modifier.fillMaxSize().screenBg()) {
                AppRulesScreen(onBack = { rulesOpen = false })
            }
        }
        if (accountOpen) {
            BackHandler { accountOpen = false }
            Box(Modifier.fillMaxSize().screenBg()) {
                AccountScreen(onBack = { accountOpen = false })
            }
        }
        if (favsOpen) {
            Box(Modifier.fillMaxSize().screenBg()) {
                FavoritesScreen(onBack = { favsOpen = false }, onOpenChat = { openChat(it) })
            }
        }
        // the first use by doing; "Welcome tour" in the settings plays it again
        CoachCard()
        // the old slide tour
        if (tourOpen) {
            Box(Modifier.fillMaxSize().screenBg()) {
                TourScreen(
                    onDone = { tourOpen = false; tourFull = false; Store.tourDone = true },
                    full = tourFull,
                    onTry = { k ->
                        tourOpen = false
                        tourFull = false
                        Store.tourDone = true
                        openTarget(k)
                    },
                )
            }
        }
    }
    if (studyOpen) {
        Box(Modifier.fillMaxSize().screenBg()) {
            StudyHub(onBack = { studyOpen = false; studyNotebook = null; studyModule = null }, startNotebookId = studyNotebook, startModule = studyModule)
        }
    }
    if (weekOpen) {
        Box(Modifier.fillMaxSize().screenBg()) {
            WeekScreen(onBack = { weekOpen = false })
        }
    }
    // asked once, after the welcome tour: what do you use Candy for?
    val goalsRead = goalsTick
    if (!tourOpen && Store.loginDone && !Store.goalsAsked) GoalsDialog(firstTime = true) { goalsTick = goalsRead + 1 }
    if (guideOpen) {
        Box(Modifier.fillMaxSize().screenBg()) {
            GuideScreen(
                onClose = { guideOpen = false; guideStart = null },
                startChapter = guideStart,
                onTry = { k -> guideOpen = false; guideStart = null; openTarget(k) },
            )
        }
    }
    CrashPrompt()
    DialogHost(dialogPortal, dialogBackdrop, appDir)
    }
    }
}
