package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.RijalDatabase
import com.example.data.local.SessionPreferences
import com.example.data.model.AttendanceRecord
import com.example.data.model.UiState
import com.example.data.remote.AuthHelper
import com.example.data.remote.RijalRepository
import com.example.data.remote.authStateFlow
import com.example.ui.screens.AttendanceConfirmationScreen
import com.example.ui.screens.AuthGatewayScreen
import com.example.ui.screens.CameraSelfieVerificationScreen
import com.example.ui.screens.LocalPasscodeLockScreen
import com.example.ui.screens.RegistrationScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.UserPortalHost
import com.example.ui.screens.admin.AdminPortalHost
import com.example.ui.theme.RijalUlFajarTheme
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.UserViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RijalUlFajarTheme {
                RijalUlFajarApp()
            }
        }
    }
}

private enum class UserFlowSubScreen {
    PORTAL,
    SELFIE_CAPTURE,
    CONFIRMATION
}

@Composable
fun RijalUlFajarApp(auth: FirebaseAuth = Firebase.auth) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    var showSplash by remember { mutableStateOf(true) }
    var selectedAdminPortal by remember { mutableStateOf(false) }

    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    LaunchedEffect(Unit) {
        AuthHelper.attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { },
            onUnauthenticated = { },
            scope = scope
        )
        delay(900L)
        showSplash = false
    }

    if (showSplash) {
        SplashScreen()
        return
    }

    val user = currentUser
    if (user == null) {
        AuthGatewayScreen(
            selectedPortalIsAdmin = selectedAdminPortal,
            onSelectPortal = { selectedAdminPortal = it },
            onAuthSuccess = { }
        )
    } else {
        val uid = user.uid
        val email = user.email
        val emailVerified = user.isEmailVerified

        key(uid) {
            AuthenticatedRoot(
                currentUserId = uid,
                currentUserEmail = email,
                isEmailVerified = emailVerified,
                initialPortalIsAdmin = selectedAdminPortal,
                onSignOut = {
                    AuthHelper.signOut(credentialManager, scope)
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedRoot(
    currentUserId: String,
    currentUserEmail: String?,
    isEmailVerified: Boolean,
    initialPortalIsAdmin: Boolean,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var inAdminPortal by remember(currentUserId, initialPortalIsAdmin) {
        mutableStateOf(initialPortalIsAdmin)
    }
    var isAdminAccount by remember(currentUserId) { mutableStateOf(false) }

    val userViewModel: UserViewModel = viewModel(
        key = "user_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                val localDb = RijalDatabase.getInstance(app)
                val prefs = SessionPreferences(app)
                val repo = RijalRepository(db, localDb, prefs, app)
                UserViewModel(repo, prefs, currentUserId, app)
            }
        }
    )

    LaunchedEffect(currentUserId, currentUserEmail, isEmailVerified) {
        val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
        val repo = RijalRepository(
            db,
            RijalDatabase.getInstance(context.applicationContext),
            SessionPreferences(context.applicationContext),
            context.applicationContext
        )
        isAdminAccount = repo.checkIsAdmin(currentUserId, currentUserEmail, isEmailVerified)
    }

    if (inAdminPortal) {
        val adminViewModel: AdminViewModel = viewModel(
            key = "admin_$currentUserId",
            factory = viewModelFactory {
                initializer {
                    val app = checkNotNull(this[APPLICATION_KEY]) {
                        "APPLICATION_KEY missing from CreationExtras"
                    }
                    val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                    val repo = RijalRepository(
                        db,
                        RijalDatabase.getInstance(app),
                        SessionPreferences(app),
                        app
                    )
                    AdminViewModel(repo, currentUserId, currentUserEmail, isEmailVerified)
                }
            }
        )
        BackHandler { inAdminPortal = false }
        AdminPortalHost(
            viewModel = adminViewModel,
            onSwitchToUserPortal = { inAdminPortal = false },
            onSignOut = onSignOut
        )
        return
    }

    val profileState by userViewModel.userProfileState.collectAsStateWithLifecycle()
    val attendanceState by userViewModel.attendanceState.collectAsStateWithLifecycle()
    val localEntities by userViewModel.localAttendanceEntities.collectAsStateWithLifecycle()
    val mosqueSettings by userViewModel.mosqueSettings.collectAsStateWithLifecycle()
    val sessionConfig by userViewModel.sessionConfig.collectAsStateWithLifecycle()
    val windowState by userViewModel.fajrWindowState.collectAsStateWithLifecycle()
    val isOnline by userViewModel.isOnline.collectAsStateWithLifecycle()
    val isBusy by userViewModel.isBusy.collectAsStateWithLifecycle()
    val actionMessage by userViewModel.actionMessage.collectAsStateWithLifecycle()
    val localUnlocked by userViewModel.localUnlocked.collectAsStateWithLifecycle()

    var subScreen by remember { mutableStateOf(UserFlowSubScreen.PORTAL) }
    var confirmedRecord by remember { mutableStateOf<AttendanceRecord?>(null) }

    when (val pState = profileState) {
        UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            RegistrationScreen(
                defaultEmail = currentUserEmail,
                isBusy = isBusy,
                errorMessage = pState.message,
                onRegister = { name, father, mobile, email, pass, confirm, remember, photo ->
                    userViewModel.registerUser(name, father, mobile, email, pass, confirm, remember, photo) { }
                },
                onSignOut = onSignOut
            )
        }
        is UiState.Success -> {
            val profile = pState.data
            if (profile == null) {
                RegistrationScreen(
                    defaultEmail = currentUserEmail,
                    isBusy = isBusy,
                    errorMessage = actionMessage,
                    onRegister = { name, father, mobile, email, pass, confirm, remember, photo ->
                        userViewModel.registerUser(name, father, mobile, email, pass, confirm, remember, photo) { }
                    },
                    onSignOut = onSignOut
                )
            } else if (!localUnlocked) {
                LocalPasscodeLockScreen(
                    defaultMobile = profile.mobileNumber,
                    onUnlockAttempt = { mobile, pass, onErr ->
                        userViewModel.unlockWithPasscode(mobile, pass, onErr)
                    },
                    onSignOutClick = {
                        scope.launch {
                            SessionPreferences(context.applicationContext).clearSessionOnFullLogout()
                            onSignOut()
                        }
                    }
                )
            } else {
                val records = (attendanceState as? UiState.Success)?.data ?: emptyList()

                if (subScreen != UserFlowSubScreen.PORTAL) {
                    BackHandler { subScreen = UserFlowSubScreen.PORTAL }
                }

                when (subScreen) {
                    UserFlowSubScreen.PORTAL -> {
                        UserPortalHost(
                            user = profile,
                            attendanceRecords = records,
                            localEntities = localEntities,
                            windowState = windowState,
                            sessionConfig = sessionConfig,
                            isOnline = isOnline,
                            isAdminAccount = isAdminAccount,
                            actionMessage = actionMessage,
                            onClearMessage = { userViewModel.clearMessage() },
                            onMarkAttendanceClick = { subScreen = UserFlowSubScreen.SELFIE_CAPTURE },
                            onManualSync = { userViewModel.manualSyncQueue() },
                            onUpdateProfile = { name, father, email, photo ->
                                userViewModel.updateProfile(name, father, email, photo)
                            },
                            onToggleRememberMe = { userViewModel.toggleRememberMe(it) },
                            onToggleLocalPin = { userViewModel.toggleLocalPasscode(it) },
                            onLockApp = { userViewModel.lockLocally() },
                            onSwitchToAdmin = { inAdminPortal = true },
                            onSignOut = onSignOut
                        )
                    }
                    UserFlowSubScreen.SELFIE_CAPTURE -> {
                        CameraSelfieVerificationScreen(
                            user = profile,
                            windowState = windowState,
                            mosqueSettings = mosqueSettings,
                            isBusy = isBusy,
                            errorMessage = actionMessage,
                            onConfirmSubmission = { b64, path ->
                                userViewModel.submitFajrAttendance(profile, b64, path) { rec ->
                                    confirmedRecord = rec
                                    subScreen = UserFlowSubScreen.CONFIRMATION
                                }
                            },
                            onBack = { subScreen = UserFlowSubScreen.PORTAL }
                        )
                    }
                    UserFlowSubScreen.CONFIRMATION -> {
                        val rec = confirmedRecord
                        if (rec == null) {
                            subScreen = UserFlowSubScreen.PORTAL
                        } else {
                            AttendanceConfirmationScreen(
                                record = rec,
                                onDone = { subScreen = UserFlowSubScreen.PORTAL }
                            )
                        }
                    }
                }
            }
        }
    }
}
