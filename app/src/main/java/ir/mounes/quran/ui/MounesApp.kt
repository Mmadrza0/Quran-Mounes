package ir.mounes.quran.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import ir.mounes.quran.AppSettings
import ir.mounes.quran.AppViewModel
import ir.mounes.quran.AuditReport
import ir.mounes.quran.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private data class TabSpec(val label: String, val icon: Int)

private val TABS = listOf(
    TabSpec("صفحه اصلی", R.drawable.ic_home),
    TabSpec("قرآن", R.drawable.ic_book),
    TabSpec("جست‌وجو", R.drawable.ic_search),
    TabSpec("ذخیره‌شده‌ها", R.drawable.ic_bookmark)
)

private val TAB_TITLES = listOf("مونس", "قرآن کریم", "جست‌وجو", "آیات ذخیره‌شده")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MounesApp(vm: AppViewModel) {
    val drawerState = rememberDrawerState(androidx.compose.material3.DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val stateHolder = rememberSaveableStateHolder()
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, vm) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> vm.startActiveSession()
                Lifecycle.Event.ON_PAUSE -> vm.endActiveSession()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) vm.startActiveSession()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            vm.endActiveSession()
        }
    }

    val dark = when (vm.settings.themeMode) {
        AppSettings.THEME_LIGHT -> false
        AppSettings.THEME_DARK -> true
        else -> isSystemInDarkTheme()
    }
    if (!view.isInEditMode) {
        LaunchedEffect(dark) {
            val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
            val controller = WindowInsetsControllerCompat(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    LaunchedEffect(vm.homeMessage) {
        val message = vm.homeMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        vm.clearHomeMessage()
    }

    
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(30_000)
            vm.checkDailyVerse()
        }
    }

    var migrationShown by rememberSaveable { mutableStateOf(false) }
    val report = vm.migrationReport
    if (report != null && report.performed && !migrationShown) {
        AlertDialog(
            onDismissRequest = { migrationShown = true },
            title = { Text("انتقال از نسخه قبل", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column {
                    Text(
                        "${persian(report.savedImported)} آیه ذخیره‌شده و ${persian(report.recentImported)} آیه اخیر از نسخه قبلی منتقل شد.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (report.problems.isNotEmpty()) {
                        Text(
                            report.problems.joinToString("\n"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { migrationShown = true }) { Text("متوجه شدم") } }
        )
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(drawerContainerColor = MaterialTheme.colorScheme.surface) {
                    SettingsDrawer(vm) { scope.launch { drawerState.close() } }
                }
            }
        ) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    CenterAlignedTopAppBar(
                        title = {
                            Text(
                                TAB_TITLES[vm.selectedTab],
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(
                                    painterResource(R.drawable.ic_menu), "تنظیمات",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                },
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        TABS.forEachIndexed { index, tab ->
                            NavigationBarItem(
                                selected = vm.selectedTab == index,
                                onClick = { vm.selectedTab = index },
                                icon = { Icon(painterResource(tab.icon), tab.label) },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            ) { padding ->
                Box(Modifier.padding(padding).fillMaxSize()) {
                    stateHolder.SaveableStateProvider(vm.selectedTab) {
                        when (vm.selectedTab) {
                            0 -> HomeScreen(vm)
                            1 -> QuranScreen(vm)
                            2 -> SearchScreen(vm)
                            else -> SavedScreen(vm)
                        }
                    }
                    if (vm.developerNoticePending) {
                        Surface(
                            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(42.dp)
                                .clickable { vm.showDeveloperNotice() },
                            shape = CircleShape,
                            color = Color(0xFFDDF1DF),
                            contentColor = Color(0xFF286A36),
                            shadowElevation = 5.dp
                        ) { Box(contentAlignment = Alignment.Center) { Text("!", fontSize = 24.sp, style = MaterialTheme.typography.titleLarge) } }
                    }
                    if (vm.activeRecordingVerseId != null || vm.activePlayback != null) {
                        FloatingAudioPanel(vm, Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
            }
        }
    }

    OccurrenceDialogView(vm)
    CompareDialogView(vm)
    vm.auditReport?.let { report ->
        AuditDialog(report) { vm.dismissAudit() }
    }
    if (vm.developerNoticeDialog) {
        AlertDialog(
            onDismissRequest = { vm.dismissDeveloperNotice() },
            title = { Text("پیام توسعه‌دهنده") },
            text = { Text("سلام کاربر عزیز، من محمدرضا غفاری، توسعه‌دهنده این نرم‌افزار هستم. شما می‌توانید از طریق ایمیل khm70439@gmail.com با من در ارتباط باشید. نصائح شما را پذیرا هستم. همچنین می‌توانید برای دریافت آخرین نسخه و پیگیری رفع باگ‌های گزارش‌شده با من در ارتباط باشید.") },
            confirmButton = { TextButton(onClick = { vm.dismissDeveloperNotice() }) { Text("متوجه شدم") } }
        )
    }
}

@Composable
private fun FloatingAudioPanel(vm: AppViewModel, modifier: Modifier = Modifier) {
    val recording = vm.activeRecordingVerseId != null
    Surface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        contentColor = MaterialTheme.colorScheme.onSurface, tonalElevation = 5.dp, shadowElevation = 8.dp) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(if (recording) R.drawable.ic_mic else R.drawable.ic_play), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(formatAudioClock(if (recording) vm.recordingElapsedMillis else vm.playbackPositionMillis.toLong()), style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.width(10.dp))
                Row(Modifier.weight(1f).heightIn(min = 22.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    val bars = if (recording) vm.recordingLevels else List(24) { i -> if (vm.playbackDurationMillis > 0 && i / 24f < vm.playbackPositionMillis.toFloat() / vm.playbackDurationMillis) 0.62f else 0.13f }
                    bars.forEach { level -> Box(Modifier.weight(1f).heightIn(min = (5 + level * 17).dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f + level * 0.65f), RoundedCornerShape(2.dp))) }
                }
                if (recording) {
                    IconButton(onClick = { if (vm.recordingPaused) vm.resumeRecording() else vm.pauseRecording() }, modifier = Modifier.size(38.dp)) {
                        Icon(painterResource(if (vm.recordingPaused) R.drawable.ic_play else R.drawable.ic_pause), if (vm.recordingPaused) "ادامه ضبط" else "مکث ضبط", modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = vm::stopRecording, modifier = Modifier.size(38.dp)) { Icon(painterResource(R.drawable.ic_check), "پایان و ذخیره ضبط", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp)) }
                } else {
                    IconButton(onClick = { if (vm.playbackPaused) vm.resumePlayback() else vm.pausePlayback() }, modifier = Modifier.size(38.dp)) {
                        Icon(painterResource(if (vm.playbackPaused) R.drawable.ic_play else R.drawable.ic_pause), if (vm.playbackPaused) "ادامه پخش" else "مکث پخش", modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = vm::stopPlayback, modifier = Modifier.size(38.dp)) { Icon(painterResource(R.drawable.ic_stop), "توقف پخش", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp)) }
                }
            }
            if (!recording && vm.playbackDurationMillis > 0) {
                Slider(value = vm.playbackPositionMillis.toFloat().coerceIn(0f, vm.playbackDurationMillis.toFloat()), onValueChange = { vm.seekPlayback(it.toInt()) }, valueRange = 0f..vm.playbackDurationMillis.toFloat(), modifier = Modifier.heightIn(max = 28.dp))
            }
        }
    }
}

private fun formatAudioClock(millis: Long): String {
    val seconds = (millis / 1000L).coerceAtLeast(0L)
    return "%02d:%02d".format(seconds / 60L, seconds % 60L)
}

@Composable
private fun AuditDialog(report: AuditReport, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("گزارش صحت داده‌ها", style = MaterialTheme.typography.titleMedium) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(report.checks) { check ->
                    Text(
                        "• $check",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 3.dp)
                    )
                }
                if (report.problems.isNotEmpty()) {
                    item {
                        Text(
                            "مشکلات:",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    items(report.problems) { problem ->
                        Text(
                            "• $problem",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(vertical = 3.dp)
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}
