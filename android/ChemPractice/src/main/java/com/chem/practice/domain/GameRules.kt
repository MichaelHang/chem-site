package com.chem.practice.domain

import com.chem.practice.data.local.LevelStateEntity
import com.chem.practice.data.model.QuestionBankDto
import kotlin.math.ceil

const val BATCH_SIZE = 10
const val PASS_RATE = 0.6
const val MODULE_UNLOCK_COST = 100
const val BATCH_UNLOCK_COST = 50
const val FIRST_CORRECT_POINTS = 5
const val LEVEL_CLEAR_POINTS = 20

/** 关卡：一个模块 → 多个 10 题小关，对齐网页版 buildLevels / buildBatches */
data class Level(
    val id: String,             // knowledge::必修一·基本概念
    val bank: String,
    val module: String,
    val qids: List<String>,
    val pass: Double = PASS_RATE,
)

data class Batch(val level: Level, val index: Int, val qids: List<String>) {
    val id: String get() = "${level.id}#$index"
    val unlockCost: Int get() = BATCH_UNLOCK_COST
}

fun batchId(levelId: String, index: Int) = "$levelId#$index"

fun buildLevels(bank: QuestionBankDto, moduleOrder: Map<String, List<String>>): List<Level> {
    val result = mutableListOf<Level>()
    for ((bankKey, src) in listOf("knowledge" to bank.knowledge, "experiment" to bank.experiment, "exam" to bank.exam)) {
        val groups = src.groupBy({ it.module }, { it.id })
        val order = moduleOrder[bankKey].orEmpty()
        order.forEach { mod ->
            val ids = groups[mod]
            if (!ids.isNullOrEmpty()) result.add(Level("$bankKey::$mod", bankKey, mod, ids, pass = if (bankKey == "exam") 0.8 else PASS_RATE))
        }
        // 兜底：模块表之外的模块
        groups.forEach { (mod, ids) ->
            if (mod !in order && ids.isNotEmpty()) result.add(Level("$bankKey::$mod", bankKey, mod, ids, pass = if (bankKey == "exam") 0.8 else PASS_RATE))
        }
    }
    return result
}

fun buildBatches(level: Level): List<Batch> =
    level.qids.chunked(BATCH_SIZE).mapIndexed { i, ids -> Batch(level, i, ids) }

/** 模块解锁：第一个模块恒开；否则看同库前一模块是否 cleared。积分解锁优先。 */
fun isLevelUnlocked(
    level: Level,
    allLevels: List<Level>,
    states: Map<String, LevelStateEntity>,
): Boolean {
    if (states[level.id]?.unlocked == true) return true
    val same = allLevels.filter { it.bank == level.bank }
    val i = same.indexOfFirst { it.id == level.id }
    if (i <= 0) return true
    return states[same[i - 1].id]?.cleared == true
}

/** 小关解锁：模块未解锁 → 锁；第 0 关恒开；否则看同模块前一小关是否 cleared。 */
fun isBatchUnlocked(
    batch: Batch,
    allLevels: List<Level>,
    states: Map<String, LevelStateEntity>,
): Boolean {
    if (states[batch.id]?.unlocked == true) return true
    if (!isLevelUnlocked(batch.level, allLevels, states)) return false
    if (batch.index <= 0) return true
    return states[batchId(batch.level.id, batch.index - 1)]?.cleared == true
}

/** 段位（对齐网页版 rankOf：掌握度 = 去重答对题数 / 总题数） */
data class RankInfo(
    val name: String,
    val mastered: Int,
    val total: Int,
    val currentNeed: Int,
    val nextNeed: Int?,
    val nextName: String?,
    val progress: Float, // 0..1
)

private val TIERS = listOf(
    "青铜" to 0.0, "白银" to 0.10, "黄金" to 0.30, "铂金" to 0.60, "钻石" to 0.90,
)

fun rankOf(mastered: Int, total: Int): RankInfo {
    var idx = 0
    for (i in TIERS.indices) {
        if (mastered >= ceil(total * TIERS[i].second).toInt()) idx = i
    }
    val curNeed = ceil(total * TIERS[idx].second).toInt()
    val next = TIERS.getOrNull(idx + 1)
    val nextNeed = next?.let { ceil(total * it.second).toInt() }
    val progress = if (nextNeed != null && nextNeed > curNeed) {
        ((mastered - curNeed).toFloat() / (nextNeed - curNeed)).coerceIn(0f, 1f)
    } else 1f
    return RankInfo(TIERS[idx].first, mastered, total, curNeed, nextNeed, next?.first, progress)
}

/** 结算一批时的状态更新：返回是否首次通关（用于 +20）以及是否需要触发模块通关检查。 */
data class BatchOutcome(
    val newState: LevelStateEntity,
    val firstClear: Boolean,
    val passed: Boolean,
)

fun finalizeBatch(
    batch: Batch,
    correct: Int,
    answeredAll: Boolean,
    previous: LevelStateEntity?,
): BatchOutcome? {
    if (!answeredAll) return null
    val total = batch.qids.size
    val rate = correct.toDouble() / total
    val passed = rate >= batch.level.pass
    val prev = previous ?: LevelStateEntity(batch.id)
    val firstClear = !prev.cleared && passed
    return BatchOutcome(
        newState = prev.copy(
            id = batch.id,
            cleared = prev.cleared || passed,
            best = maxOf(prev.best, rate),
            correct = correct,
            total = total,
            plays = prev.plays + 1,
        ),
        firstClear = firstClear,
        passed = passed,
    )
}

/** 模块通关自愈：所有小关都 cleared 且模块未标记 cleared → 触发 +20。 */
fun moduleJustCleared(
    level: Level,
    batches: List<Batch>,
    states: Map<String, LevelStateEntity>,
): Boolean {
    if (batches.isEmpty()) return false
    if (!batches.all { states[it.id]?.cleared == true }) return false
    return states[level.id]?.cleared != true
}
