package com.chem.practice.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chem.practice.data.local.AppDatabase
import com.chem.practice.data.local.LevelStateEntity
import com.chem.practice.data.model.KpCard
import com.chem.practice.data.model.Question
import com.chem.practice.data.remote.AccountStore
import com.chem.practice.data.remote.ApiResult
import com.chem.practice.data.remote.CloudApi
import com.chem.practice.data.remote.CredentialHash
import com.chem.practice.data.repository.BankRepository
import com.chem.practice.data.repository.RemoteSnapshot
import com.chem.practice.data.repository.SyncCounts
import com.chem.practice.data.repository.SyncDirection
import com.chem.practice.data.repository.SyncRepository
import com.chem.practice.data.repository.SyncResult
import com.chem.practice.data.repository.UserRepository
import com.chem.practice.data.repository.buildWrongBook
import com.chem.practice.data.repository.computeStreak
import com.chem.practice.data.repository.todayString
import com.chem.practice.domain.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** 一次闯关/自由练习/错题库重练的会话上下文 */
data class QuizSession(
    val bank: String,
    val qids: List<String>,
    val idx: Int = 0,
    val correct: Int = 0,
    val answers: Map<Int, Int> = emptyMap(),       // idx -> 选项
    val levelId: String? = null,                   // 闯关为小关 id，其余为空
    val moduleId: String? = null,
    val batchIndex: Int = 0,
    val pass: Double = PASS_RATE,
    val finished: Boolean = false,
    val title: String = "练习",
)

data class HomeStats(
    val rankName: String = "青铜",
    val mastered: Int = 0,
    val total: Int = 0,
    val nextNeed: Int? = null,
    val nextName: String? = null,
    val progress: Float = 0f,
    val balance: Int = 0,
    val streak: Int = 0,
    val todayCount: Int = 0,
    val totalAnswered: Int = 0,
    val correctRate: Int = 0,
)

data class AccountUiState(
    val username: String? = null,
    val serverUrl: String = "",
    val busy: Boolean = false,
)

