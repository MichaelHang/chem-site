package com.chem.practice.data.repository

import androidx.room.withTransaction
import com.chem.practice.data.local.AnswerRecordEntity
import com.chem.practice.data.local.AppDatabase
import com.chem.practice.data.local.LevelStateEntity
import com.chem.practice.data.local.PointEntryEntity
import com.chem.practice.data.local.TimedResultEntity
import com.chem.practice.data.remote.ApiResult
import com.chem.practice.data.remote.CloudApi
import com.chem.practice.data.remote.CloudDataDto
import com.chem.practice.data.remote.LevelDto
import com.chem.practice.data.remote.PointDto
import com.chem.practice.data.remote.RecordDto
import com.chem.practice.data.remote.SyncGetDto
import com.chem.practice.data.remote.TimedDto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SyncCounts(
    val records: Int = 0,
    val points: Int = 0,
    val levels: Int = 0,
    val timed: Int = 0,
) {
    val isEmpty: Boolean get() = records == 0 && points == 0 && levels == 0 && timed == 0
}

data class RemoteSnapshot(
    val data: CloudDataDto,
    val updatedAt: Long,
    val counts: SyncCounts,
)

enum class SyncDirection { PULL, PUSH }

sealed class SyncResult {
    object NotLoggedIn : SyncResult()
    object NoChange : SyncResult()
    data class Synced(val direction: SyncDirection) : SyncResult()
    data class Conflict(
        val local: SyncCounts,
        val remote: SyncCounts,
        val remoteAt: Long,
    ) : SyncResult()
    data class Error(val message: String) : SyncResult()
    /** 网络不可用（离线/超时），UI 静默，不打扰用户。 */
    object NetworkError : SyncResult()
}

/**
 * 云端同步仓库。
 *
 * 契约：functions/api/sync.js 按 key 整包覆盖（last-write-wins），GET 返回 updated_at。
 * 冲突判定在客户端：任一侧没有数据都不构成冲突，直接以有数据的一方为准自动同步；
 * 仅当两边都有数据、且远端已变化 + 本地有改动时，才由 UI 提示用户二选一。
 *
 * 已删除题目（deleted_questions）与网页版 K.del 一样是全局本地数据，不参与四键同步。
 */
