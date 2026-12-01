package com.example

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.example.ai.FacuAiService
import com.example.auth.LocalAccountManager
import com.example.auth.PhoneNumberFormatter
import com.example.crypto.CryptoManager
import com.example.data.model.BundledPromoAds
import com.example.data.repository.MessengerDataSource
import com.example.data.repository.MessengerRepository
import com.example.data.repository.PersistentLocalRepository
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.tasks.await
import com.example.i18n.AppLanguage
import com.example.i18n.AppLanguageManager
import com.example.i18n.AppStrings
import com.example.media.SocialShareHelper
import com.example.notifications.MessageNotificationManager
import com.example.security.GuestCleanupService
import com.example.security.GuestSessionController
import com.example.security.configureAppCheck
import com.example.study.SantaElenaCampus
import com.example.ui.screens.AdsSettingsScreen
import com.example.ui.screens.AiStudioScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BuildsPortalScreen
import com.example.ui.screens.CallsHistoryScreen
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ChatsListScreen
import com.example.ui.screens.DownloadScreen
import com.example.ui.screens.ReelsScreen
import com.example.ui.screens.SecurityProfileScreen
import com.example.ui.screens.VideoCallScreen
import com.example.ui.theme.FacueduMessengerTheme
import com.example.ui.viewmodel.AiStudioViewModel
import com.example.ui.viewmodel.MessengerViewModel
import com.example.ui.viewmodel.ReelsViewModel
import com.example.ui.viewmodel.UiState

private enum class MainTab {
    CHATS,
    REELS,
    CALLS,
    FACU_IA,
    DOWNLOAD,
    SECURITY;

