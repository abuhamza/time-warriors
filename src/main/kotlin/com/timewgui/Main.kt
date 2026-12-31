package com.timewgui

import com.timewgui.domain.text.English
import com.timewgui.domain.text.Phrase
import com.timewgui.domain.text.Texts
import com.timewgui.ui.components.AboutDialog
import com.timewgui.ui.components.focusRing
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.ui.focus.focusProperties
import androidx.compose.material3.Text
import com.timewgui.ui.components.TimewIconButton
import com.timewgui.ui.components.TimewIcons
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberWindowState
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.repository.TaskRepository
import com.timewgui.domain.system.readSystemIsDark
import com.timewgui.mcp.runMcpServer
import com.timewgui.ui.components.IdleDialog
import com.timewgui.ui.components.MissingTimewDialog
import com.timewgui.ui.components.Sidebar
import com.timewgui.ui.components.StartTimerDialog
import com.timewgui.ui.components.TopBar
import com.timewgui.ui.components.createTimerTrayIcon
import com.timewgui.ui.components.formatDurationCompact
import com.timewgui.ui.components.loadAppIcon
import com.timewgui.ui.components.rememberMinute
import com.timewgui.ui.components.rememberToday
import com.timewgui.ui.components.requestSoon
import com.timewgui.ui.navigation.Screen
import com.timewgui.ui.screens.DashboardScreen
import com.timewgui.ui.screens.ReportsScreen
import com.timewgui.ui.screens.SettingsScreen
import com.timewgui.ui.screens.TagsScreen
import com.timewgui.ui.screens.TasksScreen
import com.timewgui.ui.screens.TimelineScreen
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewGuiTheme
import com.timewgui.viewmodel.AppState
import com.timewgui.viewmodel.IdleViewModel
import com.timewgui.viewmodel.LaunchAtLoginViewModel
import com.timewgui.viewmodel.Message
import com.timewgui.viewmodel.OvertimeViewModel
import com.timewgui.viewmodel.ReportViewModel
import com.timewgui.viewmodel.TagViewModel
import com.timewgui.viewmodel.TaskViewModel
import com.timewgui.viewmodel.TimelineViewModel
import com.timewgui.viewmodel.TimerViewModel
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