class SyncRepository(
    private val db: AppDatabase,
    private val account: com.chem.practice.data.remote.AccountStore,
    private val api: CloudApi,
) {

    private val mutex = Mutex()

    /** 自动同步入口：非冲突情形直接执行，冲突留给 UI 决策。 */
    suspend fun syncOnce(): SyncResult = mutex.withLock {
        if (!account.isLoggedIn) return@withLock SyncResult.NotLoggedIn
        val token = account.token() ?: return@withLock SyncResult.Error("登录已失效，请重新登录")
        val server = account.serverUrl
        if (server.isEmpty()) return@withLock SyncResult.Error("未配置服务器地址")

        val remote = when (val r = api.getSync(server, token)) {
            is ApiResult.HttpError -> return@withLock SyncResult.Error(r.msg)
            is ApiResult.NetworkError -> return@withLock SyncResult.NetworkError
            is ApiResult.Success -> r.value.toSnapshot()
        }
        val local = localCounts()

        // 空侧让位：任何一边没有数据都不构成冲突，直接以有数据的一方为准。
        when {
            local.isEmpty && remote.counts.isEmpty -> {
                // 两边都空，建立基线即可，无需写接口
                account.lastSyncedAt = remote.updatedAt
                account.localDirty = false
                return@withLock SyncResult.NoChange
            }
            local.isEmpty -> {
                // 本机没有任何数据：以云端为准，不打扰用户
                pullInternal(remote)
                return@withLock SyncResult.Synced(SyncDirection.PULL)
            }
            remote.counts.isEmpty -> {
                // 云端没有任何数据：以本机为准上传
                val pushed = pushInternal()
                return@withLock when (pushed) {
                    is ApiResult.Success -> SyncResult.Synced(SyncDirection.PUSH)
                    is ApiResult.HttpError -> SyncResult.Error(pushed.msg)
                    is ApiResult.NetworkError -> SyncResult.NetworkError
                }
            }
        }

        val base = account.lastSyncedAt
        val remoteChanged = base == 0L || remote.updatedAt > base
        val localChanged = base == 0L || account.localDirty

        when {
            remoteChanged && localChanged -> SyncResult.Conflict(
                local = local, remote = remote.counts, remoteAt = remote.updatedAt,
            )
            remoteChanged -> {
                pullInternal(remote)
                SyncResult.Synced(SyncDirection.PULL)
            }
            localChanged -> {
                val pushed = pushInternal()
                when (pushed) {
                    is ApiResult.Success -> SyncResult.Synced(SyncDirection.PUSH)
                    is ApiResult.HttpError -> SyncResult.Error(pushed.msg)
                    is ApiResult.NetworkError -> SyncResult.NetworkError
                }
            }
            else -> SyncResult.NoChange
        }
    }

    /** 首次登录后拉取云端快照，供 UI 展示双方数据量并让用户选择方向。 */
    suspend fun fetchRemote(): ApiResult<RemoteSnapshot> {
        if (!account.isLoggedIn) return ApiResult.HttpError(401, "未登录")
        val token = account.token() ?: return ApiResult.HttpError(401, "登录已失效")
        return when (val r = api.getSync(account.serverUrl, token)) {
            is ApiResult.Success -> {
                val body = r.value
                if (!body.ok) ApiResult.NetworkError(body.msg ?: "拉取云端数据失败")
                else ApiResult.Success(body.toSnapshot())
            }
            is ApiResult.HttpError -> r
            is ApiResult.NetworkError -> r
        }
    }

    /** 用户选择「用云端覆盖本机」。 */
    suspend fun pull(remote: RemoteSnapshot): ApiResult<Unit> = mutex.withLock {
        pullInternal(remote)
        ApiResult.Success(Unit)
    }

    /** 用户选择「用本机覆盖云端」。 */
    suspend fun push(): ApiResult<Long> = mutex.withLock { pushInternal() }

    suspend fun localCounts(): SyncCounts = SyncCounts(
        records = db.answerRecordDao().all().size,
        points = db.pointEntryDao().allFlow().first().size,
        levels = db.levelStateDao().allFlow().first().size,
        timed = db.timedResultDao().all().size,
    )

    // ---- 内部实现：调用方必须持有 mutex ----

    private suspend fun pullInternal(remote: RemoteSnapshot) {
        val records = remote.data.records
            .filter { it.qid.isNotBlank() }
            .map {
                AnswerRecordEntity(
                    id = it.id.ifBlank { newId() }, bank = it.bank, qid = it.qid,
                    correct = it.correct, date = it.date, score = it.score,
                )
            }
            .distinctByKey { it.id }

        val points = remote.data.points
            .filter { it.type == "earn" || it.type == "spend" }
            .map { PointEntryEntity(it.id.ifBlank { newId() }, it.type, it.amount, it.reason, it.date) }
            .distinctByKey { it.id }

        val levels = remote.data.levels
            .filter { it.id.isNotBlank() }
            .map {
                LevelStateEntity(
                    id = it.id, cleared = it.cleared, unlocked = it.unlocked,
                    best = it.best.coerceAtLeast(0.0), correct = it.correct,
                    total = it.total, plays = it.plays,
                )
            }
            .distinctByKey { it.id }

        val timed = remote.data.timed
            .filter { it.duration > 0 }
            .map { TimedResultEntity(it.id.ifBlank { newId() }, it.duration, it.count, it.correct, it.date) }
            .distinctByKey { it.id }
            .let { pruneTimed(it) }

        db.withTransaction {
            db.answerRecordDao().deleteAll()
            db.pointEntryDao().deleteAll()
            db.levelStateDao().deleteAll()
            db.timedResultDao().deleteAll()
            db.answerRecordDao().insertAll(records)
            db.pointEntryDao().insertAll(points)
            db.levelStateDao().insertAll(levels)
            db.timedResultDao().insertAll(timed)
        }
        account.lastSyncedAt = remote.updatedAt
        account.localDirty = false
    }

    private suspend fun pushInternal(): ApiResult<Long> {
        val token = account.token() ?: return ApiResult.HttpError(401, "登录已失效")
        val server = account.serverUrl
        if (server.isEmpty()) return ApiResult.HttpError(400, "未配置服务器地址")

        val snapshot = CloudDataDto(
            records = db.answerRecordDao().all().map {
                RecordDto(it.id, it.bank, it.qid, it.correct, it.date, it.score)
            },
            points = db.pointEntryDao().allFlow().first().map {
                PointDto(it.id, it.type, it.amount, it.reason, it.date)
            },
            levels = db.levelStateDao().allFlow().first().map {
                LevelDto(it.id, it.cleared, it.unlocked, it.best, it.correct, it.total, it.plays)
            },
            timed = db.timedResultDao().all().map {
                TimedDto(it.id, it.duration, it.count, it.correct, it.date)
            },
        )
        return when (val r = api.postSync(server, token, snapshot)) {
            is ApiResult.Success -> {
                val body = r.value
                if (!body.ok) {
                    ApiResult.NetworkError(body.msg ?: "上传云端数据失败")
                } else {
                    account.lastSyncedAt = body.updated_at
                    account.localDirty = false
                    ApiResult.Success(body.updated_at)
                }
            }
            is ApiResult.HttpError -> r
            is ApiResult.NetworkError -> r
        }
    }

    private fun SyncGetDto.toSnapshot(): RemoteSnapshot = RemoteSnapshot(
        data = data,
        updatedAt = updated_at,
        counts = SyncCounts(
            records = data.records.size,
            points = data.points.size,
            levels = data.levels.size,
            timed = data.timed.size,
        ),
    )

    private fun pruneTimed(list: List<TimedResultEntity>): List<TimedResultEntity> =
        list.groupBy { it.duration }.values.flatMap { group ->
            group.sortedWith(
                compareByDescending<TimedResultEntity> { it.count }
                    .thenByDescending { it.correct },
            ).take(10)
        }

    private fun <T> List<T>.distinctByKey(selector: (T) -> String): List<T> =
        associateBy(selector).values.toList()
}
