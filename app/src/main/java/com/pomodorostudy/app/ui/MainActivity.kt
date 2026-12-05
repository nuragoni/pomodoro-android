package com.pomodorostudy.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.pomodorostudy.app.PomodoroApp
import com.pomodorostudy.app.core.Analytics
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val cfg by PomodoroApp.instance.settings.cfg.collectAsState()
            AppTheme(cfg) { Root() }
        }
    }
}

@Composable
private fun Root() {
    val app = PomodoroApp.instance; val ctx = androidx.compose.ui.platform.LocalContext.current
    var tab by remember { mutableIntStateOf(0) }; var focus by remember { mutableStateOf(false) }
    var showSummary by remember { mutableStateOf(false) }
    val dark = LocalDark.current; val bg = MaterialTheme.colorScheme.background; val view = LocalView.current

    SideEffect {   // status bar follows the theme; screen stays on during focus mode
        val w = (ctx as ComponentActivity).window
        w.statusBarColor = bg.toArgb(); w.navigationBarColor = bg.toArgb()
        WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
        view.keepScreenOn = focus
    }

    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    Scaffold(containerColor = bg, bottomBar = {
        if (!focus) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
            val items = listOf("Timer" to Icons.Default.Home, "Analytics" to Icons.Default.DateRange, "History" to Icons.Default.List, "Goals" to Icons.Default.Star, "Settings" to Icons.Default.Settings)
            items.forEachIndexed { i, (name, icon) -> NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(icon, name) }, label = { Text(name, maxLines = 1) }) }
        }
    }) { pad ->
        androidx.compose.foundation.layout.Box(Modifier.padding(pad)) {
            when (tab) {
                0 -> DashboardScreen(focus, { focus = !focus }, { tab = it; focus = false }, { showSummary = true })
                1 -> AnalyticsScreen()
                2 -> HistoryScreen()
                3 -> GoalsScreen()
                else -> SettingsScreen { }
            }
        }
    }

    if (showSummary) {
        val sessions by app.sessions.collectAsState(); val cfg by app.settings.cfg.collectAsState()
        val today = LocalDate.now(); val s = Analytics.dailySummary(sessions, today, cfg.goalDailyHours * 3600.0)
        val diff = s.stats.studySeconds - s.prevSeconds
        AlertDialog(onDismissRequest = { showSummary = false }, title = { Text("Today: ${Analytics.fmtHm(s.stats.studySeconds)} studied") },
            text = { Text("Completed sessions: ${s.stats.completed}\nBreaks taken: ${s.stats.breaks}\nDaily goal: " + (if (s.goalMet) "achieved ✓" else "not reached") +
                "\nMost productive period: ${s.bestPeriod}\nVs previous day: " + (if (Math.abs(diff) < 60) "same" else "${Analytics.fmtHm(Math.abs(diff))} ${if (diff > 0) "more" else "less"}")) },
            confirmButton = { TextButton({ showSummary = false }) { Text("Close") } })
    }
}
