package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.data.DivulgeAiService
import com.example.data.DivulgeRepository
import com.example.data.UiState
import com.example.data.VoiceNote
import com.example.data.VoiceRecorderManager
import com.example.overlay.OverlayPermissions
import com.example.ui.DivulgeViewModel
import com.example.ui.components.DivulgeLogoMark
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NoteDetailScreen
import com.example.ui.screens.PreferencesScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.DivulgeTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class DivulgeTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    STUDIO(R.string.nav_studio, Icons.Rounded.Mic, Icons.Outlined.Mic, "nav_studio"),
    LIBRARY(R.string.nav_library, Icons.Rounded.AutoStories, Icons.Outlined.AutoStories, "nav_library"),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_settings")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or Firebase operations.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            DivulgeTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    DivulgeAppRoot()
                }
            }
        }
    }
}

@Composable
private fun DivulgeAppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            DivulgeAuthenticatedShell(
                currentUserId = user.uid,
                displayName = user.displayName.orEmpty(),
                userEmail = user.email
            )
        }
    }
}

@Composable
private fun DivulgeAuthenticatedShell(
    currentUserId: String,
    displayName: String,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: DivulgeViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                DivulgeViewModel(
                    repository = DivulgeRepository(db),
                    aiService = DivulgeAiService(),
                    recorder = VoiceRecorderManager(app),
                    currentUserId = currentUserId,
                    currentUserDisplayName = displayName
                )
            }
        }
    )

    var selectedTab by rememberSaveable { mutableStateOf(DivulgeTab.STUDIO) }
    val activeNoteId by viewModel.activeNoteId.collectAsStateWithLifecycle()
    val notesState by viewModel.notesState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val message = statusBanner
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearStatusBanner()
        }
    }

    val copyToClipboard: (String) -> Unit = { text ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Divulge note", text))
        snackbarHostState.currentSnackbarData?.dismiss()
        viewModel.clearStatusBanner()
        android.widget.Toast.makeText(
            context,
            context.getString(R.string.copied_toast),
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    val shareNote: (VoiceNote) -> Unit = { note ->
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, note.title)
            putExtra(Intent.EXTRA_TEXT, note.formattedContent)
        }
        context.startActivity(Intent.createChooser(intent, "Share note"))
    }

    val notesList = (notesState as? UiState.Success)?.data.orEmpty()
    val openNote = activeNoteId?.let { id -> notesList.firstOrNull { it.id == id } }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp
        val showCompactDetail = !isExpanded && openNote != null

        if (isExpanded) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.height(16.dp))
                        DivulgeLogoMark(modifier = Modifier.size(width = 28.dp, height = 22.dp))
                        Spacer(Modifier.height(24.dp))
                        DivulgeTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    selectedTab = tab
                                    if (tab != DivulgeTab.LIBRARY) {
                                        viewModel.closeNote()
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when (selectedTab) {
                            DivulgeTab.STUDIO -> StudioScreen(
                                viewModel = viewModel,
                                onCopyText = copyToClipboard,
                                onShareNote = shareNote,
                                onOpenNote = { noteId ->
                                    viewModel.openNote(noteId)
                                    selectedTab = DivulgeTab.LIBRARY
                                }
                            )
                            DivulgeTab.LIBRARY -> LibraryScreen(
                                viewModel = viewModel,
                                onStartFirstNote = { selectedTab = DivulgeTab.STUDIO },
                                onCopyText = copyToClipboard,
                                onShareNote = shareNote
                            )
                            DivulgeTab.SETTINGS -> PreferencesScreen(
                                viewModel = viewModel,
                                userEmail = userEmail,
                                onSignOut = {
                                    OverlayPermissions.stopFloatingService(context)
                                    signOutUser(credentialManager, scope)
                                }
                            )
                        }
                    }
                }
            }
        } else {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!showCompactDetail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.navigationBars,
                            tonalElevation = 0.dp
                        ) {
                            DivulgeTab.entries.forEach { tab ->
                                val selected = selectedTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { selectedTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (showCompactDetail && openNote != null) {
                        NoteDetailScreen(
                            note = openNote,
                            viewModel = viewModel,
                            onBack = viewModel::closeNote,
                            onCopyText = copyToClipboard,
                            onShareNote = shareNote,
                            showBackButton = true
                        )
                    } else {
                        when (selectedTab) {
                            DivulgeTab.STUDIO -> StudioScreen(
                                viewModel = viewModel,
                                onCopyText = copyToClipboard,
                                onShareNote = shareNote,
                                onOpenNote = { noteId ->
                                    viewModel.openNote(noteId)
                                }
                            )
                            DivulgeTab.LIBRARY -> LibraryScreen(
                                viewModel = viewModel,
                                onStartFirstNote = { selectedTab = DivulgeTab.STUDIO },
                                onCopyText = copyToClipboard,
                                onShareNote = shareNote
                            )
                            DivulgeTab.SETTINGS -> PreferencesScreen(
                                viewModel = viewModel,
                                userEmail = userEmail,
                                onSignOut = {
                                    OverlayPermissions.stopFloatingService(context)
                                    signOutUser(credentialManager, scope)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
