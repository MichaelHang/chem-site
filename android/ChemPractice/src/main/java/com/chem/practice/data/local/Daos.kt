package com.chem.practice.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AnswerRecordDao {
    @Query("SELECT * FROM answer_records ORDER BY rowid ASC")
    suspend fun all(): List<AnswerRecordEntity>

    @Query("SELECT * FROM answer_records ORDER BY rowid ASC")
    fun allFlow(): Flow<List<AnswerRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: AnswerRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<AnswerRecordEntity>)

    @Query("DELETE FROM answer_records")
    suspend fun deleteAll()

    @Query("SELECT EXISTS(SELECT 1 FROM answer_records WHERE qid = :qid AND correct = 1)")
    suspend fun everCorrect(qid: String): Boolean

    /** 去重已掌握题数：与网页版 masteredCount 一致（只统计当前仍有效的题在 VM 侧过滤） */
    @Query("SELECT COUNT(DISTINCT qid) FROM answer_records WHERE correct = 1")
    fun masteredCountFlow(): Flow<Int>

    @Query("SELECT COUNT(*) FROM answer_records WHERE date = :date")
    fun todayCountFlow(date: String): Flow<Int>

    @Query("SELECT DISTINCT date FROM answer_records ORDER BY date DESC")
    suspend fun activeDates(): List<String>

    @Query("SELECT COUNT(*) FROM answer_records WHERE correct = 1")
    fun totalCorrectFlow(): Flow<Int>

    @Query("SELECT COUNT(*) FROM answer_records")
    fun totalFlow(): Flow<Int>

    @Query("SELECT COUNT(*) FROM answer_records WHERE qid = :qid AND correct = 0")
    suspend fun wrongCount(qid: String): Int

    @Query("DELETE FROM answer_records WHERE qid = :qid")
    suspend fun deleteByQid(qid: String)
}

@Dao
interface PointEntryDao {
    @Query("SELECT * FROM point_entries ORDER BY rowid ASC")
    fun allFlow(): Flow<List<PointEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: PointEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<PointEntryEntity>)

    @Query("DELETE FROM point_entries")
    suspend fun deleteAll()

    /** 积分余额：earn 为正、spend 为负。SQL 侧直接求和，避免全表加载到内存 */
    @Query("SELECT COALESCE(SUM(CASE WHEN type = 'earn' THEN amount ELSE -amount END), 0) FROM point_entries")
    fun balanceFlow(): Flow<Int>

    @Query("SELECT COALESCE(SUM(CASE WHEN type = 'earn' THEN amount ELSE -amount END), 0) FROM point_entries")
    suspend fun balance(): Int
}

@Dao
interface LevelStateDao {
    @Query("SELECT * FROM level_states")
    fun allFlow(): Flow<List<LevelStateEntity>>

    @Query("SELECT * FROM level_states WHERE id = :id")
    suspend fun get(id: String): LevelStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: LevelStateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(states: List<LevelStateEntity>)

    @Query("DELETE FROM level_states")
    suspend fun deleteAll()
}

@Dao
interface TimedResultDao {
    @Query("SELECT * FROM timed_results ORDER BY duration ASC")
    fun allFlow(): Flow<List<TimedResultEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(result: TimedResultEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(results: List<TimedResultEntity>)

    @Query("DELETE FROM timed_results")
    suspend fun deleteAll()

    /**
     * 落库剪枝：按网页版 endTimed 语义，每个 duration 只保留 TOP 10。
     * 用窗口函数（SQLite 3.25+，Android Room 走系统 SQLite，API 24 为 3.9 不支持窗口函数）
     * 因此改为 Kotlin 侧剪枝后整体替换，见 UserRepository.saveTimedResult。
     */
    @Query("DELETE FROM timed_results")
    suspend fun clear()

    @Query("SELECT * FROM timed_results")
    suspend fun all(): List<TimedResultEntity>
}

@Dao
interface DeletedQuestionDao {
    @Query("SELECT id FROM deleted_questions")
    suspend fun allIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: DeletedQuestionEntity)
}
