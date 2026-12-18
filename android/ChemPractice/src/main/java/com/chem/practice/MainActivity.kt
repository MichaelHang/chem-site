package com.chem.practice

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*
import com.chem.practice.data.model.KpCard
import com.chem.practice.domain.Level
import com.chem.practice.ui.components.KpCardSheet
import com.chem.practice.ui.components.SyncConflictDialog
import com.chem.practice.ui.screens.*
import com.chem.practice.ui.theme.*
import com.chem.practice.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ChemTheme {
                AppRoot()
            }
        }
    }
}

@Composable
private fun AppRoot(vm: MainViewModel = viewModel()) {
    val navController = rememberNavController()
    val session by vm.session.collectAsState()
    val kpCards by vm.kpCards.collectAsState()
    val levels by vm.levels.collectAsState()
    val states by vm.levelStates.collectAsState()
    val balance by vm.balance.collectAsState()
    val stats by vm.homeStats.collectAsState()
    val wrongBook by vm.wrongBook.collectAsState()
    val timedGroups by vm.timedGroups.collectAsState()
    val timedTick by vm.timedTick.collectAsState()
    val timedProgress by vm.timedProgress.collectAsState()
    val bank by vm.bank.collectAsState()
    val account by vm.accountState.collectAsState()
    val authMessage by vm.authMessage.collectAsState()
    val syncMessage by vm.syncMessage.collectAsState()
    val syncPrompt by vm.syncPrompt.collectAsState()

    var kpSheet by remember { mutableStateOf<KpCard?>(null) }
    var batchSheet by remember { mutableStateOf<Level?>(null) }
    var timedActive by remember { mutableStateOf(false) }
    var timedDuration by remember { mutableIntStateOf(5) }

    val allQuestions = remember(bank) { bank?.let { it.knowledge + it.experiment + it.exam } ?: emptyList() }

    // 登录墙：未登录直接进登录页，无法跳过；登录成功后 account.username 更新，自动进入主界面。
    if (account.username == null) {
        AuthScreen(
            busy = account.busy,
            message = authMessage,
            onLogin = { u, p -> vm.login(u, p) },
            onRegister = { u, p -> vm.register(u, p) },
        )
        return
    }

    Scaffold(
        bottomBar = {
            if (session == null && !timedActive) {
                NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
                    data class NavItem(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)
                    val items = listOf(
                        NavItem("home", "首页", Icons.Filled.Home),
                        NavItem("timed", "计时", Icons.Filled.Timer),
                        NavItem("wrong", "错题本", Icons.Filled.Bookmark),
                        NavItem("profile", "我的", Icons.Filled.Person),
                    )
                    val current = navController.currentBackStackEntryAsState().value?.destination
                    items.forEach { item ->
                        NavigationBarItem(
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label, fontSize = 11.sp) },
                            selected = current?.hierarchy?.any { it.route == item.route } == true,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Brand, selectedTextColor = Brand,
                                unselectedIconColor = TextMuted, unselectedTextColor = TextMuted,
                                indicatorColor = Color.Transparent,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when {
                session != null -> {
                    val s = session!!
                    QuizScreen(
                        session = s,
                        question = vm.currentQuestion(),
                        kpCards = kpCards,
                        onSubmit = { vm.submitAnswer(it) },
                        onNext = { vm.nextQuestion() },
                        onPrev = { vm.previousQuestion() },
                        onClose = {
                            if (s.levelId != null && !s.finished) {
                                // 闯关未答完直接退出不结算，与网页版一致
                            }
                            vm.closeSession()
                        },
                        onKpClick = { kpSheet = it },
                    )
                }

                timedActive -> {
                    TimedActiveScreen(
                        remainMs = timedTick,
                        count = timedProgress.first,
                        correct = timedProgress.second,
                        question = vm.timedQuestion(),
                        onSubmit = { vm.submitTimedAnswer(it) },
                        onAbort = { vm.abortTimed(); timedActive = false },
                    )
                }

                else -> {
                    NavHost(navController, startDestination = "home") {
                        composable("home") {
                            HomeScreen(
                                stats = stats,
                                levels = levels,
                                states = states,
                                balance = balance,
                                onOpenLevel = { level, unlocked -> if (unlocked) batchSheet = level else vm.unlockWithPoints(level.id, 100) },
                                onUnlock = { id, cost -> vm.unlockWithPoints(id, cost) },
                                onFreeQuiz = { vm.startFreeQuiz(it) },
                                onNavigate = { navController.navigate(it) },
                            )
                        }
                        composable("timed") {
                            TimedSetupScreen(groups = timedGroups, onStart = { dur -> timedDuration = dur; vm.startTimed(dur); timedActive = true })
                        }
                        composable("wrong") {
                            WrongBookScreen(wrongBook = wrongBook, questions = allQuestions, onReview = { vm.startWrongReview(it) })
                        }
                        composable("profile") {
                            ProfileScreen(
                                stats = stats,
                                clearedModules = states.values.count { it.cleared && !it.id.contains('#') },
                                totalModules = levels.size,
                                account = account,
                                syncMessage = syncMessage,
                                onLogin = { /* 登录墙已保证进入此页时已登录 */ },
                                onSyncNow = { vm.syncNow() },
                                onLogout = { vm.logout() },
                            )
                        }
                    }
                }
            }

            batchSheet?.let { level ->
                BatchListSheet(
                    level = level, allLevels = levels, states = states, balance = balance,
                    onStart = { i -> batchSheet = null; vm.startBatch(level, i) },
                    onUnlock = { id, cost -> vm.unlockWithPoints(id, cost) },
                    onDismiss = { batchSheet = null },
                )
            }
            kpSheet?.let { KpCardSheet(it) { kpSheet = null } }

            // 答题/计时中不弹同步冲突，等会话结束再问，避免打断操作
            if (session == null && !timedActive) {
                syncPrompt?.let { prompt ->
                    SyncConflictDialog(
                        prompt = prompt,
                        onUseRemote = { vm.resolveSyncChoice(true) },
                        onUseLocal = { vm.resolveSyncChoice(false) },
                    )
                }
            }
        }
    }
}
