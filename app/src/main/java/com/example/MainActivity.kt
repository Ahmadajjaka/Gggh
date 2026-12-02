package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.MamoAppDependencies
import com.example.ui.MamoStartupContainer
import com.example.ui.MamoViewModel
import com.example.ui.auth.AlMamoServicesStudioBackdrop
import com.example.ui.auth.AlMamoWelcomeSplashStage
import com.example.ui.auth.MamoLuxuryLoginScreen
import com.example.ui.auth.WorkshopMetallicLoginLoadingOverlay
import com.example.ui.auth.WorkshopMotionDurations
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.isSystemReduceMotionEnabled
import com.example.ui.auth.rememberWorkshopParallax
import com.example.ui.auth.signOutGoogle
import com.example.ui.screens.MainErpShell
import com.example.ui.theme.LocalMamoColors
import com.example.ui.theme.MamoTheme
import com.example.utils.BiometricAvailability
import com.example.utils.BiometricUnlockHelper
import com.example.utils.DeviceLocalBackupManager
import com.example.utils.SqliteBackupScheduler
import com.example.utils.SqliteSafBackupManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MamoAppRoot()
        }
    }

    override fun onStop() {
        super.onStop()
        val deps = MamoStartupContainer.currentOrNull() ?: return
        val appCtx = applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                DeviceLocalBackupManager.persistInstantDeviceSnapshot(
                    context = appCtx,
                    repo = deps.repo,
                    triggerReason = "حفظ تلقائي عند الخروج أو تصغير التطبيق"
                )
            }
            runCatching {
                val bp = deps.prefsRepo.getBackupAndCloudPrefs()
                if (bp.autoBackupEnabled && !bp.safBackupTreeUri.isNullOrBlank()) {
                    SqliteSafBackupManager.createConsistentDbBackupToSaf(
                        context = appCtx,
                        treeUriString = bp.safBackupTreeUri,
                        retentionCount = bp.autoBackupRetentionCount,
                        prefsRepo = deps.prefsRepo
                    )
                }
            }
        }
    }
}

@Composable
fun MamoAppRoot() {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    var deps by remember { mutableStateOf(MamoStartupContainer.currentOrNull()) }
    var showSplash by remember { mutableStateOf(true) }

    LaunchedEffect(appContext) {
        launch {
            val splashDurationMs = if (isSystemReduceMotionEnabled(appContext)) {
                1200L
            } else {
                WorkshopMotionDurations.OPENING_MS.toLong()
            }
            delay(splashDurationMs)
            showSplash = false
        }
        if (deps == null) {
            deps = MamoStartupContainer.warmUp(appContext)
        }
    }

    val loadedDeps = deps
    Box(modifier = Modifier.fillMaxSize()) {
        if (loadedDeps != null && !showSplash) {
            MamoLoadedRoot(deps = loadedDeps)
        } else if (showSplash) {
            MamoTheme(darkTheme = true) {
                MamoSplashScreen(onSkip = { showSplash = false })
            }
        } else {
            MamoTheme(darkTheme = true) {
                WorkshopMetallicLoginLoadingOverlay(
                    reduceMotion = isSystemReduceMotionEnabled(context)
                )
            }
        }
    }
}

