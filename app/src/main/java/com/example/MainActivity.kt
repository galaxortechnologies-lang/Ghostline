package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.GhostlineDatabase
import com.example.data.local.IdentityKeyManager
import com.example.data.local.PreferencesRepository
import com.example.data.local.SandboxStorage
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.remote.GhostlineRepository
import com.example.data.remote.authStateFlow
import com.example.data.remote.signOutUser
import com.example.ui.components.BrandWordmark
import com.example.ui.screens.AppLockScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallSignalingScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CreateScreen
import com.example.ui.screens.CustomizationScreen
import com.example.ui.screens.HomeFeedScreen
import com.example.ui.screens.MessagesListScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ProfileSetupScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SecuritySubPage
import com.example.ui.screens.SecuritySubScreen
import com.example.ui.theme.GhostlineTheme
import com.example.ui.viewmodel.AppViewModel
import com.example.ui.viewmodel.SocialViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class MainActivity : ComponentActivity() {

    private lateinit var appViewModel: AppViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val prefsRepo = PreferencesRepository(applicationContext)
        val sandboxStorage = SandboxStorage(applicationContext)
        val localDb = GhostlineDatabase.getInstance(applicationContext)
        appViewModel = AppViewModel(applicationContext, prefsRepo, sandboxStorage, localDb)

        setContent {
            val prefs by appViewModel.preferences.collectAsStateWithLifecycle()

            // Dynamically apply FLAG_SECURE based on user preference
            LaunchedEffect(prefs.screenshotProtectionEnabled) {
                if (prefs.screenshotProtectionEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            GhostlineTheme(
                themeMode = prefs.themeMode,
                accentPreset = prefs.accentPreset
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    GhostlineRoot(appViewModel = appViewModel)
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        appViewModel.onAppBackgrounded()
    }

    override fun onStart() {
        super.onStart()
        appViewModel.onAppForegrounded()
    }
}

private enum class NavTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Home", Icons.Filled.Home, Icons.Outlined.Home),
    SEARCH("Search", Icons.Filled.Search, Icons.Outlined.Search),
    CREATE("Create", Icons.Filled.AddBox, Icons.Outlined.AddBox),
    MESSAGES("Messages", Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    PROFILE("Profile", Icons.Filled.Person, Icons.Outlined.Person)
}

@Composable
private fun GhostlineRoot(appViewModel: AppViewModel) {
    val prefsLoaded by appViewModel.prefsLoaded.collectAsStateWithLifecycle()
    val prefs by appViewModel.preferences.collectAsStateWithLifecycle()
    val isLocked by appViewModel.isAppLocked.collectAsStateWithLifecycle()
    val panicTriggered by appViewModel.panicTriggered.collectAsStateWithLifecycle()
    val lockError by appViewModel.lockError.collectAsStateWithLifecycle()
    val lockoutSecs by appViewModel.lockoutRemainingSeconds.collectAsStateWithLifecycle()

    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    if (!prefsLoaded) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (!prefs.onboardingCompleted) {
        OnboardingScreen(
            onCreateLockComplete = { pin, method -> appViewModel.setupAppLock(pin, method) },
            onSkipLock = { appViewModel.completeOnboardingWithoutLock() }
        )
        return
    }

    if (isLocked && prefs.hasAppLock) {
        AppLockScreen(
            lockMethod = prefs.lockMethod,
            panicTriggered = panicTriggered,
            errorMessage = lockError,
            lockoutRemainingSeconds = lockoutSecs,
            neutralMode = prefs.neutralTitleMode,
            onUnlock = { attempt -> appViewModel.unlockWithPasscode(attempt) }
        )
        return
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedGhostlineApp(
                currentUserId = user.uid,
                appViewModel = appViewModel
            )
        }
    }
}

@Composable
private fun AuthenticatedGhostlineApp(
    currentUserId: String,
    appViewModel: AppViewModel
) {
    val socialViewModel: SocialViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) { "APPLICATION_KEY missing" }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                SocialViewModel(
                    repository = GhostlineRepository(db),
                    identityKeyManager = IdentityKeyManager(app),
                    localDb = GhostlineDatabase.getInstance(app),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val prefs by appViewModel.preferences.collectAsStateWithLifecycle()
    val auditReport by appViewModel.auditReport.collectAsStateWithLifecycle()
    val storageBreakdown by appViewModel.storageBreakdown.collectAsStateWithLifecycle()
    val securityEvents by appViewModel.securityEvents.collectAsStateWithLifecycle()
    val appBanner by appViewModel.statusBanner.collectAsStateWithLifecycle()

    val profileState by socialViewModel.myProfileState.collectAsStateWithLifecycle()
    val usernameAvailable by socialViewModel.usernameAvailable.collectAsStateWithLifecycle()
    val isBusy by socialViewModel.isBusy.collectAsStateWithLifecycle()
    val socialMsg by socialViewModel.actionMessage.collectAsStateWithLifecycle()

    val postsState by socialViewModel.feedPostsState.collectAsStateWithLifecycle()
    val stories by socialViewModel.activeStories.collectAsStateWithLifecycle()
    val discoverableUsers by socialViewModel.discoverableUsers.collectAsStateWithLifecycle()
    val followRequests by socialViewModel.followRequests.collectAsStateWithLifecycle()
    val followers by socialViewModel.followers.collectAsStateWithLifecycle()
    val following by socialViewModel.following.collectAsStateWithLifecycle()
    val blockedUsers by socialViewModel.blockedUsers.collectAsStateWithLifecycle()
    val devices by socialViewModel.devices.collectAsStateWithLifecycle()
    val conversationsState by socialViewModel.conversationsState.collectAsStateWithLifecycle()
    val callSessions by socialViewModel.callSessions.collectAsStateWithLifecycle()
    val chatLocks by socialViewModel.chatLocks.collectAsStateWithLifecycle()
    val conversationPrefs by socialViewModel.conversationPrefs.collectAsStateWithLifecycle()
    val unlockedChatIds by socialViewModel.unlockedChatIds.collectAsStateWithLifecycle()
    val outboundQueue by socialViewModel.outboundQueue.collectAsStateWithLifecycle()
    val activeConvId by socialViewModel.activeConversationId.collectAsStateWithLifecycle()
    val activePeer by socialViewModel.activePeerProfile.collectAsStateWithLifecycle()
    val activeMessages by socialViewModel.activeMessages.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(appBanner) {
        appBanner?.let { snackbarHostState.showSnackbar(it); appViewModel.clearBanner() }
    }
    LaunchedEffect(socialMsg) {
        socialMsg?.let { snackbarHostState.showSnackbar(it); socialViewModel.clearActionMessage() }
    }

    var currentTab by remember { mutableStateOf(NavTab.HOME) }
    var createInitialTab by remember { mutableIntStateOf(0) }
    var activeSubPage by remember { mutableStateOf<SecuritySubPage?>(null) }
    var inChatScreen by remember { mutableStateOf(false) }

    when (val ps = profileState) {
        is UiState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return
        }
        is UiState.Error -> {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text("Failed to load profile: ${ps.message}", color = MaterialTheme.colorScheme.error)
            }
            return
        }
        is UiState.Success -> {
            val me = ps.data
            if (me == null) {
                ProfileSetupScreen(
                    safetyFingerprint = socialViewModel.identityKeyPair.safetyFingerprint,
                    usernameAvailable = usernameAvailable,
                    isBusy = isBusy,
                    errorMessage = socialMsg,
                    onCheckUsername = socialViewModel::checkUsernameAvailability,
                    onSubmit = socialViewModel::registerProfile
                )
                return
            }

            // Active incoming/outgoing call overlay
            val activeCall = callSessions.firstOrNull { it.status == "RINGING" || it.status == "ACCEPTED" }
            if (activeCall != null) {
                CallSignalingScreen(
                    call = activeCall,
                    currentUserId = currentUserId,
                    onAccept = { socialViewModel.updateCallStatus(activeCall.id, "ACCEPTED") },
                    onReject = { socialViewModel.updateCallStatus(activeCall.id, "REJECTED") },
                    onEnd = { socialViewModel.updateCallStatus(activeCall.id, "ENDED") }
                )
                return
            }

            // Active E2EE Chat Screen
            if (inChatScreen && activeConvId != null && activePeer != null) {
                val convId = activeConvId!!
                val peer = activePeer!!
                val convHeader = (conversationsState as? UiState.Success)?.data?.firstOrNull { it.id == convId }
                val convPref = conversationPrefs.firstOrNull { it.conversationId == convId }
                val isChatLocked = chatLocks.any { it.conversationId == convId }
                ChatScreen(
                    conversationId = convId,
                    currentUserId = currentUserId,
                    myPublicKeyBase64 = socialViewModel.identityKeyPair.publicKeyBase64,
                    peer = peer,
                    messages = activeMessages,
                    disappearingSeconds = convHeader?.disappearingSeconds ?: 0L,
                    isChatLocked = isChatLocked,
                    isMuted = convPref?.muted == true,
                    isPinned = convPref?.pinned == true,
                    wallpaperId = prefs.chatWallpaperId,
                    textSizeSp = prefs.messageTextScaleSp,
                    initialDraft = convPref?.draftText.orEmpty(),
                    onBack = {
                        inChatScreen = false
                        socialViewModel.closeActiveConversation()
                    },
                    onSaveDraft = { text -> socialViewModel.updateConversationPref(convId) { it.copy(draftText = text) } },
                    onSendMessage = { text, replyId ->
                        socialViewModel.sendEncryptedMessage(text, convHeader?.disappearingSeconds ?: 0L, replyId)
                    },
                    onEditMessage = socialViewModel::editMessage,
                    onDeleteForEveryone = socialViewModel::deleteMessageForEveryone,
                    onReact = socialViewModel::reactToMessage,
                    onSetDisappearing = { secs -> socialViewModel.setDisappearingTimer(convId, secs) },
                    onSetChatLock = { pin -> socialViewModel.setChatLock(convId, pin) },
                    onRemoveChatLock = { socialViewModel.removeChatLock(convId) },
                    onClearLocalHistory = { socialViewModel.clearLocalChatHistory(convId) },
                    onToggleMute = { socialViewModel.updateConversationPref(convId) { it.copy(muted = !it.muted) } },
                    onTogglePin = { socialViewModel.updateConversationPref(convId) { it.copy(pinned = !it.pinned) } },
                    onStartAudioCall = { socialViewModel.startCall(me, peer, "AUDIO") {} },
                    onStartVideoCall = { socialViewModel.startCall(me, peer, "VIDEO") {} }
                )
                return
            }

            // Security / Customization sub-pages
            val sub = activeSubPage
            if (sub != null) {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets.safeDrawing
                ) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        if (sub == SecuritySubPage.CUSTOMIZATION) {
                            CustomizationScreen(
                                prefs = prefs,
                                onBack = { activeSubPage = null },
                                onThemeMode = appViewModel::setThemeMode,
                                onAccentPreset = appViewModel::setAccentPreset,
                                onWallpaper = appViewModel::setChatWallpaper,
                                onTextSize = appViewModel::setMessageTextSize,
                                onNeutralTitle = appViewModel::setNeutralTitleMode
                            )
                        } else {
                            SecuritySubScreen(
                                page = sub,
                                me = me,
                                prefs = prefs,
                                auditReport = auditReport,
                                devices = devices,
                                storageBreakdown = storageBreakdown,
                                securityEvents = securityEvents,
                                onBack = { activeSubPage = null },
                                onRunAudit = {
                                    appViewModel.runPrivacyAudit(
                                        hasIdentityKeyPair = true,
                                        lockedChatsCount = chatLocks.size,
                                        profilePrivate = me.privateAccount,
                                        profileDiscoverable = me.discoverable
                                    )
                                },
                                onRefreshStorage = appViewModel::refreshStorageBreakdown,
                                onClearCache = appViewModel::clearLocalCache,
                                onWipeLocalMessages = socialViewModel::wipeLocalCacheOnly,
                                onRevokeDevice = socialViewModel::revokeDevice,
                                onToggleScreenshotProtection = appViewModel::setScreenshotProtection,
                                onSetAutoLockTimeout = appViewModel::setAutoLockTimeout,
                                onSetNotificationMode = appViewModel::setNotificationMode,
                                onSetupLock = { pin, method -> appViewModel.setupAppLock(pin, method) },
                                onDisableLock = appViewModel::disableAppLock,
                                onPanicLock = {
                                    socialViewModel.clearUnlockedChats()
                                    socialViewModel.closeActiveConversation()
                                    activeSubPage = null
                                    appViewModel.triggerPanicLock()
                                },
                                onUpdatePrivacy = { priv, disc, receipts, online ->
                                    socialViewModel.updatePrivacy(
                                        privateAccount = priv,
                                        discoverable = disc,
                                        readReceiptsEnabled = receipts,
                                        onlineStatusVisible = online
                                    )
                                },
                                onExportBackup = { uri, pass ->
                                    val summary = JSONObject().apply {
                                        put("username", me.username)
                                        put("displayName", me.displayName)
                                        put("fingerprint", me.safetyFingerprint)
                                    }.toString()
                                    appViewModel.exportZeroKnowledgeBackup(uri, pass, summary)
                                },
                                onRestoreBackup = appViewModel::verifyAndRestoreBackup
                            )
                        }
                    }
                }
                return
            }

            // Main Adaptive Shell (NavigationRail on Expanded tablets, NavigationBar on phones)
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                val mainContent: @Composable (Modifier) -> Unit = { mod ->
                    Box(modifier = mod.fillMaxSize()) {
                        when (currentTab) {
                            NavTab.HOME -> HomeFeedScreen(
                                me = me,
                                postsState = postsState,
                                stories = stories,
                                onCreatePostClick = { createInitialTab = 0; currentTab = NavTab.CREATE },
                                onCreateStoryClick = { createInitialTab = 1; currentTab = NavTab.CREATE },
                                onLikePost = socialViewModel::likePost,
                                onDeletePost = socialViewModel::deletePost,
                                onStoryViewed = socialViewModel::markStoryViewed,
                                onReport = socialViewModel::submitReport
                            )
                            NavTab.SEARCH -> SearchScreen(
                                me = me,
                                users = discoverableUsers,
                                following = following,
                                blocked = blockedUsers,
                                followRequests = followRequests,
                                onFollowOrRequest = { socialViewModel.followOrRequest(me, it) },
                                onUnfollow = socialViewModel::unfollow,
                                onBlock = socialViewModel::blockUser,
                                onStartChat = { peer ->
                                    socialViewModel.openConversationWithPeer(me, peer) { inChatScreen = true }
                                },
                                onRespondRequest = socialViewModel::respondToFollowRequest
                            )
                            NavTab.CREATE -> CreateScreen(
                                initialTab = createInitialTab,
                                me = me,
                                users = discoverableUsers,
                                isBusy = isBusy,
                                onCreatePost = { cap, img, vis ->
                                    socialViewModel.createPost(me, cap, img, vis) { currentTab = NavTab.HOME }
                                },
                                onCreateStory = { txt, hex, img, vis ->
                                    socialViewModel.createStory(me, txt, hex, img, vis) { currentTab = NavTab.HOME }
                                },
                                onStartChat = { peer ->
                                    socialViewModel.openConversationWithPeer(me, peer) { inChatScreen = true }
                                }
                            )
                            NavTab.MESSAGES -> MessagesListScreen(
                                currentUserId = currentUserId,
                                conversationsState = conversationsState,
                                chatLocks = chatLocks,
                                conversationPrefs = conversationPrefs,
                                unlockedChatIds = unlockedChatIds,
                                outboundQueue = outboundQueue,
                                onRetryQueue = socialViewModel::retryQueuedMessages,
                                onUnlockChat = socialViewModel::unlockChatWithPasscode,
                                onOpenConversation = { conv ->
                                    socialViewModel.openExistingConversation(conv) { inChatScreen = true }
                                },
                                onStartNewChat = { createInitialTab = 2; currentTab = NavTab.CREATE }
                            )
                            NavTab.PROFILE -> ProfileScreen(
                                me = me,
                                followersCount = followers.size,
                                followingCount = following.size,
                                blockedUsers = blockedUsers,
                                auditScore = auditReport?.score,
                                hasAppLock = prefs.hasAppLock,
                                onEditProfile = socialViewModel::updateProfile,
                                onUnblock = socialViewModel::unblockUser,
                                onOpenSubPage = { activeSubPage = it },
                                onPanicLock = {
                                    socialViewModel.clearUnlockedChats()
                                    appViewModel.triggerPanicLock()
                                },
                                onSignOut = {
                                    socialViewModel.clearUnlockedChats()
                                    signOutUser(credentialManager, scope)
                                }
                            )
                        }
                    }
                }

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        Surface(
                            color = MaterialTheme.colorScheme.background,
                            modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BrandWordmark(neutralMode = prefs.neutralTitleMode)
                                Spacer(Modifier.weight(1f))
                                IconButton(
                                    onClick = { activeSubPage = SecuritySubPage.PRIVACY_AUDIT },
                                    modifier = Modifier.testTag("top_audit_button")
                                ) {
                                    Icon(
                                        Icons.Filled.Security,
                                        contentDescription = "Privacy Audit",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                if (prefs.hasAppLock) {
                                    IconButton(
                                        onClick = {
                                            socialViewModel.clearUnlockedChats()
                                            appViewModel.triggerPanicLock()
                                        },
                                        modifier = Modifier.testTag("top_panic_lock_button")
                                    ) {
                                        Icon(
                                            Icons.Filled.Lock,
                                            contentDescription = "Panic Lock",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp
                            ) {
                                NavTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    if (useRail) {
                        Row(Modifier.fillMaxSize().padding(innerPadding)) {
                            NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                                NavTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        icon = {
                                            Icon(
                                                if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label) }
                                    )
                                }
                            }
                            mainContent(Modifier.weight(1f))
                        }
                    } else {
                        mainContent(Modifier.padding(innerPadding))
                    }
                }
            }
        }
    }
}