/** 由用户决定同步方向的弹窗数据。isFirstLogin 只影响文案，处理逻辑相同。 */
data class SyncPrompt(
    val isFirstLogin: Boolean,
    val local: SyncCounts,
    val remote: SyncCounts,
    val remoteAt: Long = 0L,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val appContext = app.applicationContext
    private val account = AccountStore(appContext)
    private val cloudApi = CloudApi()
    private val database = AppDatabase.get(appContext)
    private val bankRepo = BankRepository(appContext)
    private val userRepo = UserRepository(database, account)
    private val syncRepo = SyncRepository(database, account, cloudApi)

    val bank: StateFlow<com.chem.practice.data.model.QuestionBankDto?> = flow { emit(bankRepo.loadBank()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val kpCards: StateFlow<Map<String, KpCard>> = flow { emit(bankRepo.loadKpCards()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val allLevels: StateFlow<List<Level>> = combine(bank, flowOf(bankRepo.moduleOrder)) { b, order ->
        b?.let { buildLevels(it, order) } ?: emptyList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val levels = allLevels

    val levelStates: StateFlow<Map<String, LevelStateEntity>> = userRepo.levelStatesFlow
        .map { list -> list.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())
    private val statesMap get() = levelStates

    private val records = userRepo.recordsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pointEntries: StateFlow<List<com.chem.practice.data.local.PointEntryEntity>> = userRepo.pointEntriesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val timedResults = userRepo.timedResultsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val balance: StateFlow<Int> = userRepo.balanceFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val homeStats: StateFlow<HomeStats> = combine(
        records, pointEntries, bank, balance,
    ) { recs, pts, b, bal ->
        val validIds = b?.let { (it.knowledge + it.experiment + it.exam).map { q -> q.id }.toSet() } ?: emptySet()
        val mastered = recs.filter { it.correct && it.qid in validIds }.map { it.qid }.toSet().size
        val total = b?.let { it.knowledge.size + it.experiment.size + it.exam.size } ?: 0
        val rank = rankOf(mastered, total)
        val today = todayString()
        HomeStats(
            rankName = rank.name, mastered = rank.mastered, total = rank.total,
            nextNeed = rank.nextNeed, nextName = rank.nextName, progress = rank.progress,
            balance = bal, streak = computeStreak(recs, today),
            todayCount = recs.count { it.date == today },
            totalAnswered = recs.size,
            correctRate = if (recs.isEmpty()) 0 else recs.count { it.correct } * 100 / recs.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeStats())

    val wrongBook = records.map { buildWrongBook(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), buildWrongBook(emptyList()))

    /** 计时成绩：按时长分组、每组 TOP 5 展示（对齐网页版 renderTimedRecords） */
    val timedGroups = timedResults.map { list ->
        list.groupBy { it.duration }.toSortedMap()
            .mapValues { (_, v) -> v.sortedWith(compareByDescending<com.chem.practice.data.local.TimedResultEntity> { it.count }.thenByDescending { it.correct }).take(5) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _session = MutableStateFlow<QuizSession?>(null)
    val session: StateFlow<QuizSession?> = _session.asStateFlow()

    private val playedThisRound = mutableSetOf<String>()

    // ---- 账号与同步 ----
    private val _account = MutableStateFlow(
        AccountUiState(username = account.username, serverUrl = account.serverUrl),
    )
    val accountState: StateFlow<AccountUiState> = _account.asStateFlow()

    private val _authMessage = MutableStateFlow<String?>(null)
    val authMessage: StateFlow<String?> = _authMessage.asStateFlow()

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    private val _syncPrompt = MutableStateFlow<SyncPrompt?>(null)
    val syncPrompt: StateFlow<SyncPrompt?> = _syncPrompt.asStateFlow()

    private var pendingRemote: RemoteSnapshot? = null
    private var autoSyncJob: Job? = null

    init {
        if (account.isLoggedIn) {
            viewModelScope.launch { syncNow() }
            // 与网页版 90 秒心跳对齐；答题进行中不打断
            viewModelScope.launch {
                while (isActive) {
                    delay(90_000)
                    if (account.isLoggedIn && _session.value == null) syncNow()
                }
            }
        }
    }

    fun setServerUrl(url: String) {
        account.setServerUrl(url)
        _account.update { it.copy(serverUrl = account.serverUrl) }
    }

    fun dismissAuthMessage() { _authMessage.value = null }
    fun dismissSyncMessage() { _syncMessage.value = null }

    fun login(user: String, password: String) = authenticate(false, user, password)
    fun register(user: String, password: String) = authenticate(true, user, password)

    private fun authenticate(isRegister: Boolean, user: String, password: String) = viewModelScope.launch {
        if (_account.value.busy) return@launch
        val server = account.serverUrl
        val name = user.trim()
        if (name.isEmpty() || password.isEmpty()) {
            _authMessage.value = "请输入用户名和密码"
            return@launch
        }

        _account.update { it.copy(busy = true) }
        _authMessage.value = null
        try {
            val credential = CredentialHash.cloudCredential(password)
            val result = if (isRegister) {
                cloudApi.register(server, name, credential)
            } else {
                cloudApi.login(server, name, credential)
            }
            when (result) {
                is ApiResult.HttpError -> _authMessage.value = result.msg
                is ApiResult.NetworkError -> _authMessage.value = "网络错误：${result.message}"
                is ApiResult.Success -> {
                    val token = result.value.token
                    if (!result.value.ok || token.isNullOrEmpty()) {
                        _authMessage.value = result.value.msg ?: "登录失败"
                        return@launch
                    }
                    account.saveSession(name, token, server)
                    _account.value = AccountUiState(username = name, serverUrl = server)
                    _authMessage.value = if (isRegister) "账号已创建" else "登录成功"

                    if (isRegister) {
                        // 新账号云端四键均为空，本地数据全量上传是唯一合理方向
                        finishSync(syncRepo.push(), "本地数据已上传到云端")
                    } else {
                        inspectAfterLogin()
                    }
                }
            }
        } finally {
            _account.update { it.copy(busy = false) }
        }
    }

    /** 登录已有账号：先读云端快照，再把方向决定权交给用户。 */
    private suspend fun inspectAfterLogin() {
        when (val r = syncRepo.fetchRemote()) {
            is ApiResult.Success -> {
                val local = syncRepo.localCounts()
                val remote = r.value.counts
                if (local.isEmpty && remote.isEmpty) {
                    // 两边都没数据，直接建立基线
                    finishSync(syncRepo.push(), "账号无历史数据，已建立同步")
                    return
                }
                if (local.isEmpty) {
                    // 本机没有任何数据：云端为准，不打扰用户
                    finishSync(syncRepo.pull(r.value), "已从云端同步到本地")
                    return
                }
                pendingRemote = r.value
                _syncPrompt.value = SyncPrompt(
                    isFirstLogin = true, local = local, remote = remote, remoteAt = r.value.updatedAt,
                )
            }
            is ApiResult.HttpError -> _syncMessage.value = "已登录，但读取云端数据失败：${r.msg}"
            is ApiResult.NetworkError -> Unit // 离线：静默，等联网后由心跳补同步
        }
    }

    fun logout() = viewModelScope.launch {
        val token = account.token()
        val server = account.serverUrl
        if (token != null && server.isNotEmpty()) {
            when (val r = cloudApi.logout(server, token)) {
                is ApiResult.Success -> Unit
                else -> Unit // 吊销失败不阻塞本地登出，token 30 天后自然过期
            }
        }
        account.clearSession()
        pendingRemote = null
        _syncPrompt.value = null
        autoSyncJob?.cancel()
        _account.value = AccountUiState(serverUrl = server)
        _syncMessage.value = "已退出登录，本地数据保留"
    }

    /** 立即同步；冲突时不自动覆盖，弹窗让用户决定。 */
    fun syncNow() = viewModelScope.launch {
        when (val r = syncRepo.syncOnce()) {
            is SyncResult.Synced -> _syncMessage.value = if (r.direction == SyncDirection.PULL) {
                "已从云端同步到本地"
            } else {
                "已上传到云端"
            }
            is SyncResult.Conflict -> {
                val fresh = syncRepo.fetchRemote()
                if (fresh is ApiResult.Success) {
                    pendingRemote = fresh.value
                    _syncPrompt.value = SyncPrompt(
                        isFirstLogin = false, local = r.local, remote = r.remote, remoteAt = r.remoteAt,
                    )
                } else {
                    _syncMessage.value = "检测到冲突，但读取云端快照失败"
                }
            }
            is SyncResult.Error -> _syncMessage.value = r.message
            // 离线/网络不可用：静默，攒着的数据等下次联网自动补传
            SyncResult.NetworkError -> Unit
            SyncResult.NoChange, SyncResult.NotLoggedIn -> Unit
        }
    }

    /** 用户选择「用云端覆盖本机」或「用本机覆盖云端」。 */
    fun resolveSyncChoice(useRemote: Boolean) = viewModelScope.launch {
        if (_syncPrompt.value == null) return@launch
        _syncPrompt.value = null
        if (useRemote) {
            val remote = pendingRemote ?: when (val r = syncRepo.fetchRemote()) {
                is ApiResult.Success -> r.value
                is ApiResult.HttpError -> {
                    _syncMessage.value = "读取云端数据失败：${r.msg}"
                    return@launch
                }
                is ApiResult.NetworkError -> return@launch // 离线：静默
            }
            finishSync(syncRepo.pull(remote), "已从云端同步到本地")
        } else {
            finishSync(syncRepo.push(), "已上传到云端")
        }
        pendingRemote = null
    }

    private fun finishSync(result: ApiResult<*>, successText: String) {
        _syncMessage.value = when (result) {
            is ApiResult.Success -> successText
            is ApiResult.HttpError -> "同步失败：${result.msg}"
            // 网络不可用时不提示，等联网后由心跳/自动同步补传
            is ApiResult.NetworkError -> return
        }
    }

    /** 写操作后防抖上传；答题进行中不联网，避免冲突弹窗打断。 */
    private fun scheduleAutoSync() {
        if (!account.isLoggedIn) return
        autoSyncJob?.cancel()
        autoSyncJob = viewModelScope.launch {
            delay(3_000)
            if (_session.value == null) syncNow()
        }
    }

    // ---- 选题 ----
    private fun pickRandom(bankKey: String, module: String? = null, exclude: Set<String>): Question? {
        val b = bank.value ?: return null
        var pool = when (bankKey) {
            "knowledge" -> b.knowledge
            "exam" -> b.exam
            else -> b.experiment
        }
        if (module != null) pool = pool.filter { it.module == module }
        var avail = pool.filterNot { it.id in exclude }
        if (avail.isEmpty()) avail = pool
        return avail.randomOrNull()
    }

    fun startFreeQuiz(bankKey: String) {
        viewModelScope.launch {
            val q = pickRandom(bankKey, exclude = playedThisRound) ?: return@launch
            playedThisRound.add(q.id)
            _session.value = QuizSession(bank = bankKey, qids = listOf(q.id), title = "自由练习 · ${q.module}")
        }
    }

    fun startWrongReview(qid: String) {
        viewModelScope.launch {
            val all = bankRepo.allQuestions()
            val q = all.firstOrNull { it.id == qid } ?: return@launch
            playedThisRound.add(q.id)
            _session.value = QuizSession(bank = q.bank, qids = listOf(q.id), title = "错题重练 · ${q.module}")
        }
    }

    fun startBatch(level: Level, index: Int) {
        val batch = buildBatches(level).getOrNull(index) ?: return
        playedThisRound.clear()
        _session.value = QuizSession(
            bank = level.bank, qids = batch.qids, levelId = batch.id,
            moduleId = level.id, batchIndex = index, pass = level.pass,
            title = "${level.module} · 第${index + 1}关",
        )
    }

    fun currentQuestion(): Question? {
        val s = _session.value ?: return null
        val qid = s.qids.getOrNull(s.idx) ?: return null
        return bank.value?.let { (it.knowledge + it.experiment + it.exam).firstOrNull { q -> q.id == qid } }
    }

    /** 提交答案 → 计分/错题/关卡结算，全部在此串行完成 */
    private var submitting = false

    fun submitAnswer(choice: Int) = viewModelScope.launch {
        if (submitting) return@launch
        submitting = true
        try {
            submitAnswerInternal(choice)
        } finally {
            submitting = false
        }
    }

    private suspend fun submitAnswerInternal(choice: Int) {
        val s = _session.value ?: return
        val q = currentQuestion() ?: return
        val correct = choice == q.answer
        val newlyAwarded = correct && !userRepo.hasEverCorrect(q.id)

        userRepo.recordAnswer(s.bank, q.id, correct)
        if (newlyAwarded) userRepo.addPoints("earn", FIRST_CORRECT_POINTS, "答对：${q.q.take(20)}")

        val newAnswers = s.answers + (s.idx to choice)
        var next = s.copy(answers = newAnswers, correct = s.correct + if (correct) 1 else 0)

        // 闯关模式：全部答完后结算小关 + 模块通关自愈
        if (s.levelId != null && s.idx == s.qids.lastIndex) {
            val moduleLevel = s.moduleId?.let { id -> allLevels.value.firstOrNull { it.id == id } }
            if (moduleLevel == null) {
                _session.value = next.copy(finished = true)
                return
            }
            val batch = buildBatches(moduleLevel).getOrNull(s.batchIndex) ?: run {
                _session.value = next.copy(finished = true)
                return
            }
            val outcome = finalizeBatch(batch, next.correct, true, statesMap.value[s.levelId])
            if (outcome != null) {
                userRepo.saveLevelState(outcome.newState)
                if (outcome.firstClear) userRepo.addPoints("earn", LEVEL_CLEAR_POINTS, "通关：${q.module} 第${s.batchIndex + 1}关")
                // 模块通关检查（此时 statesMap 尚未刷新，用本地 computed map 补上刚存的 batch）
                val localStates = statesMap.value + (batch.id to outcome.newState)
                if (moduleJustCleared(moduleLevel, buildBatches(moduleLevel), localStates)) {
                    val prev = localStates[moduleLevel.id] ?: LevelStateEntity(moduleLevel.id)
                    userRepo.saveLevelState(prev.copy(cleared = true))
                    userRepo.addPoints("earn", LEVEL_CLEAR_POINTS, "通关：${moduleLevel.module}")
                }
            }
            next = next.copy(finished = true)
        }
        _session.value = next
        scheduleAutoSync()
    }

    fun nextQuestion() {
        if (submitting) return
        val s = _session.value ?: return
        if (s.idx < s.qids.lastIndex) {
            _session.value = s.copy(idx = s.idx + 1)
        } else {
            // 闯关模式：结算已在 submitAnswerInternal 完成，关闭会话回到上一界面
            if (s.levelId != null) {
                closeSession()
            } else {
                // 自由练习/错题重练：重新抽取下一批
                startFreeQuiz(s.bank)
            }
        }
    }

    fun previousQuestion() {
        val s = _session.value ?: return
        if (s.idx > 0) _session.value = s.copy(idx = s.idx - 1)
    }

    fun closeSession() {
        _session.value = null
        scheduleAutoSync()
    }

    // ---- 计时模式 ----
    private val _timedTick = MutableStateFlow<Long>(0L)
    val timedTick: StateFlow<Long> = _timedTick.asStateFlow()

    private val _timedProgress = MutableStateFlow(Pair(0, 0)) // count, correct
    val timedProgress: StateFlow<Pair<Int, Int>> = _timedProgress.asStateFlow()

    private var timedEndAt = 0L
    private var timedCount = 0
    private var timedCorrect = 0
    private var timedCurrent: Question? = null
    private var timedBank = "knowledge"
    private var timedJob: kotlinx.coroutines.Job? = null

    fun startTimed(durationMinutes: Int) {
        timedEndAt = System.currentTimeMillis() + durationMinutes * 60_000L
        timedCount = 0; timedCorrect = 0; timedCurrent = null
        _timedProgress.value = Pair(0, 0)
        playedThisRound.clear()
        nextTimedQuestion()
        timedJob?.cancel()
        timedJob = viewModelScope.launch {
            while (true) {
                val remain = timedEndAt - System.currentTimeMillis()
                _timedTick.value = remain.coerceAtLeast(0)
                if (remain <= 0) { endTimed(durationMinutes); break }
                kotlinx.coroutines.delay(1000)
            }
        }
    }

    private fun nextTimedQuestion() {
        val b = bank.value ?: return
        val all = b.knowledge + b.experiment + b.exam
        var avail = all.filterNot { it.id in playedThisRound }
        if (avail.isEmpty()) { playedThisRound.clear(); avail = all }
        val q = avail.randomOrNull() ?: return
        timedCurrent = q
        timedBank = q.bank
        playedThisRound.add(q.id)
    }

    fun timedQuestion(): Question? = timedCurrent

    fun submitTimedAnswer(choice: Int) = viewModelScope.launch {
        val q = timedCurrent ?: return@launch
        val correct = choice == q.answer
        timedCount++
        if (correct) timedCorrect++
        _timedProgress.value = Pair(timedCount, timedCorrect)
        if (correct && !userRepo.hasEverCorrect(q.id)) {
            userRepo.addPoints("earn", FIRST_CORRECT_POINTS, "答对：${q.q.take(20)}")
        }
        userRepo.recordAnswer(timedBank, q.id, correct)
        scheduleAutoSync()
        kotlinx.coroutines.delay(500)
        if (_timedTick.value > 0) nextTimedQuestion()
    }

    private suspend fun endTimed(duration: Int) {
        if (timedCount > 0) userRepo.saveTimedResult(duration, timedCount, timedCorrect)
        timedCurrent = null
        timedJob = null
        scheduleAutoSync()
    }

    fun abortTimed() {
        timedJob?.cancel()
        timedCurrent = null
    }

    // ---- 积分解锁（预留给有需要时） ----
    fun unlockWithPoints(id: String, cost: Int) = viewModelScope.launch {
        if (userRepo.balance() < cost) return@launch
        userRepo.addPoints("spend", cost, "解锁：$id")
        val prev = userRepo.levelState(id) ?: LevelStateEntity(id)
        userRepo.saveLevelState(prev.copy(unlocked = true))
        scheduleAutoSync()
    }
}