@Composable
private fun MamoLoadedRoot(
    deps: MamoAppDependencies
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentUser by deps.auth.authStateFlow().collectAsStateWithLifecycle(initialValue = deps.auth.currentUser)

    // Fixed local session key so toggling optional Google/Firebase never interrupts SQLite session
    val sessionKey = "local_sqlite"
    Box(modifier = Modifier.fillMaxSize()) {
        key(sessionKey) {
            val viewModel: MamoViewModel = viewModel(
                key = sessionKey,
                factory = MamoViewModel.provideFactory(context, sessionKey)
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val verifiedAccess by viewModel.verifiedAccess.collectAsStateWithLifecycle()
            val isSessionReady by viewModel.isSessionReady.collectAsStateWithLifecycle()
            val rememberMe by viewModel.rememberMe.collectAsStateWithLifecycle()
            val savedIdentifier by viewModel.savedLoginIdentifier.collectAsStateWithLifecycle()
            val loginError by viewModel.loginError.collectAsStateWithLifecycle()
            val loginInfoMessage by viewModel.loginInfoMessage.collectAsStateWithLifecycle()
            val shakeTick by viewModel.loginShakeTick.collectAsStateWithLifecycle()
            val welcomeMessage by viewModel.loginWelcomeMessage.collectAsStateWithLifecycle()
            val intruderCameraEnabled by viewModel.intruderCameraEnabled.collectAsStateWithLifecycle()
            val backupPrefs by viewModel.backupAndCloudPrefs.collectAsStateWithLifecycle()
            val isAppLocked by viewModel.isAppLocked.collectAsStateWithLifecycle()
            val lastUnlockedStaffId by viewModel.lastUnlockedStaffId.collectAsStateWithLifecycle()

            val biometricAvailable = remember(context) {
                BiometricUnlockHelper.checkAvailability(context) != BiometricAvailability.UNAVAILABLE
            }

            LaunchedEffect(
                backupPrefs.autoBackupEnabled,
                backupPrefs.autoBackupFrequency,
                backupPrefs.autoBackupIntervalHours,
                backupPrefs.safBackupTreeUri
            ) {
                SqliteBackupScheduler.syncSchedule(
                    context = context,
                    enabled = backupPrefs.autoBackupEnabled && !backupPrefs.safBackupTreeUri.isNullOrBlank(),
                    frequency = backupPrefs.autoBackupFrequency,
                    intervalHours = backupPrefs.autoBackupIntervalHours
                )
            }

            LaunchedEffect(uiState.activeStaff?.id, isAppLocked) {
                if (uiState.activeStaff != null && !isAppLocked) {
                    viewModel.runDailyAutoBackupCheck(context)
                }
            }

            val handleGoogleSignOut: () -> Unit = {
                if (currentUser != null) {
                    signOutGoogle(deps.credentialManager, scope)
                    Toast.makeText(
                        context,
                        "تم تسجيل الخروج من حساب Google مع استمرار العمل محلياً على SQLite.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            val handleBiometricUnlockForStaff: (Long?) -> Unit = { targetStaffId ->
                BiometricUnlockHelper.authenticate(
                    context = context,
                    onSuccess = {
                        viewModel.unlockWithBiometricSuccess(targetStaffId ?: lastUnlockedStaffId)
                    },
                    onError = { errMsg ->
                        Toast.makeText(context, errMsg, Toast.LENGTH_LONG).show()
                    }
                )
            }

            val activeThemeStyle = if (!isSessionReady) deps.initialThemeStyle else uiState.themeStyle
            MamoTheme(themeStyle = activeThemeStyle) {
                when {
                    !isSessionReady -> {
                        WorkshopMetallicLoginLoadingOverlay(
                            reduceMotion = isSystemReduceMotionEnabled(context)
                        )
                    }
                    else -> {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (uiState.activeStaff == null || isAppLocked) {
                                MamoLuxuryLoginScreen(
                                    isDarkTheme = uiState.isDarkTheme,
                                    savedIdentifier = savedIdentifier,
                                    rememberMeInitial = rememberMe,
                                    loginError = loginError,
                                    loginInfoMessage = loginInfoMessage,
                                    shakeTick = shakeTick,
                                    googleEmail = currentUser?.email,
                                    staffList = uiState.staffUsers,
                                    isLoginDataLoading = !isSessionReady,
                                    startWithOpticalTransition = true,
                                    credentialManager = deps.credentialManager,
                                    intruderCameraEnabled = intruderCameraEnabled,
                                    wrongPasswordCaptureTrigger = viewModel.wrongPasswordCaptureTrigger,
                                    onIntruderPhotoCaptured = { viewModel.onIntruderPhotoCaptured(it) },
                                    biometricAvailable = biometricAvailable,
                                    biometricEnabled = backupPrefs.biometricUnlockEnabled,
                                    isAppLocked = isAppLocked,
                                    lastUnlockedStaffId = lastUnlockedStaffId,
                                    firebaseCloudEnabled = backupPrefs.firebaseCloudEnabled,
                                    onBiometricUnlock = { handleBiometricUnlockForStaff(lastUnlockedStaffId) },
                                    onBiometricUnlockForStaff = { staffId -> handleBiometricUnlockForStaff(staffId) },
                                    onToggleTheme = { viewModel.toggleDarkTheme() },
                                    onSelectTheme = { style -> viewModel.selectThemeStyle(style) },
                                    onCodeLogin = { staffId, code ->
                                        viewModel.loginWithAccessCode(staffId, code)
                                    },
                                    onQuickStaffUnlock = { staffId, pass ->
                                        viewModel.loginWithStaffIdAndPassword(staffId, pass)
                                    },
                                    onCredentialsLogin = { id, pass, rem ->
                                        viewModel.loginWithCredentials(id, pass, rem, currentUser?.email)
                                    },
                                    onCreateAccount = { fullName, id, pass, role, ownerPin, onDone ->
                                        viewModel.registerNewAccount(
                                            fullName = fullName,
                                            identifier = id,
                                            password = pass,
                                            role = role,
                                            ownerVerifyPin = ownerPin,
                                            onSuccess = onDone
                                        )
                                    },
                                    onRecoverPassword = { id, newPass, ownerPin, onDone ->
                                        viewModel.recoverPassword(
                                            identifier = id,
                                            newPassword = newPass,
                                            ownerVerifyPin = ownerPin,
                                            googleEmail = currentUser?.email,
                                            onSuccess = onDone
                                        )
                                    },
                                    onEnterGuestMode = { viewModel.enterGuestMode() },
                                    onGoogleAuthSuccess = { viewModel.refreshMyMembership() },
                                    onGoogleAdminShaTrigger = null,
                                    onClearError = { viewModel.clearLoginError() }
                                )
                            } else {
                                MainErpShell(
                                    state = uiState,
                                    viewModel = viewModel,
                                    verifiedAccess = verifiedAccess,
                                    googleEmail = currentUser?.email,
                                    onLockStaff = { viewModel.lockStaffSession() },
                                    onSignOutGoogle = handleGoogleSignOut
                                )
                            }

                            // Elegant animated Welcome Toast Banner after successful verification
                            LaunchedEffect(welcomeMessage) {
                                if (!welcomeMessage.isNullOrBlank()) {
                                    delay(3400)
                                    viewModel.consumeWelcomeMessage()
                                }
                            }
                            AnimatedVisibility(
                                visible = !welcomeMessage.isNullOrBlank() && uiState.activeStaff != null && !isAppLocked,
                                enter = fadeIn() + slideInVertically { -it },
                                exit = fadeOut() + slideOutVertically { -it },
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .safeDrawingPadding()
                                    .padding(top = 12.dp, start = 18.dp, end = 18.dp)
                            ) {
                                val mamoColors = LocalMamoColors.current
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color(0xFF0A1D3D),
                                    border = BorderStroke(1.2.dp, mamoColors.gold)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.VerifiedUser,
                                            contentDescription = null,
                                            tint = mamoColors.gold,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = welcomeMessage.orEmpty(),
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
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
private fun MamoSplashScreen(onSkip: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefsRepo = remember(context) { com.example.data.repository.UserPreferencesRepository(context) }
    val customAudioPath by prefsRepo.splashWelcomeAudioUri.collectAsStateWithLifecycle(initialValue = null)
    val isMutedInitial by prefsRepo.splashAudioMuted.collectAsStateWithLifecycle(initialValue = false)
    val reduceMotion = remember(context) { isSystemReduceMotionEnabled(context) }
    val parallax by rememberWorkshopParallax(
        enabled = !reduceMotion,
        touchOffset = androidx.compose.ui.geometry.Offset.Zero
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0D0B)),
        contentAlignment = Alignment.Center
    ) {
        AlMamoWelcomeSplashStage(
            reduceMotion = reduceMotion,
            isEnglish = false,
            parallax = parallax,
            customAudioPath = customAudioPath,
            isMutedInitial = isMutedInitial,
            onToggleMute = { muted ->
                scope.launch { prefsRepo.setSplashAudioMuted(muted) }
            },
            onSkip = onSkip
        )
    }
}