fun main(args: Array<String>) {
    // An AI app starts the packaged app this way. Nothing of the window may be loaded then.
    if ("--mcp" in args) {
        runMcpServer()
        return
    }

    // Set macOS dock icon before any AWT/Swing initialization
    try {
        val iconUrl = Thread.currentThread().contextClassLoader.getResource("icon.png")
        if (iconUrl != null) {
            val image = javax.imageio.ImageIO.read(iconUrl)
            if (java.awt.Taskbar.isTaskbarSupported()) {
                java.awt.Taskbar.getTaskbar().iconImage = image
            }
        }
    } catch (_: Exception) {
        // Taskbar API not available on this platform
    }

    application {
    val timewAvailable = remember {
        TimewCli.ensureInitialized()
        TimewCli.isAvailable()
    }
    val appState = remember {
        AppState().also { state ->
            // Before the first picture, so that a dark window doesn't start light. A slow answer comes with the reading below.
            if (state.isDarkTheme == null) state.systemIsDark = runBlocking { readSystemIsDark(limit = 300.milliseconds) }
        }
    }
    val texts: Texts = English
    val showLoadError = { text: Phrase -> appState.showError(text, answersAction = false) }
    val timerViewModel = remember {
        TimerViewModel(appState.timewCli, showLoadError) { appState.showError(it) }
    }
    val timelineViewModel = remember {
        TimelineViewModel(appState.timewCli, showLoadError) { appState.showError(it) }
    }
    val tagViewModel = remember { TagViewModel(appState.timewCli, onError = showLoadError) }
    val taskRepository = remember { TaskRepository() }
    val taskViewModel = remember {
        TaskViewModel(taskRepository, appState.timewCli, onLoadError = showLoadError) { appState.showError(it) }
    }
    val overtimeViewModel = remember {
        OvertimeViewModel(appState.timewCli, appState, showLoadError)
    }
    val idleViewModel = remember {
        IdleViewModel(appState.timewCli, timerViewModel, appState) { appState.showError(it) }
    }
    val reportViewModel = remember { ReportViewModel(appState.timewCli) }
    val launchAtLoginViewModel = remember {
        LaunchAtLoginViewModel { appState.showError(it) }
    }

    var showStartTimerDialog by remember { mutableStateOf(false) }
    var isWindowVisible by remember { mutableStateOf(true) }
    var isQuitting by remember { mutableStateOf(false) }
    val quitScope = rememberCoroutineScope()
    var recentTagSets by remember { mutableStateOf<List<List<String>>>(emptyList()) }

    /** The only way to end the app, as changes that are still being stored would be lost. */
    fun quit() {
        if (isQuitting) return
        isQuitting = true
        quitScope.launch {
            taskViewModel.finishChanges()
            exitApplication()
        }
    }

    val appIcon = remember { loadAppIcon() }

    // The desktop may change with the time of day
    LaunchedEffect(appState.isDarkTheme, isWindowVisible) {
        while (appState.isDarkTheme == null && isWindowVisible) {
            appState.systemIsDark = readSystemIsDark()
            delay(1.minutes)
        }
    }

    // Reload the interval lists when a timer starts, stops or is replaced by another, and every minute: something may be
    // changed in the terminal beside the window. What is there at the start is loaded by the first screen.
    val minute by rememberMinute(timerViewModel)
    LaunchedEffect(Unit) {
        snapshotFlow { (timerViewModel.activeInterval to minute).takeIf { timerViewModel.hasAnswered } }
            .filterNotNull().drop(1).collect { timelineViewModel.refreshIntervals() }
    }

    // New tags should be suggested right away. The first load is the view model's own.
    LaunchedEffect(Unit) {
        snapshotFlow { (timerViewModel.activeInterval to timelineViewModel.changes).takeIf { timerViewModel.hasAnswered } }
            .filterNotNull().drop(1).collect { tagViewModel.refreshTags() }
    }
    LaunchedEffect(timelineViewModel.intervals) { tagViewModel.noticeTags(timelineViewModel.intervals) }

    // Wherever its timer was started, a task belongs to the day on which it is worked on
    val today = rememberToday()
    LaunchedEffect(timerViewModel.activeInterval?.let { it.start to it.tags }, today) {
        taskViewModel.noticeRunning(timerViewModel.activeInterval, today)
        taskViewModel.generateInstancesForToday()
    }

    // Show the right elapsed time after the running interval's start was changed on the timeline
    val shownTimerStart = timelineViewModel.intervals.find { it.isActive }?.start
    LaunchedEffect(shownTimerStart) {
        if (shownTimerStart != null && timerViewModel.isRunning && shownTimerStart != timerViewModel.activeInterval?.start) {
            timerViewModel.refreshActiveState()
        }
    }

    // Auto-sync absence.io on launch when enabled
    LaunchedEffect(Unit) {
        if (appState.absenceIoEnabled) {
            overtimeViewModel.syncAbsences()
        }
    }

    // Fetch recent tag combinations for tray quick-start menu
    LaunchedEffect(timerViewModel.hasAnswered, timerViewModel.isRunning) {
        if (!timerViewModel.hasAnswered) return@LaunchedEffect
        appState.timewCli.exportIntervals(":week")
            .onSuccess { intervals ->
                recentTagSets = intervals
                    .sortedByDescending { it.start }
                    .map { it.tags.sorted() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(5)
            }
    }

    // Dynamic tray icon — shows elapsed time as text when running
    val trayIcon = remember(timerViewModel.isRunning, timerViewModel.elapsedTime.inWholeMinutes) {
        if (timerViewModel.isRunning) {
            createTimerTrayIcon(formatDurationCompact(timerViewModel.elapsedTime))
        } else {
            appIcon
        }
    } ?: appIcon

    // Idle dialog — separate always-on-top window so it interrupts the user
    if (idleViewModel.isIdleDialogShowing && !isQuitting) {
        Window(
            onCloseRequest = { idleViewModel.keepTracking() },
            title = texts.timer.awayTitle,
            alwaysOnTop = true,
            resizable = false,
            focusable = true,
            state = rememberWindowState(
                width = 560.dp,
                height = 280.dp,
                position = WindowPosition.Aligned(Alignment.Center)
            )
        ) {
            TimewGuiTheme(appState.theme, darkTheme = appState.isDark, texts = texts) {
                IdleDialog(
                    idleDurationMinutes = idleViewModel.idleDurationMinutes,
                    onKeepTracking = { idleViewModel.keepTracking() },
                    onPauseAndResume = { idleViewModel.pauseAndResume() },
                    onStopTimer = { idleViewModel.discardIdleTime() }
                )
            }
        }
    }

    // System tray — lets user control timer without opening the window
    trayIcon?.let { icon ->
        Tray(
            icon = icon,
            tooltip = if (timerViewModel.isRunning) {
                "TimewGUI \u2014 ${formatDurationCompact(timerViewModel.elapsedTime)}"
            } else {
                "TimewGUI"
            },
            onAction = { isWindowVisible = true },
            menu = {
                if (timerViewModel.isRunning) {
                    Item(
                        "\u25CF " + texts.timer.trayTracking(formatDurationCompact(timerViewModel.elapsedTime)),
                        enabled = false,
                        onClick = {}
                    )
                    timerViewModel.activeInterval?.tags?.takeIf { it.isNotEmpty() }?.let { tags ->
                        Item(
                            "   ${tags.joinToString(", ")}",
                            enabled = false,
                            onClick = {}
                        )
                    }
                    Separator()
                    Item(texts.timer.trayStop) { timerViewModel.stopTimer() }
                } else if (!timerViewModel.hasAnswered || timerViewModel.loadFailed) {
                    val text = if (timerViewModel.hasAnswered) texts.timer.notLoaded else texts.common.loading
                    Item(text, enabled = false, onClick = {})
                } else {
                    Item("\u25CB " + texts.timer.trayIdle, enabled = false, onClick = {})
                    Separator()
                    Item(texts.timer.trayStart) {
                        isWindowVisible = true
                        showStartTimerDialog = true
                    }
                }

                if (recentTagSets.isNotEmpty()) {
                    Separator()
                    Menu(texts.timer.trayQuickStart) {
                        recentTagSets.forEach { tags ->
                            Item(tags.joinToString(", ")) {
                                timerViewModel.startTimer(tags)
                            }
                        }
                    }
                }

                Separator()
                if (!isWindowVisible) {
                    Item(texts.timer.trayShowWindow) { isWindowVisible = true }
                }
                Item(texts.timer.trayQuit) { quit() }
            }
        )
    }

    val windowState = rememberWindowState(size = appState.windowSize.let { (width, height) -> DpSize(width.dp, height.dp) })
    LaunchedEffect(windowState.size) {
        delay(500)
        if (windowState.placement == WindowPlacement.Floating) {
            appState.saveWindowSize(windowState.size.width.value.toInt(), windowState.size.height.value.toInt())
        }
    }

    Window(
        // Hidden at once, even if quitting has to wait
        visible = isWindowVisible && !isQuitting,
        // Without a tray nothing could bring a hidden window back. The timer runs on in timew either way.
        onCloseRequest = { if (isTraySupported) isWindowVisible = false else quit() },
        title = "TimewGUI",
        icon = appIcon,
        state = windowState
    ) {
        TimewGuiTheme(appState.theme, darkTheme = appState.isDark, texts = texts) {
            val snackbarHostState = remember { SnackbarHostState() }
            val tagPalette = LocalTimewColors.current.tagColors
            SideEffect { tagViewModel.usePalette(tagPalette) }
            LaunchedEffect(Unit) { window.minimumSize = java.awt.Dimension(720, 520) }

            // Data may have been changed in the terminal meanwhile
            val isFocused = LocalWindowInfo.current.isWindowFocused
            LaunchedEffect(isFocused) {
                if (isFocused) {
                    timerViewModel.refreshActiveState()
                    timelineViewModel.refreshIntervals()
                }
            }

            var messageHasFocus by remember { mutableStateOf(false) }
            val timerButtonFocus = remember { FocusRequester() }
            val focusScope = rememberCoroutineScope()
            LaunchedEffect(appState.message) {
                val message = appState.message ?: return@LaunchedEffect
                snackbarHostState.showSnackbar(ShownMessage(message))
                if (messageHasFocus) focusScope.launch { timerButtonFocus.requestSoon() }
                appState.clear(message)
            }

            // When the used control is gone and nothing else took the focus, the page takes it, or Tab would start over at
            // the sidebar. No button does, as another Enter would then stop the timer, for example.
            val pageFocus = remember { FocusRequester() }
            var pageTakesFocus by remember { mutableStateOf(false) }
            var pageHasFocus by remember { mutableStateOf(false) }
            var hasFocus by remember { mutableStateOf(false) }
            var hadFocus by remember { mutableStateOf(false) }
            LaunchedEffect(hasFocus, isFocused) {
                if (hasFocus || !isFocused) {
                    hadFocus = hasFocus && isFocused
                } else if (hadFocus) {
                    delay(400)
                    pageTakesFocus = true
                    if (!pageFocus.requestSoon()) pageTakesFocus = false
                }
            }

            var newTaskRequested by remember { mutableStateOf(false) }
            var showAboutDialog by remember { mutableStateOf(false) }
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .onFocusChanged { hasFocus = it.hasFocus }
                    .onKeyEvent {
                        // There is no text field on the page itself, and dialogs keep their keys
                        val isShortcut = appState.currentScreen == Screen.TASKS && it.type == KeyEventType.KeyDown && it.key == Key.N &&
                            !it.isCtrlPressed && !it.isAltPressed && !it.isMetaPressed
                        if (isShortcut) newTaskRequested = true
                        isShortcut
                    }
            ) {
            val roomForSidebar = maxWidth >= 900.dp
            Row(modifier = Modifier.fillMaxSize()) {
                Sidebar(
                    currentScreen = appState.currentScreen,
                    expanded = appState.sidebarExpanded && roomForSidebar,
                    onScreenSelected = { appState.navigateTo(it) },
                    onToggleExpanded = if (roomForSidebar) appState::toggleSidebar else null,
                    onShowAbout = { showAboutDialog = true }
                )
                // Room for a message, so that it doesn't cover the last row
                val messageHeight = if (snackbarHostState.currentSnackbarData != null) 72.dp else 0.dp
                Column(modifier = Modifier.weight(1f).background(LocalTimewColors.current.bgPrimary).padding(bottom = messageHeight)) {
                    TopBar(
                        isTimerRunning = timerViewModel.isRunning,
                        elapsedTime = formatDurationCompact(timerViewModel.elapsedTime),
                        activeTags = timerViewModel.activeInterval?.tags ?: emptyList(),
                        onStartClick = { showStartTimerDialog = true },
                        onStopClick = { timerViewModel.stopTimer() },
                        loadFailed = timerViewModel.loadFailed,
                        isStopping = timerViewModel.isStopping,
                        isLoading = !timerViewModel.hasAnswered,
                        onRetry = {
                            timerViewModel.refreshActiveState()
                            timelineViewModel.refreshIntervals()
                        },
                        buttonModifier = Modifier.focusRequester(timerButtonFocus)
                    )
                    val pageModifier = Modifier
                        .weight(1f)
                        .focusRing(pageHasFocus)
                        .focusRequester(pageFocus)
                        .onFocusChanged {
                            if (pageHasFocus && !it.isFocused) pageTakesFocus = false
                            pageHasFocus = it.isFocused
                        }
                        // Not a stop for Tab
                        .focusProperties { canFocus = pageTakesFocus }
                        .focusable()
                        .semantics { contentDescription = appState.currentScreen.title(texts) }
                    when (appState.currentScreen) {
                        Screen.DASHBOARD -> DashboardScreen(
                            timerViewModel = timerViewModel,
                            timelineViewModel = timelineViewModel,
                            tagViewModel = tagViewModel,
                            overtimeViewModel = overtimeViewModel,
                            taskViewModel = taskViewModel,
                            appState = appState,
                            onStartTimer = { showStartTimerDialog = true },
                            onContinueInterval = { interval ->
                                timerViewModel.continueTimer(interval)
                                // Also when it is refused: the clicked row was out of date
                                timelineViewModel.refreshIntervals()
                            },
                            onStopTimer = { interval ->
                                timerViewModel.stopTimer(interval)
                                timelineViewModel.refreshIntervals()
                            },
                            modifier = pageModifier
                        )
                        Screen.TIMELINE -> TimelineScreen(
                            timelineViewModel = timelineViewModel,
                            tagViewModel = tagViewModel,
                            rules = appState.targetRules(),
                            initialDate = appState.timelineDate,
                            modifier = pageModifier
                        )
                        Screen.REPORTS -> ReportsScreen(
                            appState = appState,
                            timelineViewModel = timelineViewModel,
                            timerViewModel = timerViewModel,
                            tagViewModel = tagViewModel,
                            reportViewModel = reportViewModel,
                            modifier = pageModifier
                        )
                        Screen.TAGS -> TagsScreen(
                            tagViewModel = tagViewModel,
                            timerViewModel = timerViewModel,
                            modifier = pageModifier
                        )
                        Screen.TASKS -> TasksScreen(
                            taskViewModel = taskViewModel,
                            timerViewModel = timerViewModel,
                            tagViewModel = tagViewModel,
                            appState = appState,
                            createRequested = newTaskRequested,
                            onCreateShown = { newTaskRequested = false },
                            modifier = pageModifier
                        )
                        Screen.SETTINGS -> SettingsScreen(
                            appState = appState,
                            tagViewModel = tagViewModel,
                            overtimeViewModel = overtimeViewModel,
                            idleViewModel = idleViewModel,
                            launchAtLoginViewModel = launchAtLoginViewModel,
                            modifier = pageModifier
                        )
                    }
                }
            }

            if (showStartTimerDialog) {
                StartTimerDialog(
                    availableTags = tagViewModel.activeTags,
                    onStart = timerViewModel::start,
                    onDismiss = {
                        showStartTimerDialog = false
                        // What opened the dialog may be gone now
                        if (timerViewModel.isRunning) focusScope.launch { timerButtonFocus.requestSoon() }
                    }
                )
            }

            if (showAboutDialog) AboutDialog(appState.timewCli::version, onDismiss = { showAboutDialog = false })

            SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter)) { data ->
                val colors = LocalTimewColors.current
                val message = (data.visuals as ShownMessage).said.text.say(texts)
                // Screen readers only read out what gets the focus
                val focus = remember { FocusRequester() }
                var focused by remember { mutableStateOf(false) }
                LaunchedEffect(data) { if (appState.message?.answersAction == true) focus.requestSoon() }
                Snackbar(
                    dismissAction = { TimewIconButton(TimewIcons.Close, texts.common.dismiss, data::dismiss, tint = colors.bgPrimary) },
                    modifier = Modifier
                        .padding(12.dp)
                        .onFocusChanged { focused = it.isFocused; messageHasFocus = it.hasFocus }
                        .focusRequester(focus)
                        .onKeyEvent { event ->
                            (event.key == Key.Escape && event.type == KeyEventType.KeyDown).also { if (it) data.dismiss() }
                        }
                        .then(if (focused) Modifier.border(2.dp, colors.accentText, RoundedCornerShape(4.dp)) else Modifier)
                        .focusable()
                        .semantics { contentDescription = message },
                    containerColor = colors.textPrimary,
                    contentColor = colors.bgPrimary
                ) { Text(message) }
            }
            }

            if (!timewAvailable) MissingTimewDialog(onQuit = ::quit)
        }
    }
    }
}

/** A message in the bar at the bottom. It is put into words when it is drawn, so that it follows the language. */
private class ShownMessage(val said: Message) : SnackbarVisuals {
    override val message get() = said.text.english
    override val actionLabel = null
    override val withDismissAction = true

    /** The screens say themselves when they are out of date. */
    override val duration = if (said.answersAction) SnackbarDuration.Indefinite else SnackbarDuration.Long
}
