package com.chem.practice.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 答题记录。对应网页版 records 中的一条：
 * { id, bank, qid, correct, date, score }
 */
@Entity(tableName = "answer_records", indices = [Index("qid"), Index("date")])
data class AnswerRecordEntity(
    @PrimaryKey val id: String,
    val bank: String,          // knowledge / experiment
    val qid: String,
    val correct: Boolean,
    val date: String,          // yyyy-MM-dd
    val score: Int,
)

/** 积分流水。type = earn / spend */
@Entity(tableName = "point_entries", indices = [Index("date")])
data class PointEntryEntity(
    @PrimaryKey val id: String,
    val type: String,
    val amount: Int,
    val reason: String,
    val date: String,
)

/**
 * 关卡状态。id 既可能是模块 id（knowledge::必修一·基本概念），
 * 也可能是小关 id（knowledge::必修一·基本概念#0）。
 * cleared / unlocked / best / correct / total / plays 与网页版同义。
 */
@Entity(tableName = "level_states")
data class LevelStateEntity(
    @PrimaryKey val id: String,
    val cleared: Boolean = false,
    val unlocked: Boolean = false,   // 积分解锁，永久有效
    val best: Double = 0.0,
    val correct: Int = 0,
    val total: Int = 0,
    val plays: Int = 0,
)

/** 计时成绩。每个时长保留 TOP 10（按 count 降序、correct 降序） */
@Entity(tableName = "timed_results", indices = [Index("duration")])
data class TimedResultEntity(
    @PrimaryKey val id: String,
    val duration: Int,
    val count: Int,
    val correct: Int,
    val date: String,
)

/** 预留通道：永久删除的题目 id（网页版 K.del 对应），当前 UI 不暴露删除入口 */
@Entity(tableName = "deleted_questions")
data class DeletedQuestionEntity(
    @PrimaryKey val id: String,
)
