package com.clobrano.deskclock

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clobrano.deskclock.display.DisplayRules
import com.clobrano.deskclock.settings.SettingsScreen
import com.clobrano.deskclock.update.ApkInstaller
import com.clobrano.deskclock.ui.ClockScreen
import com.clobrano.deskclock.ui.DeskClockTheme
import kotlinx.coroutines.launch

/** F4: fullscreen immersive, screen kept on while the app is in front. */
class MainActivity : ComponentActivity() {
    private val viewModel: DeskViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent { DeskClockTheme { DeskClockApp(viewModel) } }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@Composable
private fun DeskClockApp(vm: DeskViewModel) {
    val activity = LocalContext.current as ComponentActivity
    val now by vm.now.collectAsStateWithLifecycle()
    val hasPermission by vm.hasCalendarPermission.collectAsStateWithLifecycle()
    val agenda by vm.agenda.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val isNight by vm.isNight.collectAsStateWithLifecycle()
    val displayPrefs by vm.displayPrefs.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val updateMessage by vm.updateMessage.collectAsStateWithLifecycle()
    // Android 8–9 only: writing to Downloads needs storage permission.
    val storagePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) vm.saveUpdateToDownloads() }
    val saveToDownloads: () -> Unit = {
        val needsAsk = ApkInstaller.needsStoragePermission() &&
            ContextCompat.checkSelfPermission(activity, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        if (needsAsk) storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        else vm.saveUpdateToDownloads()
    }

    var showSettings by rememberSaveable { mutableStateOf(false) }
    var askedOnce by rememberSaveable { mutableStateOf(false) }
    var permanentlyDenied by rememberSaveable { mutableStateOf(false) }
    var signInMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // F1: ask for calendar access; if denied, the clock stays up with a button to grant it.
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        vm.refreshPermission()
        permanentlyDenied = !granted &&
            !activity.shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR)
    }
    val requestPermission = {
        if (permanentlyDenied) {
            activity.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.fromParts("package", activity.packageName, null)),
            )
        } else {
            permissionLauncher.launch(Manifest.permission.READ_CALENDAR)
        }
    }
    LaunchedEffect(Unit) {
        if (!hasPermission && !askedOnce) {
            askedOnce = true
            permissionLauncher.launch(Manifest.permission.READ_CALENDAR)
        }
    }
    LifecycleResumeEffect(Unit) {
        vm.refreshPermission()
        onPauseOrDispose { }
    }

    // F12: Google sign-in consent screen.
    val signInLauncher: ActivityResultLauncher<IntentSenderRequest> = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        signInMessage = vm.completeTasksSignIn(result.data).exceptionOrNull()?.let {
            "Google sign-in was not completed."
        }
    }
    val connectTasks: () -> Unit = {
        signInMessage = null
        scope.launch {
            vm.startTasksSignIn()
                .onSuccess { pending ->
                    if (pending != null) {
                        signInLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                    }
                }
                .onFailure {
                    signInMessage = "Could not start Google sign-in: ${it.message}. " +
                        "See the README for the Google Cloud OAuth setup."
                }
        }
    }

    // F9: at night, also turn the backlight down as far as the phone allows.
    val dimScreen = isNight && !showSettings
    LaunchedEffect(dimScreen) {
        val window = activity.window
        window.attributes = window.attributes.apply {
            screenBrightness = if (dimScreen) 0.01f
            else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
    }

    if (showSettings) {
        BackHandler { showSettings = false }
        LaunchedEffect(Unit) { vm.loadSettingsData() }
        val calendars by vm.calendars.collectAsStateWithLifecycle()
        val calendarIds by vm.calendarIds.collectAsStateWithLifecycle()
        val tasksEnabled by vm.tasksEnabled.collectAsStateWithLifecycle()
        val taskLists by vm.taskLists.collectAsStateWithLifecycle()
        val taskListIds by vm.taskListIds.collectAsStateWithLifecycle()
        val taskListsError by vm.taskListsError.collectAsStateWithLifecycle()
        LaunchedEffect(hasPermission, tasksEnabled) { vm.loadSettingsData() }
        SettingsScreen(
            hasCalendarPermission = hasPermission,
            calendars = calendars,
            selectedCalendarIds = calendarIds,
            tasksEnabled = tasksEnabled,
            taskLists = taskLists,
            selectedTaskListIds = taskListIds,
            taskListsError = taskListsError,
            signInMessage = signInMessage,
            onCalendarChecked = vm::setCalendarChecked,
            onResetCalendars = vm::resetCalendars,
            onTaskListChecked = vm::setTaskListChecked,
            onConnectTasks = connectTasks,
            onDisconnectTasks = vm::disableTasks,
            displayPrefs = displayPrefs,
            onNightEnabled = vm::setNightEnabled,
            onNightWindow = vm::setNightWindow,
            onBurnInShift = vm::setBurnInShift,
            onBlinkColon = vm::setBlinkColon,
            onShowSeconds = vm::setShowSeconds,
            currentVersion = vm.currentVersion,
            checkUpdates = vm.checkUpdates.collectAsStateWithLifecycle().value,
            update = update,
            onCheckUpdates = vm::setCheckUpdates,
            onCheckNow = vm::checkForUpdateNow,
            onDownloadUpdate = vm::downloadUpdate,
            onInstallUpdate = {
                val ready = update as? UpdateState.ReadyToInstall
                if (ready != null) {
                    // Android asks once for permission to install apps from Deskclock.
                    if (ApkInstaller.needsInstallPermission(activity)) {
                        activity.startActivity(ApkInstaller.installPermissionIntent(activity))
                    } else {
                        activity.startActivity(ApkInstaller.installIntent(activity, ready.apk))
                    }
                }
            },
            onSaveToDownloads = saveToDownloads,
            updateMessage = updateMessage,
            onOpenReleasePage = { url ->
                runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            },
            onGrantPermission = requestPermission,
            onDone = { showSettings = false },
        )
    } else {
        ClockScreen(
            now = now,
            hasCalendarPermission = hasPermission,
            agenda = agenda,
            tasks = tasks,
            onGrantPermission = requestPermission,
            onOpenSettings = { showSettings = true },
            night = isNight,
            burnInOffset = DisplayRules.burnInOffset(now, displayPrefs.burnInShift),
            blinkColon = displayPrefs.blinkColon,
            showSeconds = displayPrefs.showSeconds,
            updateVersion = when (val u = update) {
                is UpdateState.Available -> u.release.version
                is UpdateState.Downloading -> u.release.version
                is UpdateState.ReadyToInstall -> u.release.version
                else -> null
            },
        )
    }
}