    fun label(strings: AppStrings): String = when (this) {
        CHATS -> strings.tabChats
        REELS -> strings.tabReels
        CALLS -> strings.tabCalls
        FACU_IA -> strings.tabFacuIa
        DOWNLOAD -> strings.tabDownload
        SECURITY -> strings.tabSecurity
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Configure Firebase App Check with launch intent before rendering UI or creating ViewModels
        runCatching { configureAppCheck(this, intent) }

        // Wipe any leftover temporary guest artifacts on fresh cold launch
        if (savedInstanceState == null && GuestSessionController.activeSession.value == null) {
            runCatching { GuestSessionController.wipeDiskArtifacts(this) }
        }

        setContent {
            val systemDark = isSystemInDarkTheme()
            var isDarkTheme by rememberSaveable { mutableStateOf(true || systemDark) }

            FacueduMessengerTheme(darkTheme = isDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val pendingInvite = remember(intent?.data) {
                        runCatching { SocialShareHelper.parseE2eeInviteUri(intent?.data) }.getOrNull()
                    }
                    val notificationChatId = remember(intent) {
                        intent?.getStringExtra(MessageNotificationManager.EXTRA_CHAT_ID)
                    }
                    AppNavigation(
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = { isDarkTheme = it },
                        pendingInviteUid = pendingInvite?.uid,
                        pendingInviteName = pendingInvite?.displayName,
                        notificationChatId = notificationChatId
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        if (!isChangingConfigurations) {
            runCatching { GuestSessionController.endAndWipeGuestSession(applicationContext) }
        }
        super.onDestroy()
    }
}

@Composable
private fun AppNavigation(
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    pendingInviteUid: String? = null,
    pendingInviteName: String? = null,
    notificationChatId: String? = null
) {
    val context = LocalContext.current
    val localAccount by remember { LocalAccountManager.activeSessionFlow(context) }
        .collectAsStateWithLifecycle()
    val guestSession by GuestSessionController.activeSession.collectAsStateWithLifecycle()
    val appLanguage by remember { AppLanguageManager.languageFlow(context) }
        .collectAsStateWithLifecycle()
    val hasSelectedLanguage by remember { AppLanguageManager.hasSelectedLanguageFlow(context) }
        .collectAsStateWithLifecycle()
    val strings = remember(appLanguage) { AppStrings.forLanguage(appLanguage) }

    // If a saved user signs in, immediately wipe any temporary guest session
    LaunchedEffect(localAccount?.uid) {
        if (localAccount != null && GuestSessionController.activeSession.value != null) {
            GuestSessionController.endAndWipeGuestSession(context)
        }
    }

    // Bind GuestCleanupService while Guest Mode is active so task swipe/close deletes all guest data
    DisposableEffect(guestSession?.uid) {
        val active = guestSession
        if (active != null && localAccount == null) {
            val serviceIntent = Intent(context, GuestCleanupService::class.java)
            val connection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, service: IBinder?) = Unit
                override fun onServiceDisconnected(name: ComponentName?) = Unit
            }
            val bound = runCatching {
                context.bindService(serviceIntent, connection, Context.BIND_AUTO_CREATE)
            }.getOrDefault(false)
            onDispose {
                if (bound) {
                    runCatching { context.unbindService(connection) }
                }
            }
        } else {
            onDispose {}
        }
    }

    val account = localAccount
    Box(modifier = Modifier.fillMaxSize()) {
        when {
            account != null -> {
                key(account.uid) {
                    val repo = remember(account.uid) {
                        MessengerRepository(context)
                    }
                    val crypto = remember(account.uid) { CryptoManager(context) }
                    LaunchedEffect(account.uid) {
                        runCatching {
                            if (FirebaseAuth.getInstance().currentUser == null) {
                                FirebaseAuth.getInstance().signInAnonymously().await()
                            }
                        }
                    }
                    AuthenticatedMessengerShell(
                        uid = account.uid,
                        displayName = account.displayName,
                        email = account.phoneNumber,
                        photoUrl = null,
                        repository = repo,
                        cryptoManager = crypto,
                        isGuestMode = false,
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = onToggleTheme,
                        phoneNumber = account.phoneNumber,
                        accountKind = account.accountKind,
                        campusId = account.campusId,
                        strings = strings,
                        onSelectLanguage = { AppLanguageManager.selectLanguage(context, it) },
                        pendingInviteUid = pendingInviteUid,
                        pendingInviteName = pendingInviteName,
                        notificationChatId = notificationChatId,
                        onSignOut = {
                            LocalAccountManager.logout(context)
                        }
                    )
                }
            }

            guestSession != null -> {
                val session = guestSession!!
                key(session.uid) {
                    AuthenticatedMessengerShell(
                        uid = session.uid,
                        displayName = session.displayName,
                        email = session.phoneNumber,
                        photoUrl = null,
                        repository = session.repository,
                        cryptoManager = session.cryptoManager,
                        isGuestMode = true,
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = onToggleTheme,
                        phoneNumber = session.phoneNumber,
                        accountKind = LocalAccountManager.ACCOUNT_KIND_STANDARD,
                        campusId = null,
                        strings = strings,
                        onSelectLanguage = { AppLanguageManager.selectLanguage(context, it) },
                        pendingInviteUid = pendingInviteUid,
                        pendingInviteName = pendingInviteName,
                        notificationChatId = notificationChatId,
                        onSignOut = {
                            GuestSessionController.endAndWipeGuestSession(context)
                        }
                    )
                }
            }

            else -> {
                AuthScreen(
                    onAuthSuccess = {},
                    onEnterGuestMode = {
                        GuestSessionController.startGuestSession(context)
                    },
                    strings = strings,
                    onSelectLanguage = { AppLanguageManager.selectLanguage(context, it) }
                )
            }
        }

        if (!hasSelectedLanguage) {
            FirstLaunchLanguageDialog(
                strings = strings,
                onSelectLanguage = { selected ->
                    AppLanguageManager.selectLanguage(context, selected)
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedMessengerShell(
    uid: String,
    displayName: String,
    email: String?,
    photoUrl: String?,
    repository: MessengerDataSource,
    cryptoManager: CryptoManager,
    isGuestMode: Boolean,
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    phoneNumber: String,
    accountKind: String,
    campusId: String?,
    strings: AppStrings,
    onSelectLanguage: (AppLanguage) -> Unit,
    pendingInviteUid: String?,
    pendingInviteName: String?,
    notificationChatId: String?,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val currentLanguageState = androidx.compose.runtime.rememberUpdatedState(strings.language)

    val messengerViewModel: MessengerViewModel = viewModel(
        key = "messenger_$uid",
        factory = remember(uid, repository, cryptoManager, accountKind, campusId, phoneNumber) {
            MessengerViewModel.provideFactory(
                repository = repository,
                cryptoManager = cryptoManager,
                aiService = FacuAiService(context.applicationContext),
                currentUserId = uid,
                currentUserName = displayName,
                currentUserEmail = email,
                currentUserPhotoUrl = photoUrl,
                accountKind = accountKind,
                campusId = campusId,
                currentPhoneNumber = phoneNumber,
                languageProvider = { currentLanguageState.value }
            )
        }
    )

    val aiStudioViewModel: AiStudioViewModel = viewModel(
        key = "ai_studio_$uid",
        factory = remember(uid, repository) {
            AiStudioViewModel.provideFactory(
                aiService = FacuAiService(context.applicationContext),
                repository = repository,
                currentUserId = uid
            )
        }
    )

    val reelsViewModel: ReelsViewModel = viewModel(
        key = "reels_$uid",
        factory = remember(uid, repository, displayName) {
            ReelsViewModel.provideFactory(
                appContext = context.applicationContext,
                repository = repository,
                aiService = FacuAiService(context.applicationContext),
                currentUserId = uid,
                currentUserName = displayName
            )
        }
    )

    val chatsState by messengerViewModel.chatsState.collectAsStateWithLifecycle()
    val contactsState by messengerViewModel.contactsState.collectAsStateWithLifecycle()
    val callsState by messengerViewModel.callsState.collectAsStateWithLifecycle()
    val selectedChatId by messengerViewModel.selectedChatId.collectAsStateWithLifecycle()
    val messagesState by messengerViewModel.activeChatMessages.collectAsStateWithLifecycle()
    val composerText by messengerViewModel.composerText.collectAsStateWithLifecycle()
    val rewriteState by messengerViewModel.phraseRewriteState.collectAsStateWithLifecycle()
    val voiceState by messengerViewModel.voiceTranscriptState.collectAsStateWithLifecycle()
    val docSummaryState by messengerViewModel.docSummaryState.collectAsStateWithLifecycle()
    val activeCallState by messengerViewModel.activeCallState.collectAsStateWithLifecycle()
    val statusBanner by messengerViewModel.statusBanner.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(MainTab.CHATS) }
    var showHiddenBuildsPortal by rememberSaveable { mutableStateOf(false) }
    var showAdsSettings by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    var handledInviteUid by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(pendingInviteUid, uid) {
        if (!pendingInviteUid.isNullOrBlank() &&
            pendingInviteUid != uid &&
            pendingInviteUid != handledInviteUid
        ) {
            handledInviteUid = pendingInviteUid
            messengerViewModel.addContactByUid(
                contactUid = pendingInviteUid,
                aliasName = pendingInviteName.orEmpty().ifBlank { "Contacto E2EE" }
            )
        }
    }

    LaunchedEffect(notificationChatId, uid) {
        if (!notificationChatId.isNullOrBlank() && notificationChatId != "test_preview") {
            messengerViewModel.selectChat(notificationChatId)
            currentTab = MainTab.CHATS
        }
    }

    var baselineChatsLoaded by remember(uid) { mutableStateOf(false) }
    val seenChatTimestamps = remember(uid) { mutableMapOf<String, Long>() }

    LaunchedEffect(chatsState, uid) {
        val list = (chatsState as? UiState.Success)?.data ?: return@LaunchedEffect
        if (!baselineChatsLoaded) {
            list.forEach { item ->
                val ts = item.chat.updatedAt?.seconds ?: 0L
                seenChatTimestamps[item.chat.id] = ts
            }
            baselineChatsLoaded = true
        } else {
            list.forEach { item ->
                val ts = item.chat.updatedAt?.seconds ?: 0L
                val prev = seenChatTimestamps[item.chat.id] ?: 0L
                if (ts > prev) {
                    seenChatTimestamps[item.chat.id] = ts
                    val isCurrentlyViewing = currentTab == MainTab.CHATS && selectedChatId == item.chat.id
                    if (!isCurrentlyViewing) {
                        MessageNotificationManager.notifyNewMessage(
                            context = context,
                            uid = uid,
                            isGuestMode = isGuestMode,
                            senderName = item.chat.title,
                            messagePreview = item.lastPreviewPlaintext,
                            chatId = item.chat.id
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            messengerViewModel.clearStatusBanner()
        }
    }

    val chatsList = (chatsState as? UiState.Success)?.data.orEmpty()
    val selectedChat = chatsList.firstOrNull { it.chat.id == selectedChatId }

    // Fullscreen Call Overlay when a videocall/audio call is active
    val activeCall = activeCallState
    if (activeCall != null) {
        VideoCallScreen(
            callState = activeCall,
            onToggleMute = messengerViewModel::toggleCallMute,
            onToggleCamera = messengerViewModel::toggleCallCamera,
            onSwitchLens = messengerViewModel::switchCallLens,
            onToggleSpeaker = messengerViewModel::toggleCallSpeaker,
            onEndCall = messengerViewModel::endActiveCall
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 720.dp

        // On compact phones, opening a chat shows ChatDetailScreen full-screen
        if (!isWideScreen && selectedChat != null && currentTab == MainTab.CHATS) {
            ChatDetailScreen(
                chatItem = selectedChat,
                messagesState = messagesState,
                currentUserId = uid,
                composerText = composerText,
                phraseRewriteState = rewriteState,
                voiceTranscriptState = voiceState,
                docSummaryState = docSummaryState,
                showBackButton = true,
                onBack = { messengerViewModel.selectChat(null) },
                onComposerChange = messengerViewModel::updateComposerText,
                onSendMessage = { messengerViewModel.sendEncryptedMessage(selectedChat) },
                onSendDocument = { doc -> messengerViewModel.sendEncryptedDocument(selectedChat, doc) },
                onSummarizeDocument = messengerViewModel::summarizeDocumentWithAi,
                onDismissDocSummary = messengerViewModel::clearDocSummary,
                onRewritePhrase = messengerViewModel::rewriteComposerPhrase,
                onApplyRewrite = messengerViewModel::applyRewrittenPhrase,
                onDismissRewrite = messengerViewModel::dismissPhraseRewrite,
                onRecordingStateChanged = messengerViewModel::setVoiceRecordingState,
                onTranscribeAudioFile = messengerViewModel::transcribeAudioToComposer,
                onStartCall = { type -> messengerViewModel.startVideoCall(selectedChat, type) },
                strings = strings
            )
        } else {
            Scaffold(
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (!isWideScreen) {
                        NavigationBar {
                            MainTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                val tabLabel = tab.label(strings)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        currentTab = tab
                                        if (tab != MainTab.DOWNLOAD) {
                                            showHiddenBuildsPortal = false
                                        }
                                        if (tab != MainTab.SECURITY) {
                                            showAdsSettings = false
                                        }
                                    },
                                    icon = { TabIcon(tab = tab, selected = selected, label = tabLabel) },
                                    label = { Text(tabLabel, maxLines = 1, softWrap = false) },
                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isGuestMode) {
                        GuestModeBanner(
                            strings = strings,
                            onWipeAndExit = onSignOut
                        )
                    } else if (accountKind == LocalAccountManager.ACCOUNT_KIND_SANTA_ELENA_STUDY) {
                        SantaElenaStudyBanner(
                            campus = SantaElenaCampus.fromWireId(campusId),
                            strings = strings
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .then(
                                if (isGuestMode || accountKind == LocalAccountManager.ACCOUNT_KIND_SANTA_ELENA_STUDY) {
                                    Modifier.consumeWindowInsets(WindowInsets.statusBars)
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        if (isWideScreen) {
                            NavigationRail {
                                MainTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    val tabLabel = tab.label(strings)
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = {
                                            currentTab = tab
                                            if (tab != MainTab.DOWNLOAD) {
                                                showHiddenBuildsPortal = false
                                            }
                                            if (tab != MainTab.SECURITY) {
                                                showAdsSettings = false
                                            }
                                        },
                                        icon = { TabIcon(tab = tab, selected = selected, label = tabLabel) },
                                        label = { Text(tabLabel) },
                                        modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            when (currentTab) {
                                MainTab.CHATS -> {
                                    if (isWideScreen) {
                                        Row(modifier = Modifier.fillMaxSize()) {
                                            ChatsListScreen(
                                                chatsState = chatsState,
                                                contactsState = contactsState,
                                                currentUserName = displayName,
                                                selectedChatId = selectedChatId,
                                                onSelectChat = messengerViewModel::selectChat,
                                                onCreateChat = { title, peer ->
                                                    messengerViewModel.createEncryptedChat(title, peer)
                                                },
                                                onAddContact = messengerViewModel::addContactByUid,
                                                onStartVideoCall = { item ->
                                                    messengerViewModel.startVideoCall(item, "video")
                                                },
                                                onOpenAiAssistant = { currentTab = MainTab.FACU_IA },
                                                currentPhoneNumber = phoneNumber,
                                                accountKind = accountKind,
                                                campusId = campusId,
                                                strings = strings,
                                                modifier = Modifier.weight(0.42f)
                                            )
                                            Box(modifier = Modifier.weight(0.58f)) {
                                                val active = selectedChat ?: chatsList.firstOrNull()
                                                if (active != null) {
                                                    ChatDetailScreen(
                                                        chatItem = active,
                                                        messagesState = messagesState,
                                                        currentUserId = uid,
                                                        composerText = composerText,
                                                        phraseRewriteState = rewriteState,
                                                        voiceTranscriptState = voiceState,
                                                        docSummaryState = docSummaryState,
                                                        showBackButton = false,
                                                        onBack = {},
                                                        onComposerChange = messengerViewModel::updateComposerText,
                                                        onSendMessage = { messengerViewModel.sendEncryptedMessage(active) },
                                                        onSendDocument = { doc -> messengerViewModel.sendEncryptedDocument(active, doc) },
                                                        onSummarizeDocument = messengerViewModel::summarizeDocumentWithAi,
                                                        onDismissDocSummary = messengerViewModel::clearDocSummary,
                                                        onRewritePhrase = messengerViewModel::rewriteComposerPhrase,
                                                        onApplyRewrite = messengerViewModel::applyRewrittenPhrase,
                                                        onDismissRewrite = messengerViewModel::dismissPhraseRewrite,
                                                        onRecordingStateChanged = messengerViewModel::setVoiceRecordingState,
                                                        onTranscribeAudioFile = messengerViewModel::transcribeAudioToComposer,
                                                        onStartCall = { type -> messengerViewModel.startVideoCall(active, type) },
                                                        strings = strings
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        ChatsListScreen(
                                            chatsState = chatsState,
                                            contactsState = contactsState,
                                            currentUserName = displayName,
                                            selectedChatId = selectedChatId,
                                            onSelectChat = messengerViewModel::selectChat,
                                            onCreateChat = { title, peer ->
                                                messengerViewModel.createEncryptedChat(title, peer)
                                            },
                                            onAddContact = messengerViewModel::addContactByUid,
                                            onStartVideoCall = { item ->
                                                messengerViewModel.startVideoCall(item, "video")
                                            },
                                            onOpenAiAssistant = { currentTab = MainTab.FACU_IA },
                                            currentPhoneNumber = phoneNumber,
                                            accountKind = accountKind,
                                            campusId = campusId,
                                            strings = strings
                                        )
                                    }
                                }

                                MainTab.REELS -> ReelsScreen(
                                    viewModel = reelsViewModel,
                                    currentUserId = uid,
                                    onOpenAdsSettings = {
                                        currentTab = MainTab.SECURITY
                                        showAdsSettings = true
                                    },
                                    onNavigateInternalRoute = { route ->
                                        when (route) {
                                            BundledPromoAds.ROUTE_CHATS -> currentTab = MainTab.CHATS
                                            BundledPromoAds.ROUTE_FACU_IA -> currentTab = MainTab.FACU_IA
                                            BundledPromoAds.ROUTE_SECURITY -> {
                                                showAdsSettings = false
                                                currentTab = MainTab.SECURITY
                                            }
                                        }
                                    }
                                )

                                MainTab.CALLS -> CallsHistoryScreen(
                                    callsState = callsState,
                                    chats = chatsList,
                                    onStartQuickCall = { item, type ->
                                        messengerViewModel.startVideoCall(item, type)
                                    },
                                    strings = strings
                                )

                                MainTab.FACU_IA -> {
                                    val targetChat = selectedChat ?: chatsList.firstOrNull()
                                    AiStudioScreen(
                                        viewModel = aiStudioViewModel,
                                        hasActiveChat = targetChat != null,
                                        onSendTextToChat = { text ->
                                            if (targetChat != null) {
                                                messengerViewModel.sendEncryptedMessage(targetChat, text, "ai_assisted")
                                                messengerViewModel.selectChat(targetChat.chat.id)
                                                currentTab = MainTab.CHATS
                                            }
                                        },
                                        onSendBitmapToChat = { bitmap, label ->
                                            if (targetChat != null) {
                                                messengerViewModel.shareBitmapToChat(targetChat, bitmap, label)
                                                messengerViewModel.selectChat(targetChat.chat.id)
                                                currentTab = MainTab.CHATS
                                            }
                                        }
                                    )
                                }

                                MainTab.DOWNLOAD -> {
                                    if (showHiddenBuildsPortal) {
                                        BuildsPortalScreen(
                                            isGuestMode = isGuestMode,
                                            onBack = { showHiddenBuildsPortal = false }
                                        )
                                    } else {
                                        DownloadScreen(
                                            uid = uid,
                                            displayName = displayName,
                                            publicKeyFingerprint = cryptoManager.keyFingerprint,
                                            publicKeyBase64 = cryptoManager.publicKeyBase64,
                                            onOpenBuildsPortal = { showHiddenBuildsPortal = true },
                                            phoneNumber = phoneNumber,
                                            strings = strings
                                        )
                                    }
                                }

                                MainTab.SECURITY -> {
                                    if (showAdsSettings) {
                                        AdsSettingsScreen(
                                            viewModel = reelsViewModel,
                                            defaultAdvertiserName = displayName,
                                            isGuestMode = isGuestMode,
                                            onBack = { showAdsSettings = false },
                                            onPreviewInReels = {
                                                showAdsSettings = false
                                                currentTab = MainTab.REELS
                                            }
                                        )
                                    } else {
                                        SecurityProfileScreen(
                                            uid = uid,
                                            displayName = displayName,
                                            email = email,
                                            photoUrl = photoUrl,
                                            publicKeyFingerprint = cryptoManager.keyFingerprint,
                                            publicKeyBase64 = cryptoManager.publicKeyBase64,
                                            isDarkTheme = isDarkTheme,
                                            onToggleTheme = onToggleTheme,
                                            onSignOut = onSignOut,
                                            isGuestMode = isGuestMode,
                                            onOpenAdsSettings = { showAdsSettings = true },
                                            phoneNumber = phoneNumber,
                                            accountKind = accountKind,
                                            campusId = campusId,
                                            strings = strings,
                                            onSelectLanguage = onSelectLanguage,
                                            onSwitchStudyCampus = { newCampus ->
                                                LocalAccountManager.updateStudyCampus(context, newCampus)
                                                messengerViewModel.seedTeachersForCampus(newCampus)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FirstLaunchLanguageDialog(
    strings: AppStrings,
    onSelectLanguage: (AppLanguage) -> Unit
) {
    AlertDialog(
        onDismissRequest = {},
        modifier = Modifier.testTag("first_launch_language_dialog"),
        icon = {
            Image(
                painter = painterResource(id = R.drawable.ic_brand_logo),
                contentDescription = "Facuedu.uy Mennseger",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${strings.firstLaunchTitle} / Choose your language",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = strings.firstLaunchSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = { onSelectLanguage(AppLanguage.ES) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("lang_es_button")
                ) {
                    Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Español (Uruguay)", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { onSelectLanguage(AppLanguage.EN) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("lang_en_button")
                ) {
                    Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("English", fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {}
    )
}

@Composable
private fun SantaElenaStudyBanner(
    campus: SantaElenaCampus?,
    strings: AppStrings
) {
    val context = LocalContext.current
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .testTag("santa_elena_study_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.School,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = buildString {
                        append(strings.studyBannerPrefix)
                        if (campus != null) {
                            append(" · ")
                            append(campus.label(strings.language))
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (campus != null) {
                TextButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(campus.mapsUrl))
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier.testTag("open_campus_maps_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (strings.language == AppLanguage.EN) "Maps" else "Mapa",
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun GuestModeBanner(
    strings: AppStrings,
    onWipeAndExit: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = strings.guestBannerText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onWipeAndExit,
                modifier = Modifier.testTag("guest_wipe_exit_button")
            ) {
                Text(
                    text = strings.guestWipeAction,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun TabIcon(tab: MainTab, selected: Boolean, label: String) {
    val icon = when (tab) {
        MainTab.CHATS -> if (selected) Icons.AutoMirrored.Filled.Chat else Icons.AutoMirrored.Outlined.Chat
        MainTab.REELS -> if (selected) Icons.Filled.Movie else Icons.Outlined.Movie
        MainTab.CALLS -> if (selected) Icons.Filled.Videocam else Icons.Outlined.Videocam
        MainTab.FACU_IA -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
        MainTab.DOWNLOAD -> if (selected) Icons.Filled.Download else Icons.Outlined.Download
        MainTab.SECURITY -> if (selected) Icons.Filled.Security else Icons.Outlined.Security
    }
    Icon(imageVector = icon, contentDescription = label)
}
