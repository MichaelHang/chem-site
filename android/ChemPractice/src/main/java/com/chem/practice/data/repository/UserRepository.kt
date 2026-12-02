package com.chem.practice.data.repository

import com.chem.practice.data.local.*
import com.chem.practice.data.remote.LocalChangeTracker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun todayString(): String = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

fun newId(): String = "${System.currentTimeMillis().toString(36)}-${(1000..9999).random()}"

/**
 * 用户状态仓库：对 Room 的薄封装，暴露 Flow 供 UI 订阅。
 * 业务规则（首次答对加分、通关判定、段位）不在这里，在 domain 层。
 */
class UserRepository(
    private val db: AppDatabase,
    private val changeTracker: LocalChangeTracker = object : LocalChangeTracker {
        override fun markDirty() = Unit
    },
) {

    private val records get() = db.answerRecordDao()
    private val points get() = db.pointEntryDao()
    private val levels get() = db.levelStateDao()
    private val timed get() = db.timedResultDao()
    private val deleted get() = db.deletedQuestionDao()

    // ---- 答题记录 ----
    val recordsFlow: Flow<List<AnswerRecordEntity>> = records.allFlow()

    suspend fun hasEverCorrect(qid: String): Boolean = records.everCorrect(qid)

    suspend fun recordAnswer(bank: String, qid: String, correct: Boolean) {
        records.insert(
            AnswerRecordEntity(
                id = newId(),
                bank = bank,
                qid = qid,
                correct = correct,
                date = todayString(),
                score = if (correct) 5 else 0,
            )
        )
        changeTracker.markDirty()
    }

    // ---- 积分 ----
    val balanceFlow: Flow<Int> = points.balanceFlow()

    val pointEntriesFlow: Flow<List<PointEntryEntity>> = points.allFlow()

    suspend fun balance(): Int = points.balance()

    suspend fun addPoints(type: String, amount: Int, reason: String) {
        points.insert(PointEntryEntity(newId(), type, amount, reason, todayString()))
        changeTracker.markDirty()
    }

    // ---- 关卡状态 ----
    val levelStatesFlow: Flow<List<LevelStateEntity>> = levels.allFlow()

    suspend fun levelState(id: String): LevelStateEntity? = levels.get(id)

    suspend fun saveLevelState(state: LevelStateEntity) {
        levels.upsert(state)
        changeTracker.markDirty()
    }

    // ---- 计时成绩 ----
    val timedResultsFlow: Flow<List<TimedResultEntity>> = timed.allFlow()

    /**
     * 保存一轮计时成绩，并按网页版规则剪枝：每个 duration 只保留 TOP 10
     * （排序 count 降序、correct 降序）。API 24 的 SQLite 无窗口函数，故 Kotlin 侧剪枝后整体替换。
     */
    suspend fun saveTimedResult(duration: Int, count: Int, correct: Int) {
        val all = timed.all().toMutableList()
        all.add(TimedResultEntity(newId(), duration, count, correct, todayString()))
        val pruned = all.groupBy { it.duration }
            .values
            .flatMap { group -> group.sortedWith(compareByDescending<TimedResultEntity> { it.count }.thenByDescending { it.correct }).take(10) }
        timed.clear()
        pruned.forEach { timed.insert(it) }
        changeTracker.markDirty()
    }

    // ---- 预留通道：已删除题目 ----
    suspend fun deletedIds(): List<String> = deleted.allIds()

    suspend fun markDeleted(qid: String) {
        deleted.insert(DeletedQuestionEntity(qid))
        // 已删除题目在网页端也是 localStorage 全局数据，不参与四键同步；
        // 但删题会从 records 中移除记录，那个写入由调用方另行触发。
    }
}

/** 把记录列表聚合成错题本视图数据（对齐网页版 wrongBookData） */
data class WrongBookView(
    val pending: List<AnswerRecordEntity>,
    val mastered: List<AnswerRecordEntity>,
)

fun buildWrongBook(records: List<AnswerRecordEntity>): WrongBookView {
    // last[qid] = 最近一次记录（records 已按 rowid ASC 顺序，后者覆盖前者）
    val everWrong = mutableSetOf<String>()
    val last = linkedMapOf<String, AnswerRecordEntity>()
    for (r in records) {
        last[r.qid] = r
        if (!r.correct) everWrong.add(r.qid)
    }
    val ordered = everWrong.mapNotNull { last[it] }.reversed() // 按最近作答倒序
    return WrongBookView(
        pending = ordered.filter { !it.correct },
        mastered = ordered.filter { it.correct },
    )
}

/** 连续答题天数（对齐网页版 computeStreak） */
fun computeStreak(records: List<AnswerRecordEntity>, today: String = todayString()): Int {
    val dates = records.map { it.date }.toSet()
    if (dates.isEmpty()) return 0
    val cal = java.util.Calendar.getInstance()
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    fun shrink(days: Int): String {
        cal.time = fmt.parse(today)!!
        cal.add(java.util.Calendar.DAY_OF_MONTH, -days)
        return fmt.format(cal.time)
    }
    var cursor = 0
    if (!dates.contains(shrink(0))) {
        if (!dates.contains(shrink(1))) return 0
        cursor = 1
    }
    var count = 0
    while (dates.contains(shrink(cursor))) {
        count++
        cursor++
    }
    return count
}

/** 积分余额曲线（对齐网页版 balanceSeries） */
fun balanceSeries(entries: List<PointEntryEntity>): List<Pair<String, Int>> {
    val sorted = entries.sortedBy { it.date }
    var run = 0
    val map = linkedMapOf<String, Int>()
    for (p in sorted) {
        run += if (p.type == "earn") p.amount else -p.amount
        map[p.date] = run
    }
    return map.toList()
}
